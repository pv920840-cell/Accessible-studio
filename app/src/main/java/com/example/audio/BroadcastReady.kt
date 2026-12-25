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
        onProgress(20)

        // The fan's own tones, read from the noise the recording carries, then notched where they sit.
        val profile = PodcastCleaner.learnedProfile(out, rate)
        val notched = BroadcastChain.notchFanTones(out, rate, profile)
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

        out = BroadcastChain.applyToneCurve(out, rate, BroadcastChain.LOW_ROLLOFF)
        out = BroadcastChain.applyToneCurve(out, rate, BroadcastChain.BASS_BOOST)
        out = BroadcastChain.applyToneCurve(out, rate, BroadcastChain.TREBLE_BOOST_HALF)
        onProgress(65)

        out = BroadcastChain.compressor(out, rate)
        onProgress(75)

        out = BroadcastChain.deHiss(out, rate, profile)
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
        val summary = "Broadcast ready. " + repairWords + ", " + fanWords +
            "noise taken out, tone shaped, compressed gently, hiss taken off above three kilohertz, " +
            "level set to minus 16 LUFS, and limited at minus 1 decibel."
        return Outcome(out, summary, null)
    }
}
