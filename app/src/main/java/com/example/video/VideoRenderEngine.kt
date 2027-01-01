package com.example.video

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import com.example.audio.StudioAudioProcessor
import com.example.audio.StudioVoiceChain
import com.example.audio.StudioVoiceSettings
import com.example.storage.StorageExportManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.roundToInt

/** True when the clip uses a speed ramp instead of one constant speed. */
val FullRenderRequest.hasSpeedRamp: Boolean
    get() = abs(speedRampStart - 1f) >= 0.03f || abs(speedRampEnd - 1f) >= 0.03f

data class FullRenderRequest(
    val sourceUri: Uri,
    val keepRangesMs: List<VideoCutSegment> = emptyList(),
    val speed: Float = 1.0f,
    val speedRampStart: Float = 1.0f,
    val speedRampEnd: Float = 1.0f,
    val pitchCorrect: Boolean = true,
    val reverseVideo: Boolean = false,
    val filter: VideoFilter = VideoFilter.NORMAL,
    val videoClips: List<VideoTimelineClip> = emptyList(),
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    val vfx: VideoVfx = VideoVfx.NONE,
    val aspectRatio: VideoAspectRatio = VideoAspectRatio.ORIGINAL,
    val aspectFitMode: AspectRatioFitMode = AspectRatioFitMode.LETTERBOX,
    val resolutionPreset: VideoResolutionPreset = VideoResolutionPreset.ORIGINAL,
    val customWidth: Int = 1280,
    val customHeight: Int = 720,
    /** The source's own frame rate, so the export keeps it instead of re-timing the video. */
    val frameRate: Int = 0,
    val rotation: VideoRotation = VideoRotation.DEG_0,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val compressorQuality: CompressorQuality = CompressorQuality.HIGH,
    val customBitrateBps: Int = 2_000_000,
    val textOverlay: String = "",
    val textPosition: TextOverlayPosition = TextOverlayPosition.BOTTOM_SUBTITLE,
    val textAnimStyle: TextAnimationStyle = TextAnimationStyle.STATIC,
    val blurConfig: BlurRegionConfig = BlurRegionConfig(),
    val imageOverlay: ImageOverlayConfig = ImageOverlayConfig(),
    val videoOverlay: VideoOverlayConfig = VideoOverlayConfig(),
    val stabilization: StabilizationLevel = StabilizationLevel.OFF,
    val subtitleCues: List<SubtitleCue> = emptyList(),
    val soundEffects: List<SoundEffectOverlay> = emptyList(),
    val narrations: List<NarrationSegment> = emptyList(),
    val musicTracks: List<MusicLayerTrack> = emptyList(),
    val smartDucking: Boolean = true,
    val autoDuckDepth: Float = 0.25f,
    val audioOption: VideoAudioOption = VideoAudioOption.ORIGINAL_AUDIO,
    val replacedAudioUri: Uri? = null,
    val loopReplacedAudio: Boolean = false,
    val audioVolume: Float = 1.0f,
    /** Optional integrated loudness target in LUFS. Null keeps the mix as it is. */
    val loudnessTargetLufs: Float? = null,
    val noiseReductionEnabled: Boolean = false,
    val noiseReductionStrength: Float = 0.75f,
    /** The voice chain on the video's own audio, applied to the finished mix before it is written. */
    val voiceChainEnabled: Boolean = false,
    val voiceSettings: StudioVoiceSettings = StudioVoiceSettings(),
    /** The video audio processors, each one with its own switch, run after the voice chain. */
    val audioTools: com.example.audio.VideoAudioToolSettings = com.example.audio.VideoAudioToolSettings(),
    /** Clean Audio in One Click on the video's own sound, run on the finished mix before the level. */
    val cleanAudioApplied: Boolean = false,
    val outputFormat: VideoFormatOption = VideoFormatOption.MP4,
    val metadataTitle: String = "",
    val metadataArtist: String = "",
    val metadataAlbum: String = "Accessible Studio",
    val keyframes: List<VideoKeyframe> = emptyList(),
    val transitionSpec: VideoTransitionSpec = VideoTransitionSpec(),
    val captionStyle: CaptionStyle = CaptionStyle()
)

class VideoRenderEngine(private val context: Context) {

    private val toolkitProcessor = VideoToolkitProcessor(context)
    private val audioMixer = VideoAudioMixer(context)
    private val videoProcessor = VideoProcessor(context)

    suspend fun renderVideo(
        request: FullRenderRequest,
        outputFileName: String,
        onProgress: (Float) -> Unit
    ): File {
        val prepared = prepareRequest(request, outputFileName)
        return renderPrepared(prepared, outputFileName, onProgress)
    }

    /**
     * Joins a multi-clip project into one file first, so the exporter below only ever sees one source.
     * A project with one clip, which is every project that exists today, returns at the first line and
     * never touches the joiner at all.
     */
    private suspend fun prepareRequest(request: FullRenderRequest, outputFileName: String): FullRenderRequest {
        val clips = request.videoClips
        if (clips.size < 2) return request
        val base = outputFileName.substringBeforeLast('.').ifBlank { "VideoStudio_Render" }
        return withContext(Dispatchers.IO) {
            when (val outcome = VideoSourceJoiner.join(context, clips, base)) {
                is JoinOutcome.Joined -> request.copy(
                    sourceUri = Uri.fromFile(outcome.file),
                    videoClips = emptyList(),
                    keepRangesMs = listOf(VideoCutSegment(startMs = 0L, endMs = outcome.durationMs))
                )
                is JoinOutcome.Refused -> throw IllegalStateException(outcome.reason)
            }
        }
    }

    private suspend fun renderPrepared(
        request: FullRenderRequest,
        outputFileName: String,
        onProgress: (Float) -> Unit
    ): File = withContext(Dispatchers.IO) {
        onProgress(0.04f)
        val cleanBase = outputFileName.substringBeforeLast('.').ifBlank { "VideoStudio_Render" }
        val targetName = "$cleanBase.${request.outputFormat.extension}"
        val meta = videoProcessor.inspectVideo(request.sourceUri)
        val sourceDurMs = meta.durationMs.coerceAtLeast(1000L)

        val keepRanges = request.keepRangesMs
            .filter { it.endMs > it.startMs }
            .sortedBy { it.startMs }
            .ifEmpty { listOf(VideoCutSegment(startMs = 0L, endMs = sourceDurMs)) }

        val totalKeptDurationMs = keepRanges.sumOf { (it.endMs - it.startMs).coerceAtLeast(100L) }.coerceAtLeast(250L)

        val needsCustomAudioMix = request.audioOption != VideoAudioOption.ORIGINAL_AUDIO ||
            request.musicTracks.isNotEmpty() ||
            request.narrations.isNotEmpty() ||
            request.soundEffects.isNotEmpty() ||
            request.noiseReductionEnabled ||
            request.loudnessTargetLufs != null ||
            abs(request.audioVolume - 1.0f) >= 0.02f ||
            abs(request.speed - 1.0f) >= 0.03f ||
            request.hasSpeedRamp ||
            request.reverseVideo

        val needsVideoTranscode = request.reverseVideo ||
            abs(request.speed - 1.0f) >= 0.03f ||
            request.hasSpeedRamp ||
            request.filter != VideoFilter.NORMAL ||
            request.vfx != VideoVfx.NONE ||
            request.aspectRatio != VideoAspectRatio.ORIGINAL ||
            request.resolutionPreset != VideoResolutionPreset.ORIGINAL ||
            request.rotation != VideoRotation.DEG_0 ||
            request.flipHorizontal ||
            request.flipVertical ||
            request.compressorQuality != CompressorQuality.HIGH ||
            request.textOverlay.isNotBlank() ||
            request.blurConfig.enabled ||
            request.imageOverlay.uri != null ||
            request.videoOverlay.uri != null ||
            request.stabilization != StabilizationLevel.OFF ||
            request.subtitleCues.isNotEmpty() ||
            request.keyframes.isNotEmpty() ||
            request.transitionSpec.type != VideoTransitionType.NONE

        val tempMixedAudioFile = File(context.cacheDir, "render_mix_${System.currentTimeMillis()}.m4a")
        val tempRenderedVideoFile = File(context.cacheDir, "render_vid_${System.currentTimeMillis()}.mp4")
        var hasCustomM4aAudio = false

        val hasLayeredAudio = request.musicTracks.isNotEmpty() ||
            request.narrations.isNotEmpty() ||
            request.soundEffects.isNotEmpty()
        try {
            if (needsCustomAudioMix && (request.audioOption != VideoAudioOption.MUTE || hasLayeredAudio)) {
                onProgress(0.12f)
                hasCustomM4aAudio = prepareMixedAudioFile(
                    request = request,
                    meta = meta,
                    keepRanges = keepRanges,
                    totalKeptDurationMs = totalKeptDurationMs,
                    tempMixedAudioFile = tempMixedAudioFile
                )
            }

            onProgress(0.28f)
            val stagedVideo: File = if (needsVideoTranscode) {
                val transcoded = transcodeVideoWithTransforms(
                    request = request,
                    meta = meta,
                    keepRanges = keepRanges,
                    mixedAudioM4a = if (hasCustomM4aAudio && tempMixedAudioFile.exists()) tempMixedAudioFile else null,
                    outFile = tempRenderedVideoFile,
                    onProgress = { p -> onProgress(0.28f + p * 0.62f) }
                )
                if (transcoded) {
                    tempRenderedVideoFile
                } else {
                    // Fallback to stream-copy ranges if hardware AVC surface encoder is unavailable
                    fallbackStreamCopyAndAudioMux(
                        request = request,
                        keepRanges = keepRanges,
                        mixedAudioM4a = if (hasCustomM4aAudio && tempMixedAudioFile.exists()) tempMixedAudioFile else null,
                        outFile = tempRenderedVideoFile,
                        onProgress = { p -> onProgress(0.28f + p * 0.62f) }
                    )
                }
            } else {
                fallbackStreamCopyAndAudioMux(
                    request = request,
                    keepRanges = keepRanges,
                    mixedAudioM4a = if (hasCustomM4aAudio && tempMixedAudioFile.exists()) tempMixedAudioFile else null,
                    outFile = tempRenderedVideoFile,
                    onProgress = { p -> onProgress(0.28f + p * 0.62f) }
                )
            }

            onProgress(0.94f)
            val saved = StorageExportManager.saveVideoFile(
                context = context,
                sourceFile = stagedVideo,
                targetFileName = targetName,
                mimeType = request.outputFormat.mimeType,
                titleTag = request.metadataTitle.takeIf { it.isNotBlank() } ?: cleanBase,
                artistTag = request.metadataArtist.takeIf { it.isNotBlank() },
                albumTag = request.metadataAlbum.takeIf { it.isNotBlank() }
            )
            onProgress(1.0f)
            saved
        } finally {
            try { if (tempMixedAudioFile.exists()) tempMixedAudioFile.delete() } catch (_: Throwable) {}
            try { if (tempRenderedVideoFile.exists()) tempRenderedVideoFile.delete() } catch (_: Throwable) {}
        }
    }

    private suspend fun decodeSlicedBasePcm(
        sourceUri: Uri,
        keepRanges: List<VideoCutSegment>,
        sampleRate: Int
    ): ShortArray {
        val fullPcm = audioMixer.decodeUriToPcm(sourceUri)
        return slicePcmByRanges(fullPcm, keepRanges, sampleRate)
    }

    private suspend fun prepareMixedAudioFile(
        request: FullRenderRequest,
        meta: VideoMetadata,
        keepRanges: List<VideoCutSegment>,
        totalKeptDurationMs: Long,
        tempMixedAudioFile: File
    ): Boolean {
        val slicedBasePcm = if (request.audioOption == VideoAudioOption.ORIGINAL_AUDIO && meta.hasAudio) {
            decodeSlicedBasePcm(request.sourceUri, keepRanges, audioMixer.sampleRate)
        } else {
            ShortArray(0)
        }
        val mixedPcm = audioMixer.buildMixedMasterPcm(
            basePcm = slicedBasePcm,
            targetDurationMs = totalKeptDurationMs,
            audioOption = request.audioOption,
            replacedAudioUri = request.replacedAudioUri,
            baseVolume = request.audioVolume,
            noiseReduceEnabled = request.noiseReductionEnabled,
            noiseReduceIntensity = request.noiseReductionStrength,
            musicTracks = request.musicTracks,
            autoDuckEnabled = request.smartDucking,
            autoDuckDepth = request.autoDuckDepth,
            narrations = request.narrations,
            soundEffects = request.soundEffects,
            speed = request.speed,
            keepPitch = request.pitchCorrect,
            reverse = request.reverseVideo,
            loopReplacedAudio = request.loopReplacedAudio
        )
        val target = request.loudnessTargetLufs
        val rate = audioMixer.sampleRate
        // Clean Audio in One Click, on the finished mix: the peaks set first, the noise taken out
        // with a profile learned from the opening, the low rolloff, the compressor, then the peaks
        // set again and held. It changes no length, so the picture and the sound stay together, and
        // the loudness target in Export still wins when it is set, because it runs after this.
        val cleanedPcm = if (request.cleanAudioApplied && mixedPcm.isNotEmpty()) {
            com.example.audio.CleanAudioOneClick.run(mixedPcm, rate).pcm
        } else {
            mixedPcm
        }
        val masteredPcm = if (request.voiceChainEnabled && cleanedPcm.isNotEmpty()) {
            // The voice chain on the video's audio. It changes no length, so the picture and the
            // sound stay together. The loudness target chosen in Export still wins when it is set,
            // so the two never fight over the level.
            val shaped = StudioVoiceChain.shape(cleanedPcm, rate, request.voiceSettings)
            val counter = StudioVoiceChain.LoudnessBlocks.of(shaped, rate)
            val measured = counter.integratedLufs()
            val blocks = counter.blocks()
            val gainDb = StudioVoiceChain.levelGainDb(measured, target ?: request.voiceSettings.targetLufs)
            val curve = StudioVoiceChain.rangeCurve(blocks, request.voiceSettings.targetLra)
            StudioVoiceChain.applyLevel(
                shaped,
                rate,
                gainDb,
                curve,
                StudioVoiceChain.stepSamples(rate),
                request.voiceSettings.truePeakDb
            )
        } else if (target != null && cleanedPcm.isNotEmpty()) {
            com.example.audio.StudioAudioProcessor.normalizeLufs(cleanedPcm, target, rate)
        } else {
            cleanedPcm
        }
        // The video audio processors run last, on the finished mix, so the level the file ends up
        // with is the level these tools set. Nothing here changes the length, so the picture and the
        // sound stay together.
        val processedPcm = if (request.audioTools.anyApplied && masteredPcm.isNotEmpty()) {
            var styleTransform: ((ShortArray) -> ShortArray)? = null
            if (request.audioTools.voiceStyleApplied && request.audioTools.voiceStyleId.isNotBlank()) {
                val preset = com.example.audio.AudioEffectPresetsCatalog.groups
                    .flatMap { it.presets }
                    .firstOrNull { it.id == request.audioTools.voiceStyleId }
                if (preset != null) {
                    val wav = com.example.audio.WavAudioProcessor(context)
                    styleTransform = { pcm -> preset.applyTransform(pcm, wav, 0L, 0L) }
                }
            }
            com.example.audio.VideoAudioTools.apply(
                masteredPcm,
                rate,
                request.audioTools,
                styleTransform
            )
        } else {
            masteredPcm
        }
        return if (processedPcm.isNotEmpty()) {
            audioMixer.encodePcmToM4a(processedPcm, tempMixedAudioFile)
        } else {
            false
        }
    }

    private fun slicePcmByRanges(
        fullPcm: ShortArray,
        keepRanges: List<VideoCutSegment>,
        sampleRate: Int
    ): ShortArray {
        if (fullPcm.isEmpty() || keepRanges.isEmpty()) return fullPcm
        var total = 0
        for (seg in keepRanges) {
            val s = ((seg.startMs.toDouble() / 1000.0) * sampleRate).toInt().coerceIn(0, fullPcm.size)
            val e = ((seg.endMs.toDouble() / 1000.0) * sampleRate).toInt().coerceIn(s, fullPcm.size)
            if (e > s) total += (e - s)
        }
        if (total <= 0) return ShortArray(0)
        val out = ShortArray(total)
        var off = 0
        for (seg in keepRanges) {
            val s = ((seg.startMs.toDouble() / 1000.0) * sampleRate).toInt().coerceIn(0, fullPcm.size)
            val e = ((seg.endMs.toDouble() / 1000.0) * sampleRate).toInt().coerceIn(s, fullPcm.size)
            val len = e - s
            if (len > 0) {
                System.arraycopy(fullPcm, s, out, off, len)
                off += len
            }
        }
        return out
    }

    private suspend fun fallbackStreamCopyAndAudioMux(
        request: FullRenderRequest,
        keepRanges: List<VideoCutSegment>,
        mixedAudioM4a: File?,
        outFile: File,
        onProgress: (Float) -> Unit
    ): File {
        val rawCopied = toolkitProcessor.exportStreamCopyRanges(
            sourceUri = request.sourceUri,
            keepRangesMs = keepRanges,
            outputFileName = "stage_${System.currentTimeMillis()}.mp4",
            formatOption = VideoFormatOption.MP4,
            saveToPublicExports = false,
            onProgress = onProgress
        )
        val hasMixedAudio = mixedAudioM4a != null && mixedAudioM4a.exists()
        if (!hasMixedAudio && request.audioOption != VideoAudioOption.MUTE) {
            return try {
                rawCopied.copyTo(outFile, overwrite = true)
                outFile
            } finally {
                try { if (rawCopied !== outFile && rawCopied.exists()) rawCopied.delete() } catch (_: Throwable) {}
            }
        }
        // Remux video track from rawCopied with either mute (no audio) or custom AAC audio
        var videoExt: MediaExtractor? = null
        var audioExt: MediaExtractor? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        return try {
            videoExt = MediaExtractor().apply { setDataSource(rawCopied.absolutePath) }
            var vidTrack = -1
            var vidFmt: MediaFormat? = null
            for (i in 0 until videoExt.trackCount) {
                val f = videoExt.getTrackFormat(i)
                if (f.getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true) {
                    vidTrack = i
                    vidFmt = f
                    break
                }
            }
            if (vidTrack < 0 || vidFmt == null) {
                rawCopied.copyTo(outFile, overwrite = true)
                return outFile
            }

            val mMuxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = mMuxer
            val outVid = mMuxer.addTrack(vidFmt)

            var audTrack = -1
            var outAud = -1
            if (hasMixedAudio && mixedAudioM4a != null) {
                audioExt = MediaExtractor().apply { setDataSource(mixedAudioM4a.absolutePath) }
                for (i in 0 until audioExt.trackCount) {
                    val f = audioExt.getTrackFormat(i)
                    if (f.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                        audTrack = i
                        outAud = mMuxer.addTrack(f)
                        break
                    }
                }
            }

            mMuxer.start()
            muxerStarted = true
            val bufHolder = arrayOf(ByteBuffer.allocate(512 * 1024))
            val info = MediaCodec.BufferInfo()

            videoExt.selectTrack(vidTrack)
            var lastVidPtsUs = -1L
            while (true) {
                val sz = readExtractorSampleSafe(videoExt, bufHolder)
                if (sz < 0) break
                var ptsUs = videoExt.sampleTime.coerceAtLeast(0L)
                if (ptsUs <= lastVidPtsUs) ptsUs = lastVidPtsUs + 1L
                lastVidPtsUs = ptsUs
                info.offset = 0
                info.size = sz
                info.presentationTimeUs = ptsUs
                info.flags = mapExtractorFlagsToBufferFlags(videoExt.sampleFlags)
                mMuxer.writeSampleData(outVid, bufHolder[0], info)
                videoExt.advance()
            }

            if (audTrack >= 0 && outAud >= 0 && audioExt != null) {
                audioExt.selectTrack(audTrack)
                var lastAudPtsUs = -1L
                while (true) {
                    val sz = readExtractorSampleSafe(audioExt, bufHolder)
                    if (sz < 0) break
                    var ptsUs = audioExt.sampleTime.coerceAtLeast(0L)
                    if (ptsUs <= lastAudPtsUs) ptsUs = lastAudPtsUs + 1L
                    lastAudPtsUs = ptsUs
                    info.offset = 0
                    info.size = sz
                    info.presentationTimeUs = ptsUs
                    info.flags = mapExtractorFlagsToBufferFlags(audioExt.sampleFlags)
                    mMuxer.writeSampleData(outAud, bufHolder[0], info)
                    audioExt.advance()
                }
            }
            if (muxerStarted) {
                mMuxer.stop()
                muxerStarted = false
            }
            if (outFile.exists() && outFile.length() > 0L) {
                outFile
            } else {
                rawCopied.copyTo(outFile, overwrite = true)
                outFile
            }
        } catch (_: Throwable) {
            try { rawCopied.copyTo(outFile, overwrite = true) } catch (_: Throwable) {}
            outFile
        } finally {
            try { if (muxerStarted) muxer?.stop() } catch (_: Throwable) {}
            try { muxer?.release() } catch (_: Throwable) {}
            try { videoExt?.release() } catch (_: Throwable) {}
            try { audioExt?.release() } catch (_: Throwable) {}
            try { if (rawCopied !== outFile && rawCopied.exists()) rawCopied.delete() } catch (_: Throwable) {}
        }
    }

    private fun transcodeVideoWithTransforms(
        request: FullRenderRequest,
        meta: VideoMetadata,
        keepRanges: List<VideoCutSegment>,
        mixedAudioM4a: File?,
        outFile: File,
        onProgress: (Float) -> Unit
    ): Boolean {
        val (outWidth, outHeight) = videoOutputDimensions(
            meta.width, meta.height, request.resolutionPreset, request.customWidth,
            request.customHeight, request.rotation, request.aspectRatio
        )
        // The export used to run at a fixed twenty-four frames a second whatever the source was,
        // which turns smooth motion into judder on anything shot at thirty or sixty. It now follows
        // the source's own rate and only falls back when the source does not say what it is.
        val fps = if (request.frameRate in 15..60) request.frameRate else 30
        val speedFactor = if (request.hasSpeedRamp) {
            ((request.speedRampStart.coerceIn(0.25f, 4.0f) + request.speedRampEnd.coerceIn(0.25f, 4.0f)) / 2f)
        } else {
            request.speed.coerceIn(0.25f, 4.0f)
        }
        val totalKeptMs = keepRanges.sumOf { (it.endMs - it.startMs).coerceAtLeast(100L) }.coerceAtLeast(250L)
        val targetDurationMs = (totalKeptMs.toDouble() / speedFactor.toDouble()).toLong().coerceAtLeast(250L)
        if (VideoCutMath.exportLengthStopped(targetDurationMs, fps)) {
            throw IllegalStateException(
                "This export is longer than the exporter can write. It was stopped for length, so nothing was saved, " +
                    "rather than saving a short file that would look complete."
            )
        }
        val totalFrames = VideoCutMath.exportFrameCount(targetDurationMs, fps)
        val bitRate = if (request.compressorQuality == CompressorQuality.CUSTOM) {
            request.customBitrateBps.coerceIn(300_000, 12_000_000)
        } else {
            request.compressorQuality.bitrateBps
        }

        val timelineMap = buildSampleTimesMs(
            keepRanges = keepRanges,
            totalFrames = totalFrames,
            reverse = request.reverseVideo,
            rampStart = if (request.hasSpeedRamp) request.speedRampStart else 1.0f,
            rampEnd = if (request.hasSpeedRamp) request.speedRampEnd else 1.0f
        )
        val colorFilter = buildColorFilter(request.filter, request.brightness, request.contrast, request.saturation)
        val overlayBitmap = loadOverlayBitmap(request.imageOverlay.uri)

        var retriever: MediaMetadataRetriever? = null
        var codec: MediaCodec? = null
        var surface: android.view.Surface? = null
        var muxer: MediaMuxer? = null
        var audioExt: MediaExtractor? = null
        var muxerStarted = false
        val videoOnlyTmp = File(context.cacheDir, "render_vonly_${System.currentTimeMillis()}.mp4")

        var cachedFrame: Bitmap? = null
        var pipRetriever: MediaMetadataRetriever? = null
        var pipBitmap: Bitmap? = null
        var lastPipMs = -1L
        var stabPrevThumb: IntArray? = null
        var stabThumbHeight = 0
        var stabRawX = 0f
        var stabRawY = 0f
        var stabSmoothX = 0f
        var stabSmoothY = 0f
        var lastStabBucket = -1L
        val stabTrail = ArrayDeque<Float>()
        val stabTrailY = ArrayDeque<Float>()
        return try {
            retriever = MediaMetadataRetriever().apply { setDataSource(context, request.sourceUri) }
            if (request.videoOverlay.uri != null) {
                pipRetriever = runCatching {
                    MediaMetadataRetriever().apply { setDataSource(context, request.videoOverlay.uri) }
                }.getOrNull()
            }

            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, outWidth, outHeight).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, bitRate)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            surface = codec.createInputSurface()
            codec.start()

            val vMuxer = MediaMuxer(videoOnlyTmp.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = vMuxer
            var videoTrackIndex = -1
            val bufferInfo = MediaCodec.BufferInfo()

            val clearPaint = Paint().apply { color = Color.BLACK }
            val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                if (colorFilter != null) this.colorFilter = colorFilter
            }
            val bannerPaint = Paint().apply { color = Color.BLACK; alpha = 185 }
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = (outHeight * 0.042f).coerceIn(24f, 52f)
                textAlign = Paint.Align.CENTER
                isFakeBoldText = true
            }
            val transitionPaint = Paint().apply { color = Color.BLACK }

            var lastSourceBucket = -1L
            var previousCaptionText = ""
            var laidOutCaption: CaptionLayout? = null

            for (frameIdx in 0 until totalFrames) {
                val srcTimeMs = timelineMap[frameIdx]
                val bucketMs = (srcTimeMs / 40L) * 40L
                if (cachedFrame == null || bucketMs != lastSourceBucket) {
                    val fetched = retriever.getFrameAtTime(srcTimeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: retriever.frameAtTime
                    if (fetched != null) {
                        if (cachedFrame != null && cachedFrame !== fetched && !cachedFrame.isRecycled) {
                            cachedFrame.recycle()
                        }
                        cachedFrame = fetched
                        lastSourceBucket = bucketMs
                    }
                }

                if (request.stabilization != StabilizationLevel.OFF &&
                    cachedFrame != null &&
                    bucketMs != lastStabBucket
                ) {
                    val frame = cachedFrame!!
                    val thumb = greyThumb(frame)
                    if (stabPrevThumb != null && stabThumbHeight == thumb.second) {
                        val shift = estimateShift(stabPrevThumb!!, thumb.first, thumb.second, 12)
                        stabRawX += shift.first
                        stabRawY += shift.second
                        stabTrail.addLast(stabRawX)
                        stabTrailY.addLast(stabRawY)
                        while (stabTrail.size > 15) stabTrail.removeFirst()
                        while (stabTrailY.size > 15) stabTrailY.removeFirst()
                        stabSmoothX = stabTrail.average().toFloat()
                        stabSmoothY = stabTrailY.average().toFloat()
                    }
                    stabPrevThumb = thumb.first
                    stabThumbHeight = thumb.second
                    lastStabBucket = bucketMs
                }

                val canvas = surface.lockCanvas(null)
                try {
                    canvas.drawRect(0f, 0f, outWidth.toFloat(), outHeight.toFloat(), clearPaint)
                    val animScale = interpolateKeyframeValue(
                        keyframes = request.keyframes,
                        property = VideoKeyframeProperty.SCALE,
                        timeMs = srcTimeMs,
                        defaultVal = 1.0f
                    )
                    val animOpacity = interpolateKeyframeValue(
                        keyframes = request.keyframes,
                        property = VideoKeyframeProperty.OPACITY,
                        timeMs = srcTimeMs,
                        defaultVal = 1.0f
                    )
                    bitmapPaint.alpha = (animOpacity.coerceIn(0.1f, 1.0f) * 255f).roundToInt()
                    val stabCrop = request.stabilization.cropPercent
                    val stabilising = request.stabilization != StabilizationLevel.OFF && stabCrop > 0f
                    if (stabilising) {
                        val grow = 1f + stabCrop * 2f
                        val pxPerThumb = outWidth.toFloat() / 96f
                        val pyPerThumb = outHeight.toFloat() / 96f
                        val dx = ((stabSmoothX - stabRawX) * pxPerThumb).coerceIn(-outWidth * 0.12f, outWidth * 0.12f)
                        val dy = ((stabSmoothY - stabRawY) * pyPerThumb).coerceIn(-outHeight * 0.12f, outHeight * 0.12f)
                        canvas.save()
                        canvas.translate(dx, dy)
                        canvas.scale(grow, grow, outWidth / 2f, outHeight / 2f)
                    }
                    cachedFrame?.let { bmp ->
                        drawTransformedBitmap(
                            canvas = canvas,
                            bitmap = bmp,
                            outW = outWidth,
                            outH = outHeight,
                            rotationDeg = request.rotation.degrees,
                            flipH = request.flipHorizontal,
                            flipV = request.flipVertical,
                            fitMode = request.aspectFitMode,
                            paint = bitmapPaint,
                            extraScale = animScale
                        )
                    }
                    if (stabilising) canvas.restore()
                    bitmapPaint.alpha = 255

                    // Blur / Mosaic zone
                    if (request.blurConfig.enabled && srcTimeMs in request.blurConfig.startMs..request.blurConfig.endMs) {
                        drawBlurMosaicOverlay(canvas, cachedFrame, outWidth, outHeight, request.blurConfig)
                    }

                    // Image / Watermark overlay
                    if (overlayBitmap != null && srcTimeMs in request.imageOverlay.startMs..request.imageOverlay.endMs) {
                        val targetW = (outWidth * request.imageOverlay.scalePercent.coerceIn(0.1f, 0.75f))
                        val ratio = overlayBitmap.height.toFloat() / overlayBitmap.width.coerceAtLeast(1).toFloat()
                        val targetH = targetW * ratio
                        val dst = RectF(outWidth - targetW - 24f, 24f, outWidth - 24f, 24f + targetH)
                        canvas.drawBitmap(overlayBitmap, null, dst, null)
                    }

                    // Picture in picture: a second video drawn small in one corner
                    if (pipRetriever != null && srcTimeMs in request.videoOverlay.startMs..request.videoOverlay.endMs) {
                        val pipSourceMs = (srcTimeMs - request.videoOverlay.startMs).coerceAtLeast(0L)
                        val pipBucket = (pipSourceMs / 40L) * 40L
                        if (pipBitmap == null || pipBucket != lastPipMs) {
                            val pipFrame = runCatching {
                                pipRetriever?.getFrameAtTime(pipSourceMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                            }.getOrNull()
                            if (pipFrame != null) {
                                if (pipBitmap != null && pipBitmap !== pipFrame && !pipBitmap!!.isRecycled) {
                                    pipBitmap?.recycle()
                                }
                                pipBitmap = pipFrame
                                lastPipMs = pipBucket
                            }
                        }
                        pipBitmap?.let { bmp ->
                            val targetW = outWidth * request.videoOverlay.scalePercent.coerceIn(0.15f, 0.6f)
                            val ratio = bmp.height.toFloat() / bmp.width.coerceAtLeast(1).toFloat()
                            val targetH = targetW * ratio
                            val inset = 24f
                            val dst = when (request.videoOverlay.corner) {
                                PipCorner.TOP_LEFT -> RectF(inset, inset, inset + targetW, inset + targetH)
                                PipCorner.TOP_RIGHT -> RectF(outWidth - targetW - inset, inset, outWidth - inset, inset + targetH)
                                PipCorner.BOTTOM_LEFT -> RectF(inset, outHeight - targetH - inset, inset + targetW, outHeight - inset)
                                PipCorner.BOTTOM_RIGHT -> RectF(outWidth - targetW - inset, outHeight - targetH - inset, outWidth - inset, outHeight - inset)
                            }
                            canvas.drawBitmap(bmp, null, dst, null)
                        }
                    }

                    // Text Overlay (Static / Ticker / Typing)
                    if (request.textOverlay.isNotBlank()) {
                        drawTextOverlay(
                            canvas = canvas,
                            text = request.textOverlay,
                            position = request.textPosition,
                            animStyle = request.textAnimStyle,
                            progress = frameIdx.toFloat() / totalFrames.coerceAtLeast(1).toFloat(),
                            outW = outWidth,
                            outH = outHeight,
                            bannerPaint = bannerPaint,
                            textPaint = textPaint
                        )
                    }

                    // Burned-in Subtitles
                    val activeCues = request.subtitleCues.filter { srcTimeMs in it.startMs..it.endMs }
                    val captionText = activeCues.joinToString(" ") { it.text }
                    if (captionText != previousCaptionText) {
                        laidOutCaption = captionText.takeIf { it.isNotBlank() }?.let {
                            CaptionLayout.create(it, outWidth, outHeight, request.captionStyle)
                        }
                        previousCaptionText = captionText
                    }
                    laidOutCaption?.draw(canvas, bannerPaint)

                    // VFX Overlays
                    drawVfxOverlay(canvas, request.vfx, frameIdx, fps, outWidth, outHeight)

                    // Intro / Outro Transition overlay (Fade, Cross Dissolve, Slide Wipe)
                    if (request.transitionSpec.type != VideoTransitionType.NONE) {
                        val tDur = request.transitionSpec.durationMs.coerceIn(150L, 3000L).toFloat()
                        val elapsedFrameMs = (frameIdx * 1000f) / fps
                        val remainingMs = (targetDurationMs - elapsedFrameMs).coerceAtLeast(0f)
                        val edgeProgress = minOf(elapsedFrameMs / tDur, remainingMs / tDur).coerceIn(0f, 1f)
                        if (edgeProgress < 1f) {
                            when (request.transitionSpec.type) {
                                VideoTransitionType.FADE_BLACK, VideoTransitionType.CROSS_DISSOLVE -> {
                                    transitionPaint.alpha = ((1f - edgeProgress) * 230f).roundToInt().coerceIn(0, 255)
                                    canvas.drawRect(0f, 0f, outWidth.toFloat(), outHeight.toFloat(), transitionPaint)
                                }
                                VideoTransitionType.SLIDE_LEFT -> {
                                    transitionPaint.alpha = 255
                                    val coverW = outWidth * (1f - edgeProgress)
                                    canvas.drawRect(0f, 0f, coverW, outHeight.toFloat(), transitionPaint)
                                }
                                VideoTransitionType.NONE -> {}
                            }
                        }
                    }
                } finally {
                    surface.unlockCanvasAndPost(canvas)
                }

                var outIdx = codec.dequeueOutputBuffer(bufferInfo, 0)
                while (outIdx >= 0 || outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        if (!muxerStarted) {
                            videoTrackIndex = vMuxer.addTrack(codec.outputFormat)
                            vMuxer.start()
                            muxerStarted = true
                        }
                    } else if (muxerStarted && bufferInfo.size > 0) {
                        val encoded = codec.getOutputBuffer(outIdx)
                        if (encoded != null) {
                            encoded.position(bufferInfo.offset)
                            encoded.limit(bufferInfo.offset + bufferInfo.size)
                            bufferInfo.presentationTimeUs = (frameIdx * 1_000_000L) / fps
                            vMuxer.writeSampleData(videoTrackIndex, encoded, bufferInfo)
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                    } else {
                        codec.releaseOutputBuffer(outIdx, false)
                    }
                    outIdx = codec.dequeueOutputBuffer(bufferInfo, 0)
                }
                onProgress(((frameIdx + 1).toFloat() / totalFrames.toFloat()) * 0.85f)
            }

            cachedFrame?.let { if (!it.isRecycled) it.recycle() }
            cachedFrame = null
            pipBitmap?.let { if (!it.isRecycled) it.recycle() }
            pipBitmap = null
            runCatching { pipRetriever?.release() }
            pipRetriever = null
            codec.signalEndOfInputStream()
            var eos = false
            var drainGuard = 0
            while (!eos && drainGuard < 400) {
                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000)
                if (outIdx >= 0) {
                    if (muxerStarted && bufferInfo.size > 0) {
                        val encoded = codec.getOutputBuffer(outIdx)
                        if (encoded != null) {
                            encoded.position(bufferInfo.offset)
                            encoded.limit(bufferInfo.offset + bufferInfo.size)
                            vMuxer.writeSampleData(videoTrackIndex, encoded, bufferInfo)
                        }
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) eos = true
                } else if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED && !muxerStarted) {
                    videoTrackIndex = vMuxer.addTrack(codec.outputFormat)
                    vMuxer.start()
                    muxerStarted = true
                } else {
                    drainGuard++
                }
            }

            if (muxerStarted) {
                vMuxer.stop()
                muxerStarted = false
            }
            vMuxer.release()
            muxer = null

            // Now combine encoded video with either mixed M4A audio or sliced original audio (unless muted)
            muxVideoAndAudioFinal(videoOnlyTmp, mixedAudioM4a, request, keepRanges, outFile)
            onProgress(1.0f)
            outFile.exists() && outFile.length() > 0L
        } catch (_: Throwable) {
            false
        } finally {
            try { cachedFrame?.let { if (!it.isRecycled) it.recycle() } } catch (_: Throwable) {}
            try { overlayBitmap?.let { if (!it.isRecycled) it.recycle() } } catch (_: Throwable) {}
            try { codec?.stop() } catch (_: Throwable) {}
            try { codec?.release() } catch (_: Throwable) {}
            try { surface?.release() } catch (_: Throwable) {}
            try { if (muxerStarted) muxer?.stop() } catch (_: Throwable) {}
            try { muxer?.release() } catch (_: Throwable) {}
            try { audioExt?.release() } catch (_: Throwable) {}
            try { retriever?.release() } catch (_: Throwable) {}
            try { if (videoOnlyTmp.exists()) videoOnlyTmp.delete() } catch (_: Throwable) {}
        }
    }

    private fun muxVideoAndAudioFinal(
        videoOnlyTmp: File,
        mixedAudioM4a: File?,
        request: FullRenderRequest,
        keepRanges: List<VideoCutSegment>,
        outFile: File
    ) {
        val hasMixedAudio = mixedAudioM4a != null && mixedAudioM4a.exists()
        if (request.audioOption == VideoAudioOption.MUTE && !hasMixedAudio) {
            videoOnlyTmp.copyTo(outFile, overwrite = true)
            return
        }
        var vidExt: MediaExtractor? = null
        var audExt: MediaExtractor? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        try {
            vidExt = MediaExtractor().apply { setDataSource(videoOnlyTmp.absolutePath) }
            var vTrack = -1
            var vFmt: MediaFormat? = null
            for (i in 0 until vidExt.trackCount) {
                val f = vidExt.getTrackFormat(i)
                if (f.getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true) {
                    vTrack = i; vFmt = f; break
                }
            }
            if (vTrack < 0 || vFmt == null) {
                videoOnlyTmp.copyTo(outFile, overwrite = true)
                return
            }

            audExt = MediaExtractor()
            var aTrack = -1
            var aFmt: MediaFormat? = null
            if (hasMixedAudio && mixedAudioM4a != null) {
                audExt.setDataSource(mixedAudioM4a.absolutePath)
                for (i in 0 until audExt.trackCount) {
                    val f = audExt.getTrackFormat(i)
                    if (f.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                        aTrack = i; aFmt = f; break
                    }
                }
            } else {
                audExt.setDataSource(context, request.sourceUri, null)
                for (i in 0 until audExt.trackCount) {
                    val f = audExt.getTrackFormat(i)
                    if (f.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                        aTrack = i; aFmt = f; break
                    }
                }
            }

            val mMuxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = mMuxer
            val outV = mMuxer.addTrack(vFmt)
            val outA = if (aTrack >= 0 && aFmt != null) mMuxer.addTrack(aFmt) else -1
            mMuxer.start()
            muxerStarted = true

            val bufHolder = arrayOf(ByteBuffer.allocate(512 * 1024))
            val info = MediaCodec.BufferInfo()
            vidExt.selectTrack(vTrack)
            var lastVidPtsUs = -1L
            while (true) {
                val sz = readExtractorSampleSafe(vidExt, bufHolder)
                if (sz < 0) break
                var ptsUs = vidExt.sampleTime.coerceAtLeast(0L)
                if (ptsUs <= lastVidPtsUs) ptsUs = lastVidPtsUs + 1L
                lastVidPtsUs = ptsUs
                info.offset = 0
                info.size = sz
                info.presentationTimeUs = ptsUs
                info.flags = mapExtractorFlagsToBufferFlags(vidExt.sampleFlags)
                mMuxer.writeSampleData(outV, bufHolder[0], info)
                vidExt.advance()
            }

            if (outA >= 0 && aTrack >= 0) {
                audExt.selectTrack(aTrack)
                var lastAudPtsUs = -1L
                if (hasMixedAudio) {
                    while (true) {
                        val sz = readExtractorSampleSafe(audExt, bufHolder)
                        if (sz < 0) break
                        var ptsUs = audExt.sampleTime.coerceAtLeast(0L)
                        if (ptsUs <= lastAudPtsUs) ptsUs = lastAudPtsUs + 1L
                        lastAudPtsUs = ptsUs
                        info.offset = 0
                        info.size = sz
                        info.presentationTimeUs = ptsUs
                        info.flags = mapExtractorFlagsToBufferFlags(audExt.sampleFlags)
                        mMuxer.writeSampleData(outA, bufHolder[0], info)
                        audExt.advance()
                    }
                } else {
                    var offsetUs = 0L
                    for (seg in keepRanges) {
                        val sUs = seg.startMs * 1000L
                        val eUs = seg.endMs * 1000L
                        audExt.seekTo(sUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                        var firstUs = -1L
                        var lastRel = 0L
                        while (true) {
                            val sz = readExtractorSampleSafe(audExt, bufHolder)
                            if (sz < 0) break
                            val pts = audExt.sampleTime
                            if (pts > eUs) break
                            if (pts >= sUs) {
                                if (firstUs < 0) firstUs = pts
                                val rel = (pts - firstUs).coerceAtLeast(0L)
                                lastRel = rel
                                var outPtsUs = offsetUs + rel
                                if (outPtsUs <= lastAudPtsUs) outPtsUs = lastAudPtsUs + 1L
                                lastAudPtsUs = outPtsUs
                                info.offset = 0
                                info.size = sz
                                info.presentationTimeUs = outPtsUs
                                info.flags = mapExtractorFlagsToBufferFlags(audExt.sampleFlags)
                                mMuxer.writeSampleData(outA, bufHolder[0], info)
                            }
                            audExt.advance()
                        }
                        offsetUs += maxOf((eUs - sUs).coerceAtLeast(0L), lastRel + 23_220L)
                    }
                }
            }

            if (muxerStarted) {
                mMuxer.stop()
                muxerStarted = false
            }
        } catch (_: Throwable) {
            if (!outFile.exists() || outFile.length() == 0L) {
                videoOnlyTmp.copyTo(outFile, overwrite = true)
            }
        } finally {
            try { if (muxerStarted) muxer?.stop() } catch (_: Throwable) {}
            try { muxer?.release() } catch (_: Throwable) {}
            try { vidExt?.release() } catch (_: Throwable) {}
            try { audExt?.release() } catch (_: Throwable) {}
        }
    }

    private fun readExtractorSampleSafe(
        extractor: MediaExtractor,
        bufHolder: Array<ByteBuffer>
    ): Int {
        var cur = bufHolder[0]
        return try {
            cur.clear()
            extractor.readSampleData(cur, 0)
        } catch (_: IllegalArgumentException) {
            val nextCap = (cur.capacity() * 2).coerceIn(1024 * 1024, 4 * 1024 * 1024)
            cur = ByteBuffer.allocate(nextCap)
            bufHolder[0] = cur
            cur.clear()
            extractor.readSampleData(cur, 0)
        }
    }

    private fun buildSampleTimesMs(
        keepRanges: List<VideoCutSegment>,
        totalFrames: Int,
        reverse: Boolean,
        rampStart: Float = 1.0f,
        rampEnd: Float = 1.0f
    ): LongArray {
        val totalSpan = keepRanges.sumOf { (it.endMs - it.startMs).coerceAtLeast(1L) }.coerceAtLeast(1L)
        val s0 = rampStart.coerceIn(0.25f, 4.0f)
        val s1 = rampEnd.coerceIn(0.25f, 4.0f)
        val meanSpeed = ((s0 + s1) / 2f).coerceAtLeast(0.25f)
        val rampOn = abs(s0 - 1f) >= 0.001f || abs(s1 - 1f) >= 0.001f
        return LongArray(totalFrames) { idx ->
            val frac = if (totalFrames <= 1) 0.0 else idx.toDouble() / (totalFrames - 1).toDouble()
            val mappedFrac = if (reverse) 1.0 - frac else frac
            // A ramp spends source time at the speed the ramp has reached, so the fraction of the
            // source used by a fraction of the output is the integral of the speed curve, normalised.
            val shapedFrac = if (rampOn) {
                val consumed = s0 * mappedFrac + (s1 - s0) * mappedFrac * mappedFrac / 2.0
                (consumed / meanSpeed.toDouble()).coerceIn(0.0, 1.0)
            } else {
                mappedFrac
            }
            var targetMs = (shapedFrac * totalSpan).toLong()
            var chosen = keepRanges.first().startMs
            for (seg in keepRanges) {
                val segDur = (seg.endMs - seg.startMs).coerceAtLeast(1L)
                if (targetMs <= segDur) {
                    chosen = seg.startMs + targetMs
                    break
                }
                targetMs -= segDur
                chosen = seg.endMs
            }
            chosen
        }
    }

    /** A small grey copy of the frame, used to measure how far the picture moved. */
    private fun greyThumb(bitmap: Bitmap): Pair<IntArray, Int> {
        val width = 96
        val height = (bitmap.height.toFloat() / bitmap.width.coerceAtLeast(1).toFloat() * width).roundToInt().coerceIn(32, 192)
        val scaled = Bitmap.createScaledBitmap(bitmap, width, height, false)
        val pixels = IntArray(width * height)
        scaled.getPixels(pixels, 0, width, 0, 0, width, height)
        if (scaled !== bitmap) scaled.recycle()
        val grey = IntArray(pixels.size) { i ->
            val c = pixels[i]
            (((c shr 16 and 0xFF) * 77 + (c shr 8 and 0xFF) * 150 + (c and 0xFF) * 29) shr 8)
        }
        return grey to height
    }

    /** How far the picture moved, measured by matching the small grey frames. */
    private fun estimateShift(previous: IntArray, current: IntArray, height: Int, maxShift: Int): Pair<Float, Float> {
        val width = 96
        fun cost(dx: Int, dy: Int): Long {
            var total = 0L
            var count = 0
            var y = maxShift
            while (y < height - maxShift) {
                var x = maxShift
                while (x < width - maxShift) {
                    val a = previous[(y + dy) * width + (x + dx)]
                    val b = current[y * width + x]
                    total += kotlin.math.abs(a - b).toLong()
                    count++
                    x += 4
                }
                y += 4
            }
            return if (count == 0) Long.MAX_VALUE else total / count
        }
        var bestX = 0
        var bestY = 0
        var bestCost = Long.MAX_VALUE
        var dy = -maxShift
        while (dy <= maxShift) {
            var dx = -maxShift
            while (dx <= maxShift) {
                val c = cost(dx, dy)
                if (c < bestCost) {
                    bestCost = c
                    bestX = dx
                    bestY = dy
                }
                dx += 4
            }
            dy += 4
        }
        return bestX.toFloat() to bestY.toFloat()
    }

    private fun buildColorFilter(
        filter: VideoFilter,
        brightness: Float = 0f,
        contrast: Float = 1f,
        saturation: Float = 1f
    ): ColorMatrixColorFilter? {
        val safeBrightness = brightness.coerceIn(-100f, 100f)
        val safeContrast = contrast.coerceIn(0.1f, 3f)
        val safeSaturation = saturation.coerceIn(0f, 3f)
        val atDefaults = kotlin.math.abs(safeBrightness) < 0.001f &&
            kotlin.math.abs(safeContrast - 1f) < 0.001f &&
            kotlin.math.abs(safeSaturation - 1f) < 0.001f
        if (filter == VideoFilter.NORMAL && atDefaults) return null
        val cm = ColorMatrix()
        when (filter) {
            VideoFilter.NOIR_BW -> cm.setSaturation(0f)
            VideoFilter.CINEMATIC -> cm.set(
                floatArrayOf(
                    1.08f, 0f, 0f, 0f, 8f,
                    0f, 1.02f, 0f, 0f, 4f,
                    0f, 0f, 0.94f, 0f, -6f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            VideoFilter.CYBERPUNK -> cm.set(
                floatArrayOf(
                    1.25f, 0f, 0.15f, 0f, 6f,
                    0f, 1.0f, 0.25f, 0f, -4f,
                    0.2f, 0f, 1.3f, 0f, 12f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            VideoFilter.VINTAGE_90S -> cm.set(
                floatArrayOf(
                    1.08f, 0.08f, 0f, 0f, 12f,
                    0f, 0.98f, 0.04f, 0f, 6f,
                    0f, 0f, 0.82f, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            VideoFilter.VIVID_WARM -> cm.set(
                floatArrayOf(
                    1.22f, 0f, 0f, 0f, 10f,
                    0f, 1.08f, 0f, 0f, 4f,
                    0f, 0f, 0.85f, 0f, -8f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            VideoFilter.EMERALD -> cm.set(
                floatArrayOf(
                    0.88f, 0f, 0f, 0f, -4f,
                    0f, 1.15f, 0f, 0f, 8f,
                    0f, 0f, 0.96f, 0f, 4f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            VideoFilter.NORMAL -> {}
        }
        if (!atDefaults) {
            val adjust = ColorMatrix()
            adjust.setSaturation(safeSaturation)
            val contrastScale = safeContrast
            val contrastTranslate = (1f - contrastScale) * 127.5f
            val brightnessTranslate = safeBrightness * 1.275f
            val contrastMatrix = ColorMatrix(
                floatArrayOf(
                    contrastScale, 0f, 0f, 0f, contrastTranslate + brightnessTranslate,
                    0f, contrastScale, 0f, 0f, contrastTranslate + brightnessTranslate,
                    0f, 0f, contrastScale, 0f, contrastTranslate + brightnessTranslate,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            adjust.postConcat(contrastMatrix)
            cm.postConcat(adjust)
        }
        return ColorMatrixColorFilter(cm)
    }

    private fun loadOverlayBitmap(uri: Uri?, maxDimensionPx: Int = 1080): Bitmap? {
        if (uri == null) return null
        return try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            var inSample = 1
            val maxSide = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
            if (maxSide > maxDimensionPx && maxDimensionPx > 0) {
                while ((maxSide / inSample) > maxDimensionPx) {
                    inSample *= 2
                }
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = inSample.coerceAtLeast(1)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            }
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Throwable) {
            null
        }
    }

    private fun interpolateKeyframeValue(
        keyframes: List<VideoKeyframe>,
        property: VideoKeyframeProperty,
        timeMs: Long,
        defaultVal: Float
    ): Float {
        val matching = keyframes.filter { it.property == property }.sortedBy { it.timestampMs }
        if (matching.isEmpty()) return defaultVal
        if (matching.size == 1 || timeMs <= matching.first().timestampMs) return matching.first().value
        if (timeMs >= matching.last().timestampMs) return matching.last().value
        for (i in 0 until matching.lastIndex) {
            val a = matching[i]
            val b = matching[i + 1]
            if (timeMs in a.timestampMs..b.timestampMs) {
                val span = (b.timestampMs - a.timestampMs).coerceAtLeast(1L).toFloat()
                val frac = ((timeMs - a.timestampMs).toFloat() / span).coerceIn(0f, 1f)
                return a.value + (b.value - a.value) * frac
            }
        }
        return defaultVal
    }

    private fun drawTransformedBitmap(
        canvas: Canvas,
        bitmap: Bitmap,
        outW: Int,
        outH: Int,
        rotationDeg: Int,
        flipH: Boolean,
        flipV: Boolean,
        fitMode: AspectRatioFitMode,
        paint: Paint,
        extraScale: Float = 1.0f
    ) {
        val bw = bitmap.width.coerceAtLeast(1).toFloat()
        val bh = bitmap.height.coerceAtLeast(1).toFloat()
        val rotated = rotationDeg == 90 || rotationDeg == 270
        val effW = if (rotated) bh else bw
        val effH = if (rotated) bw else bh
        val scale = (if (fitMode == AspectRatioFitMode.CENTER_CROP) {
            maxOf(outW / effW, outH / effH)
        } else {
            minOf(outW / effW, outH / effH)
        }) * extraScale.coerceIn(0.4f, 2.5f)
        val m = Matrix()
        m.postTranslate(-bw / 2f, -bh / 2f)
        if (rotationDeg != 0) m.postRotate(rotationDeg.toFloat())
        m.postScale(if (flipH) -scale else scale, if (flipV) -scale else scale)
        m.postTranslate(outW / 2f, outH / 2f)
        canvas.drawBitmap(bitmap, m, paint)
    }

    private fun drawBlurMosaicOverlay(
        canvas: Canvas,
        frame: Bitmap?,
        outW: Int,
        outH: Int,
        blurConfig: BlurRegionConfig
    ) {
        val region = RectF(outW * 0.15f, outH * 0.65f, outW * 0.85f, outH * 0.85f)
        if (blurConfig.isMosaic && frame != null) {
            val tinyW = (24 - (blurConfig.intensity * 14f).toInt()).coerceIn(6, 28)
            val tinyH = (12 - (blurConfig.intensity * 6f).toInt()).coerceIn(4, 16)
            val pixelated = Bitmap.createScaledBitmap(frame, tinyW, tinyH, false)
            val sharpPaint = Paint().apply { isFilterBitmap = false }
            canvas.save()
            canvas.clipRect(region)
            canvas.drawBitmap(pixelated, null, RectF(0f, 0f, outW.toFloat(), outH.toFloat()), sharpPaint)
            canvas.restore()
            if (pixelated !== frame) pixelated.recycle()
        } else {
            val frost = Paint().apply {
                color = Color.argb((blurConfig.intensity * 210).toInt().coerceIn(80, 225), 24, 24, 32)
            }
            canvas.drawRoundRect(region, 18f, 18f, frost)
        }
    }

    private fun drawTextOverlay(
        canvas: Canvas,
        text: String,
        position: TextOverlayPosition,
        animStyle: TextAnimationStyle,
        progress: Float,
        outW: Int,
        outH: Int,
        bannerPaint: Paint,
        textPaint: Paint
    ) {
        val baseY = when (position) {
            TextOverlayPosition.TOP_HEADER -> outH * 0.13f
            TextOverlayPosition.CENTER_TITLE -> outH * 0.50f
            TextOverlayPosition.BOTTOM_SUBTITLE -> outH * 0.80f
        }
        canvas.drawRect(0f, baseY - 46f, outW.toFloat(), baseY + 22f, bannerPaint)
        when (animStyle) {
            TextAnimationStyle.STATIC -> canvas.drawText(text, outW / 2f, baseY + 6f, textPaint)
            TextAnimationStyle.SCROLLING_TICKER -> {
                val x = outW * (1.2f - progress * 1.4f)
                canvas.drawText(text, x, baseY + 6f, textPaint)
            }
            TextAnimationStyle.TYPING_ANIMATION -> {
                val chars = ((text.length * (progress * 1.15f).coerceIn(0f, 1f)).toInt()).coerceIn(1, text.length)
                canvas.drawText(text.substring(0, chars), outW / 2f, baseY + 6f, textPaint)
            }
        }
    }

    private fun drawVfxOverlay(
        canvas: Canvas,
        vfx: VideoVfx,
        frameIdx: Int,
        fps: Int,
        outW: Int,
        outH: Int
    ) {
        when (vfx) {
            VideoVfx.CINEMATIC_LETTERBOX -> {
                val bar = outH * 0.10f
                val black = Paint().apply { color = Color.BLACK }
                canvas.drawRect(0f, 0f, outW.toFloat(), bar, black)
                canvas.drawRect(0f, outH - bar, outW.toFloat(), outH.toFloat(), black)
            }
            VideoVfx.VIGNETTE -> {
                val grad = RadialGradient(
                    outW / 2f, outH / 2f, maxOf(outW, outH) * 0.65f,
                    intArrayOf(Color.TRANSPARENT, Color.argb(175, 0, 0, 0)),
                    floatArrayOf(0.55f, 1.0f), Shader.TileMode.CLAMP
                )
                val p = Paint().apply { shader = grad }
                canvas.drawRect(0f, 0f, outW.toFloat(), outH.toFloat(), p)
            }
            VideoVfx.GLITCH_SCANLINES -> {
                val scan = Paint().apply { color = Color.BLACK; alpha = 64; strokeWidth = 3f }
                var y = 0f
                while (y < outH) {
                    canvas.drawLine(0f, y, outW.toFloat(), y, scan)
                    y += 8f
                }
            }
            VideoVfx.VHS_TIMESTAMP -> {
                val vhsPaint = Paint().apply { color = Color.YELLOW; textSize = 26f; isFakeBoldText = true }
                val recPaint = Paint().apply { color = Color.RED }
                if (frameIdx % fps < (fps * 2 / 3)) {
                    canvas.drawCircle(40f, 40f, 11f, recPaint)
                }
                val sec = frameIdx / fps
                canvas.drawText("REC [SP]", 64f, 48f, vhsPaint)
                canvas.drawText(String.format("PLAY 00:%02d", sec), 32f, outH - 28f, vhsPaint)
            }
            VideoVfx.NONE -> {}
        }
    }
}
