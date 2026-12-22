package com.example.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * The front end and the back end of the AI Noise Reduction model, ported line for line from the
 * reference implementation the model was validated against.
 *
 * The model does not take audio: it takes 180 numbers per frame (60 Kaldi log-mel bins plus their
 * first and second deltas) and returns a real mask of 961 numbers per frame, one per STFT bin.
 * This object builds the features, and applies the mask back to the spectrum.
 *
 * Pure Kotlin with no Android types, so every step can be tested on the JVM against the reference
 * test vector.
 *
 * The details that matter, and that throw no error when they are wrong: the Hamming window is
 * SYMMETRIC (divisor n-1) and is used for the features and for the STFT and its inverse; inside a
 * frame the order is DC removal, then pre-emphasis 0.97 with the first sample repeated, then the
 * window, then a 2048 point FFT; the frame count is snip_edges, 1 + (N - 1920) / 384; and a clip
 * shorter than one window comes back as silence rather than being padded.
 */
object AiNoiseDsp {

    const val SAMPLE_RATE = 48000
    const val WINDOW = 1920
    const val HOP = 384
    const val MEL_BINS = 60
    const val FEATURE_COLUMNS = 180
    const val BINS = WINDOW / 2 + 1
    const val MAX_WAV = 32768.0

    private const val PADDED_WINDOW = 2048
    private const val PADDED_BINS = PADDED_WINDOW / 2 + 1
    private const val LOW_FREQ = 20.0
    private const val PREEMPH = 0.97
    private const val DELTA_WIDTH = 5
    private const val EPS32 = 1.1920928955078125e-07
    private const val ENV_FLOOR = 1e-11

    /** torch.hamming_window(n, periodic = false), divisor n - 1. One array, used everywhere. */
    private val hamming: DoubleArray = DoubleArray(WINDOW) { k ->
        0.54 - 0.46 * cos(2.0 * PI * k / (WINDOW - 1).toDouble())
    }

    private val melBanks: Array<DoubleArray> = buildMelBanks()
    private val windowSquares: DoubleArray = DoubleArray(WINDOW) { hamming[it] * hamming[it] }

    fun frameCount(samples: Int): Int =
        if (samples < WINDOW) 0 else 1 + (samples - WINDOW) / HOP

    /** True when there is enough audio for the model to say anything about it. */
    fun canProcess(samples: Int): Boolean = samples >= WINDOW

    /**
     * The model's input: [frames][180], already on the int16 scale, which the caller has to apply
     * by multiplying the samples by 32768 before calling this.
     */
    fun features(scaled: DoubleArray): Array<DoubleArray> {
        val frames = frameCount(scaled.size)
        if (frames <= 0) return emptyArray()
        val fft = RadixFft(PADDED_WINDOW)
        val re = DoubleArray(PADDED_WINDOW)
        val im = DoubleArray(PADDED_WINDOW)
        val power = DoubleArray(PADDED_BINS)
        val frame = DoubleArray(WINDOW)
        val mels = Array(frames) { DoubleArray(MEL_BINS) }
        for (f in 0 until frames) {
            val start = f * HOP
            var mean = 0.0
            for (i in 0 until WINDOW) mean += scaled[start + i]
            mean /= WINDOW.toDouble()
            for (i in 0 until WINDOW) frame[i] = scaled[start + i] - mean
            var previous = frame[0]
            for (i in 0 until WINDOW) {
                val current = frame[i]
                frame[i] = current - PREEMPH * previous
                previous = current
            }
            for (i in 0 until WINDOW) {
                re[i] = frame[i] * hamming[i]
                im[i] = 0.0
            }
            for (i in WINDOW until PADDED_WINDOW) {
                re[i] = 0.0
                im[i] = 0.0
            }
            fft.forward(re, im)
            for (k in 0 until PADDED_BINS) power[k] = re[k] * re[k] + im[k] * im[k]
            for (b in 0 until MEL_BINS) {
                val bank = melBanks[b]
                var sum = 0.0
                for (k in 0 until PADDED_BINS) sum += power[k] * bank[k]
                mels[f][b] = ln(max(sum, EPS32))
            }
        }
        val first = deltas(mels)
        val second = deltas(first)
        return Array(frames) { f ->
            DoubleArray(FEATURE_COLUMNS).also { row ->
                System.arraycopy(mels[f], 0, row, 0, MEL_BINS)
                System.arraycopy(first[f], 0, row, MEL_BINS, MEL_BINS)
                System.arraycopy(second[f], 0, row, MEL_BINS * 2, MEL_BINS)
            }
        }
    }

    /**
     * Applies the model's mask to the spectrum and comes back with audio of exactly the input
     * length. The mask is real: it scales each bin's magnitude and leaves the phase alone, which
     * here means the same number multiplies the real and the imaginary part.
     */
    fun applyMask(scaled: DoubleArray, mask: Array<DoubleArray>): DoubleArray {
        if (!canProcess(scaled.size)) return DoubleArray(scaled.size)
        val frames = min(frameCount(scaled.size), mask.size)
        if (frames <= 0) return DoubleArray(scaled.size)
        val fft = RadixFft(WINDOW)
        val re = DoubleArray(WINDOW)
        val im = DoubleArray(WINDOW)
        val outLength = WINDOW + HOP * (frames - 1)
        val overlap = DoubleArray(outLength)
        val envelope = DoubleArray(outLength)
        for (f in 0 until frames) {
            val start = f * HOP
            for (i in 0 until WINDOW) {
                re[i] = scaled[start + i] * hamming[i]
                im[i] = 0.0
            }
            fft.forward(re, im)
            val gains = mask[f]
            for (b in 0 until min(BINS, gains.size)) {
                val g = gains[b]
                re[b] *= g
                im[b] *= g
            }
            for (b in 1 until BINS - 1) {
                re[WINDOW - b] = re[b]
                im[WINDOW - b] = -im[b]
            }
            fft.inverse(re, im)
            for (i in 0 until WINDOW) {
                val value = re[i] / WINDOW.toDouble() * hamming[i]
                overlap[start + i] += value
                envelope[start + i] += windowSquares[i]
            }
        }
        val out = DoubleArray(scaled.size)
        val limit = min(scaled.size, outLength)
        for (i in 0 until limit) {
            out[i] = if (envelope[i] > ENV_FLOOR) overlap[i] / envelope[i] else 0.0
        }
        return out
    }

    private fun deltas(features: Array<DoubleArray>): Array<DoubleArray> {
        val frames = features.size
        if (frames == 0) return features
        val channels = features[0].size
        val half = (DELTA_WIDTH - 1) / 2
        var denominator = 0.0
        for (i in 1..half) denominator += 2.0 * i * i
        val out = Array(frames) { DoubleArray(channels) }
        for (f in 0 until frames) {
            for (c in 0 until channels) {
                var sum = 0.0
                for (i in 1..half) {
                    val ahead = features[min(frames - 1, f + i)][c]
                    val behind = features[max(0, f - i)][c]
                    sum += i * (ahead - behind)
                }
                out[f][c] = sum / denominator
            }
        }
        return out
    }

    private fun melOf(freq: Double): Double = 1127.0 * ln(1.0 + freq / 700.0)

    private fun buildMelBanks(): Array<DoubleArray> {
        val banks = Array(MEL_BINS) { DoubleArray(PADDED_BINS) }
        val nyquist = 0.5 * SAMPLE_RATE
        val fftBinWidth = SAMPLE_RATE.toDouble() / PADDED_WINDOW.toDouble()
        val melLow = melOf(LOW_FREQ)
        val melHigh = melOf(nyquist)
        val delta = (melHigh - melLow) / (MEL_BINS + 1).toDouble()
        for (b in 0 until MEL_BINS) {
            val left = melLow + b * delta
            val centre = melLow + (b + 1) * delta
            val right = melLow + (b + 2) * delta
            for (k in 0 until PADDED_WINDOW / 2) {
                val mel = melOf(fftBinWidth * k)
                val up = (mel - left) / (centre - left)
                val down = (right - mel) / (right - centre)
                banks[b][k] = max(0.0, min(up, down))
            }
            banks[b][PADDED_BINS - 1] = 0.0
        }
        return banks
    }

    /**
     * A mixed-radix complex FFT in double precision, with the twiddle tables built once per size.
     * 2048 is all twos, 1920 is 2^7 times 3 times 5, and both go through the same path.
     */
    private class RadixFft(private val n: Int) {

        private val tables = HashMap<Int, DoubleArray>()

        fun forward(re: DoubleArray, im: DoubleArray) = transform(re, im, -1.0)

        fun inverse(re: DoubleArray, im: DoubleArray) = transform(re, im, 1.0)

        private fun smallestFactor(size: Int): Int {
            var p = 2
            while (p.toLong() * p <= size) {
                if (size % p == 0) return p
                p++
            }
            return size
        }

        private fun transform(r: DoubleArray, i: DoubleArray, sign: Double) {
            val size = r.size
            if (size <= 1) return
            val p = smallestFactor(size)
            if (p == size) {
                direct(r, i, sign)
                return
            }
            val m = size / p
            val subR = Array(p) { DoubleArray(m) }
            val subI = Array(p) { DoubleArray(m) }
            for (q in 0 until p) {
                for (j in 0 until m) {
                    subR[q][j] = r[q + p * j]
                    subI[q][j] = i[q + p * j]
                }
            }
            for (q in 0 until p) transform(subR[q], subI[q], sign)
            val table = tableFor(size, p, sign)
            val outR = DoubleArray(size)
            val outI = DoubleArray(size)
            for (k in 0 until size) {
                var sr = 0.0
                var si = 0.0
                for (q in 0 until p) {
                    val base = (k * p + q) * 2
                    val c = table[base]
                    val s = table[base + 1]
                    val xr = subR[q][k % m]
                    val xi = subI[q][k % m]
                    sr += xr * c - xi * s
                    si += xr * s + xi * c
                }
                outR[k] = sr
                outI[k] = si
            }
            System.arraycopy(outR, 0, r, 0, size)
            System.arraycopy(outI, 0, i, 0, size)
        }

        private fun direct(r: DoubleArray, i: DoubleArray, sign: Double) {
            val size = r.size
            val rr = r.copyOf()
            val ii = i.copyOf()
            for (k in 0 until size) {
                var sr = 0.0
                var si = 0.0
                for (m in 0 until size) {
                    val angle = sign * 2.0 * PI * ((k.toLong() * m) % size) / size
                    val c = cos(angle)
                    val s = sin(angle)
                    sr += rr[m] * c - ii[m] * s
                    si += rr[m] * s + ii[m] * c
                }
                r[k] = sr
                i[k] = si
            }
        }

        private fun tableFor(size: Int, p: Int, sign: Double): DoubleArray {
            val key = size * 31 + p + if (sign > 0) 1 else 0
            tables[key]?.let { return it }
            val table = DoubleArray(size * p * 2)
            for (k in 0 until size) {
                for (q in 0 until p) {
                    val angle = sign * 2.0 * PI * ((k.toLong() * q) % size) / size
                    table[(k * p + q) * 2] = cos(angle)
                    table[(k * p + q) * 2 + 1] = sin(angle)
                }
            }
            tables[key] = table
            return table
        }
    }
}
