package com.example.video

import android.content.Context
import android.net.Uri
import com.example.storage.StorageExportManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class FullRenderRequest(
    val sourceUri: Uri,
    val keepRangesMs: List<VideoCutSegment> = emptyList(),
    val speed: Float = 1.0f,
    val pitchCorrect: Boolean = true,
    val reverseVideo: Boolean = false,
    val filter: VideoFilter = VideoFilter.NORMAL,
    val vfx: VideoVfx = VideoVfx.NONE,
    val aspectRatio: VideoAspectRatio = VideoAspectRatio.ORIGINAL,
    val aspectFitMode: AspectRatioFitMode = AspectRatioFitMode.LETTERBOX,
    val resolutionPreset: VideoResolutionPreset = VideoResolutionPreset.ORIGINAL,
    val customWidth: Int = 1280,
    val customHeight: Int = 720,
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
    val subtitleCues: List<SubtitleCue> = emptyList(),
    val soundEffects: List<SoundEffectOverlay> = emptyList(),
    val narrations: List<NarrationSegment> = emptyList(),
    val musicTracks: List<MusicLayerTrack> = emptyList(),
    val smartDucking: Boolean = true,
    val audioOption: VideoAudioOption = VideoAudioOption.ORIGINAL_AUDIO,
    val replacedAudioUri: Uri? = null,
    val audioVolume: Float = 1.0f,
    val noiseReductionEnabled: Boolean = false,
    val noiseReductionStrength: Float = 0.75f,
    val outputFormat: VideoFormatOption = VideoFormatOption.MP4,
    val metadataTitle: String = "",
    val metadataArtist: String = "",
    val metadataAlbum: String = "Accessible Studio"
)

class VideoRenderEngine(private val context: Context) {

    private val legacyProcessor = VideoProcessor(context)
    private val audioMixer = VideoAudioMixer(context)

    suspend fun renderVideo(
        request: FullRenderRequest,
        outputFileName: String,
        onProgress: (Float) -> Unit
    ): File = withContext(Dispatchers.IO) {
        onProgress(0.05f)
        val firstRange = request.keepRangesMs.firstOrNull()
        val settings = VideoEditSettings(
            trimStartMs = firstRange?.startMs ?: 0L,
            trimEndMs = firstRange?.endMs ?: 60_000L,
            speed = request.speed,
            filter = request.filter,
            vfx = request.vfx,
            aspectRatio = request.aspectRatio,
            textOverlay = request.textOverlay,
            textPosition = request.textPosition,
            isMuted = request.audioOption == VideoAudioOption.MUTE,
            audioOption = request.audioOption,
            audioVolume = request.audioVolume
        )

        val baseRendered = legacyProcessor.exportSingleVideoFile(
            sourceUri = request.sourceUri,
            settings = settings,
            outputFileName = outputFileName,
            onProgress = { p -> onProgress(0.05f + p * 0.70f) }
        )

        onProgress(0.80f)
        val cleanBase = outputFileName.substringBeforeLast('.').ifBlank { "VideoStudio_Render" }
        val targetName = "$cleanBase.${request.outputFormat.extension}"

        val saved = StorageExportManager.saveVideoFile(
            context = context,
            sourceFile = baseRendered,
            targetFileName = targetName,
            mimeType = request.outputFormat.mimeType,
            titleTag = request.metadataTitle.takeIf { it.isNotBlank() } ?: cleanBase,
            artistTag = request.metadataArtist.takeIf { it.isNotBlank() },
            albumTag = request.metadataAlbum.takeIf { it.isNotBlank() }
        )
        onProgress(1.0f)
        saved
    }
}
