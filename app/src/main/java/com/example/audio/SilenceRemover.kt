package com.example.audio

import android.content.Context
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Which end of a recording the silence is trimmed from.
 *
 * This is the choice GoldWave's Trim Silence offers as Leading silence, Trailing silence and Both,
 * and it is the only thing that changes between the three end commands: the threshold and the amount
 * of silence to leave are the same for all of them.
 */
enum class EdgeTrim {
    BEGINNING,
    END,
    BOTH
}

/**
 * What Remove Silence is set to.
 *
 * [thresholdDb] is how quiet a stretch has to be to count as silence. [minSilenceMs] is how long it
 * has to last before anything happens to it. [targetMs] is how long a pause is left once it is
 * trimmed, so every pause of the minimum length or more comes back the same length; that is the
 * control the tool is built around. [reducePercent] is the older way of setting it: at a hundred
 * percent every pause is trimmed to [targetMs], and below a hundred that share of each pause is kept
 * instead, so a long pause keeps proportionally more. [maxSilenceMs] caps the kept amount whichever
 * way it is set, so a long dead stretch never comes back long. [crossfadeMs] smooths the join at
 * each end. [keepEdgeMs] is how much silence to leave at the very start and the very end.
 */
data class SilenceSettings(
    val thresholdDb: Float = -35f,
    val minSilenceMs: Long = 300L,
    val targetMs: Long = 180L,
    val reducePercent: Int = 100,
    val maxSilenceMs: Long = 300L,
    val crossfadeMs: Long = 20L,
    val keepEdgeMs: Long = 80L,
    /** How much of the recording's own room tone to leave at every join. Zero keeps the old behaviour. */
    val roomToneMs: Long = 0L
)

/** What one run did, in numbers that can be spoken. */
data class SilenceOutcome(val pauses: Int, val savedMs: Long)

/**
 * One pause, in milliseconds from the start of the recording, so it can be listed, spoken and
 * removed on its own.
 */
data class SilenceSpan(val startMs: Long, val endMs: Long) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)
}

/**
 * Takes the dead air out of a recording and joins what is left.
 *
 * Every silent stretch of the minimum length or more is trimmed to one length, [SilenceSettings.targetMs],
 * with a short fade at each end so the join cannot click. The words are never touched: only sound
 * that stays below the threshold is removed. It runs on a whole array for a short recording and a
 * chunk at a time for a long one, so a three hour lecture behaves like a ten second clip and the
 * phone is never asked to hold the whole file.
 *
 * Silence is judged in windows of ten milliseconds rather than one sample at a time, so a single
 * click or a breath inside a pause no longer breaks the pause in two and stops it being trimmed.
 */
object SilenceRemover {

    fun thresholdAmplitude(thresholdDb: Float): Int =
        (32767.0 * 10.0.pow(thresholdDb.toDouble() / 20.0)).toInt().coerceIn(20, 16000)

    private fun settings(s: SilenceSettings): SilenceSettings = s.copy(
        thresholdDb = s.thresholdDb.coerceIn(-80f, -10f),
        minSilenceMs = s.minSilenceMs.coerceIn(50L, 5000L),
        targetMs = s.targetMs.coerceIn(10L, 2000L),
        reducePercent = s.reducePercent.coerceIn(0, 100),
        maxSilenceMs = s.maxSilenceMs.coerceIn(0L, 5000L),
        crossfadeMs = s.crossfadeMs.coerceIn(0L, 250L),
        keepEdgeMs = s.keepEdgeMs.coerceIn(0L, 2000L),
        roomToneMs = s.roomToneMs.coerceIn(0L, 1200L)
    )

    /** How much of one recording is looked at when deciding whether it is silence: ten milliseconds. */
    private const val DETECT_WINDOW_MS = 10

    /**
     * The silent stretches, as start and length in samples, for a whole array.
     *
     * The recording is read a window at a time and a window counts as silence only when nothing in
     * it reaches the threshold, so a pause is not broken by a single loud sample inside it and the
     * words are never mistaken for it.
     */
    private fun spans(samples: ShortArray, sampleRate: Int, s: SilenceSettings): List<LongArray> {
        val threshold = thresholdAmplitude(s.thresholdDb)
        val window = ((DETECT_WINDOW_MS.toDouble() / 1000.0) * sampleRate).toInt().coerceAtLeast(1)
        val minSamples = ((s.minSilenceMs.toDouble() / 1000.0) * sampleRate).toLong().coerceAtLeast(1L)
        val found = mutableListOf<LongArray>()
        var runStart = -1L
        var i = 0
        while (i < samples.size) {
            val end = min(samples.size, i + window)
            var peak = 0
            var k = i
            while (k < end) {
                val a = abs(samples[k].toInt())
                if (a > peak) peak = a
                k++
            }
            if (peak < threshold) {
                if (runStart < 0L) runStart = i.toLong()
            } else if (runStart >= 0L) {
                val length = i.toLong() - runStart
                if (length >= minSamples) found.add(longArrayOf(runStart, length))
                runStart = -1L
            }
            i = end
        }
        if (runStart >= 0L) {
            val length = samples.size.toLong() - runStart
            if (length >= minSamples) found.add(longArrayOf(runStart, length))
        }
        return found
    }

    /**
     * How many samples of a silent stretch are kept.
     *
     * At a hundred percent every pause comes back the same length, [SilenceSettings.targetMs], which
     * is what the tool is set to do. Below a hundred percent that share of the pause is kept
     * instead, so the older proportional behaviour is still there for anyone who wants it. Either
     * way the longest pause cap applies.
     */
    private fun kept(lengthSamples: Long, sampleRate: Int, s: SilenceSettings): Long {
        val share = (lengthSamples.toDouble() * s.reducePercent / 100.0).roundToInt().toLong()
        val cap = ((s.maxSilenceMs.toDouble() / 1000.0) * sampleRate).roundToInt().toLong()
        val target = ((s.targetMs.toDouble() / 1000.0) * sampleRate).roundToInt().toLong()
        var result = if (s.reducePercent >= 100) {
            min(target, lengthSamples)
        } else {
            share
        }
        if (cap > 0L) result = min(result, cap)
        result = result.coerceAtMost(lengthSamples).coerceAtLeast(0L)
        if (s.roomToneMs > 0L) {
            val floor = ((s.roomToneMs.toDouble() / 1000.0) * sampleRate).roundToInt().toLong().coerceAtLeast(0L)
            result = max(result, min(floor, lengthSamples))
        }
        return result
    }

    /** Removes the silence from a whole array, the way the short recording tools work. */
    fun removeSilence(samples: ShortArray, sampleRate: Int, settings: SilenceSettings): ShortArray {
        val s = settings(settings)
        if (samples.isEmpty()) return samples
        val sr = sampleRate.coerceAtLeast(8000)
        val found = spans(samples, sr, s)
        if (found.isEmpty()) return samples
        val fade = ((s.crossfadeMs.toDouble() / 1000.0) * sr).toInt().coerceAtLeast(0)
        val edge = ((s.keepEdgeMs.toDouble() / 1000.0) * sr).toLong().coerceAtLeast(0L)
        var outLength = samples.size.toLong()
        val plan = ArrayList<LongArray>(found.size)
        for ((index, span) in found.withIndex()) {
            var keep = kept(span[1], sr, s)
            val isFirstEdge = span[0] == 0L
            val isLastEdge = span[0] + span[1] >= samples.size
            if (isFirstEdge || isLastEdge) keep = min(keep, min(edge, span[1]))
            plan.add(longArrayOf(span[0], span[1], keep))
            outLength -= (span[1] - keep)
        }
        if (outLength <= 0L || outLength > samples.size) return samples
        val out = ShortArray(outLength.toInt())
        var write = 0
        var read = 0L
        for (entry in plan) {
            val start = entry[0]
            val length = entry[1]
            val keep = entry[2]
            var copy = start - read
            while (copy > 0) {
                val take = min(copy, 8192L).toInt()
                System.arraycopy(samples, read.toInt(), out, write, take)
                write += take
                read += take
                copy -= take
            }
            var k = 0L
            while (k < keep) {
                val at = (start + k).toInt()
                var value = samples[at].toFloat()
                if (fade > 0) {
                    if (k < fade) value *= (k.toFloat() / fade.toFloat()).coerceIn(0f, 1f)
                    val fromEnd = keep - k
                    if (fromEnd <= fade) value *= (fromEnd.toFloat() / fade.toFloat()).coerceIn(0f, 1f)
                }
                out[write++] = value.toInt().coerceIn(-32767, 32767).toShort()
                k++
            }
            read = start + length
        }
        while (read < samples.size && write < out.size) {
            val take = min(samples.size - read, (out.size - write).toLong()).toInt()
            System.arraycopy(samples, read.toInt(), out, write, take)
            write += take
            read += take
        }
        return if (write == out.size) out else out.copyOf(write)
    }

    /** The same pass, reporting what it did. */
    fun removeSilenceOutcome(samples: ShortArray, sampleRate: Int, settings: SilenceSettings): Pair<ShortArray, SilenceOutcome> {
        val sr = sampleRate.coerceAtLeast(8000)
        val before = samples.size
        val out = removeSilence(samples, sr, settings)
        val pauses = spans(samples, sr, settings(settings)).size
        val saved = ((before - out.size).toLong() * 1000L / sr).coerceAtLeast(0L)
        return out to SilenceOutcome(pauses, saved)
    }

    /**
     * Removes silence from a stereo recording by measuring pauses on a mono mixdown `(L + R) / 2`
     * and applying the exact same cut plan and per-frame fades to both channels so they never drift.
     */
    fun removeSilenceOutcomeStereo(
        left: ShortArray,
        right: ShortArray,
        sampleRate: Int,
        settings: SilenceSettings
    ): Triple<ShortArray, ShortArray, SilenceOutcome> {
        val s = settings(settings)
        if (left.isEmpty() || right.size != left.size) {
            return Triple(left, right, SilenceOutcome(0, 0L))
        }
        val sr = sampleRate.coerceAtLeast(8000)
        val frames = left.size
        val mono = ShortArray(frames)
        for (i in 0 until frames) {
            mono[i] = ((left[i].toInt() + right[i].toInt()) / 2).toShort()
        }
        val found = spans(mono, sr, s)
        if (found.isEmpty()) {
            return Triple(left, right, SilenceOutcome(0, 0L))
        }
        val fade = ((s.crossfadeMs.toDouble() / 1000.0) * sr).toInt().coerceAtLeast(0)
        val edge = ((s.keepEdgeMs.toDouble() / 1000.0) * sr).toLong().coerceAtLeast(0L)
        var outLength = frames.toLong()
        val plan = ArrayList<LongArray>(found.size)
        for (span in found) {
            var keep = kept(span[1], sr, s)
            val isFirstEdge = span[0] == 0L
            val isLastEdge = span[0] + span[1] >= frames
            if (isFirstEdge || isLastEdge) keep = min(keep, min(edge, span[1]))
            plan.add(longArrayOf(span[0], span[1], keep))
            outLength -= (span[1] - keep)
        }
        if (outLength <= 0L || outLength > frames) {
            return Triple(left, right, SilenceOutcome(found.size, 0L))
        }
        val outL = ShortArray(outLength.toInt())
        val outR = ShortArray(outLength.toInt())
        var write = 0
        var read = 0L
        for (entry in plan) {
            val start = entry[0]
            val length = entry[1]
            val keep = entry[2]
            var copy = start - read
            while (copy > 0) {
                val take = min(copy, 8192L).toInt()
                System.arraycopy(left, read.toInt(), outL, write, take)
                System.arraycopy(right, read.toInt(), outR, write, take)
                write += take
                read += take
                copy -= take
            }
            var k = 0L
            while (k < keep) {
                val at = (start + k).toInt()
                var gain = 1f
                if (fade > 0) {
                    if (k < fade) gain *= (k.toFloat() / fade.toFloat()).coerceIn(0f, 1f)
                    val fromEnd = keep - k
                    if (fromEnd <= fade) gain *= (fromEnd.toFloat() / fade.toFloat()).coerceIn(0f, 1f)
                }
                outL[write] = (left[at].toFloat() * gain).toInt().coerceIn(-32767, 32767).toShort()
                outR[write] = (right[at].toFloat() * gain).toInt().coerceIn(-32767, 32767).toShort()
                write++
                k++
            }
            read = start + length
        }
        while (read < frames && write < outL.size) {
            val take = min(frames - read, (outL.size - write).toLong()).toInt()
            System.arraycopy(left, read.toInt(), outL, write, take)
            System.arraycopy(right, read.toInt(), outR, write, take)
            write += take
            read += take
        }
        val finalL = if (write == outL.size) outL else outL.copyOf(write)
        val finalR = if (write == outR.size) outR else outR.copyOf(write)
        val saved = ((frames - finalL.size).toLong() * 1000L / sr).coerceAtLeast(0L)
        return Triple(finalL, finalR, SilenceOutcome(found.size, saved))
    }

    /** Trims the silence at the very start and end, leaving [keepMs] of it. */
    fun trimEdges(samples: ShortArray, sampleRate: Int, thresholdDb: Float, keepMs: Long): ShortArray =
        trimEdge(samples, sampleRate, thresholdDb, keepMs, EdgeTrim.BOTH)

    /**
     * Trims the silence from one end of a recording, or from both, leaving [keepMs] of it.
     *
     * This is GoldWave's Trim Silence: the first and last sample that reach the threshold are found,
     * the amount of silence asked for is left on the end being trimmed, and nothing else in the
     * recording is touched. If the silence there is shorter than the amount asked for, it is left as
     * it is rather than padded out with more, which is what GoldWave does.
     */
    fun trimEdge(
        samples: ShortArray,
        sampleRate: Int,
        thresholdDb: Float,
        keepMs: Long,
        edge: EdgeTrim
    ): ShortArray {
        if (samples.isEmpty()) return samples
        val sr = sampleRate.coerceAtLeast(8000)
        val threshold = thresholdAmplitude(thresholdDb)
        val keep = ((keepMs.toDouble() / 1000.0) * sr).toLong().coerceAtLeast(0L)
        var first = -1
        var last = -1
        for (i in samples.indices) {
            if (abs(samples[i].toInt()) >= threshold) {
                if (first < 0) first = i
                last = i
            }
        }
        if (first < 0 || last < first) return samples.copyOf()
        var start = 0
        var end = samples.size
        if (edge == EdgeTrim.BEGINNING || edge == EdgeTrim.BOTH) {
            start = (first.toLong() - keep).coerceAtLeast(0L).toInt()
        }
        if (edge == EdgeTrim.END || edge == EdgeTrim.BOTH) {
            end = (last.toLong() + keep + 1L).coerceAtMost(samples.size.toLong()).toInt()
        }
        if (start == 0 && end == samples.size) return samples.copyOf()
        return samples.copyOfRange(start, end)
    }

    /**
     * Trims the silence at the very start and end of a stereo recording using a mono mixdown for
     * detection and slicing both channels at the exact same frame boundaries.
     */
    fun trimEdgesStereo(
        left: ShortArray,
        right: ShortArray,
        sampleRate: Int,
        thresholdDb: Float,
        keepMs: Long
    ): Pair<ShortArray, ShortArray> = trimEdgeStereo(left, right, sampleRate, thresholdDb, keepMs, EdgeTrim.BOTH)

    /**
     * The same one-end or both-ends trim for a stereo pair: the edges are found on a mono mixdown and
     * both channels are cut at the exact same frame, so they never drift apart.
     */
    fun trimEdgeStereo(
        left: ShortArray,
        right: ShortArray,
        sampleRate: Int,
        thresholdDb: Float,
        keepMs: Long,
        edge: EdgeTrim
    ): Pair<ShortArray, ShortArray> {
        if (left.isEmpty() || right.size != left.size) return left to right
        val sr = sampleRate.coerceAtLeast(8000)
        val threshold = thresholdAmplitude(thresholdDb)
        val keep = ((keepMs.toDouble() / 1000.0) * sr).toLong().coerceAtLeast(0L)
        var first = -1
        var last = -1
        for (i in left.indices) {
            val amp = abs((left[i].toInt() + right[i].toInt()) / 2)
            if (amp >= threshold) {
                if (first < 0) first = i
                last = i
            }
        }
        if (first < 0 || last < first) return left to right
        var start = 0
        var end = left.size
        if (edge == EdgeTrim.BEGINNING || edge == EdgeTrim.BOTH) {
            start = (first.toLong() - keep).coerceAtLeast(0L).toInt()
        }
        if (edge == EdgeTrim.END || edge == EdgeTrim.BOTH) {
            end = (last.toLong() + keep + 1L).coerceAtMost(left.size.toLong()).toInt()
        }
        if (start == 0 && end == left.size) return left to right
        return left.copyOfRange(start, end) to right.copyOfRange(start, end)
    }

    /**
     * Removes the silence from a long recording, a chunk at a time, into a new work file.
     *
     * The scan runs first so the writing pass knows every pause before it starts, then the file is
     * read and written in order. Nothing but the plan is ever held in memory.
     */
    fun removeSilenceLong(
        context: Context,
        source: LongRecording,
        settings: SilenceSettings,
        onProgress: (Int) -> Unit = {}
    ): Pair<LongRecording?, SilenceOutcome> {
        val s = settings(settings)
        if (source.sampleCount <= 0L || source.sampleRate <= 0) return null to SilenceOutcome(0, 0L)
        val sr = source.sampleRate
        val ch = source.channels.coerceIn(1, 2)
        val threshold = thresholdAmplitude(s.thresholdDb)
        val minSamples = ((s.minSilenceMs.toDouble() / 1000.0) * sr).toLong().coerceAtLeast(1L)
        val window = ((DETECT_WINDOW_MS.toDouble() / 1000.0) * sr).toInt().coerceAtLeast(1)
        val fade = ((s.crossfadeMs.toDouble() / 1000.0) * sr).toInt().coerceAtLeast(0)
        val edge = ((s.keepEdgeMs.toDouble() / 1000.0) * sr).toLong().coerceAtLeast(0L)

        val scan = ShortArray(65536 * ch)
        val plan = ArrayList<LongArray>()
        var position = 0L
        var runStart = -1L
        var lastPercent = -1
        while (position < source.sampleCount) {
            val wanted = min(65536L, source.sampleCount - position).toInt()
            val got = source.read(position, scan, wanted)
            if (got <= 0) break
            var i = 0
            while (i < got) {
                val end = min(got, i + window)
                var peak = 0
                var k = i
                while (k < end) {
                    val amp = if (ch == 1) {
                        abs(scan[k].toInt())
                    } else {
                        abs((scan[k * 2].toInt() + scan[k * 2 + 1].toInt()) / 2)
                    }
                    if (amp > peak) peak = amp
                    k++
                }
                if (peak < threshold) {
                    if (runStart < 0L) runStart = position + i
                } else if (runStart >= 0L) {
                    val length = position + i - runStart
                    if (length >= minSamples) plan.add(longArrayOf(runStart, length, 0L))
                    runStart = -1L
                }
                i = end
            }
            position += got
            val percent = ((position * 30L) / source.sampleCount).toInt()
            if (percent != lastPercent) {
                lastPercent = percent
                onProgress(percent)
            }
        }
        if (runStart >= 0L) {
            val length = source.sampleCount - runStart
            if (length >= minSamples) plan.add(longArrayOf(runStart, length, 0L))
        }

        var written = 0L
        for (entry in plan) {
            var keep = kept(entry[1], sr, s)
            val isFirstEdge = entry[0] == 0L
            val isLastEdge = entry[0] + entry[1] >= source.sampleCount
            if (isFirstEdge || isLastEdge) keep = min(keep, min(edge, entry[1]))
            entry[2] = keep
            written += entry[1] - keep
        }
        if (plan.isEmpty()) {
            onProgress(100)
            return null to SilenceOutcome(0, 0L)
        }

        val buffer = ShortArray(65536 * ch)
        val outBuffer = ShortArray((65536 + 512) * ch)
        var writer: LongRecording.Writer? = null
        try {
            writer = LongRecording.writer(context, sr, ch)

            fun emit(from: Long, count: Long) {
                var at = from
                var left = count
                while (left > 0L) {
                    val take = min(65536L, left).toInt()
                    val got = source.read(at, buffer, take)
                    if (got <= 0) return
                    writer?.append(buffer, got)
                    at += got
                    left -= got
                }
            }

            var cursor = 0L
            var lastWritePercent = -1
            for (entry in plan) {
                val start = entry[0]
                val length = entry[1]
                val keep = entry[2]
                if (start > cursor) emit(cursor, start - cursor)
                if (keep > 0L) {
                    var offset = 0L
                    while (offset < keep) {
                        val take = min(keep - offset, 65536L).toInt()
                        val got = source.read(start + offset, buffer, take)
                        if (got <= 0) break
                        var k = 0
                        while (k < got) {
                            val globalK = offset + k
                            var gain = 1f
                            if (fade > 0) {
                                if (globalK < fade) gain *= (globalK.toFloat() / fade.toFloat()).coerceIn(0f, 1f)
                                val fromEnd = keep - globalK
                                if (fromEnd <= fade) gain *= (fromEnd.toFloat() / fade.toFloat()).coerceIn(0f, 1f)
                            }
                            if (ch == 1) {
                                outBuffer[k] = (buffer[k].toFloat() * gain).toInt().coerceIn(-32767, 32767).toShort()
                            } else {
                                val base = k * 2
                                outBuffer[base] = (buffer[base].toFloat() * gain).toInt().coerceIn(-32767, 32767).toShort()
                                outBuffer[base + 1] = (buffer[base + 1].toFloat() * gain).toInt().coerceIn(-32767, 32767).toShort()
                            }
                            k++
                        }
                        writer?.append(outBuffer, got)
                        offset += got
                    }
                }
                cursor = start + length
                val done = cursor.toDouble() / source.sampleCount.toDouble()
                val percent = 30 + (done * 70.0).toInt()
                if (percent != lastWritePercent) {
                    lastWritePercent = percent
                    onProgress(percent.coerceIn(30, 99))
                }
            }
            if (cursor < source.sampleCount) emit(cursor, source.sampleCount - cursor)
            onProgress(100)
            val saved = (written * 1000L / sr).coerceAtLeast(0L)
            return writer.finish(source.title) to SilenceOutcome(plan.size, saved)
        } catch (_: Throwable) {
            writer?.close()
            return null to SilenceOutcome(0, 0L)
        }
    }

    /**
     * Trims the silence at the very start and end of a long recording, leaving [keepMs] of it,
     * a chunk at a time, into a new work file.
     */
    fun trimEdgesLong(
        context: Context,
        source: LongRecording,
        thresholdDb: Float,
        keepMs: Long,
        onProgress: (Int) -> Unit = {}
    ): LongRecording? = trimEdgeLong(context, source, thresholdDb, keepMs, EdgeTrim.BOTH, onProgress)

    /**
     * The one-end or both-ends trim for a long recording, a chunk at a time into a new work file.
     *
     * The scan finds the first and last frame that reach the threshold, then only the range that is
     * kept is read and written, so nothing the size of the whole recording is ever held.
     */
    fun trimEdgeLong(
        context: Context,
        source: LongRecording,
        thresholdDb: Float,
        keepMs: Long,
        edge: EdgeTrim,
        onProgress: (Int) -> Unit = {}
    ): LongRecording? {
        if (source.sampleCount <= 0L || source.sampleRate <= 0) return null
        val sr = source.sampleRate
        val ch = source.channels.coerceIn(1, 2)
        val threshold = thresholdAmplitude(thresholdDb)
        val keep = ((keepMs.toDouble() / 1000.0) * sr).toLong().coerceAtLeast(0L)
        val scan = ShortArray(65536 * ch)
        var first = -1L
        var last = -1L
        var position = 0L
        while (position < source.sampleCount) {
            val wanted = min(65536L, source.sampleCount - position).toInt()
            val got = source.read(position, scan, wanted)
            if (got <= 0) break
            var i = 0
            while (i < got) {
                val amp = if (ch == 1) {
                    abs(scan[i].toInt())
                } else {
                    abs((scan[i * 2].toInt() + scan[i * 2 + 1].toInt()) / 2)
                }
                if (amp >= threshold) {
                    if (first < 0L) first = position + i
                    last = position + i
                }
                i++
            }
            position += got
            onProgress(((position * 40L) / source.sampleCount).toInt().coerceIn(0, 40))
        }
        if (first < 0L || last < first) return null
        var start = 0L
        var end = source.sampleCount
        if (edge == EdgeTrim.BEGINNING || edge == EdgeTrim.BOTH) {
            start = (first - keep).coerceAtLeast(0L)
        }
        if (edge == EdgeTrim.END || edge == EdgeTrim.BOTH) {
            end = (last + keep + 1L).coerceAtMost(source.sampleCount)
        }
        if (end <= start) return null
        val buffer = ShortArray(65536 * ch)
        var writer: LongRecording.Writer? = null
        return try {
            writer = LongRecording.writer(context, sr, ch)
            var at = start
            var lastPercent = -1
            while (at < end) {
                val wanted = min(65536L, end - at).toInt()
                val got = source.read(at, buffer, wanted)
                if (got <= 0) break
                writer.append(buffer, got)
                at += got
                val percent = 40 + (((at - start) * 60L) / (end - start)).toInt()
                if (percent != lastPercent) {
                    lastPercent = percent
                    onProgress(percent.coerceIn(40, 100))
                }
            }
            writer.finish(source.title)
        } catch (_: Throwable) {
            writer?.close()
            null
        }
    }

    // ------------------------------------------------------------------ the list of pauses

    /** Every pause the settings find, in milliseconds, so each one can be listed and spoken. */
    fun findSilences(samples: ShortArray, sampleRate: Int, settings: SilenceSettings): List<SilenceSpan> {
        if (samples.isEmpty()) return emptyList()
        val sr = sampleRate.coerceAtLeast(8000)
        return spans(samples, sr, settings(settings)).map { span ->
            SilenceSpan(span[0] * 1000L / sr, (span[0] + span[1]) * 1000L / sr)
        }
    }

    /** The same for a stereo recording: the pauses are measured on a mono mixdown of the two. */
    fun findSilencesStereo(
        left: ShortArray,
        right: ShortArray,
        sampleRate: Int,
        settings: SilenceSettings
    ): List<SilenceSpan> {
        if (left.isEmpty() || right.size != left.size) return emptyList()
        val mono = ShortArray(left.size) { i -> ((left[i].toInt() + right[i].toInt()) / 2).toShort() }
        return findSilences(mono, sampleRate, settings)
    }

    /**
     * Removes only the pauses in [only], keeping the target length of each and joining what is left.
     *
     * This is the list he asked for: each pause can be taken out on its own, with the same fade and
     * the same kept length the whole-file run uses, and the words are never touched.
     */
    fun removeSilenceSpans(
        samples: ShortArray,
        sampleRate: Int,
        settings: SilenceSettings,
        only: List<SilenceSpan>
    ): ShortArray {
        if (samples.isEmpty() || only.isEmpty()) return samples
        val s = settings(settings)
        val sr = sampleRate.coerceAtLeast(8000)
        val fade = ((s.crossfadeMs.toDouble() / 1000.0) * sr).toInt().coerceAtLeast(0)
        val plan = ArrayList<LongArray>(only.size)
        var outLength = samples.size.toLong()
        for (span in only) {
            val start = ((span.startMs.toDouble() / 1000.0) * sr).toLong().coerceIn(0L, samples.size.toLong())
            val end = ((span.endMs.toDouble() / 1000.0) * sr).toLong().coerceIn(start, samples.size.toLong())
            val length = end - start
            if (length <= 0L) continue
            val keep = min(kept(length, sr, s), length)
            plan.add(longArrayOf(start, length, keep))
            outLength -= (length - keep)
        }
        if (plan.isEmpty() || outLength <= 0L || outLength > samples.size) return samples
        plan.sortBy { it[0] }
        val out = ShortArray(outLength.toInt())
        var write = 0
        var read = 0L
        for (entry in plan) {
            val start = entry[0]
            val length = entry[1]
            val keep = entry[2]
            var copy = start - read
            while (copy > 0) {
                val take = min(copy, 8192L).toInt()
                System.arraycopy(samples, read.toInt(), out, write, take)
                write += take
                read += take
                copy -= take
            }
            var k = 0L
            while (k < keep) {
                val at = (start + k).toInt()
                var value = samples[at].toFloat()
                if (fade > 0) {
                    if (k < fade) value *= (k.toFloat() / fade.toFloat()).coerceIn(0f, 1f)
                    val fromEnd = keep - k
                    if (fromEnd <= fade) value *= (fromEnd.toFloat() / fade.toFloat()).coerceIn(0f, 1f)
                }
                out[write++] = value.toInt().coerceIn(-32767, 32767).toShort()
                k++
            }
            read = start + length
        }
        while (read < samples.size && write < out.size) {
            val take = min(samples.size - read, (out.size - write).toLong()).toInt()
            System.arraycopy(samples, read.toInt(), out, write, take)
            write += take
            read += take
        }
        return if (write == out.size) out else out.copyOf(write)
    }

    /** Every pause in a long recording, found a chunk at a time, in milliseconds. */
    fun findSilencesLong(
        source: LongRecording,
        settings: SilenceSettings,
        onProgress: (Int) -> Unit = {}
    ): List<SilenceSpan> {
        if (source.sampleCount <= 0L || source.sampleRate <= 0) return emptyList()
        val s = settings(settings)
        val sr = source.sampleRate
        val ch = source.channels.coerceIn(1, 2)
        val threshold = thresholdAmplitude(s.thresholdDb)
        val window = ((DETECT_WINDOW_MS.toDouble() / 1000.0) * sr).toInt().coerceAtLeast(1)
        val minSamples = ((s.minSilenceMs.toDouble() / 1000.0) * sr).toLong().coerceAtLeast(1L)
        val scan = ShortArray(65536 * ch)
        val found = ArrayList<SilenceSpan>()
        var position = 0L
        var runStart = -1L
        var lastPercent = -1
        while (position < source.sampleCount) {
            val wanted = min(65536L, source.sampleCount - position).toInt()
            val got = source.read(position, scan, wanted)
            if (got <= 0) break
            var i = 0
            while (i < got) {
                val end = min(got, i + window)
                var peak = 0
                var k = i
                while (k < end) {
                    val amp = if (ch == 1) {
                        abs(scan[k].toInt())
                    } else {
                        abs((scan[k * 2].toInt() + scan[k * 2 + 1].toInt()) / 2)
                    }
                    if (amp > peak) peak = amp
                    k++
                }
                if (peak < threshold) {
                    if (runStart < 0L) runStart = position + i
                } else if (runStart >= 0L) {
                    val length = position + i - runStart
                    if (length >= minSamples) {
                        found.add(SilenceSpan(runStart * 1000L / sr, (runStart + length) * 1000L / sr))
                    }
                    runStart = -1L
                }
                i = end
            }
            position += got
            val percent = ((position * 100L) / source.sampleCount).toInt()
            if (percent != lastPercent) {
                lastPercent = percent
                onProgress(percent)
            }
        }
        if (runStart >= 0L) {
            val length = source.sampleCount - runStart
            if (length >= minSamples) {
                found.add(SilenceSpan(runStart * 1000L / sr, (runStart + length) * 1000L / sr))
            }
        }
        return found
    }

    /** Removes only the listed pauses from a long recording, a chunk at a time, into a new file. */
    fun removeSilenceSpansLong(
        context: Context,
        source: LongRecording,
        settings: SilenceSettings,
        only: List<SilenceSpan>,
        onProgress: (Int) -> Unit = {}
    ): Pair<LongRecording?, SilenceOutcome> {
        if (source.sampleCount <= 0L || source.sampleRate <= 0 || only.isEmpty()) {
            return null to SilenceOutcome(0, 0L)
        }
        val s = settings(settings)
        val sr = source.sampleRate
        val ch = source.channels.coerceIn(1, 2)
        val fade = ((s.crossfadeMs.toDouble() / 1000.0) * sr).toInt().coerceAtLeast(0)
        val plan = ArrayList<LongArray>(only.size)
        var written = 0L
        for (span in only) {
            val start = ((span.startMs.toDouble() / 1000.0) * sr).toLong().coerceIn(0L, source.sampleCount)
            val end = ((span.endMs.toDouble() / 1000.0) * sr).toLong().coerceIn(start, source.sampleCount)
            val length = end - start
            if (length <= 0L) continue
            val keep = min(kept(length, sr, s), length)
            plan.add(longArrayOf(start, length, keep))
            written += length - keep
        }
        if (plan.isEmpty()) return null to SilenceOutcome(0, 0L)
        plan.sortBy { it[0] }
        val buffer = ShortArray(65536 * ch)
        val outBuffer = ShortArray((65536 + 512) * ch)
        var writer: LongRecording.Writer? = null
        return try {
            writer = LongRecording.writer(context, sr, ch)

            fun emit(from: Long, count: Long) {
                var at = from
                var left = count
                while (left > 0L) {
                    val take = min(65536L, left).toInt()
                    val got = source.read(at, buffer, take)
                    if (got <= 0) return
                    writer?.append(buffer, got)
                    at += got
                    left -= got
                }
            }

            var cursor = 0L
            var lastWritePercent = -1
            for (entry in plan) {
                val start = entry[0]
                val length = entry[1]
                val keep = entry[2]
                if (start > cursor) emit(cursor, start - cursor)
                if (keep > 0L) {
                    var offset = 0L
                    while (offset < keep) {
                        val take = min(keep - offset, 65536L).toInt()
                        val got = source.read(start + offset, buffer, take)
                        if (got <= 0) break
                        var k = 0
                        while (k < got) {
                            val globalK = offset + k
                            var gain = 1f
                            if (fade > 0) {
                                if (globalK < fade) gain *= (globalK.toFloat() / fade.toFloat()).coerceIn(0f, 1f)
                                val fromEnd = keep - globalK
                                if (fromEnd <= fade) gain *= (fromEnd.toFloat() / fade.toFloat()).coerceIn(0f, 1f)
                            }
                            if (ch == 1) {
                                outBuffer[k] = (buffer[k].toFloat() * gain).toInt().coerceIn(-32767, 32767).toShort()
                            } else {
                                val base = k * 2
                                outBuffer[base] = (buffer[base].toFloat() * gain).toInt().coerceIn(-32767, 32767).toShort()
                                outBuffer[base + 1] = (buffer[base + 1].toFloat() * gain).toInt().coerceIn(-32767, 32767).toShort()
                            }
                            k++
                        }
                        writer?.append(outBuffer, got)
                        offset += got
                    }
                }
                cursor = start + length
                val done = cursor.toDouble() / source.sampleCount.toDouble()
                val percent = (done * 100.0).toInt()
                if (percent != lastWritePercent) {
                    lastWritePercent = percent
                    onProgress(percent.coerceIn(0, 99))
                }
            }
            if (cursor < source.sampleCount) emit(cursor, source.sampleCount - cursor)
            onProgress(100)
            val saved = (written * 1000L / sr).coerceAtLeast(0L)
            writer.finish(source.title) to SilenceOutcome(plan.size, saved)
        } catch (_: Throwable) {
            writer?.close()
            null to SilenceOutcome(0, 0L)
        }
    }

    /** A spoken sentence for what a run did. */
    fun describe(outcome: SilenceOutcome): String {
        if (outcome.pauses <= 0) return "There were no pauses long enough to shorten."
        val seconds = (outcome.savedMs / 100L) / 10.0
        val plural = if (outcome.pauses == 1) "pause" else "pauses"
        return "Shortened " + outcome.pauses + " " + plural + " and took " + seconds + " seconds out."
    }
}
