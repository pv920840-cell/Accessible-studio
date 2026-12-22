package com.example.audio

import android.content.Context
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Effects for a recording that is too long to hold in memory.
 *
 * Every effect here does the same thing the short-recording version does, but it reads the
 * recording a chunk at a time, keeps only the state the effect needs between chunks, and writes
 * the result into a new work file. An hour costs a few hundred kilobytes, not a few hundred
 * megabytes.
 *
 * The numbers match the existing whole-array versions on purpose, so a recording sounds the same
 * whether it is cleaned before or after it grows past twenty minutes. Each function returns the
 * new recording, or null when it could not be made; the caller deletes the old one.
 */
object LongRecordingEffects {

    /** Big enough to be quick, small enough that a chunk costs nothing in memory. */
    const val CHUNK = 65536

    /** Volume in decibels, over the whole recording or over [startSample] until [endSample]. */
    fun gain(
        context: Context,
        source: LongRecording,
        gainDb: Float,
        startSample: Long = 0L,
        endSample: Long = source.sampleCount,
        onProgress: (Int) -> Unit = {}
    ): LongRecording? {
        val factor = 10.0.pow(gainDb / 20.0).toFloat()
        val from = startSample.coerceIn(0L, source.sampleCount)
        val to = endSample.coerceIn(from, source.sampleCount)
        return pass(context, source, onProgress) { chunk, offset ->
            for (i in chunk.indices) {
                val at = offset + i
                if (at in from until to) {
                    chunk[i] = (chunk[i] * factor).toInt().coerceIn(-32767, 32767).toShort()
                }
            }
        }
    }

    /** Fades up from silence across the marked stretch. */
    fun fadeIn(
        context: Context,
        source: LongRecording,
        startSample: Long,
        endSample: Long,
        onProgress: (Int) -> Unit = {}
    ): LongRecording? {
        val from = startSample.coerceIn(0L, source.sampleCount)
        val to = endSample.coerceIn(from, source.sampleCount)
        val range = (to - from).coerceAtLeast(1L)
        return pass(context, source, onProgress) { chunk, offset ->
            for (i in chunk.indices) {
                val at = offset + i
                if (at in from until to) {
                    val factor = (at - from).toFloat() / range.toFloat()
                    chunk[i] = (chunk[i] * factor).toInt().coerceIn(-32767, 32767).toShort()
                }
            }
        }
    }

    /** Fades down to silence across the marked stretch. */
    fun fadeOut(
        context: Context,
        source: LongRecording,
        startSample: Long,
        endSample: Long,
        onProgress: (Int) -> Unit = {}
    ): LongRecording? {
        val from = startSample.coerceIn(0L, source.sampleCount)
        val to = endSample.coerceIn(from, source.sampleCount)
        val range = (to - from).coerceAtLeast(1L)
        return pass(context, source, onProgress) { chunk, offset ->
            for (i in chunk.indices) {
                val at = offset + i
                if (at in from until to) {
                    val factor = (to - at).toFloat() / range.toFloat()
                    chunk[i] = (chunk[i] * factor).toInt().coerceIn(-32767, 32767).toShort()
                }
            }
        }
    }

    /**
     * Raises the loudest point to just under full scale, the same as Maximize Volume does on a
     * short recording. It reads the file twice: once to find the peak, once to scale it.
     */
    fun normalize(
        context: Context,
        source: LongRecording,
        targetRatio: Float = 0.98f,
        onProgress: (Int) -> Unit = {}
    ): LongRecording? {
        if (source.sampleCount <= 0L) return null
        val buffer = ShortArray(CHUNK)
        var peak = 0
        var position = 0L
        while (position < source.sampleCount) {
            val wanted = minOf(CHUNK.toLong(), source.sampleCount - position).toInt()
            val got = source.read(position, buffer, wanted)
            if (got <= 0) break
            for (i in 0 until got) {
                val a = abs(buffer[i].toInt())
                if (a > peak) peak = a
            }
            position += got
            onProgress(((position * 50L) / source.sampleCount).toInt())
        }
        if (peak == 0 || peak > 32760) return null
        val target = (32767f * targetRatio.coerceIn(0.1f, 1.0f)).toInt()
        val factor = target.toFloat() / peak.toFloat()
        return pass(context, source, { percent -> onProgress(50 + percent / 2) }) { chunk, _ ->
            for (i in chunk.indices) {
                chunk[i] = (chunk[i] * factor).toInt().coerceIn(-32767, 32767).toShort()
            }
        }
    }

    /**
     * The seven band equalizer, band by band, in decibels.
     *
     * The bands are 60, 150, 400, 1000, 2500, 6000 and 15000 hertz, the same seven the short
     * recording equalizer uses, and each one is a peaking filter at that centre.
     */
    fun equalizer(
        context: Context,
        source: LongRecording,
        gainsDb: FloatArray,
        onProgress: (Int) -> Unit = {}
    ): LongRecording? {
        if (gainsDb.size < 7) return null
        if (gainsDb.all { it == 0f }) return null
        val centres = floatArrayOf(60f, 150f, 400f, 1000f, 2500f, 6000f, 15000f)
        val sr = source.sampleRate.coerceIn(8000, 96000).toDouble()
        val b0 = DoubleArray(7)
        val b1 = DoubleArray(7)
        val b2 = DoubleArray(7)
        val a1 = DoubleArray(7)
        val a2 = DoubleArray(7)
        for (band in 0 until 7) {
            val f = centres[band].toDouble().coerceIn(20.0, sr * 0.45)
            val a = 10.0.pow(gainsDb[band].toDouble() / 40.0)
            val w0 = 2.0 * PI * f / sr
            val cosW = cos(w0)
            val alpha = sin(w0) / 2.0
            val a0 = 1.0 + alpha / a
            b0[band] = (1.0 + alpha * a) / a0
            b1[band] = (-2.0 * cosW) / a0
            b2[band] = (1.0 - alpha * a) / a0
            a1[band] = (-2.0 * cosW) / a0
            a2[band] = (1.0 - alpha / a) / a0
        }
        // One pair of filter memories per band, carried from chunk to chunk, so the sound is
        // continuous across the join instead of clicking at every boundary.
        val z1 = DoubleArray(7)
        val z2 = DoubleArray(7)
        return pass(context, source, onProgress) { chunk, _ ->
            for (i in chunk.indices) {
                var x = chunk[i].toDouble()
                for (band in 0 until 7) {
                    if (gainsDb[band] == 0f) continue
                    val y = b0[band] * x + z1[band]
                    z1[band] = b1[band] * x - a1[band] * y + z2[band]
                    z2[band] = b2[band] * x - a2[band] * y
                    x = y
                }
                chunk[i] = x.roundToInt().coerceIn(-32767, 32767).toShort()
            }
        }
    }

    /** The same compressor the short recording tools use, with its envelope carried across chunks. */
    fun compressor(
        context: Context,
        source: LongRecording,
        thresholdDb: Float = -12.0f,
        ratio: Float = 4.0f,
        makeupGainDb: Float = 3.0f,
        peakLimiter: Boolean = true,
        onProgress: (Int) -> Unit = {}
    ): LongRecording? {
        val safeRatio = ratio.coerceAtLeast(1.0f)
        val threshLinear = 10.0.pow(thresholdDb / 20.0).toFloat() * 32767f
        val makeupGain = 10.0.pow(makeupGainDb / 20.0).toFloat()
        val attackAlpha = 0.1f
        val releaseAlpha = 0.001f
        var envelope = 0f
        return pass(context, source, onProgress) { chunk, _ ->
            for (i in chunk.indices) {
                val s = chunk[i].toFloat()
                val absSample = abs(s)
                envelope = if (absSample > envelope) {
                    envelope * (1f - attackAlpha) + absSample * attackAlpha
                } else {
                    envelope * (1f - releaseAlpha) + absSample * releaseAlpha
                }
                var gain = 1.0f
                if (envelope > threshLinear) {
                    val excess = envelope - threshLinear
                    val compressedExcess = excess / safeRatio
                    val targetLevel = threshLinear + compressedExcess
                    gain = targetLevel / envelope
                }
                var out = s * gain * makeupGain
                if (peakLimiter && abs(out) > 32000f) {
                    out = atan(out / 32000f) * 32000f
                }
                chunk[i] = out.toInt().coerceIn(-32767, 32767).toShort()
            }
        }
    }

    /**
     * The room reverb, ported from the short recording version: four combs and two diffusers,
     * with their delay lines carried across chunks so the tail never breaks.
     */
    fun reverb(
        context: Context,
        source: LongRecording,
        roomSize: Float = 0.45f,
        damping: Float = 0.40f,
        mix: Float = 0.25f,
        onProgress: (Int) -> Unit = {}
    ): LongRecording? {
        val sr = source.sampleRate.coerceIn(8000, 96000)
        val scale = (sr / 44100.0) * (0.45 + roomSize.coerceIn(0.05f, 1.0f) * 0.85)
        val combDelays = intArrayOf(
            (1116 * scale).toInt().coerceAtLeast(16),
            (1188 * scale).toInt().coerceAtLeast(24),
            (1277 * scale).toInt().coerceAtLeast(32),
            (1356 * scale).toInt().coerceAtLeast(40)
        )
        val combBuffers = Array(combDelays.size) { FloatArray(combDelays[it]) }
        val combIndices = IntArray(combDelays.size)
        val combLp = FloatArray(combDelays.size)
        val feedback = (0.62f + roomSize.coerceIn(0f, 1f) * 0.24f).coerceIn(0.3f, 0.88f)
        val damp = damping.coerceIn(0.05f, 0.92f)
        val wet = mix.coerceIn(0f, 1f)
        val ap1 = FloatArray((225 * scale).toInt().coerceAtLeast(8))
        val ap2 = FloatArray((556 * scale).toInt().coerceAtLeast(16))
        var ap1i = 0
        var ap2i = 0
        val apG = 0.5f
        return pass(context, source, onProgress) { chunk, _ ->
            for (i in chunk.indices) {
                val dry = chunk[i].toFloat()
                var wetSum = 0f
                for (c in combDelays.indices) {
                    val buf = combBuffers[c]
                    val idx = combIndices[c]
                    val delayed = buf[idx]
                    combLp[c] = delayed * (1f - damp) + combLp[c] * damp
                    buf[idx] = dry + combLp[c] * feedback
                    combIndices[c] = (idx + 1) % buf.size
                    wetSum += delayed
                }
                var rev = wetSum * 0.25f
                val d1 = ap1[ap1i]
                val y1 = -rev * apG + d1
                ap1[ap1i] = rev + d1 * apG
                ap1i = (ap1i + 1) % ap1.size
                val d2 = ap2[ap2i]
                val y2 = -y1 * apG + d2
                ap2[ap2i] = y1 + d2 * apG
                ap2i = (ap2i + 1) % ap2.size
                rev = y2
                val mixed = dry * (1f - wet) + rev * wet
                chunk[i] = mixed.roundToInt().coerceIn(-32767, 32767).toShort()
            }
        }
    }

    /**
     * Reads the whole recording a chunk at a time, lets [work] change the chunk in place, and
     * writes the result into a fresh work file. This is the only place that touches the file.
     */
    private fun pass(
        context: Context,
        source: LongRecording,
        onProgress: (Int) -> Unit,
        work: (ShortArray, Long) -> Unit
    ): LongRecording? {
        if (source.sampleCount <= 0L) return null
        val buffer = ShortArray(CHUNK)
        var writer: LongRecording.Writer? = null
        return try {
            writer = LongRecording.writer(context, source.sampleRate)
            var position = 0L
            var lastPercent = -1
            while (position < source.sampleCount) {
                val wanted = minOf(CHUNK.toLong(), source.sampleCount - position).toInt()
                val got = source.read(position, buffer, wanted)
                if (got <= 0) break
                work(buffer, position)
                writer.append(buffer, got)
                position += got
                val percent = ((position * 100L) / source.sampleCount).toInt()
                if (percent != lastPercent) {
                    lastPercent = percent
                    onProgress(percent)
                }
            }
            writer.finish(source.title)
        } catch (t: Throwable) {
            writer?.close()
            null
        }
    }
}
