package com.example.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

class LiveEffectChain(private val spec: Spec = Spec()) : StreamingAudioFile.BlockTransform {
    companion object {
        /**
         * A live chain built from the mastering panel's settings, carrying only the parts he has
         * actually changed. The panel's defaults are not neutral (a gate at minus 42 and a
         * compressor at minus 16), so handing them over untouched would gate and compress every
         * recording the moment live adjust switched on. Anything still at its default stays off.
         */
        fun fromStudioDsp(cfg: StudioDspConfig): Spec {
            val base = StudioDspConfig()
            val eqChanged = cfg.paramLowShelfDb != base.paramLowShelfDb ||
                cfg.paramLowMidDb != base.paramLowMidDb ||
                cfg.paramHighMidDb != base.paramHighMidDb ||
                cfg.paramHighShelfDb != base.paramHighShelfDb
            val compChanged = cfg.compThresholdDb != base.compThresholdDb ||
                cfg.compRatio != base.compRatio ||
                cfg.compMakeupDb != base.compMakeupDb
            val gateChanged = cfg.gateThresholdDb != base.gateThresholdDb ||
                cfg.gateRangeDb != base.gateRangeDb
            return Spec(
                eqEnabled = eqChanged,
                eqLowShelfDb = if (eqChanged) cfg.paramLowShelfDb else 0f,
                eqLowMidDb = if (eqChanged) cfg.paramLowMidDb else 0f,
                eqHighMidDb = if (eqChanged) cfg.paramHighMidDb else 0f,
                eqHighShelfDb = if (eqChanged) cfg.paramHighShelfDb else 0f,
                compressorEnabled = compChanged,
                compressorThresholdDb = cfg.compThresholdDb,
                compressorRatio = cfg.compRatio,
                compressorMakeupGainDb = cfg.compMakeupDb,
                gateEnabled = gateChanged,
                gateThresholdDb = cfg.gateThresholdDb,
                gateRangeDb = cfg.gateRangeDb
            )
        }
    }



    data class Spec(
        // 4-band EQ (mapped to StudioAudioProcessor 7-band ladder like StudioMasteringDspEngine)
        val eqEnabled: Boolean = false,
        val eqLowShelfDb: Float = 0f,
        val eqLowMidDb: Float = 0f,
        val eqHighMidDb: Float = 0f,
        val eqHighShelfDb: Float = 0f,

        // Noise gate (matches StudioMasteringDspEngine.applyGateWithRange)
        val gateEnabled: Boolean = false,
        val gateThresholdDb: Float = -42f,
        val gateRangeDb: Float = -36f,

        // Compressor (matches StudioAudioProcessor.applyCompressor)
        val compressorEnabled: Boolean = false,
        val compressorThresholdDb: Float = -12f,
        val compressorRatio: Float = 4f,
        val compressorMakeupGainDb: Float = 3f,
        val compressorPeakLimiter: Boolean = false,

        // Overdrive / Distortion (matches StudioAudioProcessor.applyDistortion)
        val overdriveEnabled: Boolean = false,
        val overdriveDrive: Float = 2.5f,
        val overdriveTone: Float = 0.6f,

        // Echo / Delay (matches StudioMasteringDspEngine.applyStereoDelay)
        val echoEnabled: Boolean = false,
        val echoDelayMs: Long = 320L,
        val echoFeedback: Float = 0.35f,
        val echoMix: Float = 0.4f,

        // Peak Limiter (matches StudioAudioProcessor.applyTruePeakLimiterInPlace)
        val limiterEnabled: Boolean = false,
        val limiterCeilingDb: Float = -1.0f
    )

    // Precomputed EQ gains
    private val eqActive = spec.eqEnabled && (
        spec.eqLowShelfDb != 0f ||
            spec.eqLowMidDb != 0f ||
            spec.eqHighMidDb != 0f ||
            spec.eqHighShelfDb != 0f
        )
    private val gSub = (10f.pow(spec.eqLowShelfDb / 20f) + 10f.pow(((spec.eqLowShelfDb + spec.eqLowMidDb) * 0.5f) / 20f)) * 0.5f
    private val gLow = 10f.pow(spec.eqLowMidDb / 20f)
    private val gMid = 1f
    private val gHighMid = 10f.pow(spec.eqHighMidDb / 20f)
    private val gHigh = 10f.pow(((spec.eqHighMidDb + spec.eqHighShelfDb) * 0.5f) / 20f)
    private val gAir = 10f.pow(spec.eqHighShelfDb / 20f)

    // Precomputed gate constants
    private val gateThresh = 10.0.pow(spec.gateThresholdDb.coerceIn(-70f, -6f) / 20.0).toFloat() * 32767f
    private val gateFloorGain = 10.0.pow(spec.gateRangeDb.coerceIn(-60f, 0f) / 20.0).toFloat()

    // Precomputed compressor constants
    private val compRatio = spec.compressorRatio.coerceAtLeast(1.0f)
    private val compThresh = 10.0.pow(spec.compressorThresholdDb / 20.0).toFloat() * 32767f
    private val compMakeup = 10.0.pow(spec.compressorMakeupGainDb / 20.0).toFloat()

    // Precomputed overdrive constants
    private val driveGain = spec.overdriveDrive.coerceIn(1.0f, 10.0f)
    private val toneFilter = spec.overdriveTone.coerceIn(0.1f, 0.95f)

    // Precomputed echo constants
    private val echoFb = spec.echoFeedback.coerceIn(0f, 0.85f)
    private val echoWet = spec.echoMix.coerceIn(0f, 1f)

    // Precomputed limiter constants
    private val limitMax = (32767f * 10.0.pow(spec.limiterCeilingDb / 20.0)).toFloat().coerceIn(1000f, 32767f)
    private val limitKneeStart = limitMax * 0.90f
    private val limitKneeRange = (limitMax - limitKneeStart).coerceAtLeast(1f)
    private val twoOverPi = (2.0 / PI).toFloat()

    // Persistent cross-block filter state
    private var sLow = 0f
    private var sMidLow = 0f
    private var sMid = 0f
    private var sMidHigh = 0f
    private var sHigh = 0f

    private var gateEnv = 0f
    private var gateGain = 1f

    private var compEnv = 0f

    private var overdriveLp = 0f

    private var echoBuffer: FloatArray? = null
    private var echoWriteIdx = 0
    private var echoRate = -1

    fun reset() {
        sLow = 0f
        sMidLow = 0f
        sMid = 0f
        sMidHigh = 0f
        sHigh = 0f
        gateEnv = 0f
        gateGain = 1f
        compEnv = 0f
        overdriveLp = 0f
        echoBuffer?.fill(0f)
        echoWriteIdx = 0
    }

    override fun process(buf: ShortArray, count: Int, rate: Int) {
        val safeRate = rate.coerceIn(8000, 96000)
        val echoBuf: FloatArray? = if (spec.echoEnabled) {
            ensureEchoBuffer(safeRate)
        } else {
            null
        }
        val echoLen = echoBuf?.size ?: 0
        var writeIdx = echoWriteIdx

        var i = 0
        while (i < count) {
            var x = buf[i].toFloat()

            // 1. 4-band EQ (matches StudioMasteringDspEngine ladder)
            if (eqActive) {
                sLow += 0.015f * (x - sLow)
                sMidLow += 0.06f * (x - sMidLow)
                sMid += 0.15f * (x - sMid)
                sMidHigh += 0.35f * (x - sMidHigh)
                sHigh += 0.65f * (x - sHigh)

                val bandSub = sLow
                val bandLow = sMidLow - sLow
                val bandMid = sMid - sMidLow
                val bandHighMid = sMidHigh - sMid
                val bandHigh = sHigh - sMidHigh
                val bandAir = x - sHigh

                x = (bandSub * gSub) +
                    (bandLow * gLow) +
                    (bandMid * gMid) +
                    (bandHighMid * gHighMid) +
                    (bandHigh * gHigh) +
                    (bandAir * gAir)
                if (x > 32767f) x = 32767f else if (x < -32767f) x = -32767f
            }

            // 2. Noise gate
            if (spec.gateEnabled) {
                val a = abs(x)
                gateEnv = if (a > gateEnv) gateEnv * 0.85f + a * 0.15f else gateEnv * 0.995f + a * 0.005f
                val target = if (gateEnv >= gateThresh) 1f else gateFloorGain
                gateGain += (target - gateGain) * if (target > gateGain) 0.1f else 0.005f
                x *= gateGain
            }

            // 3. Dynamics compressor
            if (spec.compressorEnabled) {
                val absS = abs(x)
                compEnv = if (absS > compEnv) {
                    compEnv * 0.9f + absS * 0.1f
                } else {
                    compEnv * 0.999f + absS * 0.001f
                }
                var gain = 1.0f
                if (compEnv > compThresh) {
                    val excess = compEnv - compThresh
                    val targetLevel = compThresh + (excess / compRatio)
                    gain = targetLevel / compEnv
                }
                x = x * gain * compMakeup
                if (spec.compressorPeakLimiter && abs(x) > 32000f) {
                    x = (atan(x / 32000f) * 32000f)
                }
                if (x > 32767f) x = 32767f else if (x < -32767f) x = -32767f
            }

            // 4. Overdrive / Distortion
            if (spec.overdriveEnabled) {
                val norm = (x / 32767f) * driveGain
                val saturated = (atan(norm * 1.8) / 1.15).toFloat().coerceIn(-1.0f, 1.0f)
                overdriveLp += toneFilter * (saturated - overdriveLp)
                x = (overdriveLp * 31500f).coerceIn(-32767f, 32767f)
            }

            // 5. Echo / Delay
            if (echoBuf != null && echoLen > 0) {
                val delayed = echoBuf[writeIdx]
                echoBuf[writeIdx] = x + delayed * echoFb
                writeIdx++
                if (writeIdx >= echoLen) writeIdx = 0
                x = (x * (1f - echoWet * 0.4f) + delayed * echoWet).coerceIn(-32767f, 32767f)
            }

            // 6. True-peak brickwall limiter
            if (spec.limiterEnabled) {
                val absVal = abs(x)
                if (absVal > limitKneeStart) {
                    val excess = absVal - limitKneeStart
                    val compressed = limitKneeStart + limitKneeRange * (atan(excess / limitKneeRange) * twoOverPi)
                    x = if (x > 0f) compressed else -compressed
                }
            }

            val clamped = x.roundToInt().coerceIn(-32767, 32767)
            buf[i] = clamped.toShort()
            i++
        }

        echoWriteIdx = writeIdx
    }

    private fun ensureEchoBuffer(rate: Int): FloatArray {
        val existing = echoBuffer
        if (existing != null && echoRate == rate) return existing
        val delaySamples = ((spec.echoDelayMs.coerceIn(10L, 2000L) / 1000.0) * rate).toInt().coerceAtLeast(1)
        val created = FloatArray(delaySamples)
        echoBuffer = created
        echoWriteIdx = 0
        echoRate = rate
        return created
    }
}

/**
 * The room reverb as a block transform, with the two allpass diffusers the whole-array version has.
 *
 * The four combs and both diffusers keep their delay lines from one slice of audio to the next, so
 * the tail of one slice is the input of the next: a slice boundary cannot be heard, the result
 * matches the whole-array version sample for sample, and a recording of any length can be run a
 * chunk at a time without a join. Without the diffusers the tail was four bare echoes and it rang;
 * they are part of this transform now, so a short recording and a long one sound the same.
 */
class ReverbBlockTransform(
    private val roomSize: Float = 0.5f,
    private val damping: Float = 0.4f,
    private val mix: Float = 0.35f
) : StreamingAudioFile.BlockTransform {

    private val fb = (0.62f + roomSize.coerceIn(0f, 1f) * 0.24f).coerceIn(0.3f, 0.88f)
    private val damp = damping.coerceIn(0.05f, 0.92f)
    private val wet = mix.coerceIn(0f, 1f)

    private var combBuffers: Array<FloatArray>? = null
    private val combIndices = IntArray(4)
    private val combLp = FloatArray(4)
    private var ap1: FloatArray? = null
    private var ap2: FloatArray? = null
    private var ap1i = 0
    private var ap2i = 0
    private var initRate = -1

    override fun process(buf: ShortArray, count: Int, sampleRate: Int) {
        val sr = sampleRate.coerceIn(8000, 96000)
        val combs = ensureCombs(sr)
        val diffuser1 = ap1!!
        val diffuser2 = ap2!!
        val apG = 0.5f
        var i = 0
        while (i < count) {
            val dry = buf[i].toFloat()
            var wetSum = 0f
            var c = 0
            while (c < 4) {
                val cb = combs[c]
                val idx = combIndices[c]
                val delayed = cb[idx]
                combLp[c] = delayed * (1f - damp) + combLp[c] * damp
                cb[idx] = dry + combLp[c] * fb
                var nextIdx = idx + 1
                if (nextIdx >= cb.size) nextIdx = 0
                combIndices[c] = nextIdx
                wetSum += delayed
                c++
            }
            var rev = wetSum * 0.25f

            val d1 = diffuser1[ap1i]
            val y1 = -rev * apG + d1
            diffuser1[ap1i] = rev + d1 * apG
            ap1i++
            if (ap1i >= diffuser1.size) ap1i = 0

            val d2 = diffuser2[ap2i]
            val y2 = -y1 * apG + d2
            diffuser2[ap2i] = y1 + d2 * apG
            ap2i++
            if (ap2i >= diffuser2.size) ap2i = 0

            rev = y2
            val mixed = dry * (1f - wet) + rev * wet
            buf[i] = mixed.roundToInt().coerceIn(-32767, 32767).toShort()
            i++
        }
    }

    private fun ensureCombs(sr: Int): Array<FloatArray> {
        val existing = combBuffers
        if (existing != null && initRate == sr) return existing
        val scale = (sr / 44100.0) * (0.45 + roomSize.coerceIn(0.05f, 1.0f) * 0.85)
        val created = arrayOf(
            FloatArray((1116 * scale).toInt().coerceAtLeast(16)),
            FloatArray((1188 * scale).toInt().coerceAtLeast(24)),
            FloatArray((1277 * scale).toInt().coerceAtLeast(32)),
            FloatArray((1356 * scale).toInt().coerceAtLeast(40))
        )
        combBuffers = created
        combIndices.fill(0)
        combLp.fill(0f)
        ap1 = FloatArray((225 * scale).toInt().coerceAtLeast(8))
        ap2 = FloatArray((556 * scale).toInt().coerceAtLeast(16))
        ap1i = 0
        ap2i = 0
        initRate = sr
        return created
    }
}

class FlangerBlockTransform(
    private val rateHz: Float = 0.5f,
    private val depthMs: Float = 3.0f,
    private val feedback: Float = 0.4f,
    private val mix: Float = 0.5f
) : StreamingAudioFile.BlockTransform {

    private val clampedFb = feedback.coerceIn(0f, 0.85f)
    private var delayBuffer: FloatArray? = null
    private var writePos = 0
    private var lfoPhase = 0.0
    private var initRate = -1

    override fun process(buf: ShortArray, count: Int, sampleRate: Int) {
        val sr = sampleRate.coerceAtLeast(8000)
        val delay = ensureBuffer(sr)
        val maxDelay = delay.size
        val lfoInc = 2.0 * PI * rateHz / sr
        val maxDelayF = (maxDelay - 2).toFloat()

        var i = 0
        while (i < count) {
            val inSample = buf[i].toFloat()
            val currentDelayMs = 1.0 + (depthMs * 0.5 * (1.0 + sin(lfoPhase)))
            val delaySamples = (currentDelayMs * sr / 1000.0).toFloat().coerceIn(1f, maxDelayF)
            lfoPhase += lfoInc

            val intDelay = delaySamples.toInt()
            val frac = delaySamples - intDelay
            var readPos0 = writePos - intDelay
            if (readPos0 < 0) readPos0 += maxDelay
            var readPos1 = readPos0 - 1
            if (readPos1 < 0) readPos1 += maxDelay

            val delayed = (delay[readPos0] * (1f - frac)) + (delay[readPos1] * frac)
            val wet = inSample * (1f - mix) + delayed * mix
            buf[i] = wet.toInt().coerceIn(-32767, 32767).toShort()

            delay[writePos] = inSample + (delayed * clampedFb)
            writePos++
            if (writePos >= maxDelay) writePos = 0
            i++
        }
    }

    private fun ensureBuffer(sr: Int): FloatArray {
        val existing = delayBuffer
        if (existing != null && initRate == sr) return existing
        val maxDelay = ((depthMs + 2.0f) * sr / 1000f).toInt().coerceAtLeast(10)
        val created = FloatArray(maxDelay)
        delayBuffer = created
        writePos = 0
        lfoPhase = 0.0
        initRate = sr
        return created
    }
}

class ChorusBlockTransform(
    private val rateHz: Float = 1.2f,
    private val depthMs: Float = 6.0f,
    private val mix: Float = 0.45f
) : StreamingAudioFile.BlockTransform {

    private var delayBuffer: FloatArray? = null
    private var writePos = 0
    private var phase1 = 0.0
    private var phase2 = PI * 0.5
    private var initRate = -1

    override fun process(buf: ShortArray, count: Int, sampleRate: Int) {
        val sr = sampleRate.coerceAtLeast(8000)
        val delay = ensureBuffer(sr)
        val maxDelay = delay.size
        val lfoInc1 = 2.0 * PI * rateHz / sr
        val lfoInc2 = 2.0 * PI * (rateHz * 1.35) / sr

        var i = 0
        while (i < count) {
            val inSample = buf[i].toFloat()
            val d1 = 8.0 + (depthMs * sin(phase1))
            val d2 = 12.0 + (depthMs * 0.8 * sin(phase2))
            phase1 += lfoInc1
            phase2 += lfoInc2

            val s1 = (d1 * sr / 1000.0).toInt().coerceIn(1, maxDelay - 1)
            val s2 = (d2 * sr / 1000.0).toInt().coerceIn(1, maxDelay - 1)

            var r1 = writePos - s1
            if (r1 < 0) r1 += maxDelay
            var r2 = writePos - s2
            if (r2 < 0) r2 += maxDelay

            val chorusVoice = (delay[r1] + delay[r2]) * 0.5f
            val out = (inSample * (1f - mix)) + (chorusVoice * mix)
            buf[i] = out.toInt().coerceIn(-32767, 32767).toShort()

            delay[writePos] = inSample
            writePos++
            if (writePos >= maxDelay) writePos = 0
            i++
        }
    }

    private fun ensureBuffer(sr: Int): FloatArray {
        val existing = delayBuffer
        if (existing != null && initRate == sr) return existing
        val maxDelay = ((depthMs + 10f) * sr / 1000f).toInt().coerceAtLeast(20)
        val created = FloatArray(maxDelay)
        delayBuffer = created
        writePos = 0
        phase1 = 0.0
        phase2 = PI * 0.5
        initRate = sr
        return created
    }
}

class DeClickBlockTransform(
    private val sensitivityThreshold: Int = 4200
) : StreamingAudioFile.BlockTransform {

    private var w0 = 0
    private var w1 = 0
    private var w2 = 0
    private var w3 = 0
    private var seen = 0

    override fun process(buf: ShortArray, count: Int, sampleRate: Int) {
        var i = 0
        while (i < count) {
            val e = buf[i].toInt()
            val out = if (seen >= 4) {
                val predicted = (w1 + w3) / 2
                val diff = abs(w2 - predicted)
                val stepBefore = abs(w2 - w1)
                val stepAfter = abs(w3 - w2)
                val backgroundSlope = abs(w1 - w0) + abs(e - w3)
                if (diff > sensitivityThreshold && (stepBefore + stepAfter) > (backgroundSlope * 2 + 3000)) {
                    predicted.coerceIn(-32767, 32767)
                } else {
                    w2
                }
            } else if (seen >= 2) {
                w2
            } else {
                0
            }

            w0 = w1
            w1 = w2
            w2 = w3
            w3 = e
            if (seen < 4) seen++

            buf[i] = out.toShort()
            i++
        }
    }
}

class SingleBandParametricEqBlockTransform(
    private val centerHz: Float = 1000f,
    private val q: Float = 1.4f,
    private val gainDb: Float = 0f
) : StreamingAudioFile.BlockTransform {

    private val bypass = abs(gainDb) < 0.05f
    private var nb0 = 1.0
    private var nb1 = 0.0
    private var nb2 = 0.0
    private var na1 = 0.0
    private var na2 = 0.0
    private var initRate = -1

    private var x1 = 0.0
    private var x2 = 0.0
    private var y1 = 0.0
    private var y2 = 0.0

    override fun process(buf: ShortArray, count: Int, sampleRate: Int) {
        if (bypass) return
        val sr = sampleRate.coerceAtLeast(8000)
        if (initRate != sr) configure(sr)

        var i = 0
        while (i < count) {
            val x0 = buf[i].toDouble()
            val y0 = nb0 * x0 + nb1 * x1 + nb2 * x2 - na1 * y1 - na2 * y2
            x2 = x1
            x1 = x0
            y2 = y1
            y1 = y0
            buf[i] = y0.roundToInt().coerceIn(-32767, 32767).toShort()
            i++
        }
    }

    private fun configure(sr: Int) {
        val srD = sr.toDouble()
        val freq = centerHz.coerceIn(40f, (srD * 0.45).toFloat()).toDouble()
        val safeQ = q.coerceIn(0.3f, 8.0f).toDouble()
        val aGain = 10.0.pow(gainDb.coerceIn(-18f, 18f) / 40.0)
        val w0 = 2.0 * PI * freq / srD
        val alpha = sin(w0) / (2.0 * safeQ)
        val cosW0 = cos(w0)

        val b0 = 1.0 + alpha * aGain
        val b1 = -2.0 * cosW0
        val b2 = 1.0 - alpha * aGain
        val a0 = 1.0 + alpha / aGain
        val a1 = -2.0 * cosW0
        val a2 = 1.0 - alpha / aGain

        nb0 = b0 / a0
        nb1 = b1 / a0
        nb2 = b2 / a0
        na1 = a1 / a0
        na2 = a2 / a0
        initRate = sr
    }
}

/**
 * The seven band graphic equalizer as a block transform, band for band the one apply7BandEq runs:
 * a peaking filter at each of the seven centres, with its memory carried from slice to slice, so a
 * slice boundary cannot be heard and the result matches the whole-array version exactly.
 */
class Eq7BandBlockTransform(
    private val b60: Float,
    private val b150: Float,
    private val b400: Float,
    private val b1k: Float,
    private val b2_5k: Float,
    private val b6k: Float,
    private val b15k: Float
) : StreamingAudioFile.BlockTransform {

    private val stages = arrayOf(
        PeakingStage(SEVEN_BAND_CENTRES[0], b60),
        PeakingStage(SEVEN_BAND_CENTRES[1], b150),
        PeakingStage(SEVEN_BAND_CENTRES[2], b400),
        PeakingStage(SEVEN_BAND_CENTRES[3], b1k),
        PeakingStage(SEVEN_BAND_CENTRES[4], b2_5k),
        PeakingStage(SEVEN_BAND_CENTRES[5], b6k),
        PeakingStage(SEVEN_BAND_CENTRES[6], b15k)
    )

    override fun process(buf: ShortArray, count: Int, sampleRate: Int) {
        val sr = sampleRate.coerceIn(8000, 96000).toDouble()
        for (stage in stages) stage.configure(sr)
        var i = 0
        while (i < count) {
            var x = buf[i].toDouble()
            for (stage in stages) x = stage.process(x)
            buf[i] = x.roundToInt().coerceIn(-32767, 32767).toShort()
            i++
        }
    }
}
