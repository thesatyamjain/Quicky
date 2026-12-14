package app.quicky.mobile

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.io.File
import java.util.UUID

class DownloadRepository(
    private val context: Context,
    private val bondingManager: NetworkBondingManager,
    private val destDir: File
) {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private val _uiState = MutableStateFlow(UIState())
    val uiState: StateFlow<UIState> = _uiState.asStateFlow()

    private var engine: AdaptiveBondedEngine? = null
    private var session: DownloadSession? = null
    private var prefetchJob: Job? = null
    private var lastCellularCapMb: Long? = null
    var activeTargetFile: File? = null
        private set
    var publicUri: Uri? = null
        private set

    val connectedInterfaces: StateFlow<Set<String>> = bondingManager.connectedInterfaces

    private val _disabledInterfaces = MutableStateFlow<Set<String>>(emptySet())
    val disabledInterfaces: StateFlow<Set<String>> = _disabledInterfaces.asStateFlow()

    private val historyStore = DownloadHistoryStore(context.filesDir)
    private val _history = MutableStateFlow(historyStore.load())
    val history: StateFlow<List<DownloadHistoryItem>> = _history.asStateFlow()

    val interfaceMetrics: StateFlow<Map<String, InterfaceMetrics>> =
        flow {
            while (true) {
                emit(engine?.interfaceMetrics?.value ?: emptyMap())
                delay(500)
            }
        }.stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyMap())

    fun prefetchMetadata(url: String) {
        prefetchJob?.cancel()
        val status = _uiState.value.status
        if (status != Status.IDLE && status != Status.ERROR) return
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("http://", ignoreCase = true) &&
            !cleanUrl.startsWith("https://", ignoreCase = true)
        ) {
            _uiState.update { it.copy(fileName = "", totalBytes = 0L) }
            return
        }
        prefetchJob = scope.launch {
            try {
                val probe = AdaptiveBondedEngine(bondingManager)
                    .probeMetadata(cleanUrl, extractFileName(cleanUrl))
                _uiState.update { state ->
                    if (state.status == Status.IDLE || state.status == Status.ERROR) {
                        state.copy(
                            fileName = probe.fileName,
                            totalBytes = probe.totalLength.coerceAtLeast(0L)
                        )
                    } else {
                        state
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Ignore background prefetch errors
            }
        }
    }

    fun start(url: String, cellularCapMb: Long? = null) {
        prefetchJob?.cancel()
        lastCellularCapMb = cellularCapMb
        val cleanUrl = url.trim()
        val filename = extractFileName(cleanUrl)
        val destFile = File(destDir, filename)
        val cellularLimitBytes = cellularCapMb?.let { it * 1024L * 1024L }
        activeTargetFile = destFile
        publicUri = null

        session = null
        engine = AdaptiveBondedEngine(bondingManager)

        _uiState.update { 
            it.copy(
                status = Status.DOWNLOADING, 
                errorMessage = null,
                fileName = filename,
                filePath = destFile.absolutePath,
                sourceUrl = cleanUrl
            ) 
        }

        // Keep process alive via Foreground Service
        val serviceIntent = Intent(context, DownloadService::class.java).apply {
            putExtra("URL", url)
            putExtra("DEST", destFile.absolutePath)
        }
        context.startForegroundService(serviceIntent)

        scope.launch {
            try {
                val completed = engine?.start(
                    url = cleanUrl,
                    destDir = destDir,
                    fallbackName = filename,
                    cellularLimitBytes = cellularLimitBytes,
                    disabledInterfaces = _disabledInterfaces.value,
                    onFileResolved = { file, newSession ->
                        activeTargetFile = file
                        session = newSession
                        _uiState.update { it.copy(fileName = file.name, filePath = file.absolutePath) }
                    }
                ) { downloaded, total ->
                    val pct = (downloaded.toFloat() / total).coerceIn(0f, 1f)
                    val speed = calculateTotalSpeed()
                    _uiState.update {
                        it.copy(
                            progress = pct,
                            downloadedBytes = downloaded,
                            totalBytes = total,
                            totalSpeed = speed
                        )
                    }
                } ?: false

                if (completed) {
                    val actualFile = activeTargetFile
                    val exportedUri = actualFile?.let { exportToPublicDownloads(it) }
                    publicUri = exportedUri
                    val locationLabel = if (exportedUri != null) "Downloads/Quicky" else ""
                    if (actualFile != null) {
                        val finalTotalBytes = maxOf(_uiState.value.totalBytes, actualFile.length())
                        if (exportedUri != null) {
                            actualFile.delete()
                        }
                        val item = DownloadHistoryItem(
                            id = UUID.randomUUID().toString(),
                            fileName = actualFile.name,
                            url = cleanUrl,
                            totalBytes = finalTotalBytes,
                            timestampMs = System.currentTimeMillis(),
                            filePath = actualFile.absolutePath,
                            contentUri = exportedUri?.toString(),
                            savedLocation = locationLabel
                        )
                        _history.value = historyStore.add(item)
                    }
                    _uiState.update {
                        it.copy(
                            status = Status.COMPLETED,
                            progress = 1f,
                            totalSpeed = "0.0 MB/s",
                            savedLocationLabel = locationLabel
                        )
                    }
                } else if (_uiState.value.status == Status.DOWNLOADING) {
                    _uiState.update {
                        it.copy(
                            status = Status.PAUSED,
                            totalSpeed = "0.0 MB/s",
                            errorMessage = "Paused: active connection stopped or data cap reached"
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update { 
                    it.copy(
                        status = Status.ERROR, 
                        errorMessage = e.localizedMessage ?: "Download failed"
                    ) 
                }
            }
        }
    }

    fun pause() {
        engine?.pause()
        _uiState.update { it.copy(status = Status.PAUSED, totalSpeed = "0.0 MB/s") }
    }

    fun resume() {
        val url = _uiState.value.sourceUrl
        if (url.isNotBlank() && _uiState.value.status == Status.PAUSED) {
            start(url, lastCellularCapMb)
        }
    }

    fun cancel() {
        engine?.pause()
        session?.cleanup()
        activeTargetFile?.let { if (it.exists()) it.delete() }
        publicUri = null
        _uiState.update { UIState() }
        context.stopService(Intent(context, DownloadService::class.java))
    }

    fun resetToIdle() {
        prefetchJob?.cancel()
        _uiState.value = UIState()
        activeTargetFile = null
        publicUri = null
    }

    fun clearError() {
        _uiState.update {
            if (it.status == Status.ERROR) {
                it.copy(status = Status.IDLE, errorMessage = null)
            } else {
                it.copy(errorMessage = null)
            }
        }
    }

    fun removeHistoryItem(id: String) {
        _history.value = historyStore.remove(id)
    }

    fun clearHistory() {
        _history.value = historyStore.clear()
    }

    fun toggleInterface(key: String) {
        if (_uiState.value.status == Status.DOWNLOADING) return
        _disabledInterfaces.update { current ->
            if (key in current) {
                current - key
            } else {
                val next = current + key
                val connected = bondingManager.activeClients.keys
                if (connected.isNotEmpty() && connected.all { it in next }) {
                    current
                } else {
                    next
                }
            }
        }
    }

    private fun exportToPublicDownloads(file: File): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || !file.exists()) return null
        return try {
            val ext = MimeTypeMap.getFileExtensionFromUrl(file.name)
            val mimeType = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                ?: "application/octet-stream"
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, file.name)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Quicky")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    file.inputStream().use { input -> input.copyTo(out) }
                } ?: run {
                    resolver.delete(uri, null, null)
                    return null
                }
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                uri
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    val isDualWifiSupported: Boolean
        get() = bondingManager.isDualWifiSupported()

    fun getAvailableWifiNetworks(): List<ScannedWifi> = bondingManager.scanAvailableWifi()

    fun connectSecondaryWifi(ssid: String, passphrase: String, onResult: (Boolean, String?) -> Unit) {
        bondingManager.connectSecondaryWifi(ssid, passphrase, onResult)
    }

    private fun calculateTotalSpeed(): String {
        val totalBps = engine?.interfaceMetrics?.value?.values?.sumOf { it.speedBps } ?: 0L
        return "%.1f MB/s".format(totalBps / (1024f * 1024f))
    }
}

fun extractFileName(url: String): String {
    return try {
        val uri = android.net.Uri.parse(url.trim())
        val dispParam = uri.getQueryParameter("response-content-disposition")
            ?: uri.getQueryParameter("content-disposition")
        val fromDisp = dispParam?.let { rawDisp ->
            val decoded = runCatching { java.net.URLDecoder.decode(rawDisp, "UTF-8") }.getOrDefault(rawDisp)
            Regex("""filename\*\s*=\s*(?:UTF-8|utf-8)?'[^']*'([^;\r\n]+)""", RegexOption.IGNORE_CASE)
                .find(decoded)?.groupValues?.getOrNull(1)?.trim()?.removeSurrounding("\"")
                ?: Regex("""filename\s*=\s*"?([^";\r\n]+)"?""", RegexOption.IGNORE_CASE)
                    .find(decoded)?.groupValues?.getOrNull(1)?.trim()
        }
        val fromQuery = listOf("filename", "file", "name", "title")
            .firstNotNullOfOrNull { key -> uri.getQueryParameter(key)?.trim()?.takeIf { it.isNotBlank() } }
        val raw = fromDisp?.takeIf { it.isNotBlank() }
            ?: fromQuery
            ?: uri.lastPathSegment?.takeIf { it.isNotBlank() }
            ?: "download.bin"
        val sanitized = raw.replace(Regex("""[/\\:*?"<>|]"""), "_").trim()
        val safe = if (sanitized.length > 120) {
            val dot = sanitized.lastIndexOf('.')
            if (dot in 1 until sanitized.length - 1 && sanitized.length - dot <= 12) {
                val ext = sanitized.substring(dot)
                sanitized.take(120 - ext.length) + ext
            } else {
                sanitized.take(120)
            }
        } else {
            sanitized
        }
        if (safe.isBlank() || safe == "." || safe == "..") "download.bin" else safe
    } catch (_: Exception) {
        "download.bin"
    }
}
