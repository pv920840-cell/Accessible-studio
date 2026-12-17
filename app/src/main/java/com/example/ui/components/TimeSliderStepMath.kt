package com.example.ui.components

import kotlin.math.roundToLong

/**
 * The arithmetic behind a time slider that moves in whole steps.
 *
 * The slider reports a real step size to the accessibility layer, so one swipe moves exactly the
 * step the user chose instead of a fraction of the file, and every position it lands on is a whole
 * number of steps from the start of the range.
 */
object TimeSliderStepMath {

    /** How many steps of [stepMs] fit across [spanMs]. Zero when there is nothing to divide. */
    fun stepCount(spanMs: Long, stepMs: Long): Int {
        if (spanMs <= 0L || stepMs <= 0L) return 0
        return (spanMs / stepMs).toInt().coerceAtLeast(1)
    }

    /** The nearest whole step to [valueMs], counting steps from [startMs], kept inside the range. */
    fun snapToGrid(valueMs: Float, startMs: Float, endMs: Float, stepMs: Long): Float {
        if (stepMs <= 0L || endMs <= startMs) return valueMs.coerceIn(startMs, endMs)
        val step = stepMs.toFloat()
        val steps = ((valueMs - startMs) / step).roundToLong()
        return (startMs + steps * step).coerceIn(startMs, endMs)
    }

    /** One step of [stepMs] in [direction] (+1 or -1) from [valueMs], snapped and clamped. */
    fun moveBy(valueMs: Float, startMs: Float, endMs: Float, stepMs: Long, direction: Int): Float {
        if (stepMs <= 0L) return valueMs.coerceIn(startMs, endMs)
        val from = snapToGrid(valueMs, startMs, endMs, stepMs)
        val target = from + direction * stepMs.toFloat()
        return snapToGrid(target, startMs, endMs, stepMs).coerceIn(startMs, endMs)
    }
}
