package com.example.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity

/**
 * Keeps a recording running while the screen is off.
 *
 * Android stops the microphone of an app that has gone to the background unless the app has a
 * foreground service of type microphone, and it may freeze the app when the screen goes dark. This
 * service is that foreground service: it shows one notification that says a recording is going on,
 * and it holds a partial wake lock so the processor keeps reading the microphone.
 *
 * It records nothing itself. The recorder that already exists keeps the sound; this only asks
 * Android to leave it alone. Nothing here runs unless a recording has started.
 */
class RecordingKeepAliveService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createChannel()
        try {
            startForeground(NOTIFICATION_ID, buildNotification())
        } catch (_: Throwable) {
        }
        acquireWakeLock()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        releaseWakeLock()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        } catch (_: Throwable) {
        }
        super.onDestroy()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        try {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) != null) return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Recording in progress",
                NotificationManager.IMPORTANCE_LOW
            )
            channel.description = "Stays in the notification shade while a recording is running, so the take keeps going with the screen off."
            channel.setShowBadge(false)
            manager.createNotificationChannel(channel)
        } catch (_: Throwable) {
        }
    }

    private fun buildNotification(): Notification {
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Recording in progress")
            .setContentText("Accessible Studio is recording. The take keeps going while the screen is off.")
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openApp)
        return builder.build()
    }

    private fun acquireWakeLock() {
        if (wakeLock != null) return
        try {
            val power = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            val lock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "AccessibleStudio:Recording")
            lock.setReferenceCounted(false)
            lock.acquire(MAX_WAKE_LOCK_MS)
            wakeLock = lock
        } catch (_: Throwable) {
        }
    }

    private fun releaseWakeLock() {
        val lock = wakeLock ?: return
        wakeLock = null
        try {
            if (lock.isHeld) lock.release()
        } catch (_: Throwable) {
        }
    }

    companion object {
        const val NOTIFICATION_ID = 4211
        private const val CHANNEL_ID = "recording_in_progress"
        private const val MAX_WAKE_LOCK_MS = 12L * 60L * 60L * 1000L

        /** Asks Android to keep the app awake and shows the recording notification. */
        fun start(context: Context) {
            try {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, RecordingKeepAliveService::class.java)
                )
            } catch (_: Throwable) {
            }
        }

        /** Takes the notification away once the take has stopped. */
        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, RecordingKeepAliveService::class.java))
            } catch (_: Throwable) {
            }
        }
    }
}
