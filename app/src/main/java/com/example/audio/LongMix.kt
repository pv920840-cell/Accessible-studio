package com.example.audio

import android.content.Context
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.round

/**
 * Mix, for a recording that is too long to hold in memory.
 *
 * Mix has always added the second track, and any tracks after it, to the recording that is open.
 * That worked while the open recording fitted in memory. A recording of an hour does not, so this
 * reads the open recording a chunk at a time from the file it already lives in, adds the other
 * tracks at the offsets and volumes the panel says, and writes the result into a fresh work file.
 *
 * The arithmetic is the arithmetic of [StudioAudioProcessor.mixManyAudioTracks], line for line: the
 * main volume clamped the same way, the same negative offset handling, the same five millisecond
 * fade when a track starts before zero, the same clamp after each sum, and the same -0.5 dB true
 * peak limiter at the end, carried from chunk to chunk so a boundary cannot be heard. A recording
 * therefore sounds exactly as it does when it is short enough to be mixed in memory.
 */
object LongMix {

    /** One track laid over the open recording, exactly as the panel holds it. */
    data class Track(val pcm: ShortArray, val startMs: Long, val volume: Float)

    private const val CHUNK = 65536

    fun mix(
        context: Context,
        main: LongRecording,
        mainVolume: Float,
        tracks: List<Track>,
        applyPeakLimiter: Boolean,
        sampleRate: Int,
        onProgress: (Int) -> Unit = {}
    ): LongRecording? {
        if (main.sampleCount <= 0L) return null
        val safeSr = sampleRate.coerceIn(8000, 192000)
        val safeMainVol = (if (mainVolume.isFinite()) mainVolume else 1.0f).coerceIn(0f, 2f)

        val positions = IntArray(tracks.size)
        val skips = IntArray(tracks.size)
        val volumes = FloatArray(tracks.size)
        val fades = IntArray(tracks.size)
        var totalFrames = main.sampleCount
        for ((index, track) in tracks.withIndex()) {
            val rawPos = round((track.startMs.toDouble() / 1000.0) * safeSr)
            val skip = if (rawPos < 0.0) (-rawPos).toLong().coerceAtMost(track.pcm.size.toLong()).toInt() else 0
            val pos = if (rawPos >= 0.0) rawPos.toLong().coerceAtMost((Int.MAX_VALUE / 4).toLong()).toInt() else 0
            positions[index] = pos
            skips[index] = skip
            volumes[index] = (if (track.volume.isFinite()) track.volume else 0.85f).coerceIn(0f, 2f)
            val len = (track.pcm.size - skip).coerceAtLeast(0)
            fades[index] = if (skip > 0) min(len, (safeSr * 0.005).toInt().coerceAtLeast(1)) else 0
            val end = pos.toLong() + len.toLong()
            if (end > totalFrames) totalFrames = end
        }
        if (totalFrames <= 0L) return null

        val ch = main.channels.coerceIn(1, 2)
        val limiters = Array(ch) { PeakLimiter(-0.5f, 80f, safeSr) }
        val chunkFrames = CHUNK / ch
        val buffer = ShortArray(chunkFrames * ch)
        val mainChunk = ShortArray(chunkFrames * ch)
        var writer: LongRecording.Writer? = null
        return try {
            writer = LongRecording.writer(context, main.sampleRate, ch)
            var position = 0L
            var lastPercent = -1
            while (position < totalFrames) {
                val frames = min(chunkFrames.toLong(), totalFrames - position).toInt()
                java.util.Arrays.fill(buffer, 0, frames * ch, 0)
                val mainStart = position.coerceAtMost(main.sampleCount)
                val mainWanted = min(frames.toLong(), (main.sampleCount - mainStart).coerceAtLeast(0L)).toInt()
                if (mainWanted > 0) {
                    val got = main.read(mainStart, mainChunk, mainWanted)
                    if (got > 0) {
                        val offset = (mainStart - position).toInt() * ch
                        var i = 0
                        while (i < got * ch) {
                            buffer[offset + i] = (mainChunk[i] * safeMainVol).toInt().coerceIn(-32767, 32767).toShort()
                            i++
                        }
                    }
                }
                for ((index, track) in tracks.withIndex()) {
                    val len = (track.pcm.size - skips[index]).coerceAtLeast(0)
                    if (len <= 0) continue
                    val trackStart = positions[index].toLong()
                    val from = max(position, trackStart)
                    val to = min(position + frames, trackStart + len)
                    if (to <= from) continue
                    val vol = volumes[index]
                    val fade = fades[index]
                    var at = from
                    while (at < to) {
                        val k = (at - trackStart).toInt()
                        val edge = if (fade > 0 && k < fade) k.toFloat() / fade.toFloat() else 1.0f
                        val base = (at - position).toInt() * ch
                        val value = track.pcm[skips[index] + k] * vol * edge
                        var channel = 0
                        while (channel < ch) {
                            val mixed = buffer[base + channel] + value
                            buffer[base + channel] = mixed.toInt().coerceIn(-32767, 32767).toShort()
                            channel++
                        }
                        at++
                    }
                }
                if (applyPeakLimiter) {
                    var i = 0
                    while (i < frames) {
                        var channel = 0
                        while (channel < ch) {
                            val at = i * ch + channel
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
            writer.finish(main.title)
        } catch (t: Throwable) {
            writer?.close()
            null
        }
    }

    /**
     * The same true peak limiter the whole-array mix ends with, kept as state so it can run a chunk
     * at a time: attack at once, release with the same time constant, the same soft knee.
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
