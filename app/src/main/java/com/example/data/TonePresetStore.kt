package com.example.data

import android.content.Context

/** One saved tone curve: the name he gave it and the ten band gains behind it. */
data class SavedToneCurve(
    val name: String,
    val gains: List<Float>,
    val lowCut: Boolean
)

/**
 * The one place named tone curves live, used by the ten band equalizer's Custom slot: he builds a
 * curve, saves it under a name, sees it in the list, steps through the list, and can delete one.
 *
 * Stored as plain lines in the app's own preferences, one curve per line: the name, then whether
 * the low cut is on, then the ten gains. Plain text on purpose, so a half written file can never
 * take the app down. Nothing here touches audio.
 */
object TonePresetStore {

    private const val PREFS = "studio_tone_presets"
    private const val KEY = "curves"

    fun list(context: Context): List<SavedToneCurve> {
        val raw = try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "") ?: ""
        } catch (_: Throwable) {
            ""
        }
        if (raw.isBlank()) return emptyList()
        val out = ArrayList<SavedToneCurve>()
        for (line in raw.split("\n")) {
            val parts = line.split("\t")
            if (parts.size < 3) continue
            val gains = parts[2].split(",").mapNotNull { it.trim().toFloatOrNull() }
            if (gains.size != 10) continue
            out.add(SavedToneCurve(parts[0], gains, parts[1] == "1"))
        }
        return out
    }

    /** Saves under [name], replacing a curve of the same name rather than adding a second one. */
    fun save(context: Context, name: String, gains: List<Float>, lowCut: Boolean) {
        val clean = name.replace("\t", " ").replace("\n", " ").trim()
        if (clean.isEmpty() || gains.size != 10) return
        val kept = list(context).filterNot { it.name.equals(clean, ignoreCase = true) }
        write(context, kept + SavedToneCurve(clean, gains, lowCut))
    }

    fun delete(context: Context, name: String) {
        write(context, list(context).filterNot { it.name.equals(name, ignoreCase = true) })
    }

    private fun write(context: Context, curves: List<SavedToneCurve>) {
        val text = curves.joinToString("\n") { curve ->
            curve.name + "\t" + (if (curve.lowCut) "1" else "0") + "\t" +
                curve.gains.joinToString(",")
        }
        try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY, text)
                .apply()
        } catch (_: Throwable) {
        }
    }
}
