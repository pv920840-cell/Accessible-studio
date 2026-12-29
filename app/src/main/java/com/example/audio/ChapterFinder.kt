package com.example.audio

import kotlin.math.abs

/**
 * One chapter in a recording: where it starts and how long it lasts, both in milliseconds.
 */
data class Chapter(
    val number: Int,
    val startMs: Long,
    val lengthMs: Long
)

/**
 * Makes chapters out of the pauses in a recording.
 *
 * A chapter starts where speaking begins again after a pause longer than the one asked for. The
 * pauses are found with the same threshold and the same minimum length that Remove Silence uses,
 * so the two tools agree about what counts as silence. Nothing here changes the audio: this only
 * reads it, so it is safe to run on a recording that is not to be cut.
 */
object ChapterFinder {

    /** The most chapters one scan hands back, so the list stays usable by ear. */
    const val MAX_CHAPTERS = 120

    /** The silent stretches of an array already in memory, as start and length in samples. */
    private fun spansOfArray(
        samples: ShortArray,
        sampleRate: Int,
        thresholdDb: Float,
        minPauseMs: Long
    ): List<LongArray> {
        val threshold = SilenceRemover.thresholdAmplitude(thresholdDb)
        val sr = sampleRate.coerceAtLeast(8000)
        val minSamples = ((minPauseMs.toDouble() / 1000.0) * sr).toLong().coerceAtLeast(1L)
        val found = ArrayList<LongArray>()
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

    /** Chapters for a recording that is already in memory. */
    fun find(
        samples: ShortArray,
        sampleRate: Int,
        thresholdDb: Float,
        minPauseMs: Long,
        minChapterMs: Long,
        onProgress: (Int) -> Unit = {}
    ): List<Chapter> {
        val sr = sampleRate.coerceAtLeast(8000)
        if (samples.isEmpty()) {
            onProgress(100)
            return emptyList()
        }
        val found = spansOfArray(samples, sr, thresholdDb, minPauseMs)
        onProgress(100)
        return fromSpans(found, sr, samples.size.toLong(), minChapterMs)
    }

    /**
     * Chapters for a long recording, read a chunk at a time, so a two or three hour class is never
     * held in memory to find its pauses.
     */
    fun findIn(
        recording: LongRecording,
        thresholdDb: Float,
        minPauseMs: Long,
        minChapterMs: Long,
        onProgress: (Int) -> Unit = {}
    ): List<Chapter> {
        val total = recording.sampleCount
        val sr = recording.sampleRate.coerceAtLeast(8000)
        if (total <= 0L) {
            onProgress(100)
            return emptyList()
        }
        val ch = recording.channels.coerceIn(1, 2)
        val threshold = SilenceRemover.thresholdAmplitude(thresholdDb)
        val minSamples = ((minPauseMs.toDouble() / 1000.0) * sr).toLong().coerceAtLeast(1L)
        val scan = ShortArray(65536 * ch)
        val found = ArrayList<LongArray>()
        var position = 0L
        var runStart = -1L
        var lastPercent = -1
        while (position < total) {
            val wanted = if (total - position > 65536L) 65536 else (total - position).toInt()
            val got = recording.read(position, scan, wanted)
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
                    if (length >= minSamples) found.add(longArrayOf(runStart, length))
                    runStart = -1L
                }
                i++
            }
            position += got
            val percent = ((position * 100L) / total).toInt()
            if (percent != lastPercent) {
                lastPercent = percent
                onProgress(percent.coerceIn(0, 100))
            }
        }
        if (runStart >= 0L) {
            val length = total - runStart
            if (length >= minSamples) found.add(longArrayOf(runStart, length))
        }
        onProgress(100)
        return fromSpans(found, sr, total, minChapterMs)
    }

    /**
     * Turns the pauses into chapters. A chapter starts where the words come back after a pause, the
     * first chapter always starts at the beginning, and the last one runs to the end of the file.
     * No chapter is shorter than [minChapterMs], and no more than [MAX_CHAPTERS] come back: when
     * there are more pauses than that, the longest ones are the ones kept.
     */
    fun fromSpans(
        spans: List<LongArray>,
        sampleRate: Int,
        totalFrames: Long,
        minChapterMs: Long
    ): List<Chapter> {
        val sr = sampleRate.coerceAtLeast(8000)
        if (totalFrames <= 0L) return emptyList()
        val totalMs = framesToMs(totalFrames, sr)
        val shortest = minChapterMs.coerceIn(1000L, 600000L)
        val candidates = ArrayList<LongArray>()
        for (span in spans) {
            val resumeFrame = span[0] + span[1]
            if (resumeFrame <= 0L || resumeFrame >= totalFrames) continue
            candidates.add(longArrayOf(framesToMs(resumeFrame, sr), framesToMs(span[1], sr)))
        }
        if (candidates.isEmpty()) return emptyList()
        // The longest pauses are the strongest breaks, so they win when there are too many.
        candidates.sortByDescending { it[1] }
        val chosen = ArrayList<Long>()
        for (candidate in candidates) {
            val at = candidate[0]
            if (at < shortest) continue
            if (totalMs - at < shortest) continue
            var tooClose = false
            for (kept in chosen) {
                if (abs(kept - at) < shortest) {
                    tooClose = true
                    break
                }
            }
            if (tooClose) continue
            chosen.add(at)
            if (chosen.size >= MAX_CHAPTERS - 1) break
        }
        chosen.sort()
        val starts = ArrayList<Long>(chosen.size + 1)
        starts.add(0L)
        starts.addAll(chosen)
        val chapters = ArrayList<Chapter>(starts.size)
        for (index in starts.indices) {
            val start = starts[index]
            val end = if (index + 1 < starts.size) starts[index + 1] else totalMs
            val length = (end - start).coerceAtLeast(0L)
            chapters.add(Chapter(index + 1, start, length))
        }
        return chapters
    }

    private fun framesToMs(frames: Long, sampleRate: Int): Long =
        ((frames.toDouble() * 1000.0) / sampleRate.coerceAtLeast(8000).toDouble()).toLong().coerceAtLeast(0L)

    /** One spoken sentence for what a scan found. */
    fun sentence(chapters: List<Chapter>): String {
        if (chapters.isEmpty()) {
            return "No pause long enough to start a chapter was found. Lower How Long a Pause Must Be and try again."
        }
        val last = chapters[chapters.size - 1]
        val total = last.startMs + last.lengthMs
        val plural = if (chapters.size == 1) "chapter" else "chapters"
        return "Found " + chapters.size + " " + plural + " in " + spokenLength(total) + "."
    }

    /** A length in words, the way it is spoken: "1 hour 4 minutes", "12 minutes 30 seconds". */
    fun spokenLength(millis: Long): String {
        val totalSeconds = (millis / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        val parts = ArrayList<String>()
        if (hours > 0L) parts.add(hours.toString() + (if (hours == 1L) " hour" else " hours"))
        if (minutes > 0L) parts.add(minutes.toString() + (if (minutes == 1L) " minute" else " minutes"))
        if (seconds > 0L || parts.isEmpty()) {
            parts.add(seconds.toString() + (if (seconds == 1L) " second" else " seconds"))
        }
        return parts.joinToString(" ")
    }
}
