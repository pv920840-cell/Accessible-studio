package com.example.data

import android.content.Context
import androidx.compose.runtime.mutableStateMapOf
import org.json.JSONObject
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/**
 * Keeps the effect panel values that used to be thrown away the moment a panel closed.
 *
 * The panels read and write here instead of holding their own copy, so a value stays where he left
 * it while he moves between panels. Everything is saved under the project id, so reopening the
 * project brings his settings back. Nothing here touches audio.
 */
object EffectPanelSettingsStore {

    private const val PREFS = "studio_effect_panel_settings"

    private var projectKey: String = ""
    private var values = mutableStateMapOf<String, Any?>()
    private var appContext: Context? = null
    private var handler: android.os.Handler? = null
    private var pendingSave: Runnable? = null

    /** Load the settings this project was left with. Safe to call on every composition. */
    fun openProject(context: Context, projectId: String) {
        appContext = context.applicationContext
        handler = android.os.Handler(android.os.Looper.getMainLooper())
        val key = projectId.ifBlank { "no_project" }
        if (key == projectKey) return
        projectKey = key
        val fresh = mutableStateMapOf<String, Any?>()
        val raw = try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(key, null)
        } catch (_: Throwable) {
            null
        }
        if (!raw.isNullOrBlank()) {
            try {
                val json = JSONObject(raw)
                val names = json.keys()
                while (names.hasNext()) {
                    val name = names.next()
                    val decoded = decode(json.optString(name, ""))
                    if (decoded != null) fresh[name] = decoded
                }
            } catch (_: Throwable) {
            }
        }
        values = fresh
    }

    /** One write shortly after the last change, so a slider being moved writes once. */
    private fun scheduleSave() {
        val looper = handler ?: return
        val runnable = Runnable { saveNow() }
        pendingSave?.let { looper.removeCallbacks(it) }
        pendingSave = runnable
        looper.postDelayed(runnable, 800L)
    }

    /** Write the settings down for this project now. */
    fun save(context: Context) {
        saveNow()
    }

    private fun saveNow() {
        val context = appContext ?: return
        if (projectKey.isBlank()) return
        try {
            val json = JSONObject()
            for ((name, value) in values) {
                val encoded = encode(value)
                if (encoded != null) json.put(name, encoded)
            }
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(projectKey, json.toString())
                .apply()
        } catch (_: Throwable) {
        }
    }

    /**
     * One panel value, kept under [name]. [default] is what he sees the first time, and the type of
     * [default] is the type of the value, so a saved setting comes back as the same kind of thing.
     */
    fun <T : Any> state(name: String, default: T): ReadWriteProperty<Any?, T> =
        object : ReadWriteProperty<Any?, T> {
            override fun getValue(thisRef: Any?, property: KProperty<*>): T {
                val held = values[name] ?: return default
                if (held is String && default is Enum<*>) {
                    val match = default::class.java.enumConstants?.firstOrNull {
                        (it as Enum<*>).name == held
                    }
                    if (match != null) {
                        @Suppress("UNCHECKED_CAST")
                        return match as T
                    }
                    return default
                }
                @Suppress("UNCHECKED_CAST")
                return (held as? T) ?: default
            }

            override fun setValue(thisRef: Any?, property: KProperty<*>, value: T) {
                if (values[name] != value) {
                    values[name] = value
                    scheduleSave()
                }
            }
        }

    private fun encode(value: Any?): String? = when (value) {
        null -> null
        is Float -> "f:" + value
        is Int -> "i:" + value
        is Long -> "l:" + value
        is Boolean -> "b:" + value
        is String -> "s:" + value
        is Enum<*> -> "e:" + value.name
        else -> null
    }

    private fun decode(raw: String): Any? {
        if (raw.length < 2) return null
        val mark = raw.substring(0, 2)
        val body = raw.substring(2)
        return try {
            when (mark) {
                "f:" -> body.toFloat()
                "i:" -> body.toInt()
                "l:" -> body.toLong()
                "b:" -> body.toBoolean()
                "s:" -> body
                "e:" -> body
                else -> null
            }
        } catch (_: Throwable) {
            null
        }
    }
}
