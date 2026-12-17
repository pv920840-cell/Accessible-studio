package com.example.video

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import java.io.File
import java.nio.ByteBuffer
import java.util.UUID

/**
 * One clip on the video track: a piece of a source file, in timeline order.
 *
 * A project with no clips exports exactly as it always has. A project with clips exports through
 * [VideoSourceJoiner], which produces one file first, so the exporter itself never learns about clips.
 */
data class VideoTimelineClip(
    val id: String = UUID.randomUUID().toString(),
    val uri: String,
    val displayName: String = "",
    val sourceInMs: Long = 0L,
    val sourceOutMs: Long = 0L
) {
    val durationMs: Long get() = (sourceOutMs - sourceInMs).coerceAtLeast(0L)
}

/** What the join produced, or why it refused. */
sealed class JoinOutcome {
    data class Joined(val file: File, val durationMs: Long, val copiedWithoutReEncode: Boolean) : JoinOutcome()
    data class Refused(val reason: String) : JoinOutcome()
}

/**
 * Joins clips into one file so the existing exporter can run on a single source, unchanged.
 *
 * Samples are copied, not re-encoded, which is lossless and fast. That only works when every clip has
 * the same tracks with the same formats; when they differ this refuses with a plain reason instead of
 * writing a broken file.
 */
object VideoSourceJoiner {

    fun join(context: Context, clips: List<VideoTimelineClip>, outputName: String): JoinOutcome {
        val usable = clips.filter { it.uri.isNotBlank() && it.durationMs > 0L }
        if (usable.isEmpty()) return JoinOutcome.Refused("There are no clips to join.")

        val target = File(context.cacheDir, "joined_${outputName}_${System.currentTimeMillis()}.mp4")
        if (target.exists()) target.delete()

        var muxer: MediaMuxer? = null
        val extractors = mutableListOf<MediaExtractor>()
        try {
            muxer = MediaMuxer(target.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var videoTrackIndex = -1
            var audioTrackIndex = -1
            var firstVideoFormat: MediaFormat? = null
            var firstAudioFormat: MediaFormat? = null
            var writtenUs = 0L
            val buffer = ByteBuffer.allocateDirect(2 * 1024 * 1024)
            val info = MediaCodec.BufferInfo()

            for ((index, clip) in usable.withIndex()) {
                val extractor = MediaExtractor()
                extractors.add(extractor)
                extractor.setDataSource(context, Uri.parse(clip.uri), null)

                var videoTrack = -1
                var audioTrack = -1
                for (t in 0 until extractor.trackCount) {
                    val format = extractor.getTrackFormat(t)
                    val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                    if (mime.startsWith("video/") && videoTrack < 0) videoTrack = t
                    if (mime.startsWith("audio/") && audioTrack < 0) audioTrack = t
                }
                if (videoTrack < 0) {
                    return JoinOutcome.Refused("Clip ${index + 1} has no video track.")
                }

                val videoFormat = extractor.getTrackFormat(videoTrack)
                val audioFormat = if (audioTrack >= 0) extractor.getTrackFormat(audioTrack) else null

                if (index == 0) {
                    videoTrackIndex = muxer.addTrack(videoFormat)
                    firstVideoFormat = videoFormat
                    if (audioFormat != null) {
                        audioTrackIndex = muxer.addTrack(audioFormat)
                        firstAudioFormat = audioFormat
                    }
                    muxer.start()
                } else {
                    val videoDifference = describeDifference(firstVideoFormat, videoFormat)
                    if (videoDifference != null) {
                        return JoinOutcome.Refused(
                            "Clip ${index + 1} has $videoDifference, so these clips cannot be joined without re-encoding."
                        )
                    }
                    val audioDifference = describeDifference(firstAudioFormat, audioFormat)
                    if (audioDifference != null) {
                        return JoinOutcome.Refused(
                            "Clip ${index + 1} has $audioDifference, so these clips cannot be joined without re-encoding."
                        )
                    }
                }

                // Both tracks of this clip start at the same point, so picture and sound stay together
                // even when a clip's written length differs by a frame from its nominal length.
                val clipStartUs = writtenUs
                writtenUs += appendClip(
                    extractor = extractor,
                    trackIndex = videoTrack,
                    muxerTrackIndex = videoTrackIndex,
                    muxer = muxer,
                    startUs = clip.sourceInMs * 1000L,
                    endUs = clip.sourceOutMs * 1000L,
                    offsetUs = clipStartUs,
                    buffer = buffer,
                    info = info
                )
                if (audioTrack >= 0 && audioTrackIndex >= 0) {
                    appendClip(
                        extractor = extractor,
                        trackIndex = audioTrack,
                        muxerTrackIndex = audioTrackIndex,
                        muxer = muxer,
                        startUs = clip.sourceInMs * 1000L,
                        endUs = clip.sourceOutMs * 1000L,
                        offsetUs = clipStartUs,
                        buffer = buffer,
                        info = info
                    )
                }
            }

            muxer.stop()
            return JoinOutcome.Joined(target, writtenUs / 1000L, copiedWithoutReEncode = true)
        } catch (t: Throwable) {
            runCatching { target.delete() }
            return JoinOutcome.Refused(
                "The clips could not be joined: ${t.message ?: t.javaClass.simpleName}."
            )
        } finally {
            extractors.forEach { runCatching { it.release() } }
            runCatching { muxer?.release() }
        }
    }

    /** Copies one clip's samples between the two times, shifted so it lands after the previous clip. */
    private fun appendClip(
        extractor: MediaExtractor,
        trackIndex: Int,
        muxerTrackIndex: Int,
        muxer: MediaMuxer,
        startUs: Long,
        endUs: Long,
        offsetUs: Long,
        buffer: ByteBuffer,
        info: MediaCodec.BufferInfo
    ): Long {
        extractor.selectTrack(trackIndex)
        extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        var lastWrittenUs = offsetUs
        while (true) {
            val size = extractor.readSampleData(buffer, 0)
            if (size < 0) break
            val sampleTimeUs = extractor.sampleTime
            if (sampleTimeUs < 0L) break
            if (sampleTimeUs > endUs) break
            if (sampleTimeUs >= startUs) {
                info.set(0, size, sampleTimeUs - startUs + offsetUs, extractor.sampleFlags)
                muxer.writeSampleData(muxerTrackIndex, buffer, info)
                lastWrittenUs = info.presentationTimeUs
            }
            if (!extractor.advance()) break
        }
        extractor.unselectTrack(trackIndex)
        return lastWrittenUs + 1000L
    }

    /**
     * Names the one thing that differs between two tracks, in words he can act on, or null when they match.
     */
    private fun describeDifference(first: MediaFormat?, other: MediaFormat?): String? {
        if (first == null && other == null) return null
        if (first == null || other == null) {
            return if (first == null) "sound where the first clip has none" else "no sound track where the first clip has one"
        }
        val mimeFirst = first.getString(MediaFormat.KEY_MIME) ?: ""
        val mimeOther = other.getString(MediaFormat.KEY_MIME) ?: ""
        if (mimeFirst.startsWith("video/") || mimeOther.startsWith("video/")) {
            if (mimeFirst != mimeOther) {
                return "a different picture codec, ${codecName(mimeOther)} against ${codecName(mimeFirst)}"
            }
            val widthFirst = first.getIntOrZero(MediaFormat.KEY_WIDTH)
            val heightFirst = first.getIntOrZero(MediaFormat.KEY_HEIGHT)
            val widthOther = other.getIntOrZero(MediaFormat.KEY_WIDTH)
            val heightOther = other.getIntOrZero(MediaFormat.KEY_HEIGHT)
            if (widthFirst != widthOther || heightFirst != heightOther) {
                return "a different resolution, $widthOther by $heightOther against $widthFirst by $heightFirst"
            }
            val rateFirst = first.getIntOrZero(MediaFormat.KEY_FRAME_RATE)
            val rateOther = other.getIntOrZero(MediaFormat.KEY_FRAME_RATE)
            if (rateFirst > 0 && rateOther > 0 && rateFirst != rateOther) {
                return "a different frame rate, $rateOther frames a second against $rateFirst"
            }
            return null
        }
        if (mimeFirst != mimeOther) {
            return "a different audio codec, ${codecName(mimeOther)} against ${codecName(mimeFirst)}"
        }
        val rateFirst = first.getIntOrZero(MediaFormat.KEY_SAMPLE_RATE)
        val rateOther = other.getIntOrZero(MediaFormat.KEY_SAMPLE_RATE)
        if (rateFirst > 0 && rateOther > 0 && rateFirst != rateOther) {
            return "a different audio sample rate, $rateOther against $rateFirst samples a second"
        }
        val channelsFirst = first.getIntOrZero(MediaFormat.KEY_CHANNEL_COUNT)
        val channelsOther = other.getIntOrZero(MediaFormat.KEY_CHANNEL_COUNT)
        if (channelsFirst > 0 && channelsOther > 0 && channelsFirst != channelsOther) {
            return "a different number of audio channels, $channelsOther against $channelsFirst"
        }
        return null
    }

    private fun codecName(mime: String): String = when {
        mime.contains("avc") || mime.contains("h264") -> "H.264"
        mime.contains("hevc") || mime.contains("h265") -> "H.265"
        mime.contains("av01") -> "AV1"
        mime.contains("vp9") -> "VP9"
        mime.contains("vp8") -> "VP8"
        mime.contains("mp4a") || mime.contains("aac") -> "AAC"
        mime.contains("opus") -> "Opus"
        mime.contains("vorbis") -> "Vorbis"
        else -> mime.substringAfter('/').uppercase()
    }

    private fun MediaFormat.getIntOrZero(key: String): Int =
        runCatching { getInteger(key) }.getOrDefault(0)
}
