package com.example.ui.studio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.audio.FilterCurveEq
import com.example.ui.components.AccessibleEffectSlider
import com.example.accessibility.AccessibilityHelper
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Filter Curve EQ, the shape of Audacity's Filter Curve as its own tool.
 *
 * Five sliders, one per band, each moved the way every other slider in the app is moved: a swipe up
 * or down, speaking the band and the value. Under them the presets Audacity ships, by its own names
 * and with its own curves; choosing one loads its whole shape and speaks its name. A slider adds its
 * own gain on top of the loaded curve, so a shape can be built by ear, and Apply runs it.
 */
@Composable
fun FilterCurvePanel(
    bandGains: FloatArray,
    onBandGain: (Int, Float) -> Unit,
    presetName: String?,
    onPreset: (String) -> Unit,
    onApply: () -> Unit,
    onClearCurve: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val loaded = presetName ?: "no preset, flat"

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "Filter Curve EQ. Five bands you can move, and Audacity's own presets below them. " +
                "A preset loads its whole curve and speaks its name; a slider adds to it. " +
                "Now loaded: $loaded.",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.testTag("txt_fx_filter_curve_note")
        )

        for (index in FilterCurveEq.BAND_CENTRES.indices) {
            val hz = FilterCurveEq.BAND_CENTRES[index].roundToInt()
            val gain = bandGains.getOrElse(index) { 0f }
            val spokenGain = if (gain >= 0f) {
                "plus " + abs(gain).roundToInt() + " decibels"
            } else {
                "minus " + abs(gain).roundToInt() + " decibels"
            }
            AccessibleEffectSlider(
                title = "$hz hertz",
                value = gain,
                onValueChange = { onBandGain(index, it) },
                valueRange = -FilterCurveEq.BAND_RANGE_DB..FilterCurveEq.BAND_RANGE_DB,
                step = 0.5f,
                displayValue = (if (gain >= 0f) "+" else "") + gain.roundToInt() + " dB",
                spokenDescription = "$hz hertz, $spokenGain",
                testTag = "slider_fx_filter_curve_${hz}",
                showStepButtons = false
            )
        }

        Text(
            text = "Presets",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.testTag("txt_fx_filter_curve_presets")
        )
        for (preset in FilterCurveEq.presets) {
            val chosen = preset.name == presetName
            OutlinedButton(
                onClick = {
                    AccessibilityHelper.announceAction(
                        view,
                        (if (chosen) "Curve cleared, flat" else "Preset " + preset.name + " loaded") +
                            ", the sliders are back at zero"
                    )
                    onPreset(preset.name)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_fx_filter_curve_preset_" + preset.name.lowercase().replace(' ', '_').replace('-', '_')),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Text(
                    text = (if (chosen) "Loaded: " else "") + preset.name,
                    fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal
                )
            }
        }
        OutlinedButton(
            onClick = {
                AccessibilityHelper.announceAction(view, "Filter Curve cleared, every band back to zero")
                onClearCurve()
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("btn_fx_filter_curve_clear"),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
        ) { Text("Clear the curve") }

        Button(
            onClick = onApply,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(top = 4.dp)
                .testTag("btn_fx_filter_curve_apply")
        ) { Text("Apply Filter Curve EQ", fontWeight = FontWeight.Bold) }
    }
}
