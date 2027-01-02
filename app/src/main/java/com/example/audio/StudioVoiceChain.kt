package com.example.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * The voice numbers Make It Broadcast Ready runs, and every one of them adjustable.
 *
 * Each field is a step of the chain, not a description of it. [highPassHz] is where the rumble is
 * cut. [eqCutHz] with [eqCutDb] takes a little of the boxiness out and [eqBoostHz] with [eqBoostDb]
 * lifts the presence, both as wide as [eqQ]. The compressor works at [compThresholdDb] with
 * [compRatio], catching a peak in [compAttackMs] and letting go in [compReleaseMs], lifting the
 * result by [compMakeupDb]. The level is set to [targetLufs], the peaks are held at [truePeakDb],
 * and [targetLra] is the loudness range the recording is brought down to when it is wider than that.
 *
 * The defaults are the numbers a ten minute tutorial was finished with by hand: rumble out at
 * eighty five hertz, minus one and a half decibels at two hundred and fifty, plus one and a half at
 * three and a half kilohertz, three to one at minus eighteen with a fast attack and a short release,
 * minus sixteen LUFS, minus one and a half decibels of true peak, and a loudness range of eleven.
 */
data class StudioVoiceSettings(
    val highPassHz: Float = 85f,
    val eqCutHz: Float = 250f,
    val eqCutDb: Float = -1.5f,
    val eqBoostHz: Float = 3500f,
    val eqBoostDb: Float = 1.5f,
    val eqQ: Float = 1f,
    val compThresholdDb: Float = -18f,
    val compRatio: Float = 3f,
    val compAttackMs: Float = 8f,
    val compReleaseMs: Float = 120f,
    val compMakeupDb: Float = 2f,
    val targetLufs: Float = -16f,
    val truePeakDb: Float = -1.5f,
    val targetLra: Float = 11f
)

/**
 * The tone, the dynamics and the level of the one-press chain, as functions that can each be run on
 * their own.
 *
 * The order is the order a voice is treated in: the rumble below it goes first, so nothing after it
 * has to work on a wobble it cannot hear; then the two tone moves; then the compressor, which evens
 * the loud and quiet parts without squashing them; then the level, the loudness range and the true
 * peak. It changes no noise and repairs nothing: Make It Broadcast Ready is the tool that repairs
 * clicks and clips and takes the noise out, and either can follow the other.
 *
 * The same functions run on a recording held in memory and, through [StudioVoiceLong], on one read
 * from storage a chunk at a time, so a three hour lecture ends up the same as a ten second clip.
 */
object StudioVoiceChain {

    /** Below this peak there is nothing to lift: the recording is silence or a whisper. */
    const val MIN_PEAK = 300

    /** What one run did, and the line to speak about it. */
    data class Outcome(val pcm: ShortArray, val summary: String, val refused: String? = null)

    /** The same, for a stereo recording whose two channels are kept apart. */
    data class StereoOutcome(
        val left: ShortArray,
        val right: ShortArray,
        val summary: String,
        val refused: String? = null
    )

    /** How far the loudness range step may move any one stretch, up or down. */
    const val MAX_RANGE_ADJUST_DB = 12f

    /** How far ahead the limiter looks, so the gain is already down when a peak arrives. */
    const val LIMIT_LOOKAHEAD_MS = 5f

    /** How slowly the limiter lets go after a peak: slower than the syllables of speech. */
    const val LIMIT_RELEASE_MS = 150f

    /** Every setting, brought inside what the chain can actually do. */
    fun cleaned(s: StudioVoiceSettings): StudioVoiceSettings = s.copy(
        highPassHz = s.highPassHz.coerceIn(20f, 300f),
        eqCutHz = s.eqCutHz.coerceIn(80f, 900f),
        eqCutDb = s.eqCutDb.coerceIn(-12f, 6f),
        eqBoostHz = s.eqBoostHz.coerceIn(1000f, 9000f),
        eqBoostDb = s.eqBoostDb.coerceIn(-6f, 12f),
        eqQ = s.eqQ.coerceIn(0.3f, 4f),
        compThresholdDb = s.compThresholdDb.coerceIn(-40f, 0f),
        compRatio = s.compRatio.coerceIn(1f, 20f),
        compAttackMs = s.compAttackMs.coerceIn(0.5f, 200f),
        compReleaseMs = s.compReleaseMs.coerceIn(10f, 2000f),
        compMakeupDb = s.compMakeupDb.coerceIn(0f, 18f),
        targetLufs = s.targetLufs.coerceIn(-30f, -6f),
        truePeakDb = s.truePeakDb.coerceIn(-9f, -0.1f),
        targetLra = s.targetLra.coerceIn(1f, 30f)
    )

    // ------------------------------------------------------------------ the shape

    /** The rumble cut: one second order section at the corner, twelve decibels an octave. */
    fun highPass(samples: ShortArray, sampleRate: Int, hz: Float): ShortArray {
        if (samples.isEmpty()) return samples
        val sr = sampleRate.coerceAtLeast(8000)
        val work = FloatArray(samples.size) { samples[it].toFloat() }
        BroadcastChain.Biquad.highPass(sr.toDouble(), hz.coerceIn(20f, 300f).toDouble(), 0.7071067811865476)
            .applyInPlace(work)
        return ShortArray(samples.size) { work[it].roundToInt().coerceIn(-32767, 32767).toShort() }
    }

    /** The compressor, at the numbers the settings carry. */
    fun compress(samples: ShortArray, sampleRate: Int, s: StudioVoiceSettings): ShortArray {
        if (samples.isEmpty()) return samples
        val sr = sampleRate.coerceIn(8000, 96000)
        return BroadcastChain.compressor(
            samples,
            sr,
            thresholdDb = s.compThresholdDb.toDouble(),
            floorDb = -70.0,
            ratio = s.compRatio.toDouble(),
            attackMs = s.compAttackMs.toDouble(),
            releaseMs = s.compReleaseMs.toDouble(),
            makeupDb = s.compMakeupDb.toDouble()
        )
    }

    /** The two tone moves on their own: the boxiness out, the presence up. */
    fun tone(samples: ShortArray, sampleRate: Int, settings: StudioVoiceSettings): ShortArray {
        if (samples.isEmpty()) return samples
        val s = cleaned(settings)
        val sr = sampleRate.coerceIn(8000, 96000)
        var out = AudioEffectsProEngine.applySingleBandParametricEq(
            samples = samples,
            centerHz = s.eqCutHz,
            q = s.eqQ,
            gainDb = s.eqCutDb,
            sampleRate = sr
        )
        out = AudioEffectsProEngine.applySingleBandParametricEq(
            samples = out,
            centerHz = s.eqBoostHz,
            q = s.eqQ,
            gainDb = s.eqBoostDb,
            sampleRate = sr
        )
        return out
    }

    /** The tone and the dynamics in the order they run: rumble, tone, compressor. */
    fun shape(samples: ShortArray, sampleRate: Int, settings: StudioVoiceSettings): ShortArray {
        if (samples.isEmpty()) return samples
        val s = cleaned(settings)
        val sr = sampleRate.coerceIn(8000, 96000)
        return compress(tone(highPass(samples, sr, s.highPassHz), sr, s), sr, s)
    }

    // ------------------------------------------------------------------ the whole job

    /**
     * Runs the whole job over a recording held in memory: the dead air shortened first if it was
     * asked for, then the rumble cut, the tone, the compressor, the level, the loudness range and
     * the true peak.
     */
    fun run(
        pcm: ShortArray,
        sampleRate: Int,
        settings: StudioVoiceSettings = StudioVoiceSettings(),
        trimGaps: Boolean = false,
        gapSettings: SilenceSettings = SilenceSettings(),
        onProgress: (Int) -> Unit = {}
    ): Outcome {
        if (pcm.isEmpty()) return Outcome(pcm, "", "There is nothing to work on.")
        val s = cleaned(settings)
        val sr = sampleRate.coerceIn(8000, 96000)
        var peak = 0
        for (sample in pcm) {
            val a = abs(sample.toInt())
            if (a > peak) peak = a
        }
        if (peak < MIN_PEAK) {
            return Outcome(
                pcm,
                "",
                "This recording is too quiet to work with. Record it again, closer to the microphone."
            )
        }
        var out = pcm
        var gapWords = ""
        if (trimGaps) {
            val trimmed = SilenceRemover.removeSilenceOutcome(pcm, sr, gapSettings)
            out = trimmed.first
            if (trimmed.second.pauses > 0) gapWords = SilenceRemover.describe(trimmed.second) + " "
        }
        onProgress(10)
        val shaped = shape(out, sr, s)
        onProgress(50)
        val counter = LoudnessBlocks.of(shaped, sr)
        val measured = counter.integratedLufs()
        val blocks = counter.blocks()
        val rangeBefore = loudnessRange(blocks)
        onProgress(70)
        val gainDb = levelGainDb(measured, s.targetLufs)
        val curve = rangeCurve(blocks, s.targetLra)
        val finished = applyLevel(shaped, sr, gainDb, curve, stepSamples(sr), s.truePeakDb)
        onProgress(100)
        val reached = LoudnessBlocks.of(finished, sr).integratedLufs()
        return Outcome(
            finished,
            "Studio voice. " + gapWords + summaryWords(s, measured, rangeBefore, reached),
            null
        )
    }

    /**
     * The same job over a stereo recording. The pauses are found on a mono mixdown and the same cut
     * is made in both channels, so they never drift apart, and the level is measured once and given
     * to both, so the balance between them is untouched.
     */
    fun runStereo(
        left: ShortArray,
        right: ShortArray,
        sampleRate: Int,
        settings: StudioVoiceSettings = StudioVoiceSettings(),
        trimGaps: Boolean = false,
        gapSettings: SilenceSettings = SilenceSettings(),
        onProgress: (Int) -> Unit = {}
    ): StereoOutcome {
        if (left.isEmpty() || right.size != left.size) {
            return StereoOutcome(left, right, "", "There is nothing to work on.")
        }
        val s = cleaned(settings)
        val sr = sampleRate.coerceIn(8000, 96000)
        var peak = 0
        for (sample in left) {
            val a = abs(sample.toInt())
            if (a > peak) peak = a
        }
        for (sample in right) {
            val a = abs(sample.toInt())
            if (a > peak) peak = a
        }
        if (peak < MIN_PEAK) {
            return StereoOutcome(
                left,
                right,
                "",
                "This recording is too quiet to work with. Record it again, closer to the microphone."
            )
        }
        var outLeft = left
        var outRight = right
        var gapWords = ""
        if (trimGaps) {
            val spans = SilenceRemover.findSilencesStereo(left, right, sr, gapSettings)
            if (spans.isNotEmpty()) {
                outLeft = SilenceRemover.removeSilenceSpans(left, sr, gapSettings, spans)
                outRight = SilenceRemover.removeSilenceSpans(right, sr, gapSettings, spans)
                val savedMs = ((left.size - outLeft.size).toLong() * 1000L / sr).coerceAtLeast(0L)
                gapWords = SilenceRemover.describe(SilenceOutcome(spans.size, savedMs)) + " "
            }
        }
        onProgress(10)
        val shapedLeft = shape(outLeft, sr, s)
        onProgress(35)
        val shapedRight = shape(outRight, sr, s)
        onProgress(55)
        val counter = LoudnessBlocks(sr)
        counter.feedStereo(shapedLeft, shapedRight, shapedLeft.size)
        val measured = counter.integratedLufs()
        val blocks = counter.blocks()
        val rangeBefore = loudnessRange(blocks)
        onProgress(75)
        val gainDb = levelGainDb(measured, s.targetLufs)
        val curve = rangeCurve(blocks, s.targetLra)
        val step = stepSamples(sr)
        val finishedLeft = applyLevel(shapedLeft, sr, gainDb, curve, step, s.truePeakDb)
        onProgress(90)
        val finishedRight = applyLevel(shapedRight, sr, gainDb, curve, step, s.truePeakDb)
        onProgress(100)
        // The level is read from the finished stereo pair, so the number spoken is the number in the file.
        val reachedCounter = LoudnessBlocks(sr)
        reachedCounter.feedStereo(finishedLeft, finishedRight, finishedLeft.size)
        val reached = reachedCounter.integratedLufs()
        return StereoOutcome(
            finishedLeft,
            finishedRight,
            "Studio voice. " + gapWords + summaryWords(s, measured, rangeBefore, reached),
            null
        )
    }

    // ------------------------------------------------------------------ the level

    /** The overall gain in decibels that lands the recording on the target loudness. */
    fun levelGainDb(measuredLufs: Float, targetLufs: Float): Float =
        if (measuredLufs <= -68f) 0f else (targetLufs - measuredLufs).coerceIn(-24f, 24f)

    /** How many samples of the level pass are held in floating point at a time. */
    const val LEVEL_BLOCK = 65536

    /**
     * Applies the level and the loudness range curve, then holds the peaks with [PeakLimiter].
     *
     * [curveDb] holds one value per step of [stepSamples] samples; it is followed with a straight
     * line between steps, so a correction never arrives as a step of its own.
     *
     * The gain used to be applied straight into sixteen bit samples and held inside full scale
     * before the limiter ran, so every peak the loudness gain lifted above full scale was squared
     * off first and the limiter only ever saw a signal that had already been clipped. A phone
     * recording of speech usually needs between eight and twenty decibels to reach minus sixteen
     * LUFS, and at that gain the clipping is thousands of flattened peaks a second, which is heard
     * as a harsh, crackling voice. The gain and the curve now stay in floating point until the
     * limiter has done its work, a block at a time, so a long recording in memory costs no more
     * than it did before.
     */
    fun applyLevel(
        samples: ShortArray,
        sampleRate: Int,
        gainDb: Float,
        curveDb: FloatArray,
        stepSamples: Int,
        ceilingDb: Float
    ): ShortArray {
        if (samples.isEmpty()) return samples
        val sr = sampleRate.coerceIn(8000, 96000)
        val step = stepSamples.coerceAtLeast(1)
        val curve = if (curveDb.isEmpty()) floatArrayOf(0f) else curveDb
        val gain = 10.0.pow(gainDb / 20.0)
        val limiter = PeakLimiter(sr, ceilingDb)
        val out = ShortArray(samples.size)
        val block = DoubleArray(min(samples.size, LEVEL_BLOCK))
        var write = 0
        var start = 0
        while (start < samples.size) {
            val count = min(block.size, samples.size - start)
            for (k in 0 until count) {
                val i = start + k
                val index = (i / step).coerceAtMost(curve.size - 1)
                val next = min(index + 1, curve.size - 1)
                val within = ((i - index * step).toDouble() / step.toDouble()).coerceIn(0.0, 1.0)
                val db = curve[index] + (curve[next] - curve[index]) * within
                block[k] = samples[i].toDouble() * gain * 10.0.pow(db / 20.0)
            }
            for (k in 0 until count) {
                val held = limiter.push(block[k])
                if (!held.isNaN() && write < out.size) {
                    out[write] = quantise(held)
                    write++
                }
            }
            start += count
        }
        for (held in limiter.finish()) {
            if (write < out.size) {
                out[write] = quantise(held)
                write++
            }
        }
        return if (write == out.size) out else out.copyOf(write)
    }

    /** One sample as sixteen bit, held inside full scale. */
    fun quantise(value: Double): Short = value.roundToInt().coerceIn(-32767, 32767).toShort()

    /**
     * The true peak limiter, in floating point, over a whole array or a chunk at a time.
     *
     * It looks five milliseconds ahead, so the gain is already down when a peak arrives instead of
     * being pulled down after it has gone past, and it lets go over a hundred and fifty
     * milliseconds, so the level comes back between words rather than after every syllable. A
     * sample comes out five milliseconds after it went in, which is what the lookahead costs; the
     * gain, the delay line and the running minimum are carried from one call to the next, so a
     * long recording limited a chunk at a time is limited exactly as a short one held in memory.
     */
    class PeakLimiter(sampleRate: Int, ceilingDb: Float) {
        private val sr = sampleRate.coerceIn(8000, 96000)
        private val ceiling = 32767.0 * 10.0.pow(ceilingDb.coerceIn(-60f, 0f) / 20.0)
        private val look = ((LIMIT_LOOKAHEAD_MS / 1000.0) * sr).toInt().coerceAtLeast(1)
        private val ringSize = look + 2
        private val waiting = DoubleArray(look)
        private val smallest = DoubleArray(ringSize)
        private val smallestAt = LongArray(ringSize)
        private var head = 0L
        private var tail = 0L
        private var pushed = 0L
        private var gain = 1.0
        private val attack = 1.0 - kotlin.math.exp(-1.0 / (0.001 * sr))
        private val release = 1.0 - kotlin.math.exp(-1.0 / ((LIMIT_RELEASE_MS / 1000.0) * sr))

        /** The gain one sample needs to sit under the ceiling. */
        private fun needed(level: Double): Double {
            val size = abs(level)
            return if (size > ceiling) ceiling / size else 1.0
        }

        /**
         * Takes one sample and gives back the sample from five milliseconds ago, held under the
         * ceiling, or NaN when nothing is ready yet.
         */
        fun push(level: Double): Double {
            val need = needed(level)
            while (tail > head && smallest[((tail - 1) % ringSize).toInt()] >= need) tail--
            smallest[(tail % ringSize).toInt()] = need
            smallestAt[(tail % ringSize).toInt()] = pushed
            tail++
            val oldest = pushed - look
            while (tail > head && smallestAt[(head % ringSize).toInt()] < oldest) head++
            val slot = (pushed % look).toInt()
            val delayed = waiting[slot]
            waiting[slot] = level
            pushed++
            if (pushed <= look) return Double.NaN
            return emit(delayed)
        }

        /** The last five milliseconds, once there is nothing left to push. */
        fun finish(): DoubleArray {
            val out = DoubleArray(look)
            for (k in 0 until look) {
                val at = pushed + k
                val oldest = at - look
                while (tail > head && smallestAt[(head % ringSize).toInt()] < oldest) head++
                val slot = (at % look).toInt()
                out[k] = emit(waiting[slot])
                waiting[slot] = 0.0
            }
            return out
        }

        /** Follows the running minimum, then holds the result under the ceiling. */
        private fun emit(level: Double): Double {
            val target = if (tail > head) smallest[(head % ringSize).toInt()] else 1.0
            gain = if (target < gain) {
                gain + (target - gain) * attack
            } else {
                gain + (target - gain) * release
            }
            return (level * gain).coerceIn(-ceiling, ceiling)
        }
    }

    // ------------------------------------------------------------------ loudness range

    /** One hop of the loudness measurement: a tenth of a second, as the rest of the app uses. */
    fun hopSamples(sampleRate: Int): Int = (sampleRate.coerceIn(8000, 96000) * 0.1).toInt().coerceAtLeast(16)

    /** How many hops make one loudness range block: three seconds. */
    const val BLOCK_HOPS = 30

    /** How many hops apart the loudness range blocks start: half a second. */
    const val STEP_HOPS = 5

    /** The step, in samples, that one value of a loudness range curve covers. */
    fun stepSamples(sampleRate: Int): Int = hopSamples(sampleRate) * STEP_HOPS

    /**
     * Loudness, read a hop at a time, so the same numbers come out of a recording held in memory
     * and one read from storage a chunk at a time.
     *
     * The weighting is the one ITU-R BS.1770 uses and the one the app already measures with: a high
     * pass at thirty eight hertz and the high shelf above fifteen hundred. Two figures are taken
     * from it: the integrated loudness of the whole recording, and the loudness of each three second
     * block, which is what the loudness range is read from.
     */
    class LoudnessBlocks(sampleRate: Int) {
        private val rate = sampleRate.coerceIn(8000, 96000)
        private val hop = hopSamples(rate)
        private val hopSum = ArrayList<Double>()
        private val hopCount = ArrayList<Int>()
        private var currentSum = 0.0
        private var currentCount = 0
        private var prevIn = 0.0
        private var prevHp = 0.0
        private var prevLp = 0.0
        private var prevInB = 0.0
        private var prevHpB = 0.0
        private var prevLpB = 0.0
        private val hpAlpha: Double
        private val shelfAlpha: Double

        init {
            val hpRc = 1.0 / (2.0 * PI * 38.0)
            val dt = 1.0 / rate.toDouble()
            hpAlpha = hpRc / (hpRc + dt)
            val shelfRc = 1.0 / (2.0 * PI * 1500.0)
            shelfAlpha = shelfRc / (shelfRc + dt)
        }

        /** Feeds [count] samples of one channel, or of a mixdown when the recording is stereo. */
        fun feed(samples: ShortArray, count: Int) {
            val limit = count.coerceAtMost(samples.size)
            var i = 0
            while (i < limit) {
                val x = samples[i].toDouble() / 32768.0
                val hp = hpAlpha * (prevHp + x - prevIn)
                prevIn = x
                prevHp = hp
                prevLp += (1.0 - shelfAlpha) * (hp - prevLp)
                val high = hp - prevLp
                val weighted = hp + 0.585 * high
                currentSum += weighted * weighted
                currentCount++
                if (currentCount >= hop) {
                    hopSum.add(currentSum)
                    hopCount.add(currentCount)
                    currentSum = 0.0
                    currentCount = 0
                }
                i++
            }
        }

        /**
         * Feeds [count] frames of a stereo pair. The two channels' weighted energies are added
         * together, which is what BS.1770 does for stereo, so the loudness of a stereo recording
         * is its real stereo loudness and not the mono mixdown three decibels below it.
         */
        fun feedStereo(left: ShortArray, right: ShortArray, count: Int) {
            val limit = count.coerceAtMost(min(left.size, right.size))
            var i = 0
            while (i < limit) {
                val xa = left[i].toDouble() / 32768.0
                val hpa = hpAlpha * (prevHp + xa - prevIn)
                prevIn = xa
                prevHp = hpa
                prevLp += (1.0 - shelfAlpha) * (hpa - prevLp)
                val wa = hpa + 0.585 * (hpa - prevLp)
                val xb = right[i].toDouble() / 32768.0
                val hpb = hpAlpha * (prevHpB + xb - prevInB)
                prevInB = xb
                prevHpB = hpb
                prevLpB += (1.0 - shelfAlpha) * (hpb - prevLpB)
                val wb = hpb + 0.585 * (hpb - prevLpB)
                currentSum += wa * wa + wb * wb
                currentCount++
                if (currentCount >= hop) {
                    hopSum.add(currentSum)
                    hopCount.add(currentCount)
                    currentSum = 0.0
                    currentCount = 0
                }
                i++
            }
        }

        /** The integrated loudness of everything fed so far, gated the way the app gates it. */
        fun integratedLufs(): Float {
            flushPartial()
            val n = hopSum.size
            if (n == 0) return -70f
            val windowHops = 4
            val powers = ArrayList<Double>()
            var start = 0
            while (start + windowHops <= n) {
                var sum = 0.0
                var count = 0
                for (h in start until start + windowHops) {
                    sum += hopSum[h]
                    count += hopCount[h]
                }
                if (count > 0) {
                    val meanSq = sum / count
                    if (meanSq > 1e-12) {
                        val lufs = -0.691 + 10.0 * log10(meanSq)
                        if (lufs > -70.0) powers.add(meanSq)
                    }
                }
                start++
            }
            if (powers.isEmpty()) return -70f
            var total = 0.0
            for (p in powers) total += p
            val absoluteMean = total / powers.size.toDouble()
            val absoluteLufs = -0.691 + 10.0 * log10(absoluteMean.coerceAtLeast(1e-12))
            val relativePower = 10.0.pow((absoluteLufs - 10.0 + 0.691) / 10.0)
            var gatedSum = 0.0
            var gatedCount = 0
            for (p in powers) {
                if (p >= relativePower) {
                    gatedSum += p
                    gatedCount++
                }
            }
            val finalMean = if (gatedCount > 0) gatedSum / gatedCount.toDouble() else absoluteMean
            return (-0.691 + 10.0 * log10(finalMean.coerceAtLeast(1e-12))).toFloat()
        }

        /** The loudness of each three second block, one value every half second. */
        fun blocks(): FloatArray {
            flushPartial()
            val n = hopSum.size
            if (n == 0) return FloatArray(0)
            val values = ArrayList<Float>()
            if (n < BLOCK_HOPS) {
                var sum = 0.0
                var count = 0
                for (h in 0 until n) {
                    sum += hopSum[h]
                    count += hopCount[h]
                }
                values.add(blockLufs(sum, count))
                return FloatArray(values.size) { values[it] }
            }
            var start = 0
            while (start + BLOCK_HOPS <= n) {
                var sum = 0.0
                var count = 0
                for (h in start until start + BLOCK_HOPS) {
                    sum += hopSum[h]
                    count += hopCount[h]
                }
                values.add(blockLufs(sum, count))
                start += STEP_HOPS
            }
            return FloatArray(values.size) { values[it] }
        }

        private fun blockLufs(sum: Double, count: Int): Float {
            if (count <= 0) return -70f
            val meanSq = sum / count
            if (meanSq <= 1e-12) return -70f
            return (-0.691 + 10.0 * log10(meanSq)).toFloat()
        }

        private fun flushPartial() {
            if (currentCount > 0) {
                hopSum.add(currentSum)
                hopCount.add(currentCount)
                currentSum = 0.0
                currentCount = 0
            }
        }

        companion object {
            /** Measures a recording held in memory in one go. */
            fun of(samples: ShortArray, sampleRate: Int): LoudnessBlocks {
                val counter = LoudnessBlocks(sampleRate)
                counter.feed(samples, samples.size)
                return counter
            }
        }
    }

    /**
     * The loudness range of a recording, in loudness units: the distance between the quiet tenth
     * and the loud ninety fifth percentile of its three second blocks, with the blocks far below the
     * rest left out, as EBU R128 measures it.
     */
    fun loudnessRange(blocks: FloatArray): Float {
        val valid = blocks.filter { it > -70f }
        if (valid.size < 3) return 0f
        var total = 0.0
        for (b in valid) total += 10.0.pow((b + 0.691) / 10.0)
        val mean = total / valid.size.toDouble()
        val relativeGate = (-0.691 + 10.0 * log10(mean.coerceAtLeast(1e-12))) - 20.0
        val kept = valid.filter { it >= relativeGate }.sorted()
        if (kept.size < 2) return 0f
        val low = kept[((kept.size - 1) * 0.10).roundToInt().coerceIn(0, kept.size - 1)]
        val high = kept[((kept.size - 1) * 0.95).roundToInt().coerceIn(0, kept.size - 1)]
        return (high - low).coerceAtLeast(0f)
    }

    /**
     * The correction, one value per block, that keeps the loudest passages from running away with
     * the level.
     *
     * A block louder than the middle of the recording plus half the target is eased down to that
     * bound; nothing is ever lifted, because lifting a quiet passage lifts the room noise in it and
     * the level is set afterwards anyway. A range already at or under the target gets nothing at
     * all, and no block is ever moved more than [MAX_RANGE_ADJUST_DB]. The result is smoothed over
     * five blocks, two and a half seconds, so the correction follows a passage rather than a word.
     */
    fun rangeCurve(blocks: FloatArray, targetLra: Float): FloatArray {
        if (blocks.isEmpty()) return floatArrayOf(0f)
        val valid = blocks.filter { it > -70f }.sorted()
        if (valid.size < 3) return FloatArray(blocks.size) { 0f }
        val middle = valid[valid.size / 2]
        val ceiling = middle + (targetLra.coerceAtLeast(0.5f) / 2f)
        val raw = FloatArray(blocks.size)
        for (i in blocks.indices) {
            raw[i] = if (blocks[i] <= -70f) {
                0f
            } else {
                (ceiling - blocks[i]).coerceIn(-MAX_RANGE_ADJUST_DB, 0f)
            }
        }
        val smoothed = FloatArray(raw.size)
        for (i in raw.indices) {
            var sum = 0f
            var count = 0
            val from = max(0, i - 2)
            val to = min(raw.size - 1, i + 2)
            for (j in from..to) {
                sum += raw[j]
                count++
            }
            smoothed[i] = sum / count
        }
        // Each block is a three second window whose centre is one and a half seconds after its
        // start, and the curve is applied from the start of its step. The curve is moved forward
        // by that half window, three steps of half a second, so the ease lands on the loud passage
        // itself instead of arriving two and a half seconds before it.
        val halfWindowSteps = (BLOCK_HOPS / 2) / STEP_HOPS
        if (halfWindowSteps <= 0 || smoothed.size <= halfWindowSteps) return smoothed
        val aligned = FloatArray(smoothed.size)
        for (i in smoothed.indices) {
            aligned[i] = smoothed[(i - halfWindowSteps).coerceAtLeast(0)]
        }
        return aligned
    }

    // ------------------------------------------------------------------ the words

    fun tenths(value: Float): String {
        val rounded = (value * 10f).roundToInt()
        val whole = rounded / 10
        val part = abs(rounded % 10)
        return if (part == 0) whole.toString() else whole.toString() + "." + part.toString()
    }

    fun hertz(value: Float): String {
        val rounded = value.roundToInt()
        return if (rounded >= 1000) {
            val thousands = rounded / 1000
            val rest = rounded % 1000
            if (rest == 0) {
                thousands.toString() + " kilohertz"
            } else {
                thousands.toString() + " kilohertz " + rest.toString() + " hertz"
            }
        } else {
            rounded.toString() + " hertz"
        }
    }

    /**
     * The tone, dynamics and level part of the spoken summary, naming every number used.
     *
     * [reachedLufs] is the loudness the finished recording actually landed on. Holding the peaks
     * takes a little of the level with it, so on a take with a wide range the target is not always
     * reached; when that happens the summary says the level it has instead of the level it wanted,
     * because a number he is told should be a number the file has.
     */
    fun summaryWords(
        settings: StudioVoiceSettings,
        measuredLufs: Float,
        rangeBefore: Float,
        reachedLufs: Float = Float.NaN
    ): String {
        val s = cleaned(settings)
        val toneLine = if (abs(s.eqCutDb) < 0.05f && abs(s.eqBoostDb) < 0.05f) {
            "the tone was left alone, "
        } else {
            hertz(s.eqCutHz) + " trimmed by " + tenths(abs(s.eqCutDb)) + " decibels, " +
                hertz(s.eqBoostHz) + " lifted by " + tenths(s.eqBoostDb) + " decibels, "
        }
        val levelLine = when {
            measuredLufs <= -68f -> "the level was left as it was because there was nothing to measure, "
            reachedLufs.isNaN() || abs(reachedLufs - s.targetLufs) <= 0.6f ->
                "level set to " + tenths(s.targetLufs) + " LUFS, "
            else -> "level at " + tenths(reachedLufs) + " LUFS, the most the peaks would allow toward " +
                tenths(s.targetLufs) + " LUFS, "
        }
        val rangeLine = if (rangeBefore <= 0f) {
            "the loudness range could not be measured, "
        } else if (rangeBefore <= s.targetLra) {
            "loudness range " + tenths(rangeBefore) + ", already inside the target of " + tenths(s.targetLra) + ", "
        } else {
            "loudness range " + tenths(rangeBefore) + ", with the loudest passages eased toward " +
                tenths(s.targetLra) + ", "
        }
        return "rumble cut below " + hertz(s.highPassHz) + ", " + toneLine +
            "compressed at " + tenths(abs(s.compThresholdDb)) + " decibels with a " + tenths(s.compRatio) +
            " to one ratio, " + tenths(s.compAttackMs) + " milliseconds to catch a peak and " +
            tenths(s.compReleaseMs) + " to let go, " + levelLine + rangeLine +
            "and peaks held at " + tenths(abs(s.truePeakDb)) + " decibels."
    }
}
