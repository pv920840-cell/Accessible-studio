package com.example.ui.components

import android.content.Context

/** Easy is one slider and five buttons. Advanced is the panel exactly as it has always been. */
enum class TrimMode { EASY, ADVANCED }

/**
 * Remembers the last mode the user picked, in its own preferences file so nothing else on the
 * screen changes. Advanced is the default: the first time the panel is opened it is the panel the
 * app has always shown, and only an explicit choice of Easy changes that.
 */
object TrimModePreference {
    private const val PREFS = "accessible_studio_trim_mode"
    private const val KEY = "trim_mode"

    fun load(context: Context): TrimMode =
        if (context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) == "easy") {
            TrimMode.EASY
        } else {
            TrimMode.ADVANCED
        }

    fun save(context: Context, mode: TrimMode) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, if (mode == TrimMode.EASY) "easy" else "advanced")
            .apply()
    }
}
