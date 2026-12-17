package com.example.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt

/**
 * Waveform-similarity overlap-add time stretching.
 *
 * Changing speed by plain resampling changes pitch with it. WSOLA moves the analysis position
 * in small jumps and picks, for each output block, the input block that best continues the
 * waveform already written, so the duration changes and the pitch does not.
 *
 * One routine serves both features: Time Stretch calls it with the rate, and the pitch shifter
 * resamples first and then calls it with the inverse rate to put the length back.
 */
object WsolaStretch {

    private const val WINDOW = 2048
    private const val TOLERANCE_MS = 12.0

    /**
     * @param input mono samples
     * @param rate output length divided by input length: 0.75 is longer and slower, 1.25 shorter
     */
    fun stretch(input: ShortArray, rate: Float, sampleRate: Int = 44100): ShortArray {
        if (input.isEmpty() || rate <= 0f || abs(rate - 1f) < 0.001f) return input
        val n = input.size
        val outLen = (n / rate).roundToInt().coerceAtLeast(WINDOW)
        val out = FloatArray(outLen)
        val norm = FloatArray(outLen)

        val window = FloatArray(WINDOW) { i -> (0.5 - 0.5 * cos(2.0 * PI * i / (WINDOW - 1))).toFloat() }
        val hopOut = WINDOW / 2
        val hopIn = (hopOut * rate).roundToInt().coerceAtLeast(1)
        val tolerance = ((TOLERANCE_MS / 1000.0) * sampleRate).toInt().coerceIn(8, hopIn)

        var outPos = 0
        var nominal = 0
        var previousEnd = -1

        while (outPos < outLen) {
            var bestStart = nominal
            if (previousEnd >= 0) {
                // choose the input block near the nominal position whose first half best
                // matches the tail of the block already written
                var bestScore = Double.NEGATIVE_INFINITY
                val lo = (nominal - tolerance).coerceAtLeast(0)
                val hi = (nominal + tolerance).coerceAtMost((n - WINDOW).coerceAtLeast(0))
                var s = lo
                while (s <= hi) {
                    var score = 0.0
                    var i = 0
                    while (i < hopOut) {
                        val a = input[(previousEnd + i).coerceIn(0, n - 1)].toDouble()
                        val b = input[(s + i).coerceIn(0, n - 1)].toDouble()
                        score += a * b
                        i += 4
                    }
                    if (score > bestScore) {
                        bestScore = score
                        bestStart = s
                    }
                    s += 1
                }
            }
            var i = 0
            while (i < WINDOW && outPos + i < outLen) {
                val src = bestStart + i
                val v = if (src < n) input[src].toFloat() else 0f
                out[outPos + i] += v * window[i]
                norm[outPos + i] += window[i]
                i++
            }
            previousEnd = bestStart + hopOut
            nominal += hopIn
            outPos += hopOut
        }

        val result = ShortArray(outLen)
        for (i in 0 until outLen) {
            val w = norm[i]
            val v = if (w > 1e-4f) out[i] / w else 0f
            result[i] = v.roundToInt().coerceIn(-32767, 32767).toShort()
        }
        return result
    }

    /** Resample by [factor] with linear interpolation, used by the pitch shifter. */
    fun resample(input: ShortArray, factor: Float): ShortArray {
        if (input.isEmpty() || factor <= 0f || abs(factor - 1f) < 1e-4f) return input
        val outLen = (input.size / factor).roundToInt().coerceAtLeast(1)
        val out = ShortArray(outLen)
        for (i in 0 until outLen) {
            val pos = i * factor
            val i0 = pos.toInt().coerceIn(0, input.size - 1)
            val i1 = (i0 + 1).coerceIn(0, input.size - 1)
            val frac = pos - i0
            out[i] = (input[i0] * (1.0 - frac) + input[i1] * frac)
                .roundToInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    /**
     * Pitch shift that keeps the length: resample to move the pitch, then stretch back.
     * @param semitones positive raises the pitch
     */
    fun pitchShift(input: ShortArray, semitones: Float, sampleRate: Int = 44100): ShortArray {
        if (input.isEmpty() || abs(semitones) < 0.01f) return input
        val factor = Math.pow(2.0, semitones / 12.0).toFloat()
        val pitched = resample(input, factor)
        val restored = stretch(pitched, 1f / factor, sampleRate)
        if (restored.size == input.size) return restored
        val out = ShortArray(input.size)
        System.arraycopy(restored, 0, out, 0, minOf(restored.size, input.size))
        return out
    }
}
