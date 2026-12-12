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
        saveToPublicExports: Boolean = true,
        onProgress: (Float) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val cleanBase = outputFileName.substringBeforeLast('.').ifBlank { "VideoStudio_Copy" }
        val targetName = "$cleanBase.${formatOption.extension}"

        val validRanges = keepRangesMs
            .filter { it.endMs > it.startMs }
            .sortedBy { it.startMs }

        if (validRanges.size <= 1) {
            val range = validRanges.firstOrNull()
            val settings = VideoEditSettings(
                trimStartMs = range?.startMs ?: 0L,
                trimEndMs = range?.endMs ?: 60_000L,
                speed = 1.0f
            )
            return@withContext videoProcessor.exportSingleVideoFile(
                sourceUri = sourceUri,
                settings = settings,
                outputFileName = targetName,
                saveToPublicExports = saveToPublicExports,
                onProgress = onProgress
            )
        }

        onProgress(0.05f)
        val stageFile = File(context.cacheDir, "multi_copy_${System.currentTimeMillis()}_$targetName")
        var extractor: android.media.MediaExtractor? = null
        var muxer: android.media.MediaMuxer? = null
        var muxerStarted = false

        try {
            val ext = android.media.MediaExtractor().also { extractor = it }
            ext.setDataSource(context, sourceUri, null)

            var videoTrack = -1
            var audioTrack = -1
            var videoFormat: android.media.MediaFormat? = null
            var audioFormat: android.media.MediaFormat? = null

            for (i in 0 until ext.trackCount) {
                val fmt = ext.getTrackFormat(i)
                val mime = fmt.getString(android.media.MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/") && videoTrack < 0) {
                    videoTrack = i
                    videoFormat = fmt
                } else if (mime.startsWith("audio/") && audioTrack < 0) {
                    audioTrack = i
                    audioFormat = fmt
                }
            }
            if (videoTrack < 0 || videoFormat == null) {
                throw IllegalStateException("No valid video track found for stream copy.")
            }

            val mMuxer = android.media.MediaMuxer(stageFile.absolutePath, android.media.MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = mMuxer
            val muxerVideoTrack = mMuxer.addTrack(videoFormat)
            val muxerAudioTrack = if (audioTrack >= 0 && audioFormat != null) mMuxer.addTrack(audioFormat) else -1
            mMuxer.start()
            muxerStarted = true

            val buffer = java.nio.ByteBuffer.allocate(2 * 1024 * 1024)
            val info = android.media.MediaCodec.BufferInfo()
            var cumulativeOffsetUs = 0L
            var lastVideoOutPtsUs = -1L
            var lastAudioOutPtsUs = -1L

            validRanges.forEachIndexed { idx, seg ->
                val segStartUs = seg.startMs * 1000L
                val segEndUs = seg.endMs * 1000L
                var maxSegDurUs = (segEndUs - segStartUs).coerceAtLeast(33_333L)

                ext.selectTrack(videoTrack)
                ext.seekTo(segStartUs, android.media.MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                var firstVidUs = -1L
                var lastRelVidUs = 0L
                while (true) {
                    buffer.clear()
                    val size = ext.readSampleData(buffer, 0)
                    if (size < 0) break
                    val pts = ext.sampleTime
                    if (pts > segEndUs) break
                    if (pts >= segStartUs) {
                        if (firstVidUs < 0) firstVidUs = pts
                        val rel = (pts - firstVidUs).coerceAtLeast(0L)
                        lastRelVidUs = rel
                        var outPts = (cumulativeOffsetUs + rel).coerceAtLeast(0L)
                        if (outPts <= lastVideoOutPtsUs) outPts = lastVideoOutPtsUs + 1L
                        lastVideoOutPtsUs = outPts
                        info.offset = 0
                        info.size = size
                        info.presentationTimeUs = outPts
                        info.flags = mapExtractorFlagsToBufferFlags(ext.sampleFlags)
                        mMuxer.writeSampleData(muxerVideoTrack, buffer, info)
                    }
                    ext.advance()
                }
                ext.unselectTrack(videoTrack)
                maxSegDurUs = maxOf(maxSegDurUs, lastRelVidUs + 33_333L)

                if (muxerAudioTrack >= 0 && audioTrack >= 0) {
                    ext.selectTrack(audioTrack)
                    ext.seekTo(segStartUs, android.media.MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                    var firstAudUs = -1L
                    while (true) {
                        buffer.clear()
                        val size = ext.readSampleData(buffer, 0)
                        if (size < 0) break
                        val pts = ext.sampleTime
                        if (pts > segEndUs) break
                        if (pts >= segStartUs) {
                            if (firstAudUs < 0) firstAudUs = pts
                            val rel = (pts - firstAudUs).coerceAtLeast(0L)
                            var outPts = (cumulativeOffsetUs + rel).coerceAtLeast(0L)
                            if (outPts <= lastAudioOutPtsUs) outPts = lastAudioOutPtsUs + 1L
                            lastAudioOutPtsUs = outPts
                            info.offset = 0
                            info.size = size
                            info.presentationTimeUs = outPts
                            info.flags = mapExtractorFlagsToBufferFlags(ext.sampleFlags)
                            mMuxer.writeSampleData(muxerAudioTrack, buffer, info)
                        }
                        ext.advance()
                    }
                    ext.unselectTrack(audioTrack)
                }

                cumulativeOffsetUs += maxSegDurUs
                onProgress(0.1f + 0.78f * ((idx + 1).toFloat() / validRanges.size.toFloat()))
            }

            try {
                if (muxerStarted) {
                    mMuxer.stop()
                    muxerStarted = false
                }
            } catch (_: Throwable) {}

            val saved = if (saveToPublicExports) {
                StorageExportManager.saveVideoFile(
                    context = context,
                    sourceFile = stageFile,
                    targetFileName = targetName,
                    mimeType = formatOption.mimeType
                )
            } else {
                stageFile
            }
            onProgress(1.0f)
            saved
        } finally {
            try { if (muxerStarted) muxer?.stop() } catch (_: Throwable) {}
            try { muxer?.release() } catch (_: Throwable) {}
            try { extractor?.release() } catch (_: Throwable) {}
            if (saveToPublicExports) {
                try { if (stageFile.exists()) stageFile.delete() } catch (_: Throwable) {}
            }
        }
    }

    suspend fun mergeVideoClips(
        clipUris: List<Uri>,
        outputFileName: String,
        onProgress: (Float) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val cleanBase = outputFileName.substringBeforeLast('.').ifBlank { "VideoStudio_Merged" }
        val targetName = "$cleanBase.mp4"
        val validUris = clipUris.distinct()
        if (validUris.isEmpty()) throw IllegalStateException("No video clips provided to merge.")
        if (validUris.size == 1) {
            val meta = inspectDetailedMetadata(validUris.first())
            return@withContext videoProcessor.exportSingleVideoFile(
                sourceUri = validUris.first(),
                settings = VideoEditSettings(trimStartMs = 0L, trimEndMs = meta.durationMs.coerceAtLeast(1000L)),
                outputFileName = targetName,
                onProgress = onProgress
            )
        }

        val stageFile = File(context.cacheDir, "merge_${System.currentTimeMillis()}_$targetName")
        try {
            val specs = validUris.map { inspectTrackSpecs(it) }
            val firstSpec = specs.first()
            val canStreamCopyMerge = firstSpec.hasVideo && specs.all { s ->
                s.hasVideo &&
                    s.videoMime == firstSpec.videoMime &&
                    s.width == firstSpec.width &&
                    s.height == firstSpec.height &&
                    s.hasAudio == firstSpec.hasAudio &&
                    (!firstSpec.hasAudio || (
                        s.audioMime == firstSpec.audioMime &&
                            s.sampleRate == firstSpec.sampleRate &&
                            s.channelCount == firstSpec.channelCount
                        ))
            }

            val streamCopiedOk = if (canStreamCopyMerge) {
                tryStreamCopyMerge(validUris, stageFile, onProgress)
            } else {
                false
            }
            if (!streamCopiedOk || !stageFile.exists() || stageFile.length() <= 0L) {
                if (stageFile.exists()) stageFile.delete()
                transcodeMergeClips(validUris, stageFile, onProgress)
            }
            if (!stageFile.exists() || stageFile.length() <= 0L) {
                throw IllegalStateException("Failed to merge selected video clips.")
            }
            val saved = StorageExportManager.saveVideoFile(
                context = context,
                sourceFile = stageFile,
                targetFileName = targetName,
                mimeType = "video/mp4"
            )
            onProgress(1.0f)
            saved
        } finally {
            try { if (stageFile.exists()) stageFile.delete() } catch (_: Throwable) {}
        }
    }

    private data class ClipTrackSpec(
        val hasVideo: Boolean,
        val videoMime: String,
        val width: Int,
        val height: Int,
        val hasAudio: Boolean,
        val audioMime: String,
        val sampleRate: Int,
        val channelCount: Int
    )

    private fun inspectTrackSpecs(uri: Uri): ClipTrackSpec {
        val ext = android.media.MediaExtractor()
        return try {
            ext.setDataSource(context, uri, null)
            var vFmt: android.media.MediaFormat? = null
            var aFmt: android.media.MediaFormat? = null
            for (i in 0 until ext.trackCount) {
                val f = ext.getTrackFormat(i)
                val mime = f.getString(android.media.MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/") && vFmt == null) vFmt = f
                else if (mime.startsWith("audio/") && aFmt == null) aFmt = f
            }
            ClipTrackSpec(
                hasVideo = vFmt != null,
                videoMime = vFmt?.getString(android.media.MediaFormat.KEY_MIME).orEmpty(),
                width = vFmt?.runCatching { getInteger(android.media.MediaFormat.KEY_WIDTH) }?.getOrDefault(0) ?: 0,
                height = vFmt?.runCatching { getInteger(android.media.MediaFormat.KEY_HEIGHT) }?.getOrDefault(0) ?: 0,
                hasAudio = aFmt != null,
                audioMime = aFmt?.getString(android.media.MediaFormat.KEY_MIME).orEmpty(),
                sampleRate = aFmt?.runCatching { getInteger(android.media.MediaFormat.KEY_SAMPLE_RATE) }?.getOrDefault(0) ?: 0,
                channelCount = aFmt?.runCatching { getInteger(android.media.MediaFormat.KEY_CHANNEL_COUNT) }?.getOrDefault(0) ?: 0
            )
        } catch (_: Throwable) {
            ClipTrackSpec(false, "", 0, 0, false, "", 0, 0)
        } finally {
            try { ext.release() } catch (_: Throwable) {}
        }
    }

    private fun tryStreamCopyMerge(
        validUris: List<Uri>,
        stageFile: File,
        onProgress: (Float) -> Unit
    ): Boolean {
        var muxer: android.media.MediaMuxer? = null
        var muxerStarted = false
        return try {
            val mMuxer = android.media.MediaMuxer(stageFile.absolutePath, android.media.MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = mMuxer
            var muxerVideoTrack = -1
            var muxerAudioTrack = -1
            var cumulativeOffsetUs = 0L
            var lastVideoOutPtsUs = -1L
            var lastAudioOutPtsUs = -1L
            val buffer = java.nio.ByteBuffer.allocate(2 * 1024 * 1024)
            val info = android.media.MediaCodec.BufferInfo()

            validUris.forEachIndexed { clipIdx, uri ->
                val ext = android.media.MediaExtractor()
                try {
                    ext.setDataSource(context, uri, null)
                    var vTrack = -1
                    var aTrack = -1
                    var vFmt: android.media.MediaFormat? = null
                    var aFmt: android.media.MediaFormat? = null
                    for (i in 0 until ext.trackCount) {
                        val fmt = ext.getTrackFormat(i)
                        val mime = fmt.getString(android.media.MediaFormat.KEY_MIME).orEmpty()
                        if (mime.startsWith("video/") && vTrack < 0) {
                            vTrack = i; vFmt = fmt
                        } else if (mime.startsWith("audio/") && aTrack < 0) {
                            aTrack = i; aFmt = fmt
                        }
                    }
                    if (!muxerStarted && vTrack >= 0 && vFmt != null) {
                        muxerVideoTrack = mMuxer.addTrack(vFmt)
                        if (aTrack >= 0 && aFmt != null) {
                            muxerAudioTrack = mMuxer.addTrack(aFmt)
                        }
                        mMuxer.start()
                        muxerStarted = true
                    }
                    var clipMaxUs = 33_333L
                    if (vTrack >= 0 && muxerVideoTrack >= 0) {
                        ext.selectTrack(vTrack)
                        var firstV = -1L
                        while (true) {
                            buffer.clear()
                            val sz = ext.readSampleData(buffer, 0)
                            if (sz < 0) break
                            val pts = ext.sampleTime.coerceAtLeast(0L)
                            if (firstV < 0) firstV = pts
                            val rel = (pts - firstV).coerceAtLeast(0L)
                            clipMaxUs = maxOf(clipMaxUs, rel + 33_333L)
                            var outPts = cumulativeOffsetUs + rel
                            if (outPts <= lastVideoOutPtsUs) outPts = lastVideoOutPtsUs + 1L
                            lastVideoOutPtsUs = outPts
                            info.offset = 0
                            info.size = sz
                            info.presentationTimeUs = outPts
                            info.flags = mapExtractorFlagsToBufferFlags(ext.sampleFlags)
                            mMuxer.writeSampleData(muxerVideoTrack, buffer, info)
                            ext.advance()
                        }
                        ext.unselectTrack(vTrack)
                    }
                    if (aTrack >= 0 && muxerAudioTrack >= 0) {
                        ext.selectTrack(aTrack)
                        var firstA = -1L
                        while (true) {
                            buffer.clear()
                            val sz = ext.readSampleData(buffer, 0)
                            if (sz < 0) break
                            val pts = ext.sampleTime.coerceAtLeast(0L)
                            if (firstA < 0) firstA = pts
                            val rel = (pts - firstA).coerceAtLeast(0L)
                            clipMaxUs = maxOf(clipMaxUs, rel + 23_220L)
                            var outPts = cumulativeOffsetUs + rel
                            if (outPts <= lastAudioOutPtsUs) outPts = lastAudioOutPtsUs + 1L
                            lastAudioOutPtsUs = outPts
                            info.offset = 0
                            info.size = sz
                            info.presentationTimeUs = outPts
                            info.flags = mapExtractorFlagsToBufferFlags(ext.sampleFlags)
                            mMuxer.writeSampleData(muxerAudioTrack, buffer, info)
                            ext.advance()
                        }
                        ext.unselectTrack(aTrack)
                    }
                    cumulativeOffsetUs += clipMaxUs
                } finally {
                    try { ext.release() } catch (_: Throwable) {}
                }
                onProgress(0.1f + 0.8f * ((clipIdx + 1).toFloat() / validUris.size.toFloat()))
            }

            if (muxerStarted) {
                mMuxer.stop()
                muxerStarted = false
            }
            stageFile.exists() && stageFile.length() > 0L
        } catch (_: Throwable) {
            false
        } finally {
            try { if (muxerStarted) muxer?.stop() } catch (_: Throwable) {}
            try { muxer?.release() } catch (_: Throwable) {}
        }
    }

    private suspend fun transcodeMergeClips(
        clipUris: List<Uri>,
        outFile: File,
        onProgress: (Float) -> Unit
    ) {
        val firstMeta = inspectDetailedMetadata(clipUris.first())
        val width = (firstMeta.width.coerceIn(320, 1280)) and 1.inv()
        val height = (firstMeta.height.coerceIn(240, 1280)) and 1.inv()
        val fps = 24
        val mixer = VideoAudioMixer(context)
        val audioSr = mixer.sampleRate

        val videoOnlyFile = File(context.cacheDir, "merge_vonly_${System.currentTimeMillis()}.mp4")
        val audioTempFile = File(context.cacheDir, "merge_aud_${System.currentTimeMillis()}.m4a")
        val rawAudioPcmFile = File(context.cacheDir, "merge_aud_${System.currentTimeMillis()}.pcm")
        var codec: android.media.MediaCodec? = null
        var surface: android.view.Surface? = null
        var muxer: android.media.MediaMuxer? = null
        var muxerStarted = false
        var totalAudioSamples = 0
        var anyAudioFound = false

        try {
            val format = android.media.MediaFormat.createVideoFormat(android.media.MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(android.media.MediaFormat.KEY_COLOR_FORMAT, android.media.MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(android.media.MediaFormat.KEY_BIT_RATE, 2_800_000)
                setInteger(android.media.MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(android.media.MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            val enc = android.media.MediaCodec.createEncoderByType(android.media.MediaFormat.MIMETYPE_VIDEO_AVC).also { codec = it }
            enc.configure(format, null, null, android.media.MediaCodec.CONFIGURE_FLAG_ENCODE)
            val inputSurface = enc.createInputSurface().also { surface = it }
            enc.start()

            val mMuxer = android.media.MediaMuxer(videoOnlyFile.absolutePath, android.media.MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4).also { muxer = it }
            var trackIndex = -1
            val info = android.media.MediaCodec.BufferInfo()
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
            var encodedFrames = 0

            fun drain(endOfStream: Boolean) {
                if (endOfStream) enc.signalEndOfInputStream()
                var idleGuard = 0
                while (idleGuard < 400) {
                    val outIdx = enc.dequeueOutputBuffer(info, if (endOfStream) 10_000L else 0L)
                    when {
                        outIdx == android.media.MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            idleGuard = 0
                            if (!muxerStarted) {
                                trackIndex = mMuxer.addTrack(enc.outputFormat)
                                mMuxer.start()
                                muxerStarted = true
                            }
                        }
                        outIdx >= 0 -> {
                            idleGuard = 0
                            val outBuf = enc.getOutputBuffer(outIdx)
                            if (outBuf != null && (info.flags and android.media.MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && info.size > 0 && muxerStarted) {
                                outBuf.position(info.offset)
                                outBuf.limit(info.offset + info.size)
                                mMuxer.writeSampleData(trackIndex, outBuf, info)
                            }
                            enc.releaseOutputBuffer(outIdx, false)
                            if ((info.flags and android.media.MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                        }
                        else -> if (!endOfStream) break else idleGuard++
                    }
                }
            }

            java.io.BufferedOutputStream(rawAudioPcmFile.outputStream(), 16 * 1024).use { rawAudOut ->
                val writeChunkBuf = ByteArray(2048 * 2)
                clipUris.forEachIndexed { clipIdx, uri ->
                    val clipMeta = inspectDetailedMetadata(uri)
                    val clipDurMs = clipMeta.durationMs.coerceIn(300L, 120_000L)
                    val clipFrames = ((clipDurMs / 1000.0) * fps).toInt().coerceIn(4, fps * 120)
                    val targetAudioSamples = ((clipFrames.toDouble() / fps.toDouble()) * audioSr).toInt().coerceAtLeast(1)

                    // Stream clip audio to raw temp PCM file so decoded arrays release before bitmap/surface rendering
                    run {
                        val decodedAudio = try {
                            if (clipMeta.hasAudio) mixer.decodeUriToPcm(uri) else ShortArray(0)
                        } catch (_: Throwable) { ShortArray(0) }
                        if (decodedAudio.isNotEmpty()) anyAudioFound = true
                        var written = 0
                        while (written < targetAudioSamples) {
                            val count = minOf(2048, targetAudioSamples - written)
                            var bIdx = 0
                            for (k in 0 until count) {
                                val sIdx = written + k
                                val s = if (sIdx < decodedAudio.size) decodedAudio[sIdx].toInt() else 0
                                writeChunkBuf[bIdx++] = (s and 0xFF).toByte()
                                writeChunkBuf[bIdx++] = ((s shr 8) and 0xFF).toByte()
                            }
                            rawAudOut.write(writeChunkBuf, 0, count * 2)
                            written += count
                        }
                        totalAudioSamples += targetAudioSamples
                    }

                    val retriever = MediaMetadataRetriever()
                    var lastBucket = -1L
                    var cachedBmp: android.graphics.Bitmap? = null
                    try {
                        retriever.setDataSource(context, uri)
                        for (f in 0 until clipFrames) {
                            val tMs = ((f.toDouble() / fps.toDouble()) * 1000.0).toLong().coerceIn(0L, clipDurMs)
                            val bucket = (tMs / 40L) * 40L
                            if (cachedBmp == null || bucket != lastBucket) {
                                val fetched = retriever.getFrameAtTime(tMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                                    ?: retriever.frameAtTime
                                if (fetched != null) {
                                    if (cachedBmp != null && cachedBmp !== fetched && !cachedBmp.isRecycled) {
                                        cachedBmp.recycle()
                                    }
                                    cachedBmp = fetched
                                    lastBucket = bucket
                                }
                            }
                            val canvas = inputSurface.lockCanvas(null)
                            try {
                                canvas.drawColor(android.graphics.Color.BLACK)
                                val bmp = cachedBmp
                                if (bmp != null && !bmp.isRecycled) {
                                    val scale = minOf(width.toFloat() / bmp.width.coerceAtLeast(1), height.toFloat() / bmp.height.coerceAtLeast(1))
                                    val dw = bmp.width * scale
                                    val dh = bmp.height * scale
                                    val left = (width - dw) / 2f
                                    val top = (height - dh) / 2f
                                    canvas.drawBitmap(bmp, null, android.graphics.RectF(left, top, left + dw, top + dh), paint)
                                }
                            } finally {
                                inputSurface.unlockCanvasAndPost(canvas)
                            }
                            drain(false)
                            encodedFrames++
                        }
                    } finally {
                        try { cachedBmp?.let { if (!it.isRecycled) it.recycle() } } catch (_: Throwable) {}
                        try { retriever.release() } catch (_: Throwable) {}
                    }
                    onProgress(0.1f + 0.72f * ((clipIdx + 1).toFloat() / clipUris.size.toFloat()))
                }
                rawAudOut.flush()
            }

            drain(true)
            if (muxerStarted) {
                try { mMuxer.stop(); muxerStarted = false } catch (_: Throwable) {}
            }

            if (anyAudioFound && totalAudioSamples > 0) {
                val encOk = mixer.encodeRawPcmFileToM4a(rawAudioPcmFile, totalAudioSamples, audioTempFile)
                if (encOk && audioTempFile.exists() && audioTempFile.length() > 0L) {
                    muxVideoAndAudioTracks(videoOnlyFile, audioTempFile, outFile)
                }
            }
            if (!outFile.exists() || outFile.length() <= 0L) {
                if (videoOnlyFile.exists() && videoOnlyFile.length() > 0L) {
                    videoOnlyFile.copyTo(outFile, overwrite = true)
                }
            }
            onProgress(0.92f)
        } finally {
            try { if (muxerStarted) muxer?.stop() } catch (_: Throwable) {}
            try { muxer?.release() } catch (_: Throwable) {}
            try { codec?.stop() } catch (_: Throwable) {}
            try { codec?.release() } catch (_: Throwable) {}
            try { surface?.release() } catch (_: Throwable) {}
            try { if (videoOnlyFile.exists()) videoOnlyFile.delete() } catch (_: Throwable) {}
            try { if (audioTempFile.exists()) audioTempFile.delete() } catch (_: Throwable) {}
            try { if (rawAudioPcmFile.exists()) rawAudioPcmFile.delete() } catch (_: Throwable) {}
        }
    }

    suspend fun extractFrameToPictures(
        sourceUri: Uri,
        timestampMs: Long,
        outputBaseName: String
    ): File = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        val tmpFile = File(context.cacheDir, "${outputBaseName.ifBlank { "frame" }}_${System.currentTimeMillis()}.jpg")
        var bmp: android.graphics.Bitmap? = null
        try {
            retriever.setDataSource(context, sourceUri)
            bmp = retriever.getFrameAtTime(timestampMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.frameAtTime
            if (bmp == null) {
                throw IllegalStateException("Could not decode a video frame at this position.")
            }
            tmpFile.outputStream().use { out ->
                bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, out)
            }
            StorageExportManager.saveImageOrGifFile(context, tmpFile, "${outputBaseName.ifBlank { "frame" }}.jpg", "image/jpeg")
        } finally {
            try { bmp?.recycle() } catch (_: Throwable) {}
            try { retriever.release() } catch (_: Throwable) {}
            try { if (tmpFile.exists()) tmpFile.delete() } catch (_: Throwable) {}
        }
    }

    suspend fun generateBlankVideoClip(
        durationSec: Int = 5
    ): File = withContext(Dispatchers.IO) {
        videoProcessor.generateDemoVideoClip(
            settings = VideoEditSettings(),
            durationSec = durationSec.coerceIn(1, 30),
            onProgress = {}
        )
    }

    suspend fun createSlideshowVideo(
        imageUris: List<Uri>,
        secPerSlide: Int,
        musicUri: Uri?,
        outputBaseName: String,
        onProgress: (Float) -> Unit
    ): File = withContext(Dispatchers.IO) {
        if (imageUris.isEmpty()) throw IllegalStateException("Select at least one image for slideshow.")
        val width = 1280
        val height = 720
        val fps = 24
        val cleanBase = outputBaseName.substringBeforeLast('.').ifBlank { "Slideshow_${System.currentTimeMillis()}" }
        val targetName = "$cleanBase.mp4"
        val videoOnlyFile = File(context.cacheDir, "slideshow_v_${System.currentTimeMillis()}.mp4")
        val finalStageFile = File(context.cacheDir, "slideshow_f_${System.currentTimeMillis()}.mp4")
        val musicTempFile = File(context.cacheDir, "slideshow_a_${System.currentTimeMillis()}.m4a")
        var codec: android.media.MediaCodec? = null
        var surface: android.view.Surface? = null
        var muxer: android.media.MediaMuxer? = null
        var muxerStarted = false

        try {
            val mime = android.media.MediaFormat.MIMETYPE_VIDEO_AVC
            val format = android.media.MediaFormat.createVideoFormat(mime, width, height).apply {
                setInteger(android.media.MediaFormat.KEY_COLOR_FORMAT, android.media.MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(android.media.MediaFormat.KEY_BIT_RATE, 2_500_000)
                setInteger(android.media.MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(android.media.MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            val enc = android.media.MediaCodec.createEncoderByType(mime).also { codec = it }
            enc.configure(format, null, null, android.media.MediaCodec.CONFIGURE_FLAG_ENCODE)
            val inputSurface = enc.createInputSurface().also { surface = it }
            enc.start()

            val mMuxer = android.media.MediaMuxer(videoOnlyFile.absolutePath, android.media.MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = mMuxer
            var trackIndex = -1
            val info = android.media.MediaCodec.BufferInfo()
            val framesPerSlide = (secPerSlide.coerceIn(1, 15) * fps)
            val totalFrames = imageUris.size * framesPerSlide
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
            var frameIndex = 0

            fun drain(endOfStream: Boolean) {
                if (endOfStream) enc.signalEndOfInputStream()
                var idleGuard = 0
                while (idleGuard < 400) {
                    val outIdx = enc.dequeueOutputBuffer(info, if (endOfStream) 10_000L else 0L)
                    when {
                        outIdx == android.media.MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            idleGuard = 0
                            if (!muxerStarted) {
                                trackIndex = mMuxer.addTrack(enc.outputFormat)
                                mMuxer.start()
                                muxerStarted = true
                            }
                        }
                        outIdx >= 0 -> {
                            idleGuard = 0
                            val outBuf = enc.getOutputBuffer(outIdx)
                            if (outBuf != null && (info.flags and android.media.MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && info.size > 0 && muxerStarted) {
                                outBuf.position(info.offset)
                                outBuf.limit(info.offset + info.size)
                                mMuxer.writeSampleData(trackIndex, outBuf, info)
                            }
                            enc.releaseOutputBuffer(outIdx, false)
                            if ((info.flags and android.media.MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                        }
                        else -> if (!endOfStream) break else idleGuard++
                    }
                }
            }

            for ((idx, uri) in imageUris.withIndex()) {
                val decodedBmp = try {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        android.graphics.BitmapFactory.decodeStream(stream)
                    }
                } catch (_: Throwable) { null }
                val slideBmp = if (decodedBmp != null) {
                    val scaled = android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888)
                    val c = android.graphics.Canvas(scaled)
                    c.drawColor(android.graphics.Color.BLACK)
                    val scale = minOf(width.toFloat() / decodedBmp.width.coerceAtLeast(1), height.toFloat() / decodedBmp.height.coerceAtLeast(1))
                    val dw = decodedBmp.width * scale
                    val dh = decodedBmp.height * scale
                    val left = (width - dw) / 2f
                    val top = (height - dh) / 2f
                    c.drawBitmap(decodedBmp, null, android.graphics.RectF(left, top, left + dw, top + dh), paint)
                    decodedBmp.recycle()
                    scaled
                } else {
                    android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888).apply {
                        eraseColor(android.graphics.Color.DKGRAY)
                    }
                }
                try {
                    repeat(framesPerSlide) {
                        val canvas = inputSurface.lockCanvas(null)
                        try {
                            canvas.drawBitmap(slideBmp, 0f, 0f, null)
                        } finally {
                            inputSurface.unlockCanvasAndPost(canvas)
                        }
                        drain(false)
                        frameIndex++
                        if (frameIndex % 6 == 0) {
                            onProgress((frameIndex.toFloat() / totalFrames.coerceAtLeast(1).toFloat()) * 0.8f)
                        }
                    }
                } finally {
                    if (!slideBmp.isRecycled) slideBmp.recycle()
                }
                onProgress(((idx + 1).toFloat() / imageUris.size.toFloat()) * 0.8f)
            }
            drain(true)
            if (muxerStarted) {
                try { mMuxer.stop(); muxerStarted = false } catch (_: Throwable) {}
            }

            var outputSource = videoOnlyFile
            if (musicUri != null) {
                val totalMs = imageUris.size * secPerSlide.coerceIn(1, 15) * 1000L
                val mixer = VideoAudioMixer(context)
                val musicPcm = mixer.decodeUriToPcm(musicUri)
                if (musicPcm.isNotEmpty()) {
                    val targetSamples = ((totalMs / 1000.0) * 44100).toInt().coerceAtLeast(1)
                    val slidePcmTemp = File(context.cacheDir, "slide_pcm_${System.currentTimeMillis()}.pcm")
                    try {
                        java.io.BufferedOutputStream(java.io.FileOutputStream(slidePcmTemp), 16384).use { bos ->
                            val byteBuf = ByteArray(16384 * 2)
                            var written = 0
                            while (written < targetSamples) {
                                val chunk = minOf(16384, targetSamples - written)
                                for (k in 0 until chunk) {
                                    val v = musicPcm[(written + k) % musicPcm.size].toInt()
                                    byteBuf[k * 2] = (v and 0xFF).toByte()
                                    byteBuf[k * 2 + 1] = ((v ushr 8) and 0xFF).toByte()
                                }
                                bos.write(byteBuf, 0, chunk * 2)
                                written += chunk
                            }
                            bos.flush()
                        }
                        val encodedOk = mixer.encodeRawPcmFileToM4a(slidePcmTemp, targetSamples, musicTempFile)
                        if (encodedOk && musicTempFile.exists() && musicTempFile.length() > 0L) {
                            muxVideoAndAudioTracks(videoOnlyFile, musicTempFile, finalStageFile)
                            if (finalStageFile.exists() && finalStageFile.length() > 0L) {
                                outputSource = finalStageFile
                            }
                        }
                    } finally {
                        try { if (slidePcmTemp.exists()) slidePcmTemp.delete() } catch (_: Throwable) {}
                    }
                }
            }
            onProgress(0.95f)
            val saved = StorageExportManager.saveVideoFile(
                context = context,
                sourceFile = outputSource,
                targetFileName = targetName,
                mimeType = "video/mp4"
            )
            onProgress(1.0f)
            saved
        } finally {
            try { if (muxerStarted) muxer?.stop() } catch (_: Throwable) {}
            try { muxer?.release() } catch (_: Throwable) {}
            try { codec?.stop() } catch (_: Throwable) {}
            try { codec?.release() } catch (_: Throwable) {}
            try { surface?.release() } catch (_: Throwable) {}
            try { if (videoOnlyFile.exists()) videoOnlyFile.delete() } catch (_: Throwable) {}
            try { if (finalStageFile.exists()) finalStageFile.delete() } catch (_: Throwable) {}
            try { if (musicTempFile.exists()) musicTempFile.delete() } catch (_: Throwable) {}
        }
    }

    private fun muxVideoAndAudioTracks(videoFile: File, audioFile: File, outFile: File) {
        val vExt = android.media.MediaExtractor()
        val aExt = android.media.MediaExtractor()
        var muxer: android.media.MediaMuxer? = null
        var muxerStarted = false
        try {
            vExt.setDataSource(videoFile.absolutePath)
            aExt.setDataSource(audioFile.absolutePath)
            var vTrack = -1
            var vFmt: android.media.MediaFormat? = null
            for (i in 0 until vExt.trackCount) {
                val f = vExt.getTrackFormat(i)
                if (f.getString(android.media.MediaFormat.KEY_MIME)?.startsWith("video/") == true) {
                    vTrack = i; vFmt = f; break
                }
            }
            var aTrack = -1
            var aFmt: android.media.MediaFormat? = null
            for (i in 0 until aExt.trackCount) {
                val f = aExt.getTrackFormat(i)
                if (f.getString(android.media.MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                    aTrack = i; aFmt = f; break
                }
            }
            if (vTrack < 0 || vFmt == null) return
            val m = android.media.MediaMuxer(outFile.absolutePath, android.media.MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = m
            val outV = m.addTrack(vFmt)
            val outA = if (aTrack >= 0 && aFmt != null) m.addTrack(aFmt) else -1
            m.start()
            muxerStarted = true
            val buf = java.nio.ByteBuffer.allocate(1024 * 1024)
            val info = android.media.MediaCodec.BufferInfo()
            vExt.selectTrack(vTrack)
            var lastVidPtsUs = -1L
            while (true) {
                buf.clear()
                val sz = vExt.readSampleData(buf, 0)
                if (sz < 0) break
                var ptsUs = vExt.sampleTime.coerceAtLeast(0L)
                if (ptsUs <= lastVidPtsUs) ptsUs = lastVidPtsUs + 1L
                lastVidPtsUs = ptsUs
                info.offset = 0; info.size = sz
                info.presentationTimeUs = ptsUs
                info.flags = mapExtractorFlagsToBufferFlags(vExt.sampleFlags)
                m.writeSampleData(outV, buf, info)
                vExt.advance()
            }
            if (outA >= 0 && aTrack >= 0) {
                aExt.selectTrack(aTrack)
                var lastAudPtsUs = -1L
                while (true) {
                    buf.clear()
                    val sz = aExt.readSampleData(buf, 0)
                    if (sz < 0) break
                    var ptsUs = aExt.sampleTime.coerceAtLeast(0L)
                    if (ptsUs <= lastAudPtsUs) ptsUs = lastAudPtsUs + 1L
                    lastAudPtsUs = ptsUs
                    info.offset = 0; info.size = sz
                    info.presentationTimeUs = ptsUs
                    info.flags = mapExtractorFlagsToBufferFlags(aExt.sampleFlags)
                    m.writeSampleData(outA, buf, info)
                    aExt.advance()
                }
            }
            if (muxerStarted) {
                m.stop()
                muxerStarted = false
            }
        } finally {
            try { if (muxerStarted) muxer?.stop() } catch (_: Throwable) {}
            try { muxer?.release() } catch (_: Throwable) {}
            try { vExt.release() } catch (_: Throwable) {}
            try { aExt.release() } catch (_: Throwable) {}
        }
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
        var framesWritten = 0
        try {
            retriever.setDataSource(context, sourceUri)
            val clampedFps = fps.coerceIn(2, 15)
            val delayMs = 1000 / clampedFps
            val safeStart = startMs.coerceAtLeast(0L)
            val safeEnd = endMs.coerceAtLeast(safeStart + 500L)
            val duration = (safeEnd - safeStart).coerceIn(500L, 12_000L)
            val stepMs = delayMs.toLong().coerceAtLeast(80L)
            val totalFrames = (duration / stepMs).toInt().coerceIn(2, 60)
            val encoder = AnimatedGifEncoder(delayMs = delayMs, loopCount = 0)
            tmpGif.outputStream().buffered(16 * 1024).use { fos ->
                val session = encoder.startStream(320, 180, fos)
                for (i in 0 until totalFrames) {
                    val tUs = (safeStart + i * stepMs) * 1000L
                    val bmp = retriever.getFrameAtTime(tUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    if (bmp != null) {
                        val scaled = android.graphics.Bitmap.createScaledBitmap(bmp, 320, 180, true)
                        if (scaled !== bmp) bmp.recycle()
                        try {
                            session.addFrame(scaled)
                            framesWritten++
                        } finally {
                            if (!scaled.isRecycled) scaled.recycle()
                        }
                    }
                    onProgress(((i + 1).toFloat() / totalFrames.toFloat()) * 0.85f)
                }
                if (framesWritten == 0) {
                    val fallbackBmp = retriever.getFrameAtTime(safeStart * 1000L) ?: retriever.frameAtTime
                    if (fallbackBmp != null) {
                        val scaled = android.graphics.Bitmap.createScaledBitmap(fallbackBmp, 320, 180, true)
                        if (scaled !== fallbackBmp) fallbackBmp.recycle()
                        try {
                            session.addFrame(scaled)
                            framesWritten++
                        } finally {
                            if (!scaled.isRecycled) scaled.recycle()
                        }
                    }
                }
                if (framesWritten == 0) {
                    throw IllegalStateException("Could not decode video frames for GIF export.")
                }
                session.finish()
            }
            onProgress(1.0f)
            StorageExportManager.saveImageOrGifFile(context, tmpGif, "${outputBaseName.ifBlank { "clip" }}.gif", "image/gif")
        } finally {
            try { retriever.release() } catch (_: Throwable) {}
            try { if (tmpGif.exists()) tmpGif.delete() } catch (_: Throwable) {}
        }
    }
}
