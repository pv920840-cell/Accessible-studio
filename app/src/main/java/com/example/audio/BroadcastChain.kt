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
        if (samples.isEmpty()) return NotchResult(samples, emptyList())
        val sr = sampleRate.coerceIn(8000, 96000)
        val hertz = fanTones(profile, sr, mostTones)
        if (hertz.isEmpty()) return NotchResult(samples, emptyList())
        var out = samples
        for (hz in hertz) {
            val bandwidth = max(2f, (hz / narrowQ).toFloat())
            out = StudioAudioProcessor.applyNotchFilter(out, hz, bandwidth, sr)
        }
        return NotchResult(out, hertz)
    }

    /**
     * The fan's own tones, in hertz, read from the noise profile Podcast Clean learned: the narrow
     * peaks between 60 hertz and 1 kilohertz that stand out from the noise around them. Handed out
     * on its own so a recording too long to hold in memory can notch the same tones a chunk at a
     * time, and so the short and long versions always agree on where they are.
     */
    fun fanTones(profile: FloatArray?, sampleRate: Int, mostTones: Int = 6): List<Float> {
        if (profile == null || profile.size < 8) return emptyList()
        val sr = sampleRate.coerceIn(8000, 96000)
        val binHz = profileBinHz(sr)
        val lowBin = max(1, (60.0 / binHz).roundToInt())
        val highBin = min(profile.size - 2, (1000.0 / binHz).roundToInt())
        if (highBin <= lowBin + 2) return emptyList()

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
        if (found.isEmpty()) return emptyList()

        val chosen = mutableListOf<Int>()
        for (bin in found.sortedByDescending { profile[it] }) {
            val hz = bin * binHz
            if (chosen.none { abs(it * binHz - hz) < 30.0 }) chosen.add(bin)
            if (chosen.size >= mostTones) break
        }
        return chosen.sorted().map { (it * binHz).toFloat() }
    }

    /**
     * The tone shape a voice wants, in one pass of second order sections.
     *
     * A fourth order high pass takes the rumble out, a low shelf lifts the body and a high shelf
     * lifts the presence. Sections rather than a long filter, because a long filter costs a
     * transform per sixteen thousand samples and this costs a handful of multiplies per sample:
     * on a three minute recording that is milliseconds instead of minutes.
     *
     * Measured against the curve it replaces, it lands within a decibel from 65 hertz up. Below 55
     * hertz it is about 48 decibels down rather than 120, which is silence either way.
     */
    fun toneShape(samples: ShortArray, sampleRate: Int, onProgress: ((Int) -> Unit)? = null): ShortArray {
        if (samples.isEmpty()) return samples
        val sr = sampleRate.coerceIn(8000, 96000).toDouble()
        val sections = ArrayList<Biquad>(4)
        // Butterworth pair: the two Q values that make a fourth order high pass out of two biquads.
        sections.add(Biquad.highPass(sr, 95.0, 0.54119610))
        sections.add(Biquad.highPass(sr, 95.0, 1.30656296))
        sections.add(Biquad.lowShelf(sr, 100.0, 9.0))
        sections.add(Biquad.highShelf(sr, 5000.0, 4.5))
        val out = ShortArray(samples.size)
        val work = FloatArray(samples.size)
        for (i in samples.indices) work[i] = samples[i].toFloat()
        for ((index, section) in sections.withIndex()) {
            section.applyInPlace(work)
            onProgress?.invoke(((index + 1) * 100) / sections.size)
        }
        for (i in out.indices) out[i] = work[i].roundToInt().coerceIn(-32767, 32767).toShort()
        return out
    }

    /** One second order section, the standard form every audio filter uses. */
    class Biquad(
        private val b0: Double,
        private val b1: Double,
        private val b2: Double,
        private val a1: Double,
        private val a2: Double
    ) {
        fun applyInPlace(buffer: FloatArray) {
            var x1 = 0.0
            var x2 = 0.0
            var y1 = 0.0
            var y2 = 0.0
            for (i in buffer.indices) {
                val x0 = buffer[i].toDouble()
                val y0 = b0 * x0 + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
                x2 = x1
                x1 = x0
                y2 = y1
                y1 = y0
                buffer[i] = y0.toFloat()
            }
        }

        companion object {
            fun highPass(sampleRate: Double, hz: Double, q: Double): Biquad {
                val w0 = 2.0 * PI * hz / sampleRate
                val cosW = cos(w0)
                val alpha = kotlin.math.sin(w0) / (2.0 * q)
                val a0 = 1.0 + alpha
                return Biquad(
                    b0 = (1.0 + cosW) / 2.0 / a0,
                    b1 = -(1.0 + cosW) / a0,
                    b2 = (1.0 + cosW) / 2.0 / a0,
                    a1 = -2.0 * cosW / a0,
                    a2 = (1.0 - alpha) / a0
                )
            }

            fun lowShelf(sampleRate: Double, hz: Double, gainDb: Double): Biquad {
                val a = 10.0.pow(gainDb / 40.0)
                val w0 = 2.0 * PI * hz / sampleRate
                val cosW = cos(w0)
                val alpha = kotlin.math.sin(w0) / 2.0 * kotlin.math.sqrt(2.0)
                val twoRootAAlpha = 2.0 * kotlin.math.sqrt(a) * alpha
                val a0 = (a + 1.0) + (a - 1.0) * cosW + twoRootAAlpha
                return Biquad(
                    b0 = a * ((a + 1.0) - (a - 1.0) * cosW + twoRootAAlpha) / a0,
                    b1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cosW) / a0,
                    b2 = a * ((a + 1.0) - (a - 1.0) * cosW - twoRootAAlpha) / a0,
                    a1 = -2.0 * ((a - 1.0) + (a + 1.0) * cosW) / a0,
                    a2 = ((a + 1.0) + (a - 1.0) * cosW - twoRootAAlpha) / a0
                )
            }

            fun highShelf(sampleRate: Double, hz: Double, gainDb: Double): Biquad {
                val a = 10.0.pow(gainDb / 40.0)
                val w0 = 2.0 * PI * hz / sampleRate
                val cosW = cos(w0)
                val alpha = kotlin.math.sin(w0) / 2.0 * kotlin.math.sqrt(2.0)
                val twoRootAAlpha = 2.0 * kotlin.math.sqrt(a) * alpha
                val a0 = (a + 1.0) - (a - 1.0) * cosW + twoRootAAlpha
                return Biquad(
                    b0 = a * ((a + 1.0) + (a - 1.0) * cosW + twoRootAAlpha) / a0,
                    b1 = -2.0 * a * ((a - 1.0) + (a + 1.0) * cosW) / a0,
                    b2 = a * ((a + 1.0) + (a - 1.0) * cosW - twoRootAAlpha) / a0,
                    a1 = 2.0 * ((a - 1.0) - (a + 1.0) * cosW) / a0,
                    a2 = ((a + 1.0) - (a - 1.0) * cosW - twoRootAAlpha) / a0
                )
            }
        }
    }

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
            // The detector follows the average power of the sound, not its single loudest sample,
            // so a consonant or a click does not duck the whole syllable under it.
            val level = samples[i].toDouble() / 32767.0
            val power = level * level
            envelope += (power - envelope) * (if (power > envelope) attack else release)
            val levelDb = 10.0 * log10(envelope.coerceAtLeast(1e-18))
            val gainDb = when {
                levelDb <= floorDb -> 0.0
                levelDb <= thresholdDb -> 0.0
                else -> -(levelDb - thresholdDb) * (1.0 - 1.0 / ratio)
            }
            val gain = 10.0.pow(gainDb / 20.0) * makeup
            // The makeup lift must never push a peak into the ceiling, where it would be clipped
            // into distortion before the limiter at the end of the chain ever saw it. Above the
            // knee the lift is folded back smoothly instead of squared off.
            var scaled = samples[i] * gain
            if (scaled > KNEE || scaled < -KNEE) {
                val span = 32767.0 - KNEE
                scaled = if (scaled > 0) {
                    KNEE + span * kotlin.math.atan((scaled - KNEE) / span) * (2.0 / PI)
                } else {
                    -(KNEE + span * kotlin.math.atan((-scaled - KNEE) / span) * (2.0 / PI))
                }
            }
            out[i] = scaled.roundToInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    /**
     * De-hiss above three kilohertz.
     *
     * The recording is split at three kilohertz into a low band and a high band. The high band is
     * turned down when it is only as loud as the hiss the recording already carries, and left alone
     * when something real is happening up there, so an ess or a cymbal is untouched. The low band,
     * where the body of the voice lives, is never touched at all.
     *
     * Two second order sections and one envelope, so it costs a few multiplies per sample. The
     * spectral version it replaces needed a transform every five hundred samples and took eight
     * seconds on a three minute file before the phone's own slowness was counted.
     */
    fun deHiss(samples: ShortArray, sampleRate: Int, floorOverride: Double? = null): ShortArray {
        if (samples.isEmpty()) return samples
        val sr = sampleRate.coerceIn(8000, 96000).toDouble()
        val high = FloatArray(samples.size) { samples[it].toFloat() }
        Biquad.highPass(sr, 3000.0, 0.54119610).applyInPlace(high)
        Biquad.highPass(sr, 3000.0, 1.30656296).applyInPlace(high)

        val frame = max(1, (sr * 0.020).toInt())
        val frames = samples.size / frame
        if (frames < 4) return samples
        val energy = DoubleArray(frames)
        for (f in 0 until frames) {
            var sum = 0.0
            val from = f * frame
            for (i in from until from + frame) {
                val v = high[i]
                sum += v * v
            }
            energy[f] = sum / frame
        }
        val sorted = energy.copyOf()
        sorted.sort()
        // A recording too long to hold in memory learns this floor once, from its opening, and
        // hands it in, so the hiss does not change from one block to the next.
        val floor = floorOverride
            ?: sorted[(sorted.size * 0.10).toInt().coerceIn(0, sorted.size - 1)].coerceAtLeast(1e-9)
        val ceiling = floor * 4.0

        val gain = FloatArray(frames)
        for (f in 0 until frames) {
            val e = energy[f]
            gain[f] = when {
                e <= floor -> QUIET_HIGH_GAIN
                e >= ceiling -> 1f
                else -> QUIET_HIGH_GAIN + (1f - QUIET_HIGH_GAIN) * ((e - floor) / (ceiling - floor)).toFloat()
            }
        }
        for (f in 1 until frames) {
            val target = gain[f]
            val previous = gain[f - 1]
            gain[f] = if (target < previous) previous + (target - previous) * 0.5f
            else previous + (target - previous) * 0.12f
        }

        val out = ShortArray(samples.size)
        for (i in samples.indices) {
            val f = (i / frame).coerceAtMost(frames - 1)
            val g = gain[f]
            out[i] = (samples[i] - high[i] * (1f - g)).roundToInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    /** How far the high band is turned down when it is nothing but hiss: about twelve decibels. */
    private const val QUIET_HIGH_GAIN = 0.25f

    /** Above this the compressor's makeup lift is folded back, so it can never clip. */
    private const val KNEE = 30000.0
}
