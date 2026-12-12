package app.quicky.mobile

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.*

class DownloadService : Service() {
    companion object {
        const val ACTION_PAUSE = "app.quicky.mobile.ACTION_PAUSE"
        const val ACTION_RESUME = "app.quicky.mobile.ACTION_RESUME"
        const val ACTION_CANCEL = "app.quicky.mobile.ACTION_CANCEL"
    }

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val channelId = "quicky_live_downloads_v2"
    private val notificationId = 1001
    private var stateJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var notificationStartedAtMs: Long = 0L

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val repository = QuickyApplication.instance.downloadRepository
        when (intent?.action) {
            ACTION_PAUSE -> {
                repository.pause()
                return START_NOT_STICKY
            }
            ACTION_RESUME -> {
                repository.resume()
                return START_NOT_STICKY
            }
            ACTION_CANCEL -> {
                repository.cancel()
                releaseLocks()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
        }

        createNotificationChannel()
        if (notificationStartedAtMs == 0L) {
            notificationStartedAtMs = System.currentTimeMillis()
        }

        val initialNotification = buildStateNotification(repository.uiState.value, 0L)
        if (Build.VERSION.SDK_INT >= 36) {
            val nm = getSystemService(NotificationManager::class.java)
            android.util.Log.d(
                "QuickyNowBar",
                "canPostPromoted=${nm?.canPostPromotedNotifications()}, hasPromotable=${initialNotification.hasPromotableCharacteristics()}"
            )
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(notificationId, initialNotification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(notificationId, initialNotification)
        }

        val notificationManager = getSystemService(NotificationManager::class.java)

        stateJob?.cancel()
        stateJob = scope.launch {
            var lastStatus: Status? = null
            var lastNotifyMs = 0L
            repository.uiState.collect { state ->
                when (state.status) {
                    Status.DOWNLOADING -> {
                        acquireLocks()
                        val now = System.currentTimeMillis()
                        if (lastStatus != Status.DOWNLOADING || now - lastNotifyMs >= 500L) {
                            val speedBps = repository.interfaceMetrics.value.values.sumOf { it.speedBps }
                            notificationManager?.notify(notificationId, buildStateNotification(state, speedBps))
                            lastNotifyMs = now
                            lastStatus = Status.DOWNLOADING
                        }
                    }
                    Status.COMPLETED -> {
                        lastStatus = Status.COMPLETED
                        notificationStartedAtMs = 0L
                        releaseLocks()
                        notificationManager?.notify(notificationId, buildStateNotification(state, 0L))
                        stopForeground(STOP_FOREGROUND_DETACH)
                        stopSelf()
                    }
                    Status.PAUSED -> {
                        lastStatus = Status.PAUSED
                        releaseLocks()
                        notificationManager?.notify(notificationId, buildStateNotification(state, 0L))
                    }
                    Status.ERROR -> {
                        lastStatus = Status.ERROR
                        notificationStartedAtMs = 0L
                        releaseLocks()
                        notificationManager?.notify(notificationId, buildStateNotification(state, 0L))
                        stopForeground(STOP_FOREGROUND_DETACH)
                        stopSelf()
                    }
                    Status.IDLE -> {
                        lastStatus = Status.IDLE
                        notificationStartedAtMs = 0L
                        releaseLocks()
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    }
                }
            }
        }

        return START_NOT_STICKY
    }

    private fun acquireLocks() {
        try {
            if (wakeLock == null) {
                val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
                wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "quicky:download_wakelock")?.apply {
                    setReferenceCounted(false)
                }
            }
            if (wakeLock?.isHeld == false) {
                wakeLock?.acquire(4 * 60 * 60 * 1000L)
            }
        } catch (_: Exception) {}

        try {
            if (wifiLock == null) {
                val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                @Suppress("DEPRECATION")
                wifiLock = wm?.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "quicky:download_wifilock")?.apply {
                    setReferenceCounted(false)
                }
            }
            if (wifiLock?.isHeld == false) {
                wifiLock?.acquire()
            }
        } catch (_: Exception) {}
    }

    private fun releaseLocks() {
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        } catch (_: Exception) {}
        try {
            if (wifiLock?.isHeld == true) wifiLock?.release()
        } catch (_: Exception) {}
    }

    private fun actionPendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, DownloadService::class.java).apply { this.action = action }
        return PendingIntent.getService(
            this, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildStateNotification(state: UIState, speedBps: Long): Notification {
        val launchIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this, 0, launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val progressPct = (state.progress * 100).toInt().coerceIn(0, 100)
        val title = state.fileName.ifEmpty { "Quicky Download" }

        val subText = when (state.status) {
            Status.DOWNLOADING -> "$progressPct%"
            Status.PAUSED -> "Paused"
            Status.COMPLETED -> "Completed"
            Status.ERROR -> "Failed"
            Status.IDLE -> null
        }

        val contentText = when (state.status) {
            Status.DOWNLOADING -> {
                val base = if (state.totalBytes > 0) {
                    "${state.totalSpeed} • ${formatBytes(state.downloadedBytes)} / ${formatBytes(state.totalBytes)}"
                } else {
                    "${state.totalSpeed} • ${formatBytes(state.downloadedBytes)}"
                }
                if (state.totalBytes > state.downloadedBytes && speedBps > 0) {
                    val etaSec = (state.totalBytes - state.downloadedBytes) / speedBps
                    "$base • ${formatEta(etaSec)}"
                } else {
                    base
                }
            }
            Status.PAUSED -> {
                if (state.totalBytes > 0) {
                    "$progressPct% • ${formatBytes(state.downloadedBytes)} / ${formatBytes(state.totalBytes)}"
                } else {
                    "Download paused"
                }
            }
            Status.COMPLETED -> "Saved to ${state.savedLocationLabel.ifBlank { "Downloads" }}"
            Status.ERROR -> state.errorMessage ?: "Download failed"
            Status.IDLE -> "Initializing bonded download..."
        }

        val smallIcon = when (state.status) {
            Status.COMPLETED -> android.R.drawable.stat_sys_download_done
            Status.ERROR -> android.R.drawable.stat_notify_error
            else -> android.R.drawable.stat_sys_download
        }

        if (Build.VERSION.SDK_INT >= 36 &&
            (state.status == Status.DOWNLOADING || state.status == Status.PAUSED)
        ) {
            val shortText = if (state.status == Status.PAUSED) "Paused" else "${progressPct}%"
            val fwBuilder = Notification.Builder(this, channelId)
                .setContentTitle(title)
                .setContentText(contentText)
                .setSubText(subText)
                .setSmallIcon(smallIcon)
                .setColor(0xFF0A84FF.toInt())
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setWhen(notificationStartedAtMs.takeIf { it > 0L } ?: System.currentTimeMillis())
                .setShowWhen(true)
                .setContentIntent(pendingIntent)
                .setCategory(Notification.CATEGORY_PROGRESS)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
                .setShortCriticalText(shortText)
                .setStyle(
                    Notification.ProgressStyle()
                        .addProgressSegment(Notification.ProgressStyle.Segment(100))
                        .setProgress(if (state.totalBytes > 0L) progressPct else 0)
                        .setProgressIndeterminate(false)
                        .setStyledByProgress(true)
                )
                .addExtras(Bundle().apply {
                    putBoolean("android.requestPromotedOngoing", true)
                })

            if (state.status == Status.DOWNLOADING) {
                fwBuilder.addAction(
                    Notification.Action.Builder(null, "Pause", actionPendingIntent(ACTION_PAUSE, 1)).build()
                )
            } else {
                fwBuilder.addAction(
                    Notification.Action.Builder(null, "Resume", actionPendingIntent(ACTION_RESUME, 3)).build()
                )
            }
            fwBuilder.addAction(
                Notification.Action.Builder(null, "Cancel", actionPendingIntent(ACTION_CANCEL, 2)).build()
            )
            return fwBuilder.build()
        }

        val builder = NotificationCompat.Builder(this, channelId)
            .setContentTitle(title)
            .setContentText(contentText)
            .setSmallIcon(smallIcon)
            .setColor(0xFF0A84FF.toInt())
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setWhen(notificationStartedAtMs.takeIf { it > 0L } ?: System.currentTimeMillis())
            .setShowWhen(true)
            .setContentIntent(pendingIntent)
            .setOngoing(state.status == Status.DOWNLOADING || state.status == Status.PAUSED)
            .setAutoCancel(state.status == Status.COMPLETED || state.status == Status.ERROR)
            .setOnlyAlertOnce(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)

        if (subText != null) {
            builder.setSubText(subText)
        }

        when (state.status) {
            Status.DOWNLOADING -> {
                builder.setCategory(NotificationCompat.CATEGORY_PROGRESS)
                builder.setProgress(100, progressPct, state.totalBytes <= 0L)
                builder.addExtras(Bundle().apply {
                    putBoolean("android.requestPromotedOngoing", true)
                })
                builder.addAction(0, "Pause", actionPendingIntent(ACTION_PAUSE, 1))
                builder.addAction(0, "Cancel", actionPendingIntent(ACTION_CANCEL, 2))
            }
            Status.PAUSED -> {
                builder.setCategory(NotificationCompat.CATEGORY_PROGRESS)
                if (state.totalBytes > 0L) {
                    builder.setProgress(100, progressPct, false)
                }
                builder.addExtras(Bundle().apply {
                    putBoolean("android.requestPromotedOngoing", true)
                })
                builder.addAction(0, "Resume", actionPendingIntent(ACTION_RESUME, 3))
                builder.addAction(0, "Cancel", actionPendingIntent(ACTION_CANCEL, 2))
            }
            else -> {}
        }

        return builder.build()
    }

    private fun formatBytes(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return "%.1f KB".format(kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return "%.1f MB".format(mb)
        return "%.2f GB".format(mb / 1024.0)
    }

    private fun formatEta(seconds: Long): String = when {
        seconds < 60 -> "${seconds}s left"
        seconds < 3600 -> "${seconds / 60}m ${seconds % 60}s left"
        else -> "${seconds / 3600}h ${(seconds % 3600) / 60}m left"
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val chan = NotificationChannel(channelId, "Live Downloads", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Quicky multi-interface download progress"
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setSound(null, null)
                enableVibration(false)
            }
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(chan)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null
    override fun onDestroy() {
        releaseLocks()
        scope.cancel()
        super.onDestroy()
    }
}
