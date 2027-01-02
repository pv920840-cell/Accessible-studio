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
        val afterLoudness = StudioVoiceChain.LoudnessBlocks(rate)
        val finished = levelPass(
            context,
            shaped,
            rate,
            ch,
            gainDb,
            curve,
            StudioVoiceChain.stepSamples(rate),
            s.truePeakDb,
            afterLoudness
        ) { percent ->
            onProgress(75 + (percent * 25) / 100)
        }
        shaped.delete()
        gapFile?.delete()
        if (finished == null) return null
        onProgress(100)
        onSummary(
            "Studio voice. " + gapWords +
                StudioVoiceChain.summaryWords(s, lufs, rangeBefore, afterLoudness.integratedLufs()) +
                " Both channels were kept."
        )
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

    /** Reads the file a chunk at a time and feeds its loudness to the measurement, both channels kept. */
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
        val left = ShortArray(chunkFrames)
        val right = ShortArray(chunkFrames)
        var position = 0L
        var lastPercent = -1
        while (position < source.sampleCount) {
            val wanted = min(chunkFrames.toLong(), source.sampleCount - position).toInt()
            val got = source.read(position, buffer, wanted)
            if (got <= 0) break
            if (ch == 2) {
                for (f in 0 until got) {
                    left[f] = buffer[f * 2]
                    right[f] = buffer[f * 2 + 1]
                }
                counter.feedStereo(left, right, got)
            } else {
                for (f in 0 until got) mono[f] = buffer[f]
                counter.feed(mono, got)
            }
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
        // The same limiter the short recording uses, one per channel, carried from chunk to chunk:
        // it looks ahead, so a long file is held under the same ceiling in the same way instead of
        // by a limiter that has to pull the gain down after the peak has already gone past.
        val limiters = Array(ch) { StudioVoiceChain.PeakLimiter(rate, ceilingDb) }
        val lane = DoubleArray(ch)
        val held = DoubleArray(ch)
        val gain = 10.0.pow(gainDb / 20.0)
        val step = stepSamples.coerceAtLeast(1)
        val curve = if (curveDb.isEmpty()) floatArrayOf(0f) else curveDb
        val chunkFrames = (CHUNK / ch).coerceAtLeast(1)
        val buffer = ShortArray(chunkFrames * ch)
        val mono = ShortArray(chunkFrames)
        val left = ShortArray(chunkFrames)
        val right = ShortArray(chunkFrames)
        var writer: LongRecording.Writer? = null
        return try {
            writer = LongRecording.writer(context, rate, ch)
            var position = 0L
            var lastPercent = -1
            while (position < source.sampleCount) {
                val wanted = min(chunkFrames.toLong(), source.sampleCount - position).toInt()
                val got = source.read(position, buffer, wanted)
                if (got <= 0) break
                var written = 0
                for (f in 0 until got) {
                    val frame = position + f
                    val index = ((frame / step).toInt()).coerceAtMost(curve.size - 1)
                    val next = min(index + 1, curve.size - 1)
                    val within = ((frame - index.toLong() * step).toDouble() / step.toDouble()).coerceIn(0.0, 1.0)
                    val rangeDb = curve[index] + (curve[next] - curve[index]) * within
                    val rangeGain = 10.0.pow(rangeDb / 20.0)
                    for (c in 0 until ch) lane[c] = buffer[f * ch + c].toDouble() * gain * rangeGain
                    var ready = true
                    for (c in 0 until ch) {
                        val limited = limiters[c].push(lane[c])
                        if (limited.isNaN()) {
                            ready = false
                        } else {
                            held[c] = limited
                        }
                    }
                    // The limiter gives a sample back five milliseconds after it took it, so what
                    // is written packs from the start of the buffer and the run-up waits for the
                    // next chunk. Nothing is written until every channel has a value.
                    if (!ready) continue
                    var sum = 0
                    for (c in 0 until ch) {
                        val value = StudioVoiceChain.quantise(held[c])
                        buffer[written * ch + c] = value
                        sum += value.toInt()
                        if (c == 0) left[written] = value else right[written] = value
                    }
                    mono[written] = (sum / ch).toShort()
                    written++
                }
                if (written > 0) {
                    if (ch == 2) after.feedStereo(left, right, written) else after.feed(mono, written)
                    writer.append(buffer, written)
                }
                position += got
                val percent = ((position * 100L) / source.sampleCount).toInt()
                if (percent != lastPercent) {
                    lastPercent = percent
                    onProgress(percent)
                }
            }
            // The five milliseconds the limiter was still holding when the file ran out.
            val tails = Array(ch) { limiters[it].finish() }
            val tailFrames = tails[0].size
            if (tailFrames > 0) {
                val tail = ShortArray(tailFrames * ch)
                for (f in 0 until tailFrames) {
                    var sum = 0
                    for (c in 0 until ch) {
                        val value = StudioVoiceChain.quantise(tails[c][f])
                        tail[f * ch + c] = value
                        sum += value.toInt()
                        if (c == 0) left[f] = value else right[f] = value
                    }
                    mono[f] = (sum / ch).toShort()
                }
                if (ch == 2) after.feedStereo(left, right, tailFrames) else after.feed(mono, tailFrames)
                writer.append(tail, tailFrames)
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
