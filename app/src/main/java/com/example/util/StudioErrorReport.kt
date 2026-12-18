package com.example.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import com.example.BuildConfig
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * One place where every failure the app can report is turned into two things: a short sentence to
 * speak, and a complete text to copy and send. Nothing else builds an error message by hand, so no
 * screen can be missed and every report carries the same facts: the step, the exception type and
 * message, the device, the Android version and the app version.
 */
object StudioErrorReport {

    data class Failure(
        val step: String,
        val spoken: String,
        val full: String,
        val at: Long
    )

    @Volatile
    var lastFailure: Failure? = null
        private set

    @Volatile
    var revision: Long = 0L
        private set

    /** Builds the report, keeps it as the latest one, and returns it. */
    fun report(
        context: Context?,
        step: String,
        throwable: Throwable? = null,
        detail: String? = null,
        spoken: String? = null
    ): Failure {
        val failure = build(context, step, throwable, detail, spoken)
        lastFailure = failure
        revision = System.currentTimeMillis()
        return failure
    }

    fun build(
        context: Context?,
        step: String,
        throwable: Throwable? = null,
        detail: String? = null,
        spoken: String? = null
    ): Failure {
        val whenText = try {
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        } catch (_: Throwable) {
            ""
        }
        val device = try {
            "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})"
        } catch (_: Throwable) {
            "unknown device"
        }
        val sb = StringBuilder()
        sb.append("Accessible Studio error report").append('\n')
        sb.append("App: ").append(BuildConfig.VERSION_NAME)
            .append(" (build ").append(BuildConfig.VERSION_CODE).append(')').append('\n')
        sb.append("Step: ").append(step).append('\n')
        sb.append("Time: ").append(whenText).append('\n')
        sb.append("Device: ").append(device).append('\n')
        if (throwable != null) {
            sb.append("Error: ").append(throwable.javaClass.name).append('\n')
            sb.append("Message: ").append(throwable.message ?: "(no message)").append('\n')
            var cause = throwable.cause
            var depth = 0
            while (cause != null && depth < 3) {
                sb.append("Caused by: ").append(cause.javaClass.name)
                    .append(": ").append(cause.message ?: "(no message)").append('\n')
                cause = cause.cause
                depth++
            }
            val trace = throwable.stackTrace.take(8)
                .joinToString("\n") { frame -> "    at $frame" }
            if (trace.isNotEmpty()) {
                sb.append("Trace:").append('\n').append(trace).append('\n')
            }
        } else {
            sb.append("Error: no exception, the step reported a failure").append('\n')
        }
        if (!detail.isNullOrBlank()) {
            sb.append('\n').append("Detail: ").append(detail).append('\n')
        }
        val full = sb.toString().trimEnd()
        val short = spoken?.takeIf { it.isNotBlank() }
            ?: "Something went wrong in $step. Use Copy Error to send the details."
        return Failure(step = step, spoken = short, full = full, at = System.currentTimeMillis())
    }

    /** Puts the complete report on the clipboard. Returns false when the clipboard refused it. */
    fun copy(context: Context, failure: Failure?): Boolean {
        val target = failure ?: lastFailure ?: return false
        return try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                ?: return false
            clipboard.setPrimaryClip(
                ClipData.newPlainText("Accessible Studio error report", target.full)
            )
            Toast.makeText(
                context,
                "Error copied. Paste it into a message to send it.",
                Toast.LENGTH_LONG
            ).show()
            true
        } catch (_: Throwable) {
            false
        }
    }

    /** Reports and copies in one step, for a place that has no room for a button. */
    fun reportAndCopy(context: Context, step: String, throwable: Throwable?, detail: String? = null): Failure {
        val failure = report(context, step, throwable, detail)
        copy(context, failure)
        return failure
    }
}
