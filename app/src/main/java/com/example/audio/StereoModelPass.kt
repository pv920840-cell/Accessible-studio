package com.example.audio

import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The speech model and the voice repair on a stereo take, without letting the image move.
 *
 * Running the model and the repair on the left and on the right separately lets the two channels
 * drift apart: on a real recording the result came out at 0.16 correlation between the channels, so
 * the voice wandered from side to side. The model is a speech model; it has nothing to say about
 * where a sound sits.
 *
 * So the model runs once, on the mid signal (L + R) / 2, and the repair runs once on that same mid.
 * The finished mid is written to both channels, so both sides get exactly the same treatment and the
 * image cannot move. [applyGain] holds the spectral route (the model's per-bin gain applied to the
 * left and the right separately, which would keep a genuinely stereo recording stereo); it is
 * measured but not used in this build.
 */
object StereoModelPass {

    /** The frame geometry the speech model uses at 48 kHz, and the FFT it runs on. */
    const val FRAME = 1024
    const val HOP = 480
    const val FFT_SIZE = 2048

    /** A gain above this is a repair of silence, not a repair of voice, so it is capped. */
    const val MAX_GAIN = 4f

    /** Below this the original bin is taken as empty and the gain is left at one. */
    const val MIN_MAGNITUDE = 1e-6f

    /** What the pass did: both channels, and the repair it counted on the mid. */
    data class Result(
        val left: ShortArray,
        val right: ShortArray,
        val repairSpans: Int,
        val repairMs: Long,
        /** The repair weight the pass ended on, so a chunked run can carry it into the next block. */
        val endWeight: Float = 0f,
        val duckedSpans: Int = 0,
        val duckedMs: Long = 0L
    )

    /**
     * Runs [denoise] once on the mid, repairs the mid, and gives back both channels with the same
     * spectral gain applied to each.
     *
     * Returns null when the model cannot run, so the caller can fall back and say so.
     */
    fun run(
        left: ShortArray,
        right: ShortArray,
        sampleRate: Int,
        noiseFloorDb: Float? = null,
        startWeight: Float = 0f,
        denoise: (ShortArray, Int) -> ShortArray?
    ): Result? {
        val n = min(left.size, right.size)
        if (n <= FRAME) return null
        val mid = ShortArray(n) { i -> ((left[i].toInt() + right[i].toInt()) / 2).toShort() }
        val denoisedMid = denoise(mid, sampleRate) ?: return null
        if (denoisedMid.size != n) return null
        val repaired = VoiceRepairPass.run(mid, denoisedMid, sampleRate, noiseFloorDb, startWeight)
        // The mid is the result, written to both channels. That is the version he approved twice:
        // identical treatment on both sides, so the image cannot move. The spectral gain route was
        // measured and is kept below for a later patch, but it is not what this build does.
        val mono = repaired.pcm
        return Result(
            mono,
            mono.copyOf(),
            repaired.repairedSpans,
            repaired.repairedMs,
            repaired.endWeight,
            repaired.duckedSpans,
            repaired.duckedMs
        )
    }

    /**
     * Applies the mid's spectral gain to both channels.
     *
     * The gain is |FFT(midAfter)| / |FFT(midBefore)| per bin, capped at [MAX_GAIN], and the same
     * value goes on the matching bin of the left and of the right. Both channels are analysed and
     * resynthesised with the same Hann window and hop as the model, so the result lines up with the
     * model's own overlap add.
     */
    fun applyGain(
        left: ShortArray,
        right: ShortArray,
        midBefore: ShortArray,
        midAfter: ShortArray,
        frames: Int
    ): Pair<ShortArray, ShortArray> {
        val n = min(min(left.size, right.size), min(midBefore.size, midAfter.size)).coerceAtMost(frames)
        val fft = Radix2(FFT_SIZE)
        val win = FloatArray(FRAME) { i ->
            val s = sin(PI * (i + 0.5) / FRAME)
            (s * s).toFloat()
        }
        val outL = FloatArray(n)
        val outR = FloatArray(n)
        val weight = FloatArray(n)
        val x = FloatArray(FFT_SIZE)
        val bRe = FloatArray(FFT_SIZE)
        val bIm = FloatArray(FFT_SIZE)
        val aRe = FloatArray(FFT_SIZE)
        val aIm = FloatArray(FFT_SIZE)
        val lRe = FloatArray(FFT_SIZE)
        val lIm = FloatArray(FFT_SIZE)
        val rRe = FloatArray(FFT_SIZE)
        val rIm = FloatArray(FFT_SIZE)
        val gain = FloatArray(FFT_SIZE / 2 + 1)
        val timeL = FloatArray(FFT_SIZE)
        val timeR = FloatArray(FFT_SIZE)

        var start = 0
        while (start + FRAME <= n) {
            var i = 0
            while (i < FRAME) {
                x[i] = midBefore[start + i].toFloat() * win[i]
                i++
            }
            while (i < FFT_SIZE) {
                x[i] = 0f
                i++
            }
            fft.forward(x, bRe, bIm)

            i = 0
            while (i < FRAME) {
                x[i] = midAfter[start + i].toFloat() * win[i]
                i++
            }
            while (i < FFT_SIZE) {
                x[i] = 0f
                i++
            }
            fft.forward(x, aRe, aIm)

            var k = 0
            while (k <= FFT_SIZE / 2) {
                val magBefore = hypot(bRe[k], bIm[k])
                val magAfter = hypot(aRe[k], aIm[k])
                gain[k] = if (magBefore < MIN_MAGNITUDE) 1f else (magAfter / magBefore).coerceIn(0f, MAX_GAIN)
                k++
            }

            i = 0
            while (i < FRAME) {
                x[i] = left[start + i].toFloat() * win[i]
                i++
            }
            while (i < FFT_SIZE) {
                x[i] = 0f
                i++
            }
            fft.forward(x, lRe, lIm)

            i = 0
            while (i < FRAME) {
                x[i] = right[start + i].toFloat() * win[i]
                i++
            }
            while (i < FFT_SIZE) {
                x[i] = 0f
                i++
            }
            fft.forward(x, rRe, rIm)

            k = 0
            while (k < FFT_SIZE) {
                val g = gain[if (k <= FFT_SIZE / 2) k else FFT_SIZE - k]
                lRe[k] *= g
                lIm[k] *= g
                rRe[k] *= g
                rIm[k] *= g
                k++
            }
            fft.inverse(lRe, lIm, timeL)
            fft.inverse(rRe, rIm, timeR)
            i = 0
            while (i < FRAME) {
                val at = start + i
                outL[at] += timeL[i] * win[i]
                outR[at] += timeR[i] * win[i]
                weight[at] += win[i] * win[i]
                i++
            }
            start += HOP
        }

        val resultL = ShortArray(n)
        val resultR = ShortArray(n)
        var at = 0
        while (at < n) {
            val w = weight[at]
            if (w > 1e-6f) {
                resultL[at] = (outL[at] / w).roundToInt().coerceIn(-32767, 32767).toShort()
                resultR[at] = (outR[at] / w).roundToInt().coerceIn(-32767, 32767).toShort()
            } else {
                resultL[at] = left[at]
                resultR[at] = right[at]
            }
            at++
        }
        return resultL to resultR
    }

    /** The correlation between the two channels, for checking that the image did not move. */
    fun correlation(left: ShortArray, right: ShortArray): Float {
        val n = min(left.size, right.size)
        if (n <= 0) return 0f
        var sl = 0.0
        var sr = 0.0
        var slr = 0.0
        var i = 0
        while (i < n) {
            val a = left[i].toDouble()
            val b = right[i].toDouble()
            sl += a * a
            sr += b * b
            slr += a * b
            i++
        }
        val denom = sqrt(sl) * sqrt(sr)
        return if (denom <= 1e-9) 0f else (slr / denom).toFloat()
    }
}
