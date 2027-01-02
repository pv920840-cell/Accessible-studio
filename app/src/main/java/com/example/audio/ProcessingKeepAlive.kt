package com.example.audio

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.ContextCompat

/**
 * Starts and stops the work keep-alive around a long job.
 *
 * A count rather than a flag, because two jobs can overlap - a preview and an export, say - and the
 * notification should stay up until the last of them has finished. Every start is safe: if the
 * service cannot start, the work still runs, it just is not protected, which is exactly what
 * happened before this existed.
 */
object ProcessingKeepAlive {

    private var active = 0
    private var lastLabel: String = ""

    /** Starts the keep-alive for [label], spoken in the notification. */
    @Synchronized
    fun begin(context: Context?, label: String) {
        if (context == null) return
        active++
        lastLabel = label
        if (active > 1) return
        try {
            val intent = Intent(context, ProcessingKeepAliveService::class.java)
                .putExtra(ProcessingKeepAliveService.EXTRA_LABEL, label)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ContextCompat.startForegroundService(context, intent)
            } else {
                context.startService(intent)
            }
        } catch (_: Throwable) {
            // A phone that will not start the service still runs the work in the app process.
        }
    }

    /** Ends one job's keep-alive; the notification goes when the last one ends. */
    @Synchronized
    fun end(context: Context?) {
        if (context == null) return
        if (active > 0) active--
        if (active > 0) return
        try {
            context.stopService(Intent(context, ProcessingKeepAliveService::class.java))
        } catch (_: Throwable) {
        }
    }

    /** The label of the job that is running, for the spoken line when he comes back. */
    @Synchronized
    fun currentLabel(): String = lastLabel
}
