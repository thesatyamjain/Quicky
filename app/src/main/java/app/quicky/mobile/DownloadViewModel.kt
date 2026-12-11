package app.quicky.mobile

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

enum class Status { IDLE, DOWNLOADING, PAUSED, COMPLETED, ERROR }

data class UIState(
    val status: Status = Status.IDLE,
    val progress: Float = 0f,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val totalSpeed: String = "0.0 MB/s",
    val fileName: String = "",
    val filePath: String = "",
    val sourceUrl: String = "",
    val savedLocationLabel: String = "",
    val errorMessage: String? = null
)

class DownloadViewModel : ViewModel() {
    private val repository = QuickyApplication.instance.downloadRepository

    val uiState: StateFlow<UIState> = repository.uiState
    val interfaceMetrics: StateFlow<Map<String, InterfaceMetrics>> = repository.interfaceMetrics
    val connectedInterfaces: StateFlow<Set<String>> = repository.connectedInterfaces
    val disabledInterfaces: StateFlow<Set<String>> = repository.disabledInterfaces
    val history: StateFlow<List<DownloadHistoryItem>> = repository.history
    val isDualWifiSupported: Boolean = repository.isDualWifiSupported

    private val _otaState = MutableStateFlow<OtaState>(OtaState.Idle)
    val otaState: StateFlow<OtaState> = _otaState.asStateFlow()

    init {
        checkForUpdates(manual = false)
    }

    fun checkForUpdates(manual: Boolean = true) {
        if (_otaState.value is OtaState.Checking || _otaState.value is OtaState.Downloading) return
        viewModelScope.launch {
            if (manual) _otaState.value = OtaState.Checking
            try {
                val app = QuickyApplication.instance
                val current = OtaUpdater.currentVersionName(app)
                val info = OtaUpdater.checkForUpdate(
                    repo = OtaUpdater.DEFAULT_GITHUB_REPO,
                    currentVersion = current,
                    client = app.bondingManager.defaultClient
                )
                _otaState.value = when {
                    info != null -> OtaState.Available(info)
                    manual -> OtaState.UpToDate
                    else -> OtaState.Idle
                }
            } catch (e: Exception) {
                if (manual) {
                    _otaState.value = OtaState.Error(e.localizedMessage ?: "Update check failed")
                }
            }
        }
    }

    fun installUpdate(context: Context) {
        val current = _otaState.value
        val info = (current as? OtaState.Available)?.info ?: return
        viewModelScope.launch {
            _otaState.value = OtaState.Downloading(info, 0f)
            try {
                val client = QuickyApplication.instance.bondingManager.defaultClient
                val apkFile = OtaUpdater.downloadUpdateApk(
                    context = context.applicationContext,
                    apkUrl = info.apkUrl,
                    client = client,
                    expectedSha256 = info.expectedSha256
                ) { p ->
                    _otaState.value = OtaState.Downloading(info, p)
                }
                val launched = OtaUpdater.installApkOrRequestPermission(context, apkFile)
                _otaState.value = if (launched) OtaState.Idle else OtaState.Available(info)
            } catch (e: Exception) {
                _otaState.value = OtaState.Error(e.localizedMessage ?: "Update download failed")
            }
        }
    }

    fun dismissUpdate() {
        _otaState.value = OtaState.Idle
    }

    fun getAvailableWifiNetworks(): List<ScannedWifi> = repository.getAvailableWifiNetworks()

    fun connectSecondaryWifi(ssid: String, passphrase: String, onResult: (Boolean, String?) -> Unit) {
        repository.connectSecondaryWifi(ssid, passphrase, onResult)
    }

    fun prefetchMetadata(url: String) {
        repository.prefetchMetadata(url)
    }

    fun toggleDownload(url: String, cellularCapMb: Long? = null) {
        when (uiState.value.status) {
            Status.DOWNLOADING -> repository.pause()
            Status.PAUSED, Status.IDLE, Status.ERROR -> {
                if (url.isNotBlank()) repository.start(url.trim(), cellularCapMb)
            }
            Status.COMPLETED -> {
                val trimmed = url.trim()
                if (trimmed.isNotBlank() && trimmed != uiState.value.sourceUrl) {
                    repository.start(trimmed, cellularCapMb)
                } else {
                    repository.resetToIdle()
                }
            }
        }
    }

    fun resetForNewDownload() {
        repository.resetToIdle()
    }

    fun cancelDownload() {
        repository.cancel()
    }

    fun clearError() {
        repository.clearError()
    }

    fun removeHistoryItem(id: String) {
        repository.removeHistoryItem(id)
    }

    fun clearHistory() {
        repository.clearHistory()
    }

    fun toggleInterface(key: String) {
        repository.toggleInterface(key)
    }

    fun openDownloadedFile(context: Context) {
        openFileUriOrPath(
            context = context,
            uri = repository.publicUri,
            file = repository.activeTargetFile,
            fallbackName = uiState.value.fileName
        )
    }

    fun openHistoryItem(context: Context, item: DownloadHistoryItem) {
        openFileUriOrPath(
            context = context,
            uri = item.contentUri?.let { Uri.parse(it) },
            file = File(item.filePath),
            fallbackName = item.fileName
        )
    }

    private fun openFileUriOrPath(
        context: Context,
        uri: Uri?,
        file: File?,
        fallbackName: String
    ) {
        val resolvedUri = uri ?: run {
            if (file == null || !file.exists()) {
                Toast.makeText(context, "File no longer exists", Toast.LENGTH_SHORT).show()
                return
            }
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
        }

        val targetName = file?.name ?: fallbackName.ifBlank { "file" }
        val ext = MimeTypeMap.getFileExtensionFromUrl(targetName)
        val mimeType = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"

        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(resolvedUri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(intent, "Open $targetName").apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        try {
            context.startActivity(chooser)
        } catch (_: Exception) {
            Toast.makeText(context, "No app found to open $targetName", Toast.LENGTH_SHORT).show()
        }
    }
}
