package app.quicky.mobile

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.ConcurrentHashMap

@Serializable
data class DownloadMetadata(
    val url: String,
    val totalBytes: Long,
    val etag: String?,
    val blockSize: Long,
    val completedBlocks: Set<Int>
)

class DownloadSession(targetFile: File) {
    private val metaFile = File(targetFile.parentFile ?: targetFile, "${targetFile.name}.quicky.json")
    private val json = Json { prettyPrint = false; ignoreUnknownKeys = true }
    val completedBlocks = ConcurrentHashMap.newKeySet<Int>()
    var loadedBlockSize: Long? = null
        private set

    fun loadExisting(url: String, currentEtag: String?): Boolean {
        if (!metaFile.exists()) return false
        return try {
            val meta = json.decodeFromString<DownloadMetadata>(metaFile.readText())
            if (meta.url == url && (meta.etag == null || meta.etag == currentEtag)) {
                completedBlocks.addAll(meta.completedBlocks)
                loadedBlockSize = meta.blockSize
                true
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    @Synchronized
    fun persist(url: String, totalBytes: Long, etag: String?, blockSize: Long) {
        val meta = DownloadMetadata(url, totalBytes, etag, blockSize, completedBlocks.toSet())
        metaFile.writeText(json.encodeToString(DownloadMetadata.serializer(), meta))
    }

    fun cleanup() {
        if (metaFile.exists()) metaFile.delete()
    }
}
