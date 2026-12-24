package io.katastack.portal.service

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
import io.katastack.portal.R

/**
 * Optional low-priority foreground service that keeps the process prioritized while the user
 * has live keep-alive WebView sessions running in background. Strictly opt-in via AppSettings
 * and automatically stops when active session count drops to 0.
 */
class KeepAliveForegroundService : Service() {

    companion object {
        const val CHANNEL_ID = "kata_portal_keep_alive"
        const val NOTIFICATION_ID = 1109

        private const val ACTION_UPDATE = "io.katastack.portal.action.KEEP_ALIVE_UPDATE"
        private const val ACTION_STOP = "io.katastack.portal.action.KEEP_ALIVE_STOP"
        private const val EXTRA_ACTIVE_COUNT = "extra_active_count"
        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_TEXT = "extra_text"

        fun sync(
            context: Context,
            enabled: Boolean,
            activeSessionCount: Int,
            title: String? = null,
            contentText: String? = null,
        ) {
            val appCtx = context.applicationContext
            if (!enabled || activeSessionCount <= 0) {
                stop(appCtx)
                return
            }
            val intent = Intent(appCtx, KeepAliveForegroundService::class.java).apply {
                action = ACTION_UPDATE
                putExtra(EXTRA_ACTIVE_COUNT, activeSessionCount)
                if (!title.isNullOrBlank()) putExtra(EXTRA_TITLE, title)
                if (!contentText.isNullOrBlank()) putExtra(EXTRA_TEXT, contentText)
            }
            runCatching {
                ContextCompat.startForegroundService(appCtx, intent)
            }
        }

        fun stop(context: Context) {
            val appCtx = context.applicationContext
            runCatching {
                appCtx.stopService(Intent(appCtx, KeepAliveForegroundService::class.java))
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }

        val count = intent?.getIntExtra(EXTRA_ACTIVE_COUNT, 0) ?: 0
        if (count <= 0) {
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }

        ensureNotificationChannel()
        val title = intent?.getStringExtra(EXTRA_TITLE)
            ?.takeIf { it.isNotBlank() }
            ?: getString(R.string.keep_alive_notif_title)
        val text = intent?.getStringExtra(EXTRA_TEXT)
            ?.takeIf { it.isNotBlank() }
            ?: getString(R.string.keep_alive_notif_text, count)

        val notification = buildNotification(title, text)
        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }

        runCatching {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, serviceType)
        }.onFailure {
            stopSelf()
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopForegroundCompat()
        super.onDestroy()
    }

    private fun stopForegroundCompat() {
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
    }

    private fun ensureNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.keep_alive_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.keep_alive_channel_desc)
            setShowBadge(false)
            enableLights(false)
            enableVibration(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(title: String, text: String): Notification {
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)?.apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntentFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val contentIntent = launchIntent?.let {
            PendingIntent.getActivity(this, 0, it, pendingIntentFlags)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .apply {
                if (contentIntent != null) setContentIntent(contentIntent)
            }
            .build()
    }
}
