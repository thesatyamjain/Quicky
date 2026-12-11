package app.quicky.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class QuickyUnitTest {

    @Rule
    @JvmField
    val tempFolder = TemporaryFolder()

    @Test
    fun computeBlockSize_scalesAcrossSizeTiers() {
        val kb = 1024L
        val mb = 1024L * 1024L
        val gb = 1024L * 1024L * 1024L

        assertEquals(512L * kb, AdaptiveBondedEngine.computeBlockSize(1L * mb))
        assertEquals(512L * kb, AdaptiveBondedEngine.computeBlockSize(10L * mb - 1))

        assertEquals(2L * mb, AdaptiveBondedEngine.computeBlockSize(10L * mb))
        assertEquals(2L * mb, AdaptiveBondedEngine.computeBlockSize(100L * mb))

        assertEquals(4L * mb, AdaptiveBondedEngine.computeBlockSize(100L * mb + 1))
        assertEquals(4L * mb, AdaptiveBondedEngine.computeBlockSize(1L * gb))

        assertEquals(8L * mb, AdaptiveBondedEngine.computeBlockSize(1L * gb + 1))
    }

    @Test
    fun downloadSession_persistLoadEtagAndCleanup() {
        val target = File(tempFolder.root, "archive.bin")
        val url = "https://example.com/archive.bin"
        val blockSize = 2L * 1024L * 1024L

        val writer = DownloadSession(target)
        writer.completedBlocks.addAll(listOf(0, 2, 5))
        writer.persist(url = url, totalBytes = 20L * 1024L * 1024L, etag = "\"v1\"", blockSize = blockSize)

        val matching = DownloadSession(target)
        assertTrue(matching.loadExisting(url, "\"v1\""))
        assertEquals(setOf(0, 2, 5), matching.completedBlocks.toSet())
        assertEquals(blockSize, matching.loadedBlockSize)

        val mismatched = DownloadSession(target)
        assertFalse(mismatched.loadExisting(url, "\"v2\""))
        assertTrue(mismatched.completedBlocks.isEmpty())
        assertNull(mismatched.loadedBlockSize)

        matching.cleanup()
        val afterCleanup = DownloadSession(target)
        assertFalse(afterCleanup.loadExisting(url, "\"v1\""))
    }

    @Test
    fun downloadHistoryStore_addCapRemoveAndClear() {
        val store = DownloadHistoryStore(tempFolder.newFolder("history"))

        for (i in 1..55) {
            store.add(
                DownloadHistoryItem(
                    id = "id-$i",
                    fileName = "file-$i.zip",
                    url = "https://example.com/file-$i.zip",
                    totalBytes = i * 1024L,
                    timestampMs = i.toLong(),
                    filePath = "/tmp/file-$i.zip"
                )
            )
        }

        val items = store.load()
        assertEquals(50, items.size)
        assertEquals("id-55", items.first().id)
        assertEquals("id-6", items.last().id)

        val afterRemove = store.remove("id-55")
        assertEquals(49, afterRemove.size)
        assertEquals("id-54", afterRemove.first().id)

        val afterClear = store.clear()
        assertTrue(afterClear.isEmpty())
        assertTrue(store.load().isEmpty())
    }

    @Test
    fun otaUpdater_isNewerVersion_handlesSemverAndVPrefix() {
        assertTrue(OtaUpdater.isNewerVersion("v1.0.1", "1.0.0"))
        assertTrue(OtaUpdater.isNewerVersion("v1.10.0", "v1.2.0"))
        assertTrue(OtaUpdater.isNewerVersion("2.0.0", "1.9.9"))
        assertFalse(OtaUpdater.isNewerVersion("v1.0.0", "1.0.0"))
        assertFalse(OtaUpdater.isNewerVersion("0.9.9", "1.0.0"))
    }

    @Test
    fun otaUpdater_selectReleaseApkAsset_prefersReleaseOverDebug() {
        val assets = listOf(
            GitHubAsset("SHA256SUMS.txt", "https://example.com/SHA256SUMS.txt", 128),
            GitHubAsset("Quicky-v0.1.1-debug.apk", "https://example.com/debug.apk", 10_000),
            GitHubAsset("Quicky-v0.1.1.apk", "https://example.com/release.apk", 8_000)
        )
        val picked = OtaUpdater.selectReleaseApkAsset(assets)
        assertEquals("Quicky-v0.1.1.apk", picked?.name)
    }

    @Test
    fun otaUpdater_parseSha256ForAsset_extractsMatchingHash() {
        val sample = """
            aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa  Quicky-v0.1.1-debug.apk
            0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef *Quicky-v0.1.1.apk
        """.trimIndent()
        assertEquals(
            "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
            OtaUpdater.parseSha256ForAsset(sample, "Quicky-v0.1.1.apk")
        )
        assertNull(OtaUpdater.parseSha256ForAsset(sample, "Missing.apk"))
    }
}
