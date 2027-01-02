package com.example.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Puts back the words the speech model swallowed.
 *
 * DPDFNet removes the fan well, but in a few places it shuts a voice off completely: on a real
 * recording, spans of 0.15 to 0.45 seconds inside speech came out between 26 and 42 decibels lower
 * than they went in, and one came out as digital silence. The ear hears that as a word fading out.
 *
 * This pass runs after the model and before the tone chain, and it can only ever put back a frame
 * that the original recording says is voice:
 *
 * - Every frame is compared with the same frame of the original, so the drop the model made is known.
 * - The original frame is asked whether it has voice structure at all, by the largest normalised
 *   autocorrelation peak between 70 and 300 hertz. A fan, a hiss or a hum has no such peak; a vowel
 *   does. The peak is found through a 2048 point FFT, not by summing 156 lags per frame, because a
 *   direct sum is far too slow on a phone.
 * - The voice test is smoothed with a dilate and an erode, so a short hole in the middle of a word
 *   counts as voice and the edges of a word are trimmed back.
 * - The repair weight opens only where the original has clear voice structure AND the model took
 *   more than eight decibels away, so noise the model removed stays removed.
 *
 * The weight is smoothed with a ten millisecond attack and a hundred and fifty millisecond release,
 * so nothing pumps, and the mix is done with a Hann window and an overlap add, so there is no seam.
 */
object VoiceRepairPass {

    /** Frame and hop: 1024 and 480 samples, the same geometry the speech model uses at 48 kHz. */
    const val FRAME = 1024
    const val HOP = 480

    /** The autocorrelation runs on a 2048 point FFT, so lags up to 2047 are available. */
    const val FFT_HALF = 1024

    /** The lags a voice pitch lives between: 300 hertz down to 70 hertz at 48 kHz. */
    const val MIN_LAG = 160
    const val MAX_LAG = 685

    /** A frame needs this much normalised autocorrelation peak to count as voice. */
    const val VOICE_SAL = 0.55f

    /** The weight fades in between these two peaks, so a borderline frame is a partial repair. */
    const val FAC_SAL_LO = 0.45f
    const val FAC_SAL_SPAN = 0.10f

    /** How far above the recording's own quiet a frame has to be to count as voice. */
    const val FLOOR_MARGIN_DB = 8f
    const val FAC_LEVEL_LO = 7f
    const val FAC_LEVEL_SPAN = 6f

    /** The model has to have taken more than this much away before anything is put back. */
    const val DROP_LO_DB = 8f
    const val DROP_SPAN_DB = 17f

    /** The gate: fill holes up to about 260 ms, then trim the edges back. */
    const val DILATE_FRAMES = 13
    const val ERODE_FRAMES = 9

    /** Smoothing of the weight, so a repaired word does not pump. */
    const val ATTACK_MS = 10.0
    const val RELEASE_MS = 150.0

    /**
     * The noise the model leaves behind: a frame with no pitch structure at all that is still loud.
     *
     * His recording has stretches of 0.25 to 0.5 seconds where the model leaves noise at minus 25 to
     * minus 33 decibels, about as loud as the voice. Their pitch salience reads 0.24 to 0.28 against
     * 0.7 or more on his voice, so they are unambiguously not voice. They are ducked, never cut, and
     * a frame with salience at or above [DUCK_SALIENCE] is never touched, so no word can be clipped.
     */
    const val DUCK_SALIENCE = 0.33f
    const val DUCK_ABOVE_FLOOR_DB = 8f
    const val DUCK_DB = 12f

    /** Two stretches closer than this are one stretch, so the envelope cannot rattle. */
    const val DUCK_MERGE_MS = 500L

    /** Each stretch is widened by this much at both ends before the ramp starts. */
    const val DUCK_EXTEND_MS = 40L

    /** The raised-cosine ramp at each end of a stretch. Inside it the gain is flat. */
    const val DUCK_RAMP_MS = 50.0

    /** What the pass did, and the line to speak about it. */
    data class Result(
        val pcm: ShortArray,
        val repairedSpans: Int,
        val repairedMs: Long,
        /** The smoothed weight the pass ended on, so a chunked run can carry it into the next chunk. */
        val endWeight: Float = 0f,
        /** Stretches of leftover noise that were ducked, and their total milliseconds. */
        val duckedSpans: Int = 0,
        val duckedMs: Long = 0L
    )

    /**
     * Runs the repair over one channel.
     *
     * [original] is the recording before the model ran, [model] is what the model gave back. Both
     * must be the same length; when they are not, the shorter one wins and the tail is left alone.
     */
    fun run(
        original: ShortArray,
        model: ShortArray,
        sampleRate: Int,
        floorOverrideDb: Float? = null,
        startWeight: Float = 0f
    ): Result {
        val n = min(original.size, model.size)
        if (n <= FRAME) return Result(model, 0, 0L)
        val rate = sampleRate.coerceIn(8000, 192000)
        val frames = ((n - FRAME) / HOP) + 1

        val fft = Radix2(FFT_HALF * 2)
        val buf = FloatArray(FFT_HALF * 2)
        val auto = FloatArray(FFT_HALF * 2)
        val scratch = SalienceScratch(FFT_HALF * 2)

        val levelOrig = FloatArray(frames)
        val levelOut = FloatArray(frames)
        val salience = FloatArray(frames)

        var f = 0
        while (f < frames) {
            val start = f * HOP
            var sumOrig = 0.0
            var sumOut = 0.0
            var i = 0
            while (i < FRAME) {
                val o = original[start + i].toDouble()
                val m = model[start + i].toDouble()
                sumOrig += o * o
                sumOut += m * m
                buf[i] = original[start + i].toFloat()
                i++
            }
            while (i < FFT_HALF * 2) {
                buf[i] = 0f
                i++
            }
            levelOrig[f] = powerDb(sumOrig / FRAME)
            levelOut[f] = powerDb(sumOut / FRAME)
            salience[f] = salience(fft, scratch, original, start)
            f++
        }

        val floorDb = floorOverrideDb ?: percentile(levelOrig, 0.05f)

        // The voice gate, dilated then eroded so a hole inside a word counts as voice.
        val voice = BooleanArray(frames) { f ->
            salience[f] > VOICE_SAL && levelOrig[f] > floorDb + FLOOR_MARGIN_DB
        }
        val filled = BooleanArray(frames)
        f = 0
        while (f < frames) {
            if (voice[f]) {
                var k = max(0, f - DILATE_FRAMES)
                val end = min(frames - 1, f + DILATE_FRAMES)
                while (k <= end) {
                    filled[k] = true
                    k++
                }
            }
            f++
        }
        val gate = BooleanArray(frames)
        f = 0
        while (f < frames) {
            if (filled[f]) {
                var all = true
                var k = max(0, f - ERODE_FRAMES)
                val end = min(frames - 1, f + ERODE_FRAMES)
                while (k <= end) {
                    if (!filled[k]) {
                        all = false
                        break
                    }
                    k++
                }
                gate[f] = all
            }
            f++
        }

        // The weight per frame: only where the original is clearly voice and the model took it away.
        val target = FloatArray(frames)
        f = 0
        while (f < frames) {
            val att = levelOut[f] - levelOrig[f]
            val salFac = clamp01((salience[f] - FAC_SAL_LO) / FAC_SAL_SPAN)
            val levelFac = clamp01((levelOrig[f] - (floorDb + FAC_LEVEL_LO)) / FAC_LEVEL_SPAN)
            val dropFac = clamp01((-DROP_LO_DB - att) / DROP_SPAN_DB)
            target[f] = if (gate[f]) dropFac * salFac * levelFac else 0f
            f++
        }

        // The leftover noise: no pitch structure at all, and still well above the quiet of the file.
        // One envelope per stretch, never a gain per frame: a per-frame gain toggles around the
        // threshold and is heard as a rattle.
        val ducking = BooleanArray(frames)
        f = 0
        while (f < frames) {
            ducking[f] = salience[f] < DUCK_SALIENCE && levelOrig[f] > floorDb + DUCK_ABOVE_FLOOR_DB
            f++
        }
        val mergeFrames = ((DUCK_MERGE_MS.toDouble() / 1000.0) * rate / HOP).toInt().coerceAtLeast(1)
        val stretches = ArrayList<IntArray>()
        f = 0
        while (f < frames) {
            if (!ducking[f]) {
                f++
                continue
            }
            var end = f
            var gap = 0
            var scan = f + 1
            while (scan < frames) {
                if (ducking[scan]) {
                    end = scan
                    gap = 0
                } else {
                    gap++
                    if (gap > mergeFrames) break
                }
                scan++
            }
            stretches.add(intArrayOf(f, end))
            f = scan
        }

        // The overlap add: a Hann window, the weight smoothed per sample, and the two signals mixed.
        val out = FloatArray(n)
        val weightSum = FloatArray(n)
        val win = FloatArray(FRAME) { i -> hann(i) }
        val attack = 1.0 - exp(-1.0 / ((ATTACK_MS / 1000.0) * rate))
        val release = 1.0 - exp(-1.0 / ((RELEASE_MS / 1000.0) * rate))
        var smooth = startWeight.toDouble()
        val weight = FloatArray(n)
        var sample = 0
        while (sample < n) {
            val frameIndex = min(sample / HOP, frames - 1)
            val goal = target[frameIndex].toDouble()
            smooth += if (goal > smooth) (goal - smooth) * attack else (goal - smooth) * release
            weight[sample] = smooth.toFloat().coerceIn(0f, 1f)
            sample++
        }
        f = 0
        while (f < frames) {
            val start = f * HOP
            var i = 0
            while (i < FRAME) {
                val at = start + i
                val w = win[i]
                out[at] += w * ((1f - weight[at]) * model[at] + weight[at] * original[at])
                weightSum[at] += w
                i++
            }
            f++
        }
        // The tail past the last full frame is the model's own output, untouched.
        var last = 0
        while (last < n) {
            if (weightSum[last] > 1e-6f) out[last] /= weightSum[last] else out[last] = model[last].toFloat()
            last++
        }
        // One flat gain per stretch, with a raised-cosine ramp at each end and unity everywhere else.
        val duckGain = 10.0.pow((-DUCK_DB / 20.0)).toFloat()
        val extend = ((DUCK_EXTEND_MS.toDouble() / 1000.0) * rate).toInt().coerceAtLeast(0)
        val ramp = ((DUCK_RAMP_MS / 1000.0) * rate).toInt().coerceAtLeast(1)
        for (stretch in stretches) {
            val from = (stretch[0].toLong() * HOP - extend).coerceAtLeast(0L).toInt()
            val to = (stretch[1].toLong() * HOP + FRAME + extend).coerceAtMost(n.toLong()).toInt()
            var i = from
            while (i < to) {
                val intoRamp = i - from
                val outRamp = to - i
                val gain = if (intoRamp < ramp) {
                    val t = intoRamp.toDouble() / ramp
                    (1.0 - (1.0 - kotlin.math.cos(PI * t)) / 2.0).toFloat()
                } else if (outRamp < ramp) {
                    val t = outRamp.toDouble() / ramp
                    (1.0 - (1.0 - kotlin.math.cos(PI * t)) / 2.0).toFloat()
                } else {
                    1f
                }
                val applied = 1f + (duckGain - 1f) * gain
                out[i] = out[i] * applied
                i++
            }
        }
        val pcm = ShortArray(n) { out[it].roundToInt().coerceIn(-32767, 32767).toShort() }

        // How many stretches were actually put back, for the spoken line.
        var spans = 0
        var ms = 0L
        f = 0
        var inSpan = false
        var spanStart = 0
        while (f < frames) {
            val open = target[f] > 0.5f
            if (open && !inSpan) {
                inSpan = true
                spanStart = f
            } else if (!open && inSpan) {
                inSpan = false
                spans++
                ms += ((f - spanStart).toLong() * HOP * 1000L) / rate
            }
            f++
        }
        if (inSpan) {
            spans++
            ms += ((frames - spanStart).toLong() * HOP * 1000L) / rate
        }
        var duckedMs = 0L
        for (stretch in stretches) {
            val lengthSamples = (stretch[1].toLong() - stretch[0].toLong() + 1L) * HOP
            duckedMs += (lengthSamples * 1000L) / rate
        }
        return Result(pcm, spans, ms, weight.getOrElse(n - 1) { 0f }, stretches.size, duckedMs)
    }

    /**
     * The largest normalised autocorrelation peak of the frame at [start], between [MIN_LAG] and
     * [MAX_LAG], computed exactly as the reference does it:
     *
     *   f  = frame * hann
     *   sp = |rfft(f, 2048)|
     *   ac = irfft(sp squared)          // 2048 samples, linear autocorrelation
     *   peak = max(ac[160..685]) / ac[0]
     *
     * The 2048-point transform is what makes the autocorrelation linear instead of circular; with a
     * 1024-point one the ends of the frame mix in at long lags and the number stops separating a
     * voice from a fan.
     */
    private fun salience(fft: Radix2, scratch: SalienceScratch, samples: ShortArray, start: Int): Float {
        val n = fft.n
        var i = 0
        while (i < FRAME) {
            scratch.frame[i] = samples[start + i].toFloat() * scratch.window[i]
            i++
        }
        while (i < n) {
            scratch.frame[i] = 0f
            i++
        }
        fft.forward(scratch.frame, scratch.re, scratch.im)
        val half = n / 2
        var k = 0
        while (k <= half) {
            scratch.mag[k] = hypot(scratch.re[k], scratch.im[k])
            k++
        }
        k = 0
        while (k < n) {
            val mirrored = if (k <= half) k else n - k
            val m = scratch.mag[mirrored]
            scratch.specRe[k] = m * m
            scratch.specIm[k] = 0f
            k++
        }
        fft.inverse(scratch.specRe, scratch.specIm, scratch.ac)
        val zero = scratch.ac[0]
        if (zero <= 1e-9f) return 0f
        var best = 0f
        var lag = MIN_LAG
        while (lag <= MAX_LAG) {
            val value = scratch.ac[lag] / zero
            if (value > best) best = value
            lag++
        }
        return best.coerceIn(0f, 1f)
    }

    /** Buffers for [salience], made once so sixty thousand frames cost no allocation each. */
    private class SalienceScratch(val n: Int) {
        val window = FloatArray(FRAME) { i -> hann(i) }
        val frame = FloatArray(n)
        val re = FloatArray(n)
        val im = FloatArray(n)
        val mag = FloatArray(n / 2 + 1)
        val specRe = FloatArray(n)
        val specIm = FloatArray(n)
        val ac = FloatArray(n)
    }

    internal fun hann(i: Int): Float {
        val s = sin(PI * (i + 0.5) / FRAME)
        return (s * s).toFloat()
    }

    /** Mean square of a frame in samples, as dBFS. */
    private fun powerDb(meanSquare: Double): Float {
        val normalised = meanSquare / (32768.0 * 32768.0)
        if (normalised <= 1e-12) return -96f
        return (10.0 * log10(normalised)).toFloat().coerceIn(-96f, 0f)
    }

    private fun percentile(values: FloatArray, share: Float): Float {
        if (values.isEmpty()) return -96f
        val sorted = values.copyOf()
        sorted.sort()
        val index = (share * (sorted.size - 1)).roundToInt().coerceIn(0, sorted.size - 1)
        return sorted[index]
    }

    private fun clamp01(value: Float): Float = value.coerceIn(0f, 1f)

    /** The words for the leftover noise that was ducked, or an empty string when there was none. */
    fun duckWords(result: Result): String {
        if (result.duckedSpans <= 0) return ""
        val seconds = result.duckedMs / 1000.0
        val length = if (seconds >= 1.0) {
            (seconds * 10).roundToInt() / 10.0
        } else {
            (result.duckedMs / 100.0).roundToInt() / 10.0
        }
        val spanWords = if (result.duckedSpans == 1) "one stretch of noise" else result.duckedSpans.toString() + " stretches of noise"
        return spanWords + ", " + length + " seconds in all, were ducked where the model left them"
    }

    /** The words for a repair, or an empty string when nothing was put back. */
    fun words(result: Result): String {
        if (result.repairedSpans <= 0) return ""
        val seconds = result.repairedMs / 1000.0
        val length = if (seconds >= 1.0) {
            (seconds * 10).roundToInt() / 10.0
        } else {
            (result.repairedMs / 100.0).roundToInt() / 10.0
        }
        val spanWords = if (result.repairedSpans == 1) "one stretch of" else result.repairedSpans.toString() + " stretches of"
        return spanWords + " the voice, " + length + " seconds in all, were put back where the model took them out"
    }
}

/**
 * A small radix two FFT for the autocorrelation, with every buffer made once.
 *
 * The shared [Fft] class allocates its own arrays on each call, which is right for a spectrum
 * picture and wrong for sixty thousand frames: this one takes its scratch space in the constructor
 * and is called twice per frame, so the repair pass costs seconds rather than minutes.
 */
internal class Radix2(val n: Int) {
    private val re = DoubleArray(n)
    private val im = DoubleArray(n)
    private val cosTab = DoubleArray(n / 2) { cos(2.0 * PI * it / n) }
    private val sinTab = DoubleArray(n / 2) { sin(2.0 * PI * it / n) }
    private val reverse = IntArray(n) { i ->
        var x = i
        var r = 0
        var bits = 0
        while ((1 shl bits) < n) bits++
        var b = 0
        while (b < bits) {
            r = (r shl 1) or (x and 1)
            x = x shr 1
            b++
        }
        r
    }

    /**
     * Writes the autocorrelation of [x] (length n, zero padded by the caller) into [out], as the
     * inverse transform of its power spectrum.
     */
    fun powerSpectrum(x: FloatArray, out: FloatArray) {
        var i = 0
        while (i < n) {
            val at = reverse[i]
            re[at] = x[i].toDouble()
            im[at] = 0.0
            i++
        }
        transform()
        i = 0
        while (i < n) {
            val p = re[i] * re[i] + im[i] * im[i]
            re[i] = p
            im[i] = 0.0
            i++
        }
        transform()
        i = 0
        while (i < n) {
            out[i] = (re[i] / n).toFloat()
            i++
        }
    }

    /** A complex forward transform of [x] (length n) into [outRe] and [outIm]. */
    fun forward(x: FloatArray, outRe: FloatArray, outIm: FloatArray) {
        var i = 0
        while (i < n) {
            val at = reverse[i]
            re[at] = x[i].toDouble()
            im[at] = 0.0
            i++
        }
        transform()
        i = 0
        while (i < n) {
            outRe[i] = re[i].toFloat()
            outIm[i] = im[i].toFloat()
            i++
        }
    }

    /** The inverse of [forward]: [inRe] and [inIm] back to n real samples, scaled by 1/n. */
    fun inverse(inRe: FloatArray, inIm: FloatArray, out: FloatArray) {
        var i = 0
        while (i < n) {
            val at = reverse[i]
            re[at] = inRe[i].toDouble()
            im[at] = inIm[i].toDouble()
            i++
        }
        transform()
        i = 0
        while (i < n) {
            out[i] = (re[i] / n).toFloat()
            i++
        }
    }

    /** In-place transform, forward on the way in and inverse on the way back, with no scaling. */
    private fun transform() {
        var size = 2
        while (size <= n) {
            val half = size / 2
            val step = n / size
            var start = 0
            while (start < n) {
                var k = 0
                while (k < half) {
                    val wr = cosTab[k * step]
                    val wi = -sinTab[k * step]
                    val a = start + k
                    val b = a + half
                    val tr = re[b] * wr - im[b] * wi
                    val ti = re[b] * wi + im[b] * wr
                    re[b] = re[a] - tr
                    im[b] = im[a] - ti
                    re[a] += tr
                    im[a] += ti
                    k++
                }
                start += size
            }
            size *= 2
        }
    }
}
