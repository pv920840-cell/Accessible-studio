package com.example.audio

import kotlin.math.roundToInt

/**
 * The peak of a finished recording, set where the tutorial sets it.
 *
 * Make It Broadcast Ready lifts the level so the loudest peak sits at minus 0.3 dBFS before the
 * chain runs, and the chain holds that ceiling at the end. The lift stops at twenty decibels: a take
 * close to silence would otherwise have its noise floor hauled up before the cleaner ever hears it,
 * and the cleaner has to hear the noise to take it out.
 */
object PeakNormalize {

    /** Minus 0.3 dBFS as a fraction of full scale. */
    const val TARGET_RATIO = 0.966051

    /** The most the level is lifted, as a gain: twenty decibels. */
    const val MAX_LIFT = 10.0

    /** The gain that puts [peak] at minus 0.3 dBFS, lifting no more than twenty decibels. */
    fun gainFor(peak: Int): Double {
        if (peak <= 0) return 1.0
        val wanted = (TARGET_RATIO * 32767.0) / peak.toDouble()
        return wanted.coerceIn(0.05, MAX_LIFT)
    }

    /** The whole recording at [gain], rounded and held inside full scale. */
    fun apply(pcm: ShortArray, gain: Double): ShortArray {
        if (gain == 1.0) return pcm
        val out = ShortArray(pcm.size)
        for (i in pcm.indices) {
            out[i] = (pcm[i] * gain).roundToInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    /** What was done to the peaks, in the words the summary speaks. */
    fun words(peak: Int, gain: Double): String = when {
        peak <= 0 -> "peaks left as they were"
        gain >= MAX_LIFT -> "peaks lifted by twenty decibels, the most it lifts"
        gain > 1.0 -> "peaks lifted to minus 0.3 dBFS"
        gain < 1.0 -> "peaks brought down to minus 0.3 dBFS"
        else -> "peaks already at minus 0.3 dBFS"
    }
}
