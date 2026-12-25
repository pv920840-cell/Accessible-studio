package com.example.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Speech noise reduction that learns the noise from the quiet lead-in and puts back the fullness
 * the subtraction takes away.
 *
 * The old path guessed the floor from a decaying minimum across the whole file and then subtracted
 * it, which left the voice thin and the surviving bins audible as a watery flutter. This one does
 * three things differently. It measures the noise on the lead-in, where there is only noise. It
 * smooths the gain across three neighbouring bins as well as across time, which is what removes the
 * flutter. And it measures how much level the subtraction took out of the voice, band by band, then
 * puts a capped share of it back, which is what restores the body of the voice.
 *
 * Every frame is analysed and thrown away, so memory does not grow with the length of the file.
 * Nothing here needs a model or a network.
 */
object ProfiledNoiseReduction {

    private const val FRAME = 1920
    private const val HOP = 384
    private const val BINS = FRAME / 2 + 1
    private const val BAND_COUNT = 24
    private const val LEAD_DB = 8.0
    private const val FLOOR_LOW_HZ = 100.0
    private const val FLOOR_HIGH_HZ = 16000.0
    private const val FLOOR_LOW = 0.001f
    private const val FLOOR_HIGH = 0.006f
    private const val MATCH_MIN_DB = -3.0
    private const val MATCH_MAX_DB = 12.0

    /** How hard the subtraction pulls, from the one slider: 0 gentle, 1 strong. */
    fun overSubtraction(strength: Float): Float = 16.0.pow(strength.coerceIn(0f, 1f).toDouble()).toFloat()

    private fun floorAt(bin: Int, sampleRate: Int): Float {
        val hz = bin.toDouble() * sampleRate.toDouble() / FRAME.toDouble()
        if (hz <= FLOOR_LOW_HZ) return FLOOR_LOW
        if (hz >= FLOOR_HIGH_HZ) return FLOOR_HIGH
        val t = ((hz - FLOOR_LOW_HZ) / (FLOOR_HIGH_HZ - FLOOR_LOW_HZ)).toFloat()
        return FLOOR_LOW + (FLOOR_HIGH - FLOOR_LOW) * t
    }

    private fun frameEnergy(
        input: ShortArray,
        start: Int,
        window: FloatArray,
        fft: Fft,
        spectrum: ComplexArray,
        frame: FloatArray
    ): Double {
        val count = min(FRAME, input.size - start)
        for (i in 0 until count) frame[i] = input[start + i].toFloat() * window[i]
        for (i in count until FRAME) frame[i] = 0f
        fft.realForward(frame, spectrum)
        var energy = 0.0
        for (k in 0 until BINS) {
            val re = spectrum.re[k].toDouble()
            val im = spectrum.im[k].toDouble()
            energy += re * re + im * im
        }
        return energy
    }

    /**
     * One pass over the whole array, returning the processed audio and a plain sentence about what
     * it did, or the old path's result when there is no quiet lead-in to learn from.
     */
    fun process(
        input: ShortArray,
        sampleRate: Int = 44100,
        strength: Float = 0.6f,
        onProgress: ((Int) -> Unit)? = null
    ): ModelFreeRepairs.Result {
        val sr = sampleRate.coerceIn(8000, 96000)
        if (input.size < sr * 2) {
            return ModelFreeRepairs.speechNoiseReduction(input, sr, strength, onProgress)
        }
        val fft = Fft(FRAME / 2)
        val spectrum = ComplexArray(BINS)
        val frame = FloatArray(FRAME)
        val window = FloatArray(FRAME) { (0.5 - 0.5 * cos(2.0 * PI * it / (FRAME - 1))).toFloat() }
        val frameCount = (input.size - FRAME) / HOP + 1
        if (frameCount < 8) return ModelFreeRepairs.speechNoiseReduction(input, sr, strength, onProgress)

        // Pass one: how loud each 8 millisecond frame is, so the lead-in can be found.
        val energy = DoubleArray(frameCount)
        var f = 0
        while (f < frameCount) {
            energy[f] = frameEnergy(input, f * HOP, window, fft, spectrum, frame)
            f++
        }
        onProgress?.invoke(10)

        val leadFrames = max(1, sr / HOP)
        val baseSlice = DoubleArray(min(leadFrames, frameCount)) { energy[it] }
        baseSlice.sort()
        val base = baseSlice[baseSlice.size / 2].coerceAtLeast(1e-12)
        val threshold = base * 10.0.pow(LEAD_DB / 10.0)
        var leadEnd = -1
        var run = 0
        for (i in 0 until frameCount) {
            if (energy[i] > threshold) {
                run++
                if (run >= 5) {
                    leadEnd = i - 4
                    break
                }
            } else {
                run = 0
            }
        }
        if (leadEnd < 0) {
            // No quiet lead-in: the old path is the honest fallback.
            return ModelFreeRepairs.speechNoiseReduction(input, sr, strength, onProgress)
        }
        val profileEnd = min(leadEnd - 6, frameCount - 1)
        if (profileEnd < 60) {
            return ModelFreeRepairs.speechNoiseReduction(input, sr, strength, onProgress)
        }

        // Pass two: the noise itself, averaged over the lead-in.
        val noise = DoubleArray(BINS)
        f = 0
        while (f <= profileEnd) {
            frameEnergy(input, f * HOP, window, fft, spectrum, frame)
            for (k in 0 until BINS) {
                val re = spectrum.re[k].toDouble()
                val im = spectrum.im[k].toDouble()
                noise[k] += re * re + im * im
            }
            f++
        }
        for (k in 0 until BINS) noise[k] = (noise[k] / (profileEnd + 1)).coerceAtLeast(1e-12)
        onProgress?.invoke(25)

        val os = overSubtraction(strength)
        val floors = FloatArray(BINS) { floorAt(it, sr) }
        val edges = bandEdges(sr)

        // Pass three: the gain, its smoothing, and how much level it takes from the voice.
        val voiceLimit = percentile(energy, 0.70)
        val rawBand = DoubleArray(BAND_COUNT)
        val cleanBand = DoubleArray(BAND_COUNT)
        var voiceFrames = 0
        val gainState = FloatArray(BINS) { 1f }
        f = 0
        while (f < frameCount) {
            frameEnergy(input, f * HOP, window, fft, spectrum, frame)
            val gains = smoothedGains(spectrum, noise, floors, os, gainState)
            if (energy[f] >= voiceLimit) {
                voiceFrames++
                for (b in 0 until BAND_COUNT) {
                    var raw = 0.0
                    var clean = 0.0
                    for (k in edges[b] until edges[b + 1]) {
                        val re = spectrum.re[k].toDouble()
                        val im = spectrum.im[k].toDouble()
                        val power = re * re + im * im
                        raw += power
                        val g = gains[k].toDouble()
                        clean += power * g * g
                    }
                    rawBand[b] += raw
                    cleanBand[b] += clean
                }
            }
            f++
            if (f % 400 == 0) onProgress?.invoke(25 + (f * 25) / frameCount)
        }
        val correctionDb = DoubleArray(BAND_COUNT) { b ->
            if (voiceFrames == 0 || rawBand[b] <= 0.0 || cleanBand[b] <= 0.0) 0.0
            else 10.0 * log10(rawBand[b] / cleanBand[b])
        }
        val smoothCorrection = DoubleArray(BAND_COUNT) { b ->
            var sum = 0.0
            var count = 0
            for (i in max(0, b - 1)..min(BAND_COUNT - 1, b + 1)) {
                sum += correctionDb[i]
                count++
            }
            (sum / count).coerceIn(MATCH_MIN_DB, MATCH_MAX_DB)
        }
        onProgress?.invoke(55)

        // Pass four: apply the gain and the correction, overlap-add, and keep the sample count.
        val out = FloatArray(input.size)
        val envelope = FloatArray(input.size)
        val gains = FloatArray(BINS)
        java.util.Arrays.fill(gainState, 1f)
        f = 0
        while (f < frameCount) {
            frameEnergy(input, f * HOP, window, fft, spectrum, frame)
            smoothedGains(spectrum, noise, floors, os, gainState).copyInto(gains)
            for (k in 0 until BINS) {
                var band = BAND_COUNT - 1
                for (b in 0 until BAND_COUNT) {
                    if (k < edges[b + 1]) {
                        band = b
                        break
                    }
                }
                val boost = 10.0.pow(smoothCorrection[band] / 20.0).toFloat()
                val g = gains[k] * boost
                spectrum.re[k] = spectrum.re[k] * g
                spectrum.im[k] = spectrum.im[k] * g
            }
            fft.realInverse(spectrum, frame)
            val at = f * HOP
            for (i in 0 until FRAME) {
                val index = at + i
                if (index >= input.size) break
                out[index] += frame[i] * window[i]
                envelope[index] += window[i] * window[i]
            }
            f++
            if (f % 400 == 0) onProgress?.invoke(55 + (f * 40) / frameCount)
        }

        var peak = 0f
        for (i in out.indices) {
            val e = envelope[i]
            if (e > 1e-6f) out[i] /= e
            val magnitude = kotlin.math.abs(out[i])
            if (magnitude > peak) peak = magnitude
        }
        val ceiling = 32767.0 * 10.0.pow(-1.0 / 20.0)
        val scale = if (peak > ceiling) (ceiling / peak).toFloat() else 1f
        val result = ShortArray(input.size)
        for (i in out.indices) {
            result[i] = (out[i] * scale).roundToInt().coerceIn(-32767, 32767).toShort()
        }
        onProgress?.invoke(100)
        val detail = "Noise learned from the first " +
            ("%.1f".format((profileEnd + 1).toDouble() * HOP / sr)) +
            " seconds, gain smoothed across three bins, voice fullness restored by up to " +
            ("%.1f".format(MATCH_MAX_DB)) + " decibels."
        return ModelFreeRepairs.Result(result, profileEnd + 1, 0L, detail)
    }

    /** The gain for one frame, smoothed across three bins and then across time. */
    private fun smoothedGains(
        spectrum: ComplexArray,
        noise: DoubleArray,
        floors: FloatArray,
        os: Float,
        state: FloatArray
    ): FloatArray {
        val raw = FloatArray(BINS)
        for (k in 0 until BINS) {
            val re = spectrum.re[k].toDouble()
            val im = spectrum.im[k].toDouble()
            val power = re * re + im * im
            val ratio = (os.toDouble() * noise[k] / power.coerceAtLeast(1e-12)).toFloat()
            raw[k] = (1f - ratio).coerceIn(floors[k], 1f)
        }
        val out = FloatArray(BINS)
        for (k in 0 until BINS) {
            val left = raw[if (k == 0) 0 else k - 1]
            val right = raw[if (k == BINS - 1) BINS - 1 else k + 1]
            val across = 0.25f * left + 0.5f * raw[k] + 0.25f * right
            val previous = state[k]
            val next = if (across < previous) 0.5f * across + 0.5f * previous
            else 0.45f * across + 0.55f * previous
            state[k] = next
            out[k] = next
        }
        return out
    }

    private fun bandEdges(sampleRate: Int): IntArray {
        val edges = IntArray(BAND_COUNT + 1)
        val nyquist = sampleRate.toDouble() / 2.0
        for (i in 0..BAND_COUNT) {
            val hz = 100.0 * 160.0.pow(i.toDouble() / BAND_COUNT)
            val bin = (hz / nyquist * (BINS - 1)).roundToInt()
            edges[i] = bin.coerceIn(0, BINS - 1)
        }
        for (i in 1..BAND_COUNT) {
            if (edges[i] <= edges[i - 1]) edges[i] = min(BINS - 1, edges[i - 1] + 1)
        }
        return edges
    }

    private fun percentile(values: DoubleArray, fraction: Double): Double {
        if (values.isEmpty()) return 0.0
        val copy = values.copyOf()
        copy.sort()
        val index = ((copy.size - 1) * fraction).roundToInt().coerceIn(0, copy.size - 1)
        return copy[index]
    }

    /** A spoken sentence for the card, from a finished result. */
    fun describe(result: ModelFreeRepairs.Result): String =
        if (result.detail.isBlank()) "Noise reduction finished." else result.detail
}
