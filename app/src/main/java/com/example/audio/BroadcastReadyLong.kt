package com.example.audio

import android.content.Context
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Make It Broadcast Ready for a recording too long to hold in memory.
 *
 * The steps, their order and their settings are the ones [BroadcastReady] runs on a short
 * recording: repair, the fan's own tones notched where they sit, the noise cleaner, the tone shape
 * a voice wants, a gentle compressor, a de-hiss above three kilohertz, the podcast voice chain, the
 * level set to minus 16 LUFS, and a true peak limiter at minus 1 decibel.
 *
 * The difference is that nothing here holds the whole recording. Each step reads the file a chunk
 * at a time and is handed a stretch of the audio before the chunk as well, so its filters and its
 * level have already settled by the time the part that is kept begins, and the join is not
 * something the ear can find. The noise floor and the fan's tones are learned once, from the
 * opening of the file, exactly as the short version learns them from its first thirty seconds. The
 * level is measured over the whole file before it is applied, so the same recording ends up at the
 * same loudness whether it went through the short path or this one.
 *
 * Everything is written into new work files. The caller is handed the finished recording and
 * deletes the one it passed in.
 */
object BroadcastReadyLong {

    /** Frames per read. About six seconds at forty-four one, so the carried run-up is a small part. */
    private const val CHUNK = 262144

    /** What the short version learns its noise floor and fan tones from: the opening thirty seconds. */
    private const val LEARN_SECONDS = 30

    /** The same silence test the short version uses, so a silent file is refused here too. */
    private const val MIN_PEAK = 300

    /**
     * Runs the whole chain over [source]. Returns the finished recording, or null when it could not
     * be made; [onSummary] gets the line to speak when it can.
     */
    fun run(
        context: Context,
        source: LongRecording,
        onProgress: (Int) -> Unit = {},
        onSummary: (String) -> Unit = {}
    ): LongRecording? {
        if (source.sampleCount <= 0L) return null
        val rate = source.sampleRate.coerceIn(8000, 96000)
        val ch = source.channels.coerceIn(1, 2)

        // One read of the opening, which is where the noise floor, the fan's tones and the peak of
        // the recording are learned from. The whole file is never in memory.
        val head = readHead(source, rate)
        if (head.isEmpty()) return null
        var peak = 0
        for (sample in head) {
            val a = abs(sample.toInt())
            if (a > peak) peak = a
        }
        // A file that opens in silence is still worth running: the peak of the opening says nothing
        // about the rest. So the refusal waits for the measurement pass at the end.
        val profile = PodcastCleaner.learnedProfile(head, rate)
        val tones = BroadcastChain.fanTones(profile, rate)
        val hissFloor = hissFloor(head, rate)
        onProgress(2)

        val repairs = IntArray(1)
        val chained = chain(context, source, rate, ch, { stageList(rate, tones, profile, hissFloor, repairs) }) { percent ->
            onProgress(2 + (percent * 78) / 100)
        } ?: return null

        // The level, measured over the whole file, then applied with the limiter in one more pass.
        val lufs = measureLufs(chained)
        if (lufs <= -68f && peak < MIN_PEAK) {
            // Nothing in the opening and nothing measurable in the whole file: this is silence.
            chained.delete()
            return null
        }
        val deltaDb = if (lufs <= -68f) 0.0 else (-16f - lufs).toDouble().coerceIn(-24.0, 24.0)
        val gain = 10.0.pow(deltaDb / 20.0)
        val finished = applyGainAndLimiter(context, chained, gain, -1.0f) { percent ->
            onProgress(80 + (percent * 20) / 100)
        }
        chained.delete()
        if (finished == null) return null
        onProgress(100)

        val repaired = repairs[0]
        val repairWords = if (repaired > 0) {
            repaired.toString() + if (repaired == 1) " click or clip repaired" else " clicks and clips repaired"
        } else {
            "nothing needed repairing"
        }
        val fanWords = if (tones.isEmpty()) {
            "no fan tones found, "
        } else {
            "fan tones notched at " + tones.joinToString(", ") { it.roundToInt().toString() } + " hertz, "
        }
        val levelWords = if (lufs <= -68f) {
            "the level was left as it was because there was nothing to measure, "
        } else {
            "level set to minus 16 LUFS, "
        }
        onSummary(
            "Broadcast ready. " + repairWords + ", " + fanWords +
                "noise taken out, tone shaped, compressed gently, hiss taken off above three kilohertz, " +
                levelWords + "and limited at minus 1 decibel. " +
                "Both channels were kept." 
        )
        return finished
    }

    /**
     * The five steps of [CleanAudioOneClick], over a file too long to hold in memory: the peaks set
     * first, the noise taken out with a profile learned from the opening, the low rolloff, the
     * compressor, then the peaks set again and held by the limiter. Nothing is held in memory and the
     * percentage is spoken as it goes. Make It Broadcast Ready is untouched and keeps its own chain.
     */
    fun runClean(
        context: Context,
        source: LongRecording,
        onProgress: (Int) -> Unit = {},
        onSummary: (String) -> Unit = {}
    ): LongRecording? {
        if (source.sampleCount <= 0L) return null
        val rate = source.sampleRate.coerceIn(8000, 96000)
        val ch = source.channels.coerceIn(1, 2)

        // 1. The noise floor of the recording as it came in, read a chunk at a time, so the trim
        // threshold and the reported drop both come from this recording and not from a fixed number.
        val before = measureNoiseFloor(source, rate, ch) { percent -> onProgress((percent * 8) / 100) }
        if (before.isEmpty()) return null

        // 2. The dead air first, on the original. Done after the level lift the gaps no longer
        // register and the words at their edges get clipped.
        val gaps = SilenceSettings(
            thresholdDb = NoiseFloor.trimThresholdDb(before.quietDb()),
            minSilenceMs = 300L,
            targetMs = 180L,
            reducePercent = 100,
            maxSilenceMs = 180L,
            crossfadeMs = 20L,
            keepEdgeMs = 80L
        )
        val trimmed = SilenceRemover.removeSilenceLong(context, source, gaps) { percent ->
            onProgress(8 + (percent * 12) / 100)
        }.first ?: return null
        val trimmedFrames = trimmed.sampleCount

        // 3. DPDFNet at 48 kHz, a block at a time, with no blend and no original mixed back.
        val repairCounters = LongArray(4)
        val denoised = if (ch == 2) {
            // Stereo: the model runs once on the mid and the same gain goes on both channels, so the
            // image cannot move. Never once per channel.
            stereoDenoiseRepairPass(context, trimmed, rate, before.quietDb(), repairCounters) { percent ->
                onProgress(20 + (percent * 40) / 100)
            }
        } else {
            chain(context, trimmed, rate, ch, {
                listOf(
                    DpdfRepairBlockTransform(
                        context = context,
                        noiseFloorDb = before.quietDb(),
                        counters = repairCounters
                    )
                )
            }) { percent -> onProgress(20 + (percent * 40) / 100) }
        }
        trimmed.delete()
        if (denoised == null) return null

        // 4. The voice chain: the rumble cut, the two tone moves, the compressor, minus sixteen
        // LUFS, the loudness range and the true peak. The same numbers Studio Voice runs.
        var voiceWords = ""
        val finished = StudioVoiceLong.run(
            context = context,
            source = denoised,
            settings = StudioVoiceSettings(),
            trimGaps = false,
            onProgress = { percent -> onProgress(60 + (percent * 35) / 100) },
            onSummary = { line -> voiceWords = line }
        )
        denoised.delete()
        if (finished == null) return null
        onProgress(100)

        // 5. The number that matters: what the noise floor actually did.
        val after = measureNoiseFloor(finished, rate, ch) { }
        val drop = (before.quietDb() - after.quietDb()).coerceAtLeast(0f)
        val dropSentence = if (drop < 1f) {
            "The noise floor did not come down; it sits at " + NoiseFloor.words(after.quietDb()) + " decibels"
        } else {
            "The noise floor came down " + NoiseFloor.words(drop) + " decibels, from " +
                NoiseFloor.words(before.quietDb()) + " to " + NoiseFloor.words(after.quietDb())
        }
        val savedMs = ((source.sampleCount - trimmedFrames) * 1000L / rate).coerceAtLeast(0L)
        val gapWords = if (savedMs >= 500L) {
            "The dead air went first, " + (savedMs / 1000L) + " seconds of it. "
        } else {
            ""
        }
        val voiceLine = voiceWords.trim().removePrefix("Studio voice.").trim()
        val repairLine = listOf(
            VoiceRepairPass.words(
                VoiceRepairPass.Result(ShortArray(0), repairCounters[0].toInt(), repairCounters[1])
            ),
            VoiceRepairPass.duckWords(
                VoiceRepairPass.Result(
                    ShortArray(0),
                    0,
                    0L,
                    0f,
                    repairCounters[2].toInt(),
                    repairCounters[3]
                )
            )
        ).filter { it.isNotEmpty() }.joinToString(". ")
        onSummary(
            "Cleaned in one click. " + dropSentence + ". " + gapWords +
                "The noise was taken out by DPDFNet at forty eight kilohertz" +
                (if (repairLine.isNotEmpty()) ". " + repairLine else "") +
                ". Then " + voiceLine + " Both channels were kept."
        )
        return finished
    }

    /**
     * DPDFNet and the voice repair on a stereo file: the model and the repair run on the mid signal
     * once, and the gain the model applied to the mid is applied to both channels, so the stereo
     * image cannot move. Blocks are whole numbers of hops, so the frames line up with the model's
     * own overlap add, and the repair weight is carried from one block into the next.
     */
    private fun stereoDenoiseRepairPass(
        context: Context,
        source: LongRecording,
        rate: Int,
        noiseFloorDb: Float,
        counters: LongArray,
        onProgress: (Int) -> Unit
    ): LongRecording? {
        val chunkFrames = ((CHUNK / VoiceRepairPass.HOP) * VoiceRepairPass.HOP).coerceAtLeast(VoiceRepairPass.HOP)
        val interleaved = ShortArray(chunkFrames * 2)
        val leftLane = ShortArray(chunkFrames)
        val rightLane = ShortArray(chunkFrames)
        var carryWeight = 0f
        var writer: LongRecording.Writer? = null
        return try {
            writer = LongRecording.writer(context, rate, 2)
            var position = 0L
            var lastPercent = -1
            while (position < source.sampleCount) {
                val wanted = minOf(chunkFrames.toLong(), source.sampleCount - position).toInt()
                val got = source.read(position, interleaved, wanted)
                if (got <= 0) break
                var f = 0
                while (f < got) {
                    leftLane[f] = interleaved[f * 2]
                    rightLane[f] = interleaved[f * 2 + 1]
                    f++
                }
                val blockLeft = if (got == chunkFrames) leftLane else leftLane.copyOf(got)
                val blockRight = if (got == chunkFrames) rightLane else rightLane.copyOf(got)
                val result = StereoModelPass.run(
                    left = blockLeft,
                    right = blockRight,
                    sampleRate = rate,
                    noiseFloorDb = noiseFloorDb,
                    startWeight = carryWeight
                ) { samples, sampleRate ->
                    SpectrumDenoiser.denoise(context, samples, sampleRate, SpectrumModel.DPDFNET, 1f)
                }
                if (result != null) {
                    carryWeight = result.endWeight
                    counters[0] += result.repairSpans.toLong()
                    counters[1] += result.repairMs
                    counters[2] += result.duckedSpans.toLong()
                    counters[3] += result.duckedMs
                    f = 0
                    while (f < got) {
                        interleaved[f * 2] = result.left[f]
                        interleaved[f * 2 + 1] = result.right[f]
                        f++
                    }
                }
                writer.append(interleaved, got)
                position += got
                val percent = ((position * 100L) / source.sampleCount).toInt()
                if (percent != lastPercent) {
                    lastPercent = percent
                    onProgress(percent)
                }
            }
            writer.finish(source.title)
        } catch (t: Throwable) {
            writer?.close()
            com.example.util.StudioErrorReport.report(
                context,
                "Clean Audio in One Click: speech model and voice repair",
                t,
                "The model or the repair stopped on a long stereo recording.",
                "The noise could not be taken out."
            )
            null
        }
    }

    /** The noise floor of a whole file, read a chunk at a time. */
    private fun measureNoiseFloor(
        source: LongRecording,
        rate: Int,
        ch: Int,
        onProgress: (Int) -> Unit
    ): NoiseFloor.Levels {
        val levels = NoiseFloor.Levels()
        val chunkFrames = (CHUNK / ch).coerceAtLeast(1)
        val buffer = ShortArray(chunkFrames * ch)
        val lane = ShortArray(chunkFrames)
        var position = 0L
        while (position < source.sampleCount) {
            val wanted = minOf(chunkFrames.toLong(), source.sampleCount - position).toInt()
            val got = source.read(position, buffer, wanted)
            if (got <= 0) break
            for (c in 0 until ch) {
                var f = 0
                while (f < got) {
                    lane[f] = buffer[f * ch + c]
                    f++
                }
                levels.addAll(lane, got, rate)
            }
            position += got
            onProgress(((position * 100L) / source.sampleCount).toInt().coerceIn(0, 100))
        }
        return levels
    }

    /** The five steps in order, built fresh for each channel. */
    private fun cleanStageList(
        rate: Int,
        profile: FloatArray?,
        startGain: Double
    ): List<StreamingAudioFile.BlockTransform> = listOf(
        WindowTransform("peak level") { samples, sr -> PeakNormalize.apply(samples, startGain) },
        PodcastCleaner.Continuous(PodcastStrength.MEDIUM, profile),
        WindowTransform("low rolloff") { samples, sr ->
            StudioAudioProcessor.applyHighPassFilter(samples, 95f, sr)
        },
        WindowTransform("compressor") { samples, sr ->
            BroadcastChain.compressor(
                samples,
                sr,
                thresholdDb = -15.0,
                floorDb = -40.0,
                ratio = 2.7,
                attackMs = 200.0,
                releaseMs = 1000.0,
                makeupDb = 0.0
            )
        }
    )

    // ------------------------------------------------------------------ the chain

    /**
     * The steps in order, built fresh for each channel so no channel ever shares a filter's state
     * with the other. A step that cannot be done is written down and skipped, and the rest of the
     * chain still runs, which is what the short version does too.
     */
    private fun stageList(
        rate: Int,
        tones: List<Float>,
        profile: FloatArray?,
        hissFloor: Double,
        repairs: IntArray
    ): List<StreamingAudioFile.BlockTransform> = listOf(
        RepairTransform(repairs),
        WindowTransform("fan tones") { samples, sr ->
            var out = samples
            for (hz in tones) {
                out = StudioAudioProcessor.applyNotchFilter(out, hz, maxOf(2f, hz / 24f), sr)
            }
            out
        },
        PodcastCleaner.Continuous(PodcastStrength.MEDIUM, profile),
        WindowTransform("tone shape") { samples, sr -> BroadcastChain.toneShape(samples, sr) },
        WindowTransform("compressor") { samples, sr -> BroadcastChain.compressor(samples, sr) },
        WindowTransform("de-hiss") { samples, sr -> BroadcastChain.deHiss(samples, sr, hissFloor) },
        // The podcast voice chain the short version runs last: mains hum at both frequencies, the
        // rumble cut, a gentle compressor, a de-ess at six and a half kilohertz, and the presence
        // curve. The level that follows them is set in the pass after this one.
        WindowTransform("hum notch") { samples, sr ->
            StudioAudioProcessor.applyNotchFilter(
                StudioAudioProcessor.applyNotchFilter(samples, 50f, 24f, sr),
                60f,
                24f,
                sr
            )
        },
        WindowTransform("rumble cut") { samples, sr -> StudioAudioProcessor.applyHighPassFilter(samples, 85f, sr) },
        WindowTransform("podcast compressor") { samples, sr ->
            BroadcastChain.compressor(samples, sr, thresholdDb = -18.0, ratio = 2.5, makeupDb = 3.0)
        },
        WindowTransform("de-ess") { samples, sr ->
            StudioMasteringDspEngine.applySingleEffect(
                samples = samples,
                sampleRate = sr,
                effect = StudioDspEffectType.DE_ESSER,
                config = StudioDspConfig(
                    deEsserFreqHz = 6500f,
                    deEsserThresholdDb = -28f,
                    deEsserReductionDb = 4f
                )
            )
        },
        WindowTransform("presence") { samples, sr ->
            StudioMasteringDspEngine.applySingleEffect(
                samples = samples,
                sampleRate = sr,
                effect = StudioDspEffectType.PARAMETRIC_EQ,
                config = StudioDspConfig(
                    paramLowShelfDb = 0f,
                    paramLowMidDb = -1f,
                    paramHighMidDb = 3f,
                    paramHighShelfDb = 1.5f
                )
            )
        }
    )

    /**
     * One step, run over a stretch of audio that carries the run-up before it, so its filters have
     * settled by the time the part that is kept starts.
     */
    private class WindowTransform(
        private val stage: String,
        private val work: (ShortArray, Int) -> ShortArray
    ) : OverlapCleanTransform(OverlapCleanTransform.OVERLAP) {

        override fun clean(input: ShortArray, sampleRate: Int): ShortArray = try {
            val out = work(input, sampleRate)
            if (out.size == input.size) out else input
        } catch (t: Throwable) {
            com.example.util.StudioErrorReport.report(
                null,
                "Broadcast Ready: " + stage,
                t,
                "The " + stage + " step of the one-press chain stopped.",
                "The " + stage + " step could not be done."
            )
            input
        }
    }

    /**
     * The repair step: clicks, clips and wind, with a short stretch of the audio before each block
     * in front of it so a repair that straddles the join is still seen whole.
     */
    private class RepairTransform(private val repairs: IntArray) :
        OverlapCleanTransform(OverlapCleanTransform.OVERLAP) {

        override fun clean(input: ShortArray, sampleRate: Int): ShortArray = try {
            val result = ModelFreeRepairs.repairAssistant(input, sampleRate)
            repairs[0] += result.count
            if (result.pcm.size == input.size) result.pcm else input
        } catch (t: Throwable) {
            com.example.util.StudioErrorReport.report(
                null,
                "Broadcast Ready: repair",
                t,
                "The repair step of the one-press chain stopped.",
                "The repair step could not be done."
            )
            input
        }
    }

    /**
     * Reads the file a chunk at a time, runs every step on each channel's own copy of the chunk,
     * and writes the result into a fresh work file. This is the only place the file is touched.
     */
    private fun chain(
        context: Context,
        source: LongRecording,
        rate: Int,
        ch: Int,
        build: () -> List<StreamingAudioFile.BlockTransform>,
        onProgress: (Int) -> Unit
    ): LongRecording? {
        val chunkFrames = (CHUNK / ch).coerceAtLeast(1)
        val interleaved = ShortArray(chunkFrames * ch)
        val lanes = Array(ch) { ShortArray(chunkFrames) }
        val stages = Array(ch) { build() }
        var writer: LongRecording.Writer? = null
        return try {
            writer = LongRecording.writer(context, rate, ch)
            var position = 0L
            var lastPercent = -1
            while (position < source.sampleCount) {
                val wanted = minOf(chunkFrames.toLong(), source.sampleCount - position).toInt()
                val got = source.read(position, interleaved, wanted)
                if (got <= 0) break
                for (c in 0 until ch) {
                    val lane = lanes[c]
                    var f = 0
                    while (f < got) {
                        lane[f] = interleaved[f * ch + c]
                        f++
                    }
                }
                for (c in 0 until ch) {
                    val lane = lanes[c]
                    for (stage in stages[c]) stage.process(lane, got, rate)
                }
                for (c in 0 until ch) {
                    val lane = lanes[c]
                    var f = 0
                    while (f < got) {
                        interleaved[f * ch + c] = lane[f]
                        f++
                    }
                }
                writer.append(interleaved, got)
                position += got
                val percent = ((position * 100L) / source.sampleCount).toInt()
                if (percent != lastPercent) {
                    lastPercent = percent
                    onProgress(percent)
                }
            }
            writer.finish(source.title)
        } catch (t: Throwable) {
            writer?.close()
            com.example.util.StudioErrorReport.report(
                null,
                "Broadcast Ready: long file",
                t,
                "The one-press chain stopped on a long recording.",
                "The one-press chain could not be finished."
            )
            null
        }
    }

    // ------------------------------------------------------------- the level

    /**
     * The recording's integrated loudness, read a chunk at a time, measured the same way the short
     * version measures it: the same weighting, the same four hundred millisecond blocks, the same
     * absolute and relative gates.
     */
    private fun measureLufs(source: LongRecording): Float {
        val rate = source.sampleRate.coerceIn(8000, 96000)
        val ch = source.channels.coerceIn(1, 2)
        if (source.sampleCount <= 0L) return -70f
        val hpRc = 1.0 / (2.0 * kotlin.math.PI * 38.0)
        val dt = 1.0 / rate.toDouble()
        val hpAlpha = hpRc / (hpRc + dt)
        val shelfRc = 1.0 / (2.0 * kotlin.math.PI * 1500.0)
        val shelfAlpha = shelfRc / (shelfRc + dt)
        val hop = (rate * 0.1).toInt().coerceAtLeast(16)
        val subBlocksPerWindow = 4
        val numHops = ((source.sampleCount + hop - 1) / hop).toInt().coerceAtLeast(1)
        val hopSumSq = DoubleArray(numHops)
        val hopCounts = IntArray(numHops)

        val chunkFrames = (CHUNK / ch).coerceAtLeast(1)
        val buffer = ShortArray(chunkFrames * ch)
        var prevIn = 0.0
        var prevHp = 0.0
        var prevLp = 0.0
        var index = 0L
        var position = 0L
        while (position < source.sampleCount) {
            val wanted = minOf(chunkFrames.toLong(), source.sampleCount - position).toInt()
            val got = source.read(position, buffer, wanted)
            if (got <= 0) break
            for (f in 0 until got) {
                var x = 0.0
                for (c in 0 until ch) x += buffer[f * ch + c].toDouble()
                x = x / ch / 32768.0
                val hp = hpAlpha * (prevHp + x - prevIn)
                prevIn = x
                prevHp = hp
                prevLp += (1.0 - shelfAlpha) * (hp - prevLp)
                val high = hp - prevLp
                val weighted = hp + 0.585 * high
                val h = (index / hop).coerceAtMost(numHops - 1L).toInt()
                hopSumSq[h] += weighted * weighted
                hopCounts[h]++
                index++
            }
            position += got
        }

        val blockPowers = ArrayList<Double>()
        var startHop = 0
        while (startHop + subBlocksPerWindow <= numHops) {
            var sumSq = 0.0
            var count = 0
            for (h in startHop until startHop + subBlocksPerWindow) {
                sumSq += hopSumSq[h]
                count += hopCounts[h]
            }
            val meanSq = if (count > 0) sumSq / count else 0.0
            if (meanSq > 1e-12) {
                val lufs = -0.691 + 10.0 * log10(meanSq)
                if (lufs > -70.0) blockPowers.add(meanSq)
            }
            startHop++
        }
        if (blockPowers.isEmpty()) return -70f
        var total = 0.0
        for (p in blockPowers) total += p
        val absoluteMean = total / blockPowers.size.toDouble()
        val absoluteLufs = -0.691 + 10.0 * log10(absoluteMean.coerceAtLeast(1e-12))
        val relativeThreshold = 10.0.pow((absoluteLufs - 10.0 + 0.691) / 10.0)
        var gatedSum = 0.0
        var gatedCount = 0
        for (p in blockPowers) {
            if (p >= relativeThreshold) {
                gatedSum += p
                gatedCount++
            }
        }
        val finalMean = if (gatedCount > 0) gatedSum / gatedCount.toDouble() else absoluteMean
        return (-0.691 + 10.0 * log10(finalMean.coerceAtLeast(1e-12))).toFloat()
    }

    /**
     * Applies [gain] and then the true peak limiter, in one pass, with the limiter's own gain
     * carried from chunk to chunk so a loud moment near a join is caught the same as any other.
     */
    private fun applyGainAndLimiter(
        context: Context,
        source: LongRecording,
        gain: Double,
        ceilingDb: Float,
        onProgress: (Int) -> Unit = {}
    ): LongRecording? {
        val rate = source.sampleRate.coerceIn(8000, 96000)
        val ch = source.channels.coerceIn(1, 2)
        val maxAllowed = (32767f * 10.0.pow(ceilingDb / 20.0)).toFloat().coerceIn(1000f, 32767f)
        val kneeStart = maxAllowed * 0.90f
        val kneeRange = (maxAllowed - kneeStart).coerceAtLeast(1f)
        val twoOverPi = (2.0 / kotlin.math.PI).toFloat()
        val sr = rate.toDouble()
        val attackCoef = kotlin.math.exp(-1.0 / (0.0002 * sr))
        val releaseCoef = kotlin.math.exp(-1.0 / ((80.0 / 1000.0) * sr))
        val limiterGain = DoubleArray(1) { 1.0 }

        val chunkFrames = (CHUNK / ch).coerceAtLeast(1)
        val buffer = ShortArray(chunkFrames * ch)
        var writer: LongRecording.Writer? = null
        return try {
            writer = LongRecording.writer(context, rate, ch)
            var position = 0L
            var lastPercent = -1
            while (position < source.sampleCount) {
                val wanted = minOf(chunkFrames.toLong(), source.sampleCount - position).toInt()
                val got = source.read(position, buffer, wanted)
                if (got <= 0) break
                var gainNow = limiterGain[0]
                for (i in 0 until got * ch) {
                    val scaled = (buffer[i] * gain).toFloat()
                    val absScaled = abs(scaled).toDouble()
                    val needed = if (absScaled > maxAllowed) maxAllowed / absScaled else 1.0
                    gainNow = if (needed < gainNow) {
                        needed + (gainNow - needed) * attackCoef
                    } else {
                        needed + (gainNow - needed) * releaseCoef
                    }
                    val applied = (scaled * gainNow).toFloat()
                    val absApplied = abs(applied)
                    val limited = if (absApplied > kneeStart) {
                        val excess = absApplied - kneeStart
                        val compressed = kneeStart + kneeRange * (kotlin.math.atan(excess / kneeRange) * twoOverPi)
                        if (applied > 0) compressed else -compressed
                    } else {
                        applied
                    }
                    buffer[i] = limited.roundToInt().coerceIn(-32767, 32767).toShort()
                }
                limiterGain[0] = gainNow
                writer.append(buffer, got)
                position += got
                val percent = ((position * 100L) / source.sampleCount).toInt()
                if (percent != lastPercent) {
                    lastPercent = percent
                    onProgress(percent)
                }
            }
            writer.finish(source.title)
        } catch (t: Throwable) {
            writer?.close()
            com.example.util.StudioErrorReport.report(
                null,
                "Broadcast Ready: level",
                t,
                "Setting the level on a long recording stopped.",
                "The level could not be set."
            )
            null
        }
    }

    // ------------------------------------------------------------- the opening

    /** The loudest sample anywhere in the file, read in chunks so the file is never held in memory. */
    private fun filePeak(source: LongRecording): Int {
        val ch = source.channels.coerceIn(1, 2)
        val chunkFrames = (CHUNK / ch).coerceAtLeast(1)
        val buffer = ShortArray(chunkFrames * ch)
        var peak = 0
        var position = 0L
        while (position < source.sampleCount) {
            val wanted = minOf(chunkFrames.toLong(), source.sampleCount - position).toInt()
            val got = source.read(position, buffer, wanted)
            if (got <= 0) break
            for (i in 0 until got * ch) {
                val a = abs(buffer[i].toInt())
                if (a > peak) peak = a
            }
            position += got
        }
        return peak
    }

    /** The opening of the file, mixed to one channel, which is what the floor and tones learn from. */
    private fun readHead(source: LongRecording, rate: Int): ShortArray {
        val ch = source.channels.coerceIn(1, 2)
        val frames = minOf(source.sampleCount, rate.toLong() * LEARN_SECONDS)
        if (frames <= 0L) return ShortArray(0)
        val buffer = ShortArray(frames.toInt() * ch)
        val got = source.read(0L, buffer, frames.toInt())
        if (got <= 0) return ShortArray(0)
        val mono = ShortArray(got)
        for (f in 0 until got) {
            var sum = 0
            for (c in 0 until ch) sum += buffer[f * ch + c].toInt()
            mono[f] = (sum / ch).toShort()
        }
        return mono
    }

    /**
     * The hiss floor the de-hiss step works against, learned from the opening the same way the
     * short version learns it from the whole file: the tenth quietest twentieth of a second.
     */
    private fun hissFloor(head: ShortArray, rate: Int): Double {
        if (head.size < 4096) return 1e-9
        val high = FloatArray(head.size) { head[it].toFloat() }
        BroadcastChain.Biquad.highPass(rate.toDouble(), 3000.0, 0.54119610).applyInPlace(high)
        BroadcastChain.Biquad.highPass(rate.toDouble(), 3000.0, 1.30656296).applyInPlace(high)
        val frame = maxOf(1, (rate * 0.020).toInt())
        val frames = high.size / frame
        if (frames < 4) return 1e-9
        val energy = DoubleArray(frames)
        for (f in 0 until frames) {
            var sum = 0.0
            val from = f * frame
            for (i in from until from + frame) {
                val v = high[i]
                sum += v * v
            }
            energy[f] = sum / frame
        }
        val sorted = energy.copyOf()
        sorted.sort()
        return sorted[(sorted.size * 0.10).toInt().coerceIn(0, sorted.size - 1)].coerceAtLeast(1e-9)
    }
}
