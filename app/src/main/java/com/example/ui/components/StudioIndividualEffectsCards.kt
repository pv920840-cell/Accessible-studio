package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.accessibility.AccessibilityHelper
import com.example.accessibility.accessibleToggleRow
import com.example.audio.StudioFxSettings
import com.example.ui.theme.LocalHighContrast

/**
 * Enumerates every Echo, Reverb, and Studio Pro Rack effect so each effect
 * can be opened, auditioned, and applied from its own dedicated button.
 */
enum class StudioSingleEffectKey(
    val tag: String,
    val title: String,
    val shortLabel: String,
    val rackTabIndex: Int
) {
    ECHO("echo", "Echo (Delay)", "Echo (Delay)", 0),
    REVERB("reverb", "Simple Reverb", "Simple Reverb", 0),
    COMPRESSOR("compressor", "Simple Compressor", "Simple Compressor", 4),
    PEAK_LIMITER("peak_limiter", "Anti-Clip Limiter", "Anti-Clip Limiter", 4),
    FLANGER("flanger", "Flanger", "Flanger", 4),
    CHORUS("chorus", "Chorus (Multi-Voice)", "Chorus", 4),
    DISTORTION("distortion", "Overdrive & Distortion", "Overdrive & Distortion", 4),
    EQ_7_BAND("eq7band", "Graphic EQ, 7 Band", "Graphic EQ 7", 4),
    EQ_10_BAND("eq10band", "Graphic EQ, 10 Band", "Graphic EQ 10", 4),
    PITCH_POLARITY("pitch_polarity", "Pitch Shifter & Polarity", "Pitch & Polarity", 4)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioSingleEffectButtonsGrid(
    selectedEffect: StudioSingleEffectKey?,
    onSelectEffect: (StudioSingleEffectKey?) -> Unit,
    modifier: Modifier = Modifier
) {
    val isHighContrast = LocalHighContrast.current
    val view = LocalView.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("row_effects_individual_buttons"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "Individual Effects (Tap any effect directly)",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = if (isHighContrast) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            StudioSingleEffectKey.entries.forEach { effectKey ->
                val isSelected = selectedEffect == effectKey
                val tag = "btn_effects_item_${effectKey.tag}"
                if (isSelected) {
                    Button(
                        onClick = {
                            AccessibilityHelper.announceAction(view, message = "Closed ${effectKey.title}, showing tab view")
                            onSelectEffect(null)
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag(tag)
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "${effectKey.title}, currently selected. Tap to return to tab view."
                            },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(effectKey.shortLabel, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                } else {
                    OutlinedButton(
                        onClick = {
                            AccessibilityHelper.announceAction(view, message = "Selected ${effectKey.title}")
                            onSelectEffect(effectKey)
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag(tag)
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Select ${effectKey.title} controls"
                            },
                        border = BorderStroke(
                            if (isHighContrast) 2.dp else 1.dp,
                            if (isHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(effectKey.shortLabel, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun EchoEffectCard(
    echoEnabled: Boolean,
    onEchoEnabledChange: (Boolean) -> Unit,
    echoDelayMs: Long,
    onEchoDelayChange: (Long) -> Unit,
    echoFeedback: Float,
    onEchoFeedbackChange: (Float) -> Unit,
    echoMix: Float,
    onEchoMixChange: (Float) -> Unit,
    alwaysExpanded: Boolean = false,
    onApplySingleEffect: (() -> Unit)? = null,
    onPreviewSingleEffect: (() -> Unit)? = null,
    isPreviewPlaying: Boolean = false,
    modifier: Modifier = Modifier
) {
    var applied by remember(echoEnabled, echoDelayMs, echoFeedback, echoMix) { mutableStateOf(false) }
    val isHighContrast = LocalHighContrast.current
    val view = LocalView.current
    var showGuide by remember { mutableStateOf(false) }
    Card(
        colors = CardDefaults.cardColors(containerColor = if (isHighContrast) Color(0xFF141414) else MaterialTheme.colorScheme.surfaceVariant),
        modifier = modifier.fillMaxWidth().testTag("card_single_fx_echo")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .accessibleToggleRow(view, "Echo Delay", echoEnabled) { onEchoEnabledChange(it) },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Echo (Delay)", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Switch(
                    checked = echoEnabled,
                    onCheckedChange = { checked ->
                        AccessibilityHelper.announceAction(
                            view,
                            message = if (checked) "Echo on. Press Apply Echo Delay to hear it." else "Echo off."
                        )
                        onEchoEnabledChange(checked)
                    },
                    modifier = Modifier
                        .testTag("switch_echo_enabled")
                        .semantics {
                            stateDescription = if (echoEnabled) "On" else "Off"
                            contentDescription = "Echo Delay switch"
                        }
                )
            }
            FeatureGuideButton(
                featureTitle = "Echo (Delay)",
                onClick = { showGuide = true },
                testTag = "btn_feature_guide_fx_echo"
            )
            AnimatedVisibility(visible = alwaysExpanded || echoEnabled) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AccessibleEffectSlider(
                        title = "Echo Delay Time",
                        value = echoDelayMs.toFloat(),
                        onValueChange = { onEchoDelayChange(it.toLong()) },
                        valueRange = 50f..800f,
                        step = 25f,
                        displayValue = "$echoDelayMs ms",
                        spokenDescription = "$echoDelayMs milliseconds delay",
                        testTag = "slider_echo_delay"
                    )
                    AccessibleEffectSlider(
                        title = "Echo Feedback Repeat",
                        value = echoFeedback,
                        onValueChange = onEchoFeedbackChange,
                        valueRange = 0.1f..0.85f,
                        step = 0.05f,
                        displayValue = "${(echoFeedback * 100).toInt()}%",
                        spokenDescription = "${(echoFeedback * 100).toInt()} percent feedback",
                        testTag = "slider_echo_feedback"
                    )
                    AccessibleEffectSlider(
                        title = "Echo Wet Mix",
                        value = echoMix,
                        onValueChange = onEchoMixChange,
                        valueRange = 0.1f..0.9f,
                        step = 0.05f,
                        displayValue = "${(echoMix * 100).toInt()}%",
                        spokenDescription = "${(echoMix * 100).toInt()} percent wet mix",
                        testTag = "slider_echo_mix"
                    )
                    if (onPreviewSingleEffect != null) {
                        Spacer(Modifier.height(2.dp))
                        OutlinedButton(
                            onClick = {
                                AccessibilityHelper.announceAction(view, message = if (isPreviewPlaying) "Stopping Echo Delay Preview" else "Playing Echo Delay Preview")
                                onPreviewSingleEffect()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_preview_single_effect_echo")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = if (isPreviewPlaying) "Stop Echo Delay Preview" else "Play Echo Delay Preview"
                                }
                        ) {
                            Text(if (isPreviewPlaying) "Stop Preview" else "Play Preview", fontWeight = FontWeight.Bold)
                        }
                    }
                    EffectPresetDropdown(
                        effectId = "echo",
                        effectTitle = "Echo",
                        currentValues = EchoParams(echoDelayMs, echoFeedback, echoMix),
                        presets = EffectPanelPresetsCatalog.echoPresets,
                        defaultOption = EffectPanelPresetsCatalog.echoDefault,
                        valuesEqual = { a, b ->
                            a.delayMs == b.delayMs &&
                                EffectPresetResolver.approxEqual(a.feedback, b.feedback) &&
                                EffectPresetResolver.approxEqual(a.mix, b.mix)
                        },
                        onApplyPreset = { preset ->
                            onEchoDelayChange(preset.delayMs)
                            onEchoFeedbackChange(preset.feedback)
                            onEchoMixChange(preset.mix)
                        }
                    )
                    OutlinedButton(
                        onClick = {
                            val preset = EffectPanelPresetsCatalog.echoDefault.values
                            onEchoDelayChange(preset.delayMs)
                            onEchoFeedbackChange(preset.feedback)
                            onEchoMixChange(preset.mix)
                            AccessibilityHelper.announceAction(view, message = "Echo reset to its defaults.")
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_reset_echo")
                    ) { Text("Reset sliders", fontWeight = FontWeight.Bold) }
                    if (onApplySingleEffect != null) {
                        Spacer(Modifier.height(2.dp))
                        Button(
                            onClick = {
                                if (!echoEnabled) {
                                    AccessibilityHelper.announceAction(view, message = "Echo is off, so nothing was applied.")
                                } else if (applied) {
                                    AccessibilityHelper.announceAction(view, message = "Echo is already applied. Change a setting to apply it again.")
                                } else {
                                    AccessibilityHelper.announceAction(view, message = "Applying Echo Delay")
                                    onApplySingleEffect()
                                    applied = true
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_apply_single_effect_echo")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Apply Echo Delay"
                                }
                        ) {
                            Text("Apply Echo (Delay)", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
    if (showGuide) {
        SingleFeatureGuideDialog(
            topic = FeatureGuideTopic.AUDIO_EFFECT_ECHO,
            onDismiss = { showGuide = false }
        )
    }
}

@Composable
fun ReverbEffectCard(
    reverbEnabled: Boolean,
    onReverbEnabledChange: (Boolean) -> Unit,
    reverbRoomSize: Float,
    onReverbRoomSizeChange: (Float) -> Unit,
    reverbDamping: Float,
    onReverbDampingChange: (Float) -> Unit,
    reverbMix: Float,
    onReverbMixChange: (Float) -> Unit,
    alwaysExpanded: Boolean = false,
    onApplySingleEffect: (() -> Unit)? = null,
    onPreviewSingleEffect: (() -> Unit)? = null,
    isPreviewPlaying: Boolean = false,
    modifier: Modifier = Modifier
) {
    var applied by remember(reverbEnabled, reverbRoomSize, reverbDamping, reverbMix) { mutableStateOf(false) }
    val isHighContrast = LocalHighContrast.current
    val view = LocalView.current
    var showGuide by remember { mutableStateOf(false) }
    Card(
        colors = CardDefaults.cardColors(containerColor = if (isHighContrast) Color(0xFF141414) else MaterialTheme.colorScheme.surfaceVariant),
        modifier = modifier.fillMaxWidth().testTag("card_single_fx_reverb")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .accessibleToggleRow(view, "Reverb Acoustic Space", reverbEnabled) { onReverbEnabledChange(it) },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Simple Reverb", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Switch(
                    checked = reverbEnabled,
                    onCheckedChange = { checked ->
                        AccessibilityHelper.announceAction(
                            view,
                            message = if (checked) "Reverb on. Press Apply Reverb Acoustic Space to hear it." else "Reverb off."
                        )
                        onReverbEnabledChange(checked)
                    },
                    modifier = Modifier
                        .testTag("switch_reverb_enabled")
                        .semantics {
                            stateDescription = if (reverbEnabled) "On" else "Off"
                            contentDescription = "Reverb Acoustic Space switch"
                        }
                )
            }
            FeatureGuideButton(
                featureTitle = "Simple Reverb",
                onClick = { showGuide = true },
                testTag = "btn_feature_guide_fx_reverb"
            )
            AnimatedVisibility(visible = alwaysExpanded || reverbEnabled) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AccessibleEffectSlider(
                        title = "Room Size / Space",
                        value = reverbRoomSize,
                        onValueChange = onReverbRoomSizeChange,
                        valueRange = 0.1f..0.95f,
                        step = 0.05f,
                        displayValue = "${(reverbRoomSize * 100).toInt()}%",
                        spokenDescription = "${(reverbRoomSize * 100).toInt()} percent room size",
                        testTag = "slider_reverb_room"
                    )
                    AccessibleEffectSlider(
                        title = "Reverb Damping",
                        value = reverbDamping,
                        onValueChange = onReverbDampingChange,
                        valueRange = 0.1f..0.8f,
                        step = 0.05f,
                        displayValue = "${(reverbDamping * 100).toInt()}%",
                        spokenDescription = "${(reverbDamping * 100).toInt()} percent damping",
                        testTag = "slider_reverb_damping"
                    )
                    AccessibleEffectSlider(
                        title = "Reverb Wet Mix",
                        value = reverbMix,
                        onValueChange = onReverbMixChange,
                        valueRange = 0.1f..0.9f,
                        step = 0.05f,
                        displayValue = "${(reverbMix * 100).toInt()}%",
                        spokenDescription = "${(reverbMix * 100).toInt()} percent reverb mix",
                        testTag = "slider_reverb_mix"
                    )
                    if (onPreviewSingleEffect != null) {
                        Spacer(Modifier.height(2.dp))
                        OutlinedButton(
                            onClick = {
                                AccessibilityHelper.announceAction(view, message = if (isPreviewPlaying) "Stopping Reverb Preview" else "Playing Reverb Preview")
                                onPreviewSingleEffect()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_preview_single_effect_reverb")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = if (isPreviewPlaying) "Stop Reverb Acoustic Space Preview" else "Play Reverb Acoustic Space Preview"
                                }
                        ) {
                            Text(if (isPreviewPlaying) "Stop Preview" else "Play Preview", fontWeight = FontWeight.Bold)
                        }
                    }
                    EffectPresetDropdown(
                        effectId = "reverb",
                        effectTitle = "Reverb",
                        currentValues = ReverbParams(reverbRoomSize, reverbDamping, reverbMix),
                        presets = EffectPanelPresetsCatalog.reverbPresets,
                        defaultOption = EffectPanelPresetsCatalog.reverbDefault,
                        valuesEqual = { a, b ->
                            EffectPresetResolver.approxEqual(a.roomSize, b.roomSize) &&
                                EffectPresetResolver.approxEqual(a.damping, b.damping) &&
                                EffectPresetResolver.approxEqual(a.mix, b.mix)
                        },
                        onApplyPreset = { preset ->
                            onReverbRoomSizeChange(preset.roomSize)
                            onReverbDampingChange(preset.damping)
                            onReverbMixChange(preset.mix)
                        }
                    )
                    OutlinedButton(
                        onClick = {
                            val preset = EffectPanelPresetsCatalog.reverbDefault.values
                            onReverbRoomSizeChange(preset.roomSize)
                            onReverbDampingChange(preset.damping)
                            onReverbMixChange(preset.mix)
                            AccessibilityHelper.announceAction(view, message = "Reverb reset to its defaults.")
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_reset_reverb")
                    ) { Text("Reset sliders", fontWeight = FontWeight.Bold) }
                    if (onApplySingleEffect != null) {
                        Spacer(Modifier.height(2.dp))
                        Button(
                            onClick = {
                                if (!reverbEnabled) {
                                    AccessibilityHelper.announceAction(view, message = "Reverb is off, so nothing was applied.")
                                } else if (applied) {
                                    AccessibilityHelper.announceAction(view, message = "Reverb is already applied. Change a setting to apply it again.")
                                } else {
                                    AccessibilityHelper.announceAction(view, message = "Applying Reverb")
                                    onApplySingleEffect()
                                    applied = true
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_apply_single_effect_reverb")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Apply Reverb Acoustic Space"
                                }
                        ) {
                            Text("Apply Simple Reverb", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
    if (showGuide) {
        SingleFeatureGuideDialog(
            topic = FeatureGuideTopic.AUDIO_EFFECT_REVERB,
            onDismiss = { showGuide = false }
        )
    }
}

@Composable
fun CompressorEffectCard(
    settings: StudioFxSettings,
    onSettingsChanged: (StudioFxSettings) -> Unit,
    alwaysExpanded: Boolean = false,
    onApplySingleEffect: (() -> Unit)? = null,
    onPreviewSingleEffect: (() -> Unit)? = null,
    isPreviewPlaying: Boolean = false,
    modifier: Modifier = Modifier
) {
    var applied by remember(settings) { mutableStateOf(false) }
    val isHighContrast = LocalHighContrast.current
    val view = LocalView.current
    var showGuide by remember { mutableStateOf(false) }
    Card(
        colors = CardDefaults.cardColors(containerColor = if (isHighContrast) Color(0xFF141414) else MaterialTheme.colorScheme.surfaceVariant),
        modifier = modifier.fillMaxWidth().testTag("card_single_fx_compressor")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .accessibleToggleRow(
                        view,
                        "Simple Compressor",
                        settings.compressorEnabled,
                        "Studio Master peak leveling and punch"
                    ) { onSettingsChanged(settings.copy(compressorEnabled = it)) },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Simple Compressor", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text("Studio Master peak leveling & punch", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = settings.compressorEnabled,
                    onCheckedChange = { checked ->
                        AccessibilityHelper.announceAction(
                            view,
                            message = if (checked) "The compressor on. Press Apply Dynamics Compressor to hear it." else "The compressor off."
                        )
                        onSettingsChanged(settings.copy(compressorEnabled = checked))
                    },
                    modifier = Modifier
                        .testTag("switch_compressor_enabled")
                        .semantics {
                            stateDescription = if (settings.compressorEnabled) "On" else "Off"
                            contentDescription = "Dynamics Compressor switch"
                        }
                )
            }
            FeatureGuideButton(
                featureTitle = "Simple Compressor",
                onClick = { showGuide = true },
                testTag = "btn_feature_guide_fx_compressor"
            )

            AnimatedVisibility(visible = alwaysExpanded || settings.compressorEnabled) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AccessibleEffectSlider(
                        title = "Threshold",
                        value = settings.compressorThresholdDb,
                        onValueChange = { onSettingsChanged(settings.copy(compressorThresholdDb = it)) },
                        valueRange = -30f..0f,
                        step = 1f,
                        displayValue = "%.0f dB".format(settings.compressorThresholdDb),
                        spokenDescription = "%.0f decibels compression threshold".format(settings.compressorThresholdDb),
                        testTag = "slider_compressor_thresh"
                    )
                    AccessibleEffectSlider(
                        title = "Compression Ratio",
                        value = settings.compressorRatio,
                        onValueChange = { onSettingsChanged(settings.copy(compressorRatio = it)) },
                        valueRange = 1.5f..10.0f,
                        step = 0.5f,
                        displayValue = "%.1f : 1".format(settings.compressorRatio),
                        spokenDescription = "%.1f to 1 compression ratio".format(settings.compressorRatio),
                        testTag = "slider_compressor_ratio"
                    )
                    AccessibleEffectSlider(
                        title = "Makeup Gain",
                        value = settings.compressorMakeupGainDb,
                        onValueChange = { onSettingsChanged(settings.copy(compressorMakeupGainDb = it)) },
                        valueRange = 0f..12.0f,
                        step = 0.5f,
                        displayValue = "+%.1f dB".format(settings.compressorMakeupGainDb),
                        spokenDescription = "Plus %.1f decibels makeup gain".format(settings.compressorMakeupGainDb),
                        testTag = "slider_compressor_makeup"
                    )
                    if (onPreviewSingleEffect != null) {
                        OutlinedButton(
                            onClick = {
                                AccessibilityHelper.announceAction(view, message = if (isPreviewPlaying) "Stopping Dynamics Compressor Preview" else "Playing Dynamics Compressor Preview")
                                onPreviewSingleEffect()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_preview_single_effect_compressor")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = if (isPreviewPlaying) "Stop Dynamics Compressor Preview" else "Play Dynamics Compressor Preview"
                                }
                        ) {
                            Text(if (isPreviewPlaying) "Stop Preview" else "Play Preview", fontWeight = FontWeight.Bold)
                        }
                    }
                    EffectPresetDropdown(
                        effectId = "compressor",
                        effectTitle = "Compressor",
                        currentValues = CompressorParams(
                            settings.compressorThresholdDb,
                            settings.compressorRatio,
                            settings.compressorMakeupGainDb
                        ),
                        presets = EffectPanelPresetsCatalog.compressorPresets,
                        defaultOption = EffectPanelPresetsCatalog.compressorDefault,
                        valuesEqual = { a, b ->
                            EffectPresetResolver.approxEqual(a.thresholdDb, b.thresholdDb, 0.2f) &&
                                EffectPresetResolver.approxEqual(a.ratio, b.ratio, 0.1f) &&
                                EffectPresetResolver.approxEqual(a.makeupGainDb, b.makeupGainDb, 0.1f)
                        },
                        onApplyPreset = { preset ->
                            onSettingsChanged(
                                settings.copy(
                                    compressorThresholdDb = preset.thresholdDb,
                                    compressorRatio = preset.ratio,
                                    compressorMakeupGainDb = preset.makeupGainDb
                                )
                            )
                        }
                    )
                    OutlinedButton(
                        onClick = {
                            val preset = EffectPanelPresetsCatalog.compressorDefault.values
                            onSettingsChanged(
                                settings.copy(
                                    compressorThresholdDb = preset.thresholdDb,
                                    compressorRatio = preset.ratio,
                                    compressorMakeupGainDb = preset.makeupGainDb
                                )
                            )
                            AccessibilityHelper.announceAction(view, message = "Compressor reset to its defaults.")
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_reset_compressor")
                    ) { Text("Reset sliders", fontWeight = FontWeight.Bold) }
                    if (onApplySingleEffect != null) {
                        Button(
                            onClick = {
                                if (!settings.compressorEnabled) {
                                    AccessibilityHelper.announceAction(view, message = "The compressor is off, so nothing was applied.")
                                } else if (applied) {
                                    AccessibilityHelper.announceAction(view, message = "The compressor is already applied. Change a setting to apply it again.")
                                } else {
                                    AccessibilityHelper.announceAction(view, message = "Applying Dynamics Compressor")
                                    onApplySingleEffect()
                                    applied = true
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_apply_single_effect_compressor")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Apply Dynamics Compressor"
                                }
                        ) {
                            Text("Apply Dynamics Compressor", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
    if (showGuide) {
        SingleFeatureGuideDialog(
            topic = FeatureGuideTopic.AUDIO_EFFECT_COMPRESSOR,
            onDismiss = { showGuide = false }
        )
    }
}

@Composable
fun PeakLimiterEffectCard(
    settings: StudioFxSettings,
    onSettingsChanged: (StudioFxSettings) -> Unit,
    alwaysExpanded: Boolean = false,
    onApplySingleEffect: (() -> Unit)? = null,
    onPreviewSingleEffect: (() -> Unit)? = null,
    isPreviewPlaying: Boolean = false,
    modifier: Modifier = Modifier
) {
    var applied by remember(settings) { mutableStateOf(false) }
    val isHighContrast = LocalHighContrast.current
    val view = LocalView.current
    var showGuide by remember { mutableStateOf(false) }
    Card(
        colors = CardDefaults.cardColors(containerColor = if (isHighContrast) Color(0xFF141414) else MaterialTheme.colorScheme.surfaceVariant),
        modifier = modifier.fillMaxWidth().testTag("card_single_fx_peak_limiter")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .accessibleToggleRow(
                        view,
                        "Anti-Clip Limiter",
                        settings.peakLimiterEnabled,
                        "Prevents digital clipping with brickwall ceiling"
                    ) { onSettingsChanged(settings.copy(peakLimiterEnabled = it)) },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Anti-Clip Limiter", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text("Prevents digital clipping with brickwall ceiling", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = settings.peakLimiterEnabled,
                    onCheckedChange = { checked ->
                        AccessibilityHelper.announceAction(
                            view,
                            message = if (checked) "The limiter on. Press Apply Peak Limiter to hear it." else "The limiter off."
                        )
                        onSettingsChanged(settings.copy(peakLimiterEnabled = checked))
                    },
                    modifier = Modifier
                        .testTag("switch_limiter_enabled")
                        .semantics {
                            stateDescription = if (settings.peakLimiterEnabled) "On" else "Off"
                            contentDescription = "Anti-Clip Limiter switch"
                        }
                )
            }
            FeatureGuideButton(
                featureTitle = "Anti-Clip Limiter",
                onClick = { showGuide = true },
                testTag = "btn_feature_guide_fx_peak_limiter"
            )

            AnimatedVisibility(visible = alwaysExpanded || settings.peakLimiterEnabled) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AccessibleEffectSlider(
                        title = "Limiting Ceiling (dBFS)",
                        value = settings.peakLimiterCeilingDb,
                        onValueChange = { onSettingsChanged(settings.copy(peakLimiterCeilingDb = it)) },
                        valueRange = -12.0f..-0.1f,
                        step = 0.1f,
                        displayValue = "%.1f dBFS".format(settings.peakLimiterCeilingDb),
                        spokenDescription = "%.1f decibels full scale peak limiter ceiling".format(settings.peakLimiterCeilingDb),
                        testTag = "slider_limiter_ceiling"
                    )
                    if (onPreviewSingleEffect != null) {
                        OutlinedButton(
                            onClick = {
                                AccessibilityHelper.announceAction(view, message = if (isPreviewPlaying) "Stopping Peak Limiter Preview" else "Playing Peak Limiter Preview")
                                onPreviewSingleEffect()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_preview_single_effect_peak_limiter")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = if (isPreviewPlaying) "Stop Peak Limiter Preview" else "Play Peak Limiter Preview"
                                }
                        ) {
                            Text(if (isPreviewPlaying) "Stop Preview" else "Play Preview", fontWeight = FontWeight.Bold)
                        }
                    }
                    EffectPresetDropdown(
                        effectId = "peak_limiter",
                        effectTitle = "Anti-Clip Limiter",
                        currentValues = settings.peakLimiterCeilingDb,
                        presets = EffectPanelPresetsCatalog.peakLimiterPresets,
                        defaultOption = EffectPanelPresetsCatalog.peakLimiterDefault,
                        valuesEqual = { a, b -> EffectPresetResolver.approxEqual(a, b, 0.05f) },
                        onApplyPreset = { preset ->
                            onSettingsChanged(settings.copy(peakLimiterCeilingDb = preset))
                        }
                    )
                    OutlinedButton(
                        onClick = {
                            val preset = EffectPanelPresetsCatalog.peakLimiterDefault.values
                            onSettingsChanged(settings.copy(peakLimiterCeilingDb = preset))
                            AccessibilityHelper.announceAction(view, message = "Anti-Clip Limiter reset to its defaults.")
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_reset_peak_limiter")
                    ) { Text("Reset sliders", fontWeight = FontWeight.Bold) }
                    if (onApplySingleEffect != null) {
                        Button(
                            onClick = {
                                if (!settings.peakLimiterEnabled) {
                                    AccessibilityHelper.announceAction(view, message = "The limiter is off, so nothing was applied.")
                                } else if (applied) {
                                    AccessibilityHelper.announceAction(view, message = "The limiter is already applied. Change a setting to apply it again.")
                                } else {
                                    AccessibilityHelper.announceAction(view, message = "Applying Peak Limiter")
                                    onApplySingleEffect()
                                    applied = true
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_apply_single_effect_peak_limiter")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Apply Peak Limiter"
                                }
                        ) {
                            Text("Apply Peak Limiter", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
    if (showGuide) {
        SingleFeatureGuideDialog(
            topic = FeatureGuideTopic.AUDIO_EFFECT_PEAK_LIMITER,
            onDismiss = { showGuide = false }
        )
    }
}

@Composable
fun FlangerEffectCard(
    settings: StudioFxSettings,
    onSettingsChanged: (StudioFxSettings) -> Unit,
    alwaysExpanded: Boolean = false,
    onApplySingleEffect: (() -> Unit)? = null,
    onPreviewSingleEffect: (() -> Unit)? = null,
    isPreviewPlaying: Boolean = false,
    modifier: Modifier = Modifier
) {
    var applied by remember(settings) { mutableStateOf(false) }
    val isHighContrast = LocalHighContrast.current
    val view = LocalView.current
    var showGuide by remember { mutableStateOf(false) }
    Card(
        colors = CardDefaults.cardColors(containerColor = if (isHighContrast) Color(0xFF141414) else MaterialTheme.colorScheme.surfaceVariant),
        modifier = modifier.fillMaxWidth().testTag("card_single_fx_flanger")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .accessibleToggleRow(
                        view,
                        "Flanger",
                        settings.flangerEnabled,
                        "Sweeping jet comb filter effect"
                    ) { onSettingsChanged(settings.copy(flangerEnabled = it)) },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Flanger", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text("Sweeping jet comb filter effect", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = settings.flangerEnabled,
                    onCheckedChange = { checked ->
                        AccessibilityHelper.announceAction(
                            view,
                            message = if (checked) "The flanger on. Press Apply Flanger to hear it." else "The flanger off."
                        )
                        onSettingsChanged(settings.copy(flangerEnabled = checked))
                    },
                    modifier = Modifier
                        .testTag("switch_flanger_enabled")
                        .semantics {
                            stateDescription = if (settings.flangerEnabled) "On" else "Off"
                            contentDescription = "Flanger switch"
                        }
                )
            }
            FeatureGuideButton(
                featureTitle = "Flanger",
                onClick = { showGuide = true },
                testTag = "btn_feature_guide_fx_flanger"
            )

            AnimatedVisibility(visible = alwaysExpanded || settings.flangerEnabled) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AccessibleEffectSlider(
                        title = "Sweep Rate",
                        value = settings.flangerRateHz,
                        onValueChange = { onSettingsChanged(settings.copy(flangerRateHz = it)) },
                        valueRange = 0.1f..3.0f,
                        step = 0.1f,
                        displayValue = "%.1f Hz".format(settings.flangerRateHz),
                        spokenDescription = "%.1f Hertz flanger sweep rate".format(settings.flangerRateHz),
                        testTag = "slider_flanger_rate"
                    )
                    AccessibleEffectSlider(
                        title = "Sweep Depth",
                        value = settings.flangerDepthMs,
                        onValueChange = { onSettingsChanged(settings.copy(flangerDepthMs = it)) },
                        valueRange = 1.0f..10.0f,
                        step = 0.5f,
                        displayValue = "%.1f ms".format(settings.flangerDepthMs),
                        spokenDescription = "%.1f milliseconds sweep depth".format(settings.flangerDepthMs),
                        testTag = "slider_flanger_depth"
                    )
                    AccessibleEffectSlider(
                        title = "Feedback Resonator",
                        value = settings.flangerFeedback,
                        onValueChange = { onSettingsChanged(settings.copy(flangerFeedback = it)) },
                        valueRange = 0.1f..0.85f,
                        step = 0.05f,
                        displayValue = "${(settings.flangerFeedback * 100).toInt()}%",
                        spokenDescription = "${(settings.flangerFeedback * 100).toInt()} percent feedback",
                        testTag = "slider_flanger_feedback"
                    )
                    AccessibleEffectSlider(
                        title = "Flanger Mix",
                        value = settings.flangerMix,
                        onValueChange = { onSettingsChanged(settings.copy(flangerMix = it)) },
                        valueRange = 0.1f..0.9f,
                        step = 0.05f,
                        displayValue = "${(settings.flangerMix * 100).toInt()}%",
                        spokenDescription = "${(settings.flangerMix * 100).toInt()} percent mix",
                        testTag = "slider_flanger_mix"
                    )
                    if (onPreviewSingleEffect != null) {
                        OutlinedButton(
                            onClick = {
                                AccessibilityHelper.announceAction(view, message = if (isPreviewPlaying) "Stopping Flanger Preview" else "Playing Flanger Preview")
                                onPreviewSingleEffect()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_preview_single_effect_flanger")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = if (isPreviewPlaying) "Stop Flanger Preview" else "Play Flanger Preview"
                                }
                        ) {
                            Text(if (isPreviewPlaying) "Stop Preview" else "Play Preview", fontWeight = FontWeight.Bold)
                        }
                    }
                    EffectPresetDropdown(
                        effectId = "flanger",
                        effectTitle = "Flanger",
                        currentValues = FlangerParams(
                            settings.flangerRateHz,
                            settings.flangerDepthMs,
                            settings.flangerFeedback,
                            settings.flangerMix
                        ),
                        presets = EffectPanelPresetsCatalog.flangerPresets,
                        defaultOption = EffectPanelPresetsCatalog.flangerDefault,
                        valuesEqual = { a, b ->
                            EffectPresetResolver.approxEqual(a.rateHz, b.rateHz, 0.05f) &&
                                EffectPresetResolver.approxEqual(a.depthMs, b.depthMs, 0.15f) &&
                                EffectPresetResolver.approxEqual(a.feedback, b.feedback) &&
                                EffectPresetResolver.approxEqual(a.mix, b.mix)
                        },
                        onApplyPreset = { preset ->
                            onSettingsChanged(
                                settings.copy(
                                    flangerRateHz = preset.rateHz,
                                    flangerDepthMs = preset.depthMs,
                                    flangerFeedback = preset.feedback,
                                    flangerMix = preset.mix
                                )
                            )
                        }
                    )
                    OutlinedButton(
                        onClick = {
                            val preset = EffectPanelPresetsCatalog.flangerDefault.values
                            onSettingsChanged(
                                settings.copy(
                                    flangerRateHz = preset.rateHz,
                                    flangerDepthMs = preset.depthMs,
                                    flangerFeedback = preset.feedback,
                                    flangerMix = preset.mix
                                )
                            )
                            AccessibilityHelper.announceAction(view, message = "Flanger reset to its defaults.")
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_reset_flanger")
                    ) { Text("Reset sliders", fontWeight = FontWeight.Bold) }
                    if (onApplySingleEffect != null) {
                        Button(
                            onClick = {
                                if (!settings.flangerEnabled) {
                                    AccessibilityHelper.announceAction(view, message = "The flanger is off, so nothing was applied.")
                                } else if (applied) {
                                    AccessibilityHelper.announceAction(view, message = "The flanger is already applied. Change a setting to apply it again.")
                                } else {
                                    AccessibilityHelper.announceAction(view, message = "Applying Flanger")
                                    onApplySingleEffect()
                                    applied = true
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_apply_single_effect_flanger")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Apply Flanger"
                                }
                        ) {
                            Text("Apply Flanger", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
    if (showGuide) {
        SingleFeatureGuideDialog(
            topic = FeatureGuideTopic.AUDIO_EFFECT_FLANGER,
            onDismiss = { showGuide = false }
        )
    }
}

@Composable
fun ChorusEffectCard(
    settings: StudioFxSettings,
    onSettingsChanged: (StudioFxSettings) -> Unit,
    alwaysExpanded: Boolean = false,
    onApplySingleEffect: (() -> Unit)? = null,
    onPreviewSingleEffect: (() -> Unit)? = null,
    isPreviewPlaying: Boolean = false,
    modifier: Modifier = Modifier
) {
    var applied by remember(settings) { mutableStateOf(false) }
    val isHighContrast = LocalHighContrast.current
    val view = LocalView.current
    var showGuide by remember { mutableStateOf(false) }
    Card(
        colors = CardDefaults.cardColors(containerColor = if (isHighContrast) Color(0xFF141414) else MaterialTheme.colorScheme.surfaceVariant),
        modifier = modifier.fillMaxWidth().testTag("card_single_fx_chorus")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .accessibleToggleRow(
                        view,
                        "Chorus Multi-Voice",
                        settings.chorusEnabled,
                        "Rich stereo vocal and acoustic doubling"
                    ) { onSettingsChanged(settings.copy(chorusEnabled = it)) },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Chorus (Multi-Voice)", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text("Rich stereo vocal & acoustic doubling", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = settings.chorusEnabled,
                    onCheckedChange = { checked ->
                        AccessibilityHelper.announceAction(
                            view,
                            message = if (checked) "The chorus on. Press Apply Chorus Multi-Voice to hear it." else "The chorus off."
                        )
                        onSettingsChanged(settings.copy(chorusEnabled = checked))
                    },
                    modifier = Modifier
                        .testTag("switch_chorus_enabled")
                        .semantics {
                            stateDescription = if (settings.chorusEnabled) "On" else "Off"
                            contentDescription = "Chorus Multi-Voice switch"
                        }
                )
            }
            FeatureGuideButton(
                featureTitle = "Chorus (Multi-Voice)",
                onClick = { showGuide = true },
                testTag = "btn_feature_guide_fx_chorus"
            )

            AnimatedVisibility(visible = alwaysExpanded || settings.chorusEnabled) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AccessibleEffectSlider(
                        title = "Chorus Speed",
                        value = settings.chorusRateHz,
                        onValueChange = { onSettingsChanged(settings.copy(chorusRateHz = it)) },
                        valueRange = 0.2f..4.0f,
                        step = 0.1f,
                        displayValue = "%.1f Hz".format(settings.chorusRateHz),
                        spokenDescription = "%.1f Hertz chorus rate".format(settings.chorusRateHz),
                        testTag = "slider_chorus_rate"
                    )
                    AccessibleEffectSlider(
                        title = "Chorus Depth",
                        value = settings.chorusDepthMs,
                        onValueChange = { onSettingsChanged(settings.copy(chorusDepthMs = it)) },
                        valueRange = 2.0f..14.0f,
                        step = 0.5f,
                        displayValue = "%.1f ms".format(settings.chorusDepthMs),
                        spokenDescription = "%.1f milliseconds chorus depth".format(settings.chorusDepthMs),
                        testTag = "slider_chorus_depth"
                    )
                    AccessibleEffectSlider(
                        title = "Chorus Mix",
                        value = settings.chorusMix,
                        onValueChange = { onSettingsChanged(settings.copy(chorusMix = it)) },
                        valueRange = 0.1f..0.9f,
                        step = 0.05f,
                        displayValue = "${(settings.chorusMix * 100).toInt()}%",
                        spokenDescription = "${(settings.chorusMix * 100).toInt()} percent mix",
                        testTag = "slider_chorus_mix"
                    )
                    if (onPreviewSingleEffect != null) {
                        OutlinedButton(
                            onClick = {
                                AccessibilityHelper.announceAction(view, message = if (isPreviewPlaying) "Stopping Chorus Preview" else "Playing Chorus Preview")
                                onPreviewSingleEffect()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_preview_single_effect_chorus")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = if (isPreviewPlaying) "Stop Chorus Multi-Voice Preview" else "Play Chorus Multi-Voice Preview"
                                }
                        ) {
                            Text(if (isPreviewPlaying) "Stop Preview" else "Play Preview", fontWeight = FontWeight.Bold)
                        }
                    }
                    EffectPresetDropdown(
                        effectId = "chorus",
                        effectTitle = "Chorus",
                        currentValues = ChorusParams(
                            settings.chorusRateHz,
                            settings.chorusDepthMs,
                            settings.chorusMix
                        ),
                        presets = EffectPanelPresetsCatalog.chorusPresets,
                        defaultOption = EffectPanelPresetsCatalog.chorusDefault,
                        valuesEqual = { a, b ->
                            EffectPresetResolver.approxEqual(a.rateHz, b.rateHz, 0.05f) &&
                                EffectPresetResolver.approxEqual(a.depthMs, b.depthMs, 0.25f) &&
                                EffectPresetResolver.approxEqual(a.mix, b.mix)
                        },
                        onApplyPreset = { preset ->
                            onSettingsChanged(
                                settings.copy(
                                    chorusRateHz = preset.rateHz,
                                    chorusDepthMs = preset.depthMs,
                                    chorusMix = preset.mix
                                )
                            )
                        }
                    )
                    OutlinedButton(
                        onClick = {
                            val preset = EffectPanelPresetsCatalog.chorusDefault.values
                            onSettingsChanged(
                                settings.copy(
                                    chorusRateHz = preset.rateHz,
                                    chorusDepthMs = preset.depthMs,
                                    chorusMix = preset.mix
                                )
                            )
                            AccessibilityHelper.announceAction(view, message = "Chorus reset to its defaults.")
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_reset_chorus")
                    ) { Text("Reset sliders", fontWeight = FontWeight.Bold) }
                    if (onApplySingleEffect != null) {
                        Button(
                            onClick = {
                                if (!settings.chorusEnabled) {
                                    AccessibilityHelper.announceAction(view, message = "The chorus is off, so nothing was applied.")
                                } else if (applied) {
                                    AccessibilityHelper.announceAction(view, message = "The chorus is already applied. Change a setting to apply it again.")
                                } else {
                                    AccessibilityHelper.announceAction(view, message = "Applying Chorus")
                                    onApplySingleEffect()
                                    applied = true
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_apply_single_effect_chorus")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Apply Chorus Multi-Voice"
                                }
                        ) {
                            Text("Apply Chorus (Multi-Voice)", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
    if (showGuide) {
        SingleFeatureGuideDialog(
            topic = FeatureGuideTopic.AUDIO_EFFECT_CHORUS,
            onDismiss = { showGuide = false }
        )
    }
}

@Composable
fun DistortionEffectCard(
    settings: StudioFxSettings,
    onSettingsChanged: (StudioFxSettings) -> Unit,
    alwaysExpanded: Boolean = false,
    onApplySingleEffect: (() -> Unit)? = null,
    onPreviewSingleEffect: (() -> Unit)? = null,
    isPreviewPlaying: Boolean = false,
    modifier: Modifier = Modifier
) {
    var applied by remember(settings) { mutableStateOf(false) }
    val isHighContrast = LocalHighContrast.current
    val view = LocalView.current
    var showGuide by remember { mutableStateOf(false) }
    Card(
        colors = CardDefaults.cardColors(containerColor = if (isHighContrast) Color(0xFF141414) else MaterialTheme.colorScheme.surfaceVariant),
        modifier = modifier.fillMaxWidth().testTag("card_single_fx_distortion")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .accessibleToggleRow(
                        view,
                        "Overdrive and Distortion",
                        settings.distortionEnabled,
                        "Warm analog saturation and crunch"
                    ) { onSettingsChanged(settings.copy(distortionEnabled = it)) },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Overdrive & Distortion", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text("Warm analog saturation and crunch", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = settings.distortionEnabled,
                    onCheckedChange = { checked ->
                        AccessibilityHelper.announceAction(
                            view,
                            message = if (checked) "The overdrive on. Press Apply Overdrive and Distortion to hear it." else "The overdrive off."
                        )
                        onSettingsChanged(settings.copy(distortionEnabled = checked))
                    },
                    modifier = Modifier
                        .testTag("switch_distortion_enabled")
                        .semantics {
                            stateDescription = if (settings.distortionEnabled) "On" else "Off"
                            contentDescription = "Overdrive and Distortion switch"
                        }
                )
            }
            FeatureGuideButton(
                featureTitle = "Overdrive & Distortion",
                onClick = { showGuide = true },
                testTag = "btn_feature_guide_fx_distortion"
            )

            AnimatedVisibility(visible = alwaysExpanded || settings.distortionEnabled) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AccessibleEffectSlider(
                        title = "Drive Intensity",
                        value = settings.distortionDrive,
                        onValueChange = { onSettingsChanged(settings.copy(distortionDrive = it)) },
                        valueRange = 1.0f..8.0f,
                        step = 0.5f,
                        displayValue = "%.1fx".format(settings.distortionDrive),
                        spokenDescription = "%.1f times drive".format(settings.distortionDrive),
                        testTag = "slider_distortion_drive"
                    )
                    AccessibleEffectSlider(
                        title = "Tone Brightness",
                        value = settings.distortionTone,
                        onValueChange = { onSettingsChanged(settings.copy(distortionTone = it)) },
                        valueRange = 0.2f..0.9f,
                        step = 0.05f,
                        displayValue = "${(settings.distortionTone * 100).toInt()}%",
                        spokenDescription = "${(settings.distortionTone * 100).toInt()} percent tone",
                        testTag = "slider_distortion_tone"
                    )
                    if (onPreviewSingleEffect != null) {
                        OutlinedButton(
                            onClick = {
                                AccessibilityHelper.announceAction(view, message = if (isPreviewPlaying) "Stopping Overdrive and Distortion Preview" else "Playing Overdrive and Distortion Preview")
                                onPreviewSingleEffect()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_preview_single_effect_distortion")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = if (isPreviewPlaying) "Stop Overdrive and Distortion Preview" else "Play Overdrive and Distortion Preview"
                                }
                        ) {
                            Text(if (isPreviewPlaying) "Stop Preview" else "Play Preview", fontWeight = FontWeight.Bold)
                        }
                    }
                    EffectPresetDropdown(
                        effectId = "distortion",
                        effectTitle = "Overdrive & Distortion",
                        currentValues = DistortionParams(settings.distortionDrive, settings.distortionTone),
                        presets = EffectPanelPresetsCatalog.distortionPresets,
                        defaultOption = EffectPanelPresetsCatalog.distortionDefault,
                        valuesEqual = { a, b ->
                            EffectPresetResolver.approxEqual(a.drive, b.drive, 0.2f) &&
                                EffectPresetResolver.approxEqual(a.tone, b.tone)
                        },
                        onApplyPreset = { preset ->
                            onSettingsChanged(
                                settings.copy(
                                    distortionDrive = preset.drive,
                                    distortionTone = preset.tone
                                )
                            )
                        }
                    )
                    OutlinedButton(
                        onClick = {
                            val preset = EffectPanelPresetsCatalog.distortionDefault.values
                            onSettingsChanged(
                                settings.copy(
                                    distortionDrive = preset.drive,
                                    distortionTone = preset.tone
                                )
                            )
                            AccessibilityHelper.announceAction(view, message = "Overdrive & Distortion reset to its defaults.")
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_reset_distortion")
                    ) { Text("Reset sliders", fontWeight = FontWeight.Bold) }
                    if (onApplySingleEffect != null) {
                        Button(
                            onClick = {
                                if (!settings.distortionEnabled) {
                                    AccessibilityHelper.announceAction(view, message = "The overdrive is off, so nothing was applied.")
                                } else if (applied) {
                                    AccessibilityHelper.announceAction(view, message = "The overdrive is already applied. Change a setting to apply it again.")
                                } else {
                                    AccessibilityHelper.announceAction(view, message = "Applying Overdrive and Distortion")
                                    onApplySingleEffect()
                                    applied = true
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_apply_single_effect_distortion")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Apply Overdrive and Distortion"
                                }
                        ) {
                            Text("Apply Overdrive & Distortion", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
    if (showGuide) {
        SingleFeatureGuideDialog(
            topic = FeatureGuideTopic.AUDIO_EFFECT_DISTORTION,
            onDismiss = { showGuide = false }
        )
    }
}

@Composable
fun Eq7BandEffectCard(
    settings: StudioFxSettings,
    onSettingsChanged: (StudioFxSettings) -> Unit,
    alwaysExpanded: Boolean = false,
    onApplySingleEffect: (() -> Unit)? = null,
    onPreviewSingleEffect: (() -> Unit)? = null,
    isPreviewPlaying: Boolean = false,
    modifier: Modifier = Modifier
) {
    var applied by remember(settings) { mutableStateOf(false) }
    val isHighContrast = LocalHighContrast.current
    val view = LocalView.current
    var showGuide by remember { mutableStateOf(false) }
    Card(
        colors = CardDefaults.cardColors(containerColor = if (isHighContrast) Color(0xFF141414) else MaterialTheme.colorScheme.surfaceVariant),
        modifier = modifier.fillMaxWidth().testTag("card_single_fx_eq7band")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .accessibleToggleRow(
                        view,
                        "Graphic EQ, 7 Band",
                        settings.eq7BandEnabled,
                        "Precise frequency carving minus 12 to plus 12 decibels"
                    ) { onSettingsChanged(settings.copy(eq7BandEnabled = it)) },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Graphic EQ, 7 Band", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text("Precise frequency carving (-12 to +12 dB)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = settings.eq7BandEnabled,
                    onCheckedChange = { checked ->
                        AccessibilityHelper.announceAction(
                            view,
                            message = if (checked) "The equalizer on. Press Apply 7-Band Graphic Equalizer to hear it." else "The equalizer off."
                        )
                        onSettingsChanged(settings.copy(eq7BandEnabled = checked))
                    },
                    modifier = Modifier
                        .testTag("switch_eq7band_enabled")
                        .semantics {
                            stateDescription = if (settings.eq7BandEnabled) "On" else "Off"
                            contentDescription = "7-Band Graphic Equalizer switch"
                        }
                )
            }
            FeatureGuideButton(
                featureTitle = "Graphic EQ, 7 Band",
                onClick = { showGuide = true },
                testTag = "btn_feature_guide_fx_eq7band"
            )

            AnimatedVisibility(visible = alwaysExpanded || settings.eq7BandEnabled) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {

                    AccessibleEffectSlider(
                        title = "Sub-Bass (60 Hz)",
                        value = settings.eqBand60Hz,
                        onValueChange = { onSettingsChanged(settings.copy(eqBand60Hz = it)) },
                        valueRange = -12f..12f,
                        step = 1f,
                        displayValue = "%+.0f dB".format(settings.eqBand60Hz),
                        spokenDescription = "%+.0f decibels at 60 Hertz".format(settings.eqBand60Hz),
                        testTag = "slider_eq_60"
                    )
                    AccessibleEffectSlider(
                        title = "Bass Punch (150 Hz)",
                        value = settings.eqBand150Hz,
                        onValueChange = { onSettingsChanged(settings.copy(eqBand150Hz = it)) },
                        valueRange = -12f..12f,
                        step = 1f,
                        displayValue = "%+.0f dB".format(settings.eqBand150Hz),
                        spokenDescription = "%+.0f decibels at 150 Hertz".format(settings.eqBand150Hz),
                        testTag = "slider_eq_150"
                    )
                    AccessibleEffectSlider(
                        title = "Low Mid (400 Hz)",
                        value = settings.eqBand400Hz,
                        onValueChange = { onSettingsChanged(settings.copy(eqBand400Hz = it)) },
                        valueRange = -12f..12f,
                        step = 1f,
                        displayValue = "%+.0f dB".format(settings.eqBand400Hz),
                        spokenDescription = "%+.0f decibels at 400 Hertz".format(settings.eqBand400Hz),
                        testTag = "slider_eq_400"
                    )
                    AccessibleEffectSlider(
                        title = "Mid Presence (1 kHz)",
                        value = settings.eqBand1kHz,
                        onValueChange = { onSettingsChanged(settings.copy(eqBand1kHz = it)) },
                        valueRange = -12f..12f,
                        step = 1f,
                        displayValue = "%+.0f dB".format(settings.eqBand1kHz),
                        spokenDescription = "%+.0f decibels at 1 kiloHertz".format(settings.eqBand1kHz),
                        testTag = "slider_eq_1k"
                    )
                    AccessibleEffectSlider(
                        title = "Upper Mid Clarity (2.5 kHz)",
                        value = settings.eqBand2_5kHz,
                        onValueChange = { onSettingsChanged(settings.copy(eqBand2_5kHz = it)) },
                        valueRange = -12f..12f,
                        step = 1f,
                        displayValue = "%+.0f dB".format(settings.eqBand2_5kHz),
                        spokenDescription = "%+.0f decibels at 2.5 kiloHertz".format(settings.eqBand2_5kHz),
                        testTag = "slider_eq_2_5k"
                    )
                    AccessibleEffectSlider(
                        title = "Presence & Crisp (6 kHz)",
                        value = settings.eqBand6kHz,
                        onValueChange = { onSettingsChanged(settings.copy(eqBand6kHz = it)) },
                        valueRange = -12f..12f,
                        step = 1f,
                        displayValue = "%+.0f dB".format(settings.eqBand6kHz),
                        spokenDescription = "%+.0f decibels at 6 kiloHertz".format(settings.eqBand6kHz),
                        testTag = "slider_eq_6k"
                    )
                    AccessibleEffectSlider(
                        title = "Air & Brilliance (15 kHz)",
                        value = settings.eqBand15kHz,
                        onValueChange = { onSettingsChanged(settings.copy(eqBand15kHz = it)) },
                        valueRange = -12f..12f,
                        step = 1f,
                        displayValue = "%+.0f dB".format(settings.eqBand15kHz),
                        spokenDescription = "%+.0f decibels at 15 kiloHertz".format(settings.eqBand15kHz),
                        testTag = "slider_eq_15k"
                    )
                    if (onPreviewSingleEffect != null) {
                        OutlinedButton(
                            onClick = {
                                AccessibilityHelper.announceAction(view, message = if (isPreviewPlaying) "Stopping 7-Band Graphic Equalizer Preview" else "Playing 7-Band Graphic Equalizer Preview")
                                onPreviewSingleEffect()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_preview_single_effect_eq7band")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = if (isPreviewPlaying) "Stop 7-Band Graphic Equalizer Preview" else "Play 7-Band Graphic Equalizer Preview"
                                }
                        ) {
                            Text(if (isPreviewPlaying) "Stop Preview" else "Play Preview", fontWeight = FontWeight.Bold)
                        }
                    }
                    EffectPresetDropdown(
                        effectId = "eq_7band",
                        effectTitle = "7-Band Equalizer",
                        currentValues = Eq7BandParams(
                            settings.eqBand60Hz,
                            settings.eqBand150Hz,
                            settings.eqBand400Hz,
                            settings.eqBand1kHz,
                            settings.eqBand2_5kHz,
                            settings.eqBand6kHz,
                            settings.eqBand15kHz
                        ),
                        presets = EffectPanelPresetsCatalog.eq7BandPresets,
                        defaultOption = EffectPanelPresetsCatalog.eq7BandDefault,
                        valuesEqual = { a, b ->
                            EffectPresetResolver.approxEqual(a.b60, b.b60, 0.2f) &&
                                EffectPresetResolver.approxEqual(a.b150, b.b150, 0.2f) &&
                                EffectPresetResolver.approxEqual(a.b400, b.b400, 0.2f) &&
                                EffectPresetResolver.approxEqual(a.b1k, b.b1k, 0.2f) &&
                                EffectPresetResolver.approxEqual(a.b2_5k, b.b2_5k, 0.2f) &&
                                EffectPresetResolver.approxEqual(a.b6k, b.b6k, 0.2f) &&
                                EffectPresetResolver.approxEqual(a.b15k, b.b15k, 0.2f)
                        },
                        onApplyPreset = { preset ->
                            onSettingsChanged(
                                settings.copy(
                                    eqBand60Hz = preset.b60,
                                    eqBand150Hz = preset.b150,
                                    eqBand400Hz = preset.b400,
                                    eqBand1kHz = preset.b1k,
                                    eqBand2_5kHz = preset.b2_5k,
                                    eqBand6kHz = preset.b6k,
                                    eqBand15kHz = preset.b15k
                                )
                            )
                        }
                    )
                    OutlinedButton(
                        onClick = {
                            val preset = EffectPanelPresetsCatalog.eq7BandDefault.values
                            onSettingsChanged(
                                settings.copy(
                                    eqBand60Hz = preset.b60,
                                    eqBand150Hz = preset.b150,
                                    eqBand400Hz = preset.b400,
                                    eqBand1kHz = preset.b1k,
                                    eqBand2_5kHz = preset.b2_5k,
                                    eqBand6kHz = preset.b6k,
                                    eqBand15kHz = preset.b15k
                                )
                            )
                            AccessibilityHelper.announceAction(view, message = "7-Band Equalizer reset to its defaults.")
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_reset_eq_7band")
                    ) { Text("Reset sliders", fontWeight = FontWeight.Bold) }
                    if (onApplySingleEffect != null) {
                        Button(
                            onClick = {
                                if (!settings.eq7BandEnabled) {
                                    AccessibilityHelper.announceAction(view, message = "The equalizer is off, so nothing was applied.")
                                } else if (applied) {
                                    AccessibilityHelper.announceAction(view, message = "The equalizer is already applied. Change a setting to apply it again.")
                                } else {
                                    AccessibilityHelper.announceAction(view, message = "Applying 7-Band Graphic Equalizer")
                                    onApplySingleEffect()
                                    applied = true
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_apply_single_effect_eq7band")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Apply 7-Band Graphic Equalizer"
                                }
                        ) {
                            Text("Apply 7-Band Graphic EQ", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
    if (showGuide) {
        SingleFeatureGuideDialog(
            topic = FeatureGuideTopic.AUDIO_EFFECT_EQ_7BAND,
            onDismiss = { showGuide = false }
        )
    }
}

@Composable
fun PitchPolarityEffectCard(
    settings: StudioFxSettings,
    onSettingsChanged: (StudioFxSettings) -> Unit,
    onApplySingleEffect: (() -> Unit)? = null,
    onPreviewSingleEffect: (() -> Unit)? = null,
    isPreviewPlaying: Boolean = false,
    modifier: Modifier = Modifier
) {
    val isHighContrast = LocalHighContrast.current
    val view = LocalView.current
    var pitchExpanded by remember { mutableStateOf(true) }
    var showGuide by remember { mutableStateOf(false) }

    Card(
        colors = CardDefaults.cardColors(containerColor = if (isHighContrast) Color(0xFF141414) else MaterialTheme.colorScheme.surfaceVariant),
        modifier = modifier.fillMaxWidth().testTag("card_single_fx_pitch_polarity")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .accessibleToggleRow(
                        view,
                        "Pitch Shifter and Polarity",
                        pitchExpanded,
                        "Transpose pitch semitones and phase invert"
                    ) { pitchExpanded = it },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Pitch Shifter & Polarity", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text("Transpose pitch semitones & phase invert", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = pitchExpanded,
                    onCheckedChange = { checked ->
                        AccessibilityHelper.announceStateChange(view, "Pitch Shifter and Polarity", checked)
                        pitchExpanded = checked
                    },
                    modifier = Modifier
                        .testTag("switch_pitch_expanded")
                        .semantics {
                            stateDescription = if (pitchExpanded) "On" else "Off"
                            contentDescription = "Pitch Shifter and Polarity switch"
                        }
                )
            }
            FeatureGuideButton(
                featureTitle = "Pitch Shifter & Polarity",
                onClick = { showGuide = true },
                testTag = "btn_feature_guide_fx_pitch_polarity"
            )

            AnimatedVisibility(visible = pitchExpanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {

                    AccessibleEffectSlider(
                        title = "Pitch Semitones",
                        value = settings.pitchShiftSemitones.toFloat(),
                        onValueChange = { onSettingsChanged(settings.copy(pitchShiftSemitones = it.toInt())) },
                        valueRange = -12f..12f,
                        step = 1f,
                        displayValue = "%+d st".format(settings.pitchShiftSemitones),
                        spokenDescription = "%+d semitones pitch shift".format(settings.pitchShiftSemitones),
                        testTag = "slider_pitch_shift"
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .accessibleToggleRow(
                                view,
                                "Invert Phase Polarity",
                                settings.invertPhase,
                                "Flips waveform 180 degrees"
                            ) { onSettingsChanged(settings.copy(invertPhase = it)) },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Invert Phase (Polarity)", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text("Flips waveform 180 degrees", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = settings.invertPhase,
                            onCheckedChange = { checked ->
                                AccessibilityHelper.announceStateChange(view, "Invert Phase Polarity", checked)
                                onSettingsChanged(settings.copy(invertPhase = checked))
                            },
                            modifier = Modifier
                                .testTag("switch_invert_phase")
                                .semantics {
                                    stateDescription = if (settings.invertPhase) "On" else "Off"
                                    contentDescription = "Invert Phase Polarity switch"
                                }
                        )
                    }

                    if (onPreviewSingleEffect != null) {
                        OutlinedButton(
                            onClick = {
                                AccessibilityHelper.announceAction(view, message = if (isPreviewPlaying) "Stopping Pitch and Polarity Preview" else "Playing Pitch and Polarity Preview")
                                onPreviewSingleEffect()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_preview_single_effect_pitch_polarity")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = if (isPreviewPlaying) "Stop Pitch and Polarity Preview" else "Play Pitch and Polarity Preview"
                                }
                        ) {
                            Text(if (isPreviewPlaying) "Stop Preview" else "Play Preview", fontWeight = FontWeight.Bold)
                        }
                    }
                    EffectPresetDropdown(
                        effectId = "pitch_polarity",
                        effectTitle = "Pitch Shifter",
                        currentValues = PitchPolarityParams(settings.pitchShiftSemitones, settings.invertPhase),
                        presets = EffectPanelPresetsCatalog.pitchPolarityPresets,
                        defaultOption = EffectPanelPresetsCatalog.pitchPolarityDefault,
                        valuesEqual = { a, b -> a.semitones == b.semitones && a.invertPhase == b.invertPhase },
                        onApplyPreset = { preset ->
                            onSettingsChanged(
                                settings.copy(
                                    pitchShiftSemitones = preset.semitones,
                                    invertPhase = preset.invertPhase
                                )
                            )
                        }
                    )
                    OutlinedButton(
                        onClick = {
                            val preset = EffectPanelPresetsCatalog.pitchPolarityDefault.values
                            onSettingsChanged(
                                settings.copy(
                                    pitchShiftSemitones = preset.semitones,
                                    invertPhase = preset.invertPhase
                                )
                            )
                            AccessibilityHelper.announceAction(view, message = "Pitch Shifter reset to its defaults.")
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_reset_pitch_polarity")
                    ) { Text("Reset sliders", fontWeight = FontWeight.Bold) }
                    if (onApplySingleEffect != null) {
                        Button(
                            onClick = {
                                AccessibilityHelper.announceAction(view, message = "Applying Pitch and Polarity")
                                onApplySingleEffect()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_apply_single_effect_pitch_polarity")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Apply Pitch and Polarity"
                                }
                        ) {
                            Text("Apply Pitch & Polarity", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
    if (showGuide) {
        SingleFeatureGuideDialog(
            topic = FeatureGuideTopic.AUDIO_EFFECT_PITCH_POLARITY,
            onDismiss = { showGuide = false }
        )
    }
}
