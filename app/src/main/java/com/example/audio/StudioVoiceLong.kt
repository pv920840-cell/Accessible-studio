package com.example.audio

import android.content.Context
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * The tone, dynamics and level half of Make It Broadcast Ready, for a recording too long to hold in
 * memory.
 *
 * The steps, their order and their numbers are the ones [StudioVoiceChain] runs on a short
 * recording: the rumble cut, the two tone moves, the compressor, then the level, the loudness range
 * and the true peak.
 *
 * Nothing here holds the whole recording. Each step reads the file a chunk at a time and is handed
 * a stretch of the audio before the chunk as well, so its filters and its level have already settled
 * by the time the part that is kept begins and the join is not something the ear can find. The level
 * is measured over the whole file before it is applied, and the loudness range is read from three
 * second blocks of the whole file, so the same recording ends up the same whether it went through
 * the short path or this one.
 */
object StudioVoiceLong {

    /** Frames per read, about six seconds at forty four one. */
    const val CHUNK = 262144

    /**
     * One step, run over a stretch of audio that carries the run-up before it, so its filters have
     * settled by the time the part that is kept starts.
     */
    class WindowTransform(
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
     * The voice steps, in order, built fresh on every call so no channel and no pass ever shares a
     * filter's state with another.
     */
    fun voiceStages(settings: StudioVoiceSettings): List<StreamingAudioFile.BlockTransform> {
        val s = StudioVoiceChain.cleaned(settings)
        val rumble = WindowTransform("rumble cut") { samples, sr ->
            StudioVoiceChain.highPass(samples, sr, s.highPassHz)
        }
        val cut = WindowTransform("tone, the boxiness out") { samples, sr ->
            AudioEffectsProEngine.applySingleBandParametricEq(
                samples = samples,
                centerHz = s.eqCutHz,
                q = s.eqQ,
                gainDb = s.eqCutDb,
                sampleRate = sr
            )
        }
        val lift = WindowTransform("tone, the presence up") { samples, sr ->
            AudioEffectsProEngine.applySingleBandParametricEq(
                samples = samples,
                centerHz = s.eqBoostHz,
                q = s.eqQ,
                gainDb = s.eqBoostDb,
                sampleRate = sr
            )
        }
        val squeeze = WindowTransform("compressor") { samples, sr ->
            StudioVoiceChain.compress(samples, sr, s)
        }
        return listOf(rumble, cut, lift, squeeze)
    }

    /**
     * Runs the whole job over [source]. Returns the finished recording, or null when it could not be
     * made; [onSummary] gets the line to speak when it can.
     */
    fun run(
        context: Context,
        source: LongRecording,
        settings: StudioVoiceSettings = StudioVoiceSettings(),
        trimGaps: Boolean = false,
        gapSettings: SilenceSettings = SilenceSettings(),
        onProgress: (Int) -> Unit = {},
        onSummary: (String) -> Unit = {}
    ): LongRecording? {
        if (source.sampleCount <= 0L) return null
        val rate = source.sampleRate.coerceIn(8000, 96000)
        val ch = source.channels.coerceIn(1, 2)
        val s = StudioVoiceChain.cleaned(settings)

        // The dead air goes first, so the rest of the chain has less to carry.
        var working = source
        var gapFile: LongRecording? = null
        var gapWords = ""
        if (trimGaps) {
            val trimmed = SilenceRemover.removeSilenceLong(context, working, gapSettings) { percent ->
                onProgress((percent * 15) / 100)
            }
            val record = trimmed.first
            if (record != null) {
                gapFile = record
                working = record
                if (trimmed.second.pauses > 0) gapWords = SilenceRemover.describe(trimmed.second) + " "
            }
        }

        val shaped = chainPass(context, working, rate, ch, s) { percent ->
            onProgress(15 + (percent * 50) / 100)
        }
        if (shaped == null) {
            gapFile?.delete()
            return null
        }

        val counter = StudioVoiceChain.LoudnessBlocks(rate)
        measurePass(shaped, rate, ch, counter) { percent ->
            onProgress(65 + (percent * 10) / 100)
        }
        val lufs = counter.integratedLufs()
        if (lufs <= -68f) {
            shaped.delete()
            gapFile?.delete()
            return null
        }
        val blocks = counter.blocks()
        val rangeBefore = StudioVoiceChain.loudnessRange(blocks)
        val gainDb = StudioVoiceChain.levelGainDb(lufs, s.targetLufs)
        val curve = StudioVoiceChain.rangeCurve(blocks, s.targetLra)
        val finished = levelPass(
            context,
            shaped,
            rate,
            ch,
            gainDb,
            curve,
            StudioVoiceChain.stepSamples(rate),
            s.truePeakDb,
            StudioVoiceChain.LoudnessBlocks(rate)
        ) { percent ->
            onProgress(75 + (percent * 25) / 100)
        }
        shaped.delete()
        gapFile?.delete()
        if (finished == null) return null
        onProgress(100)
        onSummary("Studio voice. " + gapWords + StudioVoiceChain.summaryWords(s, lufs, rangeBefore) + " Both channels were kept.")
        return finished
    }

    /**
     * Reads the file a chunk at a time, runs every voice step on each channel's own copy of the
     * chunk, and writes the result into a fresh work file.
     */
    private fun chainPass(
        context: Context,
        source: LongRecording,
        rate: Int,
        ch: Int,
        s: StudioVoiceSettings,
        onProgress: (Int) -> Unit
    ): LongRecording? {
        val chunkFrames = (CHUNK / ch).coerceAtLeast(1)
        val interleaved = ShortArray(chunkFrames * ch)
        val lanes = Array(ch) { ShortArray(chunkFrames) }
        val stages = Array(ch) { voiceStages(s) }
        var writer: LongRecording.Writer? = null
        return try {
            writer = LongRecording.writer(context, rate, ch)
            var position = 0L
            var lastPercent = -1
            while (position < source.sampleCount) {
                val wanted = min(chunkFrames.toLong(), source.sampleCount - position).toInt()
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
                    for (step in stages[c]) step.process(lane, got, rate)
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
                "Studio Voice: long file",
                t,
                "Studio Voice stopped on a long recording.",
                "Studio Voice could not be finished."
            )
            null
        }
    }

    /** Reads the file a chunk at a time and feeds its mixdown to the loudness measurement. */
    fun measurePass(
        source: LongRecording,
        rate: Int,
        ch: Int,
        counter: StudioVoiceChain.LoudnessBlocks,
        onProgress: (Int) -> Unit
    ) {
        val chunkFrames = (CHUNK / ch).coerceAtLeast(1)
        val buffer = ShortArray(chunkFrames * ch)
        val mono = ShortArray(chunkFrames)
        var position = 0L
        var lastPercent = -1
        while (position < source.sampleCount) {
            val wanted = min(chunkFrames.toLong(), source.sampleCount - position).toInt()
            val got = source.read(position, buffer, wanted)
            if (got <= 0) break
            for (f in 0 until got) {
                var sum = 0
                for (c in 0 until ch) sum += buffer[f * ch + c].toInt()
                mono[f] = (sum / ch).toShort()
            }
            counter.feed(mono, got)
            position += got
            val percent = ((position * 100L) / source.sampleCount).toInt()
            if (percent != lastPercent) {
                lastPercent = percent
                onProgress(percent)
            }
        }
    }

    /**
     * Applies the level, the loudness range curve and the true peak limiter in one pass, with the
     * limiter's own gain carried from chunk to chunk so a loud moment near a join is caught the same
     * as any other. The result is fed to [after] as it is written, so the range it ended at is
     * measured from the audio that was actually saved.
     */
    fun levelPass(
        context: Context,
        source: LongRecording,
        rate: Int,
        ch: Int,
        gainDb: Float,
        curveDb: FloatArray,
        stepSamples: Int,
        ceilingDb: Float,
        after: StudioVoiceChain.LoudnessBlocks,
        onProgress: (Int) -> Unit
    ): LongRecording? {
        val maxAllowed = (32767f * 10.0.pow(ceilingDb / 20.0)).toFloat().coerceIn(1000f, 32767f)
        val kneeStart = maxAllowed * 0.90f
        val kneeRange = (maxAllowed - kneeStart).coerceAtLeast(1f)
        val twoOverPi = (2.0 / kotlin.math.PI).toFloat()
        val sr = rate.toDouble()
        val attackCoef = kotlin.math.exp(-1.0 / (0.0002 * sr))
        val releaseCoef = kotlin.math.exp(-1.0 / ((80.0 / 1000.0) * sr))
        val limiterGain = doubleArrayOf(1.0)
        val gain = 10.0.pow(gainDb / 20.0)
        val step = stepSamples.coerceAtLeast(1)
        val curve = if (curveDb.isEmpty()) floatArrayOf(0f) else curveDb
        val chunkFrames = (CHUNK / ch).coerceAtLeast(1)
        val buffer = ShortArray(chunkFrames * ch)
        val mono = ShortArray(chunkFrames)
        var writer: LongRecording.Writer? = null
        return try {
            writer = LongRecording.writer(context, rate, ch)
            var position = 0L
            var lastPercent = -1
            while (position < source.sampleCount) {
                val wanted = min(chunkFrames.toLong(), source.sampleCount - position).toInt()
                val got = source.read(position, buffer, wanted)
                if (got <= 0) break
                var gainNow = limiterGain[0]
                for (f in 0 until got) {
                    val frame = position + f
                    val index = ((frame / step).toInt()).coerceAtMost(curve.size - 1)
                    val next = min(index + 1, curve.size - 1)
                    val within = ((frame - index.toLong() * step).toDouble() / step.toDouble()).coerceIn(0.0, 1.0)
                    val rangeDb = curve[index] + (curve[next] - curve[index]) * within
                    val rangeGain = 10.0.pow(rangeDb / 20.0)
                    for (c in 0 until ch) {
                        val i = f * ch + c
                        val scaled = buffer[i].toDouble() * gain * rangeGain
                        val absScaled = abs(scaled)
                        val needed = if (absScaled > maxAllowed) maxAllowed / absScaled else 1.0
                        gainNow = if (needed < gainNow) {
                            needed + (gainNow - needed) * attackCoef
                        } else {
                            needed + (gainNow - needed) * releaseCoef
                        }
                        val applied = scaled * gainNow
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
                    var sum = 0
                    for (c in 0 until ch) sum += buffer[f * ch + c].toInt()
                    mono[f] = (sum / ch).toShort()
                }
                limiterGain[0] = gainNow
                after.feed(mono, got)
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
}
