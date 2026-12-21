package com.example.accessibility

import android.content.Context
import android.view.View

/**
 * One place for the three things a long operation has to say, and nothing more: that it started
 * and what it is doing, how far along it is when that is real, and that it finished or failed.
 *
 * Progress is spoken in steps of twenty five percent, never once per frame, so a long export or a
 * repair cannot bury him in numbers. Callers pass the last step back in, so nothing repeats.
 */
object LongOperationSpeech {

    private const val STEP_PERCENT = 25

    /** Said once, when the work begins. */
    fun started(view: View?, context: Context?, what: String) {
        AccessibilityHelper.announceAction(view, context, what + " started.")
    }

    /**
     * Says the next quarter when the work crosses it. Returns the step already spoken, so the
     * caller can carry it forward and hear each step only once.
     */
    fun progress(view: View?, context: Context?, what: String, fraction: Float, lastStep: Int): Int {
        val percent = (fraction.coerceIn(0f, 1f) * 100f).toInt()
        val step = percent / STEP_PERCENT * STEP_PERCENT
        if (step > lastStep && step < 100) {
            AccessibilityHelper.announceAction(view, context, what + ", " + step + " percent.")
            return step
        }
        return lastStep
    }

    /** Said once, at the end, with whatever the caller wants him to know about the result. */
    fun finished(view: View?, context: Context?, what: String, detail: String = "") {
        val tail = if (detail.isBlank()) "" else " " + detail
        AccessibilityHelper.announceAction(view, context, what + " finished." + tail)
    }

    /** Said once, at the end, when the work did not finish. */
    fun failed(view: View?, context: Context?, what: String, reason: String) {
        val tail = if (reason.isBlank()) "" else " " + reason
        AccessibilityHelper.announceAction(view, context, what + " failed." + tail)
    }
}
