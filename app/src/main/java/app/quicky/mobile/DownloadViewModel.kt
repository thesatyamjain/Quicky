package app.quicky.mobile

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.StateFlow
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
