package com.example.audio

import android.content.Context

/**
 * Remembers the Voice Cleaner strength across restarts, in its own preferences file so nothing
 * else on the screen changes. One hundred is the default: the model's own output, unchanged.
 */
object NeuralStrengthPreference {
    private const val PREFS = "accessible_studio_neural_strength"
    private const val KEY = "neural_strength"
    const val DEFAULT = 100

    fun load(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KEY, DEFAULT)
            .coerceIn(0, 100)

    fun save(context: Context, value: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY, value.coerceIn(0, 100))
            .apply()
    }
}
