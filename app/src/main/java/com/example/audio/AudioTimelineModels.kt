package com.example.audio

import kotlin.math.max
import kotlin.math.roundToLong

/**
 * The multi-track audio timeline: tracks, clips, and where each clip sits.
 *
 * Until now the studio held one open recording. This adds a small, plain model on top of it so
 * several recordings can sit next to each other on tracks and be mixed down into that one open
 * recording. Nothing here touches the screen or the file format: it is only data, so the timeline
 * can be described, spoken, and mixed without the screen having to know how the audio is stored.
 *
 * Every time in the model is in milliseconds, because that is what the buttons and the spoken
 * values use. The mixdown turns them into frames once, at the sample rate of the project.
 */
data class AudioTimelineClip(
    /** Stable id, so a clip can be selected, moved or deleted by name. */
    val id: String,
    /** The name that is spoken for this clip, for example the file name it came from. */
    val name: String,
    /** Where the audio comes from: a file on disk, or a recording already in memory. */
    val source: AudioTimelineMixdown.ClipSource,
    /** Where the clip starts on the timeline. */
    val startMs: Long,
    /** Where inside the source the clip begins, so a clip can be a part of a longer recording. */
    val sourceOffsetMs: Long,
    /** How much of the source the clip uses. */
    val lengthMs: Long,
    /** The clip's own volume, 1.0 being unchanged. */
    val volume: Float = 1f,
    /** A fade up at the start of the clip, so a cut cannot click. */
    val fadeInMs: Long = 0L,
    /** A fade down at the end of the clip. */
    val fadeOutMs: Long = 0L
) {
    val endMs: Long get() = startMs + lengthMs.coerceAtLeast(0L)

    /** One line a screen reader can read without the listener having to work anything out. */
    fun describe(): String {
        val seconds = lengthMs.coerceAtLeast(0L) / 1000.0
        val start = startMs.coerceAtLeast(0L) / 1000.0
        return "%s, starts at %.2f seconds, %.2f seconds long, volume %d percent".format(
            name,
            start,
            seconds,
            (volume.coerceIn(0f, 2f) * 100f).roundToLong().toInt()
        )
    }
}

/** One track: a row of clips that are heard together. */
data class AudioTimelineTrack(
    val id: String,
    /** The spoken name, "Track 1", "Track 2", and so on. */
    val name: String,
    val clips: List<AudioTimelineClip> = emptyList(),
    val muted: Boolean = false,
    /** The whole track's volume, on top of each clip's own volume. */
    val volume: Float = 1f
) {
    /** The length of this track alone, which is where its last clip ends. */
    val lengthMs: Long get() = clips.maxOfOrNull { it.endMs }?.coerceAtLeast(0L) ?: 0L

    /** One line a screen reader can read: what the track holds, and its state. */
    fun describe(): String {
        val clipCount = clips.size
        val clipWord = if (clipCount == 1) "1 clip" else "$clipCount clips"
        val muteWord = if (muted) "muted" else "not muted"
        return "%s, %s, volume %d percent, %s".format(
            name,
            clipWord,
            (volume.coerceIn(0f, 2f) * 100f).roundToLong().toInt(),
            muteWord
        )
    }
}

/**
 * The whole timeline. Mono to stereo is a property of the project rather than of a clip: mono is
 * the default, so a project that has never been touched mixes down exactly as it does today, and
 * a project switched to stereo writes the same sum to both channels.
 */
data class AudioTimelineProject(
    val tracks: List<AudioTimelineTrack> = emptyList(),
    val stereo: Boolean = false
) {
    /** The length of the whole project: where the last clip on any track ends. */
    val lengthMs: Long get() = tracks.maxOfOrNull { it.lengthMs }?.coerceAtLeast(0L) ?: 0L

    val hasClips: Boolean get() = tracks.any { it.clips.isNotEmpty() }

    /** One line a screen reader can read before the tracks are listed. */
    fun describe(): String {
        val trackCount = tracks.size
        val trackWord = if (trackCount == 1) "1 track" else "$trackCount tracks"
        val channelWord = if (stereo) "stereo" else "mono"
        val total = lengthMs / 1000.0
        return "Timeline, %s, %s, %.2f seconds long".format(trackWord, channelWord, max(0.0, total))
    }
}
