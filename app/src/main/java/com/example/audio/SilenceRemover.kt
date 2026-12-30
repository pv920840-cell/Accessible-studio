package com.example.audio

import android.content.Context
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * What Remove Silence is set to.
 *
 * [thresholdDb] is how quiet a stretch has to be to count as silence. [minSilenceMs] is how long it
 * has to last before anything happens to it. [reducePercent] is how much of it is kept, so 10 leaves
 * a tenth of the pause instead of deleting it outright. [maxSilenceMs] caps the kept amount so a long
 * dead stretch never comes back long. [crossfadeMs] smooths the join at each end. [keepEdgeMs] is how
 * much silence to leave at the very start and the very end.
 */
data class SilenceSettings(
    val thresholdDb: Float = -40f,
    val minSilenceMs: Long = 450L,
    val reducePercent: Int = 10,
    val maxSilenceMs: Long = 300L,
    val crossfadeMs: Long = 20L,
    val keepEdgeMs: Long = 80L,
    /** How much of the recording's own room tone to leave at every join. Zero keeps the old behaviour. */
    val roomToneMs: Long = 0L
)

/** What one run did, in numbers that can be spoken. */
data class SilenceOutcome(val pauses: Int, val savedMs: Long)

/**
 * Takes the dead air out of a recording and joins what is left.
 *
 * Every silent stretch longer than the minimum is shortened to the share it is set to keep, never
 * more than the maximum, with a short fade at each end so the join cannot click. The words are never
 * touched: only samples below the threshold are removed. It runs on a whole array for a short
 * recording and a chunk at a time for a long one, so a three hour lecture behaves like a ten second
 * clip and the phone is never asked to hold the whole file.
 */
object SilenceRemover {

    fun thresholdAmplitude(thresholdDb: Float): Int =
        (32767.0 * 10.0.pow(thresholdDb.toDouble() / 20.0)).toInt().coerceIn(20, 16000)

    private fun settings(s: SilenceSettings): SilenceSettings = s.copy(
        thresholdDb = s.thresholdDb.coerceIn(-80f, -10f),
        minSilenceMs = s.minSilenceMs.coerceIn(50L, 5000L),
        reducePercent = s.reducePercent.coerceIn(0, 100),
        maxSilenceMs = s.maxSilenceMs.coerceIn(0L, 5000L),
        crossfadeMs = s.crossfadeMs.coerceIn(0L, 250L),
        keepEdgeMs = s.keepEdgeMs.coerceIn(0L, 2000L),
        roomToneMs = s.roomToneMs.coerceIn(0L, 1200L)
    )

    /** The silent stretches, as start and length in samples, for a whole array. */
    private fun spans(samples: ShortArray, sampleRate: Int, s: SilenceSettings): List<LongArray> {
        val threshold = thresholdAmplitude(s.thresholdDb)
        val minSamples = ((s.minSilenceMs.toDouble() / 1000.0) * sampleRate).toLong().coerceAtLeast(1L)
        val found = mutableListOf<LongArray>()
        var i = 0
        while (i < samples.size) {
            if (abs(samples[i].toInt()) < threshold) {
                val start = i
                while (i < samples.size && abs(samples[i].toInt()) < threshold) i++
                val length = (i - start).toLong()
                if (length >= minSamples) found.add(longArrayOf(start.toLong(), length))
            } else {
                i++
            }
        }
        return found
    }

    /**
     * How many samples of a silent stretch are kept.
     *
     * With room tone turned on, a short piece of the quiet is always kept, and it is the recording's
     * own quiet rather than added silence, so a join never lands on a hard cut into dead air.
     */
    private fun kept(lengthSamples: Long, sampleRate: Int, s: SilenceSettings): Long {
        val share = (lengthSamples.toDouble() * s.reducePercent / 100.0).roundToInt().toLong()
        val cap = ((s.maxSilenceMs.toDouble() / 1000.0) * sampleRate).roundToInt().toLong()
        var result = share.coerceAtMost(if (cap <= 0L) 0L else cap).coerceAtMost(lengthSamples).coerceAtLeast(0L)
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
        StudioAudioProcessor.trimLeadingTrailingSilence(samples, thresholdDb, keepMs, sampleRate)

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
        val start = (first.toLong() - keep).coerceAtLeast(0L).toInt()
        val end = (last.toLong() + keep + 1L).coerceAtMost(left.size.toLong()).toInt()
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
                val amp = if (ch == 1) {
                    abs(scan[i].toInt())
                } else {
                    abs((scan[i * 2].toInt() + scan[i * 2 + 1].toInt()) / 2)
                }
                if (amp < threshold) {
                    if (runStart < 0L) runStart = position + i
                } else if (runStart >= 0L) {
                    val length = position + i - runStart
                    if (length >= minSamples) plan.add(longArrayOf(runStart, length, 0L))
                    runStart = -1L
                }
                i++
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
        val start = (first - keep).coerceAtLeast(0L)
        val end = (last + keep + 1L).coerceAtMost(source.sampleCount)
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

    /** A spoken sentence for what a run did. */
    fun describe(outcome: SilenceOutcome): String {
        if (outcome.pauses <= 0) return "There were no pauses long enough to shorten."
        val seconds = (outcome.savedMs / 100L) / 10.0
        val plural = if (outcome.pauses == 1) "pause" else "pauses"
        return "Shortened " + outcome.pauses + " " + plural + " and took " + seconds + " seconds out."
    }
}
