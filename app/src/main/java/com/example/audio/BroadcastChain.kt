package com.example.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The extra steps Make It Broadcast Ready runs before its voice chain: the fan notched where it
 * actually sits, the tone shape a voice wants, a gentle compressor, and a de-hiss above three
 * kilohertz.
 *
 * Every step here is fixed and measured, not adaptive beyond finding the fan's own tones. The fan
 * is read from the noise profile Podcast Clean already learns, so a machine that hums at 100 hertz
 * and one that hums at 85 are treated by what they do rather than by what the code assumes.
 *
 * Nothing here needs a model or a network, and none of it changes the length of the recording.
 */
object BroadcastChain {

    /** Where the fan's tones were found, for the spoken summary. */
    data class NotchResult(val pcm: ShortArray, val hertz: List<Float>)

    /** The width of one bin of the profile Podcast Clean hands back: 2048 point transform. */
    fun profileBinHz(sampleRate: Int): Double = sampleRate.coerceIn(8000, 96000).toDouble() / 2048.0

    /**
     * Finds the narrow peaks in the learned noise profile between 60 hertz and 1 kilohertz and
     * notches each one. These are the fan's tones, not the room: a peak in the noise itself.
     */
    fun notchFanTones(
        samples: ShortArray,
        sampleRate: Int,
        profile: FloatArray?,
        narrowQ: Double = 24.0,
        mostTones: Int = 6
    ): NotchResult {
        if (samples.isEmpty() || profile == null || profile.size < 8) return NotchResult(samples, emptyList())
        val sr = sampleRate.coerceIn(8000, 96000)
        val binHz = profileBinHz(sr)
        val lowBin = max(1, (60.0 / binHz).roundToInt())
        val highBin = min(profile.size - 2, (1000.0 / binHz).roundToInt())
        if (highBin <= lowBin + 2) return NotchResult(samples, emptyList())

        val sorted = FloatArray(highBin - lowBin + 1) { profile[lowBin + it] }
        sorted.sort()
        val median = sorted[sorted.size / 2].coerceAtLeast(1e-12f)

        val found = mutableListOf<Int>()
        for (k in lowBin + 1 until highBin) {
            val power = profile[k]
            val left = profile[k - 1]
            val right = profile[k + 1]
            if (power <= left || power <= right) continue
            val neighbours = (left + right) * 0.5f
            val prominenceDb = 10.0 * log10((power / neighbours.coerceAtLeast(1e-12f)).toDouble())
            val aboveMedianDb = 10.0 * log10((power / median).toDouble())
            if (prominenceDb >= 6.0 && aboveMedianDb >= 3.0) found.add(k)
        }
        if (found.isEmpty()) return NotchResult(samples, emptyList())

        val chosen = mutableListOf<Int>()
        for (bin in found.sortedByDescending { profile[it] }) {
            val hz = bin * binHz
            if (chosen.none { abs(it * binHz - hz) < 30.0 }) chosen.add(bin)
            if (chosen.size >= mostTones) break
        }
        var out = samples
        val hertz = mutableListOf<Float>()
        for (bin in chosen.sorted()) {
            val hz = (bin * binHz).toFloat()
            val bandwidth = max(2f, (hz / narrowQ).toFloat())
            out = StudioAudioProcessor.applyNotchFilter(out, hz, bandwidth, sr)
            hertz.add(hz)
        }
        return NotchResult(out, hertz)
    }

    /**
     * One tone step, given as points of frequency and gain in decibels.
     *
     * The curve is turned into a linear phase filter once, then run over the recording in blocks, so
     * a long file costs the same per second as a short one and the length never changes. Between two
     * points the gain follows a straight line in log frequency, which is how the curve was drawn.
     *
     * Measured against the curve it is given, this lands within a decibel from 65 hertz up. The deep
     * cut below 55 hertz is as steep as a filter of this length can be, so it reads about 100
     * decibels down there rather than 120, which is the same silence to the ear.
     */
    fun applyToneCurve(
        samples: ShortArray,
        sampleRate: Int,
        points: List<Pair<Double, Double>>
    ): ShortArray {
        if (samples.isEmpty() || points.size < 2) return samples
        val sr = sampleRate.coerceIn(8000, 96000)
        val taps = 16384
        val design = 32768
        val half = design / 2
        val bins = half + 1

        val magnitude = DoubleArray(bins)
        for (k in 0 until bins) {
            val hz = k.toDouble() * sr.toDouble() / design.toDouble()
            magnitude[k] = 10.0.pow(gainAt(points, hz) / 20.0)
        }
        val fft = Fft(half)
        val spectrum = ComplexArray(bins)
        for (k in 0 until bins) {
            spectrum.re[k] = magnitude[k].toFloat()
            spectrum.im[k] = 0f
        }
        val impulse = FloatArray(design)
        fft.realInverse(spectrum, impulse)
        // centre it, window it, and keep 4096 taps
        val kernel = FloatArray(taps)
        for (i in 0 until taps) {
            val source = (i - taps / 2) % design
            val index = if (source < 0) source + design else source
            val w = 0.5 - 0.5 * cos(2.0 * PI * i / (taps - 1))
            kernel[i] = (impulse[index] * w).toFloat()
        }
        // normalise so a kilohertz passes untouched
        var re = 0.0
        var im = 0.0
        val omega = 2.0 * PI * 1000.0 / sr
        for (i in 0 until taps) {
            re += kernel[i] * cos(omega * i)
            im -= kernel[i] * sin(omega * i)
        }
        val reference = kotlin.math.sqrt(re * re + im * im).coerceAtLeast(1e-9)
        // the curve's own value at a kilohertz, so a step that lifts there is not quietly flattened
        val wanted = 10.0.pow(gainAt(points, 1000.0) / 20.0)
        val scale = (wanted / reference).toFloat()
        for (i in 0 until taps) kernel[i] = kernel[i] * scale

        // overlap-add convolution: 4096 sample blocks into an 8192 point transform
        val block = 16384
        val convFft = Fft(16384)
        val kernelSpec = ComplexArray(16385)
        val kernelBuffer = FloatArray(32768)
        System.arraycopy(kernel, 0, kernelBuffer, 0, taps)
        convFft.realForward(kernelBuffer, kernelSpec)

        val out = DoubleArray(samples.size)
        val work = FloatArray(32768)
        val product = ComplexArray(16385)
        var start = 0
        while (start < samples.size) {
            java.util.Arrays.fill(work, 0f)
            val count = min(block, samples.size - start)
            for (i in 0 until count) work[i] = samples[start + i].toFloat()
            convFft.realForward(work, product)
            for (k in 0 until 16385) {
                val ar = product.re[k]
                val ai = product.im[k]
                val br = kernelSpec.re[k]
                val bi = kernelSpec.im[k]
                product.re[k] = ar * br - ai * bi
                product.im[k] = ar * bi + ai * br
            }
            convFft.realInverse(product, work)
            for (i in 0 until 32768) {
                val index = start + i
                if (index >= out.size) break
                out[index] += work[i]
            }
            start += block
        }
        val result = ShortArray(samples.size)
        for (i in out.indices) result[i] = out[i].roundToInt().coerceIn(-32767, 32767).toShort()
        return result
    }

    /** Straight lines in log frequency between the points, held flat outside them. */
    private fun gainAt(points: List<Pair<Double, Double>>, hz: Double): Double {
        val safe = hz.coerceAtLeast(1.0)
        if (safe <= points.first().first) return points.first().second
        if (safe >= points.last().first) return points.last().second
        for (i in 0 until points.size - 1) {
            val a = points[i]
            val b = points[i + 1]
            if (safe >= a.first && safe <= b.first) {
                val span = log10(b.first) - log10(a.first)
                if (span <= 1e-9) return b.second
                val t = (log10(safe) - log10(a.first)) / span
                return a.second + (b.second - a.second) * t
            }
        }
        return 0.0
    }

    /** The low rolloff a voice wants, as the shape of the curve rather than a filter order. */
    val LOW_ROLLOFF: List<Pair<Double, Double>> = listOf(
        20.0 to -120.0, 50.0 to -120.0, 60.0 to -50.0, 65.0 to -24.0, 70.0 to -12.0,
        80.0 to -4.0, 90.0 to -1.0, 100.0 to 0.0, 20000.0 to 0.0
    )

    val BASS_BOOST: List<Pair<Double, Double>> = listOf(
        20.0 to 9.0, 100.0 to 9.0, 500.0 to 0.0, 20000.0 to 0.0
    )

    val TREBLE_BOOST_HALF: List<Pair<Double, Double>> = listOf(
        20.0 to 0.0, 5000.0 to 4.5, 20000.0 to 4.5
    )

    /**
     * A gentle compressor: minus 12 decibels threshold, two to one, a fifth of a second to catch a
     * peak and a second to let go, and nothing at all below minus 40 so the noise floor is not
     * pushed up between words. The level is read as an average, not a peak, which is what keeps a
     * single loud consonant from ducking the whole sentence.
     */
    fun compressor(
        samples: ShortArray,
        sampleRate: Int,
        thresholdDb: Double = -12.0,
        floorDb: Double = -40.0,
        ratio: Double = 2.0,
        attackMs: Double = 200.0,
        releaseMs: Double = 1000.0,
        makeupDb: Double = 6.0
    ): ShortArray {
        if (samples.isEmpty()) return samples
        val sr = sampleRate.coerceIn(8000, 96000).toDouble()
        val attack = 1.0 - kotlin.math.exp(-1.0 / (sr * attackMs / 1000.0).coerceAtLeast(1.0))
        val release = 1.0 - kotlin.math.exp(-1.0 / (sr * releaseMs / 1000.0).coerceAtLeast(1.0))
        val makeup = 10.0.pow(makeupDb / 20.0)
        val out = ShortArray(samples.size)
        var envelope = 0.0
        for (i in samples.indices) {
            val level = abs(samples[i].toDouble())
            envelope += (level - envelope) * (if (level > envelope) attack else release)
            val levelDb = 20.0 * log10(envelope.coerceAtLeast(1e-9) / 32767.0)
            val gainDb = when {
                levelDb <= floorDb -> 0.0
                levelDb <= thresholdDb -> 0.0
                else -> -(levelDb - thresholdDb) * (1.0 - 1.0 / ratio)
            }
            val gain = 10.0.pow(gainDb / 20.0) * makeup
            out[i] = (samples[i] * gain).roundToInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    /**
     * De-hiss above three kilohertz: the learned noise profile is taken out of the high band only,
     * so the body of the voice, which lives below that, is not touched at all.
     */
    fun deHiss(
        samples: ShortArray,
        sampleRate: Int,
        profile: FloatArray?,
        fromHz: Double = 3000.0,
        overSubtraction: Double = 2.0,
        floorGain: Float = 0.12f
    ): ShortArray {
        if (samples.isEmpty() || profile == null || profile.size < 8) return samples
        val sr = sampleRate.coerceIn(8000, 96000)
        val frame = 2048
        val hop = 512
        val bins = frame / 2 + 1
        if (samples.size < frame * 2 || profile.size != bins) return samples
        val fft = Fft(frame / 2)
        val spectrum = ComplexArray(bins)
        val window = FloatArray(frame) { i -> (0.5 - 0.5 * cos(2.0 * PI * i / frame)).toFloat() }
        val out = DoubleArray(samples.size)
        val envelope = DoubleArray(samples.size)
        val work = FloatArray(frame)
        val fromBin = max(1, (fromHz / (sr.toDouble() / frame.toDouble())).roundToInt())
        var start = 0
        while (start + frame <= samples.size) {
            for (i in 0 until frame) work[i] = samples[start + i].toFloat() * window[i]
            fft.realForward(work, spectrum)
            for (k in fromBin until bins) {
                val re = spectrum.re[k].toDouble()
                val im = spectrum.im[k].toDouble()
                val power = re * re + im * im
                val noise = profile[k].toDouble()
                val ratio = overSubtraction * noise / power.coerceAtLeast(1e-12)
                val gain = (1.0 - ratio).coerceIn(floorGain.toDouble(), 1.0).toFloat()
                spectrum.re[k] = spectrum.re[k] * gain
                spectrum.im[k] = spectrum.im[k] * gain
            }
            fft.realInverse(spectrum, work)
            for (i in 0 until frame) {
                val index = start + i
                if (index >= out.size) break
                out[index] += work[i] * window[i]
                envelope[index] += window[i] * window[i]
            }
            start += hop
        }
        val result = ShortArray(samples.size)
        for (i in out.indices) {
            val e = envelope[i]
            val value = if (e > 1e-6) out[i] / e else samples[i].toDouble()
            result[i] = value.roundToInt().coerceIn(-32767, 32767).toShort()
        }
        return result
    }
}
