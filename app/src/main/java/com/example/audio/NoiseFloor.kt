package com.example.audio

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The noise floor of a recording, and a real stretch of that noise to learn a profile from.
 *
 * The one-press chain used to learn its noise profile from the first thirty seconds of the file,
 * which on a take that starts with speech is the speech itself, so the cleaner either did nothing
 * or worked against the voice. It also measured "how clean did this get" from nowhere, so the spoken
 * summary could only say "done".
 *
 * Everything here works in ten millisecond windows, one peak level per window, kept as a histogram
 * of one decibel bins. That costs the same memory for a ten second clip and a three hour lecture,
 * and it gives two numbers that can be spoken: the level of the quiet tenth of the recording, which
 * is its noise floor, and the level of its loudest window. A stretch of the recording that stays at
 * or below the noise floor for long enough is handed back as the profile, so the cleaner learns the
 * room rather than the speaker.
 */
object NoiseFloor {

    /** The window the level is read in: ten milliseconds, the same window the silence scan uses. */
    const val WINDOW_MS = 10

    /** How much noise is wanted for a profile: long enough to learn a spectrum from. */
    const val PROFILE_MS = 600L

    /** A stretch shorter than this is not trusted as room tone. */
    const val MIN_GAP_MS = 400L

    /** The quietest level counted, in dBFS. Anything under this is digital silence. */
    const val FLOOR_DB = -96f

    /**
     * A histogram of window levels, one decibel per bin.
     *
     * Fed a chunk at a time, so a long recording is measured without holding it.
     */
    class Levels {
        private val bins = IntArray(97)
        private var windows = 0L
        private var loudest = FLOOR_DB

        /** Adds one window at [peak] amplitude. */
        fun add(peak: Int) {
            val db = amplitudeDb(peak)
            val bin = db.roundToInt().coerceIn(-96, 0) + 96
            bins[bin]++
            windows++
            if (db > loudest) loudest = db
        }

        /** Adds a whole stretch, a window at a time. */
        fun addAll(samples: ShortArray, count: Int, sampleRate: Int) {
            val window = windowSamples(sampleRate)
            var i = 0
            while (i < count) {
                val end = min(count, i + window)
                var peak = 0
                var k = i
                while (k < end) {
                    val a = abs(samples[k].toInt())
                    if (a > peak) peak = a
                    k++
                }
                add(peak)
                i = end
            }
        }

        /** True when nothing has been fed yet. */
        fun isEmpty(): Boolean = windows <= 0L

        /**
         * The level of the quiet tenth of the recording, in dBFS: the noise floor.
         *
         * A tenth rather than the quietest window, so one silent window in a take that is otherwise
         * noisy does not read as a noise floor of minus ninety six.
         */
        fun quietDb(): Float {
            if (windows <= 0L) return FLOOR_DB
            val target = (windows / 10L).coerceAtLeast(1L)
            var seen = 0L
            for (i in bins.indices) {
                seen += bins[i]
                if (seen >= target) return (i - 96).toFloat()
            }
            return FLOOR_DB
        }

        /** The level of the loudest window, in dBFS. */
        fun loudDb(): Float = if (windows <= 0L) FLOOR_DB else loudest

        /** The loudest-to-quietest distance of the recording, in decibels. */
        fun spanDb(): Float = if (windows <= 0L) 0f else (loudest - quietDb()).coerceAtLeast(0f)

        /** How much of the recording sits at or below [db]. */
        fun shareAtOrBelow(db: Float): Float {
            if (windows <= 0L) return 0f
            val top = db.roundToInt().coerceIn(-96, 0) + 96
            var count = 0L
            for (i in 0..top) count += bins[i]
            return count.toFloat() / windows.toFloat()
        }
    }

    /** The peak of one window as dBFS. */
    fun amplitudeDb(peak: Int): Float {
        if (peak <= 0) return FLOOR_DB
        return (20.0 * log10(peak / 32767.0)).toFloat().coerceIn(FLOOR_DB, 0f)
    }

    /** How many samples one window is, never fewer than one. */
    fun windowSamples(sampleRate: Int): Int =
        ((WINDOW_MS.toDouble() / 1000.0) * sampleRate.coerceAtLeast(8000)).toInt().coerceAtLeast(1)

    /**
     * The longest stretch of the recording that stays at or below [thresholdDb], handed back as a
     * profile of about [wantMs] taken from the middle of it.
     *
     * Null when no stretch is at least [MIN_GAP_MS] long, so the caller can say plainly that the
     * recording has no quiet part to learn from instead of quietly learning the voice.
     */
    fun profileStretch(
        samples: ShortArray,
        sampleRate: Int,
        thresholdDb: Float,
        wantMs: Long = PROFILE_MS
    ): ShortArray? {
        if (samples.isEmpty()) return null
        val sr = sampleRate.coerceAtLeast(8000)
        val window = windowSamples(sr)
        val limit = thresholdAmplitude(thresholdDb)
        var bestStart = -1L
        var bestLength = 0L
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
            if (peak <= limit) {
                if (runStart < 0L) runStart = i.toLong()
                val length = end - runStart
                if (length > bestLength) {
                    bestLength = length
                    bestStart = runStart
                }
            } else {
                runStart = -1L
            }
            i = end
        }
        val minSamples = ((MIN_GAP_MS.toDouble() / 1000.0) * sr).toLong().coerceAtLeast(1L)
        if (bestStart < 0L || bestLength < minSamples) return null
        val want = ((wantMs.toDouble() / 1000.0) * sr).toLong().coerceAtLeast(1L)
        val take = min(want, bestLength)
        val start = bestStart + (bestLength - take) / 2L
        val from = start.toInt().coerceIn(0, samples.size - 1)
        val to = (start + take).toInt().coerceIn(from + 1, samples.size)
        return samples.copyOfRange(from, to)
    }

    /** The amplitude that counts as silence at [thresholdDb]. */
    fun thresholdAmplitude(thresholdDb: Float): Int =
        (32767.0 * Math.pow(10.0, thresholdDb.toDouble() / 20.0)).toInt().coerceIn(1, 32767)

    /**
     * The silence threshold to use on a recording whose noise floor is [noiseFloorDb]: two
     * decibels above the floor, so the room tone counts as silence and the voice never does.
     */
    fun trimThresholdDb(noiseFloorDb: Float): Float =
        (noiseFloorDb + 2f).coerceIn(-60f, -18f)

    /**
     * The threshold a denoise profile is found at: four decibels above the noise floor, so a
     * stretch has to be genuinely quiet to be used, but a take that never goes fully silent still
     * offers its quietest part.
     */
    fun profileThresholdDb(noiseFloorDb: Float): Float =
        (noiseFloorDb + 4f).coerceIn(-60f, -18f)

    /** Plain words for the noise floor and the span of a recording. */
    fun describe(levels: Levels): String =
        "The quietest tenth of the recording sits at " + rounded(levels.quietDb()) +
            " decibels and the loudest moment at " + rounded(levels.loudDb()) + " decibels."

    /** How much the noise floor came down, in plain words. */
    fun dropWords(beforeDb: Float, afterDb: Float): String {
        val drop = (beforeDb - afterDb).coerceAtLeast(0f)
        if (drop < 1f) return "the noise floor did not come down"
        return "the noise floor came down " + rounded(drop) + " decibels"
    }

    /** A level in plain words: "minus 29" or "minus 45", so it can be spoken in a sentence. */
    fun words(db: Float): String {
        val r = db.roundToInt()
        return if (r < 0) "minus " + (-r) else "$r"
    }

    private fun rounded(value: Float): String {
        val r = value.roundToInt()
        return if (r > 0) "plus $r" else "$r"
    }

    /** The quietest and loudest windows of a whole recording, in one call. */
    fun measure(samples: ShortArray, sampleRate: Int): Levels {
        val levels = Levels()
        levels.addAll(samples, samples.size, sampleRate)
        return levels
    }

    /** Keeps the larger of two levels, so a stereo pair is measured as the louder channel. */
    fun maxPeak(a: Int, b: Int): Int = max(a, b)
}
