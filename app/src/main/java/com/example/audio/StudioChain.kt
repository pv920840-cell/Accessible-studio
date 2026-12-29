package com.example.audio

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Finds the steady tones a room makes: a fan motor, a fridge, a transformer hum.
 *
 * The quietest part of a recording is the room on its own, so that is where the tones are
 * measured. A frequency is offered when it stands clear of its neighbours in that average, which
 * is what a motor tone does and broadband hiss does not.
 */
object NotchFinder {

    /** Up to [maxCount] frequencies in Hz, low to high, that stand out of the room's own spectrum. */
    fun detect(samples: ShortArray, sampleRate: Int, maxCount: Int = 6): List<Float> {
        if (samples.size < SIZE || sampleRate < 8000) return emptyList()
        val frames = (samples.size - SIZE) / HOP + 1
        if (frames < 4) return emptyList()

        // Which frames are quiet: the room without anyone speaking over it.
        val frameLevel = FloatArray(frames)
        for (k in 0 until frames) {
            var sum = 0.0
            val start = k * HOP
            for (i in 0 until SIZE) {
                val v = samples[start + i] / 32768.0
                sum += v * v
            }
            frameLevel[k] = sqrt(sum / SIZE).toFloat()
        }
        val sorted = frameLevel.sortedArray()
        val quietCut = sorted[(frames * 0.2f).toInt().coerceIn(0, frames - 1)]

        val fft = Fft(SIZE / 2)
        val spec = ComplexArray(SIZE / 2 + 1)
        val scratch = FloatArray(SIZE)
        val window = FloatArray(SIZE) { i -> (0.5 - 0.5 * cos(2.0 * Math.PI * i / (SIZE - 1))).toFloat() }
        val average = DoubleArray(SIZE / 2 + 1)
        var used = 0
        for (k in 0 until frames) {
            if (frameLevel[k] > quietCut) continue
            val start = k * HOP
            for (i in 0 until SIZE) scratch[i] = (samples[start + i] / 32768f) * window[i]
            fft.realForward(scratch, spec)
            for (b in average.indices) {
                average[b] += sqrt((spec.re[b] * spec.re[b] + spec.im[b] * spec.im[b]).toDouble())
            }
            used++
        }
        if (used == 0) return emptyList()
        for (b in average.indices) average[b] /= used

        val maxBin = minOf(average.size - 2, (MAX_HZ / (sampleRate.toDouble() / SIZE)).toInt())
        val candidates = ArrayList<Pair<Float, Double>>()
        for (b in 2 until maxBin) {
            val here = average[b]
            if (here <= 0.0) continue
            // stand clear of the neighbours on both sides
            val left = (average[maxOf(0, b - SPREAD)] + average[maxOf(0, b - 1)]) / 2.0
            val right = (average[minOf(average.size - 1, b + SPREAD)] + average[minOf(average.size - 1, b + 1)]) / 2.0
            val around = maxOf(left, right, 1e-12)
            val prominence = 20.0 * log10(here / around)
            if (prominence >= 6.0) candidates.add((b * sampleRate.toFloat() / SIZE) to prominence)
        }
        // strongest first, then drop anything within a semitone of one already taken
        candidates.sortByDescending { it.second }
        val picked = ArrayList<Float>()
        for (c in candidates) {
            if (picked.any { abs(it - c.first) < it * 0.03f }) continue
            picked.add(c.first)
            if (picked.size >= maxCount) break
        }
        return picked.sorted()
    }

    private const val SIZE = 4096
    private const val HOP = 2048
    private const val SPREAD = 6
    private const val MAX_HZ = 1200.0
}

/**
 * Three stages in a row for the app's own cleaner: notch filters on the room's tones, the spectral
 * cleaner, then a gate that closes below the level the user sets.
 *
 * The notch depth is a blend, so at zero the notches are off and at one they cut fully. The gate
 * opens and closes with a short attack and a longer release so it does not chop words.
 */
class NotchGateChain(
    private val sampleRate: Int,
    notches: List<Float>,
    private val notchDepth: Float,
    private val gateDb: Float
) {

    private val biquads: Array<Biquad> = notches
        .filter { it > 20f && it < sampleRate / 2f - 100f }
        .map { Biquad.notch(it.toDouble(), sampleRate.toDouble()) }
        .toTypedArray()

    private val depth = notchDepth.coerceIn(0f, 1f)
    private val gateThreshold = 10.0.pow(gateDb / 20.0)
    private var envelope = 0.0
    private var gateGain = 1.0

    fun process(buf: ShortArray, count: Int) {
        if (count <= 0) return
        val attack = 1.0 - kotlin.math.exp(-1.0 / (0.005 * sampleRate))
        val release = 1.0 - kotlin.math.exp(-1.0 / (0.150 * sampleRate))
        val gateFloor = 0.1          // 20 dB down when closed
        val gateSmooth = 1.0 - kotlin.math.exp(-1.0 / (0.020 * sampleRate))

        for (i in 0 until count) {
            var v = buf[i] / 32768.0
            if (biquads.isNotEmpty() && depth > 0f) {
                for (b in biquads) {
                    val filtered = b.step(v)
                    v += depth * (filtered - v)
                }
            }
            // envelope for the gate
            val level = abs(v)
            envelope += (level - envelope) * if (level > envelope) attack else release
            val target = if (envelope > gateThreshold) 1.0 else gateFloor
            gateGain += (target - gateGain) * gateSmooth
            v *= gateGain
            buf[i] = (v * 32767.0).toInt().coerceIn(-32768, 32767).toShort()
        }
    }

    /** One biquad band-stop, the standard audio-eq form. */
    class Biquad private constructor(
        private val b0: Double, private val b1: Double, private val b2: Double,
        private val a1: Double, private val a2: Double
    ) {
        private var x1 = 0.0
        private var x2 = 0.0
        private var y1 = 0.0
        private var y2 = 0.0

        fun step(x: Double): Double {
            val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
            x2 = x1; x1 = x
            y2 = y1; y1 = y
            return y
        }

        companion object {
            fun notch(freq: Double, sampleRate: Double, q: Double = 30.0): Biquad {
                val w0 = 2.0 * Math.PI * freq / sampleRate
                val alpha = sin(w0) / (2.0 * q)
                val a0 = 1.0 + alpha
                return Biquad(
                    b0 = 1.0 / a0,
                    b1 = -2.0 * cos(w0) / a0,
                    b2 = 1.0 / a0,
                    a1 = -2.0 * cos(w0) / a0,
                    a2 = (1.0 - alpha) / a0
                )
            }
        }
    }
}

/**
 * Runs a cleaner, then the notch and the gate over the same blocks. Wrapping a cleaner this way
 * means the chain means the same thing on every cleaner, models included.
 */
class ChainedAfterBlockTransform(
    private val inner: StreamingAudioFile.BlockTransform,
    private val notches: List<Float>,
    private val notchDepth: Float,
    private val gateDb: Float
) : StreamingAudioFile.BlockTransform {

    private var chain: NotchGateChain? = null
    private var chainRate = 0

    override fun process(buf: ShortArray, count: Int, sampleRate: Int) {
        if (count <= 0) return
        inner.process(buf, count, sampleRate)
        var c = chain
        if (c == null || chainRate != sampleRate) {
            c = NotchGateChain(sampleRate, notches, notchDepth, gateDb)
            chain = c
            chainRate = sampleRate
        }
        c.process(buf, count)
    }
}

/** The same chain over a whole array, for the in-memory path that a block runner falls back to. */
fun applyChainToArray(
    samples: ShortArray,
    sampleRate: Int,
    notches: List<Float>,
    notchDepth: Float,
    gateDb: Float
): ShortArray {
    if (samples.isEmpty()) return samples
    val out = samples.copyOf()
    NotchGateChain(sampleRate, notches, notchDepth, gateDb).process(out, out.size)
    return out
}
