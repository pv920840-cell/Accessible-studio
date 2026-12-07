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
    var activePreviewKey by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(isPlayingAudio, isAuditioningPreview) {
        if (!isPlayingAudio || !isAuditioningPreview) {
            isAbPlayingPreview = false
            activePreviewKey = null
        }
    }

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

    fun toggleEffectPreview(key: String, label: String, transform: (ShortArray) -> ShortArray) {
        if (activePreviewKey == key && isPlayingAudio && isAuditioningPreview) {
            activePreviewKey = null
            onStopPreview?.invoke()
        } else {
            val region = if (isSubRange) {
                StudioAudioProcessor.cropToSelection(pcm, trimStartMs, trimEndMs, sampleRate)
            } else {
                pcm
            }
            activePreviewKey = key
            isAbPlayingPreview = false
            val previewPcm = transform(region)
            onAuditionPreviewBuffer(previewPcm, "Preview $label")
        }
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
                        onPreviewSingleEffect = {
                            toggleEffectPreview("rack_echo", "Echo Delay") { src ->
                                audioProcessor.applyEcho(src, editSettings.echoDelayMs, editSettings.echoFeedback, editSettings.echoMix, sampleRate)
                            }
                        },
                        isPreviewPlaying = activePreviewKey == "rack_echo" && isPlayingAudio && isAuditioningPreview,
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
                        onPreviewSingleEffect = {
                            toggleEffectPreview("rack_reverb", "Reverb") { src ->
                                audioProcessor.applyReverb(src, editSettings.reverbRoomSize, editSettings.reverbDamping, editSettings.reverbMix, sampleRate)
                            }
                        },
                        isPreviewPlaying = activePreviewKey == "rack_reverb" && isPlayingAudio && isAuditioningPreview,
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
                        onPreviewSingleEffect = {
                            toggleEffectPreview("rack_compressor", "Dynamics Compressor") { src ->
                                StudioAudioProcessor.applyCompressor(src, fxSettings.compressorThresholdDb, fxSettings.compressorRatio, fxSettings.compressorMakeupGainDb, peakLimiter = false)
                            }
                        },
                        isPreviewPlaying = activePreviewKey == "rack_compressor" && isPlayingAudio && isAuditioningPreview,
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
                        onPreviewSingleEffect = {
                            toggleEffectPreview("rack_peak_limiter", "Peak Limiter") { src ->
                                StudioAudioProcessor.applyTruePeakLimiter(src, fxSettings.peakLimiterCeilingDb)
                            }
                        },
                        isPreviewPlaying = activePreviewKey == "rack_peak_limiter" && isPlayingAudio && isAuditioningPreview,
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
                        onPreviewSingleEffect = {
                            toggleEffectPreview("rack_flanger", "Flanger") { src ->
                                StudioAudioProcessor.applyFlanger(src, fxSettings.flangerRateHz, fxSettings.flangerDepthMs, fxSettings.flangerFeedback, fxSettings.flangerMix, sampleRate)
                            }
                        },
                        isPreviewPlaying = activePreviewKey == "rack_flanger" && isPlayingAudio && isAuditioningPreview,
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
                        onPreviewSingleEffect = {
                            toggleEffectPreview("rack_chorus", "Chorus") { src ->
                                StudioAudioProcessor.applyChorus(src, fxSettings.chorusRateHz, fxSettings.chorusDepthMs, fxSettings.chorusMix, sampleRate)
                            }
                        },
                        isPreviewPlaying = activePreviewKey == "rack_chorus" && isPlayingAudio && isAuditioningPreview,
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
                        onPreviewSingleEffect = {
                            toggleEffectPreview("rack_distortion", "Distortion") { src ->
                                StudioAudioProcessor.applyDistortion(src, fxSettings.distortionDrive, fxSettings.distortionTone)
                            }
                        },
                        isPreviewPlaying = activePreviewKey == "rack_distortion" && isPlayingAudio && isAuditioningPreview,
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
                        onPreviewSingleEffect = {
                            toggleEffectPreview("rack_eq7band", "7-Band EQ") { src ->
                                StudioAudioProcessor.apply7BandEq(src, fxSettings.eqBand60Hz, fxSettings.eqBand150Hz, fxSettings.eqBand400Hz, fxSettings.eqBand1kHz, fxSettings.eqBand2_5kHz, fxSettings.eqBand6kHz, fxSettings.eqBand15kHz)
                            }
                        },
                        isPreviewPlaying = activePreviewKey == "rack_eq7band" && isPlayingAudio && isAuditioningPreview,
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
                        onPreviewSingleEffect = {
                            toggleEffectPreview("rack_pitch_polarity", "Pitch & Polarity") { src ->
                                var out = src
                                if (fxSettings.pitchShiftSemitones != 0) out = StudioAudioProcessor.applyPitchShift(out, fxSettings.pitchShiftSemitones)
                                if (fxSettings.invertPhase) out = AudioEffectsProEngine.invertPhase(out, sampleRate = sampleRate)
                                out
                            }
                        },
                        isPreviewPlaying = activePreviewKey == "rack_pitch_polarity" && isPlayingAudio && isAuditioningPreview,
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

            AudioRepairUtilitiesCard(
                sampleRate = sampleRate,
                editSettings = editSettings,
                audioProcessor = audioProcessor,
                activePreviewKey = if (isPlayingAudio && isAuditioningPreview) activePreviewKey else null,
                onTogglePreview = ::toggleEffectPreview,
                onUpdateEditSettings = onUpdateEditSettings,
                onQueueScopedEffect = ::queueScopedEffect,
                onScopedTransform = ::scopedTransform,
                onOpenNoiseGateGuide = { showNoiseGateGuide = true }
            )
        }

        // 2. VOLUME / COMPRESSOR SECTION
        if (activeCategory == EffectsWorkspaceCategory.ALL || activeCategory == EffectsWorkspaceCategory.VOLUME) {
            VolumeDynamicsCategoryCard(
                sampleRate = sampleRate,
                durationMs = durationMs,
                trimStartMs = trimStartMs,
                trimEndMs = trimEndMs,
                isSubRange = isSubRange,
                activePreviewKey = if (isPlayingAudio && isAuditioningPreview) activePreviewKey else null,
                onTogglePreview = ::toggleEffectPreview,
                onQueueScopedEffect = ::queueScopedEffect,
                onScopedTransform = ::scopedTransform,
                onFullTrackTransform = onApplyFullTrackTransform
            )
        }

        // 3. ECHO & REVERB INLINE CARDS (when Echo & Reverb category is selected)
        if (activeCategory == EffectsWorkspaceCategory.SPACE) {
            EchoEffectCard(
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
                onPreviewSingleEffect = {
                    toggleEffectPreview("space_echo", "Echo Delay") { src ->
                        audioProcessor.applyEcho(src, editSettings.echoDelayMs, editSettings.echoFeedback, editSettings.echoMix, sampleRate)
                    }
                },
                isPreviewPlaying = activePreviewKey == "space_echo" && isPlayingAudio && isAuditioningPreview,
                onApplySingleEffect = {
                    scopedTransform("Applied Echo delay") { src ->
                        audioProcessor.applyEcho(src, editSettings.echoDelayMs, editSettings.echoFeedback, editSettings.echoMix, sampleRate)
                    }
                }
            )
            ReverbEffectCard(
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
                onPreviewSingleEffect = {
                    toggleEffectPreview("space_reverb", "Reverb") { src ->
                        audioProcessor.applyReverb(src, editSettings.reverbRoomSize, editSettings.reverbDamping, editSettings.reverbMix, sampleRate)
                    }
                },
                isPreviewPlaying = activePreviewKey == "space_reverb" && isPlayingAudio && isAuditioningPreview,
                onApplySingleEffect = {
                    scopedTransform("Applied Reverb") { src ->
                        audioProcessor.applyReverb(src, editSettings.reverbRoomSize, editSettings.reverbDamping, editSettings.reverbMix, sampleRate)
                    }
                }
            )
        }

        // 4. EQ & TONE SECTION
        if (activeCategory == EffectsWorkspaceCategory.ALL || activeCategory == EffectsWorkspaceCategory.EQ) {
            EqToneCategoryCard(
                sampleRate = sampleRate,
                editSettings = editSettings,
                selectedEq = selectedEq,
                audioProcessor = audioProcessor,
                activePreviewKey = if (isPlayingAudio && isAuditioningPreview) activePreviewKey else null,
                onTogglePreview = ::toggleEffectPreview,
                onSelectEq = onSelectEq,
                onUpdateEditSettings = onUpdateEditSettings,
                onQueueScopedEffect = ::queueScopedEffect,
                onScopedTransform = ::scopedTransform
            )
        }

        // 5. VOICE & CREATIVE / CHANNELS SECTION
        if (activeCategory == EffectsWorkspaceCategory.ALL ||
            activeCategory == EffectsWorkspaceCategory.CREATIVE ||
            activeCategory == EffectsWorkspaceCategory.VOICE
        ) {
            VoiceAndCreativeCategoryCards(
                showVoice = activeCategory == EffectsWorkspaceCategory.ALL || activeCategory == EffectsWorkspaceCategory.VOICE,
                showCreative = activeCategory == EffectsWorkspaceCategory.ALL || activeCategory == EffectsWorkspaceCategory.CREATIVE,
                sampleRate = sampleRate,
                durationMs = durationMs,
                trimStartMs = trimStartMs,
                trimEndMs = trimEndMs,
                isSubRange = isSubRange,
                editSettings = editSettings,
                audioProcessor = audioProcessor,
                activePreviewKey = if (isPlayingAudio && isAuditioningPreview) activePreviewKey else null,
                onTogglePreview = ::toggleEffectPreview,
                onQueueScopedEffect = ::queueScopedEffect,
                onScopedTransform = ::scopedTransform,
                onFullTrackTransform = onApplyFullTrackTransform,
                onOpenSpeedReverseGuide = { showSpeedReverseGuide = true }
            )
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
