package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.accessibility.AccessibilityHelper
import com.example.audio.StudioFxSettings
import com.example.audio.TonePresetCatalog
import com.example.data.TonePresetStore

/** The ten gains and the low cut as one value, so the preset list can compare them. */
data class Eq10BandParams(val gains: List<Float>, val lowCut: Boolean)

/**
 * The ten band graphic equalizer, added beside the seven band one and separate from it. Its ten
 * bands are 31, 62, 125, 250 and 500 hertz, then 1, 2, 4, 8 and 16 kilohertz.
 *
 * The ten published tone curves sit in its preset list, and below them the Custom slot: a curve he
 * builds himself can be saved under a name, stepped through with the previous and next buttons, and
 * deleted. Saved curves live in one store, [TonePresetStore].
 */
@Composable
fun Eq10BandEffectCard(
    settings: StudioFxSettings,
    onSettingsChanged: (StudioFxSettings) -> Unit,
    alwaysExpanded: Boolean = false,
    onApplySingleEffect: (() -> Unit)? = null,
    onPreviewSingleEffect: (() -> Unit)? = null,
    isPreviewPlaying: Boolean = false,
    modifier: Modifier = Modifier
) {
    var applied by remember(settings) { mutableStateOf(false) }
    val context = LocalContext.current
    val view = LocalView.current
    var savedCurves by remember { mutableStateOf(TonePresetStore.list(context)) }
    var customName by remember { mutableStateOf("") }
    var stepIndex by remember { mutableStateOf(-1) }

    fun currentGains(): List<Float> = listOf(
        settings.eq10Band31Hz,
        settings.eq10Band62Hz,
        settings.eq10Band125Hz,
        settings.eq10Band250Hz,
        settings.eq10Band500Hz,
        settings.eq10Band1kHz,
        settings.eq10Band2kHz,
        settings.eq10Band4kHz,
        settings.eq10Band8kHz,
        settings.eq10Band16kHz
    )

    fun bandValue(index: Int): Float = currentGains().getOrElse(index) { 0f }

    fun withGains(gains: List<Float>, lowCut: Boolean): StudioFxSettings = settings.copy(
        eq10BandEnabled = true,
        eq10BandLowCut = lowCut,
        eq10Band31Hz = gains[0],
        eq10Band62Hz = gains[1],
        eq10Band125Hz = gains[2],
        eq10Band250Hz = gains[3],
        eq10Band500Hz = gains[4],
        eq10Band1kHz = gains[5],
        eq10Band2kHz = gains[6],
        eq10Band4kHz = gains[7],
        eq10Band8kHz = gains[8],
        eq10Band16kHz = gains[9]
    )

    fun setBand(index: Int, value: Float) {
        val gains = currentGains().toMutableList()
        if (index !in gains.indices) return
        gains[index] = value
        onSettingsChanged(withGains(gains, settings.eq10BandLowCut))
    }

    fun amountText(value: Float): String {
        val size = kotlin.math.abs(value)
        return if (size == kotlin.math.round(size)) {
            size.toInt().toString()
        } else {
            size.toString()
        }
    }

    fun describe(gains: List<Float>): String {
        val parts = ArrayList<String>()
        gains.forEachIndexed { index, value ->
            if (value != 0f) {
                val band = TonePresetCatalog.bandLabels.getOrElse(index) { "" }
                parts.add(
                    band + " " + (if (value > 0f) "plus " else "minus ") + amountText(value)
                )
            }
        }
        return if (parts.isEmpty()) "All ten bands flat." else parts.joinToString(", ") + "."
    }

    fun applyCurve(name: String, gains: List<Float>, lowCut: Boolean) {
        if (gains.size != 10) return
        onSettingsChanged(withGains(gains, lowCut))
        AccessibilityHelper.announceAction(
            view,
            context,
            name + " loaded. " + (if (lowCut) "Low cut on. " else "Low cut off. ") + describe(gains)
        )
    }

    fun stepThrough(direction: Int) {
        if (savedCurves.isEmpty()) {
            AccessibilityHelper.announceAction(
                view,
                context,
                "No saved curves yet. Build a curve, type a name, then press Save this curve."
            )
            return
        }
        val count = savedCurves.size
        stepIndex = if (stepIndex < 0) {
            if (direction > 0) 0 else count - 1
        } else {
            ((stepIndex + direction) % count + count) % count
        }
        val curve = savedCurves[stepIndex]
        applyCurve(
            curve.name + ", " + (stepIndex + 1) + " of " + count,
            curve.gains,
            curve.lowCut
        )
    }

    val presetOptions = TonePresetCatalog.tenBandPresets.map { curve ->
        PanelPresetOption(
            "tone_" + curve.name.lowercase().replace(" ", "_").replace("/", "_"),
            curve.name,
            describe(curve.gains) + (if (curve.lowCut) " Low cut on." else ""),
            Eq10BandParams(curve.gains, curve.lowCut)
        )
    } + savedCurves.map { saved ->
        PanelPresetOption(
            "saved_" + saved.name.lowercase().replace(" ", "_"),
            saved.name + " (saved)",
            "Your saved curve. " + describe(saved.gains),
            Eq10BandParams(saved.gains, saved.lowCut)
        )
    }
    val flatOption = PanelPresetOption(
        "tone_flat",
        "Default / Reset (Flat)",
        "All ten bands flat",
        Eq10BandParams(List(10) { 0f }, false)
    )

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = modifier.fillMaxWidth().testTag("card_single_fx_eq10band")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Graphic EQ, 10 Band",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        "Ten bands from 31 hertz to 16 kilohertz, separate from the Graphic EQ 7",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.eq10BandEnabled,
                    onCheckedChange = { checked ->
                        AccessibilityHelper.announceAction(
                            view,
                            message = if (checked) "The 10-band equalizer on. Press Apply 10-Band Graphic Equalizer to hear it." else "The 10-band equalizer off."
                        )
                        onSettingsChanged(settings.copy(eq10BandEnabled = checked))
                    },
                    modifier = Modifier
                        .testTag("switch_eq10band_enabled")
                        .semantics {
                            stateDescription = if (settings.eq10BandEnabled) "On" else "Off"
                            contentDescription = "10-Band Graphic Equalizer switch"
                        }
                )
            }

            if (alwaysExpanded || settings.eq10BandEnabled) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    EffectPresetDropdown(
                        effectId = "eq_10band",
                        effectTitle = "10-Band Equalizer",
                        currentValues = Eq10BandParams(
                            currentGains(),
                            settings.eq10BandLowCut
                        ),
                        presets = presetOptions,
                        defaultOption = flatOption,
                        valuesEqual = { a, b ->
                            a.lowCut == b.lowCut &&
                                a.gains.size == b.gains.size &&
                                a.gains.indices.all { index ->
                                    kotlin.math.abs(
                                        a.gains[index] - b.gains.getOrElse(index) { 0f }
                                    ) < 0.2f
                                }
                        },
                        onApplyPreset = { params ->
                            applyCurve("Preset", params.gains, params.lowCut)
                        }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Low cut (80 hertz)",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                "Takes the rumble out from under a voice",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Switch(
                            checked = settings.eq10BandLowCut,
                            onCheckedChange = { checked ->
                                AccessibilityHelper.announceStateChange(
                                    view,
                                    "Low cut",
                                    checked
                                )
                                onSettingsChanged(settings.copy(eq10BandLowCut = checked))
                            },
                            modifier = Modifier
                                .testTag("switch_eq10band_lowcut")
                                .semantics {
                                    stateDescription = if (settings.eq10BandLowCut) "On" else "Off"
                                    contentDescription = "Low cut at 80 hertz"
                                }
                        )
                    }

                    TonePresetCatalog.bandLabels.forEachIndexed { index, label ->
                        AccessibleEffectSlider(
                            title = label,
                            value = bandValue(index),
                            onValueChange = { setBand(index, it) },
                            valueRange = -15f..15f,
                            step = 0.5f,
                            displayValue = "%+.1f dB".format(bandValue(index)),
                            spokenDescription = "%+.1f decibels at %s".format(bandValue(index), label),
                            testTag = "slider_eq10_" + index
                        )
                    }

                    Text(
                        "Custom curve",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleSmall
                    )
                    OutlinedTextField(
                        value = customName,
                        onValueChange = { customName = it },
                        label = { Text("Name for this curve") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("input_eq10_custom_name")
                    )
                    Button(
                        onClick = {
                            val name = customName.trim()
                            if (name.isEmpty()) {
                                AccessibilityHelper.announceAction(
                                    view,
                                    context,
                                    "Type a name first, then press Save this curve."
                                )
                            } else {
                                TonePresetStore.save(
                                    context,
                                    name,
                                    currentGains(),
                                    settings.eq10BandLowCut
                                )
                                savedCurves = TonePresetStore.list(context)
                                customName = ""
                                AccessibilityHelper.announceAction(
                                    view,
                                    context,
                                    "Saved as " + name + ". " +
                                        savedCurves.size + " saved curves."
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_eq10_save_custom")
                    ) {
                        Text(
                            "Save this curve as a Custom preset",
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { stepThrough(-1) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_eq10_saved_previous")
                        ) { Text("Previous saved curve") }
                        OutlinedButton(
                            onClick = { stepThrough(1) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_eq10_saved_next")
                        ) { Text("Next saved curve") }
                    }

                    savedCurves.forEachIndexed { index, curve ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                curve.name,
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            OutlinedButton(
                                onClick = { applyCurve(curve.name, curve.gains, curve.lowCut) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_eq10_load_saved_" + index)
                            ) { Text("Load") }
                            OutlinedButton(
                                onClick = {
                                    TonePresetStore.delete(context, curve.name)
                                    savedCurves = TonePresetStore.list(context)
                                    if (stepIndex >= savedCurves.size) stepIndex = -1
                                    AccessibilityHelper.announceAction(
                                        view,
                                        context,
                                        "Deleted " + curve.name + ". " +
                                            savedCurves.size + " saved curves left."
                                    )
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_eq10_delete_saved_" + index)
                            ) { Text("Delete") }
                        }
                    }

                    if (onPreviewSingleEffect != null) {
                        OutlinedButton(
                            onClick = {
                                AccessibilityHelper.announceAction(
                                    view,
                                    message = if (isPreviewPlaying) {
                                        "Stopping 10-Band Equalizer Preview"
                                    } else {
                                        "Playing 10-Band Equalizer Preview"
                                    }
                                )
                                onPreviewSingleEffect()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_fx_preview_eq10band")
                                .semantics {
                                    contentDescription = if (isPreviewPlaying) {
                                        "Stop 10-Band Equalizer Preview"
                                    } else {
                                        "Play 10-Band Equalizer Preview"
                                    }
                                }
                        ) {
                            Text(
                                if (isPreviewPlaying) "Stop Preview" else "Play Preview",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    if (onApplySingleEffect != null) {
                        Button(
                            onClick = {
                                if (!settings.eq10BandEnabled) {
                                    AccessibilityHelper.announceAction(view, message = "The 10-band equalizer is off, so nothing was applied.")
                                } else if (applied) {
                                    AccessibilityHelper.announceAction(view, message = "The 10-band equalizer is already applied. Change a setting to apply it again.")
                                } else {
                                    AccessibilityHelper.announceAction(
                                        view,
                                        message = "Applying 10-Band Graphic Equalizer"
                                    )
                                    onApplySingleEffect()
                                    applied = true
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_fx_apply_eq10band")
                                .semantics {
                                    contentDescription = "Apply 10-Band Graphic Equalizer"
                                }
                        ) {
                            Text("Apply Graphic EQ 10", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
