package com.example.ui.components

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.accessibility.AccessibilityHelper
import com.example.accessibility.accessibleChipSemantics
import com.example.accessibility.accessibleToggleRow
import com.example.audio.CuePoint
import com.example.audio.EqPreset
import com.example.audio.SpectralDenoiseParams
import com.example.audio.SpectralNoiseProfile
import com.example.audio.StudioFxSettings
import com.example.ui.theme.LocalHighContrast

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioEffectsRackDialog(
    selectedTabIndex: Int,
    onSelectTabIndex: (Int) -> Unit,
    echoEnabled: Boolean,
    onEchoEnabledChange: (Boolean) -> Unit,
    echoDelayMs: Long,
    onEchoDelayChange: (Long) -> Unit,
    echoFeedback: Float,
    onEchoFeedbackChange: (Float) -> Unit,
    echoMix: Float,
    onEchoMixChange: (Float) -> Unit,
    reverbEnabled: Boolean,
    onReverbEnabledChange: (Boolean) -> Unit,
    reverbRoomSize: Float,
    onReverbRoomSizeChange: (Float) -> Unit,
    reverbDamping: Float,
    onReverbDampingChange: (Float) -> Unit,
    reverbMix: Float,
    onReverbMixChange: (Float) -> Unit,
    noiseReductionEnabled: Boolean,
    onNoiseReductionEnabledChange: (Boolean) -> Unit,
    noiseReductionIntensity: Float,
    onNoiseReductionIntensityChange: (Float) -> Unit,
    denoiseParams: SpectralDenoiseParams = SpectralDenoiseParams.fromLegacyIntensity(noiseReductionIntensity),
    onDenoiseParamsChange: (SpectralDenoiseParams) -> Unit = { p ->
        onNoiseReductionIntensityChange((p.reductionDb / 30f).coerceIn(0.1f, 1f))
    },
    learnedNoiseProfile: SpectralNoiseProfile? = null,
    isPlayingLivePreview: Boolean = false,
    onToggleLivePreview: () -> Unit = {},
    onApplyAdaptiveNoiseReduction: (SpectralDenoiseParams) -> Unit = {},
    noiseGateEnabled: Boolean,
    onNoiseGateEnabledChange: (Boolean) -> Unit,
    noiseGateThreshold: Float,
    onNoiseGateThresholdChange: (Float) -> Unit,
    bassBoost: Float,
    onBassBoostChange: (Float) -> Unit,
    trebleBoost: Float,
    onTrebleBoostChange: (Float) -> Unit,
    selectedEq: EqPreset,
    onSelectEq: (EqPreset) -> Unit,
    speedMultiplier: Float,
    onSpeedMultiplierChange: (Float) -> Unit,
    isReversed: Boolean,
    onReversedChange: (Boolean) -> Unit,
    studioFxSettings: StudioFxSettings,
    onStudioFxSettingsChange: (StudioFxSettings) -> Unit,
    onAudition: () -> Unit,
    onApplyDeClick: () -> Unit,
    onCaptureNoisePrint: (() -> Unit)? = null,
    onClearNoisePrint: (() -> Unit)? = null,
    initialSingleEffect: StudioSingleEffectKey? = null,
    onDismiss: () -> Unit
) {
    val isHighContrast = LocalHighContrast.current
    val view = LocalView.current
    val effectTabs = listOf("Echo & Reverb", "Noise Reduction", "Tone & EQ", "Speed & Reverse", "Studio Pro Rack")
    var selectedSingleEffect by remember(initialSingleEffect) { mutableStateOf(initialSingleEffect) }
    var activeRackGuideTopic by remember { mutableStateOf<FeatureGuideTopic?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BackHandler { onDismiss() }
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 650.dp)
                .testTag("dialog_effects_studio"),
            shape = RoundedCornerShape(20.dp),
            color = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.background,
            border = if (isHighContrast) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
            tonalElevation = 8.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selectedSingleEffect?.title ?: effectTabs[selectedTabIndex.coerceIn(0, 4)],
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Black,
                            color = if (isHighContrast) Color.White else MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.testTag("txt_effects_dialog_title")
                        )
                        Text(
                            text = if (selectedSingleEffect != null) "Individual Effect Control" else "Offline DSP Studio",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Button(
                        onClick = {
                            AccessibilityHelper.announceAction(view, "Auditioning live effects")
                            onAudition()
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("btn_audition_effects")
                            .semantics {
                                role = Role.Button
                                contentDescription = "Audition and apply effects live"
                            }
                    ) {
                        Icon(Icons.Default.Hearing, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Audition", fontWeight = FontWeight.Bold)
                    }

                    Spacer(Modifier.width(4.dp))

                    IconButton(
                        onClick = {
                            AccessibilityHelper.announceAction(view, "Closed Effects Studio")
                            onDismiss()
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("btn_close_effects_dialog")
                            .semantics {
                                role = Role.Button
                                contentDescription = "Close Effects Studio"
                            }
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null)
                    }
                }

                ScrollableTabRow(
                    selectedTabIndex = selectedTabIndex.coerceIn(0, 4),
                    edgePadding = 12.dp,
                    containerColor = if (isHighContrast) Color(0xFF1E1E1E) else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .clip(RoundedCornerShape(10.dp))
                ) {
                    effectTabs.forEachIndexed { idx, title ->
                        val isTabSelected = selectedSingleEffect == null && selectedTabIndex == idx
                        Tab(
                            selected = isTabSelected,
                            onClick = {
                                selectedSingleEffect = null
                                AccessibilityHelper.announceSelection(view, "Effects tab", title)
                                onSelectTabIndex(idx)
                            },
                            modifier = Modifier.semantics {
                                contentDescription = "$title tab. ${if (isTabSelected) "Selected" else "Tap to select"}"
                            },
                            text = { Text(title, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StudioSingleEffectButtonsGrid(
                        selectedEffect = selectedSingleEffect,
                        onSelectEffect = { next ->
                            selectedSingleEffect = next
                            if (next != null) {
                                onSelectTabIndex(next.rackTabIndex)
                            }
                        }
                    )

                    val activeSingleEffect = selectedSingleEffect
                    if (activeSingleEffect != null) {
                        when (activeSingleEffect) {
                            StudioSingleEffectKey.ECHO -> EchoEffectCard(
                                echoEnabled = echoEnabled,
                                onEchoEnabledChange = onEchoEnabledChange,
                                echoDelayMs = echoDelayMs,
                                onEchoDelayChange = onEchoDelayChange,
                                echoFeedback = echoFeedback,
                                onEchoFeedbackChange = onEchoFeedbackChange,
                                echoMix = echoMix,
                                onEchoMixChange = onEchoMixChange,
                                onPreviewSingleEffect = onAudition,
                                isPreviewPlaying = isPlayingLivePreview
                            )
                            StudioSingleEffectKey.REVERB -> ReverbEffectCard(
                                reverbEnabled = reverbEnabled,
                                onReverbEnabledChange = onReverbEnabledChange,
                                reverbRoomSize = reverbRoomSize,
                                onReverbRoomSizeChange = onReverbRoomSizeChange,
                                reverbDamping = reverbDamping,
                                onReverbDampingChange = onReverbDampingChange,
                                reverbMix = reverbMix,
                                onReverbMixChange = onReverbMixChange,
                                onPreviewSingleEffect = onAudition,
                                isPreviewPlaying = isPlayingLivePreview
                            )
                            StudioSingleEffectKey.COMPRESSOR -> CompressorEffectCard(
                                settings = studioFxSettings,
                                onSettingsChanged = onStudioFxSettingsChange,
                                onPreviewSingleEffect = onAudition,
                                isPreviewPlaying = isPlayingLivePreview
                            )
                            StudioSingleEffectKey.PEAK_LIMITER -> PeakLimiterEffectCard(
                                settings = studioFxSettings,
                                onSettingsChanged = onStudioFxSettingsChange,
                                onPreviewSingleEffect = onAudition,
                                isPreviewPlaying = isPlayingLivePreview
                            )
                            StudioSingleEffectKey.FLANGER -> FlangerEffectCard(
                                settings = studioFxSettings,
                                onSettingsChanged = onStudioFxSettingsChange,
                                onPreviewSingleEffect = onAudition,
                                isPreviewPlaying = isPlayingLivePreview
                            )
                            StudioSingleEffectKey.CHORUS -> ChorusEffectCard(
                                settings = studioFxSettings,
                                onSettingsChanged = onStudioFxSettingsChange,
                                onPreviewSingleEffect = onAudition,
                                isPreviewPlaying = isPlayingLivePreview
                            )
                            StudioSingleEffectKey.DISTORTION -> DistortionEffectCard(
                                settings = studioFxSettings,
                                onSettingsChanged = onStudioFxSettingsChange,
                                onPreviewSingleEffect = onAudition,
                                isPreviewPlaying = isPlayingLivePreview
                            )
                            StudioSingleEffectKey.EQ_7_BAND -> Eq7BandEffectCard(
                                settings = studioFxSettings,
                                onSettingsChanged = onStudioFxSettingsChange,
                                onPreviewSingleEffect = onAudition,
                                isPreviewPlaying = isPlayingLivePreview
                            )
                            StudioSingleEffectKey.EQ_10_BAND -> Eq10BandEffectCard(
                                settings = studioFxSettings,
                                onSettingsChanged = onStudioFxSettingsChange,
                                onPreviewSingleEffect = onAudition,
                                isPreviewPlaying = isPlayingLivePreview
                            )
                            StudioSingleEffectKey.PITCH_POLARITY -> PitchPolarityEffectCard(
                                settings = studioFxSettings,
                                onSettingsChanged = onStudioFxSettingsChange,
                                onPreviewSingleEffect = onAudition,
                                isPreviewPlaying = isPlayingLivePreview
                            )
                        }
                    } else when (selectedTabIndex.coerceIn(0, 4)) {
                        0 -> {
                            EchoEffectCard(
                                echoEnabled = echoEnabled,
                                onEchoEnabledChange = onEchoEnabledChange,
                                echoDelayMs = echoDelayMs,
                                onEchoDelayChange = onEchoDelayChange,
                                echoFeedback = echoFeedback,
                                onEchoFeedbackChange = onEchoFeedbackChange,
                                echoMix = echoMix,
                                onEchoMixChange = onEchoMixChange,
                                onPreviewSingleEffect = onAudition,
                                isPreviewPlaying = isPlayingLivePreview
                            )
                            ReverbEffectCard(
                                reverbEnabled = reverbEnabled,
                                onReverbEnabledChange = onReverbEnabledChange,
                                reverbRoomSize = reverbRoomSize,
                                onReverbRoomSizeChange = onReverbRoomSizeChange,
                                reverbDamping = reverbDamping,
                                onReverbDampingChange = onReverbDampingChange,
                                reverbMix = reverbMix,
                                onReverbMixChange = onReverbMixChange,
                                onPreviewSingleEffect = onAudition,
                                isPreviewPlaying = isPlayingLivePreview
                            )
                        }

                        1 -> {
                            AdaptiveNoiseReductionPanel(
                                params = denoiseParams,
                                onParamsChange = { next ->
                                    if (!noiseReductionEnabled) onNoiseReductionEnabledChange(true)
                                    onDenoiseParamsChange(next)
                                },
                                learnedProfile = learnedNoiseProfile,
                                isPlayingLivePreview = isPlayingLivePreview,
                                onToggleLivePreview = onToggleLivePreview,
                                onLearnNoiseProfile = { onCaptureNoisePrint?.invoke() },
                                onClearNoiseProfile = { onClearNoisePrint?.invoke() },
                                onApplyOfflineClean = { onApplyAdaptiveNoiseReduction(denoiseParams) },
                                onApplyDeClick = onApplyDeClick,
                                isEnabled = noiseReductionEnabled,
                                onEnabledChange = onNoiseReductionEnabledChange
                            )

                            Card(
                                colors = CardDefaults.cardColors(containerColor = if (isHighContrast) Color(0xFF141414) else MaterialTheme.colorScheme.surfaceVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .accessibleToggleRow(
                                                label = "Noise Gate",
                                                checked = noiseGateEnabled,
                                                onToggle = { enabled ->
                                                    AccessibilityHelper.announceStateChange(view, "Noise Gate", enabled)
                                                    onNoiseGateEnabledChange(enabled)
                                                }
                                            ),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Noise Gate", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                            Text("Silences room noise during pauses", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Switch(
                                            checked = noiseGateEnabled,
                                            onCheckedChange = { enabled ->
                                                AccessibilityHelper.announceStateChange(view, "Noise Gate", enabled)
                                                onNoiseGateEnabledChange(enabled)
                                            },
                                            modifier = Modifier
                                                .testTag("switch_noise_gate_enabled")
                                                .semantics {
                                                    stateDescription = if (noiseGateEnabled) "On" else "Off"
                                                    contentDescription = "Noise Gate switch"
                                                }
                                        )
                                    }
                                    FeatureGuideButton(
                                        featureTitle = "Noise Gate",
                                        onClick = { activeRackGuideTopic = FeatureGuideTopic.AUDIO_EFFECT_NOISE_GATE },
                                        testTag = "btn_feature_guide_noise_gate"
                                    )
                                    AnimatedVisibility(visible = noiseGateEnabled) {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            EffectPresetDropdown(
                                                effectId = "noise_gate",
                                                effectTitle = "Noise Gate",
                                                currentValues = noiseGateThreshold,
                                                presets = EffectPanelPresetsCatalog.noiseGatePresets,
                                                defaultOption = EffectPanelPresetsCatalog.noiseGateDefault,
                                                valuesEqual = { a, b -> EffectPresetResolver.approxEqual(a, b, 0.008f) },
                                                onApplyPreset = { preset -> onNoiseGateThresholdChange(preset) }
                                            )
                                            AccessibleEffectSlider(
                                                title = "Gate Cutoff Threshold",
                                                value = noiseGateThreshold,
                                                onValueChange = onNoiseGateThresholdChange,
                                                valueRange = 0.02f..0.25f,
                                                step = 0.01f,
                                                displayValue = "${(noiseGateThreshold * 100).toInt()}%",
                                                spokenDescription = "${(noiseGateThreshold * 100).toInt()} percent threshold",
                                                testTag = "slider_noise_gate"
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        2 -> {
                            var toneExpanded by remember { mutableStateOf(true) }
                            Card(
                                colors = CardDefaults.cardColors(containerColor = if (isHighContrast) Color(0xFF141414) else MaterialTheme.colorScheme.surfaceVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .accessibleToggleRow(
                                                label = "Equalizer and Tone Shaping",
                                                checked = toneExpanded,
                                                onToggle = { expanded ->
                                                    toneExpanded = expanded
                                                    AccessibilityHelper.announceStateChange(view, "Equalizer controls", expanded)
                                                }
                                            ),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Equalizer & Tone Shaping", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                            Text("Bass boost, treble boost & voice curves", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Switch(
                                            checked = toneExpanded,
                                            onCheckedChange = { expanded ->
                                                toneExpanded = expanded
                                                AccessibilityHelper.announceStateChange(view, "Equalizer controls", expanded)
                                            },
                                            modifier = Modifier
                                                .testTag("switch_tone_eq_expanded")
                                                .semantics {
                                                    stateDescription = if (toneExpanded) "On" else "Off"
                                                    contentDescription = "Equalizer and Tone Shaping controls switch"
                                                }
                                        )
                                    }
                                    FeatureGuideButton(
                                        featureTitle = "Equalizer & Tone Shaping",
                                        onClick = { activeRackGuideTopic = FeatureGuideTopic.AUDIO_EFFECT_TONE_EQ },
                                        testTag = "btn_feature_guide_tone_eq"
                                    )
                                    AnimatedVisibility(visible = toneExpanded) {
                                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            EffectPresetDropdown(
                                                effectId = "tone_eq",
                                                effectTitle = "Equalizer",
                                                currentValues = ToneEqParams(bassBoost, trebleBoost, selectedEq),
                                                presets = EffectPanelPresetsCatalog.toneEqPresets,
                                                defaultOption = EffectPanelPresetsCatalog.toneEqDefault,
                                                valuesEqual = { a, b ->
                                                    a.eqPreset == b.eqPreset &&
                                                        EffectPresetResolver.approxEqual(a.bassBoost, b.bassBoost) &&
                                                        EffectPresetResolver.approxEqual(a.trebleBoost, b.trebleBoost)
                                                },
                                                onApplyPreset = { preset ->
                                                    onBassBoostChange(preset.bassBoost)
                                                    onTrebleBoostChange(preset.trebleBoost)
                                                    onSelectEq(preset.eqPreset)
                                                }
                                            )
                                            AccessibleEffectSlider(
                                                title = "Warm Bass Boost",
                                                value = bassBoost,
                                                onValueChange = onBassBoostChange,
                                                valueRange = 0f..1.0f,
                                                step = 0.05f,
                                                displayValue = "${(bassBoost * 100).toInt()}%",
                                                spokenDescription = "${(bassBoost * 100).toInt()} percent bass boost",
                                                testTag = "slider_bass_boost"
                                            )
                                            AccessibleEffectSlider(
                                                title = "Crisp Treble Boost",
                                                value = trebleBoost,
                                                onValueChange = onTrebleBoostChange,
                                                valueRange = 0f..1.0f,
                                                step = 0.05f,
                                                displayValue = "${(trebleBoost * 100).toInt()}%",
                                                spokenDescription = "${(trebleBoost * 100).toInt()} percent treble boost",
                                                testTag = "slider_treble_boost"
                                            )
                                            Text("Equalizer Profile:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                EqPreset.values().forEach { eq ->
                                                    val eqSelected = selectedEq == eq
                                                    FilterChip(
                                                        selected = eqSelected,
                                                        onClick = {
                                                            onSelectEq(eq)
                                                            AccessibilityHelper.announceSelection(view, "Equalizer profile", eq.displayName)
                                                        },
                                                        label = { Text(eq.displayName) },
                                                        modifier = Modifier.accessibleChipSemantics(
                                                            description = "${eq.displayName} equalizer profile",
                                                            selected = eqSelected
                                                        )
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        3 -> {
                            var speedExpanded by remember { mutableStateOf(true) }
                            Card(
                                colors = CardDefaults.cardColors(containerColor = if (isHighContrast) Color(0xFF141414) else MaterialTheme.colorScheme.surfaceVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .accessibleToggleRow(
                                                label = "Playback Speed and Reverse",
                                                checked = speedExpanded,
                                                onToggle = { expanded ->
                                                    speedExpanded = expanded
                                                    AccessibilityHelper.announceStateChange(view, "Playback Speed and Reverse controls", expanded)
                                                }
                                            ),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Playback Speed & Reverse", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                            Text("Tempo multiplier and backward playback", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Switch(
                                            checked = speedExpanded,
                                            onCheckedChange = { expanded ->
                                                speedExpanded = expanded
                                                AccessibilityHelper.announceStateChange(view, "Playback Speed and Reverse controls", expanded)
                                            },
                                            modifier = Modifier
                                                .testTag("switch_speed_expanded")
                                                .semantics {
                                                    stateDescription = if (speedExpanded) "On" else "Off"
                                                    contentDescription = "Playback Speed and Reverse controls switch"
                                                }
                                        )
                                    }
                                    FeatureGuideButton(
                                        featureTitle = "Playback Speed & Reverse",
                                        onClick = { activeRackGuideTopic = FeatureGuideTopic.AUDIO_EFFECT_SPEED_REVERSE },
                                        testTag = "btn_feature_guide_speed_reverse"
                                    )
                                    AnimatedVisibility(visible = speedExpanded) {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            EffectPresetDropdown(
                                                effectId = "speed_reverse",
                                                effectTitle = "Speed & Reverse",
                                                currentValues = SpeedReverseParams(speedMultiplier, isReversed),
                                                presets = EffectPanelPresetsCatalog.speedReversePresets,
                                                defaultOption = EffectPanelPresetsCatalog.speedReverseDefault,
                                                valuesEqual = { a, b ->
                                                    a.isReversed == b.isReversed &&
                                                        EffectPresetResolver.approxEqual(a.speedMultiplier, b.speedMultiplier)
                                                },
                                                onApplyPreset = { preset ->
                                                    onSpeedMultiplierChange(preset.speedMultiplier)
                                                    onReversedChange(preset.isReversed)
                                                }
                                            )
                                            AccessibleEffectSlider(
                                                title = "Playback Speed Multiplier",
                                                value = speedMultiplier,
                                                onValueChange = onSpeedMultiplierChange,
                                                valueRange = 0.5f..2.0f,
                                                step = 0.05f,
                                                displayValue = "${"%.2f".format(speedMultiplier)}x",
                                                spokenDescription = "Playback speed ${"%.2f".format(speedMultiplier)} times",
                                                testTag = "slider_speed_multiplier"
                                            )
                                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
                                                    val spdSelected = kotlin.math.abs(speedMultiplier - spd) < 0.02f
                                                    FilterChip(
                                                        selected = spdSelected,
                                                        onClick = {
                                                            onSpeedMultiplierChange(spd)
                                                            AccessibilityHelper.announceSelection(view, "Playback speed", "${spd} times")
                                                        },
                                                        label = { Text("${spd}x") },
                                                        modifier = Modifier.accessibleChipSemantics(
                                                            description = "Playback speed ${spd} times",
                                                            selected = spdSelected
                                                        )
                                                    )
                                                }
                                            }
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .accessibleToggleRow(
                                                        label = "Reverse Audio",
                                                        checked = isReversed,
                                                        onToggle = { enabled ->
                                                            AccessibilityHelper.announceStateChange(view, "Reverse Audio", enabled)
                                                            onReversedChange(enabled)
                                                        }
                                                    )
                                                    .padding(vertical = 6.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column {
                                                    Text("Reverse Audio", fontWeight = FontWeight.Bold)
                                                    Text("Play sound samples backwards", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                                Switch(
                                                    checked = isReversed,
                                                    onCheckedChange = { enabled ->
                                                        AccessibilityHelper.announceStateChange(view, "Reverse Audio", enabled)
                                                        onReversedChange(enabled)
                                                    },
                                                    modifier = Modifier
                                                        .testTag("switch_reverse_audio")
                                                        .semantics {
                                                            stateDescription = if (isReversed) "On" else "Off"
                                                            contentDescription = "Reverse Audio switch"
                                                        }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        4 -> {
                            StudioFxRackSection(
                                settings = studioFxSettings,
                                onSettingsChanged = onStudioFxSettingsChange
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(
                        onClick = {
                            AccessibilityHelper.announceAction(view, "Closed Effects Studio")
                            onDismiss()
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("btn_done_effects_dialog")
                            .semantics {
                                role = Role.Button
                                contentDescription = "Done closing Effects Studio"
                            }
                    ) {
                        Text("Done", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    activeRackGuideTopic?.let { topic ->
        SingleFeatureGuideDialog(
            topic = topic,
            onDismiss = { activeRackGuideTopic = null }
        )
    }
}

enum class VoiceOverSourceChoice {
    ADD_AUDIO_AS_MUSIC,
    ADD_AUDIO_AS_CLIP,
    CLIPBOARD_CLIP
}

data class VoiceOverApplyConfig(
    val sourceChoice: VoiceOverSourceChoice,
    val preset: com.example.audio.AudioEffectsProEngine.VoiceOverPreset,
    val autoDuckEnabled: Boolean,
    val duckFactor: Float,
    val voiceGain: Float,
    val musicVolume: Float,
    val loopMusic: Boolean,
    val syncOffsetMs: Long = 0L,
    /** The Tech Assistant for Blind ducking preset chosen in the dialog, or "" for the app's own settings. */
    val duckPresetId: String = ""
) {
    /** The name that goes into Undo: the ducking preset when one is chosen, otherwise the voice-over preset. */
    val undoLabel: String
        get() = com.example.audio.DuckPresets.byId(duckPresetId)?.displayName ?: preset.displayName
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioVoiceOverDialog(
    hasClipboard: Boolean,
    trimStartMs: Long,
    trimEndMs: Long,
    currentPositionMs: Long,
    mainAudioTitle: String? = null,
    pickedAudioTitle: String? = null,
    pickedAudioDurationMs: Long = 0L,
    isDecodingAudio: Boolean = false,
    isPreviewPlaying: Boolean = false,
    onPreviewVoiceOver: ((VoiceOverApplyConfig) -> Unit)? = null,
    onStopPreview: (() -> Unit)? = null,
    onSelectMainAudio: () -> Unit = {},
    onPickAudioFile: () -> Unit = {},
    onClearPickedAudio: () -> Unit = {},
    onApplyVoiceOver: (VoiceOverApplyConfig) -> Unit,
    onDismiss: () -> Unit
) {
    val view = LocalView.current
    val hasPickedMusic = !pickedAudioTitle.isNullOrBlank()
    var selectedPreset by remember { mutableStateOf(com.example.audio.AudioEffectsProEngine.VoiceOverPreset.TUTORIAL) }
    val sourceChoice = VoiceOverSourceChoice.ADD_AUDIO_AS_MUSIC
    var autoDuckEnabled by remember { mutableStateOf(selectedPreset.autoDuckEnabled) }
    var duckFactor by remember { mutableFloatStateOf(selectedPreset.duckFactor) }
    var voiceGain by remember { mutableFloatStateOf(selectedPreset.voiceGain) }
    var musicVolume by remember { mutableFloatStateOf(selectedPreset.musicVolume) }
    var loopMusic by remember { mutableStateOf(true) }
    var syncOffsetMs by remember { mutableStateOf(0L) }
    var showVoiceOverGuide by remember { mutableStateOf(false) }
    var duckPresetId by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Mic, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Voice Over & Auto-Ducking", fontWeight = FontWeight.Black)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FeatureGuideButton(
                    featureTitle = "Voice Over & Auto-Ducking",
                    onClick = { showVoiceOverGuide = true },
                    testTag = "btn_feature_guide_voice_over"
                )
                // Clean Two-Option Audio & Music Source Card
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Audio & Music Sources", fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleSmall)

                        Text(
                            text = "1. Main Audio: ${mainAudioTitle?.takeIf { it.isNotBlank() } ?: "Current Project"}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.testTag("txt_vo_dialog_main_audio")
                        )
                        OutlinedButton(
                            onClick = {
                                AccessibilityHelper.announceAction(view, "Selecting main audio file for Voice Over")
                                onSelectMainAudio()
                            },
                            enabled = !isDecodingAudio,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("btn_vo_select_audio")
                                .semantics {
                                    role = Role.Button
                                    contentDescription = "Select Audio, main voice track. Current: ${mainAudioTitle?.takeIf { it.isNotBlank() } ?: "Current Project"}"
                                },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("1. Select Audio", fontWeight = FontWeight.Bold)
                        }

                        Text(
                            text = "2. Background Music: ${if (hasPickedMusic) pickedAudioTitle.orEmpty() else "Not selected"}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.testTag("txt_vo_dialog_music")
                        )
                        Button(
                            onClick = {
                                AccessibilityHelper.announceAction(view, "Choosing background music file for Voice Over")
                                onPickAudioFile()
                            },
                            enabled = !isDecodingAudio,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("btn_vo_select_music")
                                .semantics {
                                    role = Role.Button
                                    contentDescription = "Select Music, background music track. Current: ${if (hasPickedMusic) pickedAudioTitle.orEmpty() else "Not selected"}"
                                },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Waves, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = when {
                                    isDecodingAudio -> "Loading Music File..."
                                    hasPickedMusic -> "2. Change Music"
                                    else -> "2. Select Music"
                                },
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (hasPickedMusic) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("vo_picked_file_badge"),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = pickedAudioTitle.orEmpty(),
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "Duration: ${AccessibilityHelper.formatTimeVisual(pickedAudioDurationMs)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        AccessibilityHelper.announceAction(view, "Removed selected music file")
                                        onClearPickedAudio()
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("btn_vo_clear_picked")
                                        .semantics {
                                            role = Role.Button
                                            contentDescription = "Remove selected music file"
                                        }
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = null)
                                }
                            }
                        }
                    }
                }

                // 2. Voice-Over Presets
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Voice-Over Presets", fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleSmall)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        com.example.audio.AudioEffectsProEngine.VoiceOverPreset.values().forEach { preset ->
                            val presetSelected = selectedPreset == preset
                            FilterChip(
                                selected = presetSelected,
                                onClick = {
                                    selectedPreset = preset
                                    voiceGain = preset.voiceGain
                                    musicVolume = preset.musicVolume
                                    duckFactor = preset.duckFactor
                                    autoDuckEnabled = preset.autoDuckEnabled
                                    duckPresetId = ""
                                    AccessibilityHelper.announceSelection(view, "Voice over preset", preset.displayName)
                                },
                                label = { Text(preset.displayName, fontWeight = FontWeight.Bold) },
                                modifier = Modifier
                                    .testTag("chip_vo_preset_${preset.name}")
                                    .accessibleChipSemantics("${preset.displayName} preset", presetSelected)
                            )
                        }
                    }
                    Text(
                        text = "${selectedPreset.displayName}: ${selectedPreset.subtitle}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("vo_preset_subtitle")
                    )
                }

                // 2b. Ducking presets, the same list the Tech Assistant for Blind ducking tool shows
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Ducking Presets", fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "Thirteen settings from the Tech Assistant for Blind ducking tool. Each one sets the music level, the voice level, how far the music drops, how fast it fades and how it finds the voice.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        com.example.audio.DuckPresets.all.forEach { duckPreset ->
                            val duckPresetSelected = duckPresetId == duckPreset.id
                            FilterChip(
                                selected = duckPresetSelected,
                                onClick = {
                                    duckPresetId = duckPreset.id
                                    duckFactor = (duckPreset.duckedPercent / 100f).coerceIn(0.02f, 1f)
                                    musicVolume = (duckPreset.musicPercent / 100f).coerceIn(0.10f, 1f)
                                    voiceGain = (duckPreset.voicePercent / 100f).coerceIn(0.70f, 1.80f)
                                    autoDuckEnabled = true
                                    AccessibilityHelper.announceSelection(view, "Ducking preset", duckPreset.displayName)
                                    AccessibilityHelper.announceAction(
                                        view,
                                        duckPreset.description + " Music at ${duckPreset.musicPercent} percent, dropped to ${duckPreset.duckedPercent} percent while the voice speaks."
                                    )
                                },
                                label = { Text(duckPreset.displayName, fontWeight = FontWeight.Bold) },
                                modifier = Modifier
                                    .testTag("chip_duck_preset_${duckPreset.id}")
                                    .accessibleChipSemantics("${duckPreset.displayName} ducking preset", duckPresetSelected)
                            )
                        }
                    }
                    val chosenDuckPreset = com.example.audio.DuckPresets.byId(duckPresetId)
                    if (chosenDuckPreset != null) {
                        Text(
                            text = "${chosenDuckPreset.displayName}: ${chosenDuckPreset.description} Music at ${chosenDuckPreset.musicPercent} percent, dropped to ${chosenDuckPreset.duckedPercent} percent while the voice speaks.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("duck_preset_subtitle")
                        )
                    }
                }

                // 3. Auto-Ducking Option Switch + Sliders
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .accessibleToggleRow(
                            label = "Auto-Ducking",
                            checked = autoDuckEnabled,
                            onToggle = { enabled ->
                                autoDuckEnabled = enabled
                                AccessibilityHelper.announceStateChange(view, "Auto-Ducking", enabled)
                            }
                        ),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-Ducking", fontWeight = FontWeight.Bold)
                        Text(
                            text = "Automatically lowers music when voice speaks",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = autoDuckEnabled,
                        onCheckedChange = { enabled ->
                            autoDuckEnabled = enabled
                            AccessibilityHelper.announceStateChange(view, "Auto-Ducking", enabled)
                        },
                        modifier = Modifier
                            .testTag("switch_vo_auto_duck")
                            .semantics {
                                stateDescription = if (autoDuckEnabled) "On" else "Off"
                                contentDescription = "Auto-Ducking switch"
                            }
                    )
                }

                if (autoDuckEnabled) {
                    AccessibleEffectSlider(
                        title = "Background Duck Level",
                        value = duckFactor,
                        onValueChange = { duckFactor = it },
                        valueRange = 0.00f..1.00f,
                        step = 0.05f,
                        displayValue = "${(duckFactor * 100).toInt()}%",
                        spokenDescription = "Background volume dipped to ${(duckFactor * 100).toInt()} percent during speech",
                        testTag = "slider_vo_duck_level"
                    )
                }

                AccessibleEffectSlider(
                    title = "Voice Gain",
                    value = voiceGain,
                    onValueChange = { voiceGain = it },
                    valueRange = 0.70f..1.80f,
                    step = 0.05f,
                    displayValue = "${(voiceGain * 100).toInt()}%",
                    spokenDescription = "Voice gain ${(voiceGain * 100).toInt()} percent",
                    testTag = "slider_vo_gain"
                )

                AccessibleEffectSlider(
                    title = "Background Music Volume",
                    value = musicVolume,
                    onValueChange = { musicVolume = it },
                    valueRange = 0.10f..1.00f,
                    step = 0.05f,
                    displayValue = "${(musicVolume * 100).toInt()}%",
                    spokenDescription = "Background music volume ${(musicVolume * 100).toInt()} percent",
                    testTag = "slider_vo_music_vol"
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .accessibleToggleRow(
                            view = view,
                            label = "Repeat Loop, match voice length",
                            checked = loopMusic,
                            summary = "Repeats shorter background music across full audio duration and stops cleanly at the end"
                        ) { enabled ->
                            loopMusic = enabled
                        },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Repeat Loop (Match Voice Length)", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Loops shorter music across full audio duration and stops cleanly at the end",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = loopMusic,
                        onCheckedChange = { enabled ->
                            loopMusic = enabled
                            AccessibilityHelper.announceStateChange(
                                view,
                                "Repeat Loop, matches full audio length and stops cleanly at end",
                                enabled
                            )
                        },
                        modifier = Modifier
                            .testTag("switch_vo_loop_music")
                            .semantics {
                                stateDescription = if (loopMusic) "On" else "Off"
                                contentDescription = "Repeat Loop switch. Repeats shorter music across full audio length and stops cleanly when audio ends."
                            }
                    )
                }

                if (hasPickedMusic) {
                    MixSyncOffsetControl(
                        offsetMs = syncOffsetMs,
                        onOffsetChange = { syncOffsetMs = it },
                        baseStartMs = 0L,
                        title = "Music Sync Timing (Increase / Decrease)"
                    )
                }

                if (hasPickedMusic && onPreviewVoiceOver != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val cfg = VoiceOverApplyConfig(
                                    sourceChoice = sourceChoice,
                                    preset = selectedPreset,
                                    autoDuckEnabled = autoDuckEnabled,
                                    duckFactor = duckFactor,
                                    voiceGain = voiceGain,
                                    musicVolume = musicVolume,
                                    loopMusic = loopMusic,
                                    syncOffsetMs = syncOffsetMs,
                                    duckPresetId = duckPresetId
                                )
                                AccessibilityHelper.announceAction(view, "Playing voiceover audio preview")
                                onPreviewVoiceOver(cfg)
                            },
                            enabled = !isDecodingAudio,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_vo_dialog_preview_play")
                                .semantics {
                                    role = Role.Button
                                    stateDescription = if (isPreviewPlaying) "Playing" else "Stopped"
                                    contentDescription = if (isPreviewPlaying) {
                                        "Replay voiceover audio preview with smooth auto-ducking"
                                    } else {
                                        "Play voiceover audio preview with smooth auto-ducking"
                                    }
                                }
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isPreviewPlaying) "Playing Preview..." else "Play Preview",
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (onStopPreview != null) {
                            OutlinedButton(
                                onClick = {
                                    AccessibilityHelper.announceAction(view, "Stopped voiceover audio preview")
                                    onStopPreview()
                                },
                                enabled = isPreviewPlaying,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_vo_dialog_preview_stop")
                                    .semantics {
                                        role = Role.Button
                                        contentDescription = "Stop voiceover audio preview"
                                    }
                            ) {
                                Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Stop", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                Text(
                    text = if (hasPickedMusic) {
                        "Mixes $pickedAudioTitle behind your audio track with ${if (autoDuckEnabled) "smooth Smart Auto-Ducking" else "steady volume"}."
                    } else {
                        "Tap Select Music above to add background music, or Apply to duck the active selection (${AccessibilityHelper.formatTimeVisual(trimStartMs)} – ${AccessibilityHelper.formatTimeVisual(trimEndMs)})."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    AccessibilityHelper.announceAction(view, "Applying Voice Over")
                    onApplyVoiceOver(
                        VoiceOverApplyConfig(
                            sourceChoice = sourceChoice,
                            preset = selectedPreset,
                            autoDuckEnabled = autoDuckEnabled,
                            duckFactor = duckFactor,
                            voiceGain = voiceGain,
                            musicVolume = musicVolume,
                            loopMusic = loopMusic,
                            syncOffsetMs = syncOffsetMs,
                            duckPresetId = duckPresetId
                        )
                    )
                },
                enabled = !isDecodingAudio,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("btn_confirm_voice_over")
                    .semantics {
                        role = Role.Button
                        contentDescription = "Apply Voice Over"
                    }
            ) {
                Text("Apply Voice Over", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    AccessibilityHelper.announceAction(view, "Cancelled Voice Over")
                    onDismiss()
                },
                modifier = Modifier
                    .height(48.dp)
                    .semantics {
                        role = Role.Button
                        contentDescription = "Cancel Voice Over"
                    }
            ) {
                Text("Cancel")
            }
        }
    )

    if (showVoiceOverGuide) {
        SingleFeatureGuideDialog(
            topic = FeatureGuideTopic.AUDIO_VOICE_OVER,
            onDismiss = { showVoiceOverGuide = false }
        )
    }
}

@Composable
fun StudioCuePointsDialog(
    cuePoints: List<CuePoint>,
    currentMs: Long,
    onDropCue: () -> Unit,
    onJumpPrevCue: () -> Unit,
    onJumpNextCue: () -> Unit,
    onSeekToCue: (CuePoint) -> Unit,
    onDeleteCue: (CuePoint) -> Unit,
    onDismiss: () -> Unit,
    isPlaying: Boolean = false,
    onTogglePlayPause: (() -> Unit)? = null
) {
    val view = LocalView.current
    var showCueGuide by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BackHandler { onDismiss() }
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 580.dp)
                .testTag("dialog_cue_points"),
            shape = RoundedCornerShape(20.dp),
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FeatureGuideButton(
                    featureTitle = "Cue Points & Bookmarks",
                    onClick = { showCueGuide = true },
                    testTag = "btn_feature_guide_cue_points"
                )
                StudioCuePointsSection(
                    cuePoints = cuePoints,
                    currentMs = currentMs,
                    onDropCue = onDropCue,
                    onJumpPrevCue = onJumpPrevCue,
                    onJumpNextCue = onJumpNextCue,
                    onSeekToCue = onSeekToCue,
                    onDeleteCue = onDeleteCue,
                    isPlaying = isPlaying,
                    onTogglePlayPause = onTogglePlayPause
                )
                Button(
                    onClick = {
                        AccessibilityHelper.announceAction(view, "Closed Cue Points")
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("btn_close_cues_dialog")
                        .semantics {
                            role = Role.Button
                            contentDescription = "Done closing Cue Points"
                        }
                ) {
                    Text("Done", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showCueGuide) {
        SingleFeatureGuideDialog(
            topic = FeatureGuideTopic.AUDIO_CUE_POINTS,
            onDismiss = { showCueGuide = false }
        )
    }
}

