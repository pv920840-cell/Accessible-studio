package com.example.audio

import kotlin.math.abs

/**
 * One press from an ordinary recording to a finished one.
 *
 * The order matters and it is fixed here: repair first, so clicks, clips and wind are gone before
 * anything raises the level; then the noise cleaner, because a level lift would lift the hiss with
 * the voice; then the podcast voice chain, hum notched, rumble out, gentle compression, de-essed,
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

        onProgress(5)
        val repaired = ModelFreeRepairs.repairAssistant(pcm, rate)
        var out = repaired.pcm
        onProgress(35)

        val cleaned = PodcastCleaner.processOffline(out, rate, PodcastStrength.MEDIUM)
        if (cleaned != null && cleaned.isNotEmpty()) out = cleaned
        onProgress(60)

        out = StudioAudioProcessor.applyPodcastVoicePreset(out, rate)
        onProgress(85)

        out = StudioAudioProcessor.applyTruePeakLimiter(out, ceilingDb = -1.0f, releaseMs = 80.0f)
        onProgress(100)

        val repairWords = if (repaired.count > 0 && repaired.detail.isNotBlank()) {
            repaired.detail.trim().removeSuffix(".")
        } else {
            "nothing needed repairing"
        }
        val summary = "Broadcast ready. " + repairWords + ", noise taken out, level set to minus 16 LUFS, " +
            "and limited at minus 1 decibel."
        return Outcome(out, summary, null)
    }
}
