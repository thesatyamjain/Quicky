package app.quicky.mobile

import android.os.StatFs
import java.io.File
import java.io.IOException

object StorageSafety {
    fun assertSufficientSpace(targetDirectory: File, requiredBytes: Long) {
        val stat = StatFs(targetDirectory.absolutePath)
        val availableBytes = stat.availableBlocksLong * stat.blockSizeLong
        val safeMargin = 100L * 1024 * 1024 

        if (availableBytes < (requiredBytes + safeMargin)) {
            throw IOException(
                "Insufficient storage: requires %.1f MB, available %.1f MB"
                    .format(requiredBytes / (1024f * 1024f), availableBytes / (1024f * 1024f))
            )
        }
    }
}
