package app.quicky.mobile

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class DownloadHistoryItem(
    val id: String,
    val fileName: String,
    val url: String,
    val totalBytes: Long,
    val timestampMs: Long,
    val filePath: String,
    val contentUri: String? = null,
    val savedLocation: String = ""
)

class DownloadHistoryStore(filesDir: File) {
    private val historyFile = File(filesDir, "quicky_history.json")
    private val json = Json { prettyPrint = false; ignoreUnknownKeys = true }
    private val serializer = ListSerializer(DownloadHistoryItem.serializer())

    @Synchronized
    fun load(): List<DownloadHistoryItem> {
        if (!historyFile.exists()) return emptyList()
        return try {
            json.decodeFromString(serializer, historyFile.readText())
        } catch (_: Exception) {
            emptyList()
        }
    }

    @Synchronized
    fun add(item: DownloadHistoryItem): List<DownloadHistoryItem> {
        val updated = (listOf(item) + load().filterNot { it.id == item.id }).take(50)
        persist(updated)
        return updated
    }

    @Synchronized
    fun remove(id: String): List<DownloadHistoryItem> {
        val updated = load().filterNot { it.id == id }
        persist(updated)
        return updated
    }

    @Synchronized
    fun clear(): List<DownloadHistoryItem> {
        if (historyFile.exists()) historyFile.delete()
        return emptyList()
    }

    private fun persist(items: List<DownloadHistoryItem>) {
        try {
            val tmp = File(historyFile.parentFile ?: historyFile, "${historyFile.name}.tmp")
            tmp.writeText(json.encodeToString(serializer, items))
            if (!tmp.renameTo(historyFile)) {
                historyFile.writeText(json.encodeToString(serializer, items))
                tmp.delete()
            }
        } catch (_: Exception) {}
    }
}
