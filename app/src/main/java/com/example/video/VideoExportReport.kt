package com.example.video

import android.content.Context
import android.net.Uri
import java.io.File
import kotlin.math.roundToInt

/**
 * A spoken account of what an export produced, read back from the finished file rather than from
 * what was asked for. If the file cannot be read back, the report says that instead of guessing.
 */
object VideoExportReport {

    suspend fun describe(context: Context, file: File): String {
        val size = spokenSize(file.length())
        val meta = runCatching { VideoProcessor(context).inspectVideo(Uri.fromFile(file)) }.getOrNull()
            ?: return "Export finished. Saved ${file.name}, $size. The app could not read the finished file " +
                "back, so its length, picture size and sound are unconfirmed."
        val sound = if (meta.hasAudio) "with sound" else "with no sound track"
        return "Export finished. ${file.name}, ${spokenLength(meta.durationMs)} long, $size, " +
            "${meta.width} by ${meta.height}, $sound."
    }

    fun spokenSize(bytes: Long): String = when {
        bytes <= 0L -> "size unknown"
        bytes >= 1024L * 1024L -> "%.1f megabytes".format(bytes / (1024.0 * 1024.0))
        else -> "%.0f kilobytes".format(bytes / 1024.0)
    }

    fun spokenLength(ms: Long): String {
        val total = (ms / 1000.0).roundToInt().coerceAtLeast(0)
        val minutes = total / 60
        val seconds = total % 60
        return when {
            total == 0 -> "under a second"
            minutes == 0 -> "$seconds seconds"
            seconds == 0 -> "$minutes minutes"
            else -> "$minutes minutes $seconds seconds"
        }
    }
}
