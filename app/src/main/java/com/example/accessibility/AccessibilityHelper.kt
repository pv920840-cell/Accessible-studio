package com.example.accessibility

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import java.util.Locale

object AccessibilityHelper {

    private fun findActivity(context: Context): Activity? {
        var current: Context? = context
        var depth = 0
        while (current is ContextWrapper && depth < 12) {
            if (current is Activity) return current
            current = current.baseContext
            depth++
        }
        return current as? Activity
    }

    fun vibrate(context: Context, type: VibrationType) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                val vibrator = vibratorManager?.defaultVibrator
                when (type) {
                    VibrationType.CLICK -> vibrator?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
                    VibrationType.TICK -> vibrator?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
                    VibrationType.HEAVY_CLICK -> vibrator?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK))
                    VibrationType.DOUBLE_CLICK -> vibrator?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_DOUBLE_CLICK))
                    VibrationType.SUCCESS -> {
                        val timings = longArrayOf(0, 80, 50, 120)
                        val amplitudes = intArrayOf(0, 180, 0, 255)
                        vibrator?.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                @Suppress("DEPRECATION")
                when (type) {
                    VibrationType.CLICK, VibrationType.TICK -> vibrator?.vibrate(25)
                    VibrationType.HEAVY_CLICK -> vibrator?.vibrate(60)
                    VibrationType.DOUBLE_CLICK -> vibrator?.vibrate(longArrayOf(0, 30, 40, 30), -1)
                    VibrationType.SUCCESS -> vibrator?.vibrate(longArrayOf(0, 50, 40, 100), -1)
                }
            }
        } catch (_: Throwable) {
            // Safe fallback if device does not support vibrator or permission
        }
    }

    /**
     * Announces a message to screen readers (TalkBack) reliably using the attached root/window View
     * so announcements survive dialog dismissals and immediate screen transitions.
     */
    fun announceForAccessibility(view: View?, message: String) {
        if (message.isBlank() || view == null) return
        try {
            val targetView = view.rootView?.takeIf { it.isAttachedToWindow } ?: view
            targetView.post {
                try {
                    @Suppress("DEPRECATION")
                    targetView.announceForAccessibility(message)
                } catch (_: Throwable) {
                    announceForAccessibility(targetView.context, message)
                }
            }
        } catch (_: Throwable) {
            announceForAccessibility(view.context, message)
        }
    }

    /**
     * Announces a Zoom In action clearly to screen readers (TalkBack), matching 1.5.4.0.1 behavior.
     */
    fun announceZoomIn(view: View?, detail: String = "") {
        val msg = if (detail.isNotBlank()) "Zoom In, $detail" else "Zoom In"
        announceForAccessibility(view, msg)
    }

    fun announceZoomIn(context: Context, detail: String = "") {
        val msg = if (detail.isNotBlank()) "Zoom In, $detail" else "Zoom In"
        announceForAccessibility(context, msg)
    }

    /**
     * Announces a Zoom Out action clearly to screen readers (TalkBack), matching 1.5.4.0.1 behavior.
     */
    fun announceZoomOut(view: View?, detail: String = "") {
        val msg = if (detail.isNotBlank()) "Zoom Out, $detail" else "Zoom Out"
        announceForAccessibility(view, msg)
    }

    fun announceZoomOut(context: Context, detail: String = "") {
        val msg = if (detail.isNotBlank()) "Zoom Out, $detail" else "Zoom Out"
        announceForAccessibility(context, msg)
    }

    /**
     * Announces a message to screen readers (TalkBack) using the hosting Activity's decorView when available,
     * falling back to AccessibilityManager announcement event for non-Activity/headless contexts.
     */
    fun announceForAccessibility(context: Context, message: String) {
        if (message.isBlank()) return
        try {
            val decorView = findActivity(context)?.window?.decorView
            if (decorView != null && decorView.isAttachedToWindow) {
                decorView.post {
                    try {
                        @Suppress("DEPRECATION")
                        decorView.announceForAccessibility(message)
                    } catch (_: Throwable) {
                        sendManagerAnnouncement(context, message)
                    }
                }
                return
            }
            sendManagerAnnouncement(context, message)
        } catch (_: Throwable) {
            // Ignore
        }
    }

    private fun sendManagerAnnouncement(context: Context, message: String) {
        try {
            val accessibilityManager = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            if (accessibilityManager?.isEnabled == true) {
                @Suppress("DEPRECATION")
                val event = AccessibilityEvent.obtain().apply {
                    eventType = AccessibilityEvent.TYPE_ANNOUNCEMENT
                    className = context.javaClass.name
                    packageName = context.packageName
                    text.add(message)
                }
                accessibilityManager.sendAccessibilityEvent(event)
            }
        } catch (_: Throwable) {
            // Ignore
        }
    }

    /**
     * Announces an interactive action reliably via the provided View or Context.
     */
    fun announceAction(view: View?, message: String) {
        if (message.isBlank()) return
        announceAction(view = view, context = view?.context, message = message, vibrationType = null)
    }

    fun announceAction(
        view: View?,
        context: Context?,
        message: String,
        vibrationType: VibrationType? = null
    ) {
        if (message.isBlank()) return
        val resolvedContext = context ?: view?.context
        if (vibrationType != null && resolvedContext != null) {
            vibrate(resolvedContext, vibrationType)
        }
        if (view != null) {
            announceForAccessibility(view, message)
        } else if (resolvedContext != null) {
            announceForAccessibility(resolvedContext, message)
        }
    }

    fun announceClick(view: View?, label: String, context: Context? = view?.context) {
        if (label.isBlank()) return
        announceAction(view, context, label)
    }

    fun announceStateChange(view: View?, label: String, isEnabled: Boolean, context: Context? = view?.context) {
        if (label.isBlank()) return
        announceAction(view, context, "$label turned ${if (isEnabled) "on" else "off"}")
    }

    fun announceStateChange(view: View?, label: String, stateDescription: String, context: Context? = view?.context) {
        if (label.isBlank() || stateDescription.isBlank()) return
        announceAction(view, context, "$label $stateDescription")
    }

    fun announceSelection(view: View?, category: String, selectionLabel: String, context: Context? = view?.context) {
        if (selectionLabel.isBlank()) return
        val msg = if (category.isNotBlank()) "$category: $selectionLabel selected" else "Selected $selectionLabel"
        announceAction(view, context, msg)
    }

    fun announceSelection(view: View?, selectionLabel: String, context: Context? = view?.context) {
        announceSelection(view, "", selectionLabel, context)
    }

    fun announceValue(view: View?, label: String, valueDescription: String, context: Context? = view?.context) {
        if (valueDescription.isBlank()) return
        val msg = if (label.isNotBlank()) "$label: $valueDescription" else valueDescription
        announceAction(view, context, msg)
    }

    fun triggerFeedback(
        view: View?,
        context: Context,
        message: String,
        hapticsEnabled: Boolean = false,
        vibrationType: VibrationType = VibrationType.CLICK
    ) {
        if (hapticsEnabled) {
            vibrate(context, vibrationType)
        }
        announceAction(view, context, message)
    }

    /**
     * Formats milliseconds into high-precision visual time string: "MM:SS.s" (e.g., 01:23.4)
     */
    fun formatTimeVisual(millis: Long): String {
        val safeMillis = millis.coerceAtLeast(0)
        val minutes = (safeMillis / 1000) / 60
        val seconds = (safeMillis / 1000) % 60
        val tenths = (safeMillis % 1000) / 100
        return String.format(Locale.US, "%02d:%02d.%d", minutes, seconds, tenths)
    }

    /**
     * Formats milliseconds into millisecond-accurate time string: "MM:SS.mmm" or "H:MM:SS.mmm"
     */
    fun formatTimePrecise(millis: Long): String {
        val safeMillis = millis.coerceAtLeast(0L)
        val totalSecs = safeMillis / 1000L
        val hours = totalSecs / 3600L
        val minutes = (totalSecs % 3600L) / 60L
        val seconds = totalSecs % 60L
        val ms = safeMillis % 1000L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d.%03d", hours, minutes, seconds, ms)
        } else {
            String.format(Locale.US, "%02d:%02d.%03d", minutes, seconds, ms)
        }
    }

    /**
     * Formats milliseconds into standard "MM:SS" (e.g. 01:23)
     */
    fun formatTimeMMSS(millis: Long): String {
        val safeMillis = millis.coerceAtLeast(0)
        val minutes = (safeMillis / 1000) / 60
        val seconds = (safeMillis / 1000) % 60
        return String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }

    /**
     * Formats milliseconds into clear spoken words for TalkBack/screen readers:
     * e.g. "1 minute 4 point 5 seconds"
     */
    fun formatTimeSpoken(millis: Long): String {
        val safeMillis = millis.coerceAtLeast(0)
        val totalSecs = safeMillis / 1000
        val minutes = totalSecs / 60
        val seconds = totalSecs % 60
        val tenths = (safeMillis % 1000) / 100

        return buildString {
            if (minutes > 0) {
                append("$minutes minute${if (minutes > 1) "s" else ""} ")
            }
            if (tenths > 0) {
                append("$seconds point $tenths second${if (seconds != 1L || tenths > 0) "s" else ""}")
            } else {
                append("$seconds second${if (seconds != 1L) "s" else ""}")
            }
        }
    }

    /**
     * Formats bytes to readable size: "1.4 MB", "750 KB"
     */
    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB")
        val digitGroups = (Math.log10(bytes.toDouble()) / Math.log10(1024.0)).toInt()
        val index = digitGroups.coerceIn(0, units.size - 1)
        val value = bytes / Math.pow(1024.0, index.toDouble())
        return String.format(Locale.US, "%.1f %s", value, units[index])
    }
}

enum class VibrationType {
    CLICK,
    TICK,
    HEAVY_CLICK,
    DOUBLE_CLICK,
    SUCCESS
}
