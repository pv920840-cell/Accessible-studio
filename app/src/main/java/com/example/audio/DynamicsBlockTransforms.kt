package com.example.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * The dynamics tools, as block transforms.
 *
 * A compressor, a gate, a limiter, a de-esser, a transient shaper and a maximizer all work one
 * sample at a time from an envelope they carry: that is exactly what a slice boundary needs, so
 * each of these keeps its envelope, its filter memory and its gain from one slice to the next. The
 * result is the same as the whole-array version, the slices can be counted, and the workspace can
 * say how far along the work is in percent instead of counting seconds. The same slices are what
 * let the tool run on a recording of any length.
 *
 * The numbers are the ones already in StudioMasteringDspEngine and StudioAudioProcessor, line for
 * line, so a recording sounds exactly as it does today.
 */

/** The three band compressor: low, mid and high, each with its own envelope and threshold. */
class MultibandCompressorBlockTransform(
    lowCompDb: Float,
    midCompDb: Float,
    highCompDb: Float,
    ratio: Float
) : StreamingAudioFile.BlockTransform {

    private val tL = 10.0.pow(lowCompDb / 20.0).toFloat() * 32767f
    private val tM = 10.0.pow(midCompDb / 20.0).toFloat() * 32767f
    private val tH = 10.0.pow(highCompDb / 20.0).toFloat() * 32767f
    private val safeRatio = ratio.coerceAtLeast(1.2f)
    private var lpLow = 0f
    private var lpHigh = 0f
    private var envL = 0f
    private var envM = 0f
    private var envH = 0f
    private var configuredRate = -1
    private var rateLow = 0f
    private var rateHigh = 0f

    private fun configure(sampleRate: Int) {
        if (configuredRate == sampleRate) return
        rateLow = (2.0 * PI * 250.0 / sampleRate).toFloat().coerceIn(0.002f, 0.35f)
        rateHigh = (2.0 * PI * 3200.0 / sampleRate).toFloat().coerceIn(0.01f, 0.7f)
        configuredRate = sampleRate
    }

    override fun process(buf: ShortArray, count: Int, sampleRate: Int) {
        configure(sampleRate)
        var i = 0
        while (i < count) {
            val x = buf[i].toFloat()
            lpLow += rateLow * (x - lpLow)
            lpHigh += rateHigh * (x - lpHigh)
            val low = lpLow
            val mid = lpHigh - lpLow
            val high = x - lpHigh

            envL = envL * 0.98f + abs(low) * 0.02f
            envM = envM * 0.98f + abs(mid) * 0.02f
            envH = envH * 0.98f + abs(high) * 0.02f

            val gL = if (envL > tL) (tL + (envL - tL) / safeRatio) / envL.coerceAtLeast(1f) else 1f
            val gM = if (envM > tM) (tM + (envM - tM) / safeRatio) / envM.coerceAtLeast(1f) else 1f
            val gH = if (envH > tH) (tH + (envH - tH) / safeRatio) / envH.coerceAtLeast(1f) else 1f

            buf[i] = (low * gL + mid * gM + high * gH).roundToInt().coerceIn(-32767, 32767).toShort()
            i++
        }
    }
}

/** Transient shaper: the fast and slow envelopes decide whether this is an attack or a tail. */
class TransientShaperBlockTransform(
    attack: Float,
    sustain: Float
) : StreamingAudioFile.BlockTransform {

    private val att = (1f + attack.coerceIn(-0.9f, 0.9f)).coerceIn(0.15f, 2.2f)
    private val sus = (1f + sustain.coerceIn(-0.9f, 0.9f)).coerceIn(0.15f, 2.0f)
    private var fastEnv = 0f
    private var slowEnv = 0f

    override fun process(buf: ShortArray, count: Int, sampleRate: Int) {
        var i = 0
        while (i < count) {
            val x = buf[i].toFloat()
            val a = abs(x)
            fastEnv = fastEnv * 0.85f + a * 0.15f
            slowEnv = slowEnv * 0.992f + a * 0.008f
            val gain = if (fastEnv > slowEnv * 1.15f) att else sus
            buf[i] = (x * gain).roundToInt().coerceIn(-32767, 32767).toShort()
            i++
        }
    }
}

/** De-esser: the band above the crossover is pulled down only while the sibilance is loud. */
class DeEsserBlockTransform(
    freqHz: Float,
    thresholdDb: Float,
    reductionDb: Float
) : StreamingAudioFile.BlockTransform {

    private val thresh = 10.0.pow(thresholdDb / 20.0).toFloat() * 32767f
    private val minGain = 10.0.pow(-reductionDb.coerceIn(1f, 20f) / 20.0).toFloat()
    private val cutoffHz = freqHz.coerceIn(3000f, 12000f)
    private var alpha = 0f
    private var configuredRate = -1
    private var lp = 0f
    private var sibEnv = 0f

    private fun configure(sampleRate: Int) {
        if (configuredRate == sampleRate) return
        alpha = (2.0 * PI * cutoffHz / sampleRate).toFloat().coerceIn(0.05f, 0.85f)
        configuredRate = sampleRate
    }

    override fun process(buf: ShortArray, count: Int, sampleRate: Int) {
        configure(sampleRate)
        var i = 0
        while (i < count) {
            val x = buf[i].toFloat()
            lp += alpha * (x - lp)
            val hf = x - lp
            sibEnv = sibEnv * 0.92f + abs(hf) * 0.08f
            val g = if (sibEnv > thresh) kotlin.math.max(minGain, thresh / sibEnv.coerceAtLeast(1f)) else 1f
            buf[i] = (lp + hf * g).roundToInt().coerceIn(-32767, 32767).toShort()
            i++
        }
    }
}

/** Dynamic EQ: one band is lifted or cut only while that band is louder than the threshold. */
class DynamicEqBlockTransform(
    targetFreqHz: Float,
    thresholdDb: Float,
    rangeDb: Float
) : StreamingAudioFile.BlockTransform {

    private val lowHz = (targetFreqHz * 0.7f).coerceIn(80f, 8000f)
    private val highHz = (targetFreqHz * 1.4f).coerceIn(120f, 14000f)
    private val thresh = 10.0.pow(thresholdDb / 20.0).toFloat() * 32767f
    private val maxBandGain = 10.0.pow(rangeDb / 20.0).toFloat()
    private var alphaL = 0f
    private var alphaH = 0f
    private var configuredRate = -1
    private var lp1 = 0f
    private var lp2 = 0f
    private var env = 0f

    private fun configure(sampleRate: Int) {
        if (configuredRate == sampleRate) return
        alphaL = (2.0 * PI * lowHz / sampleRate).toFloat().coerceIn(0.01f, 0.65f)
        alphaH = (2.0 * PI * highHz / sampleRate).toFloat().coerceIn(0.02f, 0.85f)
        configuredRate = sampleRate
    }

    override fun process(buf: ShortArray, count: Int, sampleRate: Int) {
        configure(sampleRate)
        var i = 0
        while (i < count) {
            val x = buf[i].toFloat()
            lp1 += alphaL * (x - lp1)
            lp2 += alphaH * (x - lp2)
            val band = lp2 - lp1
            val rest = x - band
            env = env * 0.96f + abs(band) * 0.04f
            val bandGain = if (env > thresh) maxBandGain else 1f
            buf[i] = (rest + band * bandGain).roundToInt().coerceIn(-32767, 32767).toShort()
            i++
        }
    }
}

/**
 * Maximizer: the push in decibels, then the true peak limiter that stops the peaks. Both carry
 * their state, so a slice boundary cannot be heard.
 */
class MaximizerBlockTransform(
    pushDb: Float,
    ceilingDb: Float
) : StreamingAudioFile.BlockTransform {

    private val push = 10.0.pow(pushDb / 20.0).toFloat()
    private val maxAllowed = (32767f * 10.0.pow(ceilingDb / 20.0)).toFloat().coerceIn(1000f, 32767f)
    private val kneeStart = maxAllowed * 0.90f
    private val kneeRange = (maxAllowed - kneeStart).coerceAtLeast(1f)
    private val twoOverPi = (2.0 / PI).toFloat()
    private var attackCoef = 0.0
    private var releaseCoef = 0.0
    private var configuredRate = -1
    private var gain = 1.0

    private fun configure(sampleRate: Int) {
        if (configuredRate == sampleRate) return
        val sr = sampleRate.coerceIn(8000, 96000).toDouble()
        attackCoef = exp(-1.0 / (0.0002 * sr))
        releaseCoef = exp(-1.0 / ((80.0 / 1000.0) * sr))
        configuredRate = sampleRate
    }

    override fun process(buf: ShortArray, count: Int, sampleRate: Int) {
        configure(sampleRate)
        var i = 0
        while (i < count) {
            val pushed = (buf[i] * push).toInt().coerceIn(-32767, 32767).toFloat()
            val absVal = abs(pushed).toDouble()
            val needed = if (absVal > maxAllowed) maxAllowed / absVal else 1.0
            gain = if (needed < gain) {
                needed + (gain - needed) * attackCoef
            } else {
                needed + (gain - needed) * releaseCoef
            }
            val scaled = (pushed * gain).toFloat()
            val absScaled = abs(scaled)
            val limited = if (absScaled > kneeStart) {
                val excess = absScaled - kneeStart
                val compressed = kneeStart + kneeRange * (kotlin.math.atan(excess / kneeRange) * twoOverPi)
                if (scaled > 0f) compressed else -compressed
            } else {
                scaled
            }
            buf[i] = limited.toInt().coerceIn(-32767, 32767).toShort()
            i++
        }
    }
}

/** Expander: quiet parts below the threshold are pushed further down. */
class ExpanderBlockTransform(
    thresholdDb: Float,
    ratio: Float
) : StreamingAudioFile.BlockTransform {

    private val threshold = (32767.0 * 10.0.pow(thresholdDb / 20.0)).toFloat().coerceAtLeast(200f)
    private val safeRatio = ratio.coerceAtLeast(1f)

    override fun process(buf: ShortArray, count: Int, sampleRate: Int) {
        var i = 0
        while (i < count) {
            val sample = buf[i]
            val absVal = abs(sample.toInt()).toFloat()
            if (absVal < threshold && absVal > 1f) {
                val diff = threshold - absVal
                val expandedDiff = diff * safeRatio
                val target = (threshold - expandedDiff).coerceAtLeast(0f)
                val gain = (target / absVal).coerceIn(0f, 1f)
                buf[i] = (sample * gain).toInt().coerceIn(-32767, 32767).toShort()
            }
            i++
        }
    }
}
