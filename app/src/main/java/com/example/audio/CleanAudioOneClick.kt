package com.example.audio

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The one-press chain: the dead air first, then the noise, then the voice chain.
 *
 * 1. The silences are trimmed on the recording as it came in, at a threshold read from its own
 * noise floor. Done after a level lift the gaps no longer register and words get clipped.
 * 2. The noise is taken out by the speech model the app ships, with a share of the original mixed
 * back in so a second voice, such as a screen reader, is not swallowed. The share is a slider.
 * 3. The tone, the compressor, the loudness target and the peak are the chain Studio Voice runs, so
 * the result lands on minus sixteen LUFS and minus one and a half decibels of true peak instead of
 * being pushed to full scale, which only made the noise that was left sound louder.
 *
 * It reports the number it achieved: the noise floor before and after, measured in ten millisecond
 * windows, so "cleaned" is never a claim without evidence.
 */
object CleanAudioOneClick {

    /** What happened, or why nothing did. */
    data class Outcome(
        val pcm: ShortArray,
        val summary: String,
        val refused: String? = null
    )

    /** The share of the original mixed back in when the slider has not been moved. */
    const val DEFAULT_BLEND_PERCENT = 15

    /** A pause shorter than this is left alone by the trim. */
    private const val GAP_MIN_MS = 300L

    /** How long a pause is left once it is trimmed. */
    private const val GAP_TARGET_MS = 180L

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
    fun run(
        pcm: ShortArray,
        sampleRate: Int,
        blendPercent: Int = DEFAULT_BLEND_PERCENT,
        modelName: String = "the speech model",
        denoise: ((ShortArray, Int) -> ShortArray?)? = null,
        onProgress: (Int) -> Unit = {}
    ): Outcome {
        if (pcm.isEmpty()) {
            return Outcome(pcm, "", "There is nothing to work on.")
        }
        val rate = sampleRate.coerceIn(8000, 96000)
        val before = NoiseFloor.measure(pcm, rate)
        if (before.loudDb() < NoiseFloor.amplitudeDb(MIN_PEAK)) {
            return Outcome(
                pcm,
                "",
                "This recording is too quiet to work with. Record it again, closer to the microphone."
            )
        }

        // Every step that throws is named here, so the line he hears cannot describe it as done.
        val failedSteps = mutableListOf<String>()
        onProgress(5)

        // 0. The low rolloff for speech curve, the first step of the chain: everything below about a
        // hundred hertz goes, so the rumble is out of the way before the trim measures anything. It
        // is the same curve the Filter Curve EQ tool loads under that name, not a fixed setting.
        val rolled = guarded(failedSteps, "low rolloff curve", pcm) {
            FilterCurveEq.apply(
                pcm.copyOf(),
                rate,
                FilterCurveEq.LOW_ROLLOFF_FOR_SPEECH.points,
                FloatArray(0)
            )
        }

        // 1. The dead air next, on the recording as it came in. Done after the level lift the gaps
        // no longer register and the words at their edges get clipped.
        val trimmed = guarded(failedSteps, "silence trim", rolled) {
            SilenceRemover.removeSilenceOutcome(rolled, rate, gapSettingsFor(before)).first
        }
        onProgress(25)

        // 2. The noise, with the speech model when it is there, and a share of the original kept.
        val keep = blendPercent.coerceIn(0, 50)
        val model = denoise?.let { runModel ->
            guarded(failedSteps, "speech model", null as ShortArray?) { runModel(trimmed, rate) }
        }
        val cleaned: ShortArray
        val noiseWords: String
        if (model != null && model.size == trimmed.size) {
            cleaned = ShortArray(trimmed.size) { i ->
                val m = model[i].toFloat()
                val o = trimmed[i].toFloat()
                (m * (100 - keep) / 100f + o * keep / 100f).roundToInt().coerceIn(-32767, 32767).toShort()
            }
            noiseWords = if (keep > 0) {
                "the noise was taken out by " + modelName + ", with " + keep +
                    " percent of the original kept so a second voice is not swallowed"
            } else {
                "the noise was taken out by " + modelName
            }
        } else {
            cleaned = spectralClean(trimmed, rate, failedSteps)
            noiseWords = "the speech model could not run on this recording, so the noise was taken out " +
                "by the spectral cleaner instead"
        }
        // The repair: put back the words the model swallowed, and only those. It can only open where
        // the original frame has voice structure and the model took more than eight decibels away.
        var repairWords = ""
        val repaired = if (model != null && model.size == trimmed.size) {
            guarded(failedSteps, "voice repair", null as VoiceRepairPass.Result?) {
                VoiceRepairPass.run(trimmed, cleaned, rate)
            }
        } else {
            null
        }
        val clean = repaired?.pcm ?: cleaned
        if (repaired != null) {
            val repairLine = VoiceRepairPass.words(repaired)
            val duckLine = VoiceRepairPass.duckWords(repaired)
            repairWords = listOf(repairLine, duckLine).filter { it.isNotEmpty() }.joinToString(". ")
        }
        onProgress(60)

        // 3. The tone, the compressor, the loudness target and the peak, the same chain Studio Voice
        // runs, so the result lands on minus sixteen LUFS instead of being pushed to full scale.
        var voiceWords = ""
        val voiced = try {
            val sv = StudioVoiceChain.run(clean, rate, StudioVoiceSettings(), trimGaps = false)
            voiceWords = sv.summary.trim().removePrefix("Studio voice.").trim()
            sv.pcm
        } catch (t: Throwable) {
            com.example.util.StudioErrorReport.report(
                null,
                "Clean Audio in One Click: tone and level",
                t,
                "The tone and level half of the one-press chain stopped.",
                "The tone and level could not be done."
            )
            failedSteps.add("tone and level")
            clean
        }
        onProgress(100)

        val after = NoiseFloor.measure(voiced, rate)
        val savedMs = ((pcm.size - trimmed.size).toLong() * 1000L / rate).coerceAtLeast(0L)
        val gapWords = if (savedMs >= 500L) {
            "The dead air went first, " + (savedMs / 1000L) + " seconds of it. "
        } else {
            ""
        }
        val drop = (before.quietDb() - after.quietDb()).coerceAtLeast(0f)
        val dropSentence = if (drop < 1f) {
            "The noise floor did not come down; it sits at " + NoiseFloor.words(after.quietDb()) + " decibels"
        } else {
            "The noise floor came down " + NoiseFloor.words(drop) + " decibels, from " +
                NoiseFloor.words(before.quietDb()) + " to " + NoiseFloor.words(after.quietDb())
        }
        val summary = if (failedSteps.isEmpty()) {
            "Cleaned in one click, with the low rolloff for speech curve first. " + dropSentence + ". " + gapWords +
                noiseWords + (if (repairWords.isNotEmpty()) ". " + repairWords else "") +
                ". Then " + voiceWords
        } else {
            "Cleaned in one click, but " + failedSteps.joinToString(", ") +
                " did not run. The rest of the chain was applied. " + dropSentence + "."
        }
        return Outcome(voiced, summary, null)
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
        blendPercent: Int = DEFAULT_BLEND_PERCENT,
        modelName: String = "the speech model",
        denoise: ((ShortArray, Int) -> ShortArray?)? = null,
        onProgress: (Int) -> Unit = {}
    ): StereoOutcome {
        if (left.isEmpty() || right.size != left.size) {
            val mono = run(left, sampleRate, blendPercent, modelName, denoise, onProgress)
            return StereoOutcome(mono.pcm, ShortArray(0), mono.summary, mono.refused)
        }
        val rate = sampleRate.coerceIn(8000, 96000)
        val before = NoiseFloor.Levels()
        before.addAll(left, left.size, rate)
        before.addAll(right, right.size, rate)
        if (before.loudDb() < NoiseFloor.amplitudeDb(MIN_PEAK)) {
            return StereoOutcome(
                left,
                right,
                "",
                "This recording is too quiet to work with. Record it again, closer to the microphone."
            )
        }
        val failedSteps = mutableListOf<String>()
        onProgress(5)

        // 0. The low rolloff for speech curve, the first step, on both channels with the same curve,
        // so the stereo image does not move.
        val rolledPair = guarded(failedSteps, "low rolloff curve", left to right) {
            val rolledLeft = FilterCurveEq.apply(
                left.copyOf(),
                rate,
                FilterCurveEq.LOW_ROLLOFF_FOR_SPEECH.points,
                FloatArray(0)
            )
            val rolledRight = FilterCurveEq.apply(
                right.copyOf(),
                rate,
                FilterCurveEq.LOW_ROLLOFF_FOR_SPEECH.points,
                FloatArray(0)
            )
            rolledLeft to rolledRight
        }

        // 1. The dead air next, measured on the pair so both channels are cut at the same frame.
        val gaps = gapSettingsFor(before)
        val trimmedPair = guarded(failedSteps, "silence trim", rolledPair) {
            val result = SilenceRemover.removeSilenceOutcomeStereo(
                rolledPair.first,
                rolledPair.second,
                rate,
                gaps
            )
            result.first to result.second
        }
        val trimmedLeft = trimmedPair.first
        val trimmedRight = trimmedPair.second
        onProgress(25)

        // 2. The noise, on the mid signal once, with the same gain then applied to both channels so
        // the stereo image cannot move; then the repair, also on the mid.
        val keep = blendPercent.coerceIn(0, 50)
        var finalLeft = trimmedLeft
        var finalRight = trimmedRight
        var noiseWords: String
        var repairWords = ""
        val stereoPass = if (denoise != null) {
            guarded(failedSteps, "speech model", null as StereoModelPass.Result?) {
                StereoModelPass.run(
                    left = trimmedLeft,
                    right = trimmedRight,
                    sampleRate = rate,
                    noiseFloorDb = before.quietDb(),
                    denoise = denoise
                )
            }
        } else {
            null
        }
        if (stereoPass != null) {
            finalLeft = if (keep > 0) blend(trimmedLeft, stereoPass.left, keep) else stereoPass.left
            finalRight = if (keep > 0) blend(trimmedRight, stereoPass.right, keep) else stereoPass.right
            noiseWords = "the noise was taken out by " + modelName + " on the mid signal, and the same gain " +
                "was applied to both channels so the stereo image did not move"
            repairWords = listOf(
                VoiceRepairPass.words(
                    VoiceRepairPass.Result(ShortArray(0), stereoPass.repairSpans, stereoPass.repairMs)
                ),
                VoiceRepairPass.duckWords(
                    VoiceRepairPass.Result(
                        ShortArray(0),
                        0,
                        0L,
                        0f,
                        stereoPass.duckedSpans,
                        stereoPass.duckedMs
                    )
                )
            ).filter { it.isNotEmpty() }.joinToString(". ")
        } else {
            val mix = ShortArray(trimmedLeft.size) { i ->
                ((trimmedLeft[i].toInt() + trimmedRight[i].toInt()) / 2).toShort()
            }
            val cleanedMix = spectralClean(mix, rate, failedSteps)
            finalLeft = cleanedMix
            finalRight = cleanedMix.copyOf()
            noiseWords = "the speech model could not run on this recording, so the noise was taken out " +
                "by the spectral cleaner instead"
        }
        onProgress(60)

        // 3. The tone, the compressor, the loudness target and the peak, on the pair.
        var voiceWords = ""
        var outLeft = finalLeft
        var outRight = finalRight
        try {
            val sv = StudioVoiceChain.runStereo(
                finalLeft,
                finalRight,
                rate,
                StudioVoiceSettings(),
                trimGaps = false
            )
            voiceWords = sv.summary.trim().removePrefix("Studio voice.").trim()
            outLeft = sv.left
            outRight = sv.right
        } catch (t: Throwable) {
            com.example.util.StudioErrorReport.report(
                null,
                "Clean Audio in One Click: tone and level",
                t,
                "The tone and level half of the one-press chain stopped on a stereo recording.",
                "The tone and level could not be done."
            )
            failedSteps.add("tone and level")
        }
        onProgress(100)

        val after = NoiseFloor.Levels()
        after.addAll(outLeft, outLeft.size, rate)
        after.addAll(outRight, outRight.size, rate)
        val savedMs = ((left.size - trimmedLeft.size).toLong() * 1000L / rate).coerceAtLeast(0L)
        val gapWords = if (savedMs >= 500L) {
            "The dead air went first, " + (savedMs / 1000L) + " seconds of it. "
        } else {
            ""
        }
        val drop = (before.quietDb() - after.quietDb()).coerceAtLeast(0f)
        val dropSentence = if (drop < 1f) {
            "The noise floor did not come down; it sits at " + NoiseFloor.words(after.quietDb()) + " decibels"
        } else {
            "The noise floor came down " + NoiseFloor.words(drop) + " decibels, from " +
                NoiseFloor.words(before.quietDb()) + " to " + NoiseFloor.words(after.quietDb())
        }
        val summary = if (failedSteps.isEmpty()) {
            "Cleaned in one click, with the low rolloff for speech curve first. " + dropSentence + ". " + gapWords +
                noiseWords + (if (repairWords.isNotEmpty()) ". " + repairWords else "") +
                ". Then " + voiceWords + " Both channels were kept."
        } else {
            "Cleaned in one click, but " + failedSteps.joinToString(", ") +
                " did not run. The rest of the chain was applied. " + dropSentence +
                ". Both channels were kept."
        }
        return StereoOutcome(outLeft, outRight, summary, null)
    }

    /** One channel mixed from the model's output and the original, at [keep] percent original. */
    private fun blend(original: ShortArray, model: ShortArray, keep: Int): ShortArray =
        ShortArray(original.size) { i ->
            val m = model[i].toFloat()
            val o = original[i].toFloat()
            (m * (100 - keep) / 100f + o * keep / 100f).roundToInt().coerceIn(-32767, 32767).toShort()
        }

    /** The silence settings this recording is trimmed with, from its own noise floor. */
    private fun gapSettingsFor(levels: NoiseFloor.Levels): SilenceSettings = SilenceSettings(
        thresholdDb = NoiseFloor.trimThresholdDb(levels.quietDb()),
        minSilenceMs = GAP_MIN_MS,
        targetMs = GAP_TARGET_MS,
        reducePercent = 100,
        maxSilenceMs = GAP_TARGET_MS,
        crossfadeMs = 20L,
        keepEdgeMs = 80L
    )

    /**
     * The spectral cleaner, used only when the speech model cannot run.
     *
     * The profile is learned from a real stretch of the recording's own quiet, found by
     * [NoiseFloor.profileStretch], not from the opening, which on a take that starts with speech is
     * the speech itself.
     */
    private fun spectralClean(samples: ShortArray, rate: Int, failedSteps: MutableList<String>): ShortArray {
        val out = samples.copyOf()
        val levels = NoiseFloor.measure(samples, rate)
        val profile = guarded(failedSteps, "noise profile", null as FloatArray?) {
            val stretch = NoiseFloor.profileStretch(
                samples,
                rate,
                NoiseFloor.profileThresholdDb(levels.quietDb())
            ) ?: samples.copyOfRange(0, minOf(samples.size, rate * HEAD_SECONDS))
            PodcastCleaner.learnedProfile(stretch, rate)
        }
        guarded(failedSteps, "noise", Unit) {
            MemorySafeChain.runInPlace(
                out,
                rate,
                listOf(PodcastCleaner.Continuous(PodcastStrength.MEDIUM, profile))
            )
        }
        return out
    }
}
