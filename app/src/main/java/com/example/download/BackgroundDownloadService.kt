package com.example.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.data.DownloadQueueController
import com.example.data.DownloadQueueSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class BackgroundDownloadService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observerJob: Job? = null
    private var lastNotifyMs: Long = 0L
    private var lastSummaryKey: String = ""

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        startForegroundSafely(buildSummaryNotification(DownloadQueueController.getInstance(applicationContext).snapshot.value))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val controller = DownloadQueueController.getInstance(applicationContext)
        controller.ensureInitialized()
        val snap = controller.snapshot.value
        startForegroundSafely(buildSummaryNotification(snap))

        if (observerJob == null || observerJob?.isActive != true) {
            observerJob = serviceScope.launch {
                controller.snapshot.collectLatest { current ->
                    if (!current.hasRunningOrQueuedWork) {
                        ServiceCompat.stopForeground(
                            this@BackgroundDownloadService,
                            ServiceCompat.STOP_FOREGROUND_REMOVE
                        )
                        stopSelf()
                    } else {
                        updateNotificationThrottled(current)
                    }
                }
            }
        }
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Intentionally do NOT cancel queued/active downloads when user swipes app away.
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        observerJob?.cancel()
        observerJob = null
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "Video Downloads",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Background download progress for Zing Player HD"
                }
                nm.createNotificationChannel(ch)
            }
        }
    }

    private fun startForegroundSafely(notification: Notification) {
        runCatching {
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                0
            }
            ServiceCompat.startForeground(this, SERVICE_NOTIFICATION_ID, notification, fgsType)
        }
    }

    private fun updateNotificationThrottled(snap: DownloadQueueSnapshot) {
        val activeItems = snap.activeDownloads.filter { !it.isPaused && !it.isFailed }
        val activeNow = activeItems.firstOrNull { !it.isQueued } ?: activeItems.firstOrNull()
        val key = "${activeItems.size}|${activeNow?.id}|${activeNow?.percent}|${activeNow?.isWaitingNetwork}"
        val now = android.os.SystemClock.elapsedRealtime()
        if (key == lastSummaryKey && (now - lastNotifyMs) < 900L) return
        if ((now - lastNotifyMs) < 600L && activeNow != null && activeNow.percent < 100) return
        lastSummaryKey = key
        lastNotifyMs = now

        runCatching {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            nm.notify(SERVICE_NOTIFICATION_ID, buildSummaryNotification(snap))
        }
    }

    private fun buildSummaryNotification(snap: DownloadQueueSnapshot): Notification {
        val remaining = snap.activeDownloads.filter { !it.isPaused && !it.isFailed }
        val current = remaining.firstOrNull { !it.isQueued } ?: remaining.firstOrNull()
        val title = when {
            remaining.size > 1 -> "Downloading ${remaining.size} items in background"
            current != null -> current.title
            else -> "Zing Player HD Downloads"
        }
        val text = when {
            current == null -> "Managing download queue..."
            current.isWaitingNetwork -> current.statusText
            current.isQueued -> "Queued (${remaining.size} remaining)..."
            else -> current.statusText
        }
        val progress = current?.percent?.coerceIn(0, 100) ?: 0
        val indeterminate = current == null || current.isQueued || current.isWaitingNetwork || progress <= 0

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(text)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setContentIntent(contentPendingIntent)
            .setProgress(100, progress, indeterminate)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "zing_video_downloads"
        private const val SERVICE_NOTIFICATION_ID = 4206

        fun startIfNeeded(context: Context) {
            runCatching {
                val intent = Intent(context.applicationContext, BackgroundDownloadService::class.java)
                ContextCompat.startForegroundService(context.applicationContext, intent)
            }
        }
    }
}
