package app.quicky.mobile

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest

@Serializable
data class GitHubAsset(
    val name: String,
    @SerialName("browser_download_url") val downloadUrl: String,
    val size: Long = 0L
)

@Serializable
data class GitHubRelease(
    @SerialName("tag_name") val tagName: String,
    val name: String = "",
    val body: String = "",
    val assets: List<GitHubAsset> = emptyList()
)

data class UpdateInfo(
    val latestVersion: String,
    val releaseNotes: String,
    val apkUrl: String,
    val apkSize: Long,
    val expectedSha256: String? = null
)

sealed interface OtaState {
    data object Idle : OtaState
    data object Checking : OtaState
    data object UpToDate : OtaState
    data class Available(val info: UpdateInfo) : OtaState
    data class Downloading(val info: UpdateInfo, val progress: Float) : OtaState
    data class Error(val message: String) : OtaState
}

object OtaUpdater {
    // Update this slug once your GitHub repository is created (owner/repo)
    const val DEFAULT_GITHUB_REPO = "thesatyamjain/Quicky"

    private val json = Json { ignoreUnknownKeys = true }

    fun currentVersionName(context: Context): String {
        return try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0.0"
        } catch (_: Exception) {
            "1.0.0"
        }
    }

    fun isNewerVersion(latestRaw: String, currentRaw: String): Boolean {
        val latest = latestRaw.trim().removePrefix("v").removePrefix("V")
            .substringBefore("-").split(".").map { it.toIntOrNull() ?: 0 }
        val current = currentRaw.trim().removePrefix("v").removePrefix("V")
            .substringBefore("-").split(".").map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(latest.size, current.size)
        for (i in 0 until maxLen) {
            val l = latest.getOrElse(i) { 0 }
            val c = current.getOrElse(i) { 0 }
            if (l > c) return true
            if (l < c) return false
        }
        return false
    }

    fun selectReleaseApkAsset(assets: List<GitHubAsset>): GitHubAsset? {
        return assets.firstOrNull {
            it.name.equals("Quicky-release.apk", ignoreCase = true)
        } ?: assets.firstOrNull {
            it.name.endsWith(".apk", ignoreCase = true) &&
                !it.name.contains("debug", ignoreCase = true) &&
                !it.name.contains("unsigned", ignoreCase = true)
        } ?: assets.firstOrNull {
            it.name.endsWith(".apk", ignoreCase = true)
        }
    }

    fun parseSha256ForAsset(checksumText: String, assetName: String): String? {
        for (rawLine in checksumText.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            val parts = line.split(Regex("""\s+"""), limit = 2)
            if (parts.size != 2) continue
            val hash = parts[0].trim()
            val file = parts[1].trim().removePrefix("*").substringAfterLast("/")
            if (hash.length == 64 && hash.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' } &&
                file.equals(assetName, ignoreCase = true)
            ) {
                return hash.lowercase()
            }
        }
        return null
    }

    suspend fun checkForUpdate(
        repo: String,
        currentVersion: String,
        client: OkHttpClient
    ): UpdateInfo? = withContext(Dispatchers.IO) {
        val cleanRepo = repo.trim().trim('/')
        if (!cleanRepo.contains("/")) throw IllegalArgumentException("Invalid GitHub repo: $repo")

        val req = Request.Builder()
            .url("https://api.github.com/repos/$cleanRepo/releases/latest")
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "Quicky-Android/$currentVersion")
            .build()

        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) {
                throw IOException("GitHub API HTTP ${res.code}")
            }
            val body = res.body?.string() ?: throw IOException("Empty release response")
            val release = json.decodeFromString(GitHubRelease.serializer(), body)
            if (!isNewerVersion(release.tagName, currentVersion)) return@withContext null

            val apkAsset = selectReleaseApkAsset(release.assets) ?: return@withContext null
            val checksumAsset = release.assets.firstOrNull {
                it.name.equals("SHA256SUMS.txt", ignoreCase = true)
            }
            val expectedSha256 = checksumAsset?.let { asset ->
                try {
                    val sumReq = Request.Builder().url(asset.downloadUrl).build()
                    client.newCall(sumReq).execute().use { sumRes ->
                        if (sumRes.isSuccessful) {
                            sumRes.body?.string()?.let { parseSha256ForAsset(it, apkAsset.name) }
                        } else null
                    }
                } catch (_: Exception) {
                    null
                }
            }

            UpdateInfo(
                latestVersion = release.tagName.removePrefix("v").removePrefix("V"),
                releaseNotes = release.body.trim(),
                apkUrl = apkAsset.downloadUrl,
                apkSize = apkAsset.size,
                expectedSha256 = expectedSha256
            )
        }
    }

    suspend fun downloadUpdateApk(
        context: Context,
        apkUrl: String,
        client: OkHttpClient,
        expectedSha256: String? = null,
        onProgress: (Float) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val target = File(context.filesDir, "quicky-update.apk")
        val temp = File(context.filesDir, "quicky-update.apk.tmp")
        val digest = MessageDigest.getInstance("SHA-256")
        val req = Request.Builder().url(apkUrl).build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) throw IOException("Update download HTTP ${res.code}")
            val total = res.header("Content-Length")?.toLongOrNull() ?: -1L
            val stream = res.body?.byteStream() ?: throw IOException("Empty APK stream")
            temp.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                var downloaded = 0L
                var read: Int
                while (stream.read(buf).also { read = it } != -1) {
                    out.write(buf, 0, read)
                    digest.update(buf, 0, read)
                    downloaded += read
                    if (total > 0) {
                        onProgress((downloaded.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
            }
        }
        if (expectedSha256 != null) {
            val actualHex = digest.digest().joinToString("") { "%02x".format(it) }
            if (!actualHex.equals(expectedSha256, ignoreCase = true)) {
                temp.delete()
                throw IOException("Update checksum verification failed")
            }
        }
        if (target.exists()) target.delete()
        if (!temp.renameTo(target)) {
            temp.copyTo(target, overwrite = true)
            temp.delete()
        }
        target
    }

    fun installApkOrRequestPermission(context: Context, apkFile: File): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(permIntent)
            return false
        }

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
        return true
    }
}
