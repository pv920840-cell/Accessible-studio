package com.example.video

import com.example.ui.studio.VideoFeatureTool
import com.example.ui.studio.VideoProjectSessionState

data class ResolvedTimelineAudioMix(
    val effectiveAudioOption: VideoAudioOption,
    val effectiveNarrations: List<NarrationSegment>,
    val effectiveMusicTracks: List<MusicLayerTrack>,
    val effectiveSoundEffects: List<SoundEffectOverlay>,
    val isOriginalAudioMuted: Boolean,
    val isNarrationMuted: Boolean,
    val isMusicMuted: Boolean,
    val isSfxMuted: Boolean
)

/**
 * Maps every individual Video Studio feature button to the primary timeline track it targets,
 * so Timeline Hub tools respect Track Lock and Mute/Solo states uniformly.
 */
fun VideoStudioFeatureButton.targetTrack(): VideoTrackKind = when (this) {
    VideoStudioFeatureButton.AUDIO_MANAGER,
    VideoStudioFeatureButton.NOISE_REDUCER,
    VideoStudioFeatureButton.VIDEO_TO_AUDIO -> VideoTrackKind.ORIGINAL_AUDIO
    VideoStudioFeatureButton.NARRATION -> VideoTrackKind.NARRATION
    VideoStudioFeatureButton.MULTI_MUSIC -> VideoTrackKind.MUSIC
    VideoStudioFeatureButton.SOUND_EFFECTS -> VideoTrackKind.SFX
    else -> VideoTrackKind.VIDEO
}

fun VideoFeatureTool.defaultTargetTrack(): VideoTrackKind = when (this) {
    VideoFeatureTool.AUDIO_MUSIC -> VideoTrackKind.ORIGINAL_AUDIO
    else -> VideoTrackKind.VIDEO
}

fun List<VideoTimelineTrackState>.isTrackLocked(kind: VideoTrackKind): Boolean =
    any { it.kind == kind && it.isLocked }

/**
 * Resolves track Mute & Solo rules consistently for live preview playback AND export mixing:
 * - If any audio track (`ORIGINAL_AUDIO`, `NARRATION`, `MUSIC`, `SFX`) is Soloed, only unmuted Solo tracks play.
 * - If `session.audioOption == VideoAudioOption.MUTE`, original audio is always muted.
 * - If `ORIGINAL_AUDIO` track is muted via Timeline, `effectiveAudioOption` becomes [VideoAudioOption.MUTE]
 *   unless another source wasn't muted (and `isOriginalAudioMuted` is true so `VideoPlayerManager` mutes base playback).
 */
fun resolveTimelineAudioMix(session: VideoProjectSessionState): ResolvedTimelineAudioMix {
    val tracks = session.timelineTracks
    val anyAudioSolo = tracks.any { it.kind != VideoTrackKind.VIDEO && it.isSolo }

    fun trackAudible(kind: VideoTrackKind): Boolean {
        val st = tracks.firstOrNull { it.kind == kind } ?: return true
        if (st.isMuted) return false
        return if (anyAudioSolo) st.isSolo else true
    }

    val origAudible = session.audioOption != VideoAudioOption.MUTE && trackAudible(VideoTrackKind.ORIGINAL_AUDIO)
    val narrationAudible = trackAudible(VideoTrackKind.NARRATION)
    val musicAudible = trackAudible(VideoTrackKind.MUSIC)
    val sfxAudible = trackAudible(VideoTrackKind.SFX)

    val effectiveOpt = if (!origAudible) {
        VideoAudioOption.MUTE
    } else {
        session.audioOption
    }

    return ResolvedTimelineAudioMix(
        effectiveAudioOption = effectiveOpt,
        effectiveNarrations = if (narrationAudible) session.narrations else emptyList(),
        effectiveMusicTracks = if (musicAudible) session.musicTracks else emptyList(),
        effectiveSoundEffects = if (sfxAudible) session.soundEffects else emptyList(),
        isOriginalAudioMuted = !origAudible,
        isNarrationMuted = !narrationAudible,
        isMusicMuted = !musicAudible,
        isSfxMuted = !sfxAudible
    )
}

/**
 * Synchronizes `ORIGINAL_AUDIO` track mute state when user changes [VideoAudioOption] in Audio Track Manager.
 */
fun syncTracksForAudioOption(
    tracks: List<VideoTimelineTrackState>,
    audioOption: VideoAudioOption
): List<VideoTimelineTrackState> {
    val shouldMuteOrig = audioOption == VideoAudioOption.MUTE
    return tracks.map { t ->
        if (t.kind == VideoTrackKind.ORIGINAL_AUDIO) {
            t.copy(isMuted = shouldMuteOrig)
        } else {
            t
        }
    }
}

/**
 * Synchronizes `audioOption` when `ORIGINAL_AUDIO` track mute state is toggled directly on the Timeline:
 * muting sets [VideoAudioOption.MUTE] (or stays muted), unmuting restores [VideoAudioOption.ORIGINAL_AUDIO]
 * if it was previously [VideoAudioOption.MUTE] (preserving [VideoAudioOption.REPLACE_WITH_STUDIO_AUDIO]).
 */
fun syncAudioOptionForUpdatedTracks(
    currentOption: VideoAudioOption,
    updatedTracks: List<VideoTimelineTrackState>
): VideoAudioOption {
    val origTrack = updatedTracks.firstOrNull { it.kind == VideoTrackKind.ORIGINAL_AUDIO } ?: return currentOption
    return if (origTrack.isMuted) {
        if (currentOption == VideoAudioOption.REPLACE_WITH_STUDIO_AUDIO) VideoAudioOption.MUTE else VideoAudioOption.MUTE
    } else {
        if (currentOption == VideoAudioOption.MUTE) VideoAudioOption.ORIGINAL_AUDIO else currentOption
    }
}

fun canStreamCopySession(session: VideoProjectSessionState): Boolean {
    val mix = resolveTimelineAudioMix(session)
    if (session.videoClips.size >= 2) return false
    return session.streamCopyTrim &&
        session.selectedSpeed == 1.0f &&
        !session.reverseVideo &&
        session.selectedFilter == VideoFilter.NORMAL &&
        session.selectedVfx == VideoVfx.NONE &&
        session.aspectRatio == VideoAspectRatio.ORIGINAL &&
        session.resolutionPreset == VideoResolutionPreset.ORIGINAL &&
        session.rotation == VideoRotation.DEG_0 &&
        !session.flipH &&
        !session.flipV &&
        session.textOverlay.isBlank() &&
        session.videoOverlay.uri == null &&
        session.stabilization == com.example.video.StabilizationLevel.OFF &&
        kotlin.math.abs(session.speedRampStart - 1f) < 0.03f &&
        kotlin.math.abs(session.speedRampEnd - 1f) < 0.03f &&
        !session.blurConfig.enabled &&
        session.imageOverlay.uri == null &&
        session.subtitleCues.isEmpty() &&
        mix.effectiveSoundEffects.isEmpty() &&
        mix.effectiveNarrations.isEmpty() &&
        mix.effectiveMusicTracks.isEmpty() &&
        mix.effectiveAudioOption == VideoAudioOption.ORIGINAL_AUDIO &&
        !mix.isOriginalAudioMuted &&
        session.audioVolume == 1.0f &&
        !session.noiseReduceEnabled &&
        session.keyframes.isEmpty() &&
        session.transitionSpec.type == VideoTransitionType.NONE
}

fun buildFullRenderRequestFromSession(
    session: VideoProjectSessionState,
    keepSegments: List<VideoCutSegment>,
    captionStyle: CaptionStyle = CaptionStyle(),
    loudnessTargetLufs: Float? = null
): FullRenderRequest {
    val mix = resolveTimelineAudioMix(session)
    return FullRenderRequest(
        sourceUri = requireNotNull(session.sourceUri) { "Video source URI is required for rendering." },
        keepRangesMs = keepSegments,
        speed = session.selectedSpeed,
        pitchCorrect = session.pitchCorrect,
        reverseVideo = session.reverseVideo,
        filter = session.selectedFilter,
        videoClips = session.videoClips,
        brightness = session.brightness,
        contrast = session.contrast,
        saturation = session.saturation,
        vfx = session.selectedVfx,
        aspectRatio = session.aspectRatio,
        aspectFitMode = session.aspectFitMode,
        resolutionPreset = session.resolutionPreset,
        frameRate = session.metadata.fps,
        customWidth = session.customWidth,
        customHeight = session.customHeight,
        rotation = session.rotation,
        flipHorizontal = session.flipH,
        flipVertical = session.flipV,
        compressorQuality = session.compressorQuality,
        customBitrateBps = (session.customBitrateMbps * 1_000_000f).toInt(),
        textOverlay = session.textOverlay,
        textPosition = session.textPosition,
        textAnimStyle = session.textAnimStyle,
        blurConfig = session.blurConfig,
        imageOverlay = session.imageOverlay,
        videoOverlay = session.videoOverlay,
        stabilization = session.stabilization,
        speedRampStart = session.speedRampStart,
        speedRampEnd = session.speedRampEnd,
        subtitleCues = session.subtitleCues,
        captionStyle = captionStyle,
        soundEffects = mix.effectiveSoundEffects,
        narrations = mix.effectiveNarrations,
        musicTracks = mix.effectiveMusicTracks,
        smartDucking = session.smartDucking,
        autoDuckDepth = session.autoDuckDepth,
        audioOption = mix.effectiveAudioOption,
        replacedAudioUri = if (mix.isOriginalAudioMuted) null else session.replacedAudioUri,
        loopReplacedAudio = session.loopReplacedAudio,
        audioVolume = if (mix.isOriginalAudioMuted) 0f else session.audioVolume,
        loudnessTargetLufs = loudnessTargetLufs,
        noiseReductionEnabled = session.noiseReduceEnabled && !mix.isOriginalAudioMuted,
        noiseReductionStrength = session.noiseReduceStrength,
        voiceChainEnabled = session.voiceChainEnabled && !mix.isOriginalAudioMuted,
        audioTools = session.audioTools,
        cleanAudioApplied = session.cleanAudioApplied && !mix.isOriginalAudioMuted,
        voiceSettings = session.voiceSettings,
        keyframes = session.keyframes,
        transitionSpec = session.transitionSpec,
        outputFormat = session.outputFormat,
        metadataTitle = session.metadata.title,
        metadataArtist = session.metadata.artist,
        metadataAlbum = session.metadata.album
    )
}
