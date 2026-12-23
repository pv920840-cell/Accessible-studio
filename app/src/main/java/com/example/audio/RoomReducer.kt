package com.example.audio

import android.content.Context
import kotlin.math.abs
import kotlin.math.pow

/**
 * Takes some of the room off a recording.
 *
 * A room is what you hear after the words stop: the tail that keeps going when the speaker has
 * paused. This follows the sound closely and also follows it slowly. While someone is speaking the
 * two move together and nothing is touched. In the tail after a word the close follower drops away
 * from the slow one, and the gap between them is used to pull the tail down. That leaves the words
 * alone and shortens the room behind them.
 *
 * It works a chunk at a time, so it is the same on a minute and on an hour, and it needs no model.
 */
object RoomReducer {

    /** One pass over a chunk, carrying its state so the joins do not click. */
    class State(sampleRate: Int, amount: Float) {
        private val rate = sampleRate.coerceIn(8000, 96000).toFloat()
        private val strength = amount.coerceIn(0f, 1f)
        private val fastAttack = coefficient(3.0)
        private val fastRelease = coefficient(60.0)
        private val slowAttack = coefficient(200.0)
        private val slowRelease = coefficient(800.0)
        private var fast = 0f
        private var slow = 0f

        private fun coefficient(milliseconds: Double): Float {
            val samples = (rate * milliseconds / 1000.0).coerceAtLeast(1.0)
            return (1.0 - kotlin.math.exp(-1.0 / samples)).toFloat()
        }

        /** Pulls the tail down across the first [count] samples of [chunk]. */
        fun process(chunk: ShortArray, count: Int = chunk.size) {
            if (strength <= 0f) return
            for (i in 0 until count) {
                val level = abs(chunk[i].toFloat())
                fast += if (level > fast) (level - fast) * fastAttack else (level - fast) * fastRelease
                slow += if (level > slow) (level - slow) * slowAttack else (level - slow) * slowRelease
                if (slow < 1f) continue
                val ratio = (fast / slow).coerceIn(0f, 1f)
                if (ratio >= FLOOR) continue
                // Below the floor we are in a tail. The deeper below, the more comes off.
                val depth = 1.0 - (ratio / FLOOR)
                val reduction = 1.0 - strength * depth.toFloat() * MAX_REDUCTION
                chunk[i] = (chunk[i] * reduction).toInt().coerceIn(-32767, 32767).toShort()
            }
        }
    }

    /** How far below the slow level the close level has to fall before anything is touched. */
    private const val FLOOR = 0.45f

    /** The most the tail can be pulled down at full strength. */
    private const val MAX_REDUCTION = 0.85f

    /** Reduces the room across a whole array, the way the short recording tools work. */
    fun reduce(samples: ShortArray, sampleRate: Int, amount: Float = 0.6f): ShortArray {
        if (samples.isEmpty() || amount <= 0f) return samples
        val state = State(sampleRate, amount)
        state.process(samples, samples.size)
        return samples
    }

    /** A state for a chunk-at-a-time pass over a long recording. */
    fun state(sampleRate: Int, amount: Float = 0.6f): State = State(sampleRate, amount)

    /** The attenuation at [amount], for a spoken preview of what will change. */
    fun describe(amount: Float): String {
        val percent = (amount.coerceIn(0f, 1f) * 100f).toInt()
        return "the room pulled down by " + percent + " percent"
    }

    /**
     * Reduces the room across a whole long recording, a chunk at a time, into a new work file.
     * The state is carried across the chunks so the joins are seamless.
     */
    fun reduce(
        context: Context,
        source: LongRecording,
        amount: Float = 0.6f,
        onProgress: (Int) -> Unit = {}
    ): LongRecording? {
        if (source.sampleCount <= 0L) return null
        val buffer = ShortArray(65536)
        var writer: LongRecording.Writer? = null
        return try {
            writer = LongRecording.writer(context, source.sampleRate)
            val state = State(source.sampleRate, amount)
            var position = 0L
            var lastPercent = -1
            while (position < source.sampleCount) {
                val wanted = minOf(65536L, source.sampleCount - position).toInt()
                val got = source.read(position, buffer, wanted)
                if (got <= 0) break
                state.process(buffer, got)
                writer.append(buffer, got)
                position += got
                val percent = ((position * 100L) / source.sampleCount).toInt()
                if (percent != lastPercent) {
                    lastPercent = percent
                    onProgress(percent)
                }
            }
            writer.finish(source.title)
        } catch (_: Throwable) {
            writer?.close()
            null
        }
    }
}
