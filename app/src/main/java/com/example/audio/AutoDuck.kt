package com.example.audio

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Auto-duck: lowers a bed (music, room tone, a second voice) under a voice, using the voice's own
 * measured level rather than a fixed number, and without assuming which track is "the original".
 *
 * The output is a compact per-frame gain curve, one value every [frameMs] milliseconds, so a caller
 * with a long bed never has to hold a per-sample envelope in memory. A caller that wants samples
 * back can use [apply].
 *
 * Rules kept deliberately plain so they can be tested:
 *  - only frames where the voice is actually speaking are ducked;
 *  - a short lookahead starts the dip just before the voice, and a hangover keeps it through pauses;
 *  - the dip depth is a gain, so 0.25 means the bed drops to a quarter;
 *  - nothing is ducked outside the voice's own span.
 */
object AutoDuck {

    data class Plan(
        /** One gain per frame, starting at sample 0 of the bed. */
        val gains: FloatArray,
        val frameSamples: Int,
        val speechFrames: Int,
        val totalFrames: Int,
        /** The level the detector settled on, in the same units as the samples. */
        val threshold: Float,
        val peakLevel: Float
    ) {
        val speechSeconds: Double get() = speechFrames * frameSamples / 44_100.0
        fun gainAt(sampleIndex: Int): Float {
            if (gains.isEmpty()) return 1f
            val frame = (sampleIndex / frameSamples).coerceIn(0, gains.lastIndex)
            return gains[frame]
        }
    }

    private fun frameLevels(pcm: ShortArray, frameSamples: Int, start: Int, end: Int): FloatArray {
        val firstFrame = start / frameSamples
        val lastFrame = ((end - 1).coerceAtLeast(start)) / frameSamples
        if (lastFrame < firstFrame) return FloatArray(0)
        val out = FloatArray(lastFrame - firstFrame + 1)
        for (f in out.indices) {
            val from = max(start, (firstFrame + f) * frameSamples)
            val to = min(end, (firstFrame + f + 1) * frameSamples)
            if (to <= from) continue
            var sum = 0.0
            var peak = 0f
            for (i in from until to) {
                val v = pcm[i].toFloat()
                sum += v * v
                if (abs(v) > peak) peak = abs(v)
            }
            val rms = kotlin.math.sqrt(sum / (to - from)).toFloat()
            out[f] = max(rms, peak * 0.35f)
        }
        return out
    }

    private fun percentile(sorted: FloatArray, fraction: Double): Float {
        if (sorted.isEmpty()) return 0f
        val index = ((sorted.size - 1) * fraction).roundToInt().coerceIn(0, sorted.lastIndex)
        return sorted[index]
    }

    /**
     * Builds the gain curve for a bed of [bedSamples] samples ducked under [voice], which itself
     * starts at [voiceStartMs] in the bed's timeline.
     */
    fun plan(
        bedSamples: Int,
        voice: ShortArray,
        voiceStartMs: Long = 0L,
        depth: Float = 0.25f,
        sampleRate: Int = StudioAudioProcessor.SAMPLE_RATE,
        frameMs: Int = 10,
        /**
         * The detector and fade settings. The default is exactly what this engine did before any
         * preset existed, so an existing caller keeps the same curve.
         */
        tuning: DuckTuning = DuckTuning.APP_DEFAULT
    ): Plan {
        val sr = sampleRate.coerceAtLeast(8_000)
        val windowMs = if (tuning.analysisWindowMs > 0) tuning.analysisWindowMs else frameMs
        val frameSamples = ((windowMs / 1000.0) * sr).roundToInt().coerceAtLeast(16)
        val totalFrames = ((bedSamples + frameSamples - 1) / frameSamples).coerceAtLeast(1)
        val gains = FloatArray(totalFrames) { 1f }
        if (voice.isEmpty() || bedSamples <= 0) return Plan(gains, frameSamples, 0, totalFrames, 0f, 0f)

        val startSample = ((voiceStartMs.coerceAtLeast(0L) / 1000.0) * sr).roundToInt()
        val voiceEnd = min(bedSamples, startSample + voice.size)
        if (voiceEnd <= startSample) return Plan(gains, frameSamples, 0, totalFrames, 0f, 0f)

        val levels = frameLevels(voice, frameSamples, 0, voice.size)
        if (levels.isEmpty()) return Plan(gains, frameSamples, 0, totalFrames, 0f, 0f)
        val sorted = levels.sortedArray()
        val low = percentile(sorted, 0.15)
        val high = percentile(sorted, 0.90)
        val autoThreshold = if (low > 60f && high > low * 2.2f) {
            // A voice over a quiet floor: sit between the floor and the speech level.
            max(120f, min(low * 1.85f + (high - low) * 0.14f, high * 0.45f))
        } else {
            max(120f, min(high * 0.35f, 900f))
        }
        // A preset brings the site's own silence threshold in dBFS. Without one the detector keeps
        // measuring the voice exactly as it always has.
        val threshold = tuning.silenceThresholdDb?.let { db ->
            (32768.0 * 10.0.pow(db / 20.0)).toFloat().coerceIn(40f, 30_000f)
        } ?: autoThreshold
        val rawActive = BooleanArray(levels.size) { levels[it] >= threshold }
        // A preset can ask for the voice to last a moment before the music drops.
        val minSpeechFrames = ((tuning.minSpeechMs.coerceAtLeast(0) / 1000.0) * sr / frameSamples).roundToInt()
        val active = BooleanArray(levels.size)
        if (minSpeechFrames <= 1) {
            for (f in rawActive.indices) active[f] = rawActive[f]
        } else {
            var run = 0
            for (f in rawActive.indices) {
                if (rawActive[f]) {
                    run++
                    if (run >= minSpeechFrames) {
                        for (k in (f - run + 1)..f) {
                            if (k in active.indices) active[k] = true
                        }
                    }
                } else {
                    run = 0
                }
            }
        }

        val lookahead = ((tuning.lookaheadMs.coerceAtLeast(0) / 1000.0 * sr) / frameSamples).roundToInt().coerceIn(0, 60)
        val hangover = ((tuning.hangoverMs.coerceAtLeast(0) / 1000.0 * sr) / frameSamples).roundToInt().coerceIn(0, 600)
        val ducked = BooleanArray(levels.size)
        var hold = 0
        for (f in levels.indices) {
            var speaking = active[f]
            if (!speaking) {
                val end = min(levels.lastIndex, f + lookahead)
                for (k in (f + 1)..end) if (active[k]) { speaking = true; break }
            }
            if (speaking) { hold = hangover; ducked[f] = true } else if (hold > 0) { hold--; ducked[f] = true }
        }

        val target = depth.coerceIn(0.02f, 1.0f)
        val attack = (1.0 - exp(-1.0 / (tuning.attackMs.coerceAtLeast(1) / 1000.0 * sr / frameSamples))).toFloat()
        val release = (1.0 - exp(-1.0 / (tuning.releaseMs.coerceAtLeast(1) / 1000.0 * sr / frameSamples))).toFloat()
        var gain = 1f
        var speechFrames = 0
        for (f in 0 until totalFrames) {
            val voiceFrame = f - (startSample / frameSamples)
            val wanted = if (voiceFrame in ducked.indices && ducked[voiceFrame]) {
                speechFrames++
                target
            } else {
                1f
            }
            val alpha = if (wanted < gain) attack else release
            gain += (wanted - gain) * alpha
            gains[f] = gain.coerceIn(0.01f, 1f)
        }
        return Plan(gains, frameSamples, speechFrames, totalFrames, threshold, sorted.last())
    }

    /** Convenience for tests and short beds: the bed with the gain curve applied. */
    fun apply(bed: ShortArray, plan: Plan): ShortArray {
        if (bed.isEmpty() || plan.gains.isEmpty()) return bed.copyOf()
        val out = ShortArray(bed.size)
        for (i in bed.indices) out[i] = (bed[i] * plan.gainAt(i)).toInt().coerceIn(-32767, 32767).toShort()
        return out
    }

    /** How far the bed was actually taken down, in dB, over the whole bed. */
    fun appliedDuckDb(plan: Plan): Float {
        if (plan.gains.isEmpty()) return 0f
        val minimum = plan.gains.min()
        return (20.0 * kotlin.math.log10(minimum.coerceAtLeast(0.0001f))).toFloat()
    }
}
