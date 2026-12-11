package app.quicky.mobile

import android.app.Application
import android.os.Environment

class QuickyApplication : Application() {
    lateinit var bondingManager: NetworkBondingManager
        private set
    lateinit var downloadRepository: DownloadRepository
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        bondingManager = NetworkBondingManager(this).apply { startListening() }
        val destDir = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: filesDir
        downloadRepository = DownloadRepository(this, bondingManager, destDir)
    }

    override fun onTerminate() {
        super.onTerminate()
        bondingManager.stopListening()
    }

    companion object {
        lateinit var instance: QuickyApplication
            private set
    }
}
