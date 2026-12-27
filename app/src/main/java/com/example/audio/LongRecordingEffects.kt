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

    /** Volume in decibels, over the whole recording or over [startSample] until [endSample] frames. */
    fun gain(
        context: Context,
        source: LongRecording,
        gainDb: Float,
        startSample: Long = 0L,
        endSample: Long = source.sampleCount,
        onProgress: (Int) -> Unit = {}
    ): LongRecording? {
        val ch = source.channels.coerceIn(1, 2)
        val factor = 10.0.pow(gainDb / 20.0).toFloat()
        val from = startSample.coerceIn(0L, source.sampleCount)
        val to = endSample.coerceIn(from, source.sampleCount)
        return pass(context, source, onProgress) { chunk, offset, frames ->
            for (f in 0 until frames) {
                val at = offset + f
                if (at in from until to) {
                    val base = f * ch
                    for (c in 0 until ch) {
                        chunk[base + c] = (chunk[base + c] * factor).toInt().coerceIn(-32767, 32767).toShort()
                    }
                }
            }
        }
    }

    /** Fades up from silence across the marked stretch of frames. */
    fun fadeIn(
        context: Context,
        source: LongRecording,
        startSample: Long,
        endSample: Long,
        onProgress: (Int) -> Unit = {}
    ): LongRecording? {
        val ch = source.channels.coerceIn(1, 2)
        val from = startSample.coerceIn(0L, source.sampleCount)
        val to = endSample.coerceIn(from, source.sampleCount)
        val range = (to - from).coerceAtLeast(1L)
        return pass(context, source, onProgress) { chunk, offset, frames ->
            for (f in 0 until frames) {
                val at = offset + f
                if (at in from until to) {
                    val factor = (at - from).toFloat() / range.toFloat()
                    val base = f * ch
                    for (c in 0 until ch) {
                        chunk[base + c] = (chunk[base + c] * factor).toInt().coerceIn(-32767, 32767).toShort()
                    }
                }
            }
        }
    }

    /** Fades down to silence across the marked stretch of frames. */
    fun fadeOut(
        context: Context,
        source: LongRecording,
        startSample: Long,
        endSample: Long,
        onProgress: (Int) -> Unit = {}
    ): LongRecording? {
        val ch = source.channels.coerceIn(1, 2)
        val from = startSample.coerceIn(0L, source.sampleCount)
        val to = endSample.coerceIn(from, source.sampleCount)
        val range = (to - from).coerceAtLeast(1L)
        return pass(context, source, onProgress) { chunk, offset, frames ->
            for (f in 0 until frames) {
                val at = offset + f
                if (at in from until to) {
                    val factor = (to - at).toFloat() / range.toFloat()
                    val base = f * ch
                    for (c in 0 until ch) {
                        chunk[base + c] = (chunk[base + c] * factor).toInt().coerceIn(-32767, 32767).toShort()
                    }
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
        val ch = source.channels.coerceIn(1, 2)
        val chunkFrames = if (ch == 1) CHUNK else CHUNK / 2
        val buffer = ShortArray(chunkFrames * ch)
        var peak = 0
        var position = 0L
        while (position < source.sampleCount) {
            val wanted = minOf(chunkFrames.toLong(), source.sampleCount - position).toInt()
            val got = source.read(position, buffer, wanted)
            if (got <= 0) break
            val totalSamples = got * ch
            for (i in 0 until totalSamples) {
                val a = abs(buffer[i].toInt())
                if (a > peak) peak = a
            }
            position += got
            onProgress(((position * 50L) / source.sampleCount).toInt())
        }
        if (peak == 0 || peak > 32760) return null
        val target = (32767f * targetRatio.coerceIn(0.1f, 1.0f)).toInt()
        val factor = target.toFloat() / peak.toFloat()
        return pass(context, source, { percent -> onProgress(50 + percent / 2) }) { chunk, _, frames ->
            val totalSamples = frames * ch
            for (i in 0 until totalSamples) {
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
        // One pair of filter memories per band per channel, carried from chunk to chunk, so the
        // sound is continuous across the join and stereo channels never share filter state.
        val ch = source.channels.coerceIn(1, 2)
        val z1 = Array(ch) { DoubleArray(7) }
        val z2 = Array(ch) { DoubleArray(7) }
        return pass(context, source, onProgress) { chunk, _, frames ->
            for (f in 0 until frames) {
                val base = f * ch
                for (c in 0 until ch) {
                    val cz1 = z1[c]
                    val cz2 = z2[c]
                    var x = chunk[base + c].toDouble()
                    for (band in 0 until 7) {
                        if (gainsDb[band] == 0f) continue
                        val y = b0[band] * x + cz1[band]
                        cz1[band] = b1[band] * x - a1[band] * y + cz2[band]
                        cz2[band] = b2[band] * x - a2[band] * y
                        x = y
                    }
                    chunk[base + c] = x.roundToInt().coerceIn(-32767, 32767).toShort()
                }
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
        val ch = source.channels.coerceIn(1, 2)
        val envelopes = FloatArray(ch)
        return pass(context, source, onProgress) { chunk, _, frames ->
            for (f in 0 until frames) {
                val base = f * ch
                for (c in 0 until ch) {
                    val s = chunk[base + c].toFloat()
                    val absSample = abs(s)
                    var envelope = envelopes[c]
                    envelope = if (absSample > envelope) {
                        envelope * (1f - attackAlpha) + absSample * attackAlpha
                    } else {
                        envelope * (1f - releaseAlpha) + absSample * releaseAlpha
                    }
                    envelopes[c] = envelope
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
                    chunk[base + c] = out.toInt().coerceIn(-32767, 32767).toShort()
                }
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
        val ch = source.channels.coerceIn(1, 2)
        val combBuffers = Array(ch) { Array(combDelays.size) { FloatArray(combDelays[it]) } }
        val combIndices = Array(ch) { IntArray(combDelays.size) }
        val combLp = Array(ch) { FloatArray(combDelays.size) }
        val feedback = (0.62f + roomSize.coerceIn(0f, 1f) * 0.24f).coerceIn(0.3f, 0.88f)
        val damp = damping.coerceIn(0.05f, 0.92f)
        val wet = mix.coerceIn(0f, 1f)
        val ap1Size = (225 * scale).toInt().coerceAtLeast(8)
        val ap2Size = (556 * scale).toInt().coerceAtLeast(16)
        val ap1 = Array(ch) { FloatArray(ap1Size) }
        val ap2 = Array(ch) { FloatArray(ap2Size) }
        val ap1i = IntArray(ch)
        val ap2i = IntArray(ch)
        val apG = 0.5f
        return pass(context, source, onProgress) { chunk, _, frames ->
            for (f in 0 until frames) {
                val base = f * ch
                for (cIdx in 0 until ch) {
                    val dry = chunk[base + cIdx].toFloat()
                    var wetSum = 0f
                    val chCombs = combBuffers[cIdx]
                    val chCombIdx = combIndices[cIdx]
                    val chCombLp = combLp[cIdx]
                    for (c in combDelays.indices) {
                        val buf = chCombs[c]
                        val idx = chCombIdx[c]
                        val delayed = buf[idx]
                        chCombLp[c] = delayed * (1f - damp) + chCombLp[c] * damp
                        buf[idx] = dry + chCombLp[c] * feedback
                        chCombIdx[c] = (idx + 1) % buf.size
                        wetSum += delayed
                    }
                    var rev = wetSum * 0.25f
                    val chAp1 = ap1[cIdx]
                    val chAp2 = ap2[cIdx]
                    val i1 = ap1i[cIdx]
                    val d1 = chAp1[i1]
                    val y1 = -rev * apG + d1
                    chAp1[i1] = rev + d1 * apG
                    ap1i[cIdx] = (i1 + 1) % chAp1.size
                    val i2 = ap2i[cIdx]
                    val d2 = chAp2[i2]
                    val y2 = -y1 * apG + d2
                    chAp2[i2] = y1 + d2 * apG
                    ap2i[cIdx] = (i2 + 1) % chAp2.size
                    rev = y2
                    val mixed = dry * (1f - wet) + rev * wet
                    chunk[base + cIdx] = mixed.roundToInt().coerceIn(-32767, 32767).toShort()
                }
            }
        }
    }

    /**
     * Runs a block transform over a recording that is too long to hold in memory.
     *
     * The transform is built once per channel, so stereo never shares filter state between the two
     * channels, and it is handed one chunk of frames at a time, so the filter carries on across the
     * join exactly as it does inside a chunk. The result is written into a fresh work file and the
     * caller deletes the old one. This is what lets a filter or a tone tool work on a recording of
     * any length, and say how far along it is as it goes.
     */
    fun blockTransform(
        context: Context,
        source: LongRecording,
        transformFactory: () -> StreamingAudioFile.BlockTransform,
        onProgress: (Int) -> Unit = {}
    ): LongRecording? {
        if (source.sampleCount <= 0L) return null
        val ch = source.channels.coerceIn(1, 2)
        val chunkFrames = (CHUNK / ch).coerceAtLeast(1)
        val interleaved = ShortArray(chunkFrames * ch)
        val left = ShortArray(chunkFrames)
        val right = if (ch == 2) ShortArray(chunkFrames) else null
        val leftChain = transformFactory()
        val rightChain = if (ch == 2) transformFactory() else null
        var writer: LongRecording.Writer? = null
        return try {
            writer = LongRecording.writer(context, source.sampleRate, ch)
            var position = 0L
            var lastPercent = -1
            while (position < source.sampleCount) {
                val wanted = minOf(chunkFrames.toLong(), source.sampleCount - position).toInt()
                val got = source.read(position, interleaved, wanted)
                if (got <= 0) break
                if (ch == 1) {
                    leftChain.process(interleaved, got, source.sampleRate)
                } else {
                    val rightBuf = right!!
                    val rightChainUsed = rightChain!!
                    var f = 0
                    while (f < got) {
                        left[f] = interleaved[f * 2]
                        rightBuf[f] = interleaved[f * 2 + 1]
                        f++
                    }
                    leftChain.process(left, got, source.sampleRate)
                    rightChainUsed.process(rightBuf, got, source.sampleRate)
                    f = 0
                    while (f < got) {
                        interleaved[f * 2] = left[f]
                        interleaved[f * 2 + 1] = rightBuf[f]
                        f++
                    }
                }
                writer.append(interleaved, got)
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

    /**
     * Reads the whole recording a chunk of frames at a time, lets [work] change the chunk in place,
     * and writes the result into a fresh work file. This is the only place that touches the file.
     */
    private fun pass(
        context: Context,
        source: LongRecording,
        onProgress: (Int) -> Unit,
        work: (ShortArray, Long, Int) -> Unit
    ): LongRecording? {
        if (source.sampleCount <= 0L) return null
        val ch = source.channels.coerceIn(1, 2)
        val chunkFrames = if (ch == 1) CHUNK else CHUNK / 2
        val buffer = ShortArray(chunkFrames * ch)
        var writer: LongRecording.Writer? = null
        return try {
            writer = LongRecording.writer(context, source.sampleRate, ch)
            var position = 0L
            var lastPercent = -1
            while (position < source.sampleCount) {
                val wanted = minOf(chunkFrames.toLong(), source.sampleCount - position).toInt()
                val got = source.read(position, buffer, wanted)
                if (got <= 0) break
                work(buffer, position, got)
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
