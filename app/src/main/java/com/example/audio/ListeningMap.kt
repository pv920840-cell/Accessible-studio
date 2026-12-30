package com.example.audio

import kotlin.math.abs

/** One stretch of quiet in a recording, counted in samples. */
data class QuietSpan(val startSample: Long, val endSample: Long) {
    val lengthSamples: Long get() = (endSample - startSample).coerceAtLeast(0L)
}

/**
 * The quiet places in one recording, worked out once, so listening can skip a dead stretch, jump
 * back to the pause before the words, and replay a few seconds without cutting anything out of the
 * file. Nothing here changes the sound; every answer is a place to move the playhead to.
 */
class ListeningMap(
    val sampleRate: Int,
    val totalSamples: Long,
    val spans: List<QuietSpan>
) {
    private val safeRate = sampleRate.coerceAtLeast(8000)

    fun msOf(sample: Long): Long = (sample.coerceAtLeast(0L) * 1000L) / safeRate

    fun samplesOf(millis: Long): Long = (millis.coerceAtLeast(0L) * safeRate) / 1000L

    /** The quiet stretch the playhead is inside, if it is inside one. */
    fun spanAt(sample: Long): QuietSpan? {
        if (spans.isEmpty()) return null
        var low = 0
        var high = spans.size - 1
        while (low <= high) {
            val mid = (low + high) / 2
            val span = spans[mid]
            when {
                sample < span.startSample -> high = mid - 1
                sample >= span.endSample -> low = mid + 1
                else -> return span
            }
        }
        return null
    }

    /** Where the quiet stretch ends, when the playhead is sitting in one. */
    fun endOfQuietAt(sample: Long): Long? = spanAt(sample)?.endSample

    /** The end of the first quiet stretch that starts at or after this sample. */
    fun nextQuietEnd(sample: Long): Long? = spans.firstOrNull { it.endSample > sample }?.endSample

    /** The start of the first quiet stretch that begins after this sample. */
    fun nextQuietStart(sample: Long): Long? = spans.firstOrNull { it.startSample > sample }?.startSample

    /** The start of the last quiet stretch that begins before this sample: the pause behind the words. */
    fun previousQuietStart(sample: Long): Long? {
        var found: Long? = null
        for (span in spans) {
            if (span.startSample < sample) found = span.startSample else break
        }
        return found
    }

    /** How much quiet the whole recording holds, for a spoken summary. */
    fun quietTotalMs(): Long = spans.sumOf { msOf(it.lengthSamples) }
}

/**
 * Builds a [ListeningMap] a block at a time, so a two hour recording can be mapped without holding
 * all of it in memory. A stretch only counts as quiet when every sample in it stays under the
 * threshold, which is what keeps the map from calling the gaps between words a pause.
 */
class ListeningMapBuilder(
    sampleRate: Int,
    thresholdDb: Float = -40f,
    minQuietMs: Long = 400L
) {
    private val rate = sampleRate.coerceAtLeast(8000)
    private val threshold: Int
    private val windowSamples = (rate / 50).coerceAtLeast(64)
    private val minQuietSamples = (rate.toLong() * minQuietMs.coerceAtLeast(1L)) / 1000L

    private var position = 0L
    private var windowMax = 0
    private var windowCount = 0
    private var quietStart = -1L
    private val found = mutableListOf<QuietSpan>()

    init {
        val amplitude = Math.pow(10.0, (thresholdDb.coerceIn(-80f, 0f) / 20.0)).times(32767.0)
        threshold = amplitude.toInt().coerceIn(1, 32767)
    }

    fun addBlock(samples: ShortArray, count: Int = samples.size) {
        val limit = count.coerceIn(0, samples.size)
        for (index in 0 until limit) {
            val value = abs(samples[index].toInt())
            if (value > windowMax) windowMax = value
            windowCount += 1
            position += 1L
            if (windowCount >= windowSamples) {
                closeWindow()
            }
        }
    }

    private fun closeWindow() {
        val quiet = windowMax <= threshold
        if (quiet) {
            if (quietStart < 0L) quietStart = position - windowCount
        } else if (quietStart >= 0L) {
            val end = position - windowCount
            if (end - quietStart >= minQuietSamples) {
                found.add(QuietSpan(quietStart, end))
            }
            quietStart = -1L
        }
        windowMax = 0
        windowCount = 0
    }

    fun build(): ListeningMap {
        if (windowCount > 0) closeWindow()
        if (quietStart >= 0L) {
            if (position - quietStart >= minQuietSamples) {
                found.add(QuietSpan(quietStart, position))
            }
            quietStart = -1L
        }
        return ListeningMap(rate, position, found.toList())
    }

    companion object {
        /** Maps a recording that is already in memory. */
        fun of(samples: ShortArray, sampleRate: Int, thresholdDb: Float = -40f, minQuietMs: Long = 400L): ListeningMap {
            val builder = ListeningMapBuilder(sampleRate, thresholdDb, minQuietMs)
            builder.addBlock(samples, samples.size)
            return builder.build()
        }
    }
}
