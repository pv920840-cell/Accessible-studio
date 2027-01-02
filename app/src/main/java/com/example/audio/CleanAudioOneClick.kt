package com.example.audio

import kotlin.math.abs

/**
 * The five steps of the tutorial in one press, and nothing else.
 *
 * The peaks first, so every step after it works at a known level. Then the noise, taken out with a
 * profile learned from the first thirty seconds of this recording. Then everything below ninety five
 * hertz rolled off, which is the low rolloff a voice wants. Then a compressor at minus fifteen
 * decibels and two point seven to one. Then the peaks set to minus 0.3 dBFS, with a true peak
 * limiter at the same ceiling so the loudest moment lands where the tutorial puts it and the file
 * cannot clip.
 *
 * This is not Make It Broadcast Ready and it does not replace it. Broadcast Ready repairs clicks,
 * finds the fan's own tones, shapes the tone, de-esses and sets the loudness to minus 16 LUFS. This
 * one is the five steps and stops.
 */
object CleanAudioOneClick {

    /** What happened, or why nothing did. */
    data class Outcome(
        val pcm: ShortArray,
        val summary: String,
        val refused: String? = null
    )

    /** Below this peak there is nothing to lift: the recording is silence or a whisper. */
    private const val MIN_PEAK = 300

    /** The profile is learned from the first thirty seconds, the same as the other one-press tool. */
    private const val HEAD_SECONDS = 30

    /** Low rolloff for speech: everything below this is taken out. */
    private const val ROLLOFF_HZ = 95f

    private const val COMP_THRESHOLD_DB = -15.0
    private const val COMP_RATIO = 2.7

    /** The peak ceiling the finished file is held to. */
    private const val CEILING_DB = -0.3f

    /**
     * Runs one step, writing down the step name if it cannot be done, and returning a fallback so
     * the rest of the chain still runs. A silent button is a broken button.
     */
    private fun <T> guarded(failed: MutableList<String>, stage: String, fallback: T, work: () -> T): T = try {
        work()
    } catch (t: Throwable) {
        failed.add(stage)
        com.example.util.StudioErrorReport.report(
            null,
            "Clean Audio in One Click: " + stage,
            t,
            "The " + stage + " step of the one-click chain stopped.",
            "The " + stage + " step could not be done."
        )
        fallback
    }

    /**
     * Runs the five steps. [onProgress] gets 0 to 100 in steps of five or more, so a screen reader
     * hears quarters and not a stream of numbers.
     */
    fun run(pcm: ShortArray, sampleRate: Int, onProgress: (Int) -> Unit = {}): Outcome {
        if (pcm.isEmpty()) {
            return Outcome(pcm, "", "There is nothing to work on.")
        }
        val rate = sampleRate.coerceIn(8000, 96000)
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

        // Every step that throws is named here, so the line he hears cannot describe it as done.
        val failedSteps = mutableListOf<String>()

        // 1. The peaks, so every step after this works at a known level.
        val startGain = PeakNormalize.gainFor(peak)
        val startWords = PeakNormalize.words(peak, startGain)
        var out = PeakNormalize.apply(pcm, startGain)
        onProgress(15)

        // 2. The noise, with a profile learned from the head of this recording.
        val headFrames = minOf(out.size, rate * HEAD_SECONDS)
        val head = if (headFrames > 0) out.copyOfRange(0, headFrames) else ShortArray(0)
        val profile = guarded(failedSteps, "noise profile", null as FloatArray?) {
            PodcastCleaner.learnedProfile(head, rate)
        }
        val cleaned = guarded(failedSteps, "noise", out as ShortArray?) {
            PodcastCleaner.processOffline(out, rate, PodcastStrength.MEDIUM, profile)
        }
        if (cleaned != null && cleaned.isNotEmpty()) out = cleaned
        onProgress(45)

        // 3. The low rolloff a voice wants.
        out = guarded(failedSteps, "low rolloff", out) {
            StudioAudioProcessor.applyHighPassFilter(out, ROLLOFF_HZ, rate)
        }
        onProgress(60)

        // 4. The compressor, at the numbers the tutorial uses.
        out = guarded(failedSteps, "compressor", out) {
            BroadcastChain.compressor(
                out,
                rate,
                thresholdDb = COMP_THRESHOLD_DB,
                floorDb = -40.0,
                ratio = COMP_RATIO,
                attackMs = 200.0,
                releaseMs = 1000.0,
                makeupDb = 0.0
            )
        }
        onProgress(80)

        // 5. The peaks at minus 0.3 dBFS, then the ceiling held by the limiter. Here the normalize
        // comes first and nothing undoes it, because this tool sets no loudness target: the peak is
        // the whole level statement, exactly as the tutorial's last step is.
        var endPeak = 0
        for (sample in out) {
            val a = abs(sample.toInt())
            if (a > endPeak) endPeak = a
        }
        val endGain = PeakNormalize.gainFor(endPeak)
        val endWords = PeakNormalize.words(endPeak, endGain)
        out = PeakNormalize.apply(out, endGain)
        out = guarded(failedSteps, "limiter", out) {
            StudioAudioProcessor.applyTruePeakLimiter(out, ceilingDb = CEILING_DB, releaseMs = 80.0f, sampleRate = rate)
        }
        onProgress(100)

        val summary = if (failedSteps.isEmpty()) {
            "Cleaned in one click. " + startWords +
                ", noise taken out with a profile learned from the first thirty seconds, " +
                "everything below ninety five hertz rolled off, compressed at minus 15 decibels and 2.7 to 1, " +
                endWords + ", and the peaks held at minus 0.3 decibels."
        } else {
            "Cleaned in one click, but " + failedSteps.joinToString(", ") +
                " did not run. The rest of the chain was applied."
        }
        return Outcome(out, summary, null)
    }

    /** What a stereo run did: both channels kept, never mixed down to mono. */
    data class StereoOutcome(
        val left: ShortArray,
        val right: ShortArray,
        val summary: String,
        val refused: String? = null
    )

    /**
     * The same five steps on a stereo recording. The noise profile and the peak are read from the
     * pair as one recording and the same steps run on both channels, so a stereo take stays stereo
     * instead of being mixed down to mono.
     */
    fun runStereo(
        left: ShortArray,
        right: ShortArray,
        sampleRate: Int,
        onProgress: (Int) -> Unit = {}
    ): StereoOutcome {
        if (left.isEmpty() || right.size != left.size) {
            val mono = run(left, sampleRate, onProgress)
            return StereoOutcome(mono.pcm, ShortArray(0), mono.summary, mono.refused)
        }
        val rate = sampleRate.coerceIn(8000, 96000)
        var peak = 0
        for (i in left.indices) {
            val a = abs(left[i].toInt())
            if (a > peak) peak = a
            val b = abs(right[i].toInt())
            if (b > peak) peak = b
        }
        if (peak < MIN_PEAK) {
            return StereoOutcome(
                left,
                right,
                "",
                "This recording is too quiet to work with. Record it again, closer to the microphone."
            )
        }
        val failedSteps = mutableListOf<String>()
        val startGain = PeakNormalize.gainFor(peak)
        val startWords = PeakNormalize.words(peak, startGain)
        var outL = PeakNormalize.apply(left, startGain)
        var outR = PeakNormalize.apply(right, startGain)
        onProgress(15)

        val headFrames = minOf(outL.size, rate * HEAD_SECONDS)
        val head = ShortArray(headFrames) { i -> ((outL[i].toInt() + outR[i].toInt()) / 2).toShort() }
        val profile = guarded(failedSteps, "noise profile", null as FloatArray?) {
            PodcastCleaner.learnedProfile(head, rate)
        }
        val cleanedL = guarded(failedSteps, "noise", outL as ShortArray?) {
            PodcastCleaner.processOffline(outL, rate, PodcastStrength.MEDIUM, profile)
        }
        val cleanedR = guarded(failedSteps, "noise", outR as ShortArray?) {
            PodcastCleaner.processOffline(outR, rate, PodcastStrength.MEDIUM, profile)
        }
        if (cleanedL != null && cleanedL.size == outL.size) outL = cleanedL
        if (cleanedR != null && cleanedR.size == outR.size) outR = cleanedR
        onProgress(45)

        outL = guarded(failedSteps, "low rolloff", outL) {
            StudioAudioProcessor.applyHighPassFilter(outL, ROLLOFF_HZ, rate)
        }
        outR = guarded(failedSteps, "low rolloff", outR) {
            StudioAudioProcessor.applyHighPassFilter(outR, ROLLOFF_HZ, rate)
        }
        onProgress(60)

        outL = guarded(failedSteps, "compressor", outL) {
            BroadcastChain.compressor(outL, rate, thresholdDb = COMP_THRESHOLD_DB, floorDb = -40.0, ratio = COMP_RATIO, attackMs = 200.0, releaseMs = 1000.0, makeupDb = 0.0)
        }
        outR = guarded(failedSteps, "compressor", outR) {
            BroadcastChain.compressor(outR, rate, thresholdDb = COMP_THRESHOLD_DB, floorDb = -40.0, ratio = COMP_RATIO, attackMs = 200.0, releaseMs = 1000.0, makeupDb = 0.0)
        }
        onProgress(80)

        var endPeak = 0
        for (i in outL.indices) {
            val a = abs(outL[i].toInt())
            if (a > endPeak) endPeak = a
            val b = abs(outR[i].toInt())
            if (b > endPeak) endPeak = b
        }
        val endGain = PeakNormalize.gainFor(endPeak)
        val endWords = PeakNormalize.words(endPeak, endGain)
        val scaledL = PeakNormalize.apply(outL, endGain)
        val scaledR = PeakNormalize.apply(outR, endGain)
        val limL = StudioVoiceChain.PeakLimiter(rate, CEILING_DB)
        val limR = StudioVoiceChain.PeakLimiter(rate, CEILING_DB)
        val finL = ShortArray(scaledL.size)
        val finR = ShortArray(scaledR.size)
        var write = 0
        for (i in scaledL.indices) {
            val hl = limL.push(scaledL[i].toDouble())
            val hr = limR.push(scaledR[i].toDouble())
            if (!hl.isNaN() && !hr.isNaN() && write < finL.size) {
                finL[write] = StudioVoiceChain.quantise(hl)
                finR[write] = StudioVoiceChain.quantise(hr)
                write++
            }
        }
        val tailL = limL.finish()
        val tailR = limR.finish()
        for (k in tailL.indices) {
            if (write < finL.size) {
                finL[write] = StudioVoiceChain.quantise(tailL[k])
                finR[write] = StudioVoiceChain.quantise(tailR[k])
                write++
            }
        }
        onProgress(100)
        val outLeft = if (write == finL.size) finL else finL.copyOf(write)
        val outRight = if (write == finR.size) finR else finR.copyOf(write)
        val summary = if (failedSteps.isEmpty()) {
            "Cleaned in one click. " + startWords +
                ", noise taken out with a profile learned from the first thirty seconds, " +
                "everything below ninety five hertz rolled off, compressed at minus 15 decibels and 2.7 to 1, " +
                endWords + ", and the peaks held at minus 0.3 decibels. Both channels were kept."
        } else {
            "Cleaned in one click, but " + failedSteps.joinToString(", ") +
                " did not run. The rest of the chain was applied."
        }
        return StereoOutcome(outLeft, outRight, summary, null)
    }
}
