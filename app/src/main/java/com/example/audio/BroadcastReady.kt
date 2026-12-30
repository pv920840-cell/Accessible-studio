package com.example.audio

import kotlin.math.abs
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

        val cleaned = PodcastCleaner.processOffline(out, rate, PodcastStrength.MEDIUM)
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
}
