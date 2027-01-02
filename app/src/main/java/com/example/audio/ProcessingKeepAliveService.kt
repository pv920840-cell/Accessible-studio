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
 * Keeps a long job running while the screen is off or the app is in the background.
 *
 * Every long tool - a one-press chain, an effect on a long recording, separation, an export - runs
 * in a coroutine owned by the workspace screen. Android is free to freeze or kill a cached process,
 * and without a wake lock the processor may sleep in the middle of the work, so the job could stop
 * with nothing said and look like a button that did nothing.
 *
 * This service is what the recorder already has, for work instead of recording: one notification
 * that says which step is running, and a partial wake lock for as long as it lasts. It processes
 * nothing itself; [ProcessingKeepAlive] starts it around a job and stops it when the job ends.
 */
class ProcessingKeepAliveService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val label = intent?.getStringExtra(EXTRA_LABEL)?.takeIf { it.isNotBlank() } ?: "Working on your recording"
        createChannel()
        try {
            startForeground(NOTIFICATION_ID, buildNotification(label))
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
                "Work in progress",
                NotificationManager.IMPORTANCE_LOW
            )
            channel.description = "Stays in the notification shade while a long job is running, so it keeps going with the screen off."
            channel.setShowBadge(false)
            manager.createNotificationChannel(channel)
        } catch (_: Throwable) {
        }
    }

    private fun buildNotification(label: String): Notification {
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(label)
            .setContentText("Accessible Studio is working on your recording. It keeps going while the screen is off.")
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
            val lock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "AccessibleStudio:Processing")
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
        const val NOTIFICATION_ID = 4212
        const val EXTRA_LABEL = "label"
        private const val CHANNEL_ID = "work_in_progress"
        private const val MAX_WAKE_LOCK_MS = 6L * 60L * 60L * 1000L
    }
}
