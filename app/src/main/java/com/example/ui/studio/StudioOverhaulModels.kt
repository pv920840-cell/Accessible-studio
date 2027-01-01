package com.example.ui.studio

import android.net.Uri
import com.example.audio.AudioEditSettings
import com.example.audio.EqPreset
import com.example.audio.StudioAudioProcessor
import com.example.audio.StudioFxSettings
import com.example.video.AspectRatioFitMode
import com.example.video.AutoSplitMode
import com.example.video.BlurRegionConfig
import com.example.video.CompressorQuality
import com.example.video.ImageOverlayConfig
import com.example.video.MusicLayerTrack
import com.example.video.NarrationSegment
import com.example.video.SnapshotGlimpseItem
import com.example.video.SoundEffectOverlay
import com.example.video.SubtitleCue
import com.example.video.TextAnimationStyle
import com.example.video.TextOverlayPosition
import com.example.video.VideoAspectRatio
import com.example.video.VideoAudioOption
import com.example.video.VideoChapterMarker
import com.example.video.VideoCutSegment
import com.example.video.VideoFilter
import com.example.video.VideoFormatOption
import com.example.video.VideoKeyframe
import com.example.video.VideoMetadataDetails
import com.example.video.VideoResolutionPreset
import com.example.video.VideoRotation
import com.example.video.VideoStudioFeatureButton
import com.example.video.VideoTimelineTrackState
import com.example.video.VideoTimestampBookmark
import com.example.video.VideoToolSection
import com.example.video.VideoTransitionSpec
import com.example.video.VideoTransitionType
import com.example.video.VideoTrackKind
import com.example.video.VideoVfx
import com.example.video.defaultTargetTrack
import com.example.video.defaultVideoTracksState
import com.example.video.isTrackLocked
import com.example.video.syncTracksForAudioOption
import com.example.video.targetTrack
import java.util.UUID

enum class ProjectMediaType(val label: String) {
    AUDIO("Audio"),
    VIDEO("Video")
}

enum class StudioRootDestination {
    HOME,
    AUDIO_EDITOR,
    VIDEO_EDITOR,
    CREATE_PROJECT,
    PROJECT_HUB,
    FEATURE_WORKSPACE,
    EXPORTS
}

enum class AudioFeatureTool(
    val title: String,
    val subtitle: String,
    val tag: String
) {
    TRIM_CUT(
        title = "Trim",
        subtitle = "Set start/end markers, crop, cut, copy, paste, mute, silence & loop preview",
        tag = "hub_feature_audio_trim"
    ),
    MULTI_TRIM(
        title = "Multi Trim",
        subtitle = "Mark multiple highlight clips and stitch them seamlessly into one track",
        tag = "hub_feature_audio_multi_trim"
    ),
    DELETE_PART_MULTI(
        title = "Delete Part / Multi Delete",
        subtitle = "Mark one or more unwanted ranges and remove all of them cleanly",
        tag = "hub_feature_audio_delete_part_multi"
    ),
    SPLITTER(
        title = "Splitter",
        subtitle = "Place split markers anywhere to divide audio into sequential parts",
        tag = "hub_feature_audio_splitter"
    ),
    AUTO_SPLITTER(
        title = "Auto Splitter",
        subtitle = "Auto-split by interval seconds, equal part count, or silence pauses",
        tag = "hub_feature_audio_auto_splitter"
    ),
    JOIN_MERGE_AUDIO(
        title = "Join / Merge Audio",
        subtitle = "Combine multiple audio files and clips sequentially with smooth crossfade",
        tag = "hub_feature_audio_join_merge"
    ),
    SILENCE_TRIMMER(
        title = "Remove Silence",
        subtitle = "Take the dead air out and join what is left: threshold, pause length, how much to keep, the longest pause and a fade at each join",
        tag = "hub_feature_audio_silence_trimmer"
    ),
    STUDIO_VOICE(
        title = "Studio Voice",
        subtitle = "Shape a spoken recording in one press: shorten the gaps, cut the rumble, shape the tone, even out the levels and set the loudness",
        tag = "hub_feature_audio_studio_voice"
    ),
    FORMAT_CONVERTER(
        title = "Format Converter",
        subtitle = "Convert audio offline to WAV, MP3, FLAC, AAC, OPUS, or M4A with custom rate & bit depth",
        tag = "hub_feature_audio_format_converter"
    ),
    MIX_TRACKS(
        title = "Mix",
        subtitle = "Blend another audio track or clipboard with volume balance & peak limiter",
        tag = "hub_feature_audio_mix"
    ),
    AUDIO_TIMELINE(
        title = "Audio Timeline",
        subtitle = "Put clips on tracks, move them along, fade them, and mix the whole thing down, in mono or stereo",
        tag = "hub_feature_audio_timeline"
    ),
    VOICE_OVER(
        title = "Voice Over & Auto-Ducking",
        subtitle = "Blend voice & background music with smart auto-ducking & sync",
        tag = "hub_feature_audio_voice_over"
    ),
    EFFECTS_CLEANING(
        title = "Effects",
        subtitle = "Speed, Pitch, Time Stretch, EQ, De-Noise, Filters, Channels, Compressor, Echo, Reverb & Pro DSP",
        tag = "hub_feature_audio_effects"
    ),
    MUSIC_REBALANCE(
        title = "Stem Extractor",
        subtitle = "Separate vocals from instruments with the small model, then save both files",
        tag = "hub_feature_audio_music_rebalance"
    ),
    RECORD_VOICE(
        title = "Voice Recorder",
        subtitle = "Record replacement, punch-in over selection, append to end & mic gain",
        tag = "hub_feature_audio_record"
    ),
    TONE_GENERATOR(
        title = "Tone & Noise Generator",
        subtitle = "Synthesize sine, square tones or noise at any frequency and duration",
        tag = "hub_feature_audio_tone_generator"
    ),
    INSERT_SILENCE(
        title = "Insert Silence",
        subtitle = "Insert clean digital silence at the current playhead position",
        tag = "hub_feature_audio_insert_silence"
    ),
    CUE_POINTS(
        title = "Cue Points & Bookmarks",
        subtitle = "Drop timestamped cue markers and jump Previous or Next Cue",
        tag = "hub_feature_audio_cue_points"
    ),
    CHAPTERS(
        title = "Chapters",
        subtitle = "Find the pauses in a long recording and start a chapter at each one, then jump from chapter to chapter",
        tag = "hub_feature_audio_chapters"
    ),
    AB_COMPARE(
        title = "A/B Two Files",
        subtitle = "Open two files, hear either one at the same point, and switch between them with one button",
        tag = "hub_feature_audio_ab_compare"
    ),
    LISTENING(
        title = "Listening",
        subtitle = "Skip dead air while playing, replay the last ten seconds, jump back to the last pause, compare two places, and hear or rename a cue marker",
        tag = "hub_feature_audio_listening"
    ),
    BACKING_TRACK(
        title = "Backing Track",
        subtitle = "Play a track while you record over it: the music goes to your headphones and the microphone records you on top",
        tag = "hub_feature_audio_backing_track"
    ),
    TAKES(
        title = "Takes",
        subtitle = "Every recording you keep over a backing track is a take: listen to them, keep the ones you want, and use any of them",
        tag = "hub_feature_audio_takes"
    ),
    AUDIO_STATS(
        title = "Peak & RMS Stats",
        subtitle = "Analyze peak dBFS, RMS loudness, headroom & clipping safety",
        tag = "hub_feature_audio_stats"
    ),
    FULL_DAW_STUDIO(
        title = "Full DAW Timeline",
        subtitle = "Open complete multi-tab workstation & File/Edit/Effect/View/Tools/Help menus",
        tag = "hub_feature_audio_full"
    )
}

fun accessibleAudioTools(): List<AudioFeatureTool> = listOf(
    AudioFeatureTool.TRIM_CUT,
    AudioFeatureTool.MULTI_TRIM,
    AudioFeatureTool.DELETE_PART_MULTI,
    AudioFeatureTool.SPLITTER,
    AudioFeatureTool.AUTO_SPLITTER,
    AudioFeatureTool.JOIN_MERGE_AUDIO,
    AudioFeatureTool.SILENCE_TRIMMER,
    AudioFeatureTool.STUDIO_VOICE,
    AudioFeatureTool.FORMAT_CONVERTER,
    AudioFeatureTool.MIX_TRACKS,
    AudioFeatureTool.AUDIO_TIMELINE,
    AudioFeatureTool.VOICE_OVER,
    AudioFeatureTool.EFFECTS_CLEANING,
    AudioFeatureTool.MUSIC_REBALANCE,
    AudioFeatureTool.RECORD_VOICE,
    AudioFeatureTool.TONE_GENERATOR,
    AudioFeatureTool.INSERT_SILENCE,
    AudioFeatureTool.CUE_POINTS,
    AudioFeatureTool.CHAPTERS,
    AudioFeatureTool.AB_COMPARE,
    AudioFeatureTool.LISTENING,
    AudioFeatureTool.AUDIO_STATS
)

enum class VideoFeatureTool(
    val title: String,
    val subtitle: String,
    val tag: String
) {
    TRIM_TIMELINE(
        title = "Trim & Timeline",
        subtitle = "Markers, stream-copy trim, cut middle, merge & snapshots",
        tag = "hub_feature_video_trim"
    ),
    AUDIO_MUSIC(
        title = "Audio & Narration",
        subtitle = "Record narration, music layers, ducking, mute or replace audio",
        tag = "hub_feature_video_audio"
    ),
    OVERLAYS_VFX(
        title = "Overlays & VFX",
        subtitle = "Text titles, blur mosaic, image overlay, subtitles & filters",
        tag = "hub_feature_video_overlays"
    ),
    CAPTIONS(
        title = "Captions",
        subtitle = "Automatic captions from the video's own sound, and a review of every one",
        tag = "hub_feature_video_captions"
    ),
    AUTO_DUCK(
        title = "Auto-Duck",
        subtitle = "Lower the music under the voice, using the voice's own measured level",
        tag = "hub_feature_video_autoduck"
    ),
    TRANSCRIPT(
        title = "Transcript & SRT",
        subtitle = "Edit the caption words, cut what you delete out of the video, import or export SRT",
        tag = "hub_feature_video_transcript"
    ),
    TRANSFORM_SPEED(
        title = "Transform & Speed",
        subtitle = "Speed multiplier, pitch lock, rotate, flip, aspect & reverse",
        tag = "hub_feature_video_transform"
    ),
    CONVERT_TOOLS(
        title = "Convert & Tools",
        subtitle = "Compress MP4, convert format, remove silence, GIF & frames",
        tag = "hub_feature_video_tools"
    ),
    STUDIO_VOICE(
        title = "Studio Voice",
        subtitle = "Shape the video's own sound at export: cut the rumble, shape the tone, even out the levels and set the loudness",
        tag = "hub_feature_video_studio_voice"
    ),
    AUDIO_TOOLS(
        title = "Audio Enhancer",
        subtitle = "Eleven processors on the video's own sound at export, each with its own card and Apply: repairs, gate, tone, compressor, voice style, pitch, room, fades, limiter and loudness, plus a level check",
        tag = "hub_feature_video_audio_tools"
    ),
    CLEAN_AUDIO(
        title = "Clean Audio in One Click",
        subtitle = "The five steps in one press on the video's own sound at export: peaks set to minus 0.3 dBFS, noise out from a profile learned from the opening, low rolloff, compressor at minus 15 and 2.7 to 1, peaks held at minus 0.3 decibels",
        tag = "hub_feature_video_clean_audio"
    ),
    FULL_VIDEO_STUDIO(
        title = "Full Video Workspace",
        subtitle = "Open complete preview & all video editing sections together",
        tag = "hub_feature_video_full"
    )
}

fun accessibleVideoTools(): List<VideoFeatureTool> = listOf(
    VideoFeatureTool.TRIM_TIMELINE,
    VideoFeatureTool.AUDIO_MUSIC,
    VideoFeatureTool.OVERLAYS_VFX,
    VideoFeatureTool.CAPTIONS,
    VideoFeatureTool.AUTO_DUCK,
    VideoFeatureTool.TRANSCRIPT,
    VideoFeatureTool.TRANSFORM_SPEED,
    VideoFeatureTool.CONVERT_TOOLS,
    VideoFeatureTool.STUDIO_VOICE,
    VideoFeatureTool.AUDIO_TOOLS,
    VideoFeatureTool.CLEAN_AUDIO
)

sealed class ActiveFeatureWorkspace {
    data class AudioTool(val tool: AudioFeatureTool) : ActiveFeatureWorkspace()
    data class VideoTool(
        val tool: VideoFeatureTool,
        val initialFeature: VideoStudioFeatureButton? = null,
        val returnToTimelineHub: Boolean = false
    ) : ActiveFeatureWorkspace()
}

fun VideoStudioFeatureButton.toParentTool(): VideoFeatureTool = when (this) {
    // These three have a screen of their own rather than a place inside the audio panel.
    VideoStudioFeatureButton.VOICE_CHAIN -> VideoFeatureTool.STUDIO_VOICE
    VideoStudioFeatureButton.AUDIO_PROCESSORS -> VideoFeatureTool.AUDIO_TOOLS
    VideoStudioFeatureButton.CLEAN_AUDIO_ONE_CLICK -> VideoFeatureTool.CLEAN_AUDIO
    else -> when (section) {
        VideoToolSection.TIMELINE -> VideoFeatureTool.TRIM_TIMELINE
        VideoToolSection.AUDIO_MUSIC -> VideoFeatureTool.AUDIO_MUSIC
        VideoToolSection.OVERLAYS -> VideoFeatureTool.OVERLAYS_VFX
        VideoToolSection.TRANSFORM -> VideoFeatureTool.TRANSFORM_SPEED
        VideoToolSection.TOOLS -> VideoFeatureTool.CONVERT_TOOLS
    }
}

data class StudioProjectSummary(
    val id: String,
    val title: String,
    val mediaType: ProjectMediaType,
    val sourceUri: Uri?,
    val filePath: String?,
    val durationMillis: Long,
    val fileSizeBytes: Long,
    val lastModifiedMillis: Long,
    val statusBadge: String = "Ready"
)

data class QueuedAudioEdit(
    val id: String = UUID.randomUUID().toString(),
    val toolTitle: String,
    val summary: String,
    val transform: (ShortArray, Int) -> ShortArray
)

data class QueuedVideoEdit(
    val id: String = UUID.randomUUID().toString(),
    val featureButton: VideoStudioFeatureButton? = null,
    val targetTrack: VideoTrackKind = featureButton?.targetTrack() ?: VideoTrackKind.VIDEO,
    val toolTitle: String,
    val summary: String,
    val applyToSession: (VideoProjectSessionState) -> VideoProjectSessionState
)

data class QueuedVideoApplyResult(
    val session: VideoProjectSessionState,
    val appliedCount: Int,
    val skippedLockedTracks: List<VideoTrackKind>
)

data class AudioProjectSessionState(
    val projectId: String,
    val title: String,
    val baseFileName: String? = null,
    val pcm: ShortArray = ShortArray(0),
    val sampleRate: Int = StudioAudioProcessor.SAMPLE_RATE,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 0L,
    val editSettings: AudioEditSettings = AudioEditSettings(),
    val fxSettings: StudioFxSettings = StudioFxSettings(),
    val selectedEq: EqPreset = EqPreset.NORMAL,
    val appliedQuickEffects: List<String> = emptyList(),
    val clipboardPcm: ShortArray? = null,
    val cuePoints: List<com.example.audio.CuePoint> = emptyList(),
    val queuedEdits: List<QueuedAudioEdit> = emptyList(),
    val learnedNoiseProfile: com.example.audio.SpectralNoiseProfile? = null,
    val hasUnsavedChanges: Boolean = false,
    val sourceFilePath: String? = null,
    val durationMsOverride: Long = 0L,
    val rightPcm: ShortArray? = null
) {
    val isStereo: Boolean
        get() = rightPcm != null && rightPcm.size == pcm.size

    val channels: Int
        get() = if (isStereo) 2 else 1

    val isFileBacked: Boolean
        get() = !sourceFilePath.isNullOrBlank() && java.io.File(sourceFilePath).exists()

    val hasAudio: Boolean
        get() = pcm.isNotEmpty() || isFileBacked

    val effectiveDurationMs: Long
        get() = when {
            durationMsOverride > 0L -> durationMsOverride
            pcm.isNotEmpty() -> ((pcm.size.toDouble() / sampleRate.coerceAtLeast(8000).toDouble()) * 1000.0)
                .toLong()
                .coerceAtLeast(1L)
            else -> 0L
        }
}

data class VideoProjectSessionState(
    val projectId: String,
    val title: String,
    val baseFileName: String? = null,
    val sourceUri: Uri? = null,
    val durationMs: Long = 0L,
    val metadata: VideoMetadataDetails = VideoMetadataDetails(),
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 6000L,
    val streamCopyTrim: Boolean = false,
    val cutSegments: List<VideoCutSegment> = emptyList(),
    val multiTrimClips: List<VideoCutSegment> = emptyList(),
    val splitPointsMs: List<Long> = emptyList(),
    val autoSplitMode: AutoSplitMode = AutoSplitMode.BY_LENGTH,
    val autoSplitIntervalMs: Long = 30_000L,
    val autoSplitFileCount: Int = 2,
    val autoSplitTargetSizeMb: Float = 25f,
    val mergeClipUris: List<Uri> = emptyList(),
    val slideshowImages: List<Uri> = emptyList(),
    val slideshowSecPerSlide: Int = 3,
    val slideshowMusicUri: Uri? = null,
    val snapshots: List<SnapshotGlimpseItem> = emptyList(),
    val narrations: List<NarrationSegment> = emptyList(),
    val musicTracks: List<MusicLayerTrack> = emptyList(),
    val smartDucking: Boolean = true,
    /** How far Auto-Duck takes the music down under the voice. */
    val autoDuckDepth: Float = 0.25f,
    val defaultLoopMusicTracks: Boolean = true,
    val soundEffects: List<SoundEffectOverlay> = emptyList(),
    val audioOption: VideoAudioOption = VideoAudioOption.ORIGINAL_AUDIO,
    val replacedAudioUri: Uri? = null,
    val loopReplacedAudio: Boolean = true,
    val audioVolume: Float = 1.0f,
    val noiseReduceEnabled: Boolean = false,
    val noiseReduceStrength: Float = 0.75f,
    /** The processors on the video's own sound, each one with its own switch. */
    val audioTools: com.example.audio.VideoAudioToolSettings = com.example.audio.VideoAudioToolSettings(),
    /** The voice chain on the video's own audio, at the numbers the audio card carries. */
    val voiceChainEnabled: Boolean = false,
    val voiceSettings: com.example.audio.StudioVoiceSettings = com.example.audio.StudioVoiceSettings(),
    /** Clean Audio in One Click on the video's own sound, applied to the finished mix at export. */
    val cleanAudioApplied: Boolean = false,
    val textOverlay: String = "",
    val textPosition: TextOverlayPosition = TextOverlayPosition.BOTTOM_SUBTITLE,
    val textAnimStyle: TextAnimationStyle = TextAnimationStyle.STATIC,
    val blurConfig: BlurRegionConfig = BlurRegionConfig(),
    val imageOverlay: ImageOverlayConfig = ImageOverlayConfig(),
    val videoOverlay: com.example.video.VideoOverlayConfig = com.example.video.VideoOverlayConfig(),
    val stabilization: com.example.video.StabilizationLevel = com.example.video.StabilizationLevel.OFF,
    val subtitleCues: List<SubtitleCue> = emptyList(),
    val selectedFilter: VideoFilter = VideoFilter.NORMAL,
    val videoClips: List<com.example.video.VideoTimelineClip> = emptyList(),
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    val selectedVfx: VideoVfx = VideoVfx.NONE,
    val selectedSpeed: Float = 1.0f,
    val speedRampStart: Float = 1.0f,
    val speedRampEnd: Float = 1.0f,
    val pitchCorrect: Boolean = true,
    val resolutionPreset: VideoResolutionPreset = VideoResolutionPreset.ORIGINAL,
    val customWidth: Int = 1280,
    val customHeight: Int = 720,
    val lockAspectRatio: Boolean = true,
    val aspectRatio: VideoAspectRatio = VideoAspectRatio.ORIGINAL,
    val aspectFitMode: AspectRatioFitMode = AspectRatioFitMode.LETTERBOX,
    val rotation: VideoRotation = VideoRotation.DEG_0,
    val flipH: Boolean = false,
    val flipV: Boolean = false,
    val reverseVideo: Boolean = false,
    val compressorQuality: CompressorQuality = CompressorQuality.HIGH,
    val customBitrateMbps: Float = 2.0f,
    val outputFormat: VideoFormatOption = VideoFormatOption.MP4,
    val timelineTracks: List<VideoTimelineTrackState> = defaultVideoTracksState(),
    val rippleEditEnabled: Boolean = true,
    val bookmarks: List<VideoTimestampBookmark> = emptyList(),
    val chapterMarkers: List<VideoChapterMarker> = emptyList(),
    val keyframes: List<VideoKeyframe> = emptyList(),
    val transitionSpec: VideoTransitionSpec = VideoTransitionSpec(),
    val queuedEdits: List<QueuedVideoEdit> = emptyList(),
    val appliedEditsReadyToExport: Boolean = false,
    val hasUnsavedChanges: Boolean = false
)

fun VideoProjectSessionState.applyAllQueuedVideoEditsWithReport(): QueuedVideoApplyResult {
    if (queuedEdits.isEmpty()) {
        return QueuedVideoApplyResult(session = this, appliedCount = 0, skippedLockedTracks = emptyList())
    }
    var current = this
    var appliedCount = 0
    val skippedTracks = linkedSetOf<VideoTrackKind>()
    for (edit in queuedEdits) {
        val isTimelineTrackController = edit.featureButton == VideoStudioFeatureButton.MULTI_TRACK_TIMELINE
        if (!isTimelineTrackController && current.timelineTracks.isTrackLocked(edit.targetTrack)) {
            skippedTracks.add(edit.targetTrack)
            continue
        }
        val next = edit.applyToSession(current)
        // Preserve current timelineTracks flags unless the edit itself was MULTI_TRACK_TIMELINE
        val mergedTracks = if (isTimelineTrackController) {
            next.timelineTracks
        } else if (edit.featureButton == VideoStudioFeatureButton.AUDIO_MANAGER ||
            (edit.featureButton == null && next.audioOption != current.audioOption)
        ) {
            syncTracksForAudioOption(current.timelineTracks, next.audioOption)
        } else {
            current.timelineTracks
        }
        current = next.copy(timelineTracks = mergedTracks)
        appliedCount++
    }
    val finalized = current.copy(
        queuedEdits = emptyList(),
        appliedEditsReadyToExport = appliedCount > 0 || current.appliedEditsReadyToExport,
        hasUnsavedChanges = appliedCount > 0 || current.hasUnsavedChanges
    )
    return QueuedVideoApplyResult(
        session = finalized,
        appliedCount = appliedCount,
        skippedLockedTracks = skippedTracks.toList()
    )
}

fun VideoProjectSessionState.applyAllQueuedVideoEdits(): VideoProjectSessionState =
    applyAllQueuedVideoEditsWithReport().session

fun buildQueuedVideoEditFromDraft(
    tool: VideoFeatureTool,
    initialFeature: VideoStudioFeatureButton?,
    draft: VideoProjectSessionState
): QueuedVideoEdit {
    val label = initialFeature?.title ?: tool.title
    fun formatMs(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val min = totalSec / 60L
        val sec = totalSec % 60L
        val tenths = ((ms % 1000L) / 100L).coerceIn(0L, 9L)
        return "%02d:%02d.%d".format(min, sec, tenths)
    }

    val summary = when (initialFeature) {
        VideoStudioFeatureButton.TRIMMER ->
            "Keep ${formatMs(draft.trimStartMs)} to ${formatMs(draft.trimEndMs)}" +
                if (draft.streamCopyTrim) " (Stream-copy)" else ""
        VideoStudioFeatureButton.MULTI_TRIM ->
            "Keep ${draft.multiTrimClips.size} highlight clip(s)"
        VideoStudioFeatureButton.DELETE_PART, VideoStudioFeatureButton.MULTI_DELETE, VideoStudioFeatureButton.CUTTER ->
            "Remove ${draft.cutSegments.size} unwanted section(s)"
        VideoStudioFeatureButton.SPLITTER ->
            "Split at ${draft.splitPointsMs.size} marker(s)"
        VideoStudioFeatureButton.AUTO_SPLITTER ->
            "Auto-split (${draft.autoSplitMode.label})"
        VideoStudioFeatureButton.MULTI_TRACK_TIMELINE ->
            "Multi-track (${draft.timelineTracks.count { it.isLocked }} locked, ripple ${if (draft.rippleEditEnabled) "ON" else "OFF"}, speed ${"%.2f".format(draft.selectedSpeed)}x)"
        VideoStudioFeatureButton.BOOKMARKS_CHAPTERS ->
            "${draft.bookmarks.size} bookmark(s), ${draft.chapterMarkers.size} chapter(s)"
        VideoStudioFeatureButton.KEYFRAMES_TRANSITIONS ->
            "${draft.keyframes.size} keyframe(s), ${draft.transitionSpec.type.label}, crossfade ${draft.transitionSpec.audioCrossfadeMs}ms"
        VideoStudioFeatureButton.TEXT_OVERLAY ->
            if (draft.textOverlay.isNotBlank()) "Text: \"${draft.textOverlay.take(24)}\"" else "Text overlay settings"
        VideoStudioFeatureButton.BLUR_MOSAIC ->
            if (draft.blurConfig.enabled) "Blur mosaic ${formatMs(draft.blurConfig.startMs)}–${formatMs(draft.blurConfig.endMs)}" else "Blur off"
        VideoStudioFeatureButton.IMAGE_OVERLAY ->
            if (draft.imageOverlay.uri != null) "Image overlay until ${formatMs(draft.imageOverlay.endMs)}" else "Image overlay cleared"
        VideoStudioFeatureButton.SUBTITLES ->
            "${draft.subtitleCues.size} subtitle cue(s)"
        VideoStudioFeatureButton.COLOR_FILTERS ->
            "Filter: ${draft.selectedFilter.displayName}"
        VideoStudioFeatureButton.VFX_EFFECTS ->
            "VFX: ${draft.selectedVfx.displayName}"
        VideoStudioFeatureButton.SPEED_CHANGER ->
            "Speed ${"%.2f".format(draft.selectedSpeed)}x (${if (draft.pitchCorrect) "Pitch Lock" else "Resample"})"
        VideoStudioFeatureButton.RESIZE_RESOLUTION ->
            "Resolution ${draft.resolutionPreset.label}"
        VideoStudioFeatureButton.ASPECT_RATIO ->
            "Aspect ${draft.aspectRatio.label} (${draft.aspectFitMode.label})"
        VideoStudioFeatureButton.ROTATE_FLIP_REVERSE ->
            "Rotate ${draft.rotation.label}${if (draft.reverseVideo) ", Reverse" else ""}"
        VideoStudioFeatureButton.AUDIO_MANAGER ->
            "Audio ${draft.audioOption.label}" +
                (if (draft.audioOption == VideoAudioOption.REPLACE_WITH_STUDIO_AUDIO) ", repeat loop ${if (draft.loopReplacedAudio) "ON" else "OFF"}" else "") +
                ", vol ${(draft.audioVolume * 100).toInt()}%"
        VideoStudioFeatureButton.NOISE_REDUCER ->
            if (draft.noiseReduceEnabled) "Noise reduction ${(draft.noiseReduceStrength * 100).toInt()}%" else "Noise reduction off"
        VideoStudioFeatureButton.NARRATION ->
            "${draft.narrations.size} narration clip(s)" +
                if (draft.musicTracks.isNotEmpty()) ", ${draft.musicTracks.size} music (repeat loop ${if (draft.defaultLoopMusicTracks) "ON" else "OFF"})" else ""
        VideoStudioFeatureButton.MULTI_MUSIC ->
            "${draft.musicTracks.size} music track(s), repeat loop ${if (draft.defaultLoopMusicTracks) "ON" else "OFF"}, ducking ${if (draft.smartDucking) "ON" else "OFF"}"
        VideoStudioFeatureButton.SOUND_EFFECTS ->
            "${draft.soundEffects.size} sound effect(s)"
        VideoStudioFeatureButton.VIDEO_COMPRESSOR ->
            "Compress ${draft.compressorQuality.label}"
        VideoStudioFeatureButton.FORMAT_CONVERTER ->
            "Format ${draft.outputFormat.label}"
        VideoStudioFeatureButton.SILENCE_REMOVER ->
            "Silence removal (${draft.cutSegments.size} cuts)"
        VideoStudioFeatureButton.METADATA_TAGS ->
            "Metadata tags (${draft.metadata.title.ifBlank { "default" }})"
        VideoStudioFeatureButton.SNAPSHOT_GLIMPSE ->
            "${draft.snapshots.size} snapshot(s)"
        VideoStudioFeatureButton.MERGER ->
            "Merge ${draft.mergeClipUris.size} clip(s)"
        VideoStudioFeatureButton.SLIDESHOW_BLANK ->
            "Slideshow / blank canvas settings"
        VideoStudioFeatureButton.VIDEO_TO_AUDIO ->
            "Extract audio settings"
        VideoStudioFeatureButton.GIF_FRAME_EXTRACTOR ->
            "GIF / frame extraction (${formatMs(draft.trimStartMs)}–${formatMs(draft.trimEndMs)})"
        else -> "Configured $label settings"
    }

    val captured = draft
    val resolvedTargetTrack = initialFeature?.targetTrack() ?: tool.defaultTargetTrack()
    return QueuedVideoEdit(
        featureButton = initialFeature,
        targetTrack = resolvedTargetTrack,
        toolTitle = label,
        summary = summary,
        applyToSession = { target ->
            when (initialFeature) {
                VideoStudioFeatureButton.TRIMMER -> target.copy(
                    trimStartMs = captured.trimStartMs,
                    trimEndMs = captured.trimEndMs,
                    streamCopyTrim = captured.streamCopyTrim
                )
                VideoStudioFeatureButton.MULTI_TRIM -> target.copy(
                    multiTrimClips = captured.multiTrimClips,
                    streamCopyTrim = captured.streamCopyTrim
                )
                VideoStudioFeatureButton.DELETE_PART,
                VideoStudioFeatureButton.MULTI_DELETE,
                VideoStudioFeatureButton.CUTTER,
                VideoStudioFeatureButton.SILENCE_REMOVER -> target.copy(
                    cutSegments = captured.cutSegments,
                    streamCopyTrim = captured.streamCopyTrim
                )
                VideoStudioFeatureButton.SPLITTER -> target.copy(splitPointsMs = captured.splitPointsMs)
                VideoStudioFeatureButton.AUTO_SPLITTER -> target.copy(
                    trimStartMs = captured.trimStartMs,
                    trimEndMs = captured.trimEndMs,
                    autoSplitMode = captured.autoSplitMode,
                    autoSplitIntervalMs = captured.autoSplitIntervalMs,
                    autoSplitFileCount = captured.autoSplitFileCount,
                    autoSplitTargetSizeMb = captured.autoSplitTargetSizeMb
                )
                VideoStudioFeatureButton.MULTI_TRACK_TIMELINE -> target.copy(
                    timelineTracks = captured.timelineTracks,
                    rippleEditEnabled = captured.rippleEditEnabled,
                    selectedSpeed = captured.selectedSpeed,
                    pitchCorrect = captured.pitchCorrect,
                    audioOption = captured.audioOption
                )
                VideoStudioFeatureButton.BOOKMARKS_CHAPTERS -> target.copy(
                    bookmarks = captured.bookmarks,
                    chapterMarkers = captured.chapterMarkers
                )
                VideoStudioFeatureButton.KEYFRAMES_TRANSITIONS -> target.copy(
                    keyframes = captured.keyframes,
                    transitionSpec = captured.transitionSpec
                )
                VideoStudioFeatureButton.TEXT_OVERLAY -> target.copy(
                    textOverlay = captured.textOverlay,
                    textPosition = captured.textPosition,
                    textAnimStyle = captured.textAnimStyle
                )
                VideoStudioFeatureButton.BLUR_MOSAIC -> target.copy(blurConfig = captured.blurConfig)
                VideoStudioFeatureButton.IMAGE_OVERLAY -> target.copy(imageOverlay = captured.imageOverlay)
                VideoStudioFeatureButton.SUBTITLES -> target.copy(subtitleCues = captured.subtitleCues)
                VideoStudioFeatureButton.CAPTIONS -> target.copy(subtitleCues = captured.subtitleCues)
                VideoStudioFeatureButton.TEXT_TO_SPEECH -> target.copy(narrations = captured.narrations)
                VideoStudioFeatureButton.COLOR_FILTERS -> target.copy(selectedFilter = captured.selectedFilter)
                VideoStudioFeatureButton.VFX_EFFECTS -> target.copy(selectedVfx = captured.selectedVfx)
                VideoStudioFeatureButton.SPEED_CHANGER -> target.copy(
                    selectedSpeed = captured.selectedSpeed,
                    pitchCorrect = captured.pitchCorrect
                )
                VideoStudioFeatureButton.RESIZE_RESOLUTION -> target.copy(
                    resolutionPreset = captured.resolutionPreset,
                    customWidth = captured.customWidth,
                    customHeight = captured.customHeight,
                    lockAspectRatio = captured.lockAspectRatio
                )
                VideoStudioFeatureButton.ASPECT_RATIO -> target.copy(
                    aspectRatio = captured.aspectRatio,
                    aspectFitMode = captured.aspectFitMode
                )
                VideoStudioFeatureButton.ROTATE_FLIP_REVERSE -> target.copy(
                    rotation = captured.rotation,
                    flipH = captured.flipH,
                    flipV = captured.flipV,
                    reverseVideo = captured.reverseVideo
                )
                VideoStudioFeatureButton.NARRATION -> target.copy(
                    narrations = captured.narrations,
                    musicTracks = captured.musicTracks,
                    smartDucking = captured.smartDucking,
                    defaultLoopMusicTracks = captured.defaultLoopMusicTracks
                )
                VideoStudioFeatureButton.MULTI_MUSIC -> target.copy(
                    musicTracks = captured.musicTracks,
                    smartDucking = captured.smartDucking,
                    defaultLoopMusicTracks = captured.defaultLoopMusicTracks
                )
                VideoStudioFeatureButton.SOUND_EFFECTS -> target.copy(soundEffects = captured.soundEffects)
                VideoStudioFeatureButton.AUDIO_MANAGER -> target.copy(
                    audioOption = captured.audioOption,
                    replacedAudioUri = captured.replacedAudioUri,
                    loopReplacedAudio = captured.loopReplacedAudio,
                    audioVolume = captured.audioVolume
                )
                VideoStudioFeatureButton.NOISE_REDUCER -> target.copy(
                    noiseReduceEnabled = captured.noiseReduceEnabled,
                    noiseReduceStrength = captured.noiseReduceStrength
                )
                VideoStudioFeatureButton.VIDEO_COMPRESSOR -> target.copy(
                    compressorQuality = captured.compressorQuality,
                    customBitrateMbps = captured.customBitrateMbps
                )
                VideoStudioFeatureButton.FORMAT_CONVERTER -> target.copy(outputFormat = captured.outputFormat)
                VideoStudioFeatureButton.METADATA_TAGS -> target.copy(metadata = captured.metadata)
                VideoStudioFeatureButton.SNAPSHOT_GLIMPSE -> target.copy(snapshots = captured.snapshots)
                VideoStudioFeatureButton.MERGER -> target.copy(mergeClipUris = captured.mergeClipUris)
                VideoStudioFeatureButton.GIF_FRAME_EXTRACTOR -> target.copy(
                    trimStartMs = captured.trimStartMs,
                    trimEndMs = captured.trimEndMs
                )
                VideoStudioFeatureButton.SLIDESHOW_BLANK,
                VideoStudioFeatureButton.VIDEO_TO_AUDIO -> target
                VideoStudioFeatureButton.VOICE_CHAIN -> target.copy(
                    voiceChainEnabled = captured.voiceChainEnabled,
                    voiceSettings = captured.voiceSettings
                )
                VideoStudioFeatureButton.AUDIO_PROCESSORS -> target.copy(audioTools = captured.audioTools)
                VideoStudioFeatureButton.CLEAN_AUDIO_ONE_CLICK -> target.copy(cleanAudioApplied = captured.cleanAudioApplied)
                null -> when (tool) {
                    VideoFeatureTool.TRIM_TIMELINE -> target.copy(
                        trimStartMs = captured.trimStartMs,
                        trimEndMs = captured.trimEndMs,
                        streamCopyTrim = captured.streamCopyTrim,
                        cutSegments = captured.cutSegments,
                        multiTrimClips = captured.multiTrimClips,
                        splitPointsMs = captured.splitPointsMs,
                        autoSplitMode = captured.autoSplitMode,
                        autoSplitIntervalMs = captured.autoSplitIntervalMs,
                        autoSplitFileCount = captured.autoSplitFileCount,
                        autoSplitTargetSizeMb = captured.autoSplitTargetSizeMb,
                        mergeClipUris = captured.mergeClipUris,
                        snapshots = captured.snapshots,
                        timelineTracks = captured.timelineTracks,
                        rippleEditEnabled = captured.rippleEditEnabled,
                        bookmarks = captured.bookmarks,
                        chapterMarkers = captured.chapterMarkers
                    )
                    VideoFeatureTool.AUDIO_MUSIC -> target.copy(
                        audioOption = captured.audioOption,
                        replacedAudioUri = captured.replacedAudioUri,
                        loopReplacedAudio = captured.loopReplacedAudio,
                        audioVolume = captured.audioVolume,
                        noiseReduceEnabled = captured.noiseReduceEnabled,
                        noiseReduceStrength = captured.noiseReduceStrength,
                        narrations = captured.narrations,
                        musicTracks = captured.musicTracks,
                        soundEffects = captured.soundEffects,
                        smartDucking = captured.smartDucking,
                        defaultLoopMusicTracks = captured.defaultLoopMusicTracks
                    )
                    VideoFeatureTool.OVERLAYS_VFX -> target.copy(
                        textOverlay = captured.textOverlay,
                        textPosition = captured.textPosition,
                        textAnimStyle = captured.textAnimStyle,
                        blurConfig = captured.blurConfig,
                        imageOverlay = captured.imageOverlay,
                        subtitleCues = captured.subtitleCues,
                        selectedFilter = captured.selectedFilter,
                        selectedVfx = captured.selectedVfx,
                        keyframes = captured.keyframes,
                        transitionSpec = captured.transitionSpec
                    )
                    VideoFeatureTool.CAPTIONS, VideoFeatureTool.TRANSCRIPT -> target.copy(
                        subtitleCues = captured.subtitleCues
                    )
                    VideoFeatureTool.AUTO_DUCK -> target.copy(
                        smartDucking = captured.smartDucking,
                        autoDuckDepth = captured.autoDuckDepth
                    )
                    VideoFeatureTool.TRANSFORM_SPEED -> target.copy(
                        selectedSpeed = captured.selectedSpeed,
                        pitchCorrect = captured.pitchCorrect,
                        resolutionPreset = captured.resolutionPreset,
                        customWidth = captured.customWidth,
                        customHeight = captured.customHeight,
                        lockAspectRatio = captured.lockAspectRatio,
                        aspectRatio = captured.aspectRatio,
                        aspectFitMode = captured.aspectFitMode,
                        rotation = captured.rotation,
                        flipH = captured.flipH,
                        flipV = captured.flipV,
                        reverseVideo = captured.reverseVideo
                    )
                    VideoFeatureTool.CONVERT_TOOLS -> target.copy(
                        compressorQuality = captured.compressorQuality,
                        customBitrateMbps = captured.customBitrateMbps,
                        outputFormat = captured.outputFormat,
                        metadata = captured.metadata,
                        cutSegments = captured.cutSegments
                    )
                    VideoFeatureTool.FULL_VIDEO_STUDIO -> captured.copy(queuedEdits = target.queuedEdits)
                    VideoFeatureTool.CAPTIONS, VideoFeatureTool.TRANSCRIPT -> target.copy(subtitleCues = captured.subtitleCues)
                    VideoFeatureTool.AUTO_DUCK -> target.copy(smartDucking = captured.smartDucking, autoDuckDepth = captured.autoDuckDepth)
                    VideoFeatureTool.STUDIO_VOICE -> target.copy(
                        voiceChainEnabled = captured.voiceChainEnabled,
                        voiceSettings = captured.voiceSettings
                    )
                    VideoFeatureTool.AUDIO_TOOLS -> target.copy(audioTools = captured.audioTools)
                    VideoFeatureTool.CLEAN_AUDIO -> target.copy(cleanAudioApplied = captured.cleanAudioApplied)
                }
            }
        }
    )
}
