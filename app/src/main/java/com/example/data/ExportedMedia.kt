package com.example.data

import android.net.Uri

data class ExportedMedia(
    val id: String,
    val title: String,
    val filePath: String,
    val contentUri: Uri? = null,
    val isVideo: Boolean = false,
    val durationMillis: Long = 0L,
    val fileSizeBytes: Long = 0L,
    val createdAtMillis: Long = System.currentTimeMillis()
) {
    val durationFormatted: String
        get() {
            val totalSec = (durationMillis / 1000).coerceAtLeast(0L)
            val mins = totalSec / 60
            val secs = totalSec % 60
            return String.format("%d:%02d", mins, secs)
        }

    val durationSpoken: String
        get() {
            val sec = (durationMillis / 1000).coerceAtLeast(0L)
            return if (sec < 60) "$sec seconds" else "${sec / 60} minutes and ${sec % 60} seconds"
        }

    val sizeFormatted: String
        get() {
            if (fileSizeBytes < 1024) return "$fileSizeBytes B"
            if (fileSizeBytes < 1024 * 1024) return "${(fileSizeBytes / 1024)} KB"
            return String.format("%.1f MB", fileSizeBytes.toDouble() / (1024.0 * 1024.0))
        }
}
