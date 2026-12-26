package com.example.audio

import android.content.Context
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * A real vocoder, the robot voice.
 *
 * The recording is split into sixteen frequency bands. Each band is measured to see how loud it is
 * from moment to moment, and that measurement is used to shape a carrier: a steady tone or a hiss
 * that has no words in it at all. Put back together, the carrier wears the words of the recording
 * while keeping its own pitch, which is exactly what a vocoder does and what the old preset only
 * pretended to do.
 *
 * Plain code, no model, and it works a chunk at a time so a long recording costs no more memory
 * than a short one.
 */
object Vocoder {

    /** One band: a band-pass on the recording, an envelope, and a band-pass on the carrier. */
    private class Band(val frequency: Double, sampleRate: Double) {
        private val modulator = Biquad.bandPass(frequency, sampleRate)
        private val carrier = Biquad.bandPass(frequency, sampleRate)
        private val attack = coefficient(sampleRate, 4.0)
        private val release = coefficient(sampleRate, 40.0)
        private var envelope = 0.0

        fun process(input: Double, carrierSample: Double): Double {
            val measured = abs(modulator.next(input))
            envelope += if (measured > envelope) {
                (measured - envelope) * attack
            } else {
                (measured - envelope) * release
            }
            return carrier.next(carrierSample) * envelope
        }

        private fun coefficient(rate: Double, milliseconds: Double): Double {
            val samples = (rate * milliseconds / 1000.0).coerceAtLeast(1.0)
            return 1.0 - kotlin.math.exp(-1.0 / samples)
        }
    }

    /** A two-pole band-pass with its own memory, in the usual direct form. */
    private class Biquad private constructor(
        private val b0: Double,
        private val b1: Double,
        private val b2: Double,
        private val a1: Double,
        private val a2: Double
    ) {
        private var x1 = 0.0
        private var x2 = 0.0
        private var y1 = 0.0
        private var y2 = 0.0

        fun next(x: Double): Double {
            val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
            x2 = x1
            x1 = x
            y2 = y1
            y1 = y
            return y
        }

        companion object {
            fun bandPass(frequency: Double, sampleRate: Double): Biquad {
                val f = frequency.coerceIn(40.0, sampleRate * 0.45)
                val q = 1.6
                val w0 = 2.0 * PI * f / sampleRate
                val cosW = cos(w0)
                val alpha = sin(w0) / (2.0 * q)
                val a0 = 1.0 + alpha
                return Biquad(
                    b0 = alpha / a0,
                    b1 = 0.0,
                    b2 = -alpha / a0,
                    a1 = (-2.0 * cosW) / a0,
                    a2 = (1.0 - alpha) / a0
                )
            }
        }
    }

    /** One pass over a chunk, carrying the bands and the carrier so the joins do not click. */
    class State(sampleRate: Int, carrierHz: Float, useNoise: Boolean, mix: Float, bands: Int = 16) {
        private val rate = sampleRate.coerceIn(8000, 96000).toDouble()
        private val wet = mix.coerceIn(0f, 1f).toDouble()
        private val bandList: List<Band>
        private val noise = useNoise
        private var phase = 0.0
        private var random = 12345L
        private val step = 2.0 * PI * carrierHz.coerceIn(40f, 800f).toDouble() / rate

        init {
            val count = bands.coerceIn(4, 24)
            val low = 120.0
            val high = (rate * 0.45).coerceAtMost(9000.0)
            bandList = (0 until count).map { index ->
                val position = index.toDouble() / (count - 1).toDouble()
                Band(low * (high / low).pow(position), rate)
            }
        }

        /** Vocodes the first [count] samples of [chunk] in place. */
        fun process(chunk: ShortArray, count: Int = chunk.size) {
            if (wet <= 0.0) return
            for (i in 0 until count) {
                val dry = chunk[i].toDouble()
                val carrierSample = if (noise) {
                    random = random * 6364136223846793005L + 1442695040888963407L
                    ((random shr 40).toDouble() / 8388608.0) - 1.0
                } else {
                    sin(phase)
                }
                phase += step
                if (phase > 2.0 * PI) phase -= 2.0 * PI
                var sum = 0.0
                for (band in bandList) sum += band.process(dry, carrierSample)
                // Sixteen bands add up quickly; this keeps the result at a sane level.
                val voiced = sum * 0.6
                val out = dry * (1.0 - wet) + voiced * wet
                chunk[i] = out.toInt().coerceIn(-32767, 32767).toShort()
            }
        }
    }

    /** Vocodes a whole array, the way the short recording tools work. */
    fun apply(
        samples: ShortArray,
        sampleRate: Int,
        carrierHz: Float = 120f,
        useNoise: Boolean = false,
        mix: Float = 1f
    ): ShortArray {
        if (samples.isEmpty()) return samples
        State(sampleRate, carrierHz, useNoise, mix).process(samples, samples.size)
        return samples
    }

    /** Vocodes a stereo recording using separate band and carrier state per channel. */
    fun applyStereo(
        left: ShortArray,
        right: ShortArray,
        sampleRate: Int,
        carrierHz: Float = 120f,
        useNoise: Boolean = false,
        mix: Float = 1f
    ): Pair<ShortArray, ShortArray> {
        if (left.isEmpty() || right.size != left.size) return left to right
        State(sampleRate, carrierHz, useNoise, mix).process(left, left.size)
        State(sampleRate, carrierHz, useNoise, mix).process(right, right.size)
        return left to right
    }

    /** Vocodes a long recording into a new work file, a chunk at a time. */
    fun apply(
        context: Context,
        source: LongRecording,
        carrierHz: Float = 120f,
        useNoise: Boolean = false,
        mix: Float = 1f,
        onProgress: (Int) -> Unit = {}
    ): LongRecording? {
        if (source.sampleCount <= 0L) return null
        val ch = source.channels.coerceIn(1, 2)
        if (ch == 2) {
            val chunkFrames = 32768
            val interleaved = ShortArray(chunkFrames * 2)
            val bufL = ShortArray(chunkFrames)
            val bufR = ShortArray(chunkFrames)
            var writer: LongRecording.Writer? = null
            return try {
                writer = LongRecording.writer(context, source.sampleRate, 2)
                val stateL = State(source.sampleRate, carrierHz, useNoise, mix)
                val stateR = State(source.sampleRate, carrierHz, useNoise, mix)
                var position = 0L
                var lastPercent = -1
                while (position < source.sampleCount) {
                    val wanted = minOf(chunkFrames.toLong(), source.sampleCount - position).toInt()
                    val got = source.read(position, interleaved, wanted)
                    if (got <= 0) break
                    for (i in 0 until got) {
                        bufL[i] = interleaved[i * 2]
                        bufR[i] = interleaved[i * 2 + 1]
                    }
                    stateL.process(bufL, got)
                    stateR.process(bufR, got)
                    for (i in 0 until got) {
                        interleaved[i * 2] = bufL[i]
                        interleaved[i * 2 + 1] = bufR[i]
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
            } catch (_: Throwable) {
                writer?.close()
                null
            }
        }
        val buffer = ShortArray(65536)
        var writer: LongRecording.Writer? = null
        return try {
            writer = LongRecording.writer(context, source.sampleRate)
            val state = State(source.sampleRate, carrierHz, useNoise, mix)
            var position = 0L
            var lastPercent = -1
            while (position < source.sampleCount) {
                val wanted = minOf(65536L, source.sampleCount - position).toInt()
                val got = source.read(position, buffer, wanted)
                if (got <= 0) break
                state.process(buffer, got)
                writer.append(buffer, got)
                position += got
                val percent = ((position * 100L) / source.sampleCount).toInt()
                if (percent != lastPercent) {
                    lastPercent = percent
                    onProgress(percent)
                }
            }
            writer.finish(source.title)
        } catch (_: Throwable) {
            writer?.close()
            null
        }
    }
}
