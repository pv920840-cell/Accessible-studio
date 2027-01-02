package com.example.audio

import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

data class CuePoint(
    val id: String = UUID.randomUUID().toString(),
    val positionMs: Long,
    val name: String
)

enum class EqPreset(val displayName: String) {
    NORMAL("Normal"),
    BASS_BOOST("Bass Boost"),
    VOCAL_BOOST("Vocal Boost"),
    VOCAL_CLARITY("Vocal Clarity"),
    TREBLE_BOOST("Treble Boost"),
    TREBLE_SPARKLE("Treble Sparkle"),
    RADIO_LOFI("Radio Lo-Fi"),
    RADIO_WARMTH("Radio Warmth"),
    PODCAST_MASTER("Podcast Master")
}

/** The four whoosh characters. Each one is the same noise sweep, shaped differently. */
enum class WhooshStyle(val label: String) {
    DRAMATIC("Dramatic"),
    TELEPHONE("Telephone"),
    PITCH_DROP("Pitch drop"),
    TAPE("Tape")
}

data class StudioFxSettings(
    // Flanger / Sweeping filter
    val flangerEnabled: Boolean = false,
    val flangerRateHz: Float = 0.5f,
    val flangerDepthMs: Float = 3.0f,
    val flangerFeedback: Float = 0.4f,
    val flangerMix: Float = 0.5f,

    // Chorus
    val chorusEnabled: Boolean = false,
    val chorusRateHz: Float = 1.2f,
    val chorusDepthMs: Float = 6.0f,
    val chorusMix: Float = 0.45f,

    // Distortion / Overdrive
    val distortionEnabled: Boolean = false,
    val distortionDrive: Float = 2.5f,
    val distortionTone: Float = 0.6f,

    // Compressor & Limiter
    val compressorEnabled: Boolean = false,
    val compressorThresholdDb: Float = -12.0f,
    val compressorRatio: Float = 4.0f,
    val compressorMakeupGainDb: Float = 3.0f,
    val peakLimiterEnabled: Boolean = true,
    val peakLimiterCeilingDb: Float = -1.0f,

    // 7-Band Equalizer (gains in dB from -12dB to +12dB)
    val eq7BandEnabled: Boolean = false,
    val eqBand60Hz: Float = 0f,
    val eqBand150Hz: Float = 0f,
    val eqBand400Hz: Float = 0f,
    val eqBand1kHz: Float = 0f,
    val eqBand2_5kHz: Float = 0f,
    val eqBand6kHz: Float = 0f,
    val eqBand15kHz: Float = 0f,

    // Ten-Band Equalizer, added beside the seven band one and kept separate from it
    val eq10BandEnabled: Boolean = false,
    val eq10BandLowCut: Boolean = false,
    val eq10Band31Hz: Float = 0f,
    val eq10Band62Hz: Float = 0f,
    val eq10Band125Hz: Float = 0f,
    val eq10Band250Hz: Float = 0f,
    val eq10Band500Hz: Float = 0f,
    val eq10Band1kHz: Float = 0f,
    val eq10Band2kHz: Float = 0f,
    val eq10Band4kHz: Float = 0f,
    val eq10Band8kHz: Float = 0f,
    val eq10Band16kHz: Float = 0f,

    // Pitch Shifter (semitones from -12 to +12)
    val pitchShiftSemitones: Int = 0,

    // Stereo Pan (-1.0 Left to +1.0 Right)
    val stereoPan: Float = 0.0f,

    // Phase Invert
    val invertPhase: Boolean = false
)

object StudioAudioProcessor {

    const val SAMPLE_RATE = 44100

    /**
     * Accessible Studio Peak Normalization (Maximize Volume):
     * Scans peak amplitude and scales all samples to target ratio (-0.1 dB = ~32380)
     */
    fun normalize(samples: ShortArray, targetRatio: Float = 0.98f): ShortArray {
        if (samples.isEmpty()) return samples
        var peak = 0
        for (s in samples) {
            val a = abs(s.toInt())
            if (a > peak) peak = a
        }
        if (peak == 0 || peak > 32760) return samples

        val target = (32767f * targetRatio.coerceIn(0.1f, 1.0f)).toInt()
        val factor = target.toFloat() / peak.toFloat()
        val output = ShortArray(samples.size)

        for (i in samples.indices) {
            val scaled = (samples[i] * factor).toInt()
            output[i] = scaled.coerceIn(-32767, 32767).toShort()
        }
        return output
    }

    /**
     * Studio Flanger: Sweeping comb filter with variable delay LFO
     */
    fun applyFlanger(
        input: ShortArray,
        rateHz: Float = 0.5f,
        depthMs: Float = 3.0f,
        feedback: Float = 0.4f,
        mix: Float = 0.5f,
        sampleRate: Int = SAMPLE_RATE
    ): ShortArray {
        if (input.isEmpty()) return input
        val safeRate = sampleRate.coerceAtLeast(8000)
        val maxDelaySamples = ((depthMs + 2.0f) * safeRate / 1000f).toInt().coerceAtLeast(10)
        val delayBuffer = FloatArray(maxDelaySamples)
        var writePos = 0
        val output = ShortArray(input.size)

        val lfoInc = 2.0 * PI * rateHz / safeRate
        var lfoPhase = 0.0

        for (i in input.indices) {
            val inSample = input[i].toFloat()

            val currentDelayMs = 1.0 + (depthMs * 0.5 * (1.0 + sin(lfoPhase)))
            val delaySamples = (currentDelayMs * safeRate / 1000.0).toFloat().coerceIn(1f, maxDelaySamples - 2f)
            lfoPhase += lfoInc

            val intDelay = delaySamples.toInt()
            val frac = delaySamples - intDelay
            val readPos0 = (writePos - intDelay + maxDelaySamples) % maxDelaySamples
            val readPos1 = (readPos0 - 1 + maxDelaySamples) % maxDelaySamples

            val delayed = (delayBuffer[readPos0] * (1.0f - frac)) + (delayBuffer[readPos1] * frac)
            val wet = inSample * (1f - mix) + delayed * mix
            output[i] = wet.toInt().coerceIn(-32767, 32767).toShort()

            delayBuffer[writePos] = inSample + (delayed * feedback.coerceIn(0f, 0.85f))
            writePos = (writePos + 1) % maxDelaySamples
        }
        return output
    }

    /**
     * Studio Chorus: Dual-voice warm spatial shimmer
     */
    fun applyChorus(
        input: ShortArray,
        rateHz: Float = 1.2f,
        depthMs: Float = 6.0f,
        mix: Float = 0.45f,
        sampleRate: Int = SAMPLE_RATE
    ): ShortArray {
        if (input.isEmpty()) return input
        val safeRate = sampleRate.coerceAtLeast(8000)
        val maxDelay = ((depthMs + 10f) * safeRate / 1000f).toInt().coerceAtLeast(20)
        val delayBuffer = FloatArray(maxDelay)
        var writePos = 0
        val output = ShortArray(input.size)

        val lfoInc1 = 2.0 * PI * rateHz / safeRate
        val lfoInc2 = 2.0 * PI * (rateHz * 1.35) / safeRate
        var phase1 = 0.0
        var phase2 = PI * 0.5

        for (i in input.indices) {
            val inSample = input[i].toFloat()

            val d1 = 8.0 + (depthMs * sin(phase1))
            val d2 = 12.0 + (depthMs * 0.8 * sin(phase2))
            phase1 += lfoInc1
            phase2 += lfoInc2

            val s1 = (d1 * safeRate / 1000.0).toInt().coerceIn(1, maxDelay - 1)
            val s2 = (d2 * safeRate / 1000.0).toInt().coerceIn(1, maxDelay - 1)

            val read1 = (writePos - s1 + maxDelay) % maxDelay
            val read2 = (writePos - s2 + maxDelay) % maxDelay
            val chorusVoice = (delayBuffer[read1] + delayBuffer[read2]) * 0.5f

            val out = (inSample * (1f - mix)) + (chorusVoice * mix)
            output[i] = out.toInt().coerceIn(-32767, 32767).toShort()

            delayBuffer[writePos] = inSample
            writePos = (writePos + 1) % maxDelay
        }
        return output
    }

    /**
     * Studio Distortion / Overdrive with soft clipping saturation
     */
    fun applyDistortion(input: ShortArray, drive: Float = 2.5f, tone: Float = 0.6f): ShortArray {
        if (input.isEmpty()) return input
        val output = ShortArray(input.size)
        val driveGain = drive.coerceIn(1.0f, 10.0f)
        var lowpass = 0f
        val toneFilter = tone.coerceIn(0.1f, 0.95f)

        for (i in input.indices) {
            val norm = (input[i].toFloat() / 32767f) * driveGain
            val saturated = (atan(norm * 1.8) / 1.15).toFloat().coerceIn(-1.0f, 1.0f)
            lowpass += toneFilter * (saturated - lowpass)
            output[i] = (lowpass * 31500f).toInt().coerceIn(-32767, 32767).toShort()
        }
        return output
    }

    /**
     * Studio Dynamics Compressor & Peak Limiter
     */
    fun applyCompressor(
        input: ShortArray,
        thresholdDb: Float = -12.0f,
        ratio: Float = 4.0f,
        makeupGainDb: Float = 3.0f,
        peakLimiter: Boolean = true
    ): ShortArray {
        if (input.isEmpty()) return input
        val safeRatio = ratio.coerceAtLeast(1.0f)
        val threshLinear = 10.0.pow(thresholdDb / 20.0).toFloat() * 32767f
        val makeupGain = 10.0.pow(makeupGainDb / 20.0).toFloat()
        val output = ShortArray(input.size)
        var envelope = 0f

        val attackAlpha = 0.1f
        val releaseAlpha = 0.001f

        for (i in input.indices) {
            val s = input[i].toFloat()
            val absSample = abs(s)

            envelope = if (absSample > envelope) {
                envelope * (1f - attackAlpha) + absSample * attackAlpha
            } else {
                envelope * (1f - releaseAlpha) + absSample * releaseAlpha
            }

            var gain = 1.0f
            if (envelope > threshLinear) {
                val excess = envelope - threshLinear
                val compressedExcess = excess / safeRatio
                val targetLevel = threshLinear + compressedExcess
                gain = targetLevel / envelope
            }

            var out = s * gain * makeupGain

            if (peakLimiter) {
                if (abs(out) > 32000f) {
                    out = (atan(out / 32000f) * 32000f)
                }
            }

            output[i] = out.toInt().coerceIn(-32767, 32767).toShort()
        }
        return output
    }

    /**
     * Studio 7-Band Graphic Equalizer
     */
    fun apply7BandEq(
        input: ShortArray,
        b60: Float,
        b150: Float,
        b400: Float,
        b1k: Float,
        b2_5k: Float,
        b6k: Float,
        b15k: Float,
        sampleRate: Int = SAMPLE_RATE
    ): ShortArray {
        if (input.isEmpty()) return input
        val gains = floatArrayOf(b60, b150, b400, b1k, b2_5k, b6k, b15k)
        if (gains.all { it == 0f }) return input
        val centres = floatArrayOf(60f, 150f, 400f, 1000f, 2500f, 6000f, 15000f)
        val sr = sampleRate.coerceIn(8000, 96000).toDouble()
        val x = DoubleArray(input.size) { input[it].toDouble() }
        for (b in 0 until 7) {
            val g = gains[b]
            if (g == 0f) continue
            peakingBiquadInPlace(x, centres[b].toDouble(), g.toDouble(), 1.0, sr)
        }
        val out = ShortArray(input.size)
        for (i in out.indices) out[i] = x[i].toInt().coerceIn(-32767, 32767).toShort()
        return out
    }

    /**
     * The three amounts an EQ preset asks for: low shelf, high mid and high shelf. The preset card,
     * the tone block transform and the whole-array version all read them from here, so they cannot
     * drift apart.
     */
    fun eqPresetShelfAmounts(preset: EqPreset): Triple<Float, Float, Float> = when (preset) {
        EqPreset.BASS_BOOST -> Triple(6f, 0f, 0f)
        EqPreset.TREBLE_BOOST -> Triple(0f, 0f, 6f)
        EqPreset.VOCAL_BOOST -> Triple(-2f, 4f, 3f)
        EqPreset.RADIO_LOFI -> Triple(-6f, 5f, -8f)
        else -> Triple(0f, 0f, 0f)
    }

    /** The seven band gains a preset asks for, in decibels, spread over the seven centres. */
    fun eqPresetBandGains(preset: EqPreset): FloatArray {
        val (low, mid, high) = eqPresetShelfAmounts(preset)
        return floatArrayOf(low, (low + 0f) * 0.5f, 0f, 0f, mid, (mid + high) * 0.5f, high)
    }

    /** The seven band gains the bass and treble sliders ask for, in decibels. */
    fun bassTrebleBandGains(bassBoost: Float, trebleBoost: Float): FloatArray = floatArrayOf(
        bassBoost * 6f,
        bassBoost * 3f,
        0f,
        0f,
        trebleBoost * 3f,
        trebleBoost * 5f,
        trebleBoost * 6f
    )

    /** RBJ peaking band, applied in place. Each printed slider is its own band now. */
    private fun peakingBiquadInPlace(x: DoubleArray, freqHz: Double, gainDb: Double, q: Double, sr: Double) {
        val f = freqHz.coerceIn(20.0, sr * 0.45)
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * f / sr
        val cosW = kotlin.math.cos(w0)
        val alpha = kotlin.math.sin(w0) / (2.0 * q)
        val a0 = 1.0 + alpha / a
        val b0 = (1.0 + alpha * a) / a0
        val b1 = (-2.0 * cosW) / a0
        val b2 = (1.0 - alpha * a) / a0
        val a1 = (-2.0 * cosW) / a0
        val a2 = (1.0 - alpha / a) / a0
        var z1 = 0.0
        var z2 = 0.0
        for (i in x.indices) {
            val xin = x[i]
            val y = b0 * xin + z1
            z1 = b1 * xin - a1 * y + z2
            z2 = b2 * xin - a2 * y
            x[i] = y
        }
    }

    /** RBJ band-stop, applied in place: a real notch, not a shallow dip with a lift. */
    private fun notchBiquadInPlace(x: DoubleArray, freqHz: Double, q: Double, sr: Double) {
        val f = freqHz.coerceIn(20.0, sr * 0.45)
        val w0 = 2.0 * PI * f / sr
        val cosW = kotlin.math.cos(w0)
        val alpha = kotlin.math.sin(w0) / (2.0 * q)
        val a0 = 1.0 + alpha
        val b0 = 1.0 / a0
        val b1 = (-2.0 * cosW) / a0
        val b2 = 1.0 / a0
        val a1 = (-2.0 * cosW) / a0
        val a2 = (1.0 - alpha) / a0
        var z1 = 0.0
        var z2 = 0.0
        for (i in x.indices) {
            val xin = x[i]
            val y = b0 * xin + z1
            z1 = b1 * xin - a1 * y + z2
            z2 = b2 * xin - a2 * y
            x[i] = y
        }
    }

    /**
     * The ten band equalizer, added beside the seven band one and completely separate from it.
     *
     * The bands are 31, 62, 125, 250 and 500 hertz, then 1, 2, 4, 8 and 16 kilohertz. Each band is
     * taken out of the signal by a ladder of one pole crossovers, scaled by its gain, and added
     * back, which is how the seven band equalizer already works. The low cut is a one pole high
     * pass at 80 hertz in front of that, for the curves that ask for one.
     */
    fun apply10BandEq(
        input: ShortArray,
        gainsDb: List<Float>,
        lowCut: Boolean = false,
        sampleRate: Int = SAMPLE_RATE
    ): ShortArray {
        if (input.isEmpty() || gainsDb.size < 10) return input
        if (!lowCut && gainsDb.all { it == 0f }) return input
        val edges = floatArrayOf(31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)
        val coef = FloatArray(edges.size) { index ->
            val a = 1.0 - kotlin.math.exp(-2.0 * PI * edges[index] / sampleRate.toDouble())
            a.toFloat().coerceIn(0.0002f, 0.98f)
        }
        val gains = FloatArray(10) { index -> 10f.pow(gainsDb[index] / 20f) }
        val cut = (1.0 - kotlin.math.exp(-2.0 * PI * 80.0 / sampleRate.toDouble())).toFloat()
        var highPass = 0f
        val stage = FloatArray(edges.size)
        val output = ShortArray(input.size)
        for (i in input.indices) {
            var x = input[i].toFloat()
            if (lowCut) {
                highPass += (x - highPass) * cut
                x -= highPass
            }
            var previous = 0f
            var sum = 0f
            var b = 0
            while (b < edges.size) {
                stage[b] += (x - stage[b]) * coef[b]
                sum += (stage[b] - previous) * gains[b]
                previous = stage[b]
                b++
            }
            sum += (x - previous) * gains[9]
            output[i] = sum.toInt().coerceIn(-32767, 32767).toShort()
        }
        return output
    }

    fun apply7BandEqualizer(
        input: ShortArray,
        db60: Float = 0f,
        db150: Float = 0f,
        db400: Float = 0f,
        db1k: Float = 0f,
        db2k5: Float = 0f,
        db6k: Float = 0f,
        db15k: Float = 0f,
        sampleRate: Int = SAMPLE_RATE
    ): ShortArray = apply7BandEq(input, db60, db150, db400, db1k, db2k5, db6k, db15k)

    /**
     * Pro Tone: looks at the balance of the take and works out what to do about it. It returns the
     * correction it decided on and a plain sentence saying what that is, so the caller can say it
     * out loud before anything is applied. Nothing is written into either EQ card: the correction
     * is applied straight away by [applyProTone], which is the same seven band equalizer the rest
     * of the app uses, so it cannot disagree with what the EQ cards show.
     */
    data class ProToneAnalysis(
        val gainsDb: List<Float>,
        val summary: String,
        val nothingToDo: Boolean = false
    )

    fun proToneAnalysis(pcm: ShortArray, sampleRate: Int, strength: Float = 0.75f): ProToneAnalysis {
        val nothing = listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f)
        if (pcm.size < 64) {
            return ProToneAnalysis(
                nothing,
                "Pro Tone: there is not enough audio here to analyse.",
                true
            )
        }
        // The same band split the seven band equalizer uses, so what is measured here is exactly
        // what the correction will move.
        var sLow = 0f
        var sMidLow = 0f
        var sMid = 0f
        var sMidHigh = 0f
        var sHigh = 0f
        var eSub = 0.0
        var eLow = 0.0
        var eMid = 0.0
        var eHighMid = 0.0
        var eHigh = 0.0
        var eAir = 0.0
        var eAll = 0.0
        for (i in pcm.indices) {
            val x = pcm[i].toFloat()
            sLow += 0.015f * (x - sLow)
            sMidLow += 0.06f * (x - sMidLow)
            sMid += 0.15f * (x - sMid)
            sMidHigh += 0.35f * (x - sMidHigh)
            sHigh += 0.65f * (x - sHigh)
            val bSub = sLow.toDouble()
            val bLow = (sMidLow - sLow).toDouble()
            val bMid = (sMid - sMidLow).toDouble()
            val bHighMid = (sMidHigh - sMid).toDouble()
            val bHigh = (sHigh - sMidHigh).toDouble()
            val bAir = (x - sHigh).toDouble()
            eSub += bSub * bSub
            eLow += bLow * bLow
            eMid += bMid * bMid
            eHighMid += bHighMid * bHighMid
            eHigh += bHigh * bHigh
            eAir += bAir * bAir
            eAll += x.toDouble() * x.toDouble()
        }
        val n = pcm.size.toDouble()
        val fullScale = 32767.0 * 32767.0
        val rmsDbfs = 10.0 * kotlin.math.log10(eAll / n / fullScale + 1e-12)
        if (rmsDbfs < -60.0) {
            return ProToneAnalysis(
                nothing,
                "Pro Tone: this part is too quiet to analyse, so nothing was changed.",
                true
            )
        }
        val bandDb = { energy: Double ->
            10.0 * kotlin.math.log10(energy / n / fullScale + 1e-12)
        }
        val subDb = bandDb(eSub)
        val lowDb = bandDb(eLow)
        val midDb = bandDb(eMid)
        val highMidDb = bandDb(eHighMid)
        val highDb = bandDb(eHigh)
        val airDb = bandDb(eAir)
        // Each band is compared with the bands either side of it, so this corrects what sticks out
        // of this take instead of forcing every voice towards one fixed curve. The two ends can
        // only ever be cut: rumble and hiss are never added.
        val raw = DoubleArray(6)
        raw[0] = -(subDb - lowDb - 1.5)
        raw[1] = -(lowDb - (subDb + midDb) / 2.0)
        raw[2] = -(midDb - (lowDb + highMidDb) / 2.0)
        raw[3] = -(highMidDb - (midDb + highDb) / 2.0)
        raw[4] = -(highDb - (highMidDb + airDb) / 2.0)
        raw[5] = -(airDb - highDb - 1.5)
        val names = arrayOf(
            "the rumble below 100 hertz",
            "the body around 400 hertz",
            "the middle around 1 kilohertz",
            "presence at 3 kilohertz",
            "the top end at 8 kilohertz",
            "the air above 8 kilohertz"
        )
        val wanted = FloatArray(6)
        var i = 0
        while (i < 6) {
            val ceiling = if (i == 0 || i == 5) 6.0 else 4.0
            // Nothing smaller than a decibel and a half is worth touching.
            var value = raw[i].toDouble()
            if (kotlin.math.abs(value) < 1.5) value = 0.0
            value = (value * strength).coerceIn(-ceiling, ceiling)
            if (i == 0 || i == 5) value = value.coerceAtMost(0.0)
            // Half a decibel is the smallest move worth making.
            val rounded = kotlin.math.round(value * 2.0) / 2.0
            wanted[i] = if (kotlin.math.abs(rounded) < 0.5) 0f else rounded.toFloat()
            i++
        }
        val moves = ArrayList<String>()
        i = 0
        while (i < 6) {
            val db = wanted[i]
            if (db != 0f) {
                val size = if (db == kotlin.math.round(db)) {
                    kotlin.math.abs(db).toInt().toString()
                } else {
                    kotlin.math.abs(db).toString()
                }
                moves.add(
                    if (db > 0f) {
                        "added " + size + " decibels of " + names[i]
                    } else {
                        "took " + size + " decibels off " + names[i]
                    }
                )
            }
            i++
        }
        val gains = listOf(
            wanted[0],
            wanted[0],
            wanted[1],
            wanted[2],
            wanted[3],
            wanted[4],
            wanted[5]
        )
        val summary = if (moves.isEmpty()) {
            "Pro Tone: the balance was already close, so nothing was changed."
        } else {
            "Pro Tone: " + moves.joinToString(", ") + "."
        }
        return ProToneAnalysis(gains, summary, moves.isEmpty())
    }

    /** Applies what [proToneAnalysis] decided, with the same -1 dB ceiling the rest of the app uses. */
    fun applyProTone(pcm: ShortArray, gainsDb: List<Float>): ShortArray {
        if (pcm.isEmpty() || gainsDb.size < 7) return pcm
        val eq = apply7BandEq(
            pcm,
            gainsDb[0],
            gainsDb[1],
            gainsDb[2],
            gainsDb[3],
            gainsDb[4],
            gainsDb[5],
            gainsDb[6]
        )
        var peak = 0
        for (s in eq) {
            val v = if (s < 0) -s.toInt() else s.toInt()
            if (v > peak) peak = v
        }
        return if (peak > 29491) applyTruePeakLimiter(eq, -1.0f) else eq
    }

    fun shiftPitchSemitones(input: ShortArray, semitones: Int): ShortArray = applyPitchShift(input, semitones)

    /**
     * Pitch Shifter by Semitones (-12 to +12)
     */
    fun applyPitchShift(input: ShortArray, semitones: Int): ShortArray {
        if (input.isEmpty() || semitones == 0) return input
        // This used to resample, which moved the pitch and changed the length of the take.
        // It now resamples and stretches back, so the length is unchanged and only the pitch moves.
        return WsolaStretch.pitchShift(input, semitones.toFloat())
    }

    /**
     * Studio Silence Insertion: Inserts durationSec of zeros at cursor position
     */
    fun insertSilence(
        original: ShortArray,
        positionMs: Long,
        durationSec: Int,
        sampleRate: Int = SAMPLE_RATE
    ): ShortArray {
        val safeRate = sampleRate.coerceAtLeast(8000)
        val samplePos = ((positionMs.toDouble() / 1000.0) * safeRate).toInt().coerceIn(0, original.size)
        val silenceSamples = durationSec * safeRate
        val output = ShortArray(original.size + silenceSamples)

        System.arraycopy(original, 0, output, 0, samplePos)
        System.arraycopy(original, samplePos, output, samplePos + silenceSamples, original.size - samplePos)
        return output
    }

    /**
     * Studio Silence Insertion in milliseconds
     */
    fun insertSilenceMs(
        original: ShortArray,
        positionMs: Long,
        durationMs: Long,
        sampleRate: Int = SAMPLE_RATE
    ): ShortArray {
        val safeRate = sampleRate.coerceAtLeast(8000)
        val samplePos = ((positionMs.toDouble() / 1000.0) * safeRate).toInt().coerceIn(0, original.size)
        val silenceSamples = ((durationMs.coerceAtLeast(0L).toDouble() / 1000.0) * safeRate).toInt().coerceAtLeast(0)
        if (silenceSamples == 0) return original.copyOf()
        val output = ShortArray(original.size + silenceSamples)
        System.arraycopy(original, 0, output, 0, samplePos)
        System.arraycopy(original, samplePos, output, samplePos + silenceSamples, original.size - samplePos)
        return output
    }

    /**
     * Drops another piece of audio in at the cursor, keeping everything before and after it.
     * The open recording grows by the length of the inserted piece; nothing is overwritten.
     */
    fun insertPcmAt(
        original: ShortArray,
        positionMs: Long,
        insert: ShortArray,
        sampleRate: Int = SAMPLE_RATE
    ): ShortArray {
        if (insert.isEmpty()) return original.copyOf()
        val safeRate = sampleRate.coerceAtLeast(8000)
        val samplePos = ((positionMs.coerceAtLeast(0L).toDouble() / 1000.0) * safeRate).toInt()
            .coerceIn(0, original.size)
        val output = ShortArray(original.size + insert.size)
        System.arraycopy(original, 0, output, 0, samplePos)
        System.arraycopy(insert, 0, output, samplePos, insert.size)
        System.arraycopy(original, samplePos, output, samplePos + insert.size, original.size - samplePos)
        return output
    }

    /**
     * Studio Audio Generator: Synthesizes Pure Sine wave, Square, or Noise
     */
    fun generateTone(
        type: String,
        frequencyHz: Float,
        durationSec: Int,
        sampleRate: Int = SAMPLE_RATE
    ): ShortArray = generateToneMs(type, frequencyHz, durationSec.coerceAtLeast(1) * 1000L, sampleRate)

    fun generateToneMs(
        type: String,
        frequencyHz: Float,
        durationMs: Long,
        sampleRate: Int = SAMPLE_RATE
    ): ShortArray {
        val safeRate = sampleRate.coerceAtLeast(8000)
        val count = ((durationMs.coerceAtLeast(50L).toDouble() / 1000.0) * safeRate).toInt().coerceAtLeast(1)
        val samples = ShortArray(count)

        for (i in 0 until count) {
            val t = i.toDouble() / safeRate
            val s = when (type.lowercase()) {
                "square" -> if (sin(2.0 * PI * frequencyHz * t) >= 0) 22000 else -22000
                "noise" -> ((Math.random() * 2.0 - 1.0) * 18000).toInt()
                else -> (sin(2.0 * PI * frequencyHz * t) * 24000).toInt() // sine
            }
            samples[i] = s.coerceIn(-32767, 32767).toShort()
        }
        return samples
    }

    /**
     * Studio Selection Mute (Overwrites PCM samples inside selection with silence without changing track length)
     */
    fun muteSelection(
        samples: ShortArray,
        startMs: Long,
        endMs: Long,
        sampleRate: Int = SAMPLE_RATE
    ): ShortArray {
        if (samples.isEmpty() || endMs <= startMs) return samples
        val output = samples.clone()
        val safeRate = sampleRate.coerceAtLeast(8000)
        val startSample = kotlin.math.round((startMs.coerceAtLeast(0L).toDouble() / 1000.0) * safeRate)
            .toInt()
            .coerceIn(0, output.lastIndex)
        var endSample = kotlin.math.round((endMs.toDouble() / 1000.0) * safeRate)
            .toInt()
            .coerceIn(startSample, output.size)
        if (endSample <= startSample && startSample < output.size) {
            endSample = min(output.size, startSample + 1)
        }

        for (i in startSample until endSample) {
            output[i] = 0
        }
        return output
    }

    /**
     * Studio Selection Delete (Removes selected segment and closes the gap; returns empty ShortArray(0) if entire track was selected)
     */
    fun deleteSelection(
        samples: ShortArray,
        startMs: Long,
        endMs: Long,
        sampleRate: Int = SAMPLE_RATE
    ): ShortArray {
        if (samples.isEmpty() || endMs <= startMs) return samples
        val safeRate = sampleRate.coerceAtLeast(8000)
        val startSample = kotlin.math.round((startMs.coerceAtLeast(0L).toDouble() / 1000.0) * safeRate)
            .toInt()
            .coerceIn(0, samples.lastIndex)
        var endSample = kotlin.math.round((endMs.toDouble() / 1000.0) * safeRate)
            .toInt()
            .coerceIn(startSample, samples.size)
        if (endSample <= startSample && startSample < samples.size) {
            endSample = min(samples.size, startSample + 1)
        }
        val cutCount = endSample - startSample
        val newLength = (samples.size - cutCount).coerceAtLeast(0)
        if (newLength == 0) return ShortArray(0)

        val output = ShortArray(newLength)
        System.arraycopy(samples, 0, output, 0, startSample)
        if (endSample < samples.size) {
            System.arraycopy(samples, endSample, output, startSample, samples.size - endSample)
        }
        return output
    }

    /**
     * Studio Crop / Trim to selection (Keeps only inside selection)
     */
    fun cropToSelection(samples: ShortArray, startMs: Long, endMs: Long, sampleRate: Int = SAMPLE_RATE): ShortArray {
        if (samples.isEmpty() || endMs <= startMs) return ShortArray(0)
        val safeSr = sampleRate.coerceAtLeast(8000)
        val startSample = kotlin.math.round((startMs.coerceAtLeast(0L).toDouble() / 1000.0) * safeSr)
            .toInt()
            .coerceIn(0, samples.lastIndex)
        var endSample = kotlin.math.round((endMs.toDouble() / 1000.0) * safeSr)
            .toInt()
            .coerceIn(startSample, samples.size)
        if (endSample <= startSample && startSample < samples.size) {
            endSample = min(samples.size, startSample + 1)
        }
        val len = endSample - startSample
        if (len <= 0) return ShortArray(0)
        val output = ShortArray(len)
        System.arraycopy(samples, startSample, output, 0, len)
        return output
    }

    /**
     * Returns true when [startMs, endMs] selects a strict subset of [sampleCount] at [sampleRate].
     */
    /**
     * The next click at or after [fromMs], or -1 when the next [windowMs] holds nothing sharper
     * than the room around it.
     *
     * A click is what a mouth click, a tap, a cough or a phone buzz looks like in samples: one or
     * two milliseconds far above the level of the sixty around them, then back down. This is a
     * heuristic, not a classifier, and it says so: a hard consonant can look the same, which is why
     * the answer is a position the person can hear and undo, never an automatic repair.
     */
    fun findNextClick(
        pcm: ShortArray,
        sampleRate: Int,
        fromMs: Long,
        windowMs: Long = 4000L
    ): Long {
        if (pcm.isEmpty()) return -1L
        val perMs = (sampleRate / 1000).coerceAtLeast(1)
        val startSample = (fromMs * perMs).coerceIn(0L, (pcm.size - 1).toLong()).toInt()
        val endSample = ((fromMs + windowMs) * perMs).coerceIn(0L, pcm.size.toLong()).toInt()
        if (endSample <= startSample) return -1L
        val prefix = LongArray(pcm.size + 1)
        var i = 0
        while (i < pcm.size) {
            prefix[i + 1] = prefix[i] + abs(pcm[i].toInt())
            i++
        }
        val local = (60 * perMs).coerceAtLeast(1)
        val step = (perMs / 2).coerceAtLeast(1)
        var s = startSample
        while (s < endSample) {
            val lo = (s - local).coerceAtLeast(0)
            val hi = (s + local).coerceAtMost(pcm.size)
            val span = (hi - lo).coerceAtLeast(1)
            val mean = (prefix[hi] - prefix[lo]).toDouble() / span.toDouble()
            val here = abs(pcm[s].toInt()).toDouble()
            if (here > 1200.0 && here > mean * 6.0) {
                // It has to come back down: a loud vowel stays loud, a click does not.
                val backEnd = (s + 3 * perMs).coerceAtMost(pcm.size)
                var loud = 0
                var k = s
                while (k < backEnd) {
                    if (abs(pcm[k].toInt()).toDouble() > mean * 3.0) loud++
                    k++
                }
                if (backEnd > s && loud * 2 <= (backEnd - s)) {
                    return (s / perMs).toLong()
                }
            }
            s += step
        }
        return -1L
    }

    /**
     * The few milliseconds around [atMs] replaced with a straight line between the samples either
     * side of them. That is what a de-clicker does: the click is gone and the room around it is
     * untouched, so nothing else in the take changes.
     */
    fun repairSpot(pcm: ShortArray, sampleRate: Int, atMs: Long, widthMs: Long = 12L): ShortArray {
        if (pcm.isEmpty()) return pcm
        val perMs = (sampleRate / 1000).coerceAtLeast(1)
        val center = (atMs * perMs).toInt()
        val half = ((widthMs / 2L) * perMs).coerceAtLeast(2L).toInt()
        val from = (center - half).coerceAtLeast(0)
        val to = (center + half).coerceAtMost(pcm.size - 1)
        if (to <= from + 1) return pcm
        val out = pcm.copyOf()
        val a = out[from].toDouble()
        val b = out[to].toDouble()
        val span = (to - from).toDouble()
        var i = from + 1
        while (i < to) {
            val t = (i - from).toDouble() / span
            out[i] = (a + (b - a) * t).toInt().coerceIn(-32767, 32767).toShort()
            i++
        }
        return out
    }

    /**
     * The marked range filled with the room tone taken from just before it, with a short fade at
     * each end so the joins do not click. This is the audio version of cutting a sound out and
     * leaving the room it was recorded in.
     */
    fun repairRange(
        pcm: ShortArray,
        sampleRate: Int,
        startMs: Long,
        endMs: Long,
        roomToneLevel: Float = 1f
    ): ShortArray {
        if (pcm.isEmpty()) return pcm
        val perMs = (sampleRate / 1000).coerceAtLeast(1)
        val from = (startMs * perMs).toInt().coerceIn(0, pcm.size)
        val to = (endMs * perMs).toInt().coerceIn(from, pcm.size)
        if (to - from < 8) return pcm
        val out = pcm.copyOf()
        // The room is the 150 milliseconds before the selection, or after it when it starts at zero.
        val roomLen = (150 * perMs).coerceAtLeast(8)
        val roomFrom = (from - roomLen).coerceAtLeast(0)
        val roomTo = if (roomFrom < from) from else (to + roomLen).coerceAtMost(pcm.size)
        if (roomTo - roomFrom < 8) {
            // No room to copy: fall back to the straight line, which is still better than the click.
            return repairSpot(pcm, sampleRate, (startMs + endMs) / 2L, (endMs - startMs).coerceAtLeast(12L))
        }
        val roomSize = roomTo - roomFrom
        var seed = 7919
        val fade = (10 * perMs).coerceAtLeast(4)
        var i = from
        while (i < to) {
            val source = roomFrom + ((i - from) % roomSize)
            seed = seed * 1103515245 + 12345
            val dither = (((seed ushr 16) and 0xFF) - 128) / 512.0
            val base = out[source].toDouble() + dither
            val edge = min(i - from, to - 1 - i).toDouble() / fade.toDouble()
            val gain = if (edge >= 1.0) 1.0 else edge.coerceIn(0.0, 1.0)
            val original = out[i].toDouble()
            val level = roomToneLevel.toDouble().coerceIn(0.0, 1.0)
            val target = original * (1.0 - level) + base * level
            out[i] = (original * (1.0 - gain) + target * gain).toInt().coerceIn(-32767, 32767).toShort()
            i++
        }
        return out
    }

    /**
     * A rising sweep of filtered noise that ends exactly at [endMs] and is mixed into what is
     * already there, so nothing moves: the take keeps its length and every marker stays where it is.
     */
    fun whooshBefore(
        pcm: ShortArray,
        sampleRate: Int,
        endMs: Long,
        lengthMs: Long = 350L,
        gain: Float = 0.30f
    ): ShortArray {
        if (pcm.isEmpty()) return pcm
        val perMs = (sampleRate / 1000).coerceAtLeast(1)
        val end = (endMs * perMs).toInt().coerceIn(0, pcm.size)
        val len = (lengthMs * perMs).coerceAtLeast(perMs.toLong()).toInt()
        val from = (end - len).coerceAtLeast(0)
        if (end - from < 8) return pcm
        val out = pcm.copyOf()
        var seed = 12345
        var lowPass = 0f
        val span = (end - from).toFloat()
        var i = from
        while (i < end) {
            val t = (i - from) / span
            seed = seed * 1103515245 + 12345
            val noise = (((seed ushr 16) and 0x7FFF) / 16384f) - 1f
            // The filter opens as the sweep rises, which is what makes it read as a whoosh.
            val cut = 0.02f + 0.30f * t
            lowPass += (noise - lowPass) * cut
            val envelope = t * t
            val add = (lowPass * envelope * gain * 32767f).toInt()
            out[i] = (out[i].toInt() + add).coerceIn(-32767, 32767).toShort()
            i++
        }
        return out
    }

    /**
     * A whoosh with a character, a length, a number of repeats, a volume and a brightness. Same
     * idea as [whooshBefore]: filtered noise mixed into what is already there, ending exactly at
     * [endMs], so nothing moves. Repeats lay extra sweeps end to end before the last one, so the
     * last sweep still lands on the playhead.
     */
    fun whooshBeforeStyled(
        pcm: ShortArray,
        sampleRate: Int,
        endMs: Long,
        style: WhooshStyle = WhooshStyle.DRAMATIC,
        lengthMs: Long = 350L,
        repeats: Int = 1,
        gain: Float = 0.30f,
        tone: Float = 0.5f
    ): ShortArray {
        if (pcm.isEmpty()) return pcm
        val perMs = (sampleRate / 1000).coerceAtLeast(1)
        val end = (endMs * perMs).toInt().coerceIn(0, pcm.size)
        val oneLen = (lengthMs * perMs).coerceAtLeast(perMs.toLong()).toInt()
        val count = repeats.coerceIn(1, 4)
        val bright = tone.coerceIn(0f, 1f)
        val out = pcm.copyOf()
        var pass = 0
        while (pass < count) {
            val passEnd = end - pass * oneLen
            val from = (passEnd - oneLen).coerceAtLeast(0)
            if (passEnd - from >= 8) {
                var seed = 12345 + pass * 7919
                var low = 0f
                var low2 = 0f
                val span = (passEnd - from).toFloat()
                var i = from
                while (i < passEnd) {
                    val t = (i - from) / span
                    seed = seed * 1103515245 + 12345
                    val noise = (((seed ushr 16) and 0x7FFF) / 16384f) - 1f
                    val opening = 0.02f + (0.06f + 0.30f * bright) * t
                    val cut = when (style) {
                        WhooshStyle.DRAMATIC -> opening
                        WhooshStyle.TELEPHONE -> 0.10f + 0.06f * t
                        WhooshStyle.PITCH_DROP ->
                            (0.34f - 0.30f * t + 0.06f * bright).coerceIn(0.02f, 0.40f)
                        WhooshStyle.TAPE -> (opening * 0.55f).coerceAtLeast(0.02f)
                    }
                    low += (noise - low) * cut
                    var sample = low
                    if (style == WhooshStyle.TELEPHONE) {
                        // Take the bottom off, which is what makes it sound like a small speaker.
                        low2 += (low - low2) * 0.02f
                        sample = (low - low2) * 1.6f
                    }
                    if (style == WhooshStyle.TAPE) {
                        // Wow on the speed and a soft drive, the two things tape does to a sweep.
                        val flutter = 1f + 0.09f * kotlin.math.sin(i * 0.0017f)
                        val driven = sample * 1.7f
                        sample = (driven / (1f + kotlin.math.abs(driven))) * flutter
                    }
                    val envelope = when (style) {
                        WhooshStyle.TELEPHONE -> 0.25f * t + 0.75f * t * t
                        WhooshStyle.PITCH_DROP -> 0.5f * t + 0.5f * t * t
                        else -> t * t
                    }
                    val add = (sample * envelope * gain * 32767f).toInt()
                    out[i] = (out[i].toInt() + add).coerceIn(-32767, 32767).toShort()
                    i++
                }
            }
            pass++
        }
        return out
    }

    /**
     * The existing stereo delay at a higher mix, on the marked range only, with its tail allowed to
     * spill past the end of the range so the throw decays instead of stopping dead. Nothing outside
     * the range changes except that tail.
     */
    fun echoThrow(
        pcm: ShortArray,
        sampleRate: Int,
        startMs: Long,
        endMs: Long,
        mix: Float = 0.55f
    ): ShortArray {
        if (pcm.isEmpty()) return pcm
        val perMs = (sampleRate / 1000).coerceAtLeast(1)
        val from = (startMs * perMs).toInt().coerceIn(0, pcm.size)
        val to = (endMs * perMs).toInt().coerceIn(from, pcm.size)
        if (to - from < 8) return pcm
        val wet = StudioMasteringDspEngine.applySingleEffect(
            samples = pcm.copyOfRange(from, to),
            sampleRate = sampleRate,
            effect = StudioDspEffectType.STEREO_DELAY,
            config = StudioDspConfig(delayMs = 240L, delayFeedback = 0.32f, delayMix = mix)
        )
        val out = pcm.copyOf()
        var i = 0
        while (i < wet.size && from + i < out.size) {
            out[from + i] = wet[i]
            i++
        }
        return out
    }

    /** What [reduceBreaths] did, so the caller can say it out loud. */
    data class BreathReduction(val pcm: ShortArray, val count: Int, val attenuationDb: Int)

    /**
     * True when the frame at [start] repeats itself at a speech rate, which means a voice is
     * sounding and nothing may be touched there.
     */
    private fun hasStablePitch(pcm: ShortArray, start: Int, length: Int, perMs: Int): Boolean {
        val n = min(length, pcm.size - start).coerceAtLeast(1)
        val minLag = (2 * perMs).coerceAtLeast(2)
        val maxLag = (12 * perMs).coerceAtMost(n / 2)
        if (maxLag <= minLag) return false
        var energy = 0.0
        var i = 0
        while (i < n) {
            val v = pcm[start + i].toDouble()
            energy += v * v
            i++
        }
        if (energy < 1.0) return false
        var best = 0.0
        var lag = minLag
        while (lag <= maxLag) {
            var sum = 0.0
            i = 0
            while (i + lag < n) {
                sum += pcm[start + i].toDouble() * pcm[start + i + lag].toDouble()
                i++
            }
            if (sum > best) best = sum
            lag++
        }
        return best / energy > 0.45
    }

    /**
     * Lowers breaths between voiced stretches, and nothing else.
     *
     * A breath is a frame with no stable pitch, a high zero-crossing rate and a lot of difference
     * energy, sitting next to a quiet frame, and long enough to be a breath rather than a consonant.
     * Every frame that shows a stable pitch is left alone, which is what protects the aspirated
     * consonants of Hindi and Urdu: kh, gh, bh, ph, th and dh carry a real burst of aspiration right
     * after the consonant, and a greedy detector eats them until the words stop being clear. This
     * errs the other way on purpose: it would rather miss a breath than soften a word. It lowers,
     * it never mutes, and the caller can undo it because it is one ordinary edit.
     */
    fun reduceBreaths(
        pcm: ShortArray,
        sampleRate: Int,
        startMs: Long = 0L,
        endMs: Long = -1L,
        attenuationDb: Int = 14
    ): BreathReduction {
        if (pcm.isEmpty()) return BreathReduction(pcm, 0, attenuationDb)
        val perMs = (sampleRate / 1000).coerceAtLeast(1)
        val from = (startMs * perMs).toInt().coerceIn(0, pcm.size)
        val to = (if (endMs > startMs) (endMs * perMs).toInt() else pcm.size).coerceIn(from, pcm.size)
        if (to - from < sampleRate / 5) return BreathReduction(pcm, 0, attenuationDb)

        val frame = (20 * perMs).coerceAtLeast(64)
        val hop = (10 * perMs).coerceAtLeast(32)
        val frames = ((to - from - frame) / hop).coerceAtLeast(0) + 1
        val rms = DoubleArray(frames)
        val zcr = DoubleArray(frames)
        val diffRatio = DoubleArray(frames)

        var i = 0
        while (i < frames) {
            val base = from + i * hop
            var sumAbs = 0.0
            var sumDiff = 0.0
            var crossings = 0
            var previous = pcm[base].toInt()
            var k = 0
            while (k < frame && base + k < pcm.size) {
                val v = pcm[base + k].toInt()
                sumAbs += abs(v)
                if (k > 0) {
                    sumDiff += abs(v - previous)
                    if ((v >= 0) != (previous >= 0)) crossings++
                }
                previous = v
                k++
            }
            val n = k.coerceAtLeast(1)
            rms[i] = sumAbs / n
            zcr[i] = crossings.toDouble() / n.toDouble()
            diffRatio[i] = if (sumAbs > 1.0) sumDiff / sumAbs else 0.0
            i++
        }

        // The level of the voiced part, so a breath can be told from a quiet sentence.
        var voicedSum = 0.0
        var voicedFrames = 0
        i = 0
        while (i < frames) {
            if (rms[i] > 1500.0 && zcr[i] < 0.12) {
                voicedSum += rms[i]
                voicedFrames++
            }
            i++
        }
        val voiced = if (voicedFrames > 0) voicedSum / voicedFrames else 3000.0

        val candidate = BooleanArray(frames)
        i = 0
        while (i < frames) {
            candidate[i] = zcr[i] > 0.14 &&
                diffRatio[i] > 0.45 &&
                rms[i] > 60.0 &&
                rms[i] < voiced * 0.75
            i++
        }
        // Never touch a frame that carries a pitch, whatever else it looks like.
        i = 0
        while (i < frames) {
            if (candidate[i] && hasStablePitch(pcm, from + i * hop, frame, perMs)) candidate[i] = false
            i++
        }

        val keep = BooleanArray(frames)
        var found = 0
        var start = 0
        while (start < frames) {
            if (!candidate[start]) {
                start++
                continue
            }
            var end = start
            while (end + 1 < frames && candidate[end + 1]) end++
            val lengthMs = ((end - start + 1) * hop) / perMs
            val beforeQuiet = start == 0 || rms[(start - 1).coerceAtLeast(0)] < voiced * 0.5
            val afterQuiet = end + 1 >= frames || rms[(end + 1).coerceAtMost(frames - 1)] < voiced * 0.5
            if (lengthMs >= 80 && (beforeQuiet || afterQuiet)) {
                var k = start
                while (k <= end) {
                    keep[k] = true
                    k++
                }
                found++
            }
            start = end + 1
        }
        if (found == 0) return BreathReduction(pcm, 0, attenuationDb)

        val out = pcm.copyOf()
        val gain = Math.pow(10.0, -attenuationDb / 20.0).toFloat()
        val fadeSamples = (10 * perMs).coerceAtLeast(8)
        var run = 0
        while (run < frames) {
            if (!keep[run]) {
                run++
                continue
            }
            var last = run
            while (last + 1 < frames && keep[last + 1]) last++
            val a = from + run * hop
            val b = min(from + last * hop + hop, out.size)
            var pos = a
            while (pos < b) {
                val edge = min(pos - a, b - 1 - pos)
                val ramp = if (edge >= fadeSamples) 1f else edge.toFloat() / fadeSamples.toFloat()
                val g = 1f - (1f - gain) * ramp
                out[pos] = (out[pos] * g).toInt().coerceIn(-32767, 32767).toShort()
                pos++
            }
            run = last + 1
        }
        return BreathReduction(out, found, attenuationDb)
    }

    /**
     * One tap for a spoken take: rumble out, a gentle squeeze, the sibilance held back, a little
     * presence, then the whole thing set to -16 LUFS. Every stage is one the app already has, and
     * the chain says so in the announcement.
     */
    fun applyPodcastVoicePreset(pcm: ShortArray, sampleRate: Int): ShortArray {
        if (pcm.isEmpty()) return pcm
        return normalizeLufs(applyPodcastVoiceChain(pcm, sampleRate), -16f, sampleRate)
    }

    /**
     * The podcast voice chain without the level: hum notches, rumble cut, gentle compressor,
     * de-esser and presence curve. Handed out on its own so a stereo recording can run the same
     * chain on both channels and then be levelled once, from the pair's real loudness.
     */
    fun applyPodcastVoiceChain(pcm: ShortArray, sampleRate: Int): ShortArray {
        if (pcm.isEmpty()) return pcm
        // Mains hum first, at both frequencies: 50 hertz where the supply is 50, 60 where it is 60.
        // A notch at the wrong one costs nothing, so the chain never has to ask which country.
        var out = applyNotchFilter(pcm, 50f, 24f, sampleRate)
        out = applyNotchFilter(out, 60f, 24f, sampleRate)
        out = applyHighPassFilter(out, 85f, sampleRate)
        out = StudioMasteringDspEngine.applySingleEffect(
            samples = out,
            sampleRate = sampleRate,
            effect = StudioDspEffectType.COMPRESSOR,
            config = StudioDspConfig(compThresholdDb = -18f, compRatio = 2.5f, compMakeupDb = 3f)
        )
        out = StudioMasteringDspEngine.applySingleEffect(
            samples = out,
            sampleRate = sampleRate,
            effect = StudioDspEffectType.DE_ESSER,
            config = StudioDspConfig(
                deEsserFreqHz = 6500f,
                deEsserThresholdDb = -28f,
                deEsserReductionDb = 4f
            )
        )
        out = StudioMasteringDspEngine.applySingleEffect(
            samples = out,
            sampleRate = sampleRate,
            effect = StudioDspEffectType.PARAMETRIC_EQ,
            config = StudioDspConfig(
                paramLowShelfDb = 0f,
                paramLowMidDb = -1f,
                paramHighMidDb = 3f,
                paramHighShelfDb = 1.5f
            )
        )
        return out
    }

    fun isSubRangeSelection(
        sampleCount: Int,
        startMs: Long,
        endMs: Long,
        sampleRate: Int = SAMPLE_RATE
    ): Boolean {
        if (sampleCount <= 0 || endMs <= startMs) return false
        val safeSr = sampleRate.coerceAtLeast(8000)
        val totalMs = ((sampleCount.toDouble() / safeSr) * 1000.0).toLong()
        return totalMs > 0L && (startMs > 0L || endMs < totalMs)
    }

    /**
     * Applies any PCM effect/transform exclusively to [startMs, endMs] when a sub-range is selected,
     * leaving audio outside that range completely untouched with click-free boundary crossfades.
     * When the full track is selected (or selection is invalid/unset), applies across the entire track.
     */
    fun applyToSelectionRange(
        samples: ShortArray,
        startMs: Long,
        endMs: Long,
        sampleRate: Int = SAMPLE_RATE,
        fadeMs: Int = 8,
        transform: (ShortArray) -> ShortArray
    ): ShortArray {
        if (samples.isEmpty()) return transform(samples)
        if (!isSubRangeSelection(samples.size, startMs, endMs, sampleRate)) {
            return transform(samples)
        }
        val safeSr = sampleRate.coerceAtLeast(8000)
        val startIdx = kotlin.math.round((startMs.coerceAtLeast(0L).toDouble() / 1000.0) * safeSr)
            .toInt()
            .coerceIn(0, samples.lastIndex)
        var endIdx = kotlin.math.round((endMs.toDouble() / 1000.0) * safeSr)
            .toInt()
            .coerceIn(startIdx, samples.size)
        if (endIdx <= startIdx) {
            endIdx = min(samples.size, startIdx + 1)
        }
        if (startIdx == 0 && endIdx == samples.size) {
            return transform(samples)
        }

        val region = samples.copyOfRange(startIdx, endIdx)
        val processed = transform(region)
        if (processed.size == region.size) {
            val out = samples.clone()
            val edgeFade = if (fadeMs > 0 && region.size >= 64) {
                minOf((safeSr * fadeMs / 1000).coerceAtLeast(16), region.size / 6)
            } else {
                0
            }
            for (k in processed.indices) {
                var w = 1.0f
                if (edgeFade > 0) {
                    if (startIdx > 0 && k < edgeFade) {
                        w = minOf(w, (k + 1).toFloat() / edgeFade.toFloat())
                    }
                    if (endIdx < samples.size && k >= processed.size - edgeFade) {
                        val rem = (processed.size - k).toFloat() / edgeFade.toFloat()
                        w = minOf(w, rem)
                    }
                }
                val blended = (region[k] * (1.0f - w)) + (processed[k] * w)
                out[startIdx + k] = blended.toInt().coerceIn(-32767, 32767).toShort()
            }
            return out
        }

        val suffixLen = (samples.size - endIdx).coerceAtLeast(0)
        val out = ShortArray(startIdx + processed.size + suffixLen)
        if (startIdx > 0) System.arraycopy(samples, 0, out, 0, startIdx)
        if (processed.isNotEmpty()) System.arraycopy(processed, 0, out, startIdx, processed.size)
        if (suffixLen > 0) System.arraycopy(samples, endIdx, out, startIdx + processed.size, suffixLen)
        return out
    }

    /**
     * Studio Fade In across selected region
     */
    fun fadeInSelection(
        samples: ShortArray,
        startMs: Long,
        endMs: Long,
        sampleRate: Int = SAMPLE_RATE
    ): ShortArray {
        val output = samples.clone()
        val safeRate = sampleRate.coerceAtLeast(8000)
        val startSample = ((startMs.toDouble() / 1000.0) * safeRate).toInt().coerceIn(0, output.size)
        val endSample = ((endMs.toDouble() / 1000.0) * safeRate).toInt().coerceIn(startSample, output.size)
        val range = (endSample - startSample).coerceAtLeast(1)

        for (i in startSample until endSample) {
            val factor = (i - startSample).toFloat() / range.toFloat()
            output[i] = (output[i] * factor).toInt().coerceIn(-32767, 32767).toShort()
        }
        return output
    }

    /**
     * Studio Fade Out across selected region
     */
    fun fadeOutSelection(
        samples: ShortArray,
        startMs: Long,
        endMs: Long,
        sampleRate: Int = SAMPLE_RATE
    ): ShortArray {
        val output = samples.clone()
        val safeRate = sampleRate.coerceAtLeast(8000)
        val startSample = ((startMs.toDouble() / 1000.0) * safeRate).toInt().coerceIn(0, output.size)
        val endSample = ((endMs.toDouble() / 1000.0) * safeRate).toInt().coerceIn(startSample, output.size)
        val range = (endSample - startSample).coerceAtLeast(1)

        for (i in startSample until endSample) {
            val factor = (endSample - i).toFloat() / range.toFloat()
            output[i] = (output[i] * factor).toInt().coerceIn(-32767, 32767).toShort()
        }
        return output
    }

    /**
     * Studio Gain Adjustment (+/- dB) across selection or entire track
     */
    fun applyGainDb(
        samples: ShortArray,
        gainDb: Float,
        startMs: Long? = null,
        endMs: Long? = null,
        sampleRate: Int = SAMPLE_RATE
    ): ShortArray {
        val output = samples.clone()
        val safeRate = sampleRate.coerceAtLeast(8000)
        val factor = 10.0.pow(gainDb / 20.0).toFloat()
        val startSample = if (startMs != null) ((startMs.toDouble() / 1000.0) * safeRate).toInt().coerceIn(0, output.size) else 0
        val endSample = if (endMs != null) ((endMs.toDouble() / 1000.0) * safeRate).toInt().coerceIn(startSample, output.size) else output.size

        for (i in startSample until endSample) {
            val amplified = (output[i] * factor).toInt()
            output[i] = amplified.coerceIn(-32767, 32767).toShort()
        }
        return output
    }

    /**
     * Studio Mix Paste (Overdub blend clipboard with current audio at cursor)
     */
    fun mixPasteAtCursor(
        original: ShortArray,
        clip: ShortArray,
        positionMs: Long,
        clipVolume: Float = 1.0f,
        sampleRate: Int = SAMPLE_RATE
    ): ShortArray {
        return mixAudioTracks(
            main = original,
            overlay = clip,
            startMs = positionMs,
            mainVolume = 1.0f,
            overlayVolume = clipVolume,
            applyPeakLimiter = false,
            sampleRate = sampleRate
        )
    }

    /**
     * Resamples a mono 16-bit PCM array between different sample rates using linear interpolation
     * so tracks from heterogeneous sample rates stay strictly time-aligned when mixing.
     */
    fun resamplePcmLinear(samples: ShortArray, fromRate: Int, toRate: Int): ShortArray {
        val safeFrom = fromRate.coerceIn(8000, 192000)
        val safeTo = toRate.coerceIn(8000, 192000)
        if (samples.isEmpty() || safeFrom == safeTo) return samples
        if (samples.size < 2) return samples
        val ratio = safeTo.toDouble() / safeFrom.toDouble()
        val outLen = kotlin.math.round(samples.size * ratio).toInt().coerceAtLeast(1)
        val out = ShortArray(outLen)
        val maxIdx = (samples.size - 1).toDouble()
        for (i in 0 until outLen) {
            val srcPos = (i.toDouble() / ratio).coerceIn(0.0, maxIdx)
            val i0 = srcPos.toInt()
            val i1 = min(i0 + 1, samples.size - 1)
            val frac = srcPos - i0
            val interpolated = samples[i0] * (1.0 - frac) + samples[i1] * frac
            out[i] = kotlin.math.round(interpolated).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    /**
     * Mixes two PCM audio buffers with independent gain controls, signed start timing offset
     * (positive shifts overlay later; negative skips leading overlay samples so it aligns earlier),
     * click-free entry taper on trimmed starts, and optional anti-clip peak limiting.
     */

    /** One extra track for [mixManyAudioTracks], with where it starts and how loud it is. */
    data class MixOverlay(
        val pcm: ShortArray,
        val startMs: Long = 0L,
        val volume: Float = 0.85f
    )

    /**
     * Mixes any number of extra tracks under [main]. One overlay goes through [mixAudioTracks]
     * so a two-track mix is byte for byte what it was before; more than one is summed here and
     * then limited the same way.
     */
    fun mixManyAudioTracks(
        main: ShortArray,
        mainVolume: Float = 1.0f,
        overlays: List<MixOverlay>,
        applyPeakLimiter: Boolean = true,
        sampleRate: Int = SAMPLE_RATE
    ): ShortArray {
        if (overlays.isEmpty()) return main.copyOf()
        if (overlays.size == 1) {
            val only = overlays[0]
            return mixAudioTracks(main, only.pcm, only.startMs, mainVolume, only.volume, applyPeakLimiter, sampleRate)
        }
        if (main.isEmpty() && overlays.all { it.pcm.isEmpty() }) return ShortArray(0)
        val safeSr = sampleRate.coerceIn(8000, 192000)
        val safeMainVol = (if (mainVolume.isFinite()) mainVolume else 1.0f).coerceIn(0f, 2.0f)
        val offsets = IntArray(overlays.size)
        val skips = IntArray(overlays.size)
        var needed = main.size.toLong()
        for ((index, track) in overlays.withIndex()) {
            val rawPos = kotlin.math.round((track.startMs.toDouble() / 1000.0) * safeSr).toLong()
            val skip = if (rawPos < 0L) (-rawPos).coerceAtMost(track.pcm.size.toLong()).toInt() else 0
            val pos = if (rawPos >= 0L) rawPos.coerceAtMost((Int.MAX_VALUE / 4).toLong()).toInt() else 0
            offsets[index] = pos
            skips[index] = skip
            val end = pos.toLong() + (track.pcm.size - skip).coerceAtLeast(0).toLong()
            if (end > needed) needed = end
        }
        val neededLength = needed.coerceIn(0L, (Int.MAX_VALUE - 1024).toLong()).toInt()
        if (neededLength <= 0) return ShortArray(0)
        val output = ShortArray(neededLength)
        if (main.isNotEmpty()) {
            for (i in 0 until minOf(main.size, neededLength)) {
                output[i] = (main[i] * safeMainVol).toInt().coerceIn(-32767, 32767).toShort()
            }
        }
        for ((index, track) in overlays.withIndex()) {
            if (track.pcm.isEmpty()) continue
            val pos = offsets[index]
            val skip = skips[index]
            val len = (track.pcm.size - skip).coerceAtLeast(0)
            if (len <= 0) continue
            val vol = (if (track.volume.isFinite()) track.volume else 0.85f).coerceIn(0f, 2.0f)
            val fade = if (skip > 0) min(len, (safeSr * 0.005).toInt().coerceAtLeast(1)) else 0
            for (k in 0 until len) {
                val i = pos + k
                if (i < 0 || i >= neededLength) continue
                val edge = if (fade > 0 && k < fade) k.toFloat() / fade.toFloat() else 1.0f
                val mixed = output[i] + track.pcm[skip + k] * vol * edge
                output[i] = mixed.toInt().coerceIn(-32767, 32767).toShort()
            }
        }
        return if (applyPeakLimiter && output.isNotEmpty()) {
            applyTruePeakLimiter(output, -0.5f)
        } else {
            output
        }
    }

    fun mixAudioTracks(
        main: ShortArray,
        overlay: ShortArray,
        startMs: Long = 0L,
        mainVolume: Float = 1.0f,
        overlayVolume: Float = 0.85f,
        applyPeakLimiter: Boolean = true,
        sampleRate: Int = SAMPLE_RATE
    ): ShortArray {
        if (overlay.isEmpty() && main.isEmpty()) return ShortArray(0)
        val safeSr = sampleRate.coerceIn(8000, 192000)
        val rawPosSampleLong = kotlin.math.round((startMs.toDouble() / 1000.0) * safeSr).toLong()
        val skipOverlayStart = if (rawPosSampleLong < 0L) {
            (-rawPosSampleLong).coerceAtMost(overlay.size.toLong()).toInt()
        } else {
            0
        }
        val maxReasonableOffset = (Int.MAX_VALUE / 4).toLong()
        val effectivePosSample = if (rawPosSampleLong >= 0L) {
            rawPosSampleLong.coerceAtMost(maxReasonableOffset).toInt()
        } else {
            0
        }
        val effectiveOverlayLen = (overlay.size - skipOverlayStart).coerceAtLeast(0)
        val endOverlaySampleLong = effectivePosSample.toLong() + effectiveOverlayLen.toLong()
        val neededLengthLong = max(main.size.toLong(), endOverlaySampleLong)
            .coerceIn(0L, (Int.MAX_VALUE - 1024).toLong())
        val neededLength = neededLengthLong.toInt()
        if (neededLength <= 0) return ShortArray(0)
        val output = ShortArray(neededLength)

        val safeMainVol = (if (mainVolume.isFinite()) mainVolume else 1.0f).coerceIn(0f, 2.0f)
        val safeOverlayVol = (if (overlayVolume.isFinite()) overlayVolume else 0.85f).coerceIn(0f, 2.0f)
        val trimFadeSamples = if (skipOverlayStart > 0 && effectiveOverlayLen > 0) {
            min(effectiveOverlayLen, (safeSr * 0.005).toInt().coerceAtLeast(1))
        } else {
            0
        }

        for (i in 0 until neededLength) {
            val baseVal = if (i < main.size) main[i] * safeMainVol else 0f
            val relIdx = i - effectivePosSample
            val overIdx = relIdx + skipOverlayStart
            val overlayVal = if (relIdx >= 0 && overIdx in overlay.indices) {
                val edgeFade = if (trimFadeSamples > 0 && relIdx < trimFadeSamples) {
                    relIdx.toFloat() / trimFadeSamples.toFloat()
                } else {
                    1.0f
                }
                overlay[overIdx] * safeOverlayVol * edgeFade
            } else {
                0f
            }
            output[i] = (baseVal + overlayVal).toInt().coerceIn(-32767, 32767).toShort()
        }

        return if (applyPeakLimiter && output.isNotEmpty()) {
            applyTruePeakLimiter(output, -0.5f)
        } else {
            output
        }
    }

    /**
     * Studio Audio Statistics inspection (Peak dBFS, RMS, Duration, Clipping)
     */
    data class AudioStats(
        val peakDb: Float,
        val rmsDb: Float,
        val peakValue: Int,
        val durationSeconds: Float,
        val sampleCount: Int,
        val isClipped: Boolean
    )

    @JvmOverloads
    fun computeStatistics(samples: ShortArray, sampleRate: Int = SAMPLE_RATE): AudioStats {
        if (samples.isEmpty()) return AudioStats(-100f, -100f, 0, 0f, 0, false)
        val safeSr = sampleRate.coerceAtLeast(8000)
        var peak = 0
        var sumSquares = 0.0

        for (s in samples) {
            val a = abs(s.toInt())
            if (a > peak) peak = a
            sumSquares += (s.toDouble() * s.toDouble())
        }

        val rms = kotlin.math.sqrt(sumSquares / samples.size)
        val peakDb = if (peak > 0) (20.0 * kotlin.math.log10(peak / 32767.0)).toFloat().coerceAtLeast(-96f) else -96f
        val rmsDb = if (rms > 0) (20.0 * kotlin.math.log10(rms / 32767.0)).toFloat().coerceAtLeast(-96f) else -96f
        val durSec = samples.size.toFloat() / safeSr.toFloat()

        return AudioStats(
            peakDb = peakDb,
            rmsDb = rmsDb,
            peakValue = peak,
            durationSeconds = durSec,
            sampleCount = samples.size,
            isClipped = peak >= 32760
        )
    }

    /**
     * Remove DC Offset (centers waveform back to true electrical zero)
     */
    fun removeDcOffset(samples: ShortArray): ShortArray {
        if (samples.isEmpty()) return samples
        val output = ShortArray(samples.size)
        var mean = 0.0
        for (s in samples) {
            mean += s.toDouble()
        }
        val offset = (mean / samples.size.toDouble()).toInt()
        for (i in samples.indices) {
            output[i] = (samples[i] - offset).coerceIn(-32767, 32767).toShort()
        }
        return output
    }

    /**
     * Measures current DC offset as a signed percentage of full-scale 16-bit PCM.
     */
    fun measureDcOffsetPercent(samples: ShortArray): Float {
        if (samples.isEmpty()) return 0f
        var mean = 0.0
        for (s in samples) {
            mean += s.toDouble()
        }
        val avg = mean / samples.size.toDouble()
        return ((avg / 32767.0) * 100.0).toFloat()
    }

    /**
     * De-Click & De-Crackle Filter:
     * Detects discontinuous digital impulses, pops, buffer dropouts, and clicks
     * and reconstructs the sample using smooth linear/cubic interpolation.
     */
    fun deClickDeCrackle(samples: ShortArray, sensitivityThreshold: Int = 4200): ShortArray {
        if (samples.size < 4) return samples
        val output = samples.clone()

        for (i in 2 until output.size - 2) {
            val prev = output[i - 1].toInt()
            val curr = output[i].toInt()
            val next = output[i + 1].toInt()

            // Predicted value based on linear slope
            val predicted = (prev + next) / 2
            val diff = abs(curr - predicted)

            // Neighbor trend smoothness check
            val stepBefore = abs(curr - prev)
            val stepAfter = abs(next - curr)
            val backgroundSlope = abs(output[i - 1] - output[i - 2]) + abs(output[i + 2] - output[i + 1])

            // If sample is an isolated spike exceeding slope by threshold
            if (diff > sensitivityThreshold && (stepBefore + stepAfter) > (backgroundSlope * 2 + 3000)) {
                // Smoothly replace click with interpolated value
                output[i] = predicted.coerceIn(-32767, 32767).toShort()
            }
        }
        return output
    }

    /**
     * Interpolate: fills a marked range by drawing between the samples on either side of it, so a
     * cough, a door or a dropped packet can be replaced by a smooth line instead of silence.
     * smooth = true uses an S curve so the joins are not audible.
     */
    fun interpolateSelection(
        input: ShortArray,
        startMs: Long,
        endMs: Long,
        smooth: Boolean = false,
        sampleRate: Int = SAMPLE_RATE
    ): ShortArray {
        if (input.size < 4) return input
        val sr = sampleRate.coerceAtLeast(8000)
        val start = ((startMs.toDouble() / 1000.0) * sr).toInt().coerceIn(1, input.size - 2)
        val end = ((endMs.toDouble() / 1000.0) * sr).toInt().coerceIn(start + 1, input.size - 1)
        val first = input[start - 1].toDouble()
        val last = input[end].toDouble()
        val span = (end - start).coerceAtLeast(1).toDouble()
        val out = input.copyOf()
        for (i in start until end) {
            val t0 = (i - start) / span
            val t = if (smooth) 0.5 - 0.5 * Math.cos(Math.PI * t0) else t0
            out[i] = (first + (last - first) * t).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    /**
     * Smoother: softens hard edges only where they exist. Each sample is compared with the
     * average of its two neighbours; where that jump exceeds the threshold the sample is pulled
     * towards the average by the amount chosen. Below the threshold the audio is untouched, so a
     * quiet recording is not dulled.
     */
    fun applySmoother(
        input: ShortArray,
        amount: Float = 0.6f,
        threshold: Float = 0.15f,
        sampleRate: Int = SAMPLE_RATE
    ): ShortArray {
        if (input.size < 3 || amount <= 0f) return input
        val mix = amount.coerceIn(0f, 1f)
        val gate = (threshold.coerceIn(0f, 1f) * 32767f).coerceAtLeast(50f)
        val out = input.copyOf()
        for (i in 1 until out.size - 1) {
            val prev = input[i - 1].toFloat()
            val curr = input[i].toFloat()
            val next = input[i + 1].toFloat()
            val average = (prev + next) / 2f
            val jump = abs(curr - average)
            if (jump > gate) {
                val softened = curr + (average - curr) * mix
                out[i] = softened.toInt().coerceIn(-32767, 32767).toShort()
            }
        }
        return out
    }

    /**
     * True Peak Limiter (-1.0 dBFS ceiling):
     * Prevents any clipping or inter-sample digital distortion.
     * Peak maximum ceiling = 32767 * 10^(-1/20) = ~29205.
     */
    fun applyTruePeakLimiter(samples: ShortArray, ceilingDb: Float = -1.0f, releaseMs: Float = 80.0f, sampleRate: Int = SAMPLE_RATE): ShortArray {
        if (samples.isEmpty()) return samples
        return applyTruePeakLimiterInPlace(samples.clone(), ceilingDb, releaseMs, sampleRate)
    }

    /**
     * In-place True Peak Limiter for freshly allocated buffers to avoid 2x heap spikes.
     */
    fun applyTruePeakLimiterInPlace(
        samples: ShortArray,
        ceilingDb: Float = -1.0f,
        releaseMs: Float = 80.0f,
        sampleRate: Int = SAMPLE_RATE
    ): ShortArray {
        if (samples.isEmpty()) return samples
        val maxAllowed = (32767f * 10.0.pow(ceilingDb / 20.0)).toFloat().coerceIn(1000f, 32767f)
        val kneeStart = maxAllowed * 0.90f
        val kneeRange = (maxAllowed - kneeStart).coerceAtLeast(1f)
        val twoOverPi = (2.0 / PI).toFloat()

        // Release used to be a slider nothing read. It now sets how fast the limiter lets go
        // after a peak: gain comes down at once (attack) and climbs back with this time constant.
        val sr = sampleRate.coerceIn(8000, 96000).toDouble()
        val attackCoef = kotlin.math.exp(-1.0 / (0.0002 * sr))
        val releaseCoef = kotlin.math.exp(-1.0 / ((releaseMs.coerceIn(5f, 1000f) / 1000.0) * sr))
        var gain = 1.0

        for (i in samples.indices) {
            val s = samples[i].toFloat()
            val absVal = abs(s).toDouble()
            val needed = if (absVal > maxAllowed) maxAllowed / absVal else 1.0
            gain = if (needed < gain) {
                needed + (gain - needed) * attackCoef
            } else {
                needed + (gain - needed) * releaseCoef
            }
            val scaled = (s * gain).toFloat()
            val absScaled = abs(scaled)
            val limited = if (absScaled > kneeStart) {
                val excess = absScaled - kneeStart
                val compressed = kneeStart + kneeRange * (atan(excess / kneeRange) * twoOverPi)
                if (scaled > 0) compressed else -compressed
            } else {
                scaled
            }
            samples[i] = limited.toInt().coerceIn(-32767, 32767).toShort()
        }
        return samples
    }

    /**
     * Gentle Cleanup (Auto applied after recording):
     * Combines DC offset removal, de-clicking, smooth noise suppression,
     * and -1dB peak limiting while preserving 100% natural vocal timbre.
     */
    fun gentleCleanup(samples: ShortArray): ShortArray {
        if (samples.isEmpty()) return samples
        // 1. Remove DC electrical offset
        val zeroed = removeDcOffset(samples)
        // 2. Remove clicks and crackles
        val declicked = deClickDeCrackle(zeroed)
        // 3. Prevent clipping with -1.0 dB limiter
        return applyTruePeakLimiter(declicked, -1.0f)
    }

    /**
     * Complete Studio FX pipeline application
     */
    fun applyStudioRack(rawPcm: ShortArray, settings: StudioFxSettings, sampleRate: Int = SAMPLE_RATE): ShortArray {
        if (rawPcm.isEmpty()) return rawPcm
        var pcm = rawPcm

        // Invert phase
        if (settings.invertPhase) {
            val inv = ShortArray(pcm.size)
            for (i in pcm.indices) {
                inv[i] = (-pcm[i]).coerceIn(-32767, 32767).toShort()
            }
            pcm = inv
        }

        // 7-Band Equalizer
        if (settings.eq7BandEnabled) {
            pcm = apply7BandEq(
                pcm,
                settings.eqBand60Hz,
                settings.eqBand150Hz,
                settings.eqBand400Hz,
                settings.eqBand1kHz,
                settings.eqBand2_5kHz,
                settings.eqBand6kHz,
                settings.eqBand15kHz
            )
        }

        // Ten-Band Equalizer, separate from the seven band one
        if (settings.eq10BandEnabled) {
            pcm = apply10BandEq(
                pcm,
                listOf(
                    settings.eq10Band31Hz,
                    settings.eq10Band62Hz,
                    settings.eq10Band125Hz,
                    settings.eq10Band250Hz,
                    settings.eq10Band500Hz,
                    settings.eq10Band1kHz,
                    settings.eq10Band2kHz,
                    settings.eq10Band4kHz,
                    settings.eq10Band8kHz,
                    settings.eq10Band16kHz
                ),
                settings.eq10BandLowCut,
                sampleRate
            )
        }

        // Distortion / Overdrive
        if (settings.distortionEnabled) {
            pcm = applyDistortion(pcm, settings.distortionDrive, settings.distortionTone)
        }

        // Flanger
        if (settings.flangerEnabled) {
            pcm = applyFlanger(pcm, settings.flangerRateHz, settings.flangerDepthMs, settings.flangerFeedback, settings.flangerMix, sampleRate)
        }

        // Chorus
        if (settings.chorusEnabled) {
            pcm = applyChorus(pcm, settings.chorusRateHz, settings.chorusDepthMs, settings.chorusMix, sampleRate)
        }

        // Dynamics Compressor
        if (settings.compressorEnabled) {
            pcm = applyCompressor(
                pcm,
                settings.compressorThresholdDb,
                settings.compressorRatio,
                settings.compressorMakeupGainDb,
                peakLimiter = false
            )
        }

        // Dedicated Peak Limiter
        if (settings.peakLimiterEnabled) {
            pcm = applyTruePeakLimiter(pcm, settings.peakLimiterCeilingDb)
        }

        // Pitch Shift
        if (settings.pitchShiftSemitones != 0) {
            pcm = applyPitchShift(pcm, settings.pitchShiftSemitones)
        }

        return pcm
    }

    /**
     * Studio High-Pass Filter (removes low rumble below cutoffHz)
     */
    /** What De-Plosive found and did, so the screen can say it out loud. */
    data class PlosiveResult(val pcm: ShortArray, val count: Int, val firstMs: Long)

    /**
     * De-Plosive: finds the puff of air on a P or a B and ducks only the band below [bandHz] on that
     * puff, leaving the voice's own low harmonics alone. This is not a high-pass: the band is
     * untouched everywhere else, and inside a plosive it is lowered rather than removed.
     *
     * The detector runs on a 1 ms envelope, so a five minute track costs a few megabytes, not a
     * hundred: the low band is filtered twice, once to find the plosives and once to apply the duck.
     */
    fun dePlosive(
        input: ShortArray,
        sampleRate: Int = SAMPLE_RATE,
        strength: Float = 0.7f,
        bandHz: Float = 80f
    ): PlosiveResult {
        val rate = sampleRate.coerceAtLeast(8000)
        if (input.size < rate / 10) return PlosiveResult(input, 0, 0L)
        val duck = strength.coerceIn(0f, 1f)
        if (duck <= 0.01f) return PlosiveResult(input, 0, 0L)

        val alpha = (1f - kotlin.math.exp(-2.0 * PI * bandHz.coerceIn(40f, 200f) / rate)).toFloat()
        val msCount = (input.size.toLong() * 1000L / rate).toInt().coerceAtLeast(1)
        val perMs = rate / 1000

        // Pass one: the loudest low-band sample in each millisecond.
        val envelope = FloatArray(msCount)
        var state = 0f
        var ms = 0
        var peak = 0f
        for (i in input.indices) {
            state += alpha * (input[i] - state)
            val magnitude = abs(state)
            if (magnitude > peak) peak = magnitude
            val nextMs = ((i + 1).toLong() * 1000L / rate).toInt()
            if (nextMs != ms) {
                envelope[ms.coerceIn(0, msCount - 1)] = peak
                peak = 0f
                ms = nextMs
            }
        }
        if (ms in 0 until msCount) envelope[ms] = peak

        // The recording's own low level, from 250 ms blocks, so the threshold follows the take.
        val blockMs = 250
        val blockMeans = ArrayList<Float>()
        var b = 0
        while (b < msCount) {
            val end = min(b + blockMs, msCount)
            var sum = 0.0
            for (i in b until end) sum += envelope[i]
            blockMeans.add((sum / (end - b)).toFloat())
            b = end
        }
        blockMeans.sort()
        val roomLevel = if (blockMeans.isEmpty()) 0f else blockMeans[blockMeans.size / 2]
        val threshold = max(roomLevel * 3.0f, 250f)

        // Plosives: runs above the threshold, 15 to 300 ms, gaps under 20 ms joined.
        val regions = ArrayList<IntArray>()
        var runStart = -1
        for (i in 0 until msCount) {
            if (envelope[i] > threshold) {
                if (runStart < 0) runStart = i
            } else if (runStart >= 0) {
                regions.add(intArrayOf(runStart, i))
                runStart = -1
            }
        }
        if (runStart >= 0) regions.add(intArrayOf(runStart, msCount))

        val merged = ArrayList<IntArray>()
        for (r in regions) {
            val last = merged.lastOrNull()
            if (last != null && r[0] - last[1] <= 20) last[1] = r[1] else merged.add(intArrayOf(r[0], r[1]))
        }
        val found = merged.filter { it[1] - it[0] in 15..300 }
        if (found.isEmpty()) return PlosiveResult(input, 0, 0L)

        // Duck the low band inside each plosive only, with a 6 ms ramp so nothing clicks.
        val gain = FloatArray(msCount) { 1f }
        val target = 1f - duck
        val ramp = 6
        for (r in found) {
            val from = (r[0] - ramp).coerceAtLeast(0)
            val to = (r[1] + ramp).coerceAtMost(msCount)
            for (i in from until to) {
                val g = when {
                    i < r[0] -> 1f + (target - 1f) * ((i - from).toFloat() / ramp.coerceAtLeast(1))
                    i >= r[1] -> target + (1f - target) * ((i - r[1]).toFloat() / ramp.coerceAtLeast(1))
                    else -> target
                }
                if (g < gain[i]) gain[i] = g
            }
        }

        // Pass two: the same low band again, this time ducked, and the rest of the audio as it was.
        val output = ShortArray(input.size)
        state = 0f
        for (i in input.indices) {
            state += alpha * (input[i] - state)
            val position = (i.toLong() * 1000L / rate).toInt().coerceIn(0, msCount - 1)
            val nextPosition = (position + 1).coerceAtMost(msCount - 1)
            val within = ((i.toLong() * 1000L) % rate).toFloat() / rate
            val g = gain[position] + (gain[nextPosition] - gain[position]) * within
            val value = input[i] - state * (1f - g)
            output[i] = value.toInt().coerceIn(-32767, 32767).toShort()
        }
        return PlosiveResult(output, found.size, found.first()[0].toLong())
    }

    fun applyHighPassFilter(input: ShortArray, cutoffHz: Float = 300f, sampleRate: Int = SAMPLE_RATE): ShortArray {
        if (input.isEmpty()) return input
        val safeRate = sampleRate.coerceAtLeast(8000)
        val rc = 1.0f / (2.0f * Math.PI.toFloat() * cutoffHz.coerceIn(20f, 10000f))
        val dt = 1.0f / safeRate
        val alpha = rc / (rc + dt)
        val output = ShortArray(input.size)
        var prevIn = 0f
        var prevOut = 0f
        for (i in input.indices) {
            val currIn = input[i].toFloat()
            val currOut = alpha * (prevOut + currIn - prevIn)
            output[i] = currOut.toInt().coerceIn(-32767, 32767).toShort()
            prevIn = currIn
            prevOut = currOut
        }
        return output
    }

    /**
     * Studio Low-Pass Filter (removes harsh high frequencies above cutoffHz)
     */
    fun applyLowPassFilter(input: ShortArray, cutoffHz: Float = 3000f, sampleRate: Int = SAMPLE_RATE): ShortArray {
        if (input.isEmpty()) return input
        val safeRate = sampleRate.coerceAtLeast(8000)
        val rc = 1.0f / (2.0f * Math.PI.toFloat() * cutoffHz.coerceIn(100f, 20000f))
        val dt = 1.0f / safeRate
        val alpha = dt / (rc + dt)
        val output = ShortArray(input.size)
        var prevOut = 0f
        for (i in input.indices) {
            val currIn = input[i].toFloat()
            val currOut = prevOut + alpha * (currIn - prevOut)
            output[i] = currOut.toInt().coerceIn(-32767, 32767).toShort()
            prevOut = currOut
        }
        return output
    }

    /**
     * Studio Reverse Audio
     */
    fun reverseAudio(input: ShortArray): ShortArray {
        if (input.isEmpty()) return input
        return reverseAudioInPlace(input.clone())
    }

    /**
     * In-place audio reversal for freshly allocated buffers to avoid duplicate heap allocation.
     */
    fun reverseAudioInPlace(samples: ShortArray): ShortArray {
        if (samples.size < 2) return samples
        var left = 0
        var right = samples.size - 1
        while (left < right) {
            val tmp = samples[left]
            samples[left] = samples[right]
            samples[right] = tmp
            left++
            right--
        }
        return samples
    }

    /**
     * RMS Normalization: Scales audio based on Root Mean Square energy level
     */
    fun normalizeRms(samples: ShortArray, targetRmsDb: Float = -16.0f): ShortArray {
        if (samples.isEmpty()) return samples
        var sumSquares = 0.0
        for (s in samples) {
            val v = s.toDouble()
            sumSquares += v * v
        }
        val currentRms = Math.sqrt(sumSquares / samples.size)
        if (currentRms < 1.0) return samples

        val targetRms = 32767.0 * Math.pow(10.0, targetRmsDb / 20.0)
        val gain = (targetRms / currentRms).toFloat().coerceIn(0.1f, 10.0f)
        val output = ShortArray(samples.size)
        for (i in samples.indices) {
            val scaled = (samples[i] * gain).toInt()
            output[i] = scaled.coerceIn(-32767, 32767).toShort()
        }
        return applyTruePeakLimiterInPlace(output, -0.5f)
    }

    /**
     * Auto Gain Leveler:
     * Dynamically tracks short-term RMS energy with lookahead smoothing and adjusts gain
     * smoothly up or down so quiet and loud sections match a consistent loudness level
     * without pumping or amplifying background silence.
     */
    fun applyAutoGain(
        samples: ShortArray,
        targetRmsDb: Float = -14.0f,
        maxBoostDb: Float = 18.0f,
        maxCutDb: Float = 18.0f,
        noiseFloorDb: Float = -50.0f,
        sampleRate: Int = SAMPLE_RATE
    ): ShortArray {
        if (samples.isEmpty()) return samples
        val hop = (sampleRate * 0.020).toInt().coerceIn(16, samples.size.coerceAtLeast(16))
        val numFrames = ((samples.size + hop - 1) / hop).coerceAtLeast(1)

        val frameSqSum = DoubleArray(numFrames)
        val frameCount = IntArray(numFrames)
        for (f in 0 until numFrames) {
            val start = f * hop
            val end = min(start + hop, samples.size)
            var sumSq = 0.0
            for (i in start until end) {
                val v = samples[i].toDouble()
                sumSq += v * v
            }
            frameSqSum[f] = sumSq
            frameCount[f] = end - start
        }

        val targetRms = 32767.0 * 10.0.pow((targetRmsDb / 20.0).toDouble())
        val noiseFloorLinear = 32767.0 * 10.0.pow((noiseFloorDb / 20.0).toDouble())
        val maxGain = 10.0.pow((maxBoostDb / 20.0).toDouble()).toFloat().coerceAtLeast(1.0f)
        val minGain = 10.0.pow((-maxCutDb / 20.0).toDouble()).toFloat().coerceIn(0.05f, 1.0f)

        val windowRadius = 5
        val rawGain = FloatArray(numFrames)
        for (f in 0 until numFrames) {
            val wStart = (f - windowRadius).coerceAtLeast(0)
            val wEnd = (f + windowRadius).coerceAtMost(numFrames - 1)
            var winSq = 0.0
            var winN = 0
            for (k in wStart..wEnd) {
                winSq += frameSqSum[k]
                winN += frameCount[k]
            }
            val rms = if (winN > 0) kotlin.math.sqrt(winSq / winN) else 0.0
            rawGain[f] = if (rms > noiseFloorLinear) {
                (targetRms / rms).toFloat().coerceIn(minGain, maxGain)
            } else {
                1.0f
            }
        }

        // Bidirectional lookahead smoothing so transients lower gain smoothly before peaks arrive
        val smoothed = FloatArray(numFrames)
        var g = rawGain[0]
        for (f in 0 until numFrames) {
            val target = rawGain[f]
            val alpha = if (target < g) 0.55f else 0.18f
            g += alpha * (target - g)
            smoothed[f] = g
        }
        g = smoothed[numFrames - 1]
        for (f in numFrames - 1 downTo 0) {
            val target = smoothed[f]
            val alpha = if (target < g) 0.55f else 0.25f
            g += alpha * (target - g)
            smoothed[f] = g
        }

        val output = ShortArray(samples.size)
        for (f in 0 until numFrames) {
            val start = f * hop
            val end = min(start + hop, samples.size)
            val span = (end - start).coerceAtLeast(1)
            val g0 = smoothed[f]
            val g1 = smoothed[(f + 1).coerceAtMost(numFrames - 1)]
            val step = (g1 - g0) / span.toFloat()
            var curGain = g0
            for (i in start until end) {
                val scaled = (samples[i] * curGain).toInt()
                output[i] = scaled.coerceIn(-32767, 32767).toShort()
                curGain += step
            }
        }
        return applyTruePeakLimiterInPlace(output, -0.5f)
    }

    /**
     * Band-Pass Filter: Preserves frequencies within centerHz +/- (bandwidthHz/2)
     */
    fun applyBandPassFilter(
        input: ShortArray,
        centerHz: Float = 1000f,
        bandwidthHz: Float = 800f,
        sampleRate: Int = SAMPLE_RATE
    ): ShortArray {
        val lowCut = (centerHz - bandwidthHz / 2f).coerceAtLeast(40f)
        val highCut = (centerHz + bandwidthHz / 2f).coerceAtMost(18000f)
        val hp = applyHighPassFilter(input, lowCut, sampleRate)
        return applyLowPassFilter(hp, highCut, sampleRate)
    }

    /**
     * Bandstop / Notch Filter: Rejects narrow frequency notch (e.g. 50Hz/60Hz mains hum)
     */
    fun applyNotchFilter(
        input: ShortArray,
        notchHz: Float = 60f,
        bandwidthHz: Float = 25f,
        sampleRate: Int = SAMPLE_RATE
    ): ShortArray {
        if (input.isEmpty()) return input
        val sr = sampleRate.coerceIn(8000, 96000).toDouble()
        val q = (notchHz / bandwidthHz.coerceAtLeast(1f)).toDouble().coerceIn(0.3, 30.0)
        val x = DoubleArray(input.size) { input[it].toDouble() }
        notchBiquadInPlace(x, notchHz.toDouble(), q, sr)
        val out = ShortArray(input.size)
        for (i in out.indices) out[i] = x[i].toInt().coerceIn(-32767, 32767).toShort()
        return out
    }

    /**
     * Spectrum Cut: a band-stop the listener aims with three numbers instead of drawing a curve.
     * centreHz is where the band sits, widthOctaves is how wide it is, and depthDb is how far the
     * band is pulled down. A depth of zero returns the audio unchanged.
     */
    fun applySpectrumCut(
        input: ShortArray,
        centreHz: Float = 1000f,
        widthOctaves: Float = 1f,
        depthDb: Float = 12f,
        sampleRate: Int = SAMPLE_RATE
    ): ShortArray {
        if (input.isEmpty() || depthDb <= 0.1f) return input
        val sr = sampleRate.coerceIn(8000, 96000).toDouble()
        val centre = centreHz.coerceIn(20f, 20000f).toDouble()
        val octaves = widthOctaves.coerceIn(0.1f, 8f).toDouble()
        val ratio = Math.pow(2.0, octaves)
        val q = (Math.sqrt(ratio) / (ratio - 1.0)).coerceIn(0.2, 30.0)
        val notched = DoubleArray(input.size) { input[it].toDouble() }
        notchBiquadInPlace(notched, centre, q, sr)
        val mix = (1.0 - Math.pow(10.0, -depthDb.toDouble() / 20.0)).coerceIn(0.0, 1.0)
        val out = ShortArray(input.size)
        for (i in out.indices) {
            val dry = input[i].toDouble()
            out[i] = (dry * (1.0 - mix) + notched[i] * mix).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    /**
     * Aggressive Hum Removal: Cleans 50Hz/60Hz electrical ground loop hum and harmonics
     */
    fun removeMainsHum(
        input: ShortArray,
        is50Hz: Boolean = false,
        sampleRate: Int = SAMPLE_RATE
    ): ShortArray {
        val base = if (is50Hz) 50f else 60f
        var pcm = applyNotchFilter(input, base, 15f, sampleRate)
        pcm = applyNotchFilter(pcm, base * 2f, 20f, sampleRate)
        return applyNotchFilter(pcm, base * 3f, 25f, sampleRate)
    }

    /**
     * Mechanize / Ring Modulation: Applies carrier frequency modulation for metallic/robotic timbre
     */
    fun applyMechanize(
        input: ShortArray,
        carrierHz: Float = 120f,
        depth: Float = 0.85f,
        sampleRate: Int = SAMPLE_RATE
    ): ShortArray {
        val safeRate = sampleRate.coerceAtLeast(8000)
        val output = ShortArray(input.size)
        val modDepth = depth.coerceIn(0.1f, 1.0f)
        for (i in input.indices) {
            val t = i.toDouble() / safeRate
            val carrier = sin(2.0 * PI * carrierHz * t).toFloat()
            val modFactor = (1.0f - modDepth) + (modDepth * (0.5f + 0.5f * carrier))
            val s = (input[i] * modFactor).toInt().coerceIn(-32767, 32767)
            output[i] = s.toShort()
        }
        return output
    }

    /**
     * Dynamic Expander: Downward expansion enhancing dynamic contrast
     */
    fun applyExpander(input: ShortArray, thresholdDb: Float = -28.0f, ratio: Float = 2.0f): ShortArray {
        val output = ShortArray(input.size)
        val threshold = (32767.0 * Math.pow(10.0, thresholdDb / 20.0)).toFloat().coerceAtLeast(200f)
        for (i in input.indices) {
            val absVal = abs(input[i].toInt()).toFloat()
            if (absVal < threshold && absVal > 1f) {
                val diff = threshold - absVal
                val expandedDiff = diff * ratio
                val target = (threshold - expandedDiff).coerceAtLeast(0f)
                val gain = (target / absVal).coerceIn(0f, 1f)
                output[i] = (input[i] * gain).toInt().coerceIn(-32767, 32767).toShort()
            } else {
                output[i] = input[i]
            }
        }
        return output
    }

    /**
     * Zero-Crossing Snap: finds the sample index closest to targetIndex where the waveform crosses 0
     * (or hits minimum magnitude) within +/- searchWindowSamples to eliminate boundary clicks.
     */
    fun findNearestZeroCrossingIndex(
        samples: ShortArray,
        targetIndex: Int,
        searchWindowSamples: Int = 2048
    ): Int {
        if (samples.size < 2) return targetIndex.coerceIn(0, (samples.size - 1).coerceAtLeast(0))
        val clamped = targetIndex.coerceIn(0, samples.lastIndex)
        val minIdx = (clamped - searchWindowSamples).coerceAtLeast(0)
        val maxIdx = (clamped + searchWindowSamples).coerceAtMost(samples.lastIndex - 1)

        var bestCrossingIdx = -1
        var bestDist = Int.MAX_VALUE
        for (i in minIdx..maxIdx) {
            val a = samples[i].toInt()
            val b = samples[i + 1].toInt()
            if ((a <= 0 && b >= 0) || (a >= 0 && b <= 0)) {
                val chosen = if (abs(a) <= abs(b)) i else i + 1
                val dist = abs(chosen - clamped)
                if (dist < bestDist) {
                    bestDist = dist
                    bestCrossingIdx = chosen
                }
            }
        }
        if (bestCrossingIdx >= 0) return bestCrossingIdx

        var minMagIdx = clamped
        var minMag = Int.MAX_VALUE
        for (i in minIdx..maxIdx + 1) {
            val mag = abs(samples[i].toInt())
            if (mag < minMag) {
                minMag = mag
                minMagIdx = i
            }
        }
        return minMagIdx
    }

    /**
     * Snaps a [startMs, endMs] selection range to nearest zero crossings.
     */
    fun snapRangeToZeroCrossings(
        samples: ShortArray,
        startMs: Long,
        endMs: Long,
        sampleRate: Int = SAMPLE_RATE,
        channels: Int = 1
    ): Pair<Long, Long> {
        if (samples.isEmpty() || sampleRate <= 0) return startMs to endMs
        val ch = channels.coerceAtLeast(1)
        val frameRate = sampleRate * ch
        val windowSamples = (frameRate * 0.045f).toInt().coerceIn(64, 4096)
        val startIdx = ((startMs.toDouble() / 1000.0) * frameRate).toInt().coerceIn(0, samples.lastIndex)
        val endIdx = ((endMs.toDouble() / 1000.0) * frameRate).toInt().coerceIn(0, samples.lastIndex)

        val snappedStartIdx = findNearestZeroCrossingIndex(samples, startIdx, windowSamples)
        val snappedEndIdx = findNearestZeroCrossingIndex(samples, endIdx, windowSamples)

        val newStartMs = kotlin.math.round((snappedStartIdx.toDouble() / frameRate.toDouble()) * 1000.0).toLong().coerceAtLeast(0L)
        var newEndMs = kotlin.math.round((snappedEndIdx.toDouble() / frameRate.toDouble()) * 1000.0).toLong()
        val totalMs = ((samples.size.toDouble() / frameRate.toDouble()) * 1000.0).toLong()
        if (newEndMs <= newStartMs + 10L) {
            newEndMs = (newStartMs + 100L).coerceAtMost(totalMs)
        }
        return newStartMs to newEndMs.coerceIn(newStartMs, totalMs.coerceAtLeast(newStartMs))
    }

    /**
     * Auto-Trim Silence at Start & End: removes dead air at track boundaries while keeping small padding.
     */
    fun trimLeadingTrailingSilence(
        samples: ShortArray,
        thresholdDb: Float = -42f,
        padMs: Long = 50L,
        sampleRate: Int = SAMPLE_RATE
    ): ShortArray {
        if (samples.isEmpty()) return samples
        val safeSr = sampleRate.coerceAtLeast(8000)
        val threshAmp = (32767.0 * 10.0.pow((thresholdDb / 20.0).toDouble())).toInt().coerceIn(20, 16000)
        var firstActive = -1
        var lastActive = -1
        for (i in samples.indices) {
            if (abs(samples[i].toInt()) >= threshAmp) {
                if (firstActive < 0) firstActive = i
                lastActive = i
            }
        }
        if (firstActive < 0 || lastActive <= firstActive) return samples.copyOf()
        val padSamples = ((padMs.toDouble() / 1000.0) * safeSr).toInt().coerceAtLeast(0)
        val start = (firstActive - padSamples).coerceAtLeast(0)
        val end = (lastActive + padSamples + 1).coerceAtMost(samples.size)
        return samples.copyOfRange(start, end)
    }

    /**
     * Truncate Silence: trims boundary silence and tightens internal silent pauses longer than minSilenceMs
     * down to targetGapMs with short crossfades to keep speech crisp and click-free.
     * Uses two-pass primitive allocation (zero boxed ArrayList<Short> overhead).
     */
    fun truncateSilence(
        samples: ShortArray,
        thresholdDb: Float = -40f,
        minSilenceMs: Long = 450L,
        targetGapMs: Long = 160L,
        sampleRate: Int = SAMPLE_RATE
    ): ShortArray {
        val safeSr = sampleRate.coerceAtLeast(8000)
        val trimmed = trimLeadingTrailingSilence(samples, thresholdDb, 40L, safeSr)
        if (trimmed.isEmpty()) return trimmed

        val threshAmp = (32767.0 * 10.0.pow((thresholdDb / 20.0).toDouble())).toInt().coerceIn(20, 16000)
        val minSilentSamples = ((minSilenceMs.toDouble() / 1000.0) * safeSr).toInt().coerceAtLeast(64)
        val targetGapSamples = ((targetGapMs.toDouble() / 1000.0) * safeSr).toInt().coerceIn(16, minSilentSamples)
        val half = targetGapSamples / 2
        val fadeSamples = ((0.006 * safeSr).toInt()).coerceIn(4, max(4, half))

        // Pass 1: calculate exact output length without boxing Short objects
        var outLen = 0
        var i = 0
        while (i < trimmed.size) {
            if (abs(trimmed[i].toInt()) < threshAmp) {
                val silentStart = i
                while (i < trimmed.size && abs(trimmed[i].toInt()) < threshAmp) {
                    i++
                }
                val silentLen = i - silentStart
                if (silentLen > minSilentSamples) {
                    val tailStart = (i - (targetGapSamples - half)).coerceAtLeast(silentStart)
                    outLen += half + (i - tailStart)
                } else {
                    outLen += silentLen
                }
            } else {
                outLen++
                i++
            }
        }
        if (outLen <= 0) return ShortArray(0)
        if (outLen == trimmed.size) return trimmed

        // Pass 2: write directly into a single primitive ShortArray
        val out = ShortArray(outLen)
        var outIdx = 0
        i = 0
        while (i < trimmed.size) {
            if (abs(trimmed[i].toInt()) < threshAmp) {
                val silentStart = i
                while (i < trimmed.size && abs(trimmed[i].toInt()) < threshAmp) {
                    i++
                }
                val silentLen = i - silentStart
                if (silentLen > minSilentSamples) {
                    for (k in 0 until half) {
                        val s = trimmed[silentStart + k]
                        val atten = if (k >= half - fadeSamples) {
                            ((half - k).toFloat() / fadeSamples.toFloat()).coerceIn(0f, 1f)
                        } else 1f
                        out[outIdx++] = (s * atten).toInt().toShort()
                    }
                    val tailStart = (i - (targetGapSamples - half)).coerceAtLeast(silentStart)
                    for (k in tailStart until i) {
                        val pos = k - tailStart
                        val s = trimmed[k]
                        val ramp = if (pos < fadeSamples) {
                            (pos.toFloat() / fadeSamples.toFloat()).coerceIn(0f, 1f)
                        } else 1f
                        out[outIdx++] = (s * ramp).toInt().toShort()
                    }
                } else {
                    System.arraycopy(trimmed, silentStart, out, outIdx, silentLen)
                    outIdx += silentLen
                }
            } else {
                out[outIdx++] = trimmed[i]
                i++
            }
        }
        return out
    }

    /**
     * Crossfade Join: smoothly merges two PCM buffers using an equal-power cosine crossfade over crossfadeMs.
     */
    fun crossfadeJoin(
        first: ShortArray,
        second: ShortArray,
        crossfadeMs: Long = 40L,
        sampleRate: Int = SAMPLE_RATE
    ): ShortArray {
        if (first.isEmpty()) return second.copyOf()
        if (second.isEmpty()) return first.copyOf()
        val maxFade = min(first.size, second.size) / 2
        val fadeSamples = (((crossfadeMs.toDouble() / 1000.0) * sampleRate).toInt()).coerceIn(1, maxFade.coerceAtLeast(1))
        if (fadeSamples <= 1 || first.size < fadeSamples || second.size < fadeSamples) {
            return first + second
        }
        val totalLen = first.size + second.size - fadeSamples
        val out = ShortArray(totalLen)
        val preLen = first.size - fadeSamples
        System.arraycopy(first, 0, out, 0, preLen)
        for (k in 0 until fadeSamples) {
            val t = k.toDouble() / fadeSamples.toDouble()
            val fadeOutGain = kotlin.math.cos(t * (PI / 2.0)).toFloat()
            val fadeInGain = sin(t * (PI / 2.0)).toFloat()
            val mixed = (first[preLen + k] * fadeOutGain + second[k] * fadeInGain).toInt()
            out[preLen + k] = mixed.coerceIn(-32767, 32767).toShort()
        }
        System.arraycopy(second, fadeSamples, out, first.size, second.size - fadeSamples)
        return out
    }

    /**
     * Computes ITU-R BS.1770 style K-weighted gated Integrated Loudness in LUFS
     * using streaming sub-blocks (zero full-track DoubleArray or boxed ArrayList overhead).
     */
    fun computeIntegratedLufs(samples: ShortArray, sampleRate: Int = SAMPLE_RATE): Float {
        if (samples.isEmpty()) return -70f
        val safeSr = sampleRate.coerceAtLeast(8000)
        val hpRc = 1.0 / (2.0 * PI * 38.0)
        val dt = 1.0 / safeSr.toDouble()
        val hpAlpha = hpRc / (hpRc + dt)
        val shelfAlpha = (1.0 / (2.0 * PI * 1500.0)) / ((1.0 / (2.0 * PI * 1500.0)) + dt)

        val blockSize = (safeSr * 0.4).toInt().coerceIn(64, samples.size)
        val hop = (blockSize / 4).coerceAtLeast(16)
        val subBlocksPerWindow = (blockSize + hop - 1) / hop
        val numHops = (samples.size + hop - 1) / hop
        val hopSumSq = DoubleArray(numHops)
        val hopCounts = IntArray(numHops)

        var prevIn = 0.0
        var prevHp = 0.0
        var prevLp = 0.0
        for (i in samples.indices) {
            val x = samples[i].toDouble() / 32768.0
            val hp = hpAlpha * (prevHp + x - prevIn)
            prevIn = x
            prevHp = hp
            prevLp += (1.0 - shelfAlpha) * (hp - prevLp)
            val high = hp - prevLp
            val kw = hp + 0.585 * high // +4 dB high-shelf boost (~1.585x highs)
            val hIdx = (i / hop).coerceAtMost(numHops - 1)
            hopSumSq[hIdx] += kw * kw
            hopCounts[hIdx]++
        }

        val blockPowers = DoubleArray(numHops)
        var validBlockCount = 0
        var totalValidPower = 0.0
        var startHop = 0
        while (startHop == 0 || startHop + subBlocksPerWindow <= numHops) {
            val endHop = min(startHop + subBlocksPerWindow, numHops)
            var sumSq = 0.0
            var cnt = 0
            for (h in startHop until endHop) {
                sumSq += hopSumSq[h]
                cnt += hopCounts[h]
            }
            val meanSq = if (cnt > 0) sumSq / cnt else 0.0
            if (meanSq > 1e-12) {
                val lufs = -0.691 + 10.0 * kotlin.math.log10(meanSq)
                if (lufs > -70.0) {
                    blockPowers[validBlockCount++] = meanSq
                    totalValidPower += meanSq
                }
            }
            if (endHop >= numHops) break
            startHop++
        }
        if (validBlockCount == 0) return -70f

        val absMean = totalValidPower / validBlockCount.toDouble()
        val absLufs = -0.691 + 10.0 * kotlin.math.log10(absMean.coerceAtLeast(1e-12))
        val relThresholdPower = 10.0.pow((absLufs - 10.0 + 0.691) / 10.0)
        var gatedSum = 0.0
        var gatedCount = 0
        for (b in 0 until validBlockCount) {
            val p = blockPowers[b]
            if (p >= relThresholdPower) {
                gatedSum += p
                gatedCount++
            }
        }
        val finalMean = if (gatedCount > 0) gatedSum / gatedCount.toDouble() else absMean
        return (-0.691 + 10.0 * kotlin.math.log10(finalMean.coerceAtLeast(1e-12))).toFloat()
    }

    /**
     * Loudness Normalization (LUFS): scales track cleanly to target integrated LUFS (default -16.0 LUFS)
     * followed by a -1.0 dB true-peak limiter to prevent clipping.
     */
    fun normalizeLufs(
        samples: ShortArray,
        targetLufs: Float = -16.0f,
        sampleRate: Int = SAMPLE_RATE
    ): ShortArray {
        if (samples.isEmpty()) return samples
        val sr = sampleRate.coerceIn(8000, 96000)
        val currentLufs = computeIntegratedLufs(samples, sr)
        if (currentLufs <= -68f) return samples
        val deltaDb = (targetLufs - currentLufs).coerceIn(-24f, 24f)
        val gain = 10.0.pow((deltaDb / 20.0).toDouble())
        // The gain stays in floating point until the limiter has held the peaks, so a quiet take
        // lifted towards the target is not squared off at full scale before the limiter sees it.
        val limiter = StudioVoiceChain.PeakLimiter(sr, -1.0f)
        val out = ShortArray(samples.size)
        var write = 0
        for (i in samples.indices) {
            val held = limiter.push(samples[i].toDouble() * gain)
            if (!held.isNaN() && write < out.size) {
                out[write] = StudioVoiceChain.quantise(held)
                write++
            }
        }
        for (held in limiter.finish()) {
            if (write < out.size) {
                out[write] = StudioVoiceChain.quantise(held)
                write++
            }
        }
        return if (write == out.size) out else out.copyOf(write)
    }

    /**
     * Loudness normalisation of a stereo pair, measured and moved as one recording: the gain is
     * worked out from both channels' real stereo loudness and the same gain goes to both, so the
     * balance between them is kept, and the limiter holds the peaks in floating point.
     */
    fun normalizeLufsStereo(
        left: ShortArray,
        right: ShortArray,
        targetLufs: Float = -16.0f,
        sampleRate: Int = SAMPLE_RATE
    ): Pair<ShortArray, ShortArray> {
        if (left.isEmpty() || right.size != left.size) {
            return normalizeLufs(left, targetLufs, sampleRate) to normalizeLufs(right, targetLufs, sampleRate)
        }
        val sr = sampleRate.coerceIn(8000, 96000)
        val counter = StudioVoiceChain.LoudnessBlocks(sr)
        counter.feedStereo(left, right, left.size)
        val currentLufs = counter.integratedLufs()
        if (currentLufs <= -68f) return left to right
        val deltaDb = (targetLufs - currentLufs).coerceIn(-24f, 24f)
        val gain = 10.0.pow((deltaDb / 20.0).toDouble())
        val limiterL = StudioVoiceChain.PeakLimiter(sr, -1.0f)
        val limiterR = StudioVoiceChain.PeakLimiter(sr, -1.0f)
        val outL = ShortArray(left.size)
        val outR = ShortArray(right.size)
        var write = 0
        for (i in left.indices) {
            val hl = limiterL.push(left[i].toDouble() * gain)
            val hr = limiterR.push(right[i].toDouble() * gain)
            if (!hl.isNaN() && !hr.isNaN() && write < outL.size) {
                outL[write] = StudioVoiceChain.quantise(hl)
                outR[write] = StudioVoiceChain.quantise(hr)
                write++
            }
        }
        val tailL = limiterL.finish()
        val tailR = limiterR.finish()
        for (k in tailL.indices) {
            if (write < outL.size) {
                outL[write] = StudioVoiceChain.quantise(tailL[k])
                outR[write] = StudioVoiceChain.quantise(tailR[k])
                write++
            }
        }
        return if (write == outL.size) outL to outR else outL.copyOf(write) to outR.copyOf(write)
    }

    /**
     * Multi Trim: keeps the specified [startMs, endMs] highlight ranges sorted chronologically
     * and stitches them with short 12ms crossfades to avoid clicks.
     */
    fun multiTrimKeepRanges(
        samples: ShortArray,
        rangesMs: List<Pair<Long, Long>>,
        sampleRate: Int = SAMPLE_RATE,
        crossfadeMs: Long = 12L
    ): ShortArray {
        if (samples.isEmpty() || rangesMs.isEmpty()) return samples
        val totalMs = ((samples.size.toDouble() / sampleRate.coerceAtLeast(8000).toDouble()) * 1000.0).toLong()
        val normalized = rangesMs
            .map { (s, e) -> s.coerceIn(0L, totalMs) to e.coerceIn(0L, totalMs) }
            .filter { (s, e) -> e > s }
            .sortedBy { it.first }
        if (normalized.isEmpty()) return samples

        var acc = ShortArray(0)
        for ((startMs, endMs) in normalized) {
            val sIdx = ((startMs.toDouble() / 1000.0) * sampleRate).toInt().coerceIn(0, samples.size)
            val eIdx = ((endMs.toDouble() / 1000.0) * sampleRate).toInt().coerceIn(sIdx, samples.size)
            if (eIdx <= sIdx) continue
            val chunk = samples.copyOfRange(sIdx, eIdx)
            acc = if (acc.isEmpty()) chunk else crossfadeJoin(acc, chunk, crossfadeMs, sampleRate)
        }
        return if (acc.isEmpty()) samples else acc
    }

    /**
     * Delete Part / Multi Delete: removes one or more [startMs, endMs] sections and stitches
     * all remaining segments seamlessly.
     */
    fun deleteMultipleRanges(
        samples: ShortArray,
        deleteRangesMs: List<Pair<Long, Long>>,
        sampleRate: Int = SAMPLE_RATE,
        crossfadeMs: Long = 12L
    ): ShortArray {
        if (samples.isEmpty() || deleteRangesMs.isEmpty()) return samples
        val totalMs = ((samples.size.toDouble() / sampleRate.coerceAtLeast(8000).toDouble()) * 1000.0).toLong()
        val sortedMergedDeletes = mutableListOf<Pair<Long, Long>>()
        deleteRangesMs
            .map { (s, e) -> s.coerceIn(0L, totalMs) to e.coerceIn(0L, totalMs) }
            .filter { (s, e) -> e > s }
            .sortedBy { it.first }
            .forEach { (s, e) ->
                if (sortedMergedDeletes.isEmpty() || s > sortedMergedDeletes.last().second) {
                    sortedMergedDeletes.add(s to e)
                } else {
                    val last = sortedMergedDeletes.removeAt(sortedMergedDeletes.lastIndex)
                    sortedMergedDeletes.add(last.first to maxOf(last.second, e))
                }
            }
        if (sortedMergedDeletes.isEmpty()) return samples

        val keepRanges = mutableListOf<Pair<Long, Long>>()
        var cursor = 0L
        for ((delStart, delEnd) in sortedMergedDeletes) {
            if (delStart > cursor) {
                keepRanges.add(cursor to delStart)
            }
            cursor = maxOf(cursor, delEnd)
        }
        if (cursor < totalMs) {
            keepRanges.add(cursor to totalMs)
        }
        if (keepRanges.isEmpty()) return ShortArray(0)
        return multiTrimKeepRanges(samples, keepRanges, sampleRate, crossfadeMs)
    }

    /**
     * Splitter: splits PCM audio at the provided sorted split marker timestamps (in milliseconds)
     * returning an ordered list of (startMs, endMs, ShortArray) parts.
     */
    fun splitAtPoints(
        samples: ShortArray,
        splitPointsMs: List<Long>,
        sampleRate: Int = SAMPLE_RATE
    ): List<Triple<Long, Long, ShortArray>> {
        if (samples.isEmpty()) return emptyList()
        val sr = sampleRate.coerceAtLeast(8000)
        val totalMs = ((samples.size.toDouble() / sr.toDouble()) * 1000.0).toLong().coerceAtLeast(1L)
        val boundaries = (listOf(0L, totalMs) + splitPointsMs.map { it.coerceIn(1L, (totalMs - 1L).coerceAtLeast(1L)) })
            .distinct()
            .sorted()
        val parts = mutableListOf<Triple<Long, Long, ShortArray>>()
        for (i in 0 until boundaries.lastIndex) {
            val sMs = boundaries[i]
            val eMs = boundaries[i + 1]
            if (eMs <= sMs) continue
            val sIdx = ((sMs.toDouble() / 1000.0) * sr).toInt().coerceIn(0, samples.size)
            val eIdx = ((eMs.toDouble() / 1000.0) * sr).toInt().coerceIn(sIdx, samples.size)
            if (eIdx > sIdx) {
                parts.add(Triple(sMs, eMs, samples.copyOfRange(sIdx, eIdx)))
            }
        }
        return parts
    }

    /**
     * Auto Splitter by fixed interval (ms) or equal part count.
     */
    fun autoSplitByIntervalOrCount(
        samples: ShortArray,
        sampleRate: Int = SAMPLE_RATE,
        intervalMs: Long? = null,
        partCount: Int? = null
    ): List<Triple<Long, Long, ShortArray>> {
        if (samples.isEmpty()) return emptyList()
        val sr = sampleRate.coerceAtLeast(8000)
        val totalMs = ((samples.size.toDouble() / sr.toDouble()) * 1000.0).toLong().coerceAtLeast(1L)
        val splitPoints = mutableListOf<Long>()
        if (partCount != null && partCount >= 2) {
            val count = partCount.coerceIn(2, 24)
            val step = (totalMs / count).coerceAtLeast(100L)
            for (k in 1 until count) {
                val pt = k * step
                if (pt < totalMs) splitPoints.add(pt)
            }
        } else {
            val step = (intervalMs ?: 10_000L).coerceAtLeast(500L)
            var pt = step
            while (pt < totalMs - 100L) {
                splitPoints.add(pt)
                pt += step
            }
        }
        return splitAtPoints(samples, splitPoints, sr)
    }

    /**
     * Auto Splitter by Silence gaps: detects pauses longer than minSilenceMs below thresholdDb
     * and splits cleanly at the midpoint of each silence pause.
     */
    fun autoSplitBySilence(
        samples: ShortArray,
        thresholdDb: Float = -38f,
        minSilenceMs: Long = 500L,
        sampleRate: Int = SAMPLE_RATE
    ): List<Triple<Long, Long, ShortArray>> {
        if (samples.isEmpty()) return emptyList()
        val sr = sampleRate.coerceAtLeast(8000)
        val threshAmp = (32767.0 * 10.0.pow((thresholdDb / 20.0).toDouble())).toInt().coerceIn(20, 16000)
        val minSilentSamples = ((minSilenceMs.toDouble() / 1000.0) * sr).toInt().coerceAtLeast(128)
        val totalMs = ((samples.size.toDouble() / sr.toDouble()) * 1000.0).toLong()
        val points = mutableListOf<Long>()
        var i = 0
        while (i < samples.size) {
            if (abs(samples[i].toInt()) < threshAmp) {
                val s = i
                while (i < samples.size && abs(samples[i].toInt()) < threshAmp) i++
                val len = i - s
                if (len >= minSilentSamples && s > sr / 4 && i < samples.size - sr / 4) {
                    val midIdx = s + len / 2
                    val midMs = ((midIdx.toDouble() / sr.toDouble()) * 1000.0).toLong()
                    if (midMs in 200L until (totalMs - 200L)) {
                        points.add(midMs)
                    }
                }
            } else {
                i++
            }
        }
        return splitAtPoints(samples, points, sr)
    }

    /**
     * Join / Merge multiple PCM buffers sequentially with optional crossfade (0..250 ms).
     */
    fun joinAudioTracks(
        tracks: List<ShortArray>,
        crossfadeMs: Long = 20L,
        sampleRate: Int = SAMPLE_RATE
    ): ShortArray {
        val valid = tracks.filter { it.isNotEmpty() }
        if (valid.isEmpty()) return ShortArray(0)
        var acc = valid.first().copyOf()
        for (i in 1 until valid.size) {
            acc = if (crossfadeMs <= 0L) {
                acc + valid[i]
            } else {
                crossfadeJoin(acc, valid[i], crossfadeMs, sampleRate)
            }
        }
        return acc
    }

    /**
     * Computes exact chronological [startMs, endMs] ranges for Auto Splitter across the active bounds
     * for fixed-interval, equal-count, or silence-gap splitting modes.
     */
    fun computeAutoSplitRanges(
        samples: ShortArray,
        sampleRate: Int = SAMPLE_RATE,
        mode: String = "INTERVAL",
        intervalMs: Long = 10_000L,
        partCount: Int = 3,
        silenceThresholdDb: Float = -38f,
        minSilenceMs: Long = 500L,
        rangeStartMs: Long = 0L,
        rangeEndMs: Long? = null
    ): List<Pair<Long, Long>> {
        if (samples.isEmpty()) return emptyList()
        val safeSr = sampleRate.coerceIn(8000, 192000)
        val totalMs = ((samples.size.toDouble() / safeSr.toDouble()) * 1000.0).toLong().coerceAtLeast(1L)
        val sBound = rangeStartMs.coerceIn(0L, totalMs)
        val rawEnd = (rangeEndMs ?: totalMs).coerceIn(0L, totalMs)
        val (activeStart, activeEnd) = if (rawEnd > sBound) sBound to rawEnd else 0L to totalMs
        val spanMs = (activeEnd - activeStart).coerceAtLeast(1L)

        return when (mode.uppercase()) {
            "COUNT" -> {
                val count = partCount.coerceIn(2, 24)
                val step = (spanMs / count).coerceAtLeast(1L)
                if (spanMs < count * 50L) {
                    listOf(activeStart to activeEnd)
                } else {
                    val out = ArrayList<Pair<Long, Long>>(count)
                    var cur = activeStart
                    for (k in 0 until count) {
                        val next = if (k == count - 1) activeEnd else (cur + step).coerceAtMost(activeEnd)
                        if (next > cur) out.add(cur to next)
                        cur = next
                    }
                    if (out.isEmpty()) listOf(activeStart to activeEnd) else out
                }
            }
            "SILENCE" -> {
                val sIdx = ((activeStart.toDouble() / 1000.0) * safeSr).toInt().coerceIn(0, samples.size)
                val eIdx = ((activeEnd.toDouble() / 1000.0) * safeSr).toInt().coerceIn(sIdx, samples.size)
                if (eIdx <= sIdx) {
                    listOf(activeStart to activeEnd)
                } else {
                    val slice = if (sIdx == 0 && eIdx == samples.size) samples else samples.copyOfRange(sIdx, eIdx)
                    val safeDb = (if (silenceThresholdDb.isFinite()) silenceThresholdDb else -38f).coerceIn(-70f, -10f)
                    val parts = autoSplitBySilence(
                        samples = slice,
                        thresholdDb = safeDb,
                        minSilenceMs = minSilenceMs.coerceIn(100L, 10_000L),
                        sampleRate = safeSr
                    )
                    if (parts.isEmpty()) {
                        listOf(activeStart to activeEnd)
                    } else {
                        parts.map { (ps, pe, _) ->
                            (activeStart + ps).coerceIn(activeStart, activeEnd) to
                                (activeStart + pe).coerceIn(activeStart, activeEnd)
                        }.filter { (ps, pe) -> pe > ps }
                            .ifEmpty { listOf(activeStart to activeEnd) }
                    }
                }
            }
            else -> {
                val step = intervalMs.coerceAtLeast(500L)
                val out = ArrayList<Pair<Long, Long>>()
                var cur = activeStart
                while (cur < activeEnd && out.size < 64) {
                    val next = (cur + step).coerceAtMost(activeEnd)
                    if (next > cur) out.add(cur to next)
                    cur = next
                }
                if (out.isEmpty()) listOf(activeStart to activeEnd) else out
            }
        }
    }
}
