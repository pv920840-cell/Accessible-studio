package com.example.video

import android.net.Uri
import java.util.UUID

enum class VideoToolSection(val title: String, val spokenSummary: String) {
    TIMELINE("Timeline", "Timeline trimming, middle cut, merge clips, slideshow and snapshot highlights"),
    AUDIO_MUSIC("Audio & Mic", "Narration recorder, multi-music ducking, sound effects, audio manager, noise reducer, and audio extraction"),
    OVERLAYS("Overlays", "Text overlay studio with ticker and typing effects, blur mosaic editor, image overlay, subtitles, filters and VFX"),
    TRANSFORM("Transform", "Speed changer with pitch lock, resize resolution, aspect ratio, rotate flip, and reverse video"),
    TOOLS("Convert & Meta", "Compressor, format converter, video to GIF, frame extractor, silence remover, and metadata editor")
}

enum class VideoStudioFeatureButton(
    val section: VideoToolSection,
    val title: String,
    val tag: String,
    val shortDescription: String
) {
    TRIMMER(
        section = VideoToolSection.TIMELINE,
        title = "Video Trimmer",
        tag = "trimmer",
        shortDescription = "Keep one contiguous range between Start and Finish markers, trimming ends away."
    ),
    MULTI_TRIM(
        section = VideoToolSection.TIMELINE,
        title = "Video Multi trim",
        tag = "multi_trim",
        shortDescription = "Select two or more kept highlight ranges and stitch them into one video."
    ),
    DELETE_PART(
        section = VideoToolSection.TIMELINE,
        title = "Video Delete part",
        tag = "delete_part",
        shortDescription = "Cut out one unwanted middle section and ripple-join the remaining clip."
    ),
    MULTI_DELETE(
        section = VideoToolSection.TIMELINE,
        title = "Video Multi delete",
        tag = "multi_delete",
        shortDescription = "Mark several unwanted segments anywhere on the timeline and delete all of them."
    ),
    SPLITTER(
        section = VideoToolSection.TIMELINE,
        title = "Video Splitter",
        tag = "splitter",
        shortDescription = "Drop exact manual split markers at playhead to divide the clip into parts."
    ),
    AUTO_SPLITTER(
        section = VideoToolSection.TIMELINE,
        title = "Video Auto splitter",
        tag = "auto_splitter",
        shortDescription = "Split automatically into equal segments by duration, clip count, or target MB size."
    ),
    MULTI_TRACK_TIMELINE(
        section = VideoToolSection.TIMELINE,
        title = "Multi-Track Timeline",
        tag = "multi_track_timeline",
        shortDescription = "Manage parallel video and audio tracks with Track Lock, Ripple Edit, Speech Jump, and Speed."
    ),
    BOOKMARKS_CHAPTERS(
        section = VideoToolSection.TIMELINE,
        title = "Bookmarks & Chapters",
        tag = "bookmarks_chapters",
        shortDescription = "Save timestamped notes and named scene chapters with instant prev/next marker jumps."
    ),
    CUTTER(
        section = VideoToolSection.TIMELINE,
        title = "Non-Destructive Cutter",
        tag = "cutter",
        shortDescription = "Preview and mark cut ranges without altering your original source video."
    ),
    SNAPSHOT_GLIMPSE(
        section = VideoToolSection.TIMELINE,
        title = "Snapshot & Glimpse",
        tag = "snapshot_glimpse",
        shortDescription = "Capture short 2-second highlight glimpses around the playhead for quick export."
    ),
    MERGER(
        section = VideoToolSection.TIMELINE,
        title = "Video Merger",
        tag = "merger",
        shortDescription = "Reorder and join multiple video clips sequentially into a single file."
    ),
    SLIDESHOW_BLANK(
        section = VideoToolSection.TIMELINE,
        title = "Slideshow & Blank Clip",
        tag = "slideshow_blank",
        shortDescription = "Build a timed photo slideshow with music or create a blank video canvas."
    ),

    NARRATION(
        section = VideoToolSection.AUDIO_MUSIC,
        title = "Narration Recorder",
        tag = "narration",
        shortDescription = "Record microphone voiceover segments synced directly to the video playhead."
    ),
    TEXT_TO_SPEECH(
        section = VideoToolSection.AUDIO_MUSIC,
        title = "Text to Speech",
        tag = "text_to_speech",
        shortDescription = "Type words, pick any voice this phone has, hear it first, and drop it on its own track."
    ),
    MULTI_MUSIC(
        section = VideoToolSection.AUDIO_MUSIC,
        title = "Multi Music & Ducking",
        tag = "multi_music",
        shortDescription = "Layer background music tracks with automatic volume ducking during speech."
    ),
    SOUND_EFFECTS(
        section = VideoToolSection.AUDIO_MUSIC,
        title = "Sound Effects & Freeze",
        tag = "sound_effects",
        shortDescription = "Insert built-in or custom sound effects with optional freeze-frame pauses."
    ),
    AUDIO_MANAGER(
        section = VideoToolSection.AUDIO_MUSIC,
        title = "Mute / Replace Audio",
        tag = "audio_manager",
        shortDescription = "Adjust original track volume, mute audio completely, or swap in a new track."
    ),
    NOISE_REDUCER(
        section = VideoToolSection.AUDIO_MUSIC,
        title = "Adaptive Noise Reducer",
        tag = "noise_reducer",
        shortDescription = "Clean background hum, hiss, and wind noise while preserving spoken clarity."
    ),
    VIDEO_TO_AUDIO(
        section = VideoToolSection.AUDIO_MUSIC,
        title = "Video to Audio",
        tag = "video_to_audio",
        shortDescription = "Extract the video soundtrack offline into MP3, WAV, M4A, AAC, or FLAC."
    ),
    VOICE_CHAIN(
        section = VideoToolSection.AUDIO_MUSIC,
        title = "Studio Voice on the Video",
        tag = "video_voice_chain",
        shortDescription = "Shape the video's own sound at export: rumble cut, tone, compressor, loudness and peak ceiling, every number a slider."
    ),
    AUDIO_PROCESSORS(
        section = VideoToolSection.AUDIO_MUSIC,
        title = "Audio Enhancer",
        tag = "video_audio_processors",
        shortDescription = "Eleven processors on the video's sound at export, each with its own card and Apply, plus a level check before and after."
    ),
    CLEAN_AUDIO_ONE_CLICK(
        section = VideoToolSection.AUDIO_MUSIC,
        title = "Clean Audio in One Click",
        tag = "video_clean_audio",
        shortDescription = "The five steps in one press on the video's own sound at export: peaks set to minus 0.3 dBFS, noise out from a profile learned from the opening, low rolloff, compressor at minus 15 and 2.7 to 1, peaks held at minus 0.3 decibels."
    ),

    TEXT_OVERLAY(
        section = VideoToolSection.OVERLAYS,
        title = "Text Overlay Studio",
        tag = "text_overlay",
        shortDescription = "Add static titles, scrolling tickers, or typing text overlays at top, center, or bottom."
    ),
    BLUR_MOSAIC(
        section = VideoToolSection.OVERLAYS,
        title = "Blur & Mosaic",
        tag = "blur_mosaic",
        shortDescription = "Hide regions with soft blur or pixel mosaic during a chosen time window."
    ),
    IMAGE_OVERLAY(
        section = VideoToolSection.OVERLAYS,
        title = "Image Overlay",
        tag = "image_overlay",
        shortDescription = "Overlay a logo, watermark, or photo onto the video frame with timing control."
    ),
    CAPTIONS(
        section = VideoToolSection.OVERLAYS,
        title = "Automatic Captions",
        tag = "captions",
        shortDescription = "Write captions from the video's own sound, using the phone's speech engine or the app's model, and review every one."
    ),
    SUBTITLES(
        section = VideoToolSection.OVERLAYS,
        title = "Burn Subtitles",
        tag = "subtitles",
        shortDescription = "Import SRT or VTT captions or paste timed subtitles to burn onto the video."
    ),
    COLOR_FILTERS(
        section = VideoToolSection.OVERLAYS,
        title = "Color Filters",
        tag = "color_filters",
        shortDescription = "Apply noir monochrome, cinematic, vintage, warm, or emerald color grades."
    ),
    VFX_EFFECTS(
        section = VideoToolSection.OVERLAYS,
        title = "VFX Effects",
        tag = "vfx_effects",
        shortDescription = "Add vignette shading, widescreen letterbox bars, scanlines, or VHS stamp effects."
    ),
    KEYFRAMES_TRANSITIONS(
        section = VideoToolSection.OVERLAYS,
        title = "Keyframes & Transitions",
        tag = "keyframes_transitions",
        shortDescription = "Animate start/end scale and opacity keyframes plus clip transitions and audio crossfades."
    ),

    SPEED_CHANGER(
        section = VideoToolSection.TRANSFORM,
        title = "Speed Changer",
        tag = "speed_changer",
        shortDescription = "Adjust playback speed from 0.25x to 4.0x with optional voice pitch preservation."
    ),
    RESIZE_RESOLUTION(
        section = VideoToolSection.TRANSFORM,
        title = "Resize & Resolution",
        tag = "resize_resolution",
        shortDescription = "Scale video output to 1080p, 720p, 480p, 360p, or custom dimensions."
    ),
    ASPECT_RATIO(
        section = VideoToolSection.TRANSFORM,
        title = "Aspect Ratio",
        tag = "aspect_ratio",
        shortDescription = "Reframe clip for landscape 16:9, vertical 9:16 reels, or square 1:1 with fit/crop."
    ),
    ROTATE_FLIP_REVERSE(
        section = VideoToolSection.TRANSFORM,
        title = "Rotate, Flip & Reverse",
        tag = "rotate_flip_reverse",
        shortDescription = "Rotate 90/180/270 degrees, mirror horizontally or vertically, or reverse video playback."
    ),

    SILENCE_REMOVER(
        section = VideoToolSection.TOOLS,
        title = "Silence Remover",
        tag = "silence_remover",
        shortDescription = "Detect quiet pauses by decibel threshold and mark them for automatic removal."
    ),
    VIDEO_COMPRESSOR(
        section = VideoToolSection.TOOLS,
        title = "Video Compressor",
        tag = "video_compressor",
        shortDescription = "Shrink video file size with High, Balanced, Small, or custom bitrate presets."
    ),
    FORMAT_CONVERTER(
        section = VideoToolSection.TOOLS,
        title = "Format Converter",
        tag = "format_converter",
        shortDescription = "Remux or convert your video container to MP4, MKV, MOV, AVI, or WEBM."
    ),
    GIF_FRAME_EXTRACTOR(
        section = VideoToolSection.TOOLS,
        title = "GIF & Frame Extractor",
        tag = "gif_frame_extractor",
        shortDescription = "Capture a still photo frame at playhead or render an animated looping GIF."
    ),
    METADATA_TAGS(
        section = VideoToolSection.TOOLS,
        title = "Metadata & Tags",
        tag = "metadata_tags",
        shortDescription = "View stream codec specs and embed title, artist, and album tags into exported video."
    );

    companion object {
        fun forSection(section: VideoToolSection): List<VideoStudioFeatureButton> =
            entries.filter { it.section == section }
    }
}

enum class SoundEffectPreset(val displayName: String, val freqHz: Float) {
    CHIME("Crystal Chime", 880f),
    POP("Bubble Pop", 520f),
    SWOOSH("Whoosh Transition", 240f),
    BELL("Studio Bell", 1046f),
    BEEP("Notification Beep", 740f),
    DRUM_HIT("Punchy Drum", 110f),
    CUSTOM_FILE("Imported Audio SFX", 0f)
}

data class SoundEffectOverlay(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val preset: SoundEffectPreset = SoundEffectPreset.CHIME,
    val customUri: Uri? = null,
    val timestampMs: Long = 0L,
    val durationMs: Long = 1500L,
    val volume: Float = 0.9f,
    val freezeFrameAtTimestamp: Boolean = false,
    val fadeInMs: Long = 0L,
    val fadeOutMs: Long = 0L
)

data class NarrationSegment(
    val id: String = UUID.randomUUID().toString(),
    val label: String,
    val startMs: Long = 0L,
    val pcmSamples: ShortArray = ShortArray(0),
    val durationMs: Long = 0L,
    val volume: Float = 1f,
    val filePath: String? = null
)

data class MusicLayerTrack(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val uri: Uri,
    val startMs: Long = 0L,
    val volume: Float = 0.6f,
    val loop: Boolean = true,
    val durationMs: Long = 0L,
    val fadeInMs: Long = 0L,
    val fadeOutMs: Long = 0L
)

enum class TextAnimationStyle(val label: String) {
    STATIC("Static Subtitle"),
    SCROLLING_TICKER("Scrolling News Ticker"),
    TYPING_ANIMATION("Typing Animation")
}

data class BlurRegionConfig(
    val enabled: Boolean = false,
    val startMs: Long = 0L,
    val endMs: Long = 4000L,
    val intensity: Float = 0.6f,
    val isMosaic: Boolean = true
)

/** How hard the stabiliser works, and how much of the frame it crops to hide the movement. */
enum class StabilizationLevel(val label: String, val cropPercent: Float) {
    OFF("Off", 0f),
    LOW("Low", 0.04f),
    MEDIUM("Medium", 0.08f),
    HIGH("High", 0.12f)
}

/** Which corner a picture-in-picture video sits in. */
enum class PipCorner(val label: String) {
    TOP_LEFT("top left"),
    TOP_RIGHT("top right"),
    BOTTOM_LEFT("bottom left"),
    BOTTOM_RIGHT("bottom right")
}

/** A second video shown small over the main picture. */
data class VideoOverlayConfig(
    val uri: Uri? = null,
    val displayName: String = "",
    val startMs: Long = 0L,
    val endMs: Long = 6000L,
    val scalePercent: Float = 0.3f,
    val corner: PipCorner = PipCorner.TOP_RIGHT
)

data class ImageOverlayConfig(
    val uri: Uri? = null,
    val displayName: String = "",
    val startMs: Long = 0L,
    val endMs: Long = 4000L,
    val scalePercent: Float = 0.35f,
    val imageWidth: Int = 0,
    val imageHeight: Int = 0,
    val mismatchWarning: String? = null
)

data class SnapshotGlimpseItem(
    val id: String = UUID.randomUUID().toString(),
    val label: String,
    val startMs: Long,
    val endMs: Long
)

data class VideoCutSegment(
    val id: String = UUID.randomUUID().toString(),
    val startMs: Long,
    val endMs: Long
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)
}

enum class CompressorQuality(val label: String, val crfLabel: String, val bitrateBps: Int) {
    HIGH("High Quality", "CRF 18 • Sharp", 4_000_000),
    MEDIUM("Balanced", "CRF 23 • Standard", 1_800_000),
    LOW("Small Size", "CRF 28 • Compact", 800_000),
    CUSTOM("Custom Bitrate", "Custom CRF", 1_500_000)
}

enum class VideoResolutionPreset(val label: String, val targetWidth: Int, val targetHeight: Int) {
    ORIGINAL("Original", 0, 0),
    RES_1080P("1080p Full HD", 1920, 1080),
    RES_720P("720p HD", 1280, 720),
    RES_480P("480p SD", 854, 480),
    RES_360P("360p Compact", 640, 360),
    CUSTOM("Custom", 1280, 720)
}

enum class AspectRatioFitMode(val label: String) {
    LETTERBOX("Letterbox (Fit)"),
    CENTER_CROP("Crop (Fill)")
}

enum class VideoRotation(val label: String, val degrees: Int) {
    DEG_0("0° Normal", 0),
    DEG_90("90° CW", 90),
    DEG_180("180° Flip", 180),
    DEG_270("270° CCW", 270)
}

enum class VideoFormatOption(val extension: String, val label: String, val mimeType: String) {
    MP4("mp4", "MP4 (H.264)", "video/mp4"),
    MKV("mkv", "MKV (Matroska)", "video/x-matroska"),
    MOV("mov", "MOV (QuickTime)", "video/quicktime"),
    AVI("avi", "AVI (Legacy)", "video/x-msvideo"),
    WEBM("webm", "WEBM (Web)", "video/webm")
}

/** One spoken word with times the recognizer actually measured for it. */
data class CaptionWord(
    val text: String,
    val startMs: Long,
    val endMs: Long
)

data class SubtitleCue(
    val startMs: Long,
    val endMs: Long,
    val text: String,
    /** Word times, present only when the engine that made this caption measured them. Empty for
     *  captions that carry one time range for the whole line, so a word cut is never guessed. */
    val wordTimings: List<CaptionWord> = emptyList(),
    /** Words the model was unsure of. Kept beside the words, never inside them, so nothing
     *  drawn into the video or read aloud can ever contain a bracket. */
    val uncertainWords: List<String> = emptyList()
)

data class VideoMetadataDetails(
    val durationMs: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val fps: Int = 30,
    val bitrateKbps: Int = 0,
    val videoCodec: String = "H.264 / AVC",
    val audioCodec: String = "AAC",
    val audioChannels: Int = 1,
    val fileSizeBytes: Long = 0L,
    val hasAudio: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val album: String = "Accessible Studio",
    val genre: String = "Video"
)

enum class AutoSplitMode(val label: String) {
    BY_LENGTH("Split by length"),
    BY_FILE_COUNT("Split into number of files"),
    BY_FILE_SIZE("Split by file size (MB)")
}

enum class VideoTrackKind(val label: String) {
    VIDEO("Video Track"),
    ORIGINAL_AUDIO("Original Audio Track"),
    NARRATION("Narration Voice Track"),
    MUSIC("Background Music Track"),
    SFX("Sound Effects Track")
}

data class VideoTimelineTrackState(
    val kind: VideoTrackKind,
    val isLocked: Boolean = false,
    val isMuted: Boolean = false,
    val isSolo: Boolean = false
)

fun defaultVideoTracksState(): List<VideoTimelineTrackState> = listOf(
    VideoTimelineTrackState(VideoTrackKind.VIDEO),
    VideoTimelineTrackState(VideoTrackKind.ORIGINAL_AUDIO),
    VideoTimelineTrackState(VideoTrackKind.NARRATION),
    VideoTimelineTrackState(VideoTrackKind.MUSIC),
    VideoTimelineTrackState(VideoTrackKind.SFX)
)

data class VideoTimestampBookmark(
    val id: String = UUID.randomUUID().toString(),
    val timestampMs: Long,
    val note: String = ""
)

data class VideoChapterMarker(
    val id: String = UUID.randomUUID().toString(),
    val timestampMs: Long,
    val label: String
)

enum class VideoKeyframeProperty(val label: String, val minValue: Float, val maxValue: Float, val defaultValue: Float) {
    OPACITY("Opacity", 0.1f, 1.0f, 1.0f),
    SCALE("Zoom Scale", 0.5f, 2.0f, 1.0f)
}

data class VideoKeyframe(
    val id: String = UUID.randomUUID().toString(),
    val timestampMs: Long,
    val property: VideoKeyframeProperty,
    val value: Float
)

enum class VideoTransitionType(val label: String) {
    NONE("No Transition"),
    FADE_BLACK("Fade Through Black"),
    CROSS_DISSOLVE("Cross Dissolve"),
    SLIDE_LEFT("Slide Wipe Left")
}

data class VideoTransitionSpec(
    val type: VideoTransitionType = VideoTransitionType.NONE,
    val durationMs: Long = 600L,
    val audioCrossfadeMs: Long = 500L
)

enum class VideoExportQualityPreset(
    val title: String,
    val description: String,
    val resolutionPreset: VideoResolutionPreset,
    val compressorQuality: CompressorQuality,
    val tagKey: String
) {
    ORIGINAL(
        title = "Original Quality",
        description = "Keeps source resolution with sharp CRF 18 bitrate",
        resolutionPreset = VideoResolutionPreset.ORIGINAL,
        compressorQuality = CompressorQuality.HIGH,
        tagKey = "original"
    ),
    HIGH_1080P(
        title = "High (1080p Full HD)",
        description = "1920x1080 crisp high-bitrate video",
        resolutionPreset = VideoResolutionPreset.RES_1080P,
        compressorQuality = CompressorQuality.HIGH,
        tagKey = "1080p"
    ),
    MEDIUM_720P(
        title = "Balanced (720p HD)",
        description = "1280x720 balanced clarity and smaller file size",
        resolutionPreset = VideoResolutionPreset.RES_720P,
        compressorQuality = CompressorQuality.MEDIUM,
        tagKey = "720p"
    ),
    LOW_480P(
        title = "Compact (480p SD)",
        description = "854x480 fast export and easy sharing",
        resolutionPreset = VideoResolutionPreset.RES_480P,
        compressorQuality = CompressorQuality.LOW,
        tagKey = "480p"
    )
}
