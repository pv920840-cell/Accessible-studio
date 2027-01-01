package com.example.ui.studio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.audio.StudioVoiceSettings
import com.example.ui.components.AccessibleEffectSlider
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The numbers the voice chain runs, as sliders, with the same defaults wherever they are shown.
 *
 * One block of controls used by the audio editor's one-press card and by the video editor's audio
 * card, so the same job is set up the same way in both places and there is only one description of
 * what each number does. Nothing here applies anything: the card that holds it owns the button.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioVoiceControls(
    settings: StudioVoiceSettings,
    onChange: (StudioVoiceSettings) -> Unit,
    testTagPrefix: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "The voice chain",
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.semantics { heading() }
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { onChange(StudioVoiceSettings()) },
                modifier = Modifier.heightIn(min = 48.dp).testTag("btn_${testTagPrefix}_preset_studio")
            ) { Text("Studio voice", fontWeight = FontWeight.SemiBold) }
            OutlinedButton(
                onClick = {
                    onChange(
                        StudioVoiceSettings(
                            compThresholdDb = -20f,
                            compRatio = 3.5f,
                            compMakeupDb = 3f,
                            targetLra = 9f
                        )
                    )
                },
                modifier = Modifier.heightIn(min = 48.dp).testTag("btn_${testTagPrefix}_preset_podcast")
            ) { Text("Podcast loud", fontWeight = FontWeight.SemiBold) }
            OutlinedButton(
                onClick = {
                    onChange(
                        StudioVoiceSettings(
                            eqCutDb = -1f,
                            eqBoostDb = 1f,
                            compThresholdDb = -14f,
                            compRatio = 2f,
                            compMakeupDb = 1f,
                            targetLra = 14f
                        )
                    )
                },
                modifier = Modifier.heightIn(min = 48.dp).testTag("btn_${testTagPrefix}_preset_gentle")
            ) { Text("Gentle", fontWeight = FontWeight.SemiBold) }
        }

        AccessibleEffectSlider(
            title = "Rumble Cut Below",
            value = settings.highPassHz,
            onValueChange = { onChange(settings.copy(highPassHz = it)) },
            valueRange = 20f..300f,
            step = 5f,
            displayValue = "${settings.highPassHz.roundToInt()} Hz",
            spokenDescription = "Rumble cut below ${settings.highPassHz.roundToInt()} hertz. " +
                "Everything under this is taken out before anything else runs.",
            testTag = "slider_${testTagPrefix}_high_pass"
        )
        AccessibleEffectSlider(
            title = "Take Out This Frequency",
            value = settings.eqCutHz,
            onValueChange = { onChange(settings.copy(eqCutHz = it)) },
            valueRange = 80f..900f,
            step = 10f,
            displayValue = "${settings.eqCutHz.roundToInt()} Hz",
            spokenDescription = "The boxiness is taken out at ${settings.eqCutHz.roundToInt()} hertz.",
            testTag = "slider_${testTagPrefix}_eq_cut_hz"
        )
        AccessibleEffectSlider(
            title = "How Much to Take Out",
            value = settings.eqCutDb,
            onValueChange = { onChange(settings.copy(eqCutDb = it)) },
            valueRange = -12f..0f,
            step = 0.5f,
            displayValue = "${tenths(settings.eqCutDb)} dB",
            spokenDescription = "${tenths(abs(settings.eqCutDb))} decibels taken out at " +
                "${settings.eqCutHz.roundToInt()} hertz.",
            testTag = "slider_${testTagPrefix}_eq_cut_db"
        )
        AccessibleEffectSlider(
            title = "Lift This Frequency",
            value = settings.eqBoostHz,
            onValueChange = { onChange(settings.copy(eqBoostHz = it)) },
            valueRange = 1000f..8000f,
            step = 100f,
            displayValue = "${settings.eqBoostHz.roundToInt()} Hz",
            spokenDescription = "The presence is lifted at ${settings.eqBoostHz.roundToInt()} hertz.",
            testTag = "slider_${testTagPrefix}_eq_boost_hz"
        )
        AccessibleEffectSlider(
            title = "How Much to Lift",
            value = settings.eqBoostDb,
            onValueChange = { onChange(settings.copy(eqBoostDb = it)) },
            valueRange = 0f..12f,
            step = 0.5f,
            displayValue = "${tenths(settings.eqBoostDb)} dB",
            spokenDescription = "${tenths(settings.eqBoostDb)} decibels lifted at " +
                "${settings.eqBoostHz.roundToInt()} hertz.",
            testTag = "slider_${testTagPrefix}_eq_boost_db"
        )
        AccessibleEffectSlider(
            title = "Width of the Tone Moves",
            value = settings.eqQ,
            onValueChange = { onChange(settings.copy(eqQ = it)) },
            valueRange = 0.3f..4f,
            step = 0.1f,
            displayValue = "Q ${tenths(settings.eqQ)}",
            spokenDescription = "Tone width Q ${tenths(settings.eqQ)}. A higher number touches a narrower band.",
            testTag = "slider_${testTagPrefix}_eq_q"
        )
        AccessibleEffectSlider(
            title = "Compressor Threshold",
            value = settings.compThresholdDb,
            onValueChange = { onChange(settings.copy(compThresholdDb = it)) },
            valueRange = -40f..0f,
            step = 1f,
            displayValue = "${settings.compThresholdDb.roundToInt()} dB",
            spokenDescription = "Compressor threshold ${tenths(abs(settings.compThresholdDb))} decibels. " +
                "Anything louder than this is evened out.",
            testTag = "slider_${testTagPrefix}_comp_threshold"
        )
        AccessibleEffectSlider(
            title = "Compressor Ratio",
            value = settings.compRatio,
            onValueChange = { onChange(settings.copy(compRatio = it)) },
            valueRange = 1f..10f,
            step = 0.5f,
            displayValue = "${tenths(settings.compRatio)} to 1",
            spokenDescription = "Compressor ratio ${tenths(settings.compRatio)} to one.",
            testTag = "slider_${testTagPrefix}_comp_ratio"
        )
        AccessibleEffectSlider(
            title = "How Fast It Catches a Peak",
            value = settings.compAttackMs,
            onValueChange = { onChange(settings.copy(compAttackMs = it)) },
            valueRange = 1f..100f,
            step = 1f,
            displayValue = "${settings.compAttackMs.roundToInt()} ms",
            spokenDescription = "Attack ${settings.compAttackMs.roundToInt()} milliseconds.",
            testTag = "slider_${testTagPrefix}_comp_attack"
        )
        AccessibleEffectSlider(
            title = "How Slowly It Lets Go",
            value = settings.compReleaseMs,
            onValueChange = { onChange(settings.copy(compReleaseMs = it)) },
            valueRange = 20f..1000f,
            step = 10f,
            displayValue = "${settings.compReleaseMs.roundToInt()} ms",
            spokenDescription = "Release ${settings.compReleaseMs.roundToInt()} milliseconds.",
            testTag = "slider_${testTagPrefix}_comp_release"
        )
        AccessibleEffectSlider(
            title = "Lift After Compressing",
            value = settings.compMakeupDb,
            onValueChange = { onChange(settings.copy(compMakeupDb = it)) },
            valueRange = 0f..12f,
            step = 0.5f,
            displayValue = "${tenths(settings.compMakeupDb)} dB",
            spokenDescription = "Makeup lift ${tenths(settings.compMakeupDb)} decibels after compressing.",
            testTag = "slider_${testTagPrefix}_comp_makeup"
        )
        AccessibleEffectSlider(
            title = "Loudness Target",
            value = settings.targetLufs,
            onValueChange = { onChange(settings.copy(targetLufs = it)) },
            valueRange = -24f..-9f,
            step = 1f,
            displayValue = "${settings.targetLufs.roundToInt()} LUFS",
            spokenDescription = "Loudness target ${settings.targetLufs.roundToInt()} LUFS.",
            testTag = "slider_${testTagPrefix}_lufs"
        )
        AccessibleEffectSlider(
            title = "Peak Ceiling",
            value = settings.truePeakDb,
            onValueChange = { onChange(settings.copy(truePeakDb = it)) },
            valueRange = -6f..-0.1f,
            step = 0.1f,
            displayValue = "${tenths(settings.truePeakDb)} dB",
            spokenDescription = "Peaks are held at ${tenths(abs(settings.truePeakDb))} decibels.",
            testTag = "slider_${testTagPrefix}_true_peak"
        )
        AccessibleEffectSlider(
            title = "Loudness Range Target",
            value = settings.targetLra,
            onValueChange = { onChange(settings.copy(targetLra = it)) },
            valueRange = 3f..20f,
            step = 1f,
            displayValue = "${settings.targetLra.roundToInt()} LU",
            spokenDescription = "Loudness range target ${settings.targetLra.roundToInt()} loudness units. " +
                "A recording wider than this is brought down to it; one already inside it is left alone.",
            testTag = "slider_${testTagPrefix}_lra"
        )
    }
}

private fun tenths(value: Float): String {
    val rounded = (value * 10f).roundToInt()
    val whole = rounded / 10
    val part = abs(rounded % 10)
    return if (part == 0) whole.toString() else whole.toString() + "." + part.toString()
}
