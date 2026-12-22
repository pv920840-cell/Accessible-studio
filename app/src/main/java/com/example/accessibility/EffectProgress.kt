package com.example.accessibility

import java.util.concurrent.atomic.AtomicInteger

/**
 * How far along the effect that is running has got, in whole percent.
 *
 * An effect that can measure itself reports here as it works. The workspace reads this while the
 * work runs and speaks the quarters, so the effect itself never announces a number and nothing is
 * said twice. The value is -1 when the running effect cannot measure itself, and then the elapsed
 * time is spoken instead, so a percentage is never invented.
 */
object EffectProgress {

    private val percent = AtomicInteger(-1)

    /** Called before a new piece of work starts, so nothing carries over from the last one. */
    fun reset() {
        percent.set(-1)
    }

    /** Called by an effect as it works. */
    fun report(value: Int) {
        percent.set(value.coerceIn(0, 100))
    }

    /** Called by an effect that knows only a fraction of the way through. */
    fun report(fraction: Float) {
        report((fraction.coerceIn(0f, 1f) * 100f).toInt())
    }

    /** -1 when the running effect has not reported anything. */
    fun current(): Int = percent.get()

    /** Called when the work is over, so a stale number cannot be read by the next one. */
    fun clear() {
        percent.set(-1)
    }
}
