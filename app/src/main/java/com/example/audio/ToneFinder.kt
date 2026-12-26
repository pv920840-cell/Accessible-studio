package com.example.audio

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * Finds the one frequency that is ringing in a recording, and says it in words.
 *
 * A hum, a whine from a charger, a whistle from a fridge: each is one narrow spike standing above
 * the rest of the spectrum. This looks at a handful of windows spread across the marked range or the
 * whole file, averages their spectra, and picks the spike that stands highest above the sound around
 * it. Nothing here is a model, and nothing needs a picture.
 */
object ToneFinder {

    /** One ringing frequency, with how far it stands above the sound around it. */
    data class Tone(val frequencyHz: Double, val levelDb: Double, val prominenceDb: Double)

    private const val WINDOW = 8192
    private const val NEIGHBOURHOOD = 24
    private const val MIN_PROMINENCE = 4.0

    /**
     * Returns the strongest ringing tone between [fromSample] and [toSample], or null when the
     * recording has no clear one. A clear tone stands at least 4 times above the sound around it.
     */
    fun find(
        samples: ShortArray,
        sampleRate: Int,
        fromSample: Int = 0,
        toSample: Int = samples.size,
        maxHz: Double = 12000.0
    ): Tone? {
        val sr = sampleRate.coerceIn(8000, 96000)
        val from = fromSample.coerceIn(0, samples.size)
        val to = toSample.coerceIn(from, samples.size)
        val length = to - from
        if (length < 2048) return null

        val size = if (length >= WINDOW) WINDOW else Integer.highestOneBit(length)
        if (size < 2048) return null
        val half = size / 2
        val fft = Fft(half)
        val buffer = FloatArray(size)
        val spectrum = ComplexArray(half + 1)
        val windows = minOf(8, maxOf(1, length / size))
        val summed = DoubleArray(half + 1)
        var used = 0
        for (w in 0 until windows) {
            val span = length - size
            val start = from + if (windows == 1 || span <= 0) 0 else (w.toLong() * span / (windows - 1).toLong()).toInt()
            for (i in 0 until size) {
                val sample = samples[start + i].toFloat()
                val window = (0.5 - 0.5 * kotlin.math.cos(2.0 * kotlin.math.PI * i / (size - 1))).toFloat()
                buffer[i] = sample * window
            }
            fft.realForward(buffer, spectrum)
            for (k in 0..half) {
                val re = spectrum.re[k].toDouble()
                val im = spectrum.im[k].toDouble()
                summed[k] += sqrt(re * re + im * im)
            }
            used++
        }
        if (used == 0) return null
        for (k in summed.indices) summed[k] /= used.toDouble()

        val binHz = sr.toDouble() / size.toDouble()
        val maxBin = minOf(half - 2, (maxHz / binHz).toInt())
        if (maxBin < 6) return null

        var bestBin = -1
        var bestScore = 0.0
        for (k in 3 until maxBin) {
            val level = summed[k]
            if (level <= summed[k - 1] || level < summed[k + 1]) continue
            val neighbours = ArrayList<Double>(2 * NEIGHBOURHOOD)
            for (j in maxOf(0, k - NEIGHBOURHOOD)..minOf(maxBin, k + NEIGHBOURHOOD)) {
                if (abs(j - k) <= 2) continue
                neighbours.add(summed[j])
            }
            if (neighbours.isEmpty()) continue
            val median = medianOf(neighbours)
            if (median <= 0.0) continue
            val score = level / median
            if (score > bestScore) {
                bestScore = score
                bestBin = k
            }
        }
        if (bestBin < 0 || bestScore < MIN_PROMINENCE) return null

        val y0 = summed[bestBin - 1]
        val y1 = summed[bestBin]
        val y2 = summed[bestBin + 1]
        val denominator = y0 - 2.0 * y1 + y2
        val offset = if (abs(denominator) > 1e-9) {
            (0.5 * (y0 - y2) / denominator).coerceIn(-0.5, 0.5)
        } else 0.0
        val frequency = (bestBin + offset) * binHz
        val levelDb = 20.0 * log10((y1.coerceAtLeast(1e-9)) / (size.toDouble() * 0.5) / 32768.0)
        val prominenceDb = 20.0 * log10(bestScore)
        return Tone(frequency, levelDb, prominenceDb)
    }

    /** Says a frequency the way a person would: "about 2.4 kilohertz", "about 240 hertz". */
    fun describe(tone: Tone): String {
        val hz = tone.frequencyHz
        if (hz >= 1000.0) {
            val k = Math.round(hz / 100.0).toDouble() / 10.0
            return "about " + trimmed(k) + " kilohertz"
        }
        val rounded = Math.round(hz / 10.0) * 10L
        return "about " + rounded + " hertz"
    }

    /** The full sentence a screen reader gets when a tone is found. */
    fun sentence(tone: Tone): String =
        "There is a ringing tone " + describe(tone) + ", standing " +
            Math.round(tone.prominenceDb) + " decibels above the sound around it."

    private fun trimmed(value: Double): String {
        val whole = value.toLong()
        val tenth = Math.round((value - whole) * 10.0)
        return if (tenth == 0L) whole.toString() else whole.toString() + "." + tenth
    }

    private fun medianOf(values: List<Double>): Double {
        val sorted = values.sorted()
        val middle = sorted.size / 2
        return if (sorted.size % 2 == 0) {
            (sorted[middle - 1] + sorted[middle]) / 2.0
        } else {
            sorted[middle]
        }
    }

    /**
     * The same search across a long recording: it reads a few windows spread through the work file
     * and looks at them together, so an hour costs eight small reads instead of a whole file in
     * memory.
     */
    fun findIn(recording: LongRecording, maxHz: Double = 12000.0): Tone? {
        val total = recording.sampleCount
        if (total < 2048L) return null
        val ch = recording.channels.coerceIn(1, 2)
        val size = WINDOW
        val windows = minOf(8, maxOf(1, (total / size).toInt()))
        val gathered = ShortArray(size * windows)
        var filled = 0
        val scratch = ShortArray(size * ch)
        for (w in 0 until windows) {
            val start = if (windows == 1) 0L else (w.toLong() * (total - size) / (windows - 1).toLong())
            val got = recording.read(start, scratch, size)
            if (got <= 0) continue
            if (ch == 1) {
                for (i in 0 until got) gathered[filled + i] = scratch[i]
            } else {
                for (i in 0 until got) {
                    gathered[filled + i] = ((scratch[i * 2].toInt() + scratch[i * 2 + 1].toInt()) / 2).toShort()
                }
            }
            filled += got
        }
        if (filled < 2048) return null
        return find(gathered, recording.sampleRate, 0, filled, maxHz)
    }
}
