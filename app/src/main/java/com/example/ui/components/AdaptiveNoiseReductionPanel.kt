package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.accessibility.AccessibilityHelper
import com.example.accessibility.accessibleChipSemantics
import com.example.accessibility.accessibleToggleRow
import com.example.audio.ExpanderBand
import com.example.audio.MultiBandExpander
import com.example.audio.PodcastStrength
import com.example.audio.SpectralDenoiseParams
import com.example.audio.SpectralNoiseProfile
import com.example.ui.theme.LocalHighContrast
import kotlin.math.abs
import kotlin.math.roundToInt

data class AdaptiveDenoisePresetItem(
    val id: String,
    val label: String,
    val testTag: String,
    val summary: String,
    val params: SpectralDenoiseParams
)

object AdaptiveNoiseReductionPresets {
    val presets: List<AdaptiveDenoisePresetItem> = listOf(
        AdaptiveDenoisePresetItem(
            id = "voice_clean",
            label = "Voice Clean",
            testTag = "chip_dn_preset_voice",
            summary = "-32 dB • 18 dB Red • 65% Smooth • Voice Focus",
            params = SpectralDenoiseParams(
                thresholdDb = -32f,
                reductionDb = 18f,
                smoothing = 0.65f,
                voiceDialogueFocus = true,
                fftSize = 2048
            )
        ),
        AdaptiveDenoisePresetItem(
            id = "fan_motor",
            label = "Fan & Motor",
            testTag = "chip_dn_preset_fan_motor",
            summary = "-20 dB • 27 dB Red • 72% Smooth • Voice Focus",
            params = SpectralDenoiseParams(
                thresholdDb = -20f,
                reductionDb = 27f,
                smoothing = 0.72f,
                voiceDialogueFocus = true,
                fftSize = 2048
            )
        ),
        AdaptiveDenoisePresetItem(
            id = "studio_ultra",
            label = "Studio Ultra",
            testTag = "chip_dn_preset_ultra",
            summary = "-14 dB • 30 dB Red • 74% Smooth • Voice Focus",
            params = SpectralDenoiseParams(
                thresholdDb = -14f,
                reductionDb = 30f,
                smoothing = 0.74f,
                voiceDialogueFocus = true,
                fftSize = 2048
            )
        ),
        AdaptiveDenoisePresetItem(
            id = "gentle_hiss",
            label = "Gentle De-Hiss",
            testTag = "chip_dn_preset_hiss",
            summary = "-40 dB • 11 dB Red • 58% Smooth • Voice Focus",
            params = SpectralDenoiseParams(
                thresholdDb = -40f,
                reductionDb = 11f,
                smoothing = 0.58f,
                voiceDialogueFocus = true,
                fftSize = 2048
            )
        ),
        AdaptiveDenoisePresetItem(
            id = "music_spectral",
            label = "Music De-Noise",
            testTag = "chip_dn_preset_music",
            summary = "-36 dB • 14 dB Red • 72% Smooth • Full Bandwidth",
            params = SpectralDenoiseParams(
                thresholdDb = -36f,
                reductionDb = 14f,
                smoothing = 0.72f,
                voiceDialogueFocus = false,
                fftSize = 4096
            )
        )
    )

    fun matchesPreset(current: SpectralDenoiseParams, target: SpectralDenoiseParams): Boolean {
        return abs(current.thresholdDb - target.thresholdDb) <= 1.0f &&
            abs(current.reductionDb - target.reductionDb) <= 1.0f &&
            abs(current.smoothing - target.smoothing) <= 0.04f &&
            current.voiceDialogueFocus == target.voiceDialogueFocus
    }
}

/**
 * Auto Adaptive is its own entry: the automatic noise floor, what it is doing, and the learned
 * profile controls. The cleaner chips, the chain and the offline apply live in Noise Reduction.
 */
@Composable
fun AutoAdaptiveCard(
    learnedProfile: SpectralNoiseProfile?,
    onLearnNoiseProfile: () -> Unit,
    onClearNoiseProfile: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val isHighContrast = LocalHighContrast.current
    var showGuide by remember { mutableStateOf(false) }
    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("panel_auto_adaptive"),
        colors = CardDefaults.cardColors(
            containerColor = if (isHighContrast) Color(0xFF141414) else MaterialTheme.colorScheme.surfaceVariant
        ),
        border = BorderStroke(
            width = if (isHighContrast) 1.5.dp else 1.dp,
            color = if (isHighContrast) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Auto Adaptive",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Black,
                color = if (isHighContrast) Color.White else MaterialTheme.colorScheme.primary,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = if (learnedProfile != null) {
                    "Noise Print Active (Learn Mode)"
                } else {
                    "Auto Adaptive Noise-Floor Mode"
                },
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Black,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = if (learnedProfile != null) {
                    "Profile Locked (${"%.1f".format(learnedProfile.durationMs / 1000f)}s • ${learnedProfile.noiseFloorDbfs.toInt()} dBFS): ${learnedProfile.bandSummary}"
                } else {
                    "Continuously tracks fan, motor, hum & hiss live without selection—or mark a 0.2s–4s noise-only gap using Trim Start/End and tap Learn Noise Profile."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("txt_dn_profile_status")
            )
            OutlinedButton(
                onClick = {
                    AccessibilityHelper.announceAction(view, message = "Learning noise profile")
                    onLearnNoiseProfile()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_dn_learn_profile")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Learn Noise Profile from selected noise-only audio region"
                    }
            ) {
                Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Learn Noise Profile", fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
            if (learnedProfile != null) {
                OutlinedButton(
                    onClick = {
                        AccessibilityHelper.announceAction(view, message = "Switched to Auto Adaptive noise tracking")
                        onClearNoiseProfile()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_dn_clear_profile")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Clear learned noise profile and switch back to Auto Adaptive noise tracking"
                        }
                ) {
                    Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Switch to Auto Adaptive", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
            FeatureGuideButton(
                featureTitle = "Auto Adaptive",
                onClick = { showGuide = true },
                testTag = "btn_feature_guide_auto_adaptive"
            )
        }
    }
    if (showGuide) {
        SingleFeatureGuideDialog(
            topic = FeatureGuideTopic.AUDIO_EFFECT_ADAPTIVE_DENOISE,
            onDismiss = { showGuide = false }
        )
    }
}

/** Which of the two entries this panel is showing. */
enum class DenoisePanelMode { NOISE_REDUCTION, AUTO_ADAPTIVE }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdaptiveNoiseReductionPanel(
    params: SpectralDenoiseParams,
    onParamsChange: (SpectralDenoiseParams) -> Unit,
    learnedProfile: SpectralNoiseProfile?,
    isPlayingLivePreview: Boolean,
    onToggleLivePreview: () -> Unit,
    onLearnNoiseProfile: () -> Unit,
    onClearNoiseProfile: () -> Unit,
    onApplyOfflineClean: () -> Unit,
    onApplyDeClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    isEnabled: Boolean = true,
    headingFocusRequester: FocusRequester? = null,
    onEnabledChange: ((Boolean) -> Unit)? = null,
    onOpenGuide: (() -> Unit)? = null,
    cleaner: DenoiseCleaner = DenoiseCleaner.SPECTRAL,
    onCleanerChange: ((DenoiseCleaner) -> Unit)? = null,
    podcastStrength: PodcastStrength = PodcastStrength.MEDIUM,
    onPodcastStrengthChange: ((PodcastStrength) -> Unit)? = null,
    bandSettings: List<ExpanderBand> = MultiBandExpander.defaultSettings(),
    onBandSettingsChange: ((List<ExpanderBand>) -> Unit)? = null,
    bandAnticipate: Boolean = true,
    onBandAnticipateChange: ((Boolean) -> Unit)? = null,
    bandSmoother: Boolean = true,
    onBandSmootherChange: ((Boolean) -> Unit)? = null,
    neuralAvailable: Boolean = true,
    neuralStrength: Int = 100,
    onNeuralStrengthChange: ((Int) -> Unit)? = null,
    chainNotchDepth: Float = 0.8f,
    onChainNotchDepthChange: ((Float) -> Unit)? = null,
    chainGateDb: Float = -50f,
    onChainGateDbChange: ((Float) -> Unit)? = null,
    chainStrength: Float = 0.6f,
    onChainStrengthChange: ((Float) -> Unit)? = null,
    detectedNotches: List<Float> = emptyList(),
    mode: DenoisePanelMode = DenoisePanelMode.NOISE_REDUCTION) {

    // Auto Adaptive is its own entry: only the automatic noise floor and the learned profile.
    if (mode == DenoisePanelMode.AUTO_ADAPTIVE) {
        AutoAdaptiveCard(
            learnedProfile = learnedProfile,
            onLearnNoiseProfile = onLearnNoiseProfile,
            onClearNoiseProfile = onClearNoiseProfile,
            modifier = modifier
        )
        return
    }
    // The Apply button names the cleaner it will actually run, not one fixed name.
    val activeCleaner = if (!neuralAvailable && cleaner == DenoiseCleaner.NEURAL) DenoiseCleaner.SPECTRAL else cleaner
    val applyCleanerName = when (activeCleaner) {
        DenoiseCleaner.NEURAL -> "Voice Cleaner"
        DenoiseCleaner.PODCAST -> "Podcast Clean"
        DenoiseCleaner.BAND -> "Band Expander"
        DenoiseCleaner.DPDFNET -> "DPDFNet"
        DenoiseCleaner.GTCRN -> "GTCRN"
        else -> "Regular De-Noise"
    }
    val isHighContrast = LocalHighContrast.current
    val view = LocalView.current
    val safeParams = params.clamped()
    var showLocalGuide by remember { mutableStateOf(false) }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("panel_adaptive_denoise"),
        colors = CardDefaults.cardColors(
            containerColor = if (isHighContrast) Color(0xFF141414) else MaterialTheme.colorScheme.surfaceVariant
        ),
        border = BorderStroke(
            width = if (isHighContrast) 1.5.dp else 1.dp,
            color = if (isHighContrast) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header + Optional Enable Switch
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .let { base ->
                        if (onEnabledChange != null) {
                            base.accessibleToggleRow(
                                view,
                                "Noise Reduction",
                                isEnabled,
                                "Two-Step Wiener and Comb Suppressor"
                            ) { onEnabledChange(it) }
                        } else {
                            base
                        }
                    },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Noise Reduction",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Black,
                        color = if (isHighContrast) Color.White else MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .then(
                                if (headingFocusRequester != null) {
                                    Modifier.focusRequester(headingFocusRequester).focusable()
                                } else Modifier
                            )
                            .semantics { heading() }
                    )
                    Text(
                        text = "Offline ${safeParams.fftSize}-pt 75% Overlap STFT • Two-Step Wiener & Comb Suppressor",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (onEnabledChange != null) {
                    Switch(
                        checked = isEnabled,
                        onCheckedChange = { checked ->
                            AccessibilityHelper.announceStateChange(view, "Noise Reduction", checked)
                            onEnabledChange(checked)
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("switch_noise_reduction_enabled")
                            .semantics {
                                contentDescription = "Enable Noise Reduction"
                                stateDescription = if (isEnabled) "On" else "Off"
                            }
                    )
                }
            }

            CleanerChoiceRow(
                cleaner = cleaner,
                onCleanerChange = onCleanerChange,
                neuralAvailable = neuralAvailable,
                podcastStrength = podcastStrength,
                onPodcastStrengthChange = onPodcastStrengthChange,
                neuralStrength = neuralStrength,
                onNeuralStrengthChange = onNeuralStrengthChange
            )

            // The chain he asked for: notch the room's tones, clean, then gate. Three sliders, one
            // finger, each speaks its own name and value.
            // Offered on every cleaner now: the chain runs after whichever cleaner is chosen.
            if (onChainNotchDepthChange != null || onChainGateDbChange != null || onChainStrengthChange != null) {
                Text(
                    text = "Studio chain, running after " + cleaner.label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = "Notch depth 0 and gate level -80 turn the chain off, so a cleaner sounds " +
                        "exactly as it did on its own. Cleaner strength sets how hard Regular De-Noise " +
                        "works; on a model, its own strength above sets that.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("txt_chain_off_hint")
                )
                if (detectedNotches.isNotEmpty()) {
                    Text(
                        text = "Tones found in this recording: " +
                            detectedNotches.joinToString(", ") { "${it.toInt()} hertz" } +
                            ". These are notched out first.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("txt_chain_notches")
                    )
                }
                if (onChainNotchDepthChange != null) {
                    AccessibleEffectSlider(
                        title = "Notch depth",
                        value = chainNotchDepth,
                        onValueChange = { v -> onChainNotchDepthChange(v) },
                        valueRange = 0f..1f,
                        step = 0.05f,
                        displayValue = "${(chainNotchDepth * 100).toInt()}%",
                        spokenDescription = "Notch depth ${(chainNotchDepth * 100).toInt()} percent. Higher cuts the room's steady tones deeper.",
                        testTag = "slider_chain_notch_depth"
                    )
                }
                if (onChainGateDbChange != null) {
                    AccessibleEffectSlider(
                        title = "Gate level",
                        value = chainGateDb,
                        onValueChange = { v -> onChainGateDbChange(v) },
                        valueRange = -80f..-20f,
                        step = 1f,
                        displayValue = "${chainGateDb.toInt()} dB",
                        spokenDescription = "Gate closes below ${chainGateDb.toInt()} decibels. Higher closes more of the gaps between words.",
                        testTag = "slider_chain_gate"
                    )
                }
                if (onChainStrengthChange != null) {
                    if (cleaner != DenoiseCleaner.SPECTRAL) {
                        Text(
                            text = "Cleaner strength below applies to Regular De-Noise only. On " +
                                cleaner.label + ", the strength row above sets how hard it works.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("txt_chain_strength_scope")
                        )
                    }
                    AccessibleEffectSlider(
                        title = if (cleaner == DenoiseCleaner.SPECTRAL) "Cleaner strength" else "Cleaner strength, Regular De-Noise only",
                        value = chainStrength,
                        onValueChange = { v -> onChainStrengthChange(v) },
                        valueRange = 0f..1f,
                        step = 0.05f,
                        displayValue = "${(chainStrength * 100).toInt()}%",
                        spokenDescription = if (cleaner == DenoiseCleaner.SPECTRAL) {
                            "Cleaner strength ${(chainStrength * 100).toInt()} percent"
                        } else {
                            "Cleaner strength ${(chainStrength * 100).toInt()} percent. This one only affects Regular De-Noise. " +
                                "On " + cleaner.label + ", the strength row above sets it."
                        },
                        testTag = "slider_chain_strength"
                    )
                }
            }

            if (cleaner == DenoiseCleaner.BAND && onBandSettingsChange != null) {
                BandExpanderControls(
                    settings = bandSettings,
                    onSettingsChange = onBandSettingsChange,
                    anticipateAttack = bandAnticipate,
                    onAnticipateChange = onBandAnticipateChange,
                    useSmoother = bandSmoother,
                    onSmootherChange = onBandSmootherChange
                )
            }

            FeatureGuideButton(
                featureTitle = "Noise Reduction",
                onClick = {
                    if (onOpenGuide != null) onOpenGuide() else showLocalGuide = true
                },
                testTag = "btn_feature_guide_adaptive_denoise"
            )

            AnimatedVisibility(visible = isEnabled) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // Preset Selector Chips
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AdaptiveNoiseReductionPresets.presets.forEach { preset ->
                            val isSelected = AdaptiveNoiseReductionPresets.matchesPreset(safeParams, preset.params)
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    onParamsChange(
                                        preset.params.copy(
                                            bypass = safeParams.bypass,
                                            adaptiveMode = safeParams.adaptiveMode
                                        )
                                    )
                                    AccessibilityHelper.announceSelection(view, "De-noise preset", preset.label)
                                },
                                label = {
                                    Text(
                                        text = preset.label,
                                        fontWeight = if (isSelected) FontWeight.Black else FontWeight.SemiBold,
                                        fontSize = 12.sp
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                modifier = Modifier
                                    .testTag(preset.testTag)
                                    .accessibleChipSemantics("${preset.label} preset. ${preset.summary}", isSelected)
                            )
                        }
                    }

                    // Real-Time Live Preview & Instant A/B Compare Controls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                AccessibilityHelper.announceAction(
                                    view,
                                    message = if (isPlayingLivePreview) "Live preview stopped" else "Playing live de-noise preview"
                                )
                                onToggleLivePreview()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isPlayingLivePreview) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.secondary
                                }
                            ),
                            modifier = Modifier
                                .weight(1.1f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_dn_live_preview")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = if (isPlayingLivePreview) {
                                        "Stop real-time live de-noise preview"
                                    } else {
                                        "Play real-time live de-noise preview with instant slider updates"
                                    }
                                }
                        ) {
                            Icon(
                                imageVector = if (isPlayingLivePreview) Icons.Default.Stop else Icons.Default.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isPlayingLivePreview) "Stop Live" else "Live Preview",
                                fontWeight = FontWeight.Black,
                                fontSize = 12.sp
                            )
                        }

                        val isBypassed = safeParams.bypass
                        OutlinedButton(
                            onClick = {
                                val nextBypass = !isBypassed
                                onParamsChange(safeParams.copy(bypass = nextBypass))
                                AccessibilityHelper.announceSelection(
                                    view,
                                    "A B compare",
                                    if (nextBypass) "Original Audio" else "De-Noised Audio"
                                )
                            },
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (isBypassed) {
                                    MaterialTheme.colorScheme.tertiaryContainer
                                } else {
                                    Color.Transparent
                                }
                            ),
                            border = BorderStroke(
                                width = if (isBypassed) 2.dp else 1.dp,
                                color = if (isBypassed) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_dn_bypass_ab")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "A/B Compare Bypass toggle. Adjusts live between original audio and de-noised audio."
                                    stateDescription = if (isBypassed) "Bypassed Original Audio" else "De-Noise Active"
                                }
                        ) {
                            Icon(
                                imageVector = Icons.Default.CompareArrows,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isBypassed) "A/B: Original" else "A/B: De-Noised",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }

                    HorizontalDivider()

                    Text(
                        text = "While the track plays, moving these sliders is heard at once on " +
                            "Regular De-Noise. On a model, they take effect when you press Apply.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("txt_live_adjust_scope")
                    )

                    // 1. Threshold (dB): -60 dB to 0 dB
                    AccessibleEffectSlider(
                        title = "Threshold (Detection Sensitivity)",
                        value = safeParams.thresholdDb,
                        onValueChange = { v -> onParamsChange(safeParams.copy(thresholdDb = v)) },
                        valueRange = -60f..0f,
                        step = 1f,
                        displayValue = "${safeParams.thresholdDb.toInt()} dB",
                        spokenDescription = "${safeParams.thresholdDb.toInt()} decibels noise detection threshold",
                        testTag = "slider_dn_threshold"
                    )

                    // 2. Reduction (dB): 0 dB to 30 dB
                    AccessibleEffectSlider(
                        title = "Reduction (Attenuation Depth)",
                        value = safeParams.reductionDb,
                        onValueChange = { v -> onParamsChange(safeParams.copy(reductionDb = v)) },
                        valueRange = 0f..30f,
                        step = 1f,
                        displayValue = "${safeParams.reductionDb.toInt()} dB",
                        spokenDescription = "${safeParams.reductionDb.toInt()} decibels noise reduction depth",
                        testTag = "slider_dn_reduction"
                    )

                    // 3. Smoothing / Musical Noise Suppression: 0% to 100%
                    AccessibleEffectSlider(
                        title = "Smoothing (Musical Noise Suppression)",
                        value = safeParams.smoothing,
                        onValueChange = { v -> onParamsChange(safeParams.copy(smoothing = v)) },
                        valueRange = 0f..1f,
                        step = 0.05f,
                        displayValue = "${(safeParams.smoothing * 100).toInt()}%",
                        spokenDescription = "${(safeParams.smoothing * 100).toInt()} percent spectral and temporal smoothing",
                        testTag = "slider_dn_smoothing"
                    )

                    // 4. Voice / Dialogue Focus Toggle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .accessibleToggleRow(
                                view,
                                "Voice and Dialogue Focus",
                                safeParams.voiceDialogueFocus,
                                "Protects vocal formants while eliminating fan, motor and hum"
                            ) { checked ->
                                onParamsChange(safeParams.copy(voiceDialogueFocus = checked))
                            }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Voice / Dialogue Focus",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = if (safeParams.voiceDialogueFocus) {
                                    "Protects vocal formants while eliminating fan, motor & AC hum"
                                } else {
                                    "Full-spectrum transparent De-Noise for music & instruments"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = safeParams.voiceDialogueFocus,
                            onCheckedChange = { checked ->
                                AccessibilityHelper.announceStateChange(view, "Voice and Dialogue Focus", checked)
                                onParamsChange(safeParams.copy(voiceDialogueFocus = checked))
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("switch_dn_voice_focus")
                                .semantics {
                                    contentDescription = "Voice and Dialogue Focus"
                                    stateDescription = if (safeParams.voiceDialogueFocus) "On" else "Off"
                                }
                        )
                    }

                    // 5. STFT Window Size Resolution (2048 Low Latency vs 4096 High Precision)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "STFT Resolution:",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = safeParams.fftSize == 2048,
                            onClick = {
                                onParamsChange(safeParams.copy(fftSize = 2048))
                                AccessibilityHelper.announceSelection(view, "STFT Resolution", "2048 Fast")
                            },
                            label = { Text("2048 Fast", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                            modifier = Modifier
                                .testTag("chip_dn_fft_2048")
                                .accessibleChipSemantics("2048 point low latency STFT window", safeParams.fftSize == 2048)
                        )
                        FilterChip(
                            selected = safeParams.fftSize == 4096,
                            onClick = {
                                onParamsChange(safeParams.copy(fftSize = 4096))
                                AccessibilityHelper.announceSelection(view, "STFT Resolution", "4096 Studio")
                            },
                            label = { Text("4096 Studio", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                            modifier = Modifier
                                .testTag("chip_dn_fft_4096")
                                .accessibleChipSemantics("4096 point high precision STFT window", safeParams.fftSize == 4096)
                        )
                    }

                    EffectPresetDropdown(
                        effectId = "adaptive_denoise",
                        effectTitle = "Noise Reduction",
                        currentValues = EffectPanelPresetsCatalog.DenoiseDropdownParams(
                            thresholdDb = safeParams.thresholdDb,
                            reductionDb = safeParams.reductionDb,
                            smoothing = safeParams.smoothing,
                            voiceDialogueFocus = safeParams.voiceDialogueFocus,
                            fftSize = safeParams.fftSize
                        ),
                        presets = EffectPanelPresetsCatalog.adaptiveDenoisePresets,
                        defaultOption = EffectPanelPresetsCatalog.adaptiveDenoiseDefault,
                        valuesEqual = { a, b ->
                            EffectPresetResolver.approxEqual(a.thresholdDb, b.thresholdDb, 1.0f) &&
                                EffectPresetResolver.approxEqual(a.reductionDb, b.reductionDb, 1.0f) &&
                                EffectPresetResolver.approxEqual(a.smoothing, b.smoothing, 0.04f) &&
                                a.voiceDialogueFocus == b.voiceDialogueFocus
                        },
                        onApplyPreset = { preset ->
                            onParamsChange(
                                safeParams.copy(
                                    thresholdDb = preset.thresholdDb,
                                    reductionDb = preset.reductionDb,
                                    smoothing = preset.smoothing,
                                    voiceDialogueFocus = preset.voiceDialogueFocus,
                                    fftSize = preset.fftSize
                                )
                            )
                        }
                    )
                    OutlinedButton(
                        onClick = {
                            val preset = EffectPanelPresetsCatalog.adaptiveDenoiseDefault.values
                            onParamsChange(
                                safeParams.copy(
                                    thresholdDb = preset.thresholdDb,
                                    reductionDb = preset.reductionDb,
                                    smoothing = preset.smoothing,
                                    voiceDialogueFocus = preset.voiceDialogueFocus,
                                    fftSize = preset.fftSize
                                )
                            )
                            AccessibilityHelper.announceAction(view, message = "Noise Reduction reset to its defaults.")
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_reset_adaptive_denoise")
                    ) { Text("Reset sliders", fontWeight = FontWeight.Bold) }
                    HorizontalDivider()

                    // Offline Render & Optional De-Click Actions
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (onApplyDeClick != null) {
                            OutlinedButton(
                                onClick = {
                                    AccessibilityHelper.announceAction(view, message = "Applying De-Click filter")
                                    onApplyDeClick()
                                },
                                modifier = Modifier
                                    .weight(0.85f)
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_dn_declick")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = "Apply De-Click filter with peak limiter"
                                    },
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary)
                            ) {
                                Icon(Icons.Default.Waves, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("De-Click", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                        Button(
                            onClick = {
                                AccessibilityHelper.announceAction(view, message = "Applying " + applyCleanerName)
                                onApplyOfflineClean()
                            },
                            modifier = Modifier
                                .weight(1.3f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_dn_apply_offline")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Apply offline " + applyCleanerName + " to track with zero clipping"
                                }
                        ) {
                            Icon(
                                imageVector = if (safeParams.voiceDialogueFocus) Icons.Default.Mic else Icons.Default.Hearing,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Apply Noise Reduction", fontWeight = FontWeight.Black, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
    if (showLocalGuide) {
        SingleFeatureGuideDialog(
            topic = FeatureGuideTopic.AUDIO_EFFECT_ADAPTIVE_DENOISE,
            onDismiss = { showLocalGuide = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VideoAdaptiveNoiseReductionSection(
    enabled: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    params: SpectralDenoiseParams,
    onParamsChange: (SpectralDenoiseParams) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val safeParams = params.clamped()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("section_video_adaptive_denoise"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .accessibleToggleRow(
                    view,
                    "Studio Adaptive Video De-Noise",
                    enabled,
                    "Removes fan, motor, wind and hum"
                ) { onToggleEnabled(it) },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Studio Adaptive Video De-Noise", fontWeight = FontWeight.Bold)
                Text(
                    text = "Offline 75% Overlap STFT Wiener engine removes fan, motor, wind & AC hum cleanly",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = enabled,
                onCheckedChange = { checked ->
                    AccessibilityHelper.announceStateChange(view, "Studio Adaptive Video De-Noise", checked)
                    onToggleEnabled(checked)
                },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("switch_video_noise_reducer")
                    .semantics {
                        contentDescription = "Studio Adaptive Video De-Noise"
                        stateDescription = if (enabled) "On" else "Off"
                    }
            )
        }

        AnimatedVisibility(visible = enabled) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AdaptiveNoiseReductionPresets.presets.forEach { preset ->
                        val isSelected = AdaptiveNoiseReductionPresets.matchesPreset(safeParams, preset.params)
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                onParamsChange(preset.params)
                                AccessibilityHelper.announceSelection(view, "Video de-noise preset", preset.label)
                            },
                            label = { Text(preset.label, fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                            modifier = Modifier
                                .testTag("chip_video_dn_${preset.id}")
                                .accessibleChipSemantics("${preset.label} preset. ${preset.summary}", isSelected)
                        )
                    }
                }

                AccessibleEffectSlider(
                    title = "Threshold",
                    value = safeParams.thresholdDb,
                    onValueChange = { v -> onParamsChange(safeParams.copy(thresholdDb = v)) },
                    valueRange = -60f..0f,
                    step = 1f,
                    displayValue = "${safeParams.thresholdDb.toInt()} dB",
                    spokenDescription = "Video de-noise threshold ${safeParams.thresholdDb.toInt()} decibels",
                    testTag = "slider_video_dn_threshold"
                )

                AccessibleEffectSlider(
                    title = "Reduction Depth",
                    value = safeParams.reductionDb,
                    onValueChange = { v -> onParamsChange(safeParams.copy(reductionDb = v)) },
                    valueRange = 0f..30f,
                    step = 1f,
                    displayValue = "${safeParams.reductionDb.toInt()} dB",
                    spokenDescription = "Video noise reduction ${safeParams.reductionDb.toInt()} decibels",
                    testTag = "slider_video_dn_reduction"
                )

                AccessibleEffectSlider(
                    title = "Smoothing",
                    value = safeParams.smoothing,
                    onValueChange = { v -> onParamsChange(safeParams.copy(smoothing = v)) },
                    valueRange = 0f..1f,
                    step = 0.05f,
                    displayValue = "${(safeParams.smoothing * 100).toInt()}%",
                    spokenDescription = "Video noise smoothing ${(safeParams.smoothing * 100).toInt()} percent",
                    testTag = "slider_video_dn_smoothing"
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .accessibleToggleRow(
                            view,
                            "Video Voice and Dialogue Focus",
                            safeParams.voiceDialogueFocus,
                            "Preserves vocal clarity and removes fan or motor hum"
                        ) { checked ->
                            onParamsChange(safeParams.copy(voiceDialogueFocus = checked))
                        },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Voice / Dialogue Focus", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "Preserves vocal clarity & removes fan/motor hum",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = safeParams.voiceDialogueFocus,
                        onCheckedChange = { checked ->
                            AccessibilityHelper.announceStateChange(view, "Video Voice and Dialogue Focus", checked)
                            onParamsChange(safeParams.copy(voiceDialogueFocus = checked))
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("switch_video_dn_voice_focus")
                            .semantics {
                                contentDescription = "Video Voice and Dialogue Focus"
                                stateDescription = if (safeParams.voiceDialogueFocus) "On" else "Off"
                            }
                    )
                }
            }
        }
    }
}


/**
 * One switch with a name, a spoken explanation and its state. The whole row toggles, and the
 * switch itself says On or Off.
 */
@Composable
private fun BandSwitchRow(
    label: String,
    summary: String,
    checked: Boolean,
    enabled: Boolean,
    testTag: String,
    onToggle: (Boolean) -> Unit
) {
    val view = LocalView.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .accessibleToggleRow(view, label, checked, summary, enabled = enabled) { onToggle(it) },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = { next ->
                AccessibilityHelper.announceStateChange(view, label, next)
                onToggle(next)
            },
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag(testTag)
                .semantics {
                    contentDescription = label
                    stateDescription = if (checked) "On" else "Off"
                }
        )
    }
}

/**
 * The five band expander controls. Every control announces its band, what it does and its current
 * value, and every one of them is stepped with a pair of buttons rather than dragged.
 */
@Composable
private fun BandExpanderControls(
    settings: List<ExpanderBand>,
    onSettingsChange: (List<ExpanderBand>) -> Unit,
    anticipateAttack: Boolean,
    onAnticipateChange: ((Boolean) -> Unit)?,
    useSmoother: Boolean,
    onSmootherChange: ((Boolean) -> Unit)?
) {
    val view = LocalView.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dn_band_expander"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Band Expander",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics { heading() }
        )
        Text(
            text = "Five bands. Each band has its own threshold and its own amount. A band is pulled down only when it is quieter than its own threshold, and the whole band goes down together, so a second voice is never singled out.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    contentDescription = "Five bands. Each band has its own threshold and its own amount. A band is pulled down only when it is quieter than its own threshold."
                }
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = false,
                onClick = {
                    onSettingsChange(MultiBandExpander.defaultSettings())
                    AccessibilityHelper.announceSelection(view, "Band Expander preset", "Podcast Voice")
                },
                label = { Text("Podcast Voice", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                modifier = Modifier
                    .testTag("chip_band_preset_voice")
                    .accessibleChipSemantics(
                        "Podcast Voice preset. The two low bands are pulled down and the voice bands are left gentle.",
                        false
                    )
            )
            FilterChip(
                selected = false,
                onClick = {
                    onSettingsChange(MultiBandExpander.fanOnlySettings())
                    AccessibilityHelper.announceSelection(view, "Band Expander preset", "Fan Only")
                },
                label = { Text("Fan Only", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                modifier = Modifier
                    .testTag("chip_band_preset_fan")
                    .accessibleChipSemantics(
                        "Fan Only preset. The two low bands are pulled down hard and the upper bands are left alone.",
                        false
                    )
            )
        }
        BandSwitchRow(
            label = "Anticipate attack",
            summary = "Looks ahead on the detector by the attack time, so a band is already pulled down when its level crosses the threshold. The audio itself is not delayed.",
            checked = anticipateAttack,
            enabled = onAnticipateChange != null,
            testTag = "switch_band_anticipate",
            onToggle = { onAnticipateChange?.invoke(it) }
        )
        BandSwitchRow(
            label = "Use smoother",
            summary = "Smooths sudden gain changes, so the level moves continuously instead of stepping.",
            checked = useSmoother,
            enabled = onSmootherChange != null,
            testTag = "switch_band_smoother",
            onToggle = { onSmootherChange?.invoke(it) }
        )
        for (index in 0 until MultiBandExpander.BAND_COUNT) {
            val band = settings.getOrNull(index) ?: continue
            Text(
                text = MultiBandExpander.bandLabel(index),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { heading() }
            )
            AccessibleEffectSlider(
                title = MultiBandExpander.bandShortName(index) + " threshold",
                value = band.thresholdDb,
                onValueChange = { next ->
                    onSettingsChange(settings.toMutableList().also { it[index] = band.copy(thresholdDb = next) })
                },
                valueRange = MultiBandExpander.THRESHOLD_MIN_DB..MultiBandExpander.THRESHOLD_MAX_DB,
                step = MultiBandExpander.THRESHOLD_STEP_DB,
                displayValue = band.thresholdDb.roundToInt().toString() + " dB",
                spokenDescription = MultiBandExpander.bandLabel(index) +
                    ", threshold. This band is pulled down when it is quieter than this level. " +
                    MultiBandExpander.bandHint(index),
                testTag = "band_" + index + "_threshold",
                stepValueText = { v -> "minus " + kotlin.math.abs(v).roundToInt() + " decibels" }
            )
            AccessibleEffectSlider(
                title = MultiBandExpander.bandShortName(index) + " amount",
                value = band.rangeDb,
                onValueChange = { next ->
                    onSettingsChange(settings.toMutableList().also { it[index] = band.copy(rangeDb = next) })
                },
                valueRange = MultiBandExpander.RANGE_MIN_DB..MultiBandExpander.RANGE_MAX_DB,
                step = MultiBandExpander.RANGE_STEP_DB,
                displayValue = band.rangeDb.roundToInt().toString() + " dB",
                spokenDescription = MultiBandExpander.bandLabel(index) +
                    ", amount. How far this band is pulled down below its threshold. " +
                    MultiBandExpander.bandHint(index),
                testTag = "band_" + index + "_amount",
                stepValueText = { v -> v.roundToInt().toString() + " decibels of pull down" }
            )
        }
    }
}

/** Which de-noise engine the panel applies. */
enum class DenoiseCleaner(val label: String) {
    SPECTRAL("Regular De-Noise"),
    NEURAL("Voice Cleaner"),
    PODCAST("Podcast Clean"),
    BAND("Band Expander"),
    DPDFNET("DPDFNet"),
    GTCRN("GTCRN")
}

/**
 * The five ready-made settings for the noise models. Each one is a strength, in the same percent the
 * strength slider speaks, so a preset and a hand set slider mean the same thing.
 */
enum class NoisePreset(val label: String, val amount: Int) {
    LIGHT("Light", 30),
    MEDIUM("Medium", 55),
    STRONG("Strong", 80),
    FAN("Fan", 70),
    HUM("Hum", 65)
}

/**
 * The choice of cleaner and the line that says which one is in use. Both sit in the same place
 * every time the panel opens, so one swipe tells the listener which cleaner is active.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CleanerChoiceRow(
    cleaner: DenoiseCleaner,
    onCleanerChange: ((DenoiseCleaner) -> Unit)?,
    neuralAvailable: Boolean,
    podcastStrength: PodcastStrength = PodcastStrength.MEDIUM,
    onPodcastStrengthChange: ((PodcastStrength) -> Unit)? = null,
    neuralStrength: Int = 100,
    onNeuralStrengthChange: ((Int) -> Unit)? = null
) {
    val view = LocalView.current
    val active = if (!neuralAvailable && cleaner == DenoiseCleaner.NEURAL) DenoiseCleaner.SPECTRAL else cleaner
    val status = when {
        active == DenoiseCleaner.NEURAL ->
            "Voice Cleaner is in use. It is made for speech, so music can sound softer."
        active == DenoiseCleaner.PODCAST ->
            "Podcast Clean is in use. It learns the fan from the quietest parts and turns the noise down, and it never fades a voice in and out."
        active == DenoiseCleaner.BAND ->
            "Band Expander is in use. Five bands, each with its own threshold and its own amount. A band is pulled down only when it is quieter than its own threshold."
        active == DenoiseCleaner.DPDFNET ->
            "DPDFNet is in use. It is made for speech and for steady noise like a fan or a hum. If it cannot start, Regular De-Noise is used and the app says so."
        active == DenoiseCleaner.GTCRN ->
            "GTCRN is in use. It is the smaller of the two spectrum models, so it finishes sooner on a long recording. If it cannot start, Regular De-Noise is used and the app says so."
        !neuralAvailable && cleaner == DenoiseCleaner.NEURAL ->
            "Voice Cleaner could not start, so Regular De-Noise is used."
        else -> "Regular De-Noise is in use."
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dn_cleaner_choice"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "Cleaner in use",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics { heading() }
        )
        Text(
            text = status,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("dn_cleaner_status")
                .semantics {
                    contentDescription = status
                    liveRegion = LiveRegionMode.Polite
                }
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // The cleaner the chain was built on, and the way back to it from any model.
            FilterChip(
                selected = active == DenoiseCleaner.SPECTRAL,
                onClick = {
                    if (onCleanerChange != null) {
                        onCleanerChange(DenoiseCleaner.SPECTRAL)
                        AccessibilityHelper.announceSelection(view, "Cleaner", "Regular De-Noise")
                    }
                },
                label = { Text("Regular De-Noise", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                modifier = Modifier
                    .testTag("chip_dn_cleaner_spectral")
                    .accessibleChipSemantics(
                        "Regular De-Noise, the app's own spectral cleaner",
                        active == DenoiseCleaner.SPECTRAL
                    )
            )
            FilterChip(
                selected = active == DenoiseCleaner.NEURAL,
                enabled = neuralAvailable,
                onClick = {
                    if (onCleanerChange != null && neuralAvailable) {
                        onCleanerChange(DenoiseCleaner.NEURAL)
                        AccessibilityHelper.announceSelection(view, "Cleaner", "Voice Cleaner")
                    }
                },
                label = { Text("Voice Cleaner", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                modifier = Modifier
                    .testTag("chip_dn_cleaner_neural")
                    .accessibleChipSemantics(
                        if (neuralAvailable) "Voice Cleaner, the neural cleaner for speech"
                        else "Voice Cleaner is not available on this phone",
                        active == DenoiseCleaner.NEURAL
                    )
            )
            FilterChip(
                selected = active == DenoiseCleaner.DPDFNET,
                onClick = {
                    if (onCleanerChange != null) {
                        onCleanerChange(DenoiseCleaner.DPDFNET)
                        AccessibilityHelper.announceSelection(view, "Cleaner", "DPDFNet")
                    }
                },
                label = { Text("DPDFNet", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                modifier = Modifier
                    .testTag("chip_dn_cleaner_dpdfnet")
                    .accessibleChipSemantics(
                        "DPDFNet, a spectrum model made for speech",
                        active == DenoiseCleaner.DPDFNET
                    )
            )
            FilterChip(
                selected = active == DenoiseCleaner.GTCRN,
                onClick = {
                    if (onCleanerChange != null) {
                        onCleanerChange(DenoiseCleaner.GTCRN)
                        AccessibilityHelper.announceSelection(view, "Cleaner", "GTCRN")
                    }
                },
                label = { Text("GTCRN", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                modifier = Modifier
                    .testTag("chip_dn_cleaner_gtcrn")
                    .accessibleChipSemantics(
                        "GTCRN, a smaller spectrum model that runs faster",
                        active == DenoiseCleaner.GTCRN
                    )
            )
            FilterChip(
                selected = active == DenoiseCleaner.BAND,
                onClick = {
                    if (onCleanerChange != null) {
                        onCleanerChange(DenoiseCleaner.BAND)
                        AccessibilityHelper.announceSelection(view, "Cleaner", "Band Expander")
                    }
                },
                label = { Text("Band Expander", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                modifier = Modifier
                    .testTag("chip_dn_cleaner_band")
                    .accessibleChipSemantics(
                        "Band Expander, five bands each with its own threshold and amount",
                        active == DenoiseCleaner.BAND
                    )
            )
        }
        if (active == DenoiseCleaner.PODCAST && onPodcastStrengthChange != null) {
            Text(
                text = "Podcast Clean strength",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() }
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PodcastStrength.values().forEach { level ->
                    val isSelected = podcastStrength == level
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            onPodcastStrengthChange(level)
                            AccessibilityHelper.announceSelection(view, "Podcast Clean strength", level.label)
                        },
                        label = { Text(level.label, fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                        modifier = Modifier
                            .testTag("chip_podcast_strength_" + level.name.lowercase())
                            .accessibleChipSemantics(level.label + ". " + level.summary, isSelected)
                    )
                }
            }
        }
        if ((active == DenoiseCleaner.NEURAL || active == DenoiseCleaner.DPDFNET || active == DenoiseCleaner.GTCRN) &&
            onNeuralStrengthChange != null
        ) {
            Text(
                text = when (active) {
                    DenoiseCleaner.DPDFNET -> "DPDFNet strength"
                    DenoiseCleaner.GTCRN -> "GTCRN strength"
                    else -> "Voice Cleaner strength"
                },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() }
            )
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dn_noise_presets"),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NoisePreset.values().forEach { preset ->
                    FilterChip(
                        selected = false,
                        onClick = {
                            onNeuralStrengthChange(preset.amount)
                            AccessibilityHelper.announceSelection(
                                view,
                                "Noise preset",
                                preset.label + ", " + preset.amount + " percent"
                            )
                        },
                        label = { Text(preset.label, fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                        modifier = Modifier
                            .testTag("chip_noise_preset_" + preset.name.lowercase())
                            .accessibleChipSemantics(
                                preset.label + " preset, " + preset.amount + " percent",
                                false
                            )
                    )
                }
            }
            AccessibleEffectSlider(
                title = "Voice Cleaner strength",
                value = neuralStrength.toFloat(),
                onValueChange = { onNeuralStrengthChange(Math.round(it)) },
                valueRange = 0f..100f,
                step = 5f,
                displayValue = neuralStrength.toString() + " percent",
                spokenDescription = "How hard the Voice Cleaner works. One hundred removes the most noise. Lower keeps more of the recording.",
                testTag = "slider_neural_strength"
            )
        }
    }
}
