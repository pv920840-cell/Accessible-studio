package com.example.accessibility

import android.content.Context
import android.view.View
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Keeps him told while a long piece of work runs.
 *
 * The work says that it started, then every quarter when the effect reports real progress, or every
 * ten seconds of elapsed time when the effect cannot report at all. It never invents a percentage.
 * The ticker stops the moment the work returns or throws, so nothing speaks after the finished line
 * and nothing is left running behind it.
 */
object EffectSpeech {

    private const val TICK_MS = 500L
    private const val ELAPSED_STEP_SECONDS = 10

    suspend fun <T> track(
        view: View?,
        context: Context?,
        what: String,
        onTick: ((percent: Int, seconds: Int) -> Unit)? = null,
        work: suspend () -> T
    ): T = coroutineScope {
        LongOperationSpeech.started(view, context, what)
        val startedAt = System.currentTimeMillis()
        val ticker = launch {
            var lastStep = 0
            var lastSeconds = 0
            while (isActive) {
                delay(TICK_MS)
                val reported = EffectProgress.current()
                val seconds = ((System.currentTimeMillis() - startedAt) / 1000L).toInt()
                onTick?.invoke(reported, seconds)
                if (reported >= 0) {
                    lastStep = LongOperationSpeech.progress(view, context, what, reported / 100f, lastStep)
                } else {
                    if (seconds >= ELAPSED_STEP_SECONDS &&
                        seconds / ELAPSED_STEP_SECONDS > lastSeconds / ELAPSED_STEP_SECONDS
                    ) {
                        lastSeconds = seconds
                        AccessibilityHelper.announceAction(view, context, "Still working, " + seconds + " seconds.")
                    }
                }
            }
        }
        try {
            work()
        } finally {
            ticker.cancel()
        }
    }
}
