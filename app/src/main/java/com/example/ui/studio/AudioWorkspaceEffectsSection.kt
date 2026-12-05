package com.example.ui.studio

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.accessibility.AccessibilityHelper
import com.example.accessibility.accessibleChipSemantics
import com.example.accessibility.accessibleToggleRow
import com.example.audio.AdaptiveSpectralDenoiser
import com.example.audio.AudioEditSettings
import com.example.audio.AudioEffectsProEngine
import com.example.audio.EqPreset
import com.example.audio.SpectralDenoiseParams
import com.example.audio.SpectralNoiseProfile
import com.example.audio.StudioAudioProcessor
import com.example.audio.StudioDspChainStep
import com.example.audio.StudioDspConfig
import com.example.audio.StudioDspEffectType
import com.example.audio.StudioFxSettings
import com.example.audio.StudioMasteringDspEngine
import com.example.audio.WavAudioProcessor
import com.example.ui.components.AccessibleEffectSlider
import com.example.ui.components.AdaptiveNoiseReductionPanel
import com.example.ui.components.ChorusEffectCard
import com.example.ui.components.CompressorEffectCard
import com.example.ui.components.DistortionEffectCard
import com.example.ui.components.EchoEffectCard
import com.example.ui.components.FeatureGuideButton
import com.example.ui.components.FeatureGuideTopic
import com.example.ui.components.FlangerEffectCard
import com.example.ui.components.Eq7BandEffectCard
import com.example.ui.components.PeakLimiterEffectCard
import com.example.ui.components.PitchPolarityEffectCard
import com.example.ui.components.ReverbEffectCard
import com.example.ui.components.SingleFeatureGuideDialog
import com.example.ui.components.StudioMasteringDspRackCard
import com.example.ui.components.StudioSingleEffectKey
import com.example.ui.theme.LocalHighContrast
import kotlin.math.roundToInt

enum class EffectsWorkspaceCategory(
    val id: String,
    val label: String,
    val accessibleLabel: String
) {
    ALL("all", "All", "Show all audio effects"),
    REPAIR("repair", "Audio Repair", "Jump to Audio Repair tools"),
    VOLUME("volume", "Volume / Compressor", "Jump to Volume and Compressor tools"),
    SPACE("space", "Echo & Reverb", "Jump to Echo and Reverb tools"),
    EQ("eq", "EQ & Tone", "Jump to EQ and Tone tools"),
    VOICE("voice", "Voice & Pitch", "Jump to Voice and Pitch tools"),
    CREATIVE("creative", "Creative FX & Channels", "Jump to Creative FX and Channel tools")
}

private val REPAIR_DSP_EFFECTS = setOf(
    StudioDspEffectType.NOISE_GATE,
    StudioDspEffectType.SPECTRAL_DENOISE,
    StudioDspEffectType.DE_ESSER
)

private val VOLUME_DSP_EFFECTS = setOf(
    StudioDspEffectType.COMPRESSOR,
    StudioDspEffectType.MULTIBAND_COMPRESSOR,
    StudioDspEffectType.MASTERING_LIMITER,
    StudioDspEffectType.MASTERING_MAXIMIZER,
    StudioDspEffectType.TRANSIENT_SHAPER
)

private val SPACE_DSP_EFFECTS = setOf(
    StudioDspEffectType.STEREO_DELAY,
    StudioDspEffectType.CONVOLUTION_REVERB
)

private val EQ_DSP_EFFECTS = setOf(
    StudioDspEffectType.PARAMETRIC_EQ,
    StudioDspEffectType.MULTIBAND_EQ,
    StudioDspEffectType.DYNAMIC_EQ
)

private val VOICE_DSP_EFFECTS = setOf(
    StudioDspEffectType.PITCH_CORRECTION,
    StudioDspEffectType.PITCH_SHIFTER,
    StudioDspEffectType.VOCAL_HARMONIZER,
    StudioDspEffectType.VOCAL_DOUBLER
)

private val CREATIVE_DSP_EFFECTS = setOf(
    StudioDspEffectType.STEREO_IMAGER,
    StudioDspEffectType.ANALOG_SATURATION,
    StudioDspEffectType.HARMONIC_EXCITER
)

private fun EffectsWorkspaceCategory.matchesDspEffect(effect: StudioDspEffectType): Boolean = when (this) {
    EffectsWorkspaceCategory.ALL -> true
    EffectsWorkspaceCategory.REPAIR -> effect in REPAIR_DSP_EFFECTS
    EffectsWorkspaceCategory.VOLUME -> effect in VOLUME_DSP_EFFECTS
    EffectsWorkspaceCategory.SPACE -> effect in SPACE_DSP_EFFECTS
    EffectsWorkspaceCategory.EQ -> effect in EQ_DSP_EFFECTS
    EffectsWorkspaceCategory.VOICE -> effect in VOICE_DSP_EFFECTS
    EffectsWorkspaceCategory.CREATIVE -> effect in CREATIVE_DSP_EFFECTS
}

private fun EffectsWorkspaceCategory.matchesRackKey(key: StudioSingleEffectKey): Boolean = when (this) {
    EffectsWorkspaceCategory.ALL -> true
    EffectsWorkspaceCategory.REPAIR -> false
    EffectsWorkspaceCategory.VOLUME -> key == StudioSingleEffectKey.COMPRESSOR || key == StudioSingleEffectKey.PEAK_LIMITER
    EffectsWorkspaceCategory.SPACE -> key == StudioSingleEffectKey.ECHO || key == StudioSingleEffectKey.REVERB
    EffectsWorkspaceCategory.EQ -> key == StudioSingleEffectKey.EQ_7_BAND
    EffectsWorkspaceCategory.VOICE -> key == StudioSingleEffectKey.PITCH_POLARITY
    EffectsWorkspaceCategory.CREATIVE -> key == StudioSingleEffectKey.FLANGER ||
        key == StudioSingleEffectKey.CHORUS ||
        key == StudioSingleEffectKey.DISTORTION
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AudioWorkspaceEffectsSection(
    pcm: ShortArray,
    sampleRate: Int,
    currentPosMs: Long,
    durationMs: Long,
    trimStartMs: Long,
    trimEndMs: Long,
    editSettings: AudioEditSettings,
    fxSettings: StudioFxSettings,
    selectedEq: EqPreset,
    audioProcessor: WavAudioProcessor,
    onUpdateEditSettings: (AudioEditSettings) -> Unit,
    onUpdateFxSettings: (StudioFxSettings) -> Unit,
    onSelectEq: (EqPreset) -> Unit,
    onSetTrimRange: (Long, Long) -> Unit,
    onApplyPcmTransform: (announcement: String, transform: (ShortArray) -> ShortArray) -> Unit,
    onApplyFullTrackTransform: (announcement: String, transform: (ShortArray) -> ShortArray) -> Unit,
    onAuditionTransform: (announcement: String, transform: (ShortArray) -> ShortArray) -> Unit,
    onAuditionPreviewBuffer: (ShortArray, String) -> Unit,
    learnedNoiseProfile: SpectralNoiseProfile? = null,
    onLearnedNoiseProfileChange: ((SpectralNoiseProfile?) -> Unit)? = null,
    isPlayingAudio: Boolean = false,
    isAuditioningPreview: Boolean = false,
    onStopPreview: (() -> Unit)? = null,
    onUpdatePendingQueueEdit: ((QueuedAudioEdit?) -> Unit)? = null
) {
    val context = LocalContext.current
    val view = LocalView.current
    val isHighContrast = LocalHighContrast.current

    var activeCategory by remember { mutableStateOf(EffectsWorkspaceCategory.ALL) }
    var focusedRackKey by remember { mutableStateOf<StudioSingleEffectKey?>(null) }
    var focusedDspEffect by remember { mutableStateOf<StudioDspEffectType?>(null) }
    var showProChains by remember { mutableStateOf(false) }

    var internalNoiseProfile by remember { mutableStateOf<SpectralNoiseProfile?>(null) }
    val activeNoiseProfile = learnedNoiseProfile ?: internalNoiseProfile
    fun updateNoiseProfile(next: SpectralNoiseProfile?) {
        internalNoiseProfile = next
        onLearnedNoiseProfileChange?.invoke(next)
    }

    var isAbPlayingPreview by remember { mutableStateOf(false) }
    LaunchedEffect(isPlayingAudio, isAuditioningPreview) {
        if (!isPlayingAudio || !isAuditioningPreview) {
            isAbPlayingPreview = false
        }
    }

    var customGainDb by remember { mutableFloatStateOf(3.0f) }
    var customSpeed by remember { mutableFloatStateOf(editSettings.speedMultiplier.coerceIn(0.5f, 2.0f)) }
    var panLeftGain by remember { mutableFloatStateOf(1.0f) }
    var panRightGain by remember { mutableFloatStateOf(1.0f) }
    var showSpeedReverseGuide by remember { mutableStateOf(false) }
    var showNoiseGateGuide by remember { mutableStateOf(false) }

    var sharedDspConfig by remember { mutableStateOf(StudioDspConfig()) }
    val sharedDspChain = remember {
        mutableStateListOf(
            StudioDspChainStep("ws_eq", StudioDspEffectType.PARAMETRIC_EQ, enabled = true, config = StudioDspConfig()),
            StudioDspChainStep("ws_comp", StudioDspEffectType.COMPRESSOR, enabled = true, config = StudioDspConfig()),
            StudioDspChainStep("ws_lim", StudioDspEffectType.MASTERING_LIMITER, enabled = true, config = StudioDspConfig())
        )
    }

    val denoiseParams = remember(editSettings) {
        SpectralDenoiseParams(
            thresholdDb = editSettings.noiseThresholdDb,
            reductionDb = editSettings.noiseReductionDb,
            smoothing = editSettings.noiseSmoothing,
            voiceDialogueFocus = editSettings.noiseVoiceFocus,
            bypass = editSettings.noiseBypass,
            fftSize = editSettings.noiseFftSize
        ).clamped()
    }

    val isSubRange = StudioAudioProcessor.isSubRangeSelection(pcm.size, trimStartMs, trimEndMs, sampleRate)
    val scopeLabel = if (isSubRange) {
        "Selection: ${AccessibilityHelper.formatTimeVisual(trimStartMs)} to ${AccessibilityHelper.formatTimeVisual(trimEndMs)}"
    } else {
        "Full Track: 00:00.0 to ${AccessibilityHelper.formatTimeVisual(durationMs)}"
    }

    fun scopedTransform(label: String, fn: (ShortArray) -> ShortArray) {
        onApplyPcmTransform(label) { source ->
            if (StudioAudioProcessor.isSubRangeSelection(source.size, trimStartMs, trimEndMs, sampleRate)) {
                StudioAudioProcessor.applyToSelectionRange(source, trimStartMs, trimEndMs, sampleRate, fadeMs = 8) { region ->
                    fn(region)
                }
            } else {
                fn(source)
            }
        }
    }

    fun queueScopedEffect(summary: String, fullTrackOnly: Boolean = false, fn: (ShortArray, Int) -> ShortArray) {
        val capStart = trimStartMs
        val capEnd = trimEndMs
        onUpdatePendingQueueEdit?.invoke(
            QueuedAudioEdit(
                toolTitle = AudioFeatureTool.EFFECTS_CLEANING.title,
                summary = summary,
                transform = { src, sr ->
                    if (!fullTrackOnly && StudioAudioProcessor.isSubRangeSelection(src.size, capStart, capEnd, sr)) {
                        StudioAudioProcessor.applyToSelectionRange(src, capStart, capEnd, sr, fadeMs = 8) { region ->
                            fn(region, sr)
                        }
                    } else {
                        fn(src, sr)
                    }
                }
            )
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // v1.5.4.09 Category Jump Buttons (reduces TalkBack swiping cleanly; All selected by default)
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = if (isHighContrast) Color(0xFF121212) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
            ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Effect Categories",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleSmall
                )
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("row_effects_category_buttons"),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    EffectsWorkspaceCategory.entries.forEach { cat ->
                        val selected = activeCategory == cat
                        FilterChip(
                            selected = selected,
                            onClick = {
                                activeCategory = cat
                                focusedRackKey = null
                                focusedDspEffect = null
                                showProChains = false
                                AccessibilityHelper.announceSelection(view, "Effect category", cat.label, context)
                            },
                            label = { Text(cat.label, fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("chip_fx_cat_${cat.id}")
                                .accessibleChipSemantics(cat.accessibleLabel, selected)
                        )
                    }
                }
            }
        }

        // Target Scope Selection Card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("card_effects_target_scope"),
            colors = CardDefaults.cardColors(
                containerColor = if (isHighContrast) Color(0xFF141414) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Effects Target Range Scope", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                Text(scopeLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = {
                            val nextStart = currentPosMs.coerceIn(0L, (trimEndMs - 100L).coerceAtLeast(0L))
                            val nextEnd = if (trimEndMs <= nextStart) durationMs else trimEndMs
                            onSetTrimRange(nextStart, nextEnd)
                            AccessibilityHelper.announceAction(view, context, "Set effect range start to ${AccessibilityHelper.formatTimeVisual(nextStart)}")
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_effects_set_start")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Set effects target range start to current cursor"
                            }
                    ) { Text("Set Start", fontSize = 12.sp) }

                    OutlinedButton(
                        onClick = {
                            val nextEnd = currentPosMs.coerceIn((trimStartMs + 100L).coerceAtMost(durationMs), durationMs)
                            onSetTrimRange(trimStartMs, nextEnd)
                            AccessibilityHelper.announceAction(view, context, "Set effect range end to ${AccessibilityHelper.formatTimeVisual(nextEnd)}")
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_effects_set_end")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Set effects target range end to current cursor"
                            }
                    ) { Text("Set End", fontSize = 12.sp) }

                    OutlinedButton(
                        onClick = {
                            onSetTrimRange(0L, durationMs)
                            AccessibilityHelper.announceAction(view, context, "Effects scope set to Full Track")
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_effects_full_track")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Set effects target scope to full track"
                            }
                    ) { Text("Full Track", fontSize = 12.sp) }
                }
            }
        }

        // If user clicked a specific effect button, show its focused screen cleanly (hide all other cards!)
        if (focusedDspEffect != null || showProChains || focusedRackKey != null) {
            OutlinedButton(
                onClick = {
                    focusedDspEffect = null
                    showProChains = false
                    focusedRackKey = null
                    AccessibilityHelper.announceAction(view, context, "Returned to ${activeCategory.label} effects list")
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_fx_back_to_list")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Back to Effects List"
                    }
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Back to Effects (${activeCategory.label})", fontWeight = FontWeight.Bold)
            }

            if (focusedDspEffect != null || showProChains) {
                val visibleDspEffectsInFocus = remember(activeCategory) {
                    StudioDspEffectType.entries.filter { activeCategory.matchesDspEffect(it) }
                }
                Card(
                    modifier = Modifier.fillMaxWidth().testTag("card_fx_pro_dsp_buttons"),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isHighContrast) Color(0xFF141414) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    )
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Pro Mastering & Vocal DSP (${visibleDspEffectsInFocus.size})", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            visibleDspEffectsInFocus.forEach { effect ->
                                OutlinedButton(
                                    onClick = {
                                        focusedDspEffect = effect
                                        showProChains = false
                                        focusedRackKey = null
                                        AccessibilityHelper.announceAction(view, context, "Opened ${effect.titleEn}")
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_fx_tab_dsp_${effect.id}")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Open ${effect.titleEn}"
                                        }
                                ) {
                                    Text(effect.titleEn, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
                StudioMasteringDspRackCard(
                    sampleRate = sampleRate,
                    onApplyDspTransform = { ann, fn -> scopedTransform(ann, fn) },
                    onAuditionDspTransform = { ann, fn -> onAuditionTransform(ann, fn) },
                    focusedEffect = focusedDspEffect,
                    showChainBuilderOnly = showProChains,
                    externalConfig = sharedDspConfig,
                    onExternalConfigChange = { nextCfg ->
                        sharedDspConfig = nextCfg
                        val eff = focusedDspEffect
                        if (eff != null) {
                            queueScopedEffect("Apply ${eff.titleEn}") { src, sr ->
                                StudioMasteringDspEngine.applySingleEffect(src, sr, eff, nextCfg)
                            }
                        } else if (showProChains) {
                            val chainCopy = sharedDspChain.toList()
                            queueScopedEffect("Apply Pro Effect Chain") { src, sr ->
                                StudioMasteringDspEngine.applyEffectChain(src, chainCopy, sr)
                            }
                        }
                    },
                    externalChain = sharedDspChain
                )
            } else {
                val visibleRackKeysInFocus = remember(activeCategory) {
                    StudioSingleEffectKey.entries.filter { activeCategory.matchesRackKey(it) }
                }
                Card(
                    modifier = Modifier.fillMaxWidth().testTag("card_fx_individual_rack_buttons"),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isHighContrast) Color(0xFF141414) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    )
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Individual Studio Rack Effects", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            visibleRackKeysInFocus.forEach { key ->
                                OutlinedButton(
                                    onClick = {
                                        focusedRackKey = key
                                        focusedDspEffect = null
                                        showProChains = false
                                        AccessibilityHelper.announceAction(view, context, "Opened ${key.title} controls")
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_fx_tab_${key.tag}")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Open ${key.title}"
                                        }
                                ) {
                                    Text(key.title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
                when (focusedRackKey) {
                    StudioSingleEffectKey.ECHO -> EchoEffectCard(
                        echoEnabled = editSettings.echoEnabled,
                        onEchoEnabledChange = {
                            val next = editSettings.copy(echoEnabled = it)
                            onUpdateEditSettings(next)
                            queueScopedEffect("Apply Echo delay") { src, sr ->
                                audioProcessor.applyEcho(src, next.echoDelayMs, next.echoFeedback, next.echoMix, sr)
                            }
                        },
                        echoDelayMs = editSettings.echoDelayMs,
                        onEchoDelayChange = {
                            val next = editSettings.copy(echoDelayMs = it)
                            onUpdateEditSettings(next)
                            queueScopedEffect("Apply Echo delay") { src, sr ->
                                audioProcessor.applyEcho(src, next.echoDelayMs, next.echoFeedback, next.echoMix, sr)
                            }
                        },
                        echoFeedback = editSettings.echoFeedback,
                        onEchoFeedbackChange = {
                            val next = editSettings.copy(echoFeedback = it)
                            onUpdateEditSettings(next)
                            queueScopedEffect("Apply Echo delay") { src, sr ->
                                audioProcessor.applyEcho(src, next.echoDelayMs, next.echoFeedback, next.echoMix, sr)
                            }
                        },
                        echoMix = editSettings.echoMix,
                        onEchoMixChange = {
                            val next = editSettings.copy(echoMix = it)
                            onUpdateEditSettings(next)
                            queueScopedEffect("Apply Echo delay") { src, sr ->
                                audioProcessor.applyEcho(src, next.echoDelayMs, next.echoFeedback, next.echoMix, sr)
                            }
                        },
                        alwaysExpanded = true,
                        onApplySingleEffect = {
                            scopedTransform("Applied Echo delay") { src ->
                                audioProcessor.applyEcho(src, editSettings.echoDelayMs, editSettings.echoFeedback, editSettings.echoMix, sampleRate)
                            }
                        }
                    )
                    StudioSingleEffectKey.REVERB -> ReverbEffectCard(
                        reverbEnabled = editSettings.reverbEnabled,
                        onReverbEnabledChange = {
                            val next = editSettings.copy(reverbEnabled = it)
                            onUpdateEditSettings(next)
                            queueScopedEffect("Apply Reverb") { src, sr ->
                                audioProcessor.applyReverb(src, next.reverbRoomSize, next.reverbDamping, next.reverbMix, sr)
                            }
                        },
                        reverbRoomSize = editSettings.reverbRoomSize,
                        onReverbRoomSizeChange = {
                            val next = editSettings.copy(reverbRoomSize = it)
                            onUpdateEditSettings(next)
                            queueScopedEffect("Apply Reverb") { src, sr ->
                                audioProcessor.applyReverb(src, next.reverbRoomSize, next.reverbDamping, next.reverbMix, sr)
                            }
                        },
                        reverbDamping = editSettings.reverbDamping,
                        onReverbDampingChange = {
                            val next = editSettings.copy(reverbDamping = it)
                            onUpdateEditSettings(next)
                            queueScopedEffect("Apply Reverb") { src, sr ->
                                audioProcessor.applyReverb(src, next.reverbRoomSize, next.reverbDamping, next.reverbMix, sr)
                            }
                        },
                        reverbMix = editSettings.reverbMix,
                        onReverbMixChange = {
                            val next = editSettings.copy(reverbMix = it)
                            onUpdateEditSettings(next)
                            queueScopedEffect("Apply Reverb") { src, sr ->
                                audioProcessor.applyReverb(src, next.reverbRoomSize, next.reverbDamping, next.reverbMix, sr)
                            }
                        },
                        alwaysExpanded = true,
                        onApplySingleEffect = {
                            scopedTransform("Applied Reverb") { src ->
                                audioProcessor.applyReverb(src, editSettings.reverbRoomSize, editSettings.reverbDamping, editSettings.reverbMix, sampleRate)
                            }
                        }
                    )
                    StudioSingleEffectKey.COMPRESSOR -> CompressorEffectCard(
                        settings = fxSettings,
                        onSettingsChanged = { next ->
                            onUpdateFxSettings(next)
                            onUpdateEditSettings(editSettings.copy(studioFx = next))
                        },
                        alwaysExpanded = true,
                        onApplySingleEffect = {
                            scopedTransform("Applied Dynamics Compressor") { src ->
                                StudioAudioProcessor.applyCompressor(
                                    src,
                                    fxSettings.compressorThresholdDb,
                                    fxSettings.compressorRatio,
                                    fxSettings.compressorMakeupGainDb,
                                    peakLimiter = false
                                )
                            }
                        }
                    )
                    StudioSingleEffectKey.PEAK_LIMITER -> PeakLimiterEffectCard(
                        settings = fxSettings,
                        onSettingsChanged = { next ->
                            onUpdateFxSettings(next)
                            onUpdateEditSettings(editSettings.copy(studioFx = next))
                        },
                        alwaysExpanded = true,
                        onApplySingleEffect = {
                            scopedTransform("Applied Peak Limiter") { src ->
                                StudioAudioProcessor.applyTruePeakLimiter(src, fxSettings.peakLimiterCeilingDb)
                            }
                        }
                    )
                    StudioSingleEffectKey.FLANGER -> FlangerEffectCard(
                        settings = fxSettings,
                        onSettingsChanged = { next ->
                            onUpdateFxSettings(next)
                            onUpdateEditSettings(editSettings.copy(studioFx = next))
                        },
                        alwaysExpanded = true,
                        onApplySingleEffect = {
                            scopedTransform("Applied Flanger") { src ->
                                StudioAudioProcessor.applyFlanger(
                                    src,
                                    fxSettings.flangerRateHz,
                                    fxSettings.flangerDepthMs,
                                    fxSettings.flangerFeedback,
                                    fxSettings.flangerMix,
                                    sampleRate
                                )
                            }
                        }
                    )
                    StudioSingleEffectKey.CHORUS -> ChorusEffectCard(
                        settings = fxSettings,
                        onSettingsChanged = { next ->
                            onUpdateFxSettings(next)
                            onUpdateEditSettings(editSettings.copy(studioFx = next))
                        },
                        alwaysExpanded = true,
                        onApplySingleEffect = {
                            scopedTransform("Applied Chorus") { src ->
                                StudioAudioProcessor.applyChorus(
                                    src,
                                    fxSettings.chorusRateHz,
                                    fxSettings.chorusDepthMs,
                                    fxSettings.chorusMix,
                                    sampleRate
                                )
                            }
                        }
                    )
                    StudioSingleEffectKey.DISTORTION -> DistortionEffectCard(
                        settings = fxSettings,
                        onSettingsChanged = { next ->
                            onUpdateFxSettings(next)
                            onUpdateEditSettings(editSettings.copy(studioFx = next))
                        },
                        alwaysExpanded = true,
                        onApplySingleEffect = {
                            scopedTransform("Applied Overdrive Distortion") { src ->
                                StudioAudioProcessor.applyDistortion(src, fxSettings.distortionDrive, fxSettings.distortionTone)
                            }
                        }
                    )
                    StudioSingleEffectKey.EQ_7_BAND -> Eq7BandEffectCard(
                        settings = fxSettings,
                        onSettingsChanged = { next ->
                            onUpdateFxSettings(next)
                            onUpdateEditSettings(editSettings.copy(studioFx = next))
                        },
                        alwaysExpanded = true,
                        onApplySingleEffect = {
                            scopedTransform("Applied 7-Band Graphic EQ") { src ->
                                StudioAudioProcessor.apply7BandEq(
                                    src,
                                    fxSettings.eqBand60Hz,
                                    fxSettings.eqBand150Hz,
                                    fxSettings.eqBand400Hz,
                                    fxSettings.eqBand1kHz,
                                    fxSettings.eqBand2_5kHz,
                                    fxSettings.eqBand6kHz,
                                    fxSettings.eqBand15kHz
                                )
                            }
                        }
                    )
                    StudioSingleEffectKey.PITCH_POLARITY -> PitchPolarityEffectCard(
                        settings = fxSettings,
                        onSettingsChanged = { next ->
                            onUpdateFxSettings(next)
                            onUpdateEditSettings(editSettings.copy(studioFx = next))
                        },
                        onApplySingleEffect = {
                            scopedTransform("Applied Pitch and Polarity") { src ->
                                var out = src
                                if (fxSettings.pitchShiftSemitones != 0) {
                                    out = StudioAudioProcessor.applyPitchShift(out, fxSettings.pitchShiftSemitones)
                                }
                                if (fxSettings.invertPhase) {
                                    out = AudioEffectsProEngine.invertPhase(out, sampleRate = sampleRate)
                                }
                                out
                            }
                        }
                    )
                    null -> Unit
                }
            }
            return@Column
        }

        // ================= CATEGORY SECTIONS =================

        // 1. AUDIO REPAIR SECTION
        if (activeCategory == EffectsWorkspaceCategory.ALL || activeCategory == EffectsWorkspaceCategory.REPAIR) {
            AdaptiveNoiseReductionPanel(
                params = denoiseParams,
                onParamsChange = { next ->
                    onUpdateEditSettings(
                        editSettings.copy(
                            noiseReductionEnabled = !next.bypass,
                            noiseThresholdDb = next.thresholdDb,
                            noiseReductionDb = next.reductionDb,
                            noiseSmoothing = next.smoothing,
                            noiseVoiceFocus = next.voiceDialogueFocus,
                            noiseBypass = next.bypass,
                            noiseFftSize = next.fftSize
                        )
                    )
                    val capturedProf = activeNoiseProfile
                    queueScopedEffect("Adaptive Spectral De-Noise") { src, sr ->
                        AdaptiveSpectralDenoiser.processOffline(
                            samples = src,
                            sampleRate = sr,
                            channels = 1,
                            params = next.copy(bypass = false),
                            noiseProfile = capturedProf
                        )
                    }
                },
                learnedProfile = activeNoiseProfile,
                isPlayingLivePreview = isAbPlayingPreview && isPlayingAudio,
                onToggleLivePreview = {
                    if (isAbPlayingPreview && isPlayingAudio) {
                        isAbPlayingPreview = false
                        onStopPreview?.invoke()
                    } else {
                        val region = if (isSubRange) {
                            StudioAudioProcessor.cropToSelection(pcm, trimStartMs, trimEndMs, sampleRate)
                        } else pcm
                        if (denoiseParams.bypass) {
                            isAbPlayingPreview = true
                            onAuditionPreviewBuffer(region, "A/B Preview Original")
                        } else {
                            isAbPlayingPreview = true
                            val cleaned = AdaptiveSpectralDenoiser.processOffline(
                                samples = region,
                                sampleRate = sampleRate,
                                channels = 1,
                                params = denoiseParams,
                                noiseProfile = activeNoiseProfile
                            )
                            onAuditionPreviewBuffer(cleaned, "A/B Preview De-Noised")
                        }
                    }
                },
                onLearnNoiseProfile = {
                    val slice = if (isSubRange) {
                        StudioAudioProcessor.cropToSelection(pcm, trimStartMs, trimEndMs, sampleRate)
                    } else {
                        val endLearn = (1200L).coerceAtMost(durationMs)
                        StudioAudioProcessor.cropToSelection(pcm, 0L, endLearn, sampleRate)
                    }
                    val profile = AdaptiveSpectralDenoiser.captureNoiseProfile(slice, sampleRate, denoiseParams.fftSize)
                    updateNoiseProfile(profile)
                    if (profile != null) {
                        queueScopedEffect("Adaptive Spectral De-Noise (Learned Profile)") { src, sr ->
                            AdaptiveSpectralDenoiser.processOffline(
                                samples = src,
                                sampleRate = sr,
                                channels = 1,
                                params = denoiseParams.copy(bypass = false),
                                noiseProfile = profile
                            )
                        }
                    }
                    val msg = if (profile != null) {
                        "Captured noise profile: ${profile.bandSummary}"
                    } else {
                        "Selection too short to learn noise profile"
                    }
                    AccessibilityHelper.announceAction(view, context, msg)
                },
                onClearNoiseProfile = {
                    updateNoiseProfile(null)
                    AccessibilityHelper.announceAction(view, context, "Cleared learned noise profile, Auto Adaptive active")
                },
                onApplyOfflineClean = {
                    scopedTransform("Applied Adaptive Spectral De-Noise") { src ->
                        AdaptiveSpectralDenoiser.processOffline(
                            samples = src,
                            sampleRate = sampleRate,
                            channels = 1,
                            params = denoiseParams.copy(bypass = false),
                            noiseProfile = activeNoiseProfile
                        )
                    }
                },
                onApplyDeClick = {
                    scopedTransform("Applied De-Click and De-Crackle") { src ->
                        StudioAudioProcessor.deClickDeCrackle(src)
                    }
                },
                isEnabled = true,
                onEnabledChange = null
            )

            // Repair Utilities Card: Noise Gate, De-Hum 60Hz, De-Click, DC Offset, Filters, Censor
            val gateDb = remember(editSettings.noiseGateThreshold) {
                val raw = editSettings.noiseGateThreshold
                if (raw <= 0f) raw.coerceIn(-70f, -15f)
                else (20.0 * kotlin.math.log10(raw.coerceIn(0.001f, 0.9f).toDouble())).toFloat().coerceIn(-70f, -15f)
            }
            Card(
                modifier = Modifier.fillMaxWidth().testTag("card_fx_repair_tools"),
                colors = CardDefaults.cardColors(
                    containerColor = if (isHighContrast) Color(0xFF141414) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                )
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Audio Repair & Filters", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .accessibleToggleRow(view, "Studio Noise Gate", editSettings.noiseGateEnabled, "Silences background below threshold") {
                                onUpdateEditSettings(editSettings.copy(noiseGateEnabled = it))
                            },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Studio Noise Gate (${gateDb.roundToInt()} dB)", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Switch(
                            checked = editSettings.noiseGateEnabled,
                            onCheckedChange = { onUpdateEditSettings(editSettings.copy(noiseGateEnabled = it)) },
                            modifier = Modifier.testTag("switch_fx_noise_gate")
                        )
                    }
                    FeatureGuideButton(
                        featureTitle = "Studio Noise Gate",
                        onClick = { showNoiseGateGuide = true },
                        testTag = "btn_guide_fx_noise_gate"
                    )
                    AccessibleEffectSlider(
                        title = "Noise Gate Threshold",
                        value = gateDb,
                        onValueChange = { nextDb ->
                            onUpdateEditSettings(editSettings.copy(noiseGateThreshold = nextDb))
                            val lin = Math.pow(10.0, (nextDb / 20.0)).toFloat().coerceIn(0.002f, 0.4f)
                            queueScopedEffect("Noise Gate (${nextDb.roundToInt()} dB)") { src, sr ->
                                audioProcessor.applyNoiseGate(src, lin, sr)
                            }
                        },
                        valueRange = -70f..-15f,
                        step = 1f,
                        displayValue = "${gateDb.roundToInt()} dB",
                        spokenDescription = "Noise Gate threshold ${gateDb.roundToInt()} decibels",
                        testTag = "slider_fx_noise_gate_thresh"
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                scopedTransform("Applied Studio Noise Gate") { src ->
                                    val linearThresh = Math.pow(10.0, (gateDb / 20.0)).toFloat().coerceIn(0.002f, 0.4f)
                                    audioProcessor.applyNoiseGate(src, linearThresh, sampleRate)
                                }
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("btn_fx_apply_noise_gate")
                        ) { Text("Apply Gate") }

                        OutlinedButton(
                            onClick = {
                                scopedTransform("Removed 60 Hz Hum") { src ->
                                    StudioAudioProcessor.removeMainsHum(src, is50Hz = false, sampleRate = sampleRate)
                                }
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("btn_fx_de_hum")
                        ) { Text("De-Hum 60Hz") }

                        OutlinedButton(
                            onClick = { scopedTransform("Applied De-Click") { StudioAudioProcessor.deClickDeCrackle(it) } },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("btn_fx_de_click")
                        ) { Text("De-Click") }

                        OutlinedButton(
                            onClick = { scopedTransform("Removed DC Offset") { StudioAudioProcessor.removeDcOffset(it) } },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("btn_fx_dc_offset")
                        ) { Text("DC Offset") }

                        OutlinedButton(
                            onClick = { scopedTransform("Applied High-Pass 300 Hz") { StudioAudioProcessor.applyHighPassFilter(it, 300f, sampleRate) } },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("btn_fx_high_pass")
                        ) { Text("High-Pass 300Hz") }

                        OutlinedButton(
                            onClick = { scopedTransform("Applied Low-Pass 3 kHz") { StudioAudioProcessor.applyLowPassFilter(it, 3000f, sampleRate) } },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("btn_fx_low_pass")
                        ) { Text("Low-Pass 3kHz") }

                        OutlinedButton(
                            onClick = { scopedTransform("Applied Band-Pass Voice") { StudioAudioProcessor.applyBandPassFilter(it, 1200f, 1600f, sampleRate) } },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("btn_fx_band_pass")
                        ) { Text("Band-Pass Voice") }

                        OutlinedButton(
                            onClick = {
                                onApplyFullTrackTransform("Censored selection") { src ->
                                    val s = if (isSubRange) trimStartMs else 0L
                                    val e = if (isSubRange) trimEndMs else (1000L).coerceAtMost(durationMs)
                                    StudioAudioProcessor.muteSelection(src, s, e, sampleRate)
                                }
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("btn_fx_censor_mute")
                        ) { Text("Censor Selection") }
                    }
                }
            }
        }

        // 2. VOLUME / COMPRESSOR SECTION
        if (activeCategory == EffectsWorkspaceCategory.ALL || activeCategory == EffectsWorkspaceCategory.VOLUME) {
            Card(
                modifier = Modifier.fillMaxWidth().testTag("card_fx_volume_tools"),
                colors = CardDefaults.cardColors(
                    containerColor = if (isHighContrast) Color(0xFF141414) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                )
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Volume, Normalization & Dynamics", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                    Button(
                        onClick = {
                            scopedTransform("Applied Auto Gain Leveler") { src ->
                                StudioAudioProcessor.applyAutoGain(src, sampleRate = sampleRate)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_fx_auto_gain")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Apply Auto Gain Leveler"
                            }
                    ) {
                        Text("Auto Gain (Even Speech & Music)", fontWeight = FontWeight.Bold)
                    }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { scopedTransform("Normalized Peak") { StudioAudioProcessor.normalize(it, 0.96f) } },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("btn_fx_norm_peak")
                        ) { Text("Normalize Peak") }

                        OutlinedButton(
                            onClick = { scopedTransform("Normalized RMS -16dB") { StudioAudioProcessor.normalizeRms(it, -16f) } },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("btn_fx_norm_rms")
                        ) { Text("Normalize RMS") }

                        OutlinedButton(
                            onClick = { scopedTransform("Normalized Loudness -16 LUFS") { StudioAudioProcessor.normalizeLufs(it, -16f, sampleRate) } },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("btn_fx_norm_lufs")
                        ) { Text("Normalize -16 LUFS") }

                        OutlinedButton(
                            onClick = {
                                onApplyFullTrackTransform("Applied Fade In") { src ->
                                    val e = if (isSubRange) trimEndMs else (1500L).coerceAtMost(durationMs)
                                    val s = if (isSubRange) trimStartMs else 0L
                                    StudioAudioProcessor.fadeInSelection(src, s, e, sampleRate)
                                }
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("btn_fx_fade_in")
                        ) { Text("Fade In") }

                        OutlinedButton(
                            onClick = {
                                onApplyFullTrackTransform("Applied Fade Out") { src ->
                                    val e = if (isSubRange) trimEndMs else durationMs
                                    val s = if (isSubRange) trimStartMs else (durationMs - 1500L).coerceAtLeast(0L)
                                    StudioAudioProcessor.fadeOutSelection(src, s, e, sampleRate)
                                }
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("btn_fx_fade_out")
                        ) { Text("Fade Out") }

                        OutlinedButton(
                            onClick = { scopedTransform("Applied Expander") { StudioAudioProcessor.applyExpander(it) } },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("btn_fx_expander")
                        ) { Text("Expander") }

                        OutlinedButton(
                            onClick = {
                                onApplyFullTrackTransform("Applied Volume Shaping Bell Boost") { src ->
                                    val s = if (isSubRange) trimStartMs else 0L
                                    val e = if (isSubRange) trimEndMs else durationMs
                                    AudioEffectsProEngine.applyShapeVolume(src, s, e, AudioEffectsProEngine.VolumeShapeType.BOOST_PEAK, 0.45f, sampleRate)
                                }
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("btn_fx_volume_shape")
                        ) { Text("Volume Shape +") }
                    }

                    AccessibleEffectSlider(
                        title = "Custom Gain",
                        value = customGainDb,
                        onValueChange = { nextGain ->
                            customGainDb = nextGain
                            queueScopedEffect("Gain ${"%+.1f".format(nextGain)} dB") { src, sr ->
                                StudioAudioProcessor.applyGainDb(src, nextGain, sampleRate = sr)
                            }
                        },
                        valueRange = -18f..18f,
                        step = 0.5f,
                        displayValue = "%+.1f dB".format(customGainDb),
                        spokenDescription = "Custom gain ${"%+.1f".format(customGainDb)} decibels",
                        testTag = "slider_fx_custom_gain"
                    )
                    OutlinedButton(
                        onClick = {
                            scopedTransform("Applied ${"%+.1f".format(customGainDb)} dB Gain") { src ->
                                StudioAudioProcessor.applyGainDb(src, customGainDb, sampleRate = sampleRate)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_apply_gain")
                    ) { Text("Apply Custom Gain (${"%+.1f".format(customGainDb)} dB)") }
                }
            }
        }

        // 3. EQ & TONE SECTION
        if (activeCategory == EffectsWorkspaceCategory.ALL || activeCategory == EffectsWorkspaceCategory.EQ) {
            Card(
                modifier = Modifier.fillMaxWidth().testTag("card_fx_eq_presets"),
                colors = CardDefaults.cardColors(
                    containerColor = if (isHighContrast) Color(0xFF141414) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                )
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("EQ Presets", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        EqPreset.entries.forEach { preset ->
                            val selected = selectedEq == preset
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    onSelectEq(preset)
                                    onUpdateEditSettings(editSettings.copy(eqPreset = preset))
                                    queueScopedEffect("EQ Preset ${preset.name}") { src, sr ->
                                        audioProcessor.applyEqualizerPreset(src, preset, sr)
                                    }
                                    AccessibilityHelper.announceSelection(view, "EQ Preset", preset.name, context)
                                },
                                label = { Text(preset.name.replace('_', ' '), fontSize = 11.sp) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("chip_fx_eq_${preset.name.lowercase()}")
                                    .accessibleChipSemantics("EQ Preset ${preset.name}", selected)
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            scopedTransform("Applied EQ Preset ${selectedEq.name}") { src ->
                                audioProcessor.applyEqualizerPreset(src, selectedEq, sampleRate)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_apply_eq_preset")
                    ) { Text("Apply Selected EQ Preset") }
                }
            }
        }

        // 4. CREATIVE / VOICE ACTIONS SECTION (Reverse, Speed, Phase, Channels, Mechanize)
        if (activeCategory == EffectsWorkspaceCategory.ALL ||
            activeCategory == EffectsWorkspaceCategory.CREATIVE ||
            activeCategory == EffectsWorkspaceCategory.VOICE
        ) {
            Card(
                modifier = Modifier.fillMaxWidth().testTag("card_fx_creative_actions"),
                colors = CardDefaults.cardColors(
                    containerColor = if (isHighContrast) Color(0xFF141414) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                )
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Speed, Reverse, Voice & Channels", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (activeCategory == EffectsWorkspaceCategory.ALL || activeCategory == EffectsWorkspaceCategory.CREATIVE) {
                            OutlinedButton(
                                onClick = {
                                    scopedTransform("Reversed audio") { src ->
                                        StudioAudioProcessor.reverseAudio(src)
                                    }
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_fx_reverse")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = "Reverse audio selection or track"
                                    }
                            ) { Text("Reverse") }

                            OutlinedButton(
                                onClick = {
                                    scopedTransform("Inverted waveform phase") { src ->
                                        AudioEffectsProEngine.invertPhase(src, sampleRate = sampleRate)
                                    }
                                },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("btn_fx_invert_phase")
                            ) { Text("Invert Phase") }
                        }

                        if (activeCategory == EffectsWorkspaceCategory.ALL || activeCategory == EffectsWorkspaceCategory.VOICE) {
                            OutlinedButton(
                                onClick = {
                                    scopedTransform("Applied Mechanize robot modulation") { src ->
                                        StudioAudioProcessor.applyMechanize(src, 120f, 0.85f, sampleRate)
                                    }
                                },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("btn_fx_mechanize")
                            ) { Text("Mechanize") }
                        }
                    }

                    if (activeCategory == EffectsWorkspaceCategory.ALL || activeCategory == EffectsWorkspaceCategory.CREATIVE) {
                        AccessibleEffectSlider(
                            title = "Speed / Time Stretch",
                            value = customSpeed,
                            onValueChange = { nextSpd ->
                                customSpeed = nextSpd
                                queueScopedEffect("Speed ${"%.2fx".format(nextSpd)}", fullTrackOnly = true) { src, _ ->
                                    audioProcessor.applySpeed(src, nextSpd)
                                }
                            },
                            valueRange = 0.5f..2.0f,
                            step = 0.05f,
                            displayValue = "%.2fx".format(customSpeed),
                            spokenDescription = "Playback speed ${"%.2f".format(customSpeed)} times",
                            testTag = "slider_fx_speed"
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = {
                                    onApplyFullTrackTransform("Applied ${"%.2fx".format(customSpeed)} Speed") { src ->
                                        audioProcessor.applySpeed(src, customSpeed)
                                    }
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_fx_apply_speed")
                            ) { Text("Apply Speed") }

                            OutlinedButton(
                                onClick = {
                                    scopedTransform("Applied Channel Gain Balance") { src ->
                                        AudioEffectsProEngine.applyChannelMixer(src, panLeftGain, panRightGain)
                                    }
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_fx_channel_mix")
                            ) { Text("Channel Mix") }
                        }
                        FeatureGuideButton(
                            featureTitle = "Speed & Reverse",
                            onClick = { showSpeedReverseGuide = true },
                            testTag = "btn_guide_fx_speed_reverse"
                        )
                    }
                }
            }
        }

        // 5. INDIVIDUAL RACK PROCESSORS (Echo, Reverb, Compressor, Limiter, Flanger, Chorus, Distortion, 7-Band EQ, Pitch)
        val visibleRackKeys = remember(activeCategory) {
            StudioSingleEffectKey.entries.filter { activeCategory.matchesRackKey(it) }
        }
        if (visibleRackKeys.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth().testTag("card_fx_individual_rack_buttons"),
                colors = CardDefaults.cardColors(
                    containerColor = if (isHighContrast) Color(0xFF141414) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                )
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Individual Studio Rack Effects", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        visibleRackKeys.forEach { key ->
                            OutlinedButton(
                                onClick = {
                                    focusedRackKey = key
                                    focusedDspEffect = null
                                    showProChains = false
                                    AccessibilityHelper.announceAction(view, context, "Opened ${key.title} controls")
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_fx_tab_${key.tag}")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = "Open ${key.title}"
                                    }
                            ) {
                                Text(key.title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }

        // 6. ALL 20 PRO MASTERING & VOCAL DSP INDIVIDUAL BUTTONS + CHAIN BUILDER
        val visibleDspEffects = remember(activeCategory) {
            StudioDspEffectType.entries.filter { activeCategory.matchesDspEffect(it) }
        }
        Card(
            modifier = Modifier.fillMaxWidth().testTag("card_fx_pro_dsp_buttons"),
            colors = CardDefaults.cardColors(
                containerColor = if (isHighContrast) Color(0xFF141414) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            )
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Pro Mastering & Vocal DSP (${visibleDspEffects.size})", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    visibleDspEffects.forEach { effect ->
                        OutlinedButton(
                            onClick = {
                                focusedDspEffect = effect
                                showProChains = false
                                focusedRackKey = null
                                AccessibilityHelper.announceAction(view, context, "Opened ${effect.titleEn}")
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_fx_tab_dsp_${effect.id}")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Open ${effect.titleEn}"
                                }
                        ) {
                            Text(effect.titleEn, fontSize = 12.sp)
                        }
                    }

                    if (activeCategory == EffectsWorkspaceCategory.ALL || activeCategory == EffectsWorkspaceCategory.CREATIVE) {
                        Button(
                            onClick = {
                                showProChains = true
                                focusedDspEffect = null
                                focusedRackKey = null
                                AccessibilityHelper.announceAction(view, context, "Opened Pro Effect Chains Builder")
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_fx_tab_pro_chains")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Open Pro Effect Chains & Presets"
                                }
                        ) {
                            Text("Effect Chains & Presets", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    if (showSpeedReverseGuide) {
        SingleFeatureGuideDialog(
            topic = FeatureGuideTopic.AUDIO_EFFECT_SPEED_REVERSE,
            onDismiss = { showSpeedReverseGuide = false }
        )
    }
    if (showNoiseGateGuide) {
        SingleFeatureGuideDialog(
            topic = FeatureGuideTopic.AUDIO_EFFECT_NOISE_GATE,
            onDismiss = { showNoiseGateGuide = false }
        )
    }
}
