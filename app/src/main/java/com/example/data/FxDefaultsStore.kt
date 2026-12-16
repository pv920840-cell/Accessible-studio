package com.example.data

import android.content.Context
import com.example.audio.EqPreset
import com.example.audio.StudioFxSettings
import org.json.JSONObject

/**
 * Keeps the effects rack and the chosen EQ as his own default, so the next launch opens with the
 * settings he left rather than the factory ones. Nothing here touches audio; it is only the state
 * of the rack, saved as text.
 */
object FxDefaultsStore {

    private const val PREFS = "studio_fx_defaults"
    private const val KEY_FX = "fx_settings"
    private const val KEY_EQ = "selected_eq"

    fun save(context: Context, settings: StudioFxSettings, eq: EqPreset) {
        try {
            val json = JSONObject()
            json.put("flangerEnabled", settings.flangerEnabled)
            json.put("flangerRateHz", settings.flangerRateHz.toDouble())
            json.put("flangerDepthMs", settings.flangerDepthMs.toDouble())
            json.put("flangerFeedback", settings.flangerFeedback.toDouble())
            json.put("flangerMix", settings.flangerMix.toDouble())
            json.put("chorusEnabled", settings.chorusEnabled)
            json.put("chorusRateHz", settings.chorusRateHz.toDouble())
            json.put("chorusDepthMs", settings.chorusDepthMs.toDouble())
            json.put("chorusMix", settings.chorusMix.toDouble())
            json.put("distortionEnabled", settings.distortionEnabled)
            json.put("distortionDrive", settings.distortionDrive.toDouble())
            json.put("distortionTone", settings.distortionTone.toDouble())
            json.put("compressorEnabled", settings.compressorEnabled)
            json.put("compressorThresholdDb", settings.compressorThresholdDb.toDouble())
            json.put("compressorRatio", settings.compressorRatio.toDouble())
            json.put("compressorMakeupGainDb", settings.compressorMakeupGainDb.toDouble())
            json.put("peakLimiterEnabled", settings.peakLimiterEnabled)
            json.put("peakLimiterCeilingDb", settings.peakLimiterCeilingDb.toDouble())
            json.put("eq7BandEnabled", settings.eq7BandEnabled)
            json.put("eqBand60Hz", settings.eqBand60Hz.toDouble())
            json.put("eqBand150Hz", settings.eqBand150Hz.toDouble())
            json.put("eqBand400Hz", settings.eqBand400Hz.toDouble())
            json.put("eqBand1kHz", settings.eqBand1kHz.toDouble())
            json.put("eqBand2_5kHz", settings.eqBand2_5kHz.toDouble())
            json.put("eqBand6kHz", settings.eqBand6kHz.toDouble())
            json.put("eqBand15kHz", settings.eqBand15kHz.toDouble())
            json.put("pitchShiftSemitones", settings.pitchShiftSemitones)
            json.put("stereoPan", settings.stereoPan.toDouble())
            json.put("invertPhase", settings.invertPhase)
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_FX, json.toString())
                .putString(KEY_EQ, eq.name)
                .apply()
        } catch (_: Throwable) {
        }
    }

    /** The saved rack, or null when he has never changed one, so the factory settings still apply. */
    fun loadFx(context: Context): StudioFxSettings? = try {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_FX, null)
        if (raw.isNullOrBlank()) null else fromJson(JSONObject(raw))
    } catch (_: Throwable) {
        null
    }

    fun loadEq(context: Context): EqPreset = try {
        val name = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_EQ, null)
        EqPreset.entries.firstOrNull { it.name == name } ?: EqPreset.NORMAL
    } catch (_: Throwable) {
        EqPreset.NORMAL
    }

    /** Back to the factory settings, for when he wants a clean start. */
    fun clear(context: Context) {
        try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_FX)
                .remove(KEY_EQ)
                .apply()
        } catch (_: Throwable) {
        }
    }

    private fun fromJson(json: JSONObject): StudioFxSettings {
        val base = StudioFxSettings()
        return StudioFxSettings(
            flangerEnabled = json.optBoolean("flangerEnabled", base.flangerEnabled),
            flangerRateHz = json.optDouble("flangerRateHz", base.flangerRateHz.toDouble()).toFloat(),
            flangerDepthMs = json.optDouble("flangerDepthMs", base.flangerDepthMs.toDouble()).toFloat(),
            flangerFeedback = json.optDouble("flangerFeedback", base.flangerFeedback.toDouble()).toFloat(),
            flangerMix = json.optDouble("flangerMix", base.flangerMix.toDouble()).toFloat(),
            chorusEnabled = json.optBoolean("chorusEnabled", base.chorusEnabled),
            chorusRateHz = json.optDouble("chorusRateHz", base.chorusRateHz.toDouble()).toFloat(),
            chorusDepthMs = json.optDouble("chorusDepthMs", base.chorusDepthMs.toDouble()).toFloat(),
            chorusMix = json.optDouble("chorusMix", base.chorusMix.toDouble()).toFloat(),
            distortionEnabled = json.optBoolean("distortionEnabled", base.distortionEnabled),
            distortionDrive = json.optDouble("distortionDrive", base.distortionDrive.toDouble()).toFloat(),
            distortionTone = json.optDouble("distortionTone", base.distortionTone.toDouble()).toFloat(),
            compressorEnabled = json.optBoolean("compressorEnabled", base.compressorEnabled),
            compressorThresholdDb = json.optDouble("compressorThresholdDb", base.compressorThresholdDb.toDouble()).toFloat(),
            compressorRatio = json.optDouble("compressorRatio", base.compressorRatio.toDouble()).toFloat(),
            compressorMakeupGainDb = json.optDouble("compressorMakeupGainDb", base.compressorMakeupGainDb.toDouble()).toFloat(),
            peakLimiterEnabled = json.optBoolean("peakLimiterEnabled", base.peakLimiterEnabled),
            peakLimiterCeilingDb = json.optDouble("peakLimiterCeilingDb", base.peakLimiterCeilingDb.toDouble()).toFloat(),
            eq7BandEnabled = json.optBoolean("eq7BandEnabled", base.eq7BandEnabled),
            eqBand60Hz = json.optDouble("eqBand60Hz", base.eqBand60Hz.toDouble()).toFloat(),
            eqBand150Hz = json.optDouble("eqBand150Hz", base.eqBand150Hz.toDouble()).toFloat(),
            eqBand400Hz = json.optDouble("eqBand400Hz", base.eqBand400Hz.toDouble()).toFloat(),
            eqBand1kHz = json.optDouble("eqBand1kHz", base.eqBand1kHz.toDouble()).toFloat(),
            eqBand2_5kHz = json.optDouble("eqBand2_5kHz", base.eqBand2_5kHz.toDouble()).toFloat(),
            eqBand6kHz = json.optDouble("eqBand6kHz", base.eqBand6kHz.toDouble()).toFloat(),
            eqBand15kHz = json.optDouble("eqBand15kHz", base.eqBand15kHz.toDouble()).toFloat(),
            pitchShiftSemitones = json.optInt("pitchShiftSemitones", base.pitchShiftSemitones),
            stereoPan = json.optDouble("stereoPan", base.stereoPan.toDouble()).toFloat(),
            invertPhase = json.optBoolean("invertPhase", base.invertPhase)
        )
    }
}
