package com.example.audio

import android.content.Context
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToLong

/**
 * Mixing a timeline down into one recording.
 *
 * The timeline can hold recordings of any length, so nothing here is held in memory: the mixdown
 * walks the timeline a chunk at a time, reads only the part of each clip that overlaps the chunk,
 * adds it with the clip's volume and fades and the track's volume and mute, and writes the sum into
 * a fresh work file. The result is the one open recording, so saving and exporting are untouched.
 *
 * Mono to stereo: a project that is mono writes one channel, which is what the studio already does.
 * A project switched to stereo writes two channels; a mono clip is written to both, so it sits in
 * the middle and is heard on both sides, and a stereo clip keeps its own two channels.
 */
object AudioTimelineMixdown {

    /**
     * Where a clip's audio comes from. A clip can be a file that was picked, or audio that is
     * already in memory, and both are read the same way so the mixdown does not care which.
     */
    interface ClipSource {
        val sampleCount: Long
        val channels: Int

        /** Reads [count] frames from [startFrame] into [into]; returns how many frames were read. */
        fun read(startFrame: Long, into: ShortArray, count: Int): Int
    }

    /** Audio that is already in memory, for example the open recording. */
    class MemorySource(private val pcm: ShortArray, override val channels: Int = 1) : ClipSource {
        override val sampleCount: Long get() = (pcm.size / channels.coerceIn(1, 2)).toLong()

        override fun read(startFrame: Long, into: ShortArray, count: Int): Int {
            val ch = channels.coerceIn(1, 2)
            val frames = count.coerceAtMost(into.size / ch)
            val start = startFrame.coerceIn(0L, sampleCount)
            val wanted = min(frames.toLong(), sampleCount - start).toInt()
            if (wanted <= 0) return 0
            System.arraycopy(pcm, (start * ch).toInt(), into, 0, wanted * ch)
            return wanted
        }
    }

    /** Audio in a work file, for example a recording that is too long to hold in memory. */
    class RecordingSource(private val recording: LongRecording) : ClipSource {
        override val sampleCount: Long get() = recording.sampleCount
        override val channels: Int get() = recording.channels.coerceIn(1, 2)

        override fun read(startFrame: Long, into: ShortArray, count: Int): Int =
            recording.read(startFrame, into, count)
    }

    private const val CHUNK = 65536

    /**
     * Renders the whole timeline into one recording, or null if there is nothing to render.
     *
     * [sampleRate] is the project's rate; every source must already be at that rate, which is what
     * the studio does when a file is added. [stereo] asks for two channels; mono writes one.
     */
    fun render(
        context: Context,
        project: AudioTimelineProject,
        sampleRate: Int,
        stereo: Boolean = project.stereo,
        applyPeakLimiter: Boolean = true,
        title: String = "Timeline mixdown",
        onProgress: (Int) -> Unit = {}
    ): LongRecording? {
        val safeSr = sampleRate.coerceIn(8000, 192000)
        val outCh = if (stereo) 2 else 1
        val totalFrames = msToFrames(project.lengthMs, safeSr)
        if (totalFrames <= 0L) return null

        // Work out where every clip sits in frames once, so the inner loop stays simple.
        val placed = ArrayList<Placed>()
        for (track in project.tracks) {
            val trackVolume = if (track.muted) 0f else (if (track.volume.isFinite()) track.volume else 1f).coerceIn(0f, 2f)
            if (trackVolume <= 0f) continue
            for (clip in track.clips) {
                val startFrame = msToFrames(clip.startMs.coerceAtLeast(0L), safeSr)
                val sourceStart = msToFrames(clip.sourceOffsetMs.coerceAtLeast(0L), safeSr)
                val wantedFrames = msToFrames(clip.lengthMs.coerceAtLeast(0L), safeSr)
                val activeSource = clip.activeSource
                val available = (activeSource.sampleCount - sourceStart).coerceAtLeast(0L)
                val frames = min(wantedFrames, available)
                if (frames <= 0L) continue
                placed.add(
                    Placed(
                        clip = clip,
                        source = activeSource,
                        startFrame = startFrame,
                        sourceStart = sourceStart,
                        frames = frames,
                        volume = (if (clip.volume.isFinite()) clip.volume else 1f).coerceIn(0f, 2f) * trackVolume,
                        fadeInFrames = msToFrames(clip.fadeInMs.coerceAtLeast(0L), safeSr).coerceAtMost(frames),
                        fadeOutFrames = msToFrames(clip.fadeOutMs.coerceAtLeast(0L), safeSr).coerceAtMost(frames)
                    )
                )
            }
        }
        if (placed.isEmpty()) return null

        val limiters = Array(outCh) { PeakLimiter(-0.5f, 80f, safeSr) }
        val chunkFrames = CHUNK / outCh
        val buffer = ShortArray(chunkFrames * outCh)
        val clipBuffer = ShortArray(chunkFrames * 2)
        var writer: LongRecording.Writer? = null
        return try {
            writer = LongRecording.writer(context, safeSr, outCh)
            var position = 0L
            var lastPercent = -1
            while (position < totalFrames) {
                val frames = min(chunkFrames.toLong(), totalFrames - position).toInt()
                java.util.Arrays.fill(buffer, 0, frames * outCh, 0)
                for (item in placed) {
                    val clipEnd = item.startFrame + item.frames
                    val from = max(position, item.startFrame)
                    val to = min(position + frames, clipEnd)
                    if (to <= from) continue
                    val wanted = (to - from).toInt()
                    val sourceFrame = item.sourceStart + (from - item.startFrame)
                    val got = item.source.read(sourceFrame, clipBuffer, wanted)
                    if (got <= 0) continue
                    val srcCh = item.source.channels.coerceIn(1, 2)
                    var frame = 0
                    while (frame < got) {
                        val frameOnClip = (from - item.startFrame) + frame
                        var gain = item.volume
                        if (item.fadeInFrames > 0L && frameOnClip < item.fadeInFrames) {
                            gain *= frameOnClip.toFloat() / item.fadeInFrames.toFloat()
                        }
                        val toEnd = item.frames - frameOnClip
                        if (item.fadeOutFrames > 0L && toEnd < item.fadeOutFrames) {
                            gain *= toEnd.coerceAtLeast(0L).toFloat() / item.fadeOutFrames.toFloat()
                        }
                        val base = ((from - position).toInt() + frame) * outCh
                        if (srcCh == 1) {
                            val value = clipBuffer[frame] * gain
                            var channel = 0
                            while (channel < outCh) {
                                val mixed = buffer[base + channel] + value
                                buffer[base + channel] = mixed.toInt().coerceIn(-32767, 32767).toShort()
                                channel++
                            }
                        } else {
                            val left = clipBuffer[frame * 2] * gain
                            val right = clipBuffer[frame * 2 + 1] * gain
                            if (outCh == 2) {
                                buffer[base] = (buffer[base] + left).toInt().coerceIn(-32767, 32767).toShort()
                                buffer[base + 1] = (buffer[base + 1] + right).toInt().coerceIn(-32767, 32767).toShort()
                            } else {
                                val mono = (left + right) * 0.5f
                                buffer[base] = (buffer[base] + mono).toInt().coerceIn(-32767, 32767).toShort()
                            }
                        }
                        frame++
                    }
                }
                if (applyPeakLimiter) {
                    var i = 0
                    while (i < frames) {
                        var channel = 0
                        while (channel < outCh) {
                            val at = i * outCh + channel
                            buffer[at] = limiters[channel].process(buffer[at])
                            channel++
                        }
                        i++
                    }
                }
                writer.append(buffer, frames)
                position += frames
                val percent = ((position * 100L) / totalFrames).toInt()
                if (percent != lastPercent) {
                    lastPercent = percent
                    onProgress(percent)
                }
            }
            writer.finish(title)
        } catch (t: Throwable) {
            writer?.close()
            null
        }
    }

    /** How long a mixdown of this project will be, in milliseconds, without rendering anything. */
    fun lengthMs(project: AudioTimelineProject): Long = project.lengthMs

    private fun msToFrames(ms: Long, sampleRate: Int): Long =
        (ms.toDouble() / 1000.0 * sampleRate).roundToLong().coerceAtLeast(0L)

    private class Placed(
        val clip: AudioTimelineClip,
        val source: ClipSource,
        val startFrame: Long,
        val sourceStart: Long,
        val frames: Long,
        val volume: Float,
        val fadeInFrames: Long,
        val fadeOutFrames: Long
    )

    /**
     * The same true peak limiter the mix ends with, kept as state so it can run a chunk at a time:
     * attack at once, release with the same time constant, the same soft knee. It is carried from
     * chunk to chunk, so a boundary between two chunks cannot be heard.
     */
    private class PeakLimiter(ceilingDb: Float, releaseMs: Float, sampleRate: Int) {
        private val maxAllowed = (32767f * 10.0.pow(ceilingDb / 20.0)).toFloat().coerceIn(1000f, 32767f)
        private val kneeStart = maxAllowed * 0.90f
        private val kneeRange = (maxAllowed - kneeStart).coerceAtLeast(1f)
        private val twoOverPi = (2.0 / kotlin.math.PI).toFloat()
        private val attackCoef = exp(-1.0 / (0.0002 * sampleRate.toDouble()))
        private val releaseCoef = exp(-1.0 / ((releaseMs.coerceIn(5f, 1000f) / 1000.0) * sampleRate.toDouble()))
        private var gain = 1.0

        fun process(sample: Short): Short {
            val s = sample.toFloat()
            val absVal = abs(s).toDouble()
            val needed = if (absVal > maxAllowed) maxAllowed / absVal else 1.0
            gain = if (needed < gain) {
                needed + (gain - needed) * attackCoef
            } else {
                needed + (gain - needed) * releaseCoef
            }
            val scaled = (s * gain).toFloat()
            val absScaled = abs(scaled)
            val limited = if (absScaled > kneeStart) {
                val excess = absScaled - kneeStart
                val compressed = kneeStart + kneeRange * (kotlin.math.atan(excess / kneeRange) * twoOverPi)
                if (scaled > 0f) compressed else -compressed
            } else {
                scaled
            }
            return limited.toInt().coerceIn(-32767, 32767).toShort()
        }
    }
}
