package com.example.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Noise reduction that learns the room from the start of the recording.
 *
 * The first second or so of a lecture recording is usually the room and the fan with nobody
 * talking. That stretch becomes the noise profile, and every later frame has the profile
 * subtracted from it bin by bin, with a floor so nothing goes hollow, a three bin smoothing across
 * frequency and a fast close, slow open smoothing across time. Both of those are what stop the
 * "watery" sound that a plain subtraction leaves.
 *
 * A final spectral match measures the voice frames before and after the subtraction and puts back
 * a little of what the subtraction took, band by band, so the voice keeps its body. The match is
 * capped, so it can never make the noise louder than it found it.
 *
 * Everything runs in three passes over the audio and holds only a few thousand numbers, so the
 * cost does not grow with the length of the recording.
 */
object ProfileNoiseCleaner {

    const val SAMPLE_RATE = 48000
    private const val FFT_SIZE = 1920
    private const val HOP = 384
    private const val BINS = FFT_SIZE / 2 + 1

    private const val LEAD_SECONDS = 1.0
    private const val MARGIN_FRAMES = 6
    private const val MIN_PROFILE_FRAMES = 60
    private const val VOICE_PERCENTILE = 0.70
    private const val BAND_COUNT = 24
    private const val BAND_LOW_HZ = 100.0
    private const val BAND_RATIO = 160.0
    private const val MATCH_MIN_DB = -3.0
    private const val MATCH_MAX_DB = 12.0
    private const val PEAK_TARGET = 0.891251  // -1 dBFS

    /** Symmetric Hann, as the reference implementation uses. */
    private val window = FloatArray(FFT_SIZE) { i ->
        (0.5 - 0.5 * cos(2.0 * PI * i / (FFT_SIZE - 1))).toFloat()
    }

    /** The overlap-add sum for this window and hop, computed once so the join is exact. */
    private val normalisation = FloatArray(HOP).also { table ->
        for (j in 0 until HOP) {
            var sum = 0.0
            var k = j
            while (k < FFT_SIZE) {
                sum += window[k].toDouble() * window[k].toDouble()
                k += HOP
            }
            table[j] = if (sum < 1e-6) 1f else sum.toFloat()
        }
    }

    data class Cleaned(val pcm: ShortArray, val detail: String, val mode: String)

    /**
     * Cleans [input]. [strengthPercent] is the slider: 0 is gentle, 100 is strong, and the
     * subtraction amount follows 16^(v/100), so 75 percent is exactly 8.
     */
    fun process(
        input: ShortArray,
        sampleRate: Int,
        strengthPercent: Float,
        onProgress: ((Int) -> Unit)? = null
    ): Cleaned? {
        if (sampleRate != SAMPLE_RATE) return null
        if (input.size < SAMPLE_RATE * 2) return null
        val frames = ((input.size + HOP - 1) / HOP)
        if (frames < MIN_PROFILE_FRAMES + 8) return null

        val subtraction = 16.0.pow((strengthPercent.coerceIn(0f, 100f) / 100.0)).toFloat()
        val fft = Fft(FFT_SIZE / 2)
        val frame = FloatArray(FFT_SIZE)
        val spec = ComplexArray(BINS)

        // Pass one: the energy of every frame, which finds where the talking starts.
        val energy = DoubleArray(frames)
        for (index in 0 until frames) {
            fillWindowed(input, -(FFT_SIZE - HOP) + index * HOP, frame)
            fft.realForward(frame, spec)
            var sum = 0.0
            for (k in 0 until BINS) {
                val re = spec.re[k].toDouble()
                val im = spec.im[k].toDouble()
                sum += re * re + im * im
            }
            energy[index] = sum
            if (index % 512 == 0) onProgress?.invoke((index * 20) / frames)
        }

        val leadFrames = (LEAD_SECONDS * SAMPLE_RATE / HOP).toInt().coerceAtLeast(MIN_PROFILE_FRAMES)
        val base = median(energy, 0, min(leadFrames, frames))
        if (base <= 0.0) return null
        val threshold = base * 10.0.pow(0.8)

        var leadEnd = -1
        var run = 0
        for (index in 0 until frames) {
            if (energy[index] > threshold) {
                run++
                if (run >= 5) {
                    leadEnd = index - 4
                    break
                }
            } else {
                run = 0
            }
        }

        val profileFrames = if (leadEnd >= 0) {
            (leadEnd - MARGIN_FRAMES).coerceIn(MIN_PROFILE_FRAMES, frames)
        } else {
            -1
        }

        val noise = DoubleArray(BINS)
        val mode: String
        if (profileFrames > 0) {
            mode = "the start of the recording"
            val counts = DoubleArray(BINS)
            for (index in 0 until profileFrames) {
                fillWindowed(input, -(FFT_SIZE - HOP) + index * HOP, frame)
                fft.realForward(frame, spec)
                for (k in 0 until BINS) {
                    val re = spec.re[k].toDouble()
                    val im = spec.im[k].toDouble()
                    noise[k] += re * re + im * im
                    counts[k] += 1.0
                }
            }
            for (k in 0 until BINS) noise[k] = if (counts[k] > 0) noise[k] / counts[k] else 0.0
        } else {
            mode = "quiet moments across the recording"
            if (!percentileProfile(input, fft, frame, spec, frames, noise)) return null
        }

        // The floor: almost nothing is removed at 100 Hz, a little more at the top.
        val floor = FloatArray(BINS) { k ->
            val hz = k.toDouble() * SAMPLE_RATE / FFT_SIZE
            val ramp = if (hz <= 100.0) 0.001 else if (hz >= 16000.0) 0.006
            else 0.001 + (0.006 - 0.001) * (hz - 100.0) / (16000.0 - 100.0)
            ramp.toFloat()
        }

        // Pass two: the gains, smoothed across frequency and time, and the band sums the spectral
        // match needs. Nothing is written yet.
        val smoothed = FloatArray(BINS) { 1f }
        val shaped = FloatArray(BINS)
        val rawBand = DoubleArray(BAND_COUNT)
        val cleanBand = DoubleArray(BAND_COUNT)
        val bandFrames = LongArray(BAND_COUNT)
        val voiceThreshold = percentile(energy, frames, VOICE_PERCENTILE)
        val bandOf = IntArray(BINS) { bandIndex(it) }
        val bandGain = FloatArray(BINS)

        for (index in 0 until frames) {
            fillWindowed(input, -(FFT_SIZE - HOP) + index * HOP, frame)
            fft.realForward(frame, spec)
            val isVoice = energy[index] >= voiceThreshold
            for (k in 0 until BINS) {
                val re = spec.re[k].toDouble()
                val im = spec.im[k].toDouble()
                val power = re * re + im * im
                val target = if (power <= 1e-12) {
                    floor[k]
                } else {
                    max(floor[k], (1.0 - subtraction * noise[k] / power).toFloat())
                }
                val previous = smoothed[k]
                smoothed[k] = if (target < previous) 0.5f * target + 0.5f * previous
                else 0.45f * target + 0.55f * previous
            }
            for (k in 0 until BINS) {
                val left = smoothed[if (k > 0) k - 1 else 0]
                val right = smoothed[if (k + 1 < BINS) k + 1 else BINS - 1]
                shaped[k] = 0.25f * left + 0.5f * smoothed[k] + 0.25f * right
            }
            if (isVoice) {
                for (k in 0 until BINS) {
                    val re = spec.re[k].toDouble()
                    val im = spec.im[k].toDouble()
                    val power = re * re + im * im
                    val band = bandOf[k]
                    val gain = shaped[k].toDouble()
                    rawBand[band] += power
                    cleanBand[band] += power * gain * gain
                    bandFrames[band]++
                }
            }
            if (index % 512 == 0) onProgress?.invoke(20 + (index * 40) / frames)
        }

        // The spectral match: how much each band lost, smoothed across three bands and capped.
        val correction = FloatArray(BAND_COUNT) { 1f }
        var anyVoice = false
        for (band in 0 until BAND_COUNT) if (bandFrames[band] > 0) anyVoice = true
        if (anyVoice) {
            val db = DoubleArray(BAND_COUNT)
            for (band in 0 until BAND_COUNT) {
                db[band] = if (bandFrames[band] <= 0L || cleanBand[band] <= 1e-12) {
                    0.0
                } else {
                    10.0 * log10(rawBand[band] / cleanBand[band])
                }
            }
            val averaged = DoubleArray(BAND_COUNT) { band ->
                val from = max(0, band - 1)
                val to = min(BAND_COUNT - 1, band + 1)
                var sum = 0.0
                for (i in from..to) sum += db[i]
                sum / (to - from + 1)
            }
            for (band in 0 until BAND_COUNT) {
                val clamped = averaged[band].coerceIn(MATCH_MIN_DB, MATCH_MAX_DB)
                correction[band] = 10.0.pow(clamped / 20.0).toFloat()
            }
            for (k in 0 until BINS) bandGain[k] = correction[bandOf[k]]
        } else {
            for (k in 0 until BINS) bandGain[k] = 1f
        }

        // Pass three: apply and overlap-add.
        val output = FloatArray(input.size)
        val accumulator = FloatArray(FFT_SIZE)
        val kept = ComplexArray(BINS)
        val rebuilt = FloatArray(FFT_SIZE)
        val temporary = FloatArray(BINS) { 1f }
        for (index in 0 until frames) {
            fillWindowed(input, -(FFT_SIZE - HOP) + index * HOP, frame)
            fft.realForward(frame, spec)
            for (k in 0 until BINS) {
                val re = spec.re[k].toDouble()
                val im = spec.im[k].toDouble()
                val power = re * re + im * im
                val target = if (power <= 1e-12) {
                    floor[k]
                } else {
                    max(floor[k], (1.0 - subtraction * noise[k] / power).toFloat())
                }
                val previous = temporary[k]
                temporary[k] = if (target < previous) 0.5f * target + 0.5f * previous
                else 0.45f * target + 0.55f * previous
            }
            for (k in 0 until BINS) {
                val left = temporary[if (k > 0) k - 1 else 0]
                val right = temporary[if (k + 1 < BINS) k + 1 else BINS - 1]
                val gain = (0.25f * left + 0.5f * temporary[k] + 0.25f * right) * bandGain[k]
                kept.re[k] = spec.re[k] * gain
                kept.im[k] = spec.im[k] * gain
            }
            fft.realInverse(kept, rebuilt)
            val offset = index * HOP
            for (i in 0 until FFT_SIZE) {
                accumulator[i] += rebuilt[i] * window[i]
            }
            for (i in 0 until HOP) {
                val position = offset + i
                if (position < output.size) output[position] = accumulator[i] / normalisation[i]
            }
            for (i in 0 until FFT_SIZE - HOP) accumulator[i] = accumulator[i + HOP]
            for (i in FFT_SIZE - HOP until FFT_SIZE) accumulator[i] = 0f
            if (index % 512 == 0) onProgress?.invoke(60 + (index * 40) / frames)
        }

        // The match can push a peak over full scale, so the whole file is scaled once at the end.
        var peak = 0f
        for (value in output) {
            val magnitude = abs(value)
            if (magnitude > peak) peak = magnitude
        }
        val scale = if (peak > PEAK_TARGET) (PEAK_TARGET / peak).toFloat() else 1f
        val result = ShortArray(input.size)
        for (i in output.indices) {
            val value = (output[i] * scale * 32767f).roundToInt()
            result[i] = value.coerceIn(-32768, 32767).toShort()
        }
        onProgress?.invoke(100)

        val detail = "Learned the noise from " + mode + ". Voice frames kept their body, and the " +
            "peaks were scaled to stay below full scale."
        return Cleaned(result, detail, mode)
    }

    private fun percentileProfile(
        input: ShortArray,
        fft: Fft,
        frame: FloatArray,
        spec: ComplexArray,
        frames: Int,
        noise: DoubleArray
    ): Boolean {
        val blockFrames = (SAMPLE_RATE / HOP).coerceAtLeast(8)
        val blocks = (frames + blockFrames - 1) / blockFrames
        if (blocks <= 0) return false
        val perBlock = Array(blocks) { DoubleArray(BINS) }
        for (block in 0 until blocks) {
            val from = block * blockFrames
            val to = min(frames, from + blockFrames)
            if (to <= from) continue
            for (index in from until to) {
                fillWindowed(input, -(FFT_SIZE - HOP) + index * HOP, frame)
                fft.realForward(frame, spec)
                for (k in 0 until BINS) {
                    val re = spec.re[k].toDouble()
                    val im = spec.im[k].toDouble()
                    perBlock[block][k] += re * re + im * im
                }
            }
            for (k in 0 until BINS) perBlock[block][k] /= (to - from).toDouble()
        }
        val column = DoubleArray(blocks)
        for (k in 0 until BINS) {
            for (block in 0 until blocks) column[block] = perBlock[block][k]
            noise[k] = percentile(column, blocks, 0.05)
        }
        // A median across five neighbouring frequencies, so one noisy bin cannot set the floor.
        val smoothed = DoubleArray(BINS)
        for (k in 0 until BINS) {
            val from = max(0, k - 2)
            val to = min(BINS - 1, k + 2)
            val values = DoubleArray(to - from + 1) { noise[from + it] }
            values.sort()
            smoothed[k] = values[values.size / 2]
        }
        System.arraycopy(smoothed, 0, noise, 0, BINS)
        return true
    }

    private fun fillWindowed(source: ShortArray, start: Int, out: FloatArray) {
        for (i in 0 until FFT_SIZE) {
            val index = start + i
            out[i] = if (index in source.indices) source[index] * window[i] else 0f
        }
    }

    private fun bandIndex(bin: Int): Int {
        val hz = bin.toDouble() * SAMPLE_RATE / FFT_SIZE
        if (hz <= BAND_LOW_HZ) return 0
        val position = log10(hz / BAND_LOW_HZ) / log10(BAND_RATIO) * BAND_COUNT
        return position.toInt().coerceIn(0, BAND_COUNT - 1)
    }

    private fun median(values: DoubleArray, from: Int, to: Int): Double {
        if (to <= from) return 0.0
        val copy = DoubleArray(to - from) { values[from + it] }
        copy.sort()
        return copy[copy.size / 2]
    }

    private fun percentile(values: DoubleArray, count: Int, fraction: Double): Double {
        if (count <= 0) return 0.0
        val copy = DoubleArray(count) { values[it] }
        copy.sort()
        val index = (fraction * (count - 1)).roundToInt().coerceIn(0, count - 1)
        return copy[index]
    }

    /** The subtraction amount for a slider position, so the spoken value and the maths agree. */
    fun subtractionFor(strengthPercent: Float): Float =
        16.0.pow((strengthPercent.coerceIn(0f, 100f) / 100.0)).toFloat()
}
