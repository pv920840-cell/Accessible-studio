package com.example.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The filters and the tone tools, as block transforms.
 *
 * Each one carries everything it needs from one slice of audio to the next: the filter memories,
 * the coefficients, and the running stage values. A slice boundary is therefore inaudible, and a
 * slice can be any size, so the same code serves a short recording held in memory and a long one
 * read from a file a chunk at a time. Because the slices are counted, the workspace can say how
 * far along the effect is in percent instead of counting seconds.
 *
 * The numbers are the ones the whole-array versions in StudioAudioProcessor, AudioEffectsProEngine
 * and WavAudioProcessor already use, band for band and coefficient for coefficient, so a recording
 * sounds exactly as it does today.
 */

/** The seven centres the graphic equalizer, the tone presets and the bass and treble sliders share. */
internal val SEVEN_BAND_CENTRES = floatArrayOf(60f, 150f, 400f, 1000f, 2500f, 6000f, 15000f)

/** One RBJ peaking band, with its memory, the same numbers apply7BandEq uses. */
internal class PeakingStage(
    private val centreHz: Float,
    private val gainDb: Float,
    private val q: Double = 1.0
) {
    private val active = abs(gainDb) > 0.0001f
    private var b0 = 1.0
    private var b1 = 0.0
    private var b2 = 0.0
    private var a1 = 0.0
    private var a2 = 0.0
    private var z1 = 0.0
    private var z2 = 0.0
    private var configuredRate = -1.0

    fun configure(sampleRate: Double) {
        if (!active || configuredRate == sampleRate) return
        val f = centreHz.toDouble().coerceIn(20.0, sampleRate * 0.45)
        val a = 10.0.pow(gainDb.toDouble() / 40.0)
        val w0 = 2.0 * PI * f / sampleRate
        val cosW = cos(w0)
        val alpha = sin(w0) / (2.0 * q)
        val a0 = 1.0 + alpha / a
        b0 = (1.0 + alpha * a) / a0
        b1 = (-2.0 * cosW) / a0
        b2 = (1.0 - alpha * a) / a0
        a1 = (-2.0 * cosW) / a0
        a2 = (1.0 - alpha / a) / a0
        configuredRate = sampleRate
    }

    fun process(x: Double): Double {
        if (!active) return x
        val y = b0 * x + z1
        z1 = b1 * x - a1 * y + z2
        z2 = b2 * x - a2 * y
        return y
    }
}

/** One RBJ band-stop band, with its memory, the same numbers applyNotchFilter uses. */
internal class NotchStage(
    private val centreHz: Float,
    private val bandwidthHz: Float,
    private val qOverride: Double = 0.0
) {
    private var b0 = 1.0
    private var b1 = 0.0
    private var b2 = 0.0
    private var a1 = 0.0
    private var a2 = 0.0
    private var z1 = 0.0
    private var z2 = 0.0
    private var configuredRate = -1.0

    fun configure(sampleRate: Double) {
        if (configuredRate == sampleRate) return
        val q = if (qOverride > 0.0) {
            qOverride
        } else {
            (centreHz / bandwidthHz.coerceAtLeast(1f)).toDouble().coerceIn(0.3, 30.0)
        }
        val f = centreHz.toDouble().coerceIn(20.0, sampleRate * 0.45)
        val w0 = 2.0 * PI * f / sampleRate
        val cosW = cos(w0)
        val alpha = sin(w0) / (2.0 * q)
        val a0 = 1.0 + alpha
        b0 = 1.0 / a0
        b1 = (-2.0 * cosW) / a0
        b2 = 1.0 / a0
        a1 = (-2.0 * cosW) / a0
        a2 = (1.0 - alpha) / a0
        configuredRate = sampleRate
    }

    fun process(x: Double): Double {
        val y = b0 * x + z1
        z1 = b1 * x - a1 * y + z2
        z2 = b2 * x - a2 * y
        return y
    }
}

/** One pole high pass, the same numbers applyHighPassFilter uses. */
internal class OnePoleHighPass(private val cutoffHz: Float) {
    private var alpha = 0f
    private var prevIn = 0f
    private var prevOut = 0f
    private var configuredRate = -1

    fun configure(sampleRate: Int) {
        if (configuredRate == sampleRate) return
        val safeRate = sampleRate.coerceAtLeast(8000)
        val rc = 1.0f / (2.0f * PI.toFloat() * cutoffHz.coerceIn(20f, 10000f))
        val dt = 1.0f / safeRate
        alpha = rc / (rc + dt)
        configuredRate = sampleRate
    }

    fun process(x: Float): Float {
        val out = alpha * (prevOut + x - prevIn)
        prevIn = x
        prevOut = out
        return out
    }
}

/** One pole low pass, the same numbers applyLowPassFilter uses. */
internal class OnePoleLowPass(private val cutoffHz: Float) {
    private var alpha = 0f
    private var prevOut = 0f
    private var configuredRate = -1

    fun configure(sampleRate: Int) {
        if (configuredRate == sampleRate) return
        val safeRate = sampleRate.coerceAtLeast(8000)
        val rc = 1.0f / (2.0f * PI.toFloat() * cutoffHz.coerceIn(100f, 20000f))
        val dt = 1.0f / safeRate
        alpha = dt / (rc + dt)
        configuredRate = sampleRate
    }

    fun process(x: Float): Float {
        val out = prevOut + alpha * (x - prevOut)
        prevOut = out
        return out
    }
}

/** The seven bands of the graphic equalizer, in decibels, as one block transform. */
class GraphicEq7BlockTransform(
    b60: Float,
    b150: Float,
    b400: Float,
    b1k: Float,
    b2_5k: Float,
    b6k: Float,
    b15k: Float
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

/**
 * Tone and EQ together: the preset's three amounts, then the bass and treble sliders, both through
 * the same seven peaking bands the graphic equalizer uses. Two banks, one after the other, so the
 * two changes add up exactly as they do when the whole-array version runs them in turn.
 */
class ToneEqBlockTransform(
    presetGainsDb: FloatArray,
    toneGainsDb: FloatArray
) : StreamingAudioFile.BlockTransform {

    private val presetStages = Array(SEVEN_BAND_CENTRES.size) { index ->
        PeakingStage(SEVEN_BAND_CENTRES[index], presetGainsDb.getOrElse(index) { 0f })
    }
    private val toneStages = Array(SEVEN_BAND_CENTRES.size) { index ->
        PeakingStage(SEVEN_BAND_CENTRES[index], toneGainsDb.getOrElse(index) { 0f })
    }

    override fun process(buf: ShortArray, count: Int, sampleRate: Int) {
        val sr = sampleRate.coerceIn(8000, 96000).toDouble()
        for (stage in presetStages) stage.configure(sr)
        for (stage in toneStages) stage.configure(sr)
        var i = 0
        while (i < count) {
            var x = buf[i].toDouble()
            for (stage in presetStages) x = stage.process(x)
            for (stage in toneStages) x = stage.process(x)
            buf[i] = x.roundToInt().coerceIn(-32767, 32767).toShort()
            i++
        }
    }
}

/** The ten band graphic equalizer, with the same ladder and the same optional low cut. */
class GraphicEq10BlockTransform(
    private val gainsDb: FloatArray,
    private val lowCut: Boolean = false
) : StreamingAudioFile.BlockTransform {

    private val edges = floatArrayOf(31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)
    private val coef = FloatArray(edges.size)
    private val gains = FloatArray(edges.size)
    private val stage = FloatArray(edges.size)
    private var cut = 0f
    private var highPass = 0f
    private val active = lowCut || gainsDb.any { it != 0f }
    private var configuredRate = -1

    private fun configure(sampleRate: Int) {
        val rate = sampleRate.coerceIn(8000, 96000).toDouble()
        for (index in edges.indices) {
            val a = 1.0 - exp(-2.0 * PI * edges[index] / rate)
            coef[index] = a.toFloat().coerceIn(0.0002f, 0.98f)
            gains[index] = 10f.pow(gainsDb.getOrElse(index) { 0f } / 20f)
        }
        cut = (1.0 - exp(-2.0 * PI * 80.0 / rate)).toFloat()
        configuredRate = sampleRate
    }

    override fun process(buf: ShortArray, count: Int, sampleRate: Int) {
        if (!active) return
        val sr = sampleRate.coerceIn(8000, 96000)
        if (configuredRate != sr) configure(sr)
        var i = 0
        while (i < count) {
            var x = buf[i].toFloat()
            if (lowCut) {
                highPass += (x - highPass) * cut
                x -= highPass
            }
            var previous = 0f
            var sum = 0f
            var band = 0
            while (band < edges.size) {
                stage[band] += (x - stage[band]) * coef[band]
                sum += (stage[band] - previous) * gains[band]
                previous = stage[band]
                band++
            }
            sum += (x - previous) * gains[9]
            buf[i] = sum.toInt().coerceIn(-32767, 32767).toShort()
            i++
        }
    }
}

/** High pass, at the cutoff the slider names. */
class HighPassBlockTransform(cutoffHz: Float) : StreamingAudioFile.BlockTransform {

    private val stage = OnePoleHighPass(cutoffHz)

    override fun process(buf: ShortArray, count: Int, sampleRate: Int) {
        stage.configure(sampleRate)
        var i = 0
        while (i < count) {
            buf[i] = stage.process(buf[i].toFloat()).toInt().coerceIn(-32767, 32767).toShort()
            i++
        }
    }
}

/** Low pass, at the cutoff the slider names. */
class LowPassBlockTransform(cutoffHz: Float) : StreamingAudioFile.BlockTransform {

    private val stage = OnePoleLowPass(cutoffHz)

    override fun process(buf: ShortArray, count: Int, sampleRate: Int) {
        stage.configure(sampleRate)
        var i = 0
        while (i < count) {
            buf[i] = stage.process(buf[i].toFloat()).toInt().coerceIn(-32767, 32767).toShort()
            i++
        }
    }
}

/** Band pass: a high pass below the band and a low pass above it, as applyBandPassFilter does. */
class BandPassBlockTransform(
    centreHz: Float,
    bandwidthHz: Float
) : StreamingAudioFile.BlockTransform {

    private val lowCut = (centreHz - bandwidthHz / 2f).coerceAtLeast(40f)
    private val highCut = (centreHz + bandwidthHz / 2f).coerceAtMost(18000f)
    private val high = OnePoleHighPass(lowCut)
    private val low = OnePoleLowPass(highCut)

    override fun process(buf: ShortArray, count: Int, sampleRate: Int) {
        high.configure(sampleRate)
        low.configure(sampleRate)
        var i = 0
        while (i < count) {
            val out = low.process(high.process(buf[i].toFloat()))
            buf[i] = out.toInt().coerceIn(-32767, 32767).toShort()
            i++
        }
    }
}

/** One notch, as applyNotchFilter does it. */
class NotchBlockTransform(
    centreHz: Float,
    bandwidthHz: Float
) : StreamingAudioFile.BlockTransform {

    private val stage = NotchStage(centreHz, bandwidthHz)

    override fun process(buf: ShortArray, count: Int, sampleRate: Int) {
        val sr = sampleRate.coerceIn(8000, 96000).toDouble()
        stage.configure(sr)
        var i = 0
        while (i < count) {
            buf[i] = stage.process(buf[i].toDouble()).toInt().coerceIn(-32767, 32767).toShort()
            i++
        }
    }
}

/**
 * De-Hum, exactly as the card does it: at a mains frequency it notches the hum and its second and
 * third harmonics, and at any other frequency it notches the one band the sliders name.
 */
class DeHumBlockTransform(
    humFreqHz: Float,
    bandwidthHz: Float
) : StreamingAudioFile.BlockTransform {

    private val stages: List<NotchStage> = if (humFreqHz <= 65f) {
        val base = if (humFreqHz < 55f) 50f else 60f
        listOf(
            NotchStage(base, 15f),
            NotchStage(base * 2f, 20f),
            NotchStage(base * 3f, 25f)
        )
    } else {
        listOf(NotchStage(humFreqHz, bandwidthHz))
    }

    override fun process(buf: ShortArray, count: Int, sampleRate: Int) {
        val sr = sampleRate.coerceIn(8000, 96000).toDouble()
        for (stage in stages) stage.configure(sr)
        var i = 0
        while (i < count) {
            var x = buf[i].toDouble()
            for (stage in stages) x = stage.process(x)
            buf[i] = x.toInt().coerceIn(-32767, 32767).toShort()
            i++
        }
    }
}

/** Spectrum cut: one aimed notch, mixed back with the original by the depth the slider names. */
class SpectrumCutBlockTransform(
    centreHz: Float,
    widthOctaves: Float,
    depthDb: Float
) : StreamingAudioFile.BlockTransform {

    private val active = depthDb > 0.1f
    private val ratio = 2.0.pow(widthOctaves.coerceIn(0.1f, 8f).toDouble())
    private val q = (kotlin.math.sqrt(ratio) / (ratio - 1.0)).coerceIn(0.2, 30.0)
    private val mix = (1.0 - 10.0.pow(-depthDb.toDouble() / 20.0)).coerceIn(0.0, 1.0)
    private val stage = NotchStage(centreHz.coerceIn(20f, 20000f), 1f, q)

    override fun process(buf: ShortArray, count: Int, sampleRate: Int) {
        if (!active) return
        val sr = sampleRate.coerceIn(8000, 96000).toDouble()
        stage.configure(sr)
        var i = 0
        while (i < count) {
            val dry = buf[i].toDouble()
            val notched = stage.process(dry)
            buf[i] = (dry * (1.0 - mix) + notched * mix).toInt().coerceIn(-32767, 32767).toShort()
            i++
        }
    }
}

/** Polarity: the waveform turned upside down, as invertPhase does it. */
class PolarityBlockTransform : StreamingAudioFile.BlockTransform {

    override fun process(buf: ShortArray, count: Int, sampleRate: Int) {
        var i = 0
        while (i < count) {
            buf[i] = (-buf[i].toInt()).coerceIn(-32767, 32767).toShort()
            i++
        }
    }
}

/**
 * The whole Filter Sweep: the high pass, then the low pass, then either the notch or the band pass,
 * in the same order and with the same limits applyFilterSweep uses.
 */
class FilterSweepBlockTransform(
    private val isBandStop: Boolean,
    bandCenterHz: Float,
    hpCutoffHz: Float,
    lpCutoffHz: Float
) : StreamingAudioFile.BlockTransform {

    private val high = OnePoleHighPass(hpCutoffHz.coerceIn(20f, 4000f))
    private val low = OnePoleLowPass(lpCutoffHz.coerceIn(400f, 18000f))
    private val notch = if (isBandStop) {
        NotchStage(
            bandCenterHz.coerceIn(40f, 12000f),
            (bandCenterHz * 0.35f).coerceIn(40f, 1200f)
        )
    } else {
        null
    }
    private val bandHigh = if (isBandStop) null else OnePoleHighPass(
        (bandCenterHz.coerceIn(80f, 10000f) - (lpCutoffHz - hpCutoffHz).coerceIn(400f, 8000f) / 2f).coerceAtLeast(40f)
    )
    private val bandLow = if (isBandStop) null else OnePoleLowPass(
        (bandCenterHz.coerceIn(80f, 10000f) + (lpCutoffHz - hpCutoffHz).coerceIn(400f, 8000f) / 2f).coerceAtMost(18000f)
    )

    override fun process(buf: ShortArray, count: Int, sampleRate: Int) {
        val sr = sampleRate.coerceIn(8000, 96000)
        high.configure(sr)
        low.configure(sr)
        notch?.configure(sr.toDouble())
        bandHigh?.configure(sr)
        bandLow?.configure(sr)
        var i = 0
        while (i < count) {
            var x = low.process(high.process(buf[i].toFloat()))
            if (notch != null) {
                x = notch.process(x.toDouble()).toFloat()
            } else {
                x = bandLow!!.process(bandHigh!!.process(x))
            }
            buf[i] = x.toInt().coerceIn(-32767, 32767).toShort()
            i++
        }
    }
}
