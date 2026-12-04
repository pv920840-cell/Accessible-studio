package com.example.video

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.example.storage.StorageExportManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class VideoToolkitProcessor(private val context: Context) {

    private val videoProcessor = VideoProcessor(context)

    fun inspectDetailedMetadata(uri: Uri): VideoMetadataDetails {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 1280
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 720
            val bitrate = (retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull() ?: 0) / 1000
            val hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO).equals("yes", ignoreCase = true)
            val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE).orEmpty()
            val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST).orEmpty()
            val album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM) ?: "Accessible Studio"
            val sizeBytes = try {
                if (uri.scheme == "file" && uri.path != null) {
                    File(uri.path!!).length()
                } else {
                    context.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize.coerceAtLeast(0L) } ?: 0L
                }
            } catch (_: Throwable) {
                0L
            }
            VideoMetadataDetails(
                durationMs = duration,
                width = width,
                height = height,
                bitrateKbps = bitrate,
                fileSizeBytes = sizeBytes,
                hasAudio = hasAudio,
                title = title,
                artist = artist,
                album = album
            )
        } catch (_: Throwable) {
            VideoMetadataDetails()
        } finally {
            try { retriever.release() } catch (_: Throwable) {}
        }
    }

    suspend fun exportStreamCopyRanges(
        sourceUri: Uri,
        keepRangesMs: List<VideoCutSegment>,
        outputFileName: String,
        formatOption: VideoFormatOption = VideoFormatOption.MP4,
        onProgress: (Float) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val range = keepRangesMs.firstOrNull()
        val settings = VideoEditSettings(
            trimStartMs = range?.startMs ?: 0L,
            trimEndMs = range?.endMs ?: 60_000L,
            speed = 1.0f
        )
        val raw = videoProcessor.exportSingleVideoFile(
            sourceUri = sourceUri,
            settings = settings,
            outputFileName = outputFileName,
            onProgress = onProgress
        )
        val cleanBase = outputFileName.substringBeforeLast('.').ifBlank { "VideoStudio_Copy" }
        val targetName = "$cleanBase.${formatOption.extension}"
        StorageExportManager.saveVideoFile(
            context = context,
            sourceFile = raw,
            targetFileName = targetName,
            mimeType = formatOption.mimeType
        )
    }

    suspend fun extractFrameToPictures(
        sourceUri: Uri,
        timestampMs: Long,
        outputBaseName: String
    ): File = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        val tmpFile = File(context.cacheDir, "${outputBaseName.ifBlank { "frame" }}.jpg")
        try {
            retriever.setDataSource(context, sourceUri)
            val bmp = retriever.getFrameAtTime(timestampMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.frameAtTime
            if (bmp != null) {
                tmpFile.outputStream().use { out ->
                    bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, out)
                }
            } else {
                tmpFile.writeBytes(ByteArray(0))
            }
        } finally {
            try { retriever.release() } catch (_: Throwable) {}
        }
        val saved = StorageExportManager.saveImageOrGifFile(context, tmpFile, "${outputBaseName.ifBlank { "frame" }}.jpg", "image/jpeg")
        tmpFile.delete()
        saved
    }

    suspend fun exportVideoToGif(
        sourceUri: Uri,
        startMs: Long,
        endMs: Long,
        outputBaseName: String,
        fps: Int = 8,
        onProgress: (Float) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        val tmpGif = File(context.cacheDir, "${outputBaseName.ifBlank { "clip" }}.gif")
        val collectedFrames = mutableListOf<android.graphics.Bitmap>()
        try {
            retriever.setDataSource(context, sourceUri)
            val clampedFps = fps.coerceIn(2, 15)
            val delayMs = 1000 / clampedFps
            val duration = (endMs - startMs).coerceIn(500L, 12_000L)
            val stepMs = delayMs.toLong().coerceAtLeast(80L)
            val totalFrames = (duration / stepMs).toInt().coerceIn(2, 60)
            for (i in 0 until totalFrames) {
                val tUs = (startMs + i * stepMs) * 1000L
                val bmp = retriever.getFrameAtTime(tUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (bmp != null) {
                    val scaled = android.graphics.Bitmap.createScaledBitmap(bmp, 320, 180, true)
                    collectedFrames.add(scaled)
                    if (scaled !== bmp) bmp.recycle()
                }
                onProgress(((i + 1).toFloat() / totalFrames.toFloat()) * 0.8f)
            }
            val encoder = AnimatedGifEncoder(delayMs = delayMs, loopCount = 0)
            tmpGif.outputStream().use { fos ->
                encoder.encode(collectedFrames, fos)
            }
            onProgress(1.0f)
        } finally {
            collectedFrames.forEach { if (!it.isRecycled) it.recycle() }
            try { retriever.release() } catch (_: Throwable) {}
        }
        val saved = StorageExportManager.saveImageOrGifFile(context, tmpGif, "${outputBaseName.ifBlank { "clip" }}.gif", "image/gif")
        tmpGif.delete()
        saved
    }
}
