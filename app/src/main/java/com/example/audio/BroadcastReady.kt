package com.example.audio

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * One press from an ordinary recording to a finished one.
 *
 * The order matters and it is fixed here: repair first, so clicks, clips and wind are gone before
 * anything raises the level; then the fan's own tones, found in the noise the recording carries and
 * notched where they actually sit; then the noise cleaner, because a level lift would lift the hiss
 * with the voice; then the tone shape a voice wants, a gentle compressor, and a de-hiss above three
 * kilohertz; then the podcast voice chain, hum notched, rumble out, gentle compression, de-essed,
 * presence added and the level set to minus 16 LUFS; then a true peak limiter at minus 1 decibel so
 * the export cannot clip.
 *
 * Everything here already exists in the app. This is the one button that runs it in the right order
 * and then says, in plain words, what it did.
 */
object BroadcastReady {

    /** What happened, or why nothing did. */
    data class Outcome(
        val pcm: ShortArray,
        val summary: String,
        val refused: String? = null
    )

    /** Below this peak there is nothing to lift: the recording is silence or a whisper. */
    private const val MIN_PEAK = 300

    /**
     * Runs one stage of the chain, writing down the stage name if it cannot be done, and returning a
     * fallback so the rest of the chain still runs. A silent button is a broken button, so a failure
     * here is always recorded and always named.
     */
    private fun <T> guarded(failed: MutableList<String>, stage: String, fallback: T, work: () -> T): T = try {
        work()
    } catch (t: Throwable) {
        // The step did not run, so the spoken summary must not say it did.
        failed.add(stage)
        com.example.util.StudioErrorReport.report(
            null,
            "Broadcast Ready: " + stage,
            t,
            "The " + stage + " step of the one-press chain stopped.",
            "The " + stage + " step could not be done."
        )
        fallback
    }

    /**
     * Runs the whole chain. [onProgress] gets 0 to 100 in steps of five or more, so a screen reader
     * hears quarters and not a stream of numbers.
     */
    fun run(
        pcm: ShortArray,
        sampleRate: Int,
        onProgress: (Int) -> Unit = {}
    ): Outcome {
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

        // Every stage that throws is named here, so the line he hears cannot describe it as done.
        val failedSteps = mutableListOf<String>()

        onProgress(5)
        val repaired = guarded(failedSteps, "repair", ModelFreeRepairs.Result(pcm, 0, -1L)) {
            ModelFreeRepairs.repairAssistant(pcm, rate)
        }
        var out = repaired.pcm
        onProgress(20)

        // The fan's own tones, read from the noise the recording carries, then notched where they sit.
        // Each step is guarded on its own: one that cannot be done is written down and skipped, so the
        // rest of the chain still runs and the recording is never left untouched without a word.
        val profile = guarded(failedSteps, "noise profile", null) { PodcastCleaner.learnedProfile(out, rate) }
        val notched = guarded(failedSteps, "fan tones", BroadcastChain.NotchResult(out, emptyList())) {
            BroadcastChain.notchFanTones(out, rate, profile)
        }
        out = notched.pcm
        val fanWords = if (notched.hertz.isEmpty()) {
            "no fan tones found, "
        } else {
            "fan tones notched at " + notched.hertz.joinToString(", ") { it.roundToInt().toString() } + " hertz, "
        }
        onProgress(35)

        val cleaned = PodcastCleaner.processOffline(out, rate, PodcastStrength.MEDIUM, profile)
        if (cleaned != null && cleaned.isNotEmpty()) out = cleaned
        onProgress(50)

        out = guarded(failedSteps, "tone shape", out) {
            BroadcastChain.toneShape(out, rate) { fraction ->
                onProgress(50 + (fraction * 15) / 100)
            }
        }
        onProgress(65)

        out = guarded(failedSteps, "compressor", out) { BroadcastChain.compressor(out, rate) }
        onProgress(75)

        out = guarded(failedSteps, "de-hiss", out) { BroadcastChain.deHiss(out, rate) }
        onProgress(85)

        out = StudioAudioProcessor.applyPodcastVoicePreset(out, rate)
        onProgress(93)

        out = StudioAudioProcessor.applyTruePeakLimiter(out, ceilingDb = -1.0f, releaseMs = 80.0f)
        onProgress(100)

        val repairWords = if (repaired.count > 0 && repaired.detail.isNotBlank()) {
            repaired.detail.trim().removeSuffix(".")
        } else {
            "nothing needed repairing"
        }
        val summary = if (failedSteps.isEmpty()) {
            "Broadcast ready. " + repairWords + ", " + fanWords +
                "noise taken out, tone shaped, compressed gently, hiss taken off above three kilohertz, " +
                "level set to minus 16 LUFS, and limited at minus 1 decibel."
        } else {
            // Name what did not run, so a silent failure can never be heard as a success.
            "Broadcast ready, but " + failedSteps.joinToString(", ") +
                " did not run. The rest of the chain was applied."
        }
        return Outcome(out, summary, null)
    }

    /** What a stereo run did: both channels kept. */
    data class StereoOutcome(
        val left: ShortArray,
        val right: ShortArray,
        val summary: String,
        val refused: String? = null
    )

    /**
     * The same one-press chain on a stereo recording: every stage runs on both channels, the noise
     * profile is learned from the pair, and the level is measured and set on the stereo pair as a
     * whole, so a stereo take stays stereo instead of being mixed down to mono.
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
        onProgress(5)
        val repL = guarded(failedSteps, "repair", ModelFreeRepairs.Result(left, 0, -1L)) { ModelFreeRepairs.repairAssistant(left, rate) }
        val repR = guarded(failedSteps, "repair", ModelFreeRepairs.Result(right, 0, -1L)) { ModelFreeRepairs.repairAssistant(right, rate) }
        var outL = repL.pcm
        var outR = repR.pcm
        val repairedCount = maxOf(repL.count, repR.count)
        onProgress(20)
        val monoHead = ShortArray(outL.size) { i -> ((outL[i].toInt() + outR[i].toInt()) / 2).toShort() }
        val profile = guarded(failedSteps, "noise profile", null) { PodcastCleaner.learnedProfile(monoHead, rate) }
        val notchL = guarded(failedSteps, "fan tones", BroadcastChain.NotchResult(outL, emptyList())) { BroadcastChain.notchFanTones(outL, rate, profile) }
        val notchR = guarded(failedSteps, "fan tones", BroadcastChain.NotchResult(outR, emptyList())) { BroadcastChain.notchFanTones(outR, rate, profile) }
        outL = notchL.pcm
        outR = notchR.pcm
        val fanWords = if (notchL.hertz.isEmpty()) {
            "no fan tones found, "
        } else {
            "fan tones notched at " + notchL.hertz.joinToString(", ") { it.roundToInt().toString() } + " hertz, "
        }
        onProgress(35)
        val cleanedL = PodcastCleaner.processOffline(outL, rate, PodcastStrength.MEDIUM, profile)
        val cleanedR = PodcastCleaner.processOffline(outR, rate, PodcastStrength.MEDIUM, profile)
        if (cleanedL != null && cleanedL.size == outL.size) outL = cleanedL
        if (cleanedR != null && cleanedR.size == outR.size) outR = cleanedR
        onProgress(50)
        outL = guarded(failedSteps, "tone shape", outL) { BroadcastChain.toneShape(outL, rate) }
        outR = guarded(failedSteps, "tone shape", outR) { BroadcastChain.toneShape(outR, rate) }
        onProgress(65)
        outL = guarded(failedSteps, "compressor", outL) { BroadcastChain.compressor(outL, rate) }
        outR = guarded(failedSteps, "compressor", outR) { BroadcastChain.compressor(outR, rate) }
        onProgress(75)
        outL = guarded(failedSteps, "de-hiss", outL) { BroadcastChain.deHiss(outL, rate) }
        outR = guarded(failedSteps, "de-hiss", outR) { BroadcastChain.deHiss(outR, rate) }
        onProgress(85)
        outL = StudioAudioProcessor.applyPodcastVoiceChain(outL, rate)
        outR = StudioAudioProcessor.applyPodcastVoiceChain(outR, rate)
        onProgress(93)
        val counter = StudioVoiceChain.LoudnessBlocks(rate)
        counter.feedStereo(outL, outR, outL.size)
        val measured = counter.integratedLufs()
        val gain = if (measured <= -68f) 1.0 else 10.0.pow(((-16f - measured).coerceIn(-24f, 24f) / 20.0).toDouble())
        val limL = StudioVoiceChain.PeakLimiter(rate, -1.0f)
        val limR = StudioVoiceChain.PeakLimiter(rate, -1.0f)
        val finL = ShortArray(outL.size)
        val finR = ShortArray(outR.size)
        var write = 0
        for (i in outL.indices) {
            val hl = limL.push(outL[i].toDouble() * gain)
            val hr = limR.push(outR[i].toDouble() * gain)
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
        val repairWords = if (repairedCount > 0 && repL.detail.isNotBlank()) {
            repL.detail.trim().removeSuffix(".")
        } else {
            "nothing needed repairing"
        }
        val summary = if (failedSteps.isEmpty()) {
            "Broadcast ready. " + repairWords + ", " + fanWords +
                "noise taken out, tone shaped, compressed gently, hiss taken off above three kilohertz, " +
                "level set to minus 16 LUFS, and limited at minus 1 decibel. Both channels were kept."
        } else {
            "Broadcast ready, but " + failedSteps.joinToString(", ") +
                " did not run. The rest of the chain was applied."
        }
        return StereoOutcome(outLeft, outRight, summary, null)
    }
}
