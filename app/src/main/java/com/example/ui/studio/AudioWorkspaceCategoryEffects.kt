package com.example.ui.studio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.accessibility.AccessibilityHelper
import com.example.data.EffectPanelSettingsStore
import com.example.accessibility.EffectProgress
import com.example.accessibility.accessibleChipSemantics
import com.example.accessibility.accessibleToggleRow
import com.example.audio.AudioEditSettings
import com.example.audio.AudioEffectsProEngine
import com.example.audio.EqPreset
import com.example.audio.ModelFreeRepairs
import com.example.audio.ProfileNoiseCleaner
import com.example.audio.StudioAudioProcessor
import com.example.audio.WsolaStretch
import com.example.audio.DeClickBlockTransform
import com.example.audio.DeHumBlockTransform
import com.example.audio.ExpanderBlockTransform
import com.example.audio.FilterSweepBlockTransform
import com.example.audio.HighPassBlockTransform
import com.example.audio.FilterCurveBlockTransform
import com.example.audio.FilterCurveEq
import com.example.audio.LowPassBlockTransform
import com.example.audio.BandPassBlockTransform
import com.example.audio.SingleBandParametricEqBlockTransform
import com.example.audio.SpectrumCutBlockTransform
import com.example.audio.ToneEqBlockTransform
import com.example.audio.StreamingAudioFile
import com.example.audio.WavAudioProcessor
import com.example.ui.components.AccessibleEffectSlider
import com.example.ui.components.EffectPanelPresetsCatalog
import com.example.ui.components.EffectPresetDropdown
import com.example.ui.components.EffectPresetResolver
import com.example.ui.components.FeatureGuideButton
import com.example.ui.components.ToneEqParams
import com.example.ui.theme.LocalHighContrast
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

enum class CategoryUtilityEffectKey(
    val tag: String,
    val title: String,
    val shortLabel: String,
    val category: EffectsWorkspaceCategory
) {
    // Audio Repair
    DE_PLOSIVE("de_plosive", "De-Plosive (Puffs on P and B)", "De-Plosive", EffectsWorkspaceCategory.REPAIR),
    MOUTH_DE_CLICK("mouth_de_click", "Mouth De-Click (Wet Mouth Clicks)", "Mouth De-Click", EffectsWorkspaceCategory.REPAIR),
    DE_CRACKLE("de_crackle", "De-Crackle (Dense Small Crackle)", "De-Crackle", EffectsWorkspaceCategory.REPAIR),
    DE_CLIP("de_clip", "De-Clip (Rebuilds Clipped Tops)", "De-Clip", EffectsWorkspaceCategory.REPAIR),
    DE_WIND("de_wind", "De-Wind (Wind and Handling Rumble)", "De-Wind", EffectsWorkspaceCategory.REPAIR),
    SPEECH_NOISE_MODE("speech_noise_mode", "Speech Noise Reduction (Learns the Noise Itself)", "Speech Noise", EffectsWorkspaceCategory.REPAIR),
    PODCAST_CLEAN("podcast_clean", "Podcast Clean", "Podcast Clean", EffectsWorkspaceCategory.REPAIR),
    AI_NOISE("ai_noise", "AI Noise Reduction", "AI Noise", EffectsWorkspaceCategory.REPAIR),
    DE_HUM("de_hum", "De-Hum & Mains Notch Filter", "De-Hum Notch", EffectsWorkspaceCategory.REPAIR),
    DE_CLICK("de_click", "Pop/Click Repair", "Pop/Click", EffectsWorkspaceCategory.REPAIR),
    DECLICK_FILTER("declick_filter", "De-Click Filter (Clicks and Cracks)", "De-Click Filter", EffectsWorkspaceCategory.REPAIR),
    DC_OFFSET("dc_offset", "DC Offset", "DC Offset", EffectsWorkspaceCategory.REPAIR),
    FILTER_CURVE("filter_curve", "Filter Curve EQ", "Filter Curve EQ", EffectsWorkspaceCategory.REPAIR),
    REPAIR_ASSISTANT("repair_assistant", "Repair Assistant (Runs Every Repair)", "Repair Assistant", EffectsWorkspaceCategory.REPAIR),

    // Volume / Compressor
    AUTO_GAIN("auto_gain", "Auto Gain & Volume Normalization", "Auto Gain & Norm", EffectsWorkspaceCategory.VOLUME),
    EXPANDER("expander", "Dynamic Expander", "Dynamic Expander", EffectsWorkspaceCategory.VOLUME),
    VOLUME_SHAPE_FADES("volume_shape", "Volume Shape & Fades", "Volume Shape & Fades", EffectsWorkspaceCategory.VOLUME),

    // EQ & Tone
    TONE_EQ("tone_eq", "Tone & EQ Presets", "Tone & EQ Presets", EffectsWorkspaceCategory.EQ),
    PARAMETRIC_EQ("parametric_eq", "Parametric EQ Band", "Parametric EQ Band", EffectsWorkspaceCategory.EQ),
    FILTER_SWEEP("filter_sweep", "Filter Sweep (HP / LP / Band)", "Filter Sweep", EffectsWorkspaceCategory.EQ),
    SPECTRUM_FILTER("spectrum_filter", "Spectrum Filter (Aimed Band Cut)", "Spectrum Filter", EffectsWorkspaceCategory.EQ),
    SMOOTHER("smoother", "Smoother (Softens Hard Edges)", "Smoother", EffectsWorkspaceCategory.EQ),
    INTERPOLATE("interpolate", "Interpolate (Fill a Marked Range)", "Interpolate", EffectsWorkspaceCategory.REPAIR),

    // Voice & Pitch
    TIME_STRETCH_PITCH("time_stretch", "Time Stretch & Voice Pitch", "Time Stretch & Pitch", EffectsWorkspaceCategory.VOICE),
    MECHANIZE("mechanize", "Mechanize (Robot Mod)", "Mechanize (Robot)", EffectsWorkspaceCategory.VOICE),

    // Creative FX & Channels
    SPEED_REVERSE("speed_reverse", "Speed & Reverse", "Speed & Reverse", EffectsWorkspaceCategory.CREATIVE),
    DOPPLER("doppler", "Doppler", "Doppler", EffectsWorkspaceCategory.CREATIVE),
    CHANNELS_PAN("channels_pan", "Channels, Stereo Pan & Phase", "Channels & Stereo", EffectsWorkspaceCategory.CREATIVE),
    CENSOR("censor", "Censor Selection Tool", "Censor Selection", EffectsWorkspaceCategory.CREATIVE)
}

@Composable
internal fun PreviewEffectButton(
    isPlaying: Boolean,
    label: String,
    testTag: String,
    onClick: () -> Unit
) {
    val view = LocalView.current
    OutlinedButton(
        onClick = {
            AccessibilityHelper.announceAction(
                view,
                message = if (isPlaying) "Stopped $label preview" else "Playing $label preview"
            )
            onClick()
        },
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag(testTag)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = if (isPlaying) "Stop $label Preview" else "Play $label Preview"
            }
    ) {
        Text(
            if (isPlaying) "Stop Preview" else "Play Preview ($label)",
            fontWeight = FontWeight.Bold,
            maxLines = 2
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CategoryUtilitySingleEffectPanel(
    effectKey: CategoryUtilityEffectKey,
    sampleRate: Int,
    durationMs: Long,
    trimStartMs: Long,
    trimEndMs: Long,
    isSubRange: Boolean,
    editSettings: AudioEditSettings,
    selectedEq: EqPreset,
    audioProcessor: WavAudioProcessor,
    activePreviewKey: String?,
    onTogglePreview: (key: String, label: String, transform: (ShortArray) -> ShortArray) -> Unit,
    onSelectEq: (EqPreset) -> Unit,
    onUpdateEditSettings: (AudioEditSettings) -> Unit,
    onQueueScopedEffect: (summary: String, fullTrackOnly: Boolean, fn: (ShortArray, Int) -> ShortArray) -> Unit,
    onScopedTransform: (label: String, fn: (ShortArray) -> ShortArray) -> Unit,
    /** Both channels together, for loudness normalisation on a stereo recording. */
    onScopedStereoTransform: ((label: String, fn: (ShortArray, ShortArray) -> Pair<ShortArray, ShortArray>) -> Unit)? = null,
    onFullTrackTransform: (label: String, fn: (ShortArray) -> ShortArray) -> Unit,
    onAfterApplyEffect: () -> Unit,
    onScopedCompute: ((fn: (ShortArray) -> ShortArray, onResult: (ShortArray) -> Unit) -> Unit)? = null,
    onOpenNoiseGateGuide: () -> Unit,
    onOpenSpeedReverseGuide: () -> Unit,
    measuredDcOffsetPct: Float = 0f,
    onApplyBlockTransform: ((announcement: String, transformFactory: () -> StreamingAudioFile.BlockTransform, fallbackTransform: (ShortArray) -> ShortArray) -> Unit)? = null
) {
    val context = LocalContext.current
    val view = LocalView.current
    val isHighContrast = LocalHighContrast.current
    val cardColors = CardDefaults.cardColors(
        containerColor = if (isHighContrast) Color(0xFF141414) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    )

    // Repair states
    val gateDb = remember(editSettings.noiseGateThreshold) {
        val raw = editSettings.noiseGateThreshold
        if (raw <= 0f) raw.coerceIn(-70f, -15f)
        else (20.0 * kotlin.math.log10(raw.coerceIn(0.001f, 0.9f).toDouble())).toFloat().coerceIn(-70f, -15f)
    }
    var plosiveStrength by EffectPanelSettingsStore.state("plosiveStrength", 0.7f)
    var clickStrength by EffectPanelSettingsStore.state("clickStrength", 0.6f)
    var crackleStrength by EffectPanelSettingsStore.state("crackleStrength", 0.6f)
    var clipStrength by EffectPanelSettingsStore.state("clipStrength", 0.7f)
    var windStrength by EffectPanelSettingsStore.state("windStrength", 0.7f)
    // 75 percent is the setting he approved: the subtraction amount there is exactly 8.
    var speechNrStrength by EffectPanelSettingsStore.state("speechNrStrength", 0.75f)
    var humFreqHz by EffectPanelSettingsStore.state("humFreqHz", 60f)
    var humBandwidthHz by EffectPanelSettingsStore.state("humBandwidthHz", 80f)
    var deClickSens by EffectPanelSettingsStore.state("deClickSens", 4200)
    var dcAutoZero by EffectPanelSettingsStore.state("dcAutoZero", true)
    var dcBiasShift by EffectPanelSettingsStore.state("dcBiasShift", 0f)
    // Filter Curve EQ: the preset that is loaded, and the five band gains added on top of it.
    var filterCurvePreset by EffectPanelSettingsStore.state("filterCurvePreset", "")
    var filterCurve100 by EffectPanelSettingsStore.state("filterCurve100", 0f)
    var filterCurve250 by EffectPanelSettingsStore.state("filterCurve250", 0f)
    var filterCurve1000 by EffectPanelSettingsStore.state("filterCurve1000", 0f)
    var filterCurve3500 by EffectPanelSettingsStore.state("filterCurve3500", 0f)
    var filterCurve8000 by EffectPanelSettingsStore.state("filterCurve8000", 0f)
    var dopplerIntensity by EffectPanelSettingsStore.state("dopplerIntensity", 0.70f)
    var dopplerProximity by EffectPanelSettingsStore.state("dopplerProximity", 0.75f)
    var dopplerPasses by EffectPanelSettingsStore.state("dopplerPasses", 1)

    // Volume states
    var customGainDb by remember { mutableFloatStateOf(3.0f) }
    var targetDbFs by remember { mutableFloatStateOf(-16f) }
    var loudnessBoostDb by remember { mutableFloatStateOf(4.0f) }
    var expanderThreshDb by remember { mutableFloatStateOf(-28f) }
    var expanderRatio by remember { mutableFloatStateOf(2.0f) }
    var shapeType by EffectPanelSettingsStore.state("shapeType", AudioEffectsProEngine.VolumeShapeType.BELL_BOOST)
    var shapeDepth by EffectPanelSettingsStore.state("shapeDepth", 0.45f)
    var fadeDurMs by EffectPanelSettingsStore.state("fadeDurMs", 1500L)

    // EQ states
    var paramHz by remember { mutableFloatStateOf(1000f) }
    var paramQ by remember { mutableFloatStateOf(1.4f) }
    var paramGainDb by remember { mutableFloatStateOf(0f) }
    var isBandStop by remember { mutableStateOf(false) }
    var hpCutoffHz by remember { mutableFloatStateOf(120f) }
    var lpCutoffHz by remember { mutableFloatStateOf(6500f) }
    var bandCenterHz by remember { mutableFloatStateOf(1500f) }
    var spectrumCentreHz by remember { mutableFloatStateOf(1000f) }
    var spectrumWidthOct by remember { mutableFloatStateOf(1.0f) }
    var spectrumDepthDb by remember { mutableFloatStateOf(12.0f) }
    var smootherAmount by EffectPanelSettingsStore.state("smootherAmount", 0.6f)
    var smootherThreshold by EffectPanelSettingsStore.state("smootherThreshold", 0.15f)
    var interpolateSmooth by remember { mutableStateOf(false) }

    // Voice & Creative states
    var timeStretchRate by remember { mutableFloatStateOf(1.0f) }
    var voicePitchSt by remember { mutableIntStateOf(0) }
    var mechanizeHz by remember { mutableFloatStateOf(120f) }
    var mechanizeDepth by remember { mutableFloatStateOf(0.85f) }
    var panLeftGain by remember { mutableFloatStateOf(1.0f) }
    var panRightGain by remember { mutableFloatStateOf(1.0f) }
    var stereoPan by remember { mutableFloatStateOf(0f) }
    var stereoWidth by remember { mutableFloatStateOf(0.55f) }
    var customSpeed by remember { mutableFloatStateOf(editSettings.speedMultiplier.coerceIn(0.5f, 2.0f)) }
    var reverseToggle by remember { mutableStateOf(editSettings.isReversed) }
    var censorMode by remember { mutableStateOf("BLEEP_1KHZ") }
    var censorHz by remember { mutableFloatStateOf(1000f) }

    fun applyScopedAndClose(label: String, fn: (ShortArray) -> ShortArray) {
        onScopedTransform(label, fn)
        onAfterApplyEffect()
    }

    fun applyBlockScopedAndClose(
        label: String,
        transformFactory: () -> StreamingAudioFile.BlockTransform,
        fn: (ShortArray) -> ShortArray
    ) {
        val blockRunner = onApplyBlockTransform
        if (!isSubRange && blockRunner != null) {
            blockRunner(label, transformFactory, fn)
        } else {
            onScopedTransform(label, fn)
        }
        onAfterApplyEffect()
    }

    /**
     * Applies the change and leaves the card open. The repairs use this: closing the card puts the
     * category list back the moment the press lands, which reads as the app leaving Effects on its
     * own, and it takes the card away before he can press again or move to the next repair.
     */
    fun applyScopedKeepPanel(label: String, fn: (ShortArray) -> ShortArray) {
        onScopedTransform(label, fn)
    }

    LaunchedEffect(
        effectKey,
        gateDb,
        plosiveStrength,
        clickStrength,
        crackleStrength,
        clipStrength,
        windStrength,
        speechNrStrength,
        humFreqHz,
        humBandwidthHz,
        deClickSens,
        dcAutoZero,
        dcBiasShift,
        dopplerIntensity,
        dopplerProximity,
        dopplerPasses,
        targetDbFs,
        expanderThreshDb,
        expanderRatio,
        shapeType,
        shapeDepth,
        selectedEq,
        editSettings.bassBoost,
        editSettings.trebleBoost,
        paramHz,
        paramQ,
        paramGainDb,
        isBandStop,
        hpCutoffHz,
        lpCutoffHz,
        bandCenterHz,
        spectrumCentreHz,
        spectrumWidthOct,
        spectrumDepthDb,
        smootherAmount,
        smootherThreshold,
        interpolateSmooth,
        timeStretchRate,
        voicePitchSt,
        mechanizeHz,
        mechanizeDepth,
        customSpeed,
        reverseToggle,
        panLeftGain,
        panRightGain,
        stereoPan,
        stereoWidth,
        censorMode,
        censorHz
    ) {
        when (effectKey) {
            CategoryUtilityEffectKey.DE_PLOSIVE -> {
                val strength = plosiveStrength
                onQueueScopedEffect("De-Plosive (${(strength * 100f).roundToInt()}%)", false) { src, sr ->
                    StudioAudioProcessor.dePlosive(src, sr, strength).pcm
                }
            }
            CategoryUtilityEffectKey.MOUTH_DE_CLICK -> {
                val strength = clickStrength
                onQueueScopedEffect("Mouth De-Click (${(strength * 100f).roundToInt()}%)", false) { src, sr ->
                    ModelFreeRepairs.mouthDeClick(src, sr, strength).pcm
                }
            }
            CategoryUtilityEffectKey.DE_CRACKLE -> {
                val strength = crackleStrength
                onQueueScopedEffect("De-Crackle (${(strength * 100f).roundToInt()}%)", false) { src, sr ->
                    ModelFreeRepairs.deCrackle(src, sr, strength).pcm
                }
            }
            CategoryUtilityEffectKey.DE_CLIP -> {
                val strength = clipStrength
                onQueueScopedEffect("De-Clip (${(strength * 100f).roundToInt()}%)", false) { src, sr ->
                    ModelFreeRepairs.deClip(src, sr, strength).pcm
                }
            }
            CategoryUtilityEffectKey.DE_WIND -> {
                val strength = windStrength
                onQueueScopedEffect("De-Wind (${(strength * 100f).roundToInt()}%)", false) { src, sr ->
                    ModelFreeRepairs.deWind(src, sr, strength).pcm
                }
            }
            CategoryUtilityEffectKey.SPEECH_NOISE_MODE -> {
                val strength = speechNrStrength
                onQueueScopedEffect("Speech Noise Reduction (${(strength * 100f).roundToInt()}%)", false) { src, sr ->
                    com.example.audio.ProfiledNoiseReduction.process(src, sr, strength).pcm
                }
            }
            CategoryUtilityEffectKey.PODCAST_CLEAN -> Unit
            CategoryUtilityEffectKey.AI_NOISE -> Unit
            CategoryUtilityEffectKey.REPAIR_ASSISTANT -> {
                onQueueScopedEffect("Repair Assistant", false) { src, sr ->
                    ModelFreeRepairs.repairAssistant(src, sr).pcm
                }
            }
            CategoryUtilityEffectKey.DE_HUM -> {
                val freq = humFreqHz; val bw = humBandwidthHz
                onQueueScopedEffect("De-Hum (${freq.roundToInt()} Hz)", false) { src, sr ->
                    if (freq <= 65f) StudioAudioProcessor.removeMainsHum(src, is50Hz = freq < 55f, sampleRate = sr)
                    else StudioAudioProcessor.applyNotchFilter(src, freq, bw, sr)
                }
            }
            CategoryUtilityEffectKey.DE_CLICK -> {
                val sens = deClickSens
                onQueueScopedEffect("Pop/Click Repair ($sens)", false) { src, _ ->
                    StudioAudioProcessor.deClickDeCrackle(src, sens)
                }
            }
            CategoryUtilityEffectKey.DECLICK_FILTER -> {
                onQueueScopedEffect("De-Click Filter", false) { src, _ ->
                    StudioAudioProcessor.deClickDeCrackle(src)
                }
            }
            CategoryUtilityEffectKey.INTERPOLATE -> {
                if (isSubRange) {
                    val sm = interpolateSmooth
                    val a = trimStartMs; val b = trimEndMs
                    onQueueScopedEffect("Interpolate (${((b - a) / 1000.0).coerceAtLeast(0.0).let { "%.2f".format(it) }} s)", false) { src, sr ->
                        StudioAudioProcessor.interpolateSelection(src, a, b, sm, sr)
                    }
                }
            }
            CategoryUtilityEffectKey.SMOOTHER -> {
                val a = smootherAmount; val t = smootherThreshold
                if (a > 0.01f) {
                    onQueueScopedEffect("Smoother (${(a * 100).roundToInt()}% at ${(t * 100).roundToInt()}%)", false) { src, _ ->
                        StudioAudioProcessor.applySmoother(src, a, t)
                    }
                }
            }
            CategoryUtilityEffectKey.SPECTRUM_FILTER -> {
                val c = spectrumCentreHz; val w = spectrumWidthOct; val d = spectrumDepthDb
                if (d > 0.1f) {
                    onQueueScopedEffect("Spectrum Cut (${d.roundToInt()} dB at ${c.roundToInt()} Hz)", false) { src, sr ->
                        StudioAudioProcessor.applySpectrumCut(src, c, w, d, sr)
                    }
                }
            }
            CategoryUtilityEffectKey.DC_OFFSET -> {
                val autoZero = dcAutoZero; val bias = dcBiasShift
                onQueueScopedEffect("DC Offset Correction", false) { src, _ ->
                    val centered = if (autoZero) StudioAudioProcessor.removeDcOffset(src) else src
                    if (abs(bias) < 0.002f) centered else {
                        val biasSamples = (bias.coerceIn(-0.2f, 0.2f) * 32767f).roundToInt()
                        ShortArray(centered.size) { idx -> (centered[idx] + biasSamples).coerceIn(-32767, 32767).toShort() }
                    }
                }
            }
            CategoryUtilityEffectKey.FILTER_CURVE -> Unit
            CategoryUtilityEffectKey.DOPPLER -> {
                val inten = dopplerIntensity; val prox = dopplerProximity; val pass = dopplerPasses
                onQueueScopedEffect("Doppler (${(inten * 100).roundToInt()}%)", false) { src, sr ->
                    AudioEffectsProEngine.applyDopplerMotion(src, inten, prox, pass, sr)
                }
            }
            CategoryUtilityEffectKey.AUTO_GAIN -> {
                val t = targetDbFs
                onQueueScopedEffect("Auto Gain (${t.roundToInt()} dBFS)", false) { src, sr ->
                    StudioAudioProcessor.applyAutoGain(src, targetRmsDb = t, sampleRate = sr)
                }
            }
            CategoryUtilityEffectKey.EXPANDER -> {
                val thresh = expanderThreshDb; val ratio = expanderRatio
                onQueueScopedEffect("Dynamic Expander (${thresh.roundToInt()} dB)", false) { src, _ ->
                    StudioAudioProcessor.applyExpander(src, thresh, ratio)
                }
            }
            CategoryUtilityEffectKey.VOLUME_SHAPE_FADES -> {
                val st = shapeType; val depth = shapeDepth
                onQueueScopedEffect("Volume Shape ${st.label}", false) { src, sr ->
                    val dur = ((src.size.toDouble() / sr.coerceAtLeast(8000)) * 1000.0).toLong().coerceAtLeast(1L)
                    AudioEffectsProEngine.applyShapeVolume(src, 0L, dur, st, depth, sr)
                }
            }
            CategoryUtilityEffectKey.TONE_EQ -> {
                val eq = selectedEq; val bass = editSettings.bassBoost; val treble = editSettings.trebleBoost
                onQueueScopedEffect("Tone & EQ (${eq.name})", false) { src, sr ->
                    var out = audioProcessor.applyEqualizerPreset(src, eq, sr)
                    if (bass > 0.02f || treble > 0.02f) {
                        out = StudioAudioProcessor.apply7BandEqualizer(out, bass * 6f, bass * 3f, 0f, 0f, treble * 3f, treble * 5f, treble * 6f, sr)
                    }
                    out
                }
            }
            CategoryUtilityEffectKey.PARAMETRIC_EQ -> {
                val hz = paramHz; val q = paramQ; val g = paramGainDb
                onQueueScopedEffect("Parametric EQ (${hz.roundToInt()} Hz)", false) { src, sr ->
                    AudioEffectsProEngine.applySingleBandParametricEq(src, hz, q, g, sr)
                }
            }
            CategoryUtilityEffectKey.FILTER_SWEEP -> {
                val bs = isBandStop; val bc = bandCenterHz; val hp = hpCutoffHz; val lp = lpCutoffHz
                onQueueScopedEffect("Filter Sweep", false) { src, sr ->
                    AudioEffectsProEngine.applyFilterSweep(src, bs, bc, hp, lp, sr)
                }
            }
            CategoryUtilityEffectKey.TIME_STRETCH_PITCH -> {
                val rate = timeStretchRate; val pitch = voicePitchSt
                onQueueScopedEffect("Time ${"%.2fx".format(rate)} & Pitch $pitch", false) { src, _ ->
                    var out = if (abs(rate - 1.0f) > 0.02f) audioProcessor.applySpeed(src, rate) else src
                    if (pitch != 0) out = StudioAudioProcessor.applyPitchShift(out, pitch)
                    out
                }
            }
            CategoryUtilityEffectKey.MECHANIZE -> {
                val hz = mechanizeHz; val depth = mechanizeDepth
                onQueueScopedEffect("Mechanize (${hz.roundToInt()} Hz)", false) { src, sr ->
                    StudioAudioProcessor.applyMechanize(src, hz, depth, sr)
                }
            }
            CategoryUtilityEffectKey.SPEED_REVERSE -> {
                val spd = customSpeed; val rev = reverseToggle
                onQueueScopedEffect("Speed ${"%.2fx".format(spd)}${if (rev) " + Reverse" else ""}", false) { src, _ ->
                    val s = if (abs(spd - 1.0f) > 0.02f) audioProcessor.applySpeed(src, spd) else src
                    if (rev) StudioAudioProcessor.reverseAudio(s) else s
                }
            }
            CategoryUtilityEffectKey.CHANNELS_PAN -> {
                val lg = panLeftGain; val rg = panRightGain; val pan = stereoPan; val width = stereoWidth
                onQueueScopedEffect("Channels & Stereo Mix", false) { src, sr ->
                    val ch = AudioEffectsProEngine.applyChannelMixer(src, lg, rg)
                    AudioEffectsProEngine.applyPanAndStereoCenter(ch, pan, width, sr)
                }
            }
            CategoryUtilityEffectKey.CENSOR -> {
                val m = censorMode; val f = censorHz
                onQueueScopedEffect("Censor ($m)", false) { src, sr ->
                    AudioEffectsProEngine.applyCensorEffect(src, m, f, sr)
                }
            }
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("card_single_fx_${effectKey.tag}"),
        colors = cardColors
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = effectKey.title,
                fontWeight = FontWeight.Black,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() }
            )

            when (effectKey) {
                CategoryUtilityEffectKey.DE_PLOSIVE -> {
                    Text(
                        text = "Ducks only the puff below 80 hertz, on the plosive itself, and leaves the " +
                            "voice's own low notes alone. Run this before any high-pass.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("txt_fx_de_plosive_note")
                    )
                    AccessibleEffectSlider(
                        title = "Plosive Strength",
                        value = plosiveStrength * 100f,
                        onValueChange = { plosiveStrength = (it / 100f).coerceIn(0f, 1f) },
                        valueRange = 0f..100f,
                        step = 5f,
                        displayValue = "${(plosiveStrength * 100f).roundToInt()} percent",
                        spokenDescription = "Plosive strength ${(plosiveStrength * 100f).roundToInt()} percent. " +
                            "Higher ducks the puff further.",
                        testTag = "slider_fx_de_plosive_strength"
                    )
                    PreviewEffectButton(activePreviewKey == "repair_de_plosive", "De-Plosive", "btn_fx_preview_de_plosive") {
                        onTogglePreview("repair_de_plosive", "De-Plosive") { src ->
                            StudioAudioProcessor.dePlosive(src, sampleRate, plosiveStrength).pcm
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            plosiveStrength = 0.7f
                            AccessibilityHelper.announceAction(view, message = "De-Plosive reset to its default, 70 percent.")
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_reset_de_plosive")
                    ) { Text("Reset slider", fontWeight = FontWeight.Bold) }
                    Button(
                        onClick = {
                            applyScopedKeepPanel("Applied De-Plosive") { src ->
                                val result = StudioAudioProcessor.dePlosive(src, sampleRate, plosiveStrength)
                                val sentence = if (result.count == 0) {
                                    "De-Plosive found no plosives at this strength. Try a higher strength."
                                } else {
                                    "De-Plosive applied. ${result.count} " + (if (result.count == 1) "plosive ducked. " else "plosives ducked. ") + "The first was at " +
                                        AccessibilityHelper.formatTimeSpoken(result.firstMs) + "."
                                }
                                AccessibilityHelper.announceAction(view, message = sentence)
                                result.pcm
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_apply_de_plosive")
                    ) { Text("Apply De-Plosive", fontWeight = FontWeight.Bold) }
                }

                CategoryUtilityEffectKey.MOUTH_DE_CLICK -> {
                    Text(
                        text = "Finds the small wet clicks a mouth makes between words and fills each one from the sound either side. Pop/Click Repair is for loud pops; use this one when the clicks are quiet and everywhere.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("txt_fx_mouth_de_click_note")
                    )
                    AccessibleEffectSlider(
                        title = "Mouth De-Click Strength",
                        value = clickStrength * 100f,
                        onValueChange = { clickStrength = (it / 100f).coerceIn(0f, 1f) },
                        valueRange = 0f..100f,
                        step = 5f,
                        displayValue = "${(clickStrength * 100f).roundToInt()} percent",
                        spokenDescription = "Mouth de-click strength ${(clickStrength * 100f).roundToInt()} percent.",
                        testTag = "slider_fx_mouth_de_click_strength"
                    )
                    OutlinedButton(
                        onClick = {
                            clickStrength = 0.6f
                            AccessibilityHelper.announceAction(view, message = "Mouth De-Click reset to its default.")
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_reset_mouth_de_click")
                    ) { Text("Reset slider", fontWeight = FontWeight.Bold) }
                    PreviewEffectButton(activePreviewKey == "repair_mouth_de_click", "Mouth De-Click", "btn_fx_preview_mouth_de_click") {
                        onTogglePreview("repair_mouth_de_click", "Mouth De-Click") { src ->
                            ModelFreeRepairs.mouthDeClick(src, sampleRate, clickStrength).pcm
                        }
                    }
                    Button(
                        onClick = {
                            applyScopedKeepPanel("Applied Mouth De-Click") { src ->
                                val result = ModelFreeRepairs.mouthDeClick(src, sampleRate, clickStrength)
                                val sentence = if (result.count == 0) {
                                    "Mouth De-Click found no mouth clicks at this strength. Try a higher strength."
                                } else {
                                    "Mouth De-Click applied. " + result.count + (if (result.count == 1) " mouth click repaired." else " mouth clicks repaired.") +
                                        AccessibilityHelper.formatTimeSpoken(result.firstMs) + "."
                                }
                                AccessibilityHelper.announceAction(view, message = sentence)
                                result.pcm
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_apply_mouth_de_click")
                    ) { Text("Apply Mouth De-Click", fontWeight = FontWeight.Bold) }
                }

                CategoryUtilityEffectKey.DE_CRACKLE -> {
                    Text(
                        text = "For dense, tiny crackle: old tape, a bad cable, a scratchy recording. It looks in a ten millisecond window and replaces only the few samples that are out of place, so consonants survive.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("txt_fx_de_crackle_note")
                    )
                    AccessibleEffectSlider(
                        title = "De-Crackle Strength",
                        value = crackleStrength * 100f,
                        onValueChange = { crackleStrength = (it / 100f).coerceIn(0f, 1f) },
                        valueRange = 0f..100f,
                        step = 5f,
                        displayValue = "${(crackleStrength * 100f).roundToInt()} percent",
                        spokenDescription = "De-crackle strength ${(crackleStrength * 100f).roundToInt()} percent.",
                        testTag = "slider_fx_de_crackle_strength"
                    )
                    OutlinedButton(
                        onClick = {
                            crackleStrength = 0.6f
                            AccessibilityHelper.announceAction(view, message = "De-Crackle reset to its default.")
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_reset_de_crackle")
                    ) { Text("Reset slider", fontWeight = FontWeight.Bold) }
                    PreviewEffectButton(activePreviewKey == "repair_de_crackle", "De-Crackle", "btn_fx_preview_de_crackle") {
                        onTogglePreview("repair_de_crackle", "De-Crackle") { src ->
                            ModelFreeRepairs.deCrackle(src, sampleRate, crackleStrength).pcm
                        }
                    }
                    Button(
                        onClick = {
                            applyScopedKeepPanel("Applied De-Crackle") { src ->
                                val result = ModelFreeRepairs.deCrackle(src, sampleRate, crackleStrength)
                                val sentence = if (result.count == 0) {
                                    "De-Crackle found no crackle at this strength. Try a higher strength."
                                } else {
                                    "De-Crackle applied. " + result.count + (if (result.count == 1) " crackle repaired." else " crackles repaired.") +
                                        AccessibilityHelper.formatTimeSpoken(result.firstMs) + "."
                                }
                                AccessibilityHelper.announceAction(view, message = sentence)
                                result.pcm
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_apply_de_crackle")
                    ) { Text("Apply De-Crackle", fontWeight = FontWeight.Bold) }
                }

                CategoryUtilityEffectKey.DE_CLIP -> {
                    Text(
                        text = "Finds flat-topped runs where the recording hit its ceiling and rebuilds the peak between the clean samples either side. Mild clipping is rebuilt well. Heavy clipping cannot be, and the result will still sound rough.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("txt_fx_de_clip_note")
                    )
                    AccessibleEffectSlider(
                        title = "De-Clip Strength",
                        value = clipStrength * 100f,
                        onValueChange = { clipStrength = (it / 100f).coerceIn(0f, 1f) },
                        valueRange = 0f..100f,
                        step = 5f,
                        displayValue = "${(clipStrength * 100f).roundToInt()} percent",
                        spokenDescription = "De-clip strength ${(clipStrength * 100f).roundToInt()} percent.",
                        testTag = "slider_fx_de_clip_strength"
                    )
                    OutlinedButton(
                        onClick = {
                            clipStrength = 0.7f
                            AccessibilityHelper.announceAction(view, message = "De-Clip reset to its default.")
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_reset_de_clip")
                    ) { Text("Reset slider", fontWeight = FontWeight.Bold) }
                    PreviewEffectButton(activePreviewKey == "repair_de_clip", "De-Clip", "btn_fx_preview_de_clip") {
                        onTogglePreview("repair_de_clip", "De-Clip") { src ->
                            ModelFreeRepairs.deClip(src, sampleRate, clipStrength).pcm
                        }
                    }
                    Button(
                        onClick = {
                            applyScopedKeepPanel("Applied De-Clip") { src ->
                                val result = ModelFreeRepairs.deClip(src, sampleRate, clipStrength)
                                val sentence = if (result.count == 0) {
                                    "De-Clip found nothing clipped at this strength. Try a higher strength."
                                } else {
                                    "De-Clip applied. " + result.count + (if (result.count == 1) " clipped run rebuilt." else " clipped runs rebuilt.") +
                                        AccessibilityHelper.formatTimeSpoken(result.firstMs) + "."
                                }
                                AccessibilityHelper.announceAction(view, message = sentence)
                                result.pcm
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_apply_de_clip")
                    ) { Text("Apply De-Clip", fontWeight = FontWeight.Bold) }
                }

                CategoryUtilityEffectKey.DE_WIND -> {
                    Text(
                        text = "Wind and handling noise are low and they last, unlike a plosive. Where the band below 150 hertz carries most of the sound for at least a tenth of a second, that band is ducked, with thirty millisecond ramps so the joins are inaudible.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("txt_fx_de_wind_note")
                    )
                    AccessibleEffectSlider(
                        title = "De-Wind Strength",
                        value = windStrength * 100f,
                        onValueChange = { windStrength = (it / 100f).coerceIn(0f, 1f) },
                        valueRange = 0f..100f,
                        step = 5f,
                        displayValue = "${(windStrength * 100f).roundToInt()} percent",
                        spokenDescription = "De-wind strength ${(windStrength * 100f).roundToInt()} percent.",
                        testTag = "slider_fx_de_wind_strength"
                    )
                    OutlinedButton(
                        onClick = {
                            windStrength = 0.7f
                            AccessibilityHelper.announceAction(view, message = "De-Wind reset to its default.")
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_reset_de_wind")
                    ) { Text("Reset slider", fontWeight = FontWeight.Bold) }
                    PreviewEffectButton(activePreviewKey == "repair_de_wind", "De-Wind", "btn_fx_preview_de_wind") {
                        onTogglePreview("repair_de_wind", "De-Wind") { src ->
                            ModelFreeRepairs.deWind(src, sampleRate, windStrength).pcm
                        }
                    }
                    Button(
                        onClick = {
                            applyScopedKeepPanel("Applied De-Wind") { src ->
                                val result = ModelFreeRepairs.deWind(src, sampleRate, windStrength)
                                val sentence = if (result.count == 0) {
                                    "De-Wind found no wind or handling noise at this strength. Try a higher strength."
                                } else {
                                    "De-Wind applied. " + result.count + (if (result.count == 1) " wind gust ducked." else " wind gusts ducked.") +
                                        AccessibilityHelper.formatTimeSpoken(result.firstMs) + "."
                                }
                                AccessibilityHelper.announceAction(view, message = sentence)
                                result.pcm
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_apply_de_wind")
                    ) { Text("Apply De-Wind", fontWeight = FontWeight.Bold) }
                }

                CategoryUtilityEffectKey.SPEECH_NOISE_MODE -> {
                    Text(
                        text = "Learns the noise of this selection band by band by itself, so you never record a " +
                            "noise sample first. It removes the watery artefact that plain spectral subtraction leaves, " +
                            "takes less from the bands a voice needs so the voice does not go thin, and it is tuned for " +
                            "speech. On a long selection it takes a minute or two. The Regular De-Noise and Voice " +
                            "Cleaner tools are unchanged and still there.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("txt_fx_speech_noise_note")
                    )
                    AccessibleEffectSlider(
                        title = "Noise strength",
                        value = speechNrStrength * 100f,
                        onValueChange = { speechNrStrength = (it / 100f).coerceIn(0f, 1f) },
                        valueRange = 0f..100f,
                        step = 5f,
                        displayValue = "${(speechNrStrength * 100f).roundToInt()} percent",
                        spokenDescription = "Noise strength ${(speechNrStrength * 100f).roundToInt()} percent. " +
                            "Higher removes more fan, lower keeps more room.",
                        testTag = "slider_fx_speech_noise_strength"
                    )
                    OutlinedButton(
                        onClick = {
                            speechNrStrength = 0.75f
                            AccessibilityHelper.announceAction(view, message = "Noise strength reset to 75 percent.")
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_reset_speech_noise")
                    ) { Text("Reset slider", fontWeight = FontWeight.Bold) }
                    // This is the slowest repair in the app: a minute of audio takes several seconds
                    // and five minutes takes half a minute or more, so both the preview and Apply say
                    // what they are doing instead of leaving a button that looks dead.
                    var nrRunning by remember { mutableStateOf(false) }
                    var nrPercent by remember { mutableIntStateOf(0) }
                    if (nrRunning) {
                        Text(
                            text = "Processing, $nrPercent percent. This stays until the selection is done.",
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.testTag("txt_fx_speech_noise_processing")
                        )
                    }
                    PreviewEffectButton(activePreviewKey == "repair_speech_noise", "Speech Noise", "btn_fx_preview_speech_noise") {
                        onTogglePreview("repair_speech_noise", "Speech Noise") { src ->
                            ProfileNoiseCleaner.process(src, sampleRate, speechNrStrength * 100f)?.pcm
                                ?: com.example.audio.ProfiledNoiseReduction.process(src, sampleRate, speechNrStrength).pcm
                        }
                    }
                    Button(
                        enabled = !nrRunning,
                        onClick = {
                            if (!nrRunning) {
                                nrRunning = true
                                nrPercent = 0
                                applyScopedKeepPanel("Applied Speech Noise Reduction") { src ->
                                    try {
                                        val cleaned = ProfileNoiseCleaner.process(src, sampleRate, speechNrStrength * 100f) { percent ->
                                            nrPercent = percent
                                            EffectProgress.report(percent)
                                        }
                                        if (cleaned != null) {
                                            AccessibilityHelper.announceAction(
                                                view,
                                                message = "Speech noise reduction applied. " + cleaned.detail
                                            )
                                            cleaned.pcm
                                        } else {
                                            val result = com.example.audio.ProfiledNoiseReduction.process(src, sampleRate, speechNrStrength) { percent ->
                                                nrPercent = percent
                                                EffectProgress.report(percent)
                                            }
                                            AccessibilityHelper.announceAction(
                                                view,
                                                message = "Speech noise reduction applied with the older cleaner. " + result.detail
                                            )
                                            result.pcm
                                        }
                                    } finally {
                                        nrRunning = false
                                    }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_apply_speech_noise")
                    ) {
                        Text(
                            text = if (nrRunning) "Processing, $nrPercent percent" else "Apply Speech Noise Reduction",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                CategoryUtilityEffectKey.PODCAST_CLEAN -> {
                    PodcastCleanPanel(
                        sampleRate = sampleRate,
                        onApply = { announcement, transform ->
                            applyScopedKeepPanel(announcement) { source -> transform(source, sampleRate) }
                        },
                        onTogglePreview = onTogglePreview,
                        activePreviewKey = activePreviewKey
                    )
                }

                CategoryUtilityEffectKey.AI_NOISE -> {
                    AiNoisePanel(
                        sampleRate = sampleRate,
                        onApply = { announcement, transform ->
                            applyScopedKeepPanel(announcement) { source -> transform(source, sampleRate) }
                        },
                        onFallback = { source, rate -> audioProcessor.applyNoiseReduction(source, 0.6f, rate) },
                        onTogglePreview = onTogglePreview,
                        activePreviewKey = activePreviewKey
                    )
                }

                CategoryUtilityEffectKey.REPAIR_ASSISTANT -> {
                    // Repair Everything prepares the repair and nothing else. It reports the amount
                    // it chose for each repair, the card shows those amounts as sliders, and Apply
                    // uses exactly what the sliders say. Zero means that repair does not run.
                    var repairRunning by remember { mutableStateOf(false) }
                    var repairPercent by remember { mutableIntStateOf(0) }
                    var prepared by remember { mutableStateOf(false) }
                    var plosiveAmount by remember { mutableFloatStateOf(0f) }
                    var mouthAmount by remember { mutableFloatStateOf(0f) }
                    var crackleAmount by remember { mutableFloatStateOf(0f) }
                    var clipAmount by remember { mutableFloatStateOf(0f) }
                    var windAmount by remember { mutableFloatStateOf(0f) }
                    var noiseAmount by remember { mutableFloatStateOf(0f) }
                    var chosenAmounts by remember { mutableStateOf(ModelFreeRepairs.RepairAmounts()) }
                    var spokenChosen by remember { mutableStateOf("") }
                    fun useAmounts(a: ModelFreeRepairs.RepairAmounts) {
                        chosenAmounts = a
                        plosiveAmount = a.plosive
                        mouthAmount = a.mouth
                        crackleAmount = a.crackle
                        clipAmount = a.clip
                        windAmount = a.wind
                        noiseAmount = a.noise
                    }
                    Text(
                        text = "No decisions to make. Repair Everything runs the repairs and reports how much " +
                            "of each it chose for this selection. The six sliders below show those amounts: " +
                            "change any of them, or set one to zero to leave that repair out. Apply uses what " +
                            "the sliders say. Play Preview auditions it.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("txt_fx_repair_assistant_note")
                    )
                    if (repairRunning) {
                        Text(
                            text = "Processing, $repairPercent percent. This stays until every repair has run.",
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.testTag("txt_fx_repair_assistant_processing")
                        )
                    } else if (prepared) {
                        Text(
                            text = "The repair is ready, with the amounts below. Press Apply to keep it.",
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.testTag("txt_fx_repair_assistant_ready")
                        )
                    }
                    PreviewEffectButton(activePreviewKey == "repair_assistant", "Repair Assistant", "btn_fx_preview_repair_assistant") {
                        onTogglePreview("repair_assistant", "Repair Assistant") { src ->
                            ModelFreeRepairs.repairAssistant(
                                src, sampleRate,
                                ModelFreeRepairs.RepairAmounts(
                                    plosiveAmount, mouthAmount, crackleAmount, clipAmount, windAmount, noiseAmount
                                )
                            ).pcm
                        }
                    }
                    Button(
                        enabled = !repairRunning,
                        onClick = {
                            val compute = onScopedCompute
                            if (!repairRunning && compute != null) {
                                repairRunning = true
                                repairPercent = 0
                                prepared = false
                                var measured: ModelFreeRepairs.RepairAmounts? = null
                                compute(
                                    { src ->
                                        try {
                                            val result = ModelFreeRepairs.repairAssistant(src, sampleRate) { percent ->
                                                repairPercent = percent
                                                EffectProgress.report(percent)
                                            }
                                            measured = result.amounts
                                            spokenChosen = result.detail
                                            result.pcm
                                        } finally {
                                            repairRunning = false
                                        }
                                    },
                                    {
                                        val a = measured
                                        if (a != null) useAmounts(a)
                                        prepared = true
                                        AccessibilityHelper.announceAction(
                                            view,
                                            message = spokenChosen + " The amounts are on the six sliders. Press Apply to keep it."
                                        )
                                    }
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_repair_everything")
                    ) {
                        Text(
                            text = if (repairRunning) "Processing, $repairPercent percent" else "Repair Everything",
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (prepared) {
                        AccessibleEffectSlider(
                            title = "De-Plosive Amount",
                            value = plosiveAmount * 100f,
                            onValueChange = { plosiveAmount = (it / 100f).coerceIn(0f, 1f) },
                            valueRange = 0f..100f,
                            step = 5f,
                            displayValue = "${(plosiveAmount * 100f).roundToInt()} percent",
                            spokenDescription = "De-Plosive amount ${(plosiveAmount * 100f).roundToInt()} percent. Zero leaves it out.",
                            testTag = "slider_fx_assistant_plosive"
                        )
                        AccessibleEffectSlider(
                            title = "Mouth De-Click Amount",
                            value = mouthAmount * 100f,
                            onValueChange = { mouthAmount = (it / 100f).coerceIn(0f, 1f) },
                            valueRange = 0f..100f,
                            step = 5f,
                            displayValue = "${(mouthAmount * 100f).roundToInt()} percent",
                            spokenDescription = "Mouth de-click amount ${(mouthAmount * 100f).roundToInt()} percent. Zero leaves it out.",
                            testTag = "slider_fx_assistant_mouth"
                        )
                        AccessibleEffectSlider(
                            title = "De-Crackle Amount",
                            value = crackleAmount * 100f,
                            onValueChange = { crackleAmount = (it / 100f).coerceIn(0f, 1f) },
                            valueRange = 0f..100f,
                            step = 5f,
                            displayValue = "${(crackleAmount * 100f).roundToInt()} percent",
                            spokenDescription = "De-crackle amount ${(crackleAmount * 100f).roundToInt()} percent. Zero leaves it out.",
                            testTag = "slider_fx_assistant_crackle"
                        )
                        AccessibleEffectSlider(
                            title = "De-Clip Amount",
                            value = clipAmount * 100f,
                            onValueChange = { clipAmount = (it / 100f).coerceIn(0f, 1f) },
                            valueRange = 0f..100f,
                            step = 5f,
                            displayValue = "${(clipAmount * 100f).roundToInt()} percent",
                            spokenDescription = "De-clip amount ${(clipAmount * 100f).roundToInt()} percent. Zero leaves it out.",
                            testTag = "slider_fx_assistant_clip"
                        )
                        AccessibleEffectSlider(
                            title = "De-Wind Amount",
                            value = windAmount * 100f,
                            onValueChange = { windAmount = (it / 100f).coerceIn(0f, 1f) },
                            valueRange = 0f..100f,
                            step = 5f,
                            displayValue = "${(windAmount * 100f).roundToInt()} percent",
                            spokenDescription = "De-wind amount ${(windAmount * 100f).roundToInt()} percent. Zero leaves it out.",
                            testTag = "slider_fx_assistant_wind"
                        )
                        AccessibleEffectSlider(
                            title = "Speech Noise Amount",
                            value = noiseAmount * 100f,
                            onValueChange = { noiseAmount = (it / 100f).coerceIn(0f, 1f) },
                            valueRange = 0f..100f,
                            step = 5f,
                            displayValue = "${(noiseAmount * 100f).roundToInt()} percent",
                            spokenDescription = "Speech noise amount ${(noiseAmount * 100f).roundToInt()} percent. " +
                                "It starts at zero, so noise reduction only runs if you raise it.",
                            testTag = "slider_fx_assistant_noise"
                        )
                        OutlinedButton(
                            onClick = {
                                useAmounts(chosenAmounts)
                                AccessibilityHelper.announceAction(
                                    view,
                                    message = "Amounts reset to what the assistant chose."
                                )
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_assistant_reset")
                        ) { Text("Reset to the assistant's amounts", fontWeight = FontWeight.Bold) }
                    }
                    // Apply is on the card the whole time, as he asked: it does nothing until the
                    // preparation has finished and the amounts are on the sliders.
                    Button(
                        enabled = prepared && !repairRunning,
                        onClick = {
                            val amounts = ModelFreeRepairs.RepairAmounts(
                                plosiveAmount, mouthAmount, crackleAmount, clipAmount, windAmount, noiseAmount
                            )
                            // Apply now finishes and leaves the card, the way every other card
                            // does. Staying open here is what left him with no way forward.
                            applyScopedAndClose("Applied Repair Assistant") { src ->
                                ModelFreeRepairs.repairAssistant(src, sampleRate, amounts).pcm
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_apply_repair_assistant")
                    ) { Text("Apply Repair Assistant", fontWeight = FontWeight.Bold) }
                }

                CategoryUtilityEffectKey.DE_HUM -> {
                    AccessibleEffectSlider(
                        title = "Hum Frequency (Hz)",
                        value = humFreqHz,
                        onValueChange = { humFreqHz = it },
                        valueRange = 50f..400f,
                        step = 5f,
                        displayValue = "${humFreqHz.roundToInt()} Hz",
                        spokenDescription = "${humFreqHz.roundToInt()} Hertz hum frequency",
                        testTag = "slider_fx_dehum_freq"
                    )
                    AccessibleEffectSlider(
                        title = "Notch Width (Hz)",
                        value = humBandwidthHz,
                        onValueChange = { humBandwidthHz = it },
                        valueRange = 40f..300f,
                        step = 10f,
                        displayValue = "${humBandwidthHz.roundToInt()} Hz",
                        spokenDescription = "${humBandwidthHz.roundToInt()} Hertz notch width",
                        testTag = "slider_fx_dehum_bw"
                    )
                    val runDeHum: (ShortArray) -> ShortArray = { src ->
                        if (humFreqHz <= 65f) StudioAudioProcessor.removeMainsHum(src, is50Hz = humFreqHz < 55f, sampleRate = sampleRate)
                        else StudioAudioProcessor.applyNotchFilter(src, humFreqHz, humBandwidthHz, sampleRate)
                    }
                    PreviewEffectButton(activePreviewKey == "repair_de_hum", "De-Hum", "btn_fx_preview_de_hum") {
                        onTogglePreview("repair_de_hum", "De-Hum", runDeHum)
                    }
                    EffectPresetDropdown(
                        effectId = "ws_dehum",
                        effectTitle = "De-Hum",
                        currentValues = EffectPanelPresetsCatalog.DeHumParams(humFreqHz, humBandwidthHz),
                        presets = EffectPanelPresetsCatalog.deHumPresets,
                        defaultOption = EffectPanelPresetsCatalog.deHumDefault,
                        valuesEqual = { a, b -> EffectPresetResolver.approxEqual(a.freqHz, b.freqHz, 2f) && EffectPresetResolver.approxEqual(a.bandwidthHz, b.bandwidthHz, 5f) },
                        onApplyPreset = { p -> humFreqHz = p.freqHz; humBandwidthHz = p.bandwidthHz }
                    )
                    OutlinedButton(
                        onClick = {
                            val p = EffectPanelPresetsCatalog.deHumDefault.values
                            humFreqHz = p.freqHz; humBandwidthHz = p.bandwidthHz
                            AccessibilityHelper.announceAction(view, message = "De-Hum reset to its defaults.")
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_reset_ws_dehum")
                    ) { Text("Reset sliders", fontWeight = FontWeight.Bold) }
                    Button(
                        onClick = {
                            val hz = humFreqHz
                            val bw = humBandwidthHz
                            applyBlockScopedAndClose(
                                label = "Applied De-Hum ${hz.roundToInt()} Hz",
                                transformFactory = { DeHumBlockTransform(hz, bw) }
                            ) { src ->
                                if (hz <= 65f) {
                                    StudioAudioProcessor.removeMainsHum(src, is50Hz = hz < 55f, sampleRate = sampleRate)
                                } else {
                                    StudioAudioProcessor.applyNotchFilter(src, hz, bw, sampleRate)
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_de_hum")
                    ) { Text("Apply De-Hum (${humFreqHz.roundToInt()} Hz)", fontWeight = FontWeight.Bold) }
                }

                CategoryUtilityEffectKey.DE_CLICK -> {
                    AccessibleEffectSlider(
                        title = "Pop/Click Sensitivity",
                        value = deClickSens.toFloat(),
                        onValueChange = { deClickSens = it.roundToInt() },
                        valueRange = 1500f..8000f,
                        step = 250f,
                        displayValue = "$deClickSens",
                        spokenDescription = "Pop and click sensitivity $deClickSens, lower removes more clicks, higher removes fewer",
                        testTag = "slider_fx_declick_sens"
                    )
                    PreviewEffectButton(activePreviewKey == "repair_de_click", "Pop/Click", "btn_fx_preview_de_click") {
                        val s = deClickSens
                        onTogglePreview("repair_de_click", "Pop/Click") { src -> StudioAudioProcessor.deClickDeCrackle(src, s) }
                    }
                    EffectPresetDropdown(
                        effectId = "ws_declick",
                        effectTitle = "Pop/Click",
                        currentValues = deClickSens,
                        presets = EffectPanelPresetsCatalog.deClickPresets,
                        defaultOption = EffectPanelPresetsCatalog.deClickDefault,
                        valuesEqual = { a, b -> abs(a - b) <= 150 },
                        onApplyPreset = { deClickSens = it }
                    )
                    OutlinedButton(
                        onClick = {
                            val it = EffectPanelPresetsCatalog.deClickDefault.values
                            deClickSens = it
                            AccessibilityHelper.announceAction(view, message = "Pop/Click reset to its defaults.")
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_reset_ws_declick")
                    ) { Text("Reset sliders", fontWeight = FontWeight.Bold) }
                    Button(
                        onClick = {
                            val s = deClickSens
                            applyBlockScopedAndClose(
                                label = "Applied Pop/Click Repair ($s)",
                                transformFactory = { DeClickBlockTransform(s) }
                            ) { src -> StudioAudioProcessor.deClickDeCrackle(src, s) }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_de_click")
                    ) { Text("Apply Pop/Click", fontWeight = FontWeight.Bold) }
                }

                CategoryUtilityEffectKey.DECLICK_FILTER -> {
                    // This is the De-Click button that used to sit beside Apply Noise Reduction.
                    // Same filter, same default sensitivity, same peak-safe result, one press.
                    Text(
                        text = "Removes clicks and cracks with the filter that was on the Noise " +
                            "Reduction panel. It runs at its own fixed sensitivity, so there is " +
                            "nothing to set here.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("txt_fx_declick_filter_note")
                    )
                    PreviewEffectButton(
                        activePreviewKey == "repair_declick_filter",
                        "De-Click Filter",
                        "btn_fx_preview_declick_filter"
                    ) {
                        onTogglePreview("repair_declick_filter", "De-Click Filter") { src ->
                            StudioAudioProcessor.deClickDeCrackle(src)
                        }
                    }
                    Button(
                        onClick = {
                            applyBlockScopedAndClose(
                                label = "Applied De-Click Filter",
                                transformFactory = { DeClickBlockTransform() }
                            ) { src -> StudioAudioProcessor.deClickDeCrackle(src) }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_declick_filter")
                    ) { Text("Apply De-Click Filter", fontWeight = FontWeight.Bold) }
                }

                CategoryUtilityEffectKey.FILTER_CURVE -> {
                    val bandGains = floatArrayOf(
                        filterCurve100,
                        filterCurve250,
                        filterCurve1000,
                        filterCurve3500,
                        filterCurve8000
                    )
                    val loadedPreset = FilterCurveEq.presets.firstOrNull { it.name == filterCurvePreset }
                    val curvePoints = loadedPreset?.points ?: emptyList()
                    FilterCurvePanel(
                        bandGains = bandGains,
                        onBandGain = { index, value ->
                            when (index) {
                                0 -> filterCurve100 = value
                                1 -> filterCurve250 = value
                                2 -> filterCurve1000 = value
                                3 -> filterCurve3500 = value
                                else -> filterCurve8000 = value
                            }
                        },
                        presetName = loadedPreset?.name,
                        onPreset = { name ->
                            filterCurvePreset = if (filterCurvePreset == name) "" else name
                            filterCurve100 = 0f
                            filterCurve250 = 0f
                            filterCurve1000 = 0f
                            filterCurve3500 = 0f
                            filterCurve8000 = 0f
                        },
                        onClearCurve = {
                            filterCurvePreset = ""
                            filterCurve100 = 0f
                            filterCurve250 = 0f
                            filterCurve1000 = 0f
                            filterCurve3500 = 0f
                            filterCurve8000 = 0f
                        },
                        onApply = {
                            val label = "Applied Filter Curve EQ: " +
                                FilterCurveEq.describe(loadedPreset?.name, bandGains)
                            applyBlockScopedAndClose(
                                label = label,
                                transformFactory = { FilterCurveBlockTransform(curvePoints, bandGains) }
                            ) { src -> FilterCurveEq.apply(src, sampleRate, curvePoints, bandGains) }
                        }
                    )
                }

                CategoryUtilityEffectKey.DC_OFFSET -> {
                    Text(
                        text = "Detected DC Offset: ${"%+.2f".format(measuredDcOffsetPct)}% (${if (abs(measuredDcOffsetPct) < 0.1f) "Centered" else "Bias present"})",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = if (abs(measuredDcOffsetPct) < 0.1f) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.testTag("txt_dc_offset_detected")
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .accessibleToggleRow(view, "Auto-Remove Detected DC Offset", dcAutoZero, "Centers waveform back to 0.0%") {
                                dcAutoZero = it
                            },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Auto-Center to 0.0%", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Switch(
                            checked = dcAutoZero,
                            onCheckedChange = { dcAutoZero = it },
                            modifier = Modifier.testTag("switch_fx_dc_auto_center")
                        )
                    }
                    AccessibleEffectSlider(
                        title = "Manual DC Bias Shift",
                        value = dcBiasShift,
                        onValueChange = { dcBiasShift = it },
                        valueRange = -0.15f..0.15f,
                        step = 0.005f,
                        displayValue = "${"%+.1f".format(dcBiasShift * 100)}%",
                        spokenDescription = "${"%+.1f".format(dcBiasShift * 100)} percent manual DC shift",
                        testTag = "slider_fx_dc_offset_shift"
                    )
                    val runDcOffset: (ShortArray) -> ShortArray = { src ->
                        val centered = if (dcAutoZero) StudioAudioProcessor.removeDcOffset(src) else src
                        if (abs(dcBiasShift) < 0.002f) {
                            centered
                        } else {
                            val biasSamples = (dcBiasShift.coerceIn(-0.2f, 0.2f) * 32767f).roundToInt()
                            ShortArray(centered.size) { idx ->
                                (centered[idx] + biasSamples).coerceIn(-32767, 32767).toShort()
                            }
                        }
                    }
                    PreviewEffectButton(activePreviewKey == "repair_dc_offset", "DC Offset", "btn_fx_preview_dc_offset") {
                        onTogglePreview("repair_dc_offset", "DC Offset", runDcOffset)
                    }
                    EffectPresetDropdown(
                        effectId = "ws_dc_offset",
                        effectTitle = "DC Offset",
                        currentValues = EffectPanelPresetsCatalog.DcOffsetParams(dcAutoZero, dcBiasShift),
                        presets = EffectPanelPresetsCatalog.dcOffsetPresets,
                        defaultOption = EffectPanelPresetsCatalog.dcOffsetDefault,
                        valuesEqual = { a, b -> a.removeDetected == b.removeDetected && EffectPresetResolver.approxEqual(a.customShiftPct, b.customShiftPct, 0.008f) },
                        onApplyPreset = { p -> dcAutoZero = p.removeDetected; dcBiasShift = p.customShiftPct }
                    )
                    OutlinedButton(
                        onClick = {
                            val p = EffectPanelPresetsCatalog.dcOffsetDefault.values
                            dcAutoZero = p.removeDetected; dcBiasShift = p.customShiftPct
                            AccessibilityHelper.announceAction(view, message = "DC Offset reset to its defaults.")
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_reset_ws_dc_offset")
                    ) { Text("Reset sliders", fontWeight = FontWeight.Bold) }
                    Button(
                        onClick = { applyScopedAndClose("Applied DC Offset Correction", runDcOffset) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_dc_offset")
                    ) { Text("Apply DC Offset", fontWeight = FontWeight.Bold) }
                }

                CategoryUtilityEffectKey.DOPPLER -> {
                    AccessibleEffectSlider(
                        title = "Doppler Intensity / Speed",
                        value = dopplerIntensity,
                        onValueChange = { dopplerIntensity = it },
                        valueRange = 0f..1f,
                        step = 0.05f,
                        displayValue = "${(dopplerIntensity * 100).roundToInt()}%",
                        spokenDescription = "${(dopplerIntensity * 100).roundToInt()} percent Doppler speed intensity",
                        testTag = "slider_fx_doppler_intensity"
                    )
                    AccessibleEffectSlider(
                        title = "Proximity Distance Sweep",
                        value = dopplerProximity,
                        onValueChange = { dopplerProximity = it },
                        valueRange = 0f..1f,
                        step = 0.05f,
                        displayValue = "${(dopplerProximity * 100).roundToInt()}%",
                        spokenDescription = "${(dopplerProximity * 100).roundToInt()} percent proximity distance sweep",
                        testTag = "slider_fx_doppler_proximity"
                    )
                    AccessibleEffectSlider(
                        title = "Flyby Passes",
                        value = dopplerPasses.toFloat(),
                        onValueChange = { dopplerPasses = it.roundToInt().coerceIn(1, 4) },
                        valueRange = 1f..4f,
                        step = 1f,
                        displayValue = "$dopplerPasses pass${if (dopplerPasses > 1) "es" else ""}",
                        spokenDescription = "$dopplerPasses Doppler flyby passes",
                        testTag = "slider_fx_doppler_passes"
                    )
                    val runDoppler: (ShortArray) -> ShortArray = { src ->
                        AudioEffectsProEngine.applyDopplerMotion(
                            samples = src,
                            dopplerIntensity = dopplerIntensity,
                            proximityDepth = dopplerProximity,
                            passes = dopplerPasses,
                            sampleRate = sampleRate
                        )
                    }
                    PreviewEffectButton(activePreviewKey == "creative_doppler", "Doppler", "btn_fx_preview_doppler") {
                        onTogglePreview("creative_doppler", "Doppler", runDoppler)
                    }
                    EffectPresetDropdown(
                        effectId = "ws_doppler",
                        effectTitle = "Doppler",
                        currentValues = EffectPanelPresetsCatalog.DopplerParams(dopplerIntensity, dopplerProximity, dopplerPasses),
                        presets = EffectPanelPresetsCatalog.dopplerPresets,
                        defaultOption = EffectPanelPresetsCatalog.dopplerDefault,
                        valuesEqual = { a, b ->
                            EffectPresetResolver.approxEqual(a.intensity, b.intensity) &&
                                EffectPresetResolver.approxEqual(a.proximityDepth, b.proximityDepth) &&
                                a.passes == b.passes
                        },
                        onApplyPreset = { p ->
                            dopplerIntensity = p.intensity
                            dopplerProximity = p.proximityDepth
                            dopplerPasses = p.passes
                        }
                    )
                    OutlinedButton(
                        onClick = {
                            val p = EffectPanelPresetsCatalog.dopplerDefault.values
                            dopplerIntensity = p.intensity
                            dopplerProximity = p.proximityDepth
                            dopplerPasses = p.passes
                            AccessibilityHelper.announceAction(view, message = "Doppler reset to its defaults.")
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_reset_ws_doppler")
                    ) { Text("Reset sliders", fontWeight = FontWeight.Bold) }
                    Button(
                        onClick = { applyScopedAndClose("Applied Doppler (${(dopplerIntensity * 100).roundToInt()}%)", runDoppler) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_apply_doppler")
                    ) { Text("Apply Doppler", fontWeight = FontWeight.Bold) }
                }

                CategoryUtilityEffectKey.AUTO_GAIN -> {
                    AccessibleEffectSlider(
                        title = "Target Loudness / Match Level",
                        value = targetDbFs,
                        onValueChange = { targetDbFs = it },
                        valueRange = -24f..-6f,
                        step = 1f,
                        displayValue = "${targetDbFs.roundToInt()} dBFS",
                        spokenDescription = "Target level ${targetDbFs.roundToInt()} decibels full scale",
                        testTag = "slider_fx_auto_gain_target"
                    )
                    AccessibleEffectSlider(
                        title = "Loudness Contour Boost",
                        value = loudnessBoostDb,
                        onValueChange = { loudnessBoostDb = it },
                        valueRange = 0f..12f,
                        step = 0.5f,
                        displayValue = "+%.1f dB".format(loudnessBoostDb),
                        spokenDescription = "Plus %.1f decibels loudness contour".format(loudnessBoostDb),
                        testTag = "slider_fx_loudness_boost"
                    )
                    AccessibleEffectSlider(
                        title = "Custom Gain",
                        value = customGainDb,
                        onValueChange = { nextGain ->
                            customGainDb = nextGain
                            onQueueScopedEffect("Gain ${"%+.1f".format(nextGain)} dB", false) { src, sr ->
                                StudioAudioProcessor.applyGainDb(src, nextGain, sampleRate = sr)
                            }
                        },
                        valueRange = -18f..18f,
                        step = 0.5f,
                        displayValue = "%+.1f dB".format(customGainDb),
                        spokenDescription = "Custom gain ${"%+.1f".format(customGainDb)} decibels",
                        testTag = "slider_fx_custom_gain"
                    )
                    PreviewEffectButton(activePreviewKey == "volume_match", "Volume & Auto Gain", "btn_fx_preview_volume_match") {
                        val t = targetDbFs
                        onTogglePreview("volume_match", "Auto Gain") { src -> StudioAudioProcessor.applyAutoGain(src, targetRmsDb = t, sampleRate = sampleRate) }
                    }
                    EffectPresetDropdown(
                        effectId = "ws_pro_volume",
                        effectTitle = "Volume & Loudness",
                        currentValues = EffectPanelPresetsCatalog.ProVolumeParams(targetDbFs, loudnessBoostDb, shapeType.ordinal.coerceAtMost(1)),
                        presets = EffectPanelPresetsCatalog.proVolumePresets,
                        defaultOption = EffectPanelPresetsCatalog.proVolumeDefault,
                        valuesEqual = { a, b -> EffectPresetResolver.approxEqual(a.matchTargetDb, b.matchTargetDb, 0.5f) && EffectPresetResolver.approxEqual(a.loudnessBoostDb, b.loudnessBoostDb, 0.3f) },
                        onApplyPreset = { p ->
                            targetDbFs = p.matchTargetDb
                            loudnessBoostDb = p.loudnessBoostDb
                            shapeType = AudioEffectsProEngine.VolumeShapeType.entries.getOrElse(p.shapeOrdinal) { AudioEffectsProEngine.VolumeShapeType.BELL_BOOST }
                        }
                    )
                    OutlinedButton(
                        onClick = {
                            val p = EffectPanelPresetsCatalog.proVolumeDefault.values
                            targetDbFs = p.matchTargetDb
                            loudnessBoostDb = p.loudnessBoostDb
                            shapeType = AudioEffectsProEngine.VolumeShapeType.entries.getOrElse(p.shapeOrdinal) { AudioEffectsProEngine.VolumeShapeType.BELL_BOOST }
                            AccessibilityHelper.announceAction(view, message = "Volume & Loudness reset to its defaults.")
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_reset_ws_pro_volume")
                    ) { Text("Reset sliders", fontWeight = FontWeight.Bold) }
                    Button(
                        onClick = {
                            val t = targetDbFs
                            applyScopedAndClose("Applied Auto Gain (${t.roundToInt()} dBFS)") { src ->
                                StudioAudioProcessor.applyAutoGain(src, targetRmsDb = t, sampleRate = sampleRate)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_auto_gain")
                            .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Apply Auto Gain Leveler" }
                    ) { Text("Apply Auto Gain (Even Speech & Music)", fontWeight = FontWeight.Bold) }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { applyScopedAndClose("Normalized Peak") { StudioAudioProcessor.normalize(it, 0.96f) } },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("btn_fx_norm_peak")
                        ) { Text("Normalize Peak") }
                        OutlinedButton(
                            onClick = { val t = targetDbFs; applyScopedAndClose("Normalized RMS ${t.roundToInt()}dB") { StudioAudioProcessor.normalizeRms(it, t) } },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("btn_fx_norm_rms")
                        ) { Text("Normalize RMS") }
                        OutlinedButton(
                            onClick = {
                                val t = targetDbFs
                                val stereoRunner = onScopedStereoTransform
                                if (stereoRunner != null && !isSubRange) {
                                    stereoRunner("Normalized ${t.roundToInt()} LUFS") { l, r ->
                                        StudioAudioProcessor.normalizeLufsStereo(l, r, t, sampleRate)
                                    }
                                    onAfterApplyEffect()
                                } else {
                                    applyScopedAndClose("Normalized ${t.roundToInt()} LUFS") { StudioAudioProcessor.normalizeLufs(it, t, sampleRate) }
                                }
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("btn_fx_norm_lufs")
                        ) { Text("Normalize LUFS") }
                        OutlinedButton(
                            onClick = {
                                val b = loudnessBoostDb
                                applyScopedAndClose("Applied Loudness Contour (+%.1f dB)".format(b)) { src ->
                                    AudioEffectsProEngine.applyLoudnessContour(src, b, sampleRate)
                                }
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("btn_fx_loudness_contour")
                        ) { Text("Loudness Contour") }
                        OutlinedButton(
                            onClick = {
                                val g = customGainDb
                                applyScopedAndClose("Applied ${"%+.1f".format(g)} dB Gain") { src -> StudioAudioProcessor.applyGainDb(src, g, sampleRate = sampleRate) }
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("btn_fx_apply_gain")
                        ) { Text("Apply Gain (${"%+.1f".format(customGainDb)} dB)") }
                    }
                }

                CategoryUtilityEffectKey.EXPANDER -> {
                    AccessibleEffectSlider(
                        title = "Expander Threshold",
                        value = expanderThreshDb,
                        onValueChange = { expanderThreshDb = it },
                        valueRange = -45f..-10f,
                        step = 1f,
                        displayValue = "${expanderThreshDb.roundToInt()} dB",
                        spokenDescription = "Expander threshold ${expanderThreshDb.roundToInt()} decibels",
                        testTag = "slider_fx_expander_thresh"
                    )
                    AccessibleEffectSlider(
                        title = "Expander Ratio",
                        value = expanderRatio,
                        onValueChange = { expanderRatio = it },
                        valueRange = 1.2f..4.0f,
                        step = 0.1f,
                        displayValue = "%.1f : 1".format(expanderRatio),
                        spokenDescription = "Expander ratio %.1f to 1".format(expanderRatio),
                        testTag = "slider_fx_expander_ratio"
                    )
                    PreviewEffectButton(activePreviewKey == "volume_expander", "Expander", "btn_fx_preview_expander") {
                        val t = expanderThreshDb; val r = expanderRatio
                        onTogglePreview("volume_expander", "Expander") { src -> StudioAudioProcessor.applyExpander(src, t, r) }
                    }
                    EffectPresetDropdown(
                        effectId = "ws_expander",
                        effectTitle = "Expander",
                        currentValues = EffectPanelPresetsCatalog.ExpanderParams(expanderThreshDb, expanderRatio),
                        presets = EffectPanelPresetsCatalog.expanderPresets,
                        defaultOption = EffectPanelPresetsCatalog.expanderDefault,
                        valuesEqual = { a, b -> EffectPresetResolver.approxEqual(a.thresholdDb, b.thresholdDb, 1f) && EffectPresetResolver.approxEqual(a.ratio, b.ratio, 0.1f) },
                        onApplyPreset = { p -> expanderThreshDb = p.thresholdDb; expanderRatio = p.ratio }
                    )
                    OutlinedButton(
                        onClick = {
                            val p = EffectPanelPresetsCatalog.expanderDefault.values
                            expanderThreshDb = p.thresholdDb; expanderRatio = p.ratio
                            AccessibilityHelper.announceAction(view, message = "Expander reset to its defaults.")
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_reset_ws_expander")
                    ) { Text("Reset sliders", fontWeight = FontWeight.Bold) }
                    Button(
                        onClick = {
                            val t = expanderThreshDb
                            val r = expanderRatio
                            applyBlockScopedAndClose(
                                label = "Applied Expander",
                                transformFactory = { ExpanderBlockTransform(t, r) }
                            ) { src -> StudioAudioProcessor.applyExpander(src, t, r) }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_expander")
                    ) { Text("Apply Expander", fontWeight = FontWeight.Bold) }
                }

                CategoryUtilityEffectKey.VOLUME_SHAPE_FADES -> {
                    Text("Volume Shape Presets", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        AudioEffectsProEngine.VolumeShapeType.entries.forEach { st ->
                            val sel = shapeType == st
                            FilterChip(
                                selected = sel,
                                onClick = {
                                    shapeType = st
                                    AccessibilityHelper.announceSelection(view, "Volume shape preset", st.label, context)
                                },
                                label = { Text(st.label, fontSize = 11.sp) },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("chip_fx_volume_shape_${st.name.lowercase()}")
                                    .accessibleChipSemantics("${st.label} volume shape", sel)
                            )
                        }
                    }
                    AccessibleEffectSlider(
                        title = "Shape Depth",
                        value = shapeDepth,
                        onValueChange = { shapeDepth = it },
                        valueRange = 0.10f..0.95f,
                        step = 0.05f,
                        displayValue = "${(shapeDepth * 100).roundToInt()}%",
                        spokenDescription = "${(shapeDepth * 100).roundToInt()} percent volume shape depth",
                        testTag = "slider_fx_volume_shape_depth"
                    )
                    AccessibleEffectSlider(
                        title = "Fade In / Out Duration",
                        value = fadeDurMs.toFloat(),
                        onValueChange = { fadeDurMs = it.roundToInt().toLong() },
                        valueRange = 200f..5000f,
                        step = 100f,
                        displayValue = "$fadeDurMs ms",
                        spokenDescription = "$fadeDurMs milliseconds fade duration",
                        testTag = "slider_fx_fade_duration"
                    )
                    PreviewEffectButton(activePreviewKey == "volume_shape", shapeType.label, "btn_fx_preview_volume_shape") {
                        val st = shapeType; val d = shapeDepth
                        onTogglePreview("volume_shape", st.label) { src ->
                            val dur = ((src.size.toDouble() / sampleRate.coerceAtLeast(8000)) * 1000.0).toLong().coerceAtLeast(1L)
                            AudioEffectsProEngine.applyShapeVolume(src, 0L, dur, st, d, sampleRate)
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val st = shapeType; val d = shapeDepth
                                applyScopedAndClose("Applied Volume Shape ${st.label}") { region ->
                                    val regDur = ((region.size.toDouble() / sampleRate.coerceAtLeast(8000)) * 1000.0).toLong().coerceAtLeast(1L)
                                    AudioEffectsProEngine.applyShapeVolume(region, 0L, regDur, st, d, sampleRate)
                                }
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("btn_fx_volume_shape")
                        ) { Text("Apply ${shapeType.label}", fontWeight = FontWeight.Bold) }
                        OutlinedButton(
                            onClick = {
                                val fd = fadeDurMs
                                if (isSubRange) {
                                    applyScopedAndClose("Applied Fade In to Selection") { region ->
                                        val regDur = ((region.size.toDouble() / sampleRate.coerceAtLeast(8000)) * 1000.0).toLong().coerceAtLeast(1L)
                                        StudioAudioProcessor.fadeInSelection(region, 0L, regDur, sampleRate)
                                    }
                                } else {
                                    onFullTrackTransform("Applied Fade In") { src ->
                                        StudioAudioProcessor.fadeInSelection(src, 0L, fd.coerceAtMost(durationMs), sampleRate)
                                    }
                                    onAfterApplyEffect()
                                }
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("btn_fx_fade_in")
                        ) { Text("Fade In") }
                        OutlinedButton(
                            onClick = {
                                val fd = fadeDurMs
                                if (isSubRange) {
                                    applyScopedAndClose("Applied Fade Out to Selection") { region ->
                                        val regDur = ((region.size.toDouble() / sampleRate.coerceAtLeast(8000)) * 1000.0).toLong().coerceAtLeast(1L)
                                        StudioAudioProcessor.fadeOutSelection(region, 0L, regDur, sampleRate)
                                    }
                                } else {
                                    onFullTrackTransform("Applied Fade Out") { src ->
                                        val s = (durationMs - fd).coerceAtLeast(0L)
                                        StudioAudioProcessor.fadeOutSelection(src, s, durationMs, sampleRate)
                                    }
                                    onAfterApplyEffect()
                                }
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("btn_fx_fade_out")
                        ) { Text("Fade Out") }
                    }
                }

                CategoryUtilityEffectKey.TONE_EQ -> {
                    AccessibleEffectSlider(
                        title = "Warm Bass Boost",
                        value = editSettings.bassBoost,
                        onValueChange = { onUpdateEditSettings(editSettings.copy(bassBoost = it)) },
                        valueRange = 0f..1f,
                        step = 0.05f,
                        displayValue = "${(editSettings.bassBoost * 100).roundToInt()}%",
                        spokenDescription = "${(editSettings.bassBoost * 100).roundToInt()} percent bass boost",
                        testTag = "slider_fx_tone_bass"
                    )
                    AccessibleEffectSlider(
                        title = "Crisp Treble Boost",
                        value = editSettings.trebleBoost,
                        onValueChange = { onUpdateEditSettings(editSettings.copy(trebleBoost = it)) },
                        valueRange = 0f..1f,
                        step = 0.05f,
                        displayValue = "${(editSettings.trebleBoost * 100).roundToInt()}%",
                        spokenDescription = "${(editSettings.trebleBoost * 100).roundToInt()} percent treble boost",
                        testTag = "slider_fx_tone_treble"
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        EqPreset.entries.forEach { preset ->
                            val selected = selectedEq == preset
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    onSelectEq(preset)
                                    onUpdateEditSettings(editSettings.copy(eqPreset = preset))
                                    onQueueScopedEffect("EQ Preset ${preset.name}", false) { src, sr -> audioProcessor.applyEqualizerPreset(src, preset, sr) }
                                    AccessibilityHelper.announceSelection(view, "EQ Preset", preset.name, context)
                                },
                                label = { Text(preset.name.replace('_', ' '), fontSize = 11.sp) },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("chip_fx_eq_${preset.name.lowercase()}")
                                    .accessibleChipSemantics("EQ Preset ${preset.name}", selected)
                            )
                        }
                    }
                    val applyToneEq: (ShortArray) -> ShortArray = { src ->
                        var out = audioProcessor.applyEqualizerPreset(src, selectedEq, sampleRate)
                        if (editSettings.bassBoost > 0.02f || editSettings.trebleBoost > 0.02f) {
                            out = StudioAudioProcessor.apply7BandEqualizer(out, editSettings.bassBoost * 6f, editSettings.bassBoost * 3f, 0f, 0f, editSettings.trebleBoost * 3f, editSettings.trebleBoost * 5f, editSettings.trebleBoost * 6f, sampleRate)
                        }
                        out
                    }
                    PreviewEffectButton(activePreviewKey == "eq_tone", "Tone & EQ", "btn_fx_preview_tone_eq") {
                        onTogglePreview("eq_tone", "Tone & EQ", applyToneEq)
                    }
                    EffectPresetDropdown(
                        effectId = "ws_tone_eq",
                        effectTitle = "Tone & EQ",
                        currentValues = ToneEqParams(editSettings.bassBoost, editSettings.trebleBoost, selectedEq),
                        presets = EffectPanelPresetsCatalog.toneEqPresets,
                        defaultOption = EffectPanelPresetsCatalog.toneEqDefault,
                        valuesEqual = { a, b ->
                            a.eqPreset == b.eqPreset && EffectPresetResolver.approxEqual(a.bassBoost, b.bassBoost) && EffectPresetResolver.approxEqual(a.trebleBoost, b.trebleBoost)
                        },
                        onApplyPreset = { p ->
                            onSelectEq(p.eqPreset)
                            onUpdateEditSettings(editSettings.copy(bassBoost = p.bassBoost, trebleBoost = p.trebleBoost, eqPreset = p.eqPreset))
                        }
                    )
                    OutlinedButton(
                        onClick = {
                            val p = EffectPanelPresetsCatalog.toneEqDefault.values
                            onSelectEq(p.eqPreset)
                            onUpdateEditSettings(editSettings.copy(bassBoost = p.bassBoost, trebleBoost = p.trebleBoost, eqPreset = p.eqPreset))
                            AccessibilityHelper.announceAction(view, message = "Tone & EQ reset to its defaults.")
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_reset_ws_tone_eq")
                    ) { Text("Reset sliders", fontWeight = FontWeight.Bold) }
                    Button(
                        onClick = {
                            val eq = selectedEq
                            val bass = editSettings.bassBoost
                            val treble = editSettings.trebleBoost
                            applyBlockScopedAndClose(
                                label = "Applied EQ Preset ${eq.name}",
                                transformFactory = {
                                    ToneEqBlockTransform(
                                        StudioAudioProcessor.eqPresetBandGains(eq),
                                        StudioAudioProcessor.bassTrebleBandGains(bass, treble)
                                    )
                                }
                            ) { src -> applyToneEq(src) }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_apply_eq_preset")
                    ) { Text("Apply Selected EQ & Tone", fontWeight = FontWeight.Bold) }
                }

                CategoryUtilityEffectKey.PARAMETRIC_EQ -> {
                    AccessibleEffectSlider("Center Frequency", paramHz, { paramHz = it }, 60f..12000f, 50f, "${paramHz.roundToInt()} Hz", "${paramHz.roundToInt()} Hertz center frequency", "slider_fx_param_eq_hz")
                    AccessibleEffectSlider("Bandwidth Q", paramQ, { paramQ = it }, 0.5f..5.0f, 0.1f, "%.1f Q".format(paramQ), "%.1f Q bandwidth".format(paramQ), "slider_fx_param_eq_q")
                    AccessibleEffectSlider("Band Gain", paramGainDb, { paramGainDb = it }, -12f..12f, 0.5f, "%+.1f dB".format(paramGainDb), "%+.1f decibels gain".format(paramGainDb), "slider_fx_param_eq_gain")
                    PreviewEffectButton(activePreviewKey == "eq_parametric", "Parametric EQ", "btn_fx_preview_parametric_eq") {
                        val h = paramHz; val q = paramQ; val g = paramGainDb
                        onTogglePreview("eq_parametric", "Parametric EQ") { src -> AudioEffectsProEngine.applySingleBandParametricEq(src, h, q, g, sampleRate) }
                    }
                    EffectPresetDropdown(
                        effectId = "ws_parametric_eq",
                        effectTitle = "Parametric EQ",
                        currentValues = com.example.ui.components.ParametricEqParams(paramHz, paramQ, paramGainDb),
                        presets = EffectPanelPresetsCatalog.parametricEqPresets,
                        defaultOption = EffectPanelPresetsCatalog.parametricEqDefault,
                        valuesEqual = { a, b -> EffectPresetResolver.approxEqual(a.hz, b.hz, 25f) && EffectPresetResolver.approxEqual(a.q, b.q, 0.1f) && EffectPresetResolver.approxEqual(a.gainDb, b.gainDb, 0.3f) },
                        onApplyPreset = { p -> paramHz = p.hz; paramQ = p.q; paramGainDb = p.gainDb }
                    )
                    OutlinedButton(
                        onClick = {
                            val p = EffectPanelPresetsCatalog.parametricEqDefault.values
                            paramHz = p.hz; paramQ = p.q; paramGainDb = p.gainDb
                            AccessibilityHelper.announceAction(view, message = "Parametric EQ reset to its defaults.")
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_reset_ws_parametric_eq")
                    ) { Text("Reset sliders", fontWeight = FontWeight.Bold) }
                    Button(
                        onClick = {
                            val h = paramHz; val q = paramQ; val g = paramGainDb
                            applyBlockScopedAndClose(
                                label = "Applied Parametric EQ (${h.roundToInt()} Hz)",
                                transformFactory = { SingleBandParametricEqBlockTransform(h, q, g) }
                            ) { src -> AudioEffectsProEngine.applySingleBandParametricEq(src, h, q, g, sampleRate) }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_apply_parametric_eq")
                    ) { Text("Apply Parametric EQ", fontWeight = FontWeight.Bold) }
                }

                CategoryUtilityEffectKey.FILTER_SWEEP -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().accessibleToggleRow(view, "Band-Stop Notch Mode", isBandStop) { isBandStop = it },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Band-Stop (Notch) Mode", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Switch(checked = isBandStop, onCheckedChange = { isBandStop = it }, modifier = Modifier.testTag("switch_fx_filter_bandstop"))
                    }
                    AccessibleEffectSlider("High-Pass Cutoff", hpCutoffHz, { hpCutoffHz = it }, 40f..1000f, 20f, "${hpCutoffHz.roundToInt()} Hz", "${hpCutoffHz.roundToInt()} Hertz high pass", "slider_fx_filter_hp")
                    AccessibleEffectSlider("Low-Pass Cutoff", lpCutoffHz, { lpCutoffHz = it }, 1500f..16000f, 250f, "${lpCutoffHz.roundToInt()} Hz", "${lpCutoffHz.roundToInt()} Hertz low pass", "slider_fx_filter_lp")
                    AccessibleEffectSlider("Band Center", bandCenterHz, { bandCenterHz = it }, 200f..6000f, 50f, "${bandCenterHz.roundToInt()} Hz", "${bandCenterHz.roundToInt()} Hertz band center", "slider_fx_filter_band_center")
                    PreviewEffectButton(activePreviewKey == "eq_filter_sweep", "Filter Sweep", "btn_fx_preview_filter_sweep") {
                        val bs = isBandStop; val bc = bandCenterHz; val hp = hpCutoffHz; val lp = lpCutoffHz
                        onTogglePreview("eq_filter_sweep", "Filter Sweep") { src -> AudioEffectsProEngine.applyFilterSweep(src, bs, bc, hp, lp, sampleRate) }
                    }
                    EffectPresetDropdown(
                        effectId = "ws_filter_sweep",
                        effectTitle = "Filter Sweep",
                        currentValues = EffectPanelPresetsCatalog.ProFilterSweepParams(isBandStop, bandCenterHz, hpCutoffHz, lpCutoffHz, 0f),
                        presets = EffectPanelPresetsCatalog.proFilterSweepPresets,
                        defaultOption = EffectPanelPresetsCatalog.proFilterSweepDefault,
                        valuesEqual = { a, b -> a.isBandStop == b.isBandStop && EffectPresetResolver.approxEqual(a.hpCutoffHz, b.hpCutoffHz, 20f) && EffectPresetResolver.approxEqual(a.lpCutoffHz, b.lpCutoffHz, 150f) },
                        onApplyPreset = { p -> isBandStop = p.isBandStop; bandCenterHz = p.bandCenterHz; hpCutoffHz = p.hpCutoffHz; lpCutoffHz = p.lpCutoffHz }
                    )
                    OutlinedButton(
                        onClick = {
                            val p = EffectPanelPresetsCatalog.proFilterSweepDefault.values
                            isBandStop = p.isBandStop; bandCenterHz = p.bandCenterHz; hpCutoffHz = p.hpCutoffHz; lpCutoffHz = p.lpCutoffHz
                            AccessibilityHelper.announceAction(view, message = "Filter Sweep reset to its defaults.")
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_reset_ws_filter_sweep")
                    ) { Text("Reset sliders", fontWeight = FontWeight.Bold) }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                val hp = hpCutoffHz
                                applyBlockScopedAndClose(
                                    label = "Applied High-Pass ${hp.roundToInt()} Hz",
                                    transformFactory = { HighPassBlockTransform(hp) }
                                ) { src -> StudioAudioProcessor.applyHighPassFilter(src, hp, sampleRate) }
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("btn_fx_high_pass")
                        ) { Text("High-Pass") }
                        OutlinedButton(
                            onClick = {
                                val lp = lpCutoffHz
                                applyBlockScopedAndClose(
                                    label = "Applied Low-Pass ${lp.roundToInt()} Hz",
                                    transformFactory = { LowPassBlockTransform(lp) }
                                ) { src -> StudioAudioProcessor.applyLowPassFilter(src, lp, sampleRate) }
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("btn_fx_low_pass")
                        ) { Text("Low-Pass") }
                        OutlinedButton(
                            onClick = {
                                val bc = bandCenterHz
                                applyBlockScopedAndClose(
                                    label = "Applied Band-Pass ${bc.roundToInt()} Hz",
                                    transformFactory = { BandPassBlockTransform(bc, 1600f) }
                                ) { src -> StudioAudioProcessor.applyBandPassFilter(src, bc, 1600f, sampleRate) }
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("btn_fx_band_pass")
                        ) { Text("Band-Pass") }
                        Button(
                            onClick = {
                                val bs = isBandStop; val bc = bandCenterHz; val hp = hpCutoffHz; val lp = lpCutoffHz
                                applyBlockScopedAndClose(
                                    label = "Applied Filter Sweep",
                                    transformFactory = { FilterSweepBlockTransform(bs, bc, hp, lp) }
                                ) { src -> AudioEffectsProEngine.applyFilterSweep(src, bs, bc, hp, lp, sampleRate) }
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("btn_fx_apply_filter_sweep")
                        ) { Text("Apply Sweep", fontWeight = FontWeight.Bold) }
                    }
                }

                CategoryUtilityEffectKey.SPECTRUM_FILTER -> {
                    AccessibleEffectSlider(
                        title = "Cut Centre Frequency",
                        value = spectrumCentreHz,
                        onValueChange = { spectrumCentreHz = it },
                        valueRange = 40f..12000f,
                        step = 10f,
                        displayValue = "${spectrumCentreHz.roundToInt()} Hz",
                        spokenDescription = "${spectrumCentreHz.roundToInt()} Hertz, centre of the cut",
                        testTag = "slider_fx_spectrum_centre"
                    )
                    AccessibleEffectSlider(
                        title = "Cut Width",
                        value = spectrumWidthOct,
                        onValueChange = { spectrumWidthOct = it },
                        valueRange = 0.25f..4f,
                        step = 0.25f,
                        displayValue = "%.2f octaves".format(spectrumWidthOct),
                        spokenDescription = "%.2f octaves wide".format(spectrumWidthOct),
                        testTag = "slider_fx_spectrum_width"
                    )
                    AccessibleEffectSlider(
                        title = "Cut Depth",
                        value = spectrumDepthDb,
                        onValueChange = { spectrumDepthDb = it },
                        valueRange = 0f..40f,
                        step = 1f,
                        displayValue = "${spectrumDepthDb.roundToInt()} dB",
                        spokenDescription = "${spectrumDepthDb.roundToInt()} decibels of cut, zero leaves it alone",
                        testTag = "slider_fx_spectrum_depth"
                    )
                    PreviewEffectButton(activePreviewKey == "eq_spectrum_cut", "Spectrum Filter", "btn_fx_preview_spectrum") {
                        val c = spectrumCentreHz; val w = spectrumWidthOct; val d = spectrumDepthDb
                        onTogglePreview("eq_spectrum_cut", "Spectrum Filter") { src -> StudioAudioProcessor.applySpectrumCut(src, c, w, d, sampleRate) }
                    }
                    EffectPresetDropdown(
                        effectId = "ws_spectrum_filter",
                        effectTitle = "Spectrum Filter",
                        currentValues = EffectPanelPresetsCatalog.SpectrumCutParams(spectrumCentreHz, spectrumWidthOct, spectrumDepthDb),
                        presets = EffectPanelPresetsCatalog.spectrumCutPresets,
                        defaultOption = EffectPanelPresetsCatalog.spectrumCutDefault,
                        valuesEqual = { a, b ->
                            EffectPresetResolver.approxEqual(a.centreHz, b.centreHz, 10f) &&
                                EffectPresetResolver.approxEqual(a.widthOctaves, b.widthOctaves, 0.05f) &&
                                EffectPresetResolver.approxEqual(a.depthDb, b.depthDb, 0.5f)
                        },
                        onApplyPreset = { p ->
                            spectrumCentreHz = p.centreHz; spectrumWidthOct = p.widthOctaves; spectrumDepthDb = p.depthDb
                        }
                    )
                    OutlinedButton(
                        onClick = {
                            val p = EffectPanelPresetsCatalog.spectrumCutDefault.values
                            spectrumCentreHz = p.centreHz; spectrumWidthOct = p.widthOctaves; spectrumDepthDb = p.depthDb
                            AccessibilityHelper.announceAction(view, message = "Spectrum Filter reset to its defaults.")
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_reset_ws_spectrum_filter")
                    ) { Text("Reset sliders", fontWeight = FontWeight.Bold) }
                    Button(
                        onClick = {
                            val c = spectrumCentreHz; val w = spectrumWidthOct; val d = spectrumDepthDb
                            val summary = "Spectrum Filter: cut ${d.roundToInt()} decibels at ${c.roundToInt()} hertz, ${ "%.2f".format(w) } octaves wide"
                            applyBlockScopedAndClose(
                                label = summary,
                                transformFactory = { SpectrumCutBlockTransform(c, w, d) }
                            ) { src -> StudioAudioProcessor.applySpectrumCut(src, c, w, d, sampleRate) }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_apply_spectrum_filter")
                    ) { Text("Apply Spectrum Cut", fontWeight = FontWeight.Bold) }
                }

                CategoryUtilityEffectKey.SMOOTHER -> {
                    AccessibleEffectSlider(
                        title = "Smoothing Amount",
                        value = smootherAmount,
                        onValueChange = { smootherAmount = it },
                        valueRange = 0f..1f,
                        step = 0.05f,
                        displayValue = "${(smootherAmount * 100).roundToInt()}%",
                        spokenDescription = "${(smootherAmount * 100).roundToInt()} percent smoothing, zero leaves it alone",
                        testTag = "slider_fx_smoother_amount"
                    )
                    AccessibleEffectSlider(
                        title = "Smoothing Threshold",
                        value = smootherThreshold,
                        onValueChange = { smootherThreshold = it },
                        valueRange = 0.02f..0.6f,
                        step = 0.01f,
                        displayValue = "${(smootherThreshold * 100).roundToInt()}%",
                        spokenDescription = "${(smootherThreshold * 100).roundToInt()} percent, lower smooths more of the sound",
                        testTag = "slider_fx_smoother_threshold"
                    )
                    PreviewEffectButton(activePreviewKey == "eq_smoother", "Smoother", "btn_fx_preview_smoother") {
                        val a = smootherAmount; val t = smootherThreshold
                        onTogglePreview("eq_smoother", "Smoother") { src -> StudioAudioProcessor.applySmoother(src, a, t) }
                    }
                    EffectPresetDropdown(
                        effectId = "ws_smoother",
                        effectTitle = "Smoother",
                        currentValues = EffectPanelPresetsCatalog.SmootherParams(smootherAmount, smootherThreshold),
                        presets = EffectPanelPresetsCatalog.smootherPresets,
                        defaultOption = EffectPanelPresetsCatalog.smootherDefault,
                        valuesEqual = { a, b ->
                            EffectPresetResolver.approxEqual(a.amount, b.amount, 0.03f) &&
                                EffectPresetResolver.approxEqual(a.threshold, b.threshold, 0.02f)
                        },
                        onApplyPreset = { p -> smootherAmount = p.amount; smootherThreshold = p.threshold }
                    )
                    OutlinedButton(
                        onClick = {
                            val p = EffectPanelPresetsCatalog.smootherDefault.values
                            smootherAmount = p.amount; smootherThreshold = p.threshold
                            AccessibilityHelper.announceAction(view, message = "Smoother reset to its defaults.")
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_reset_ws_smoother")
                    ) { Text("Reset sliders", fontWeight = FontWeight.Bold) }
                    Button(
                        onClick = {
                            val a = smootherAmount; val t = smootherThreshold
                            val summary = "Smoother: ${(a * 100).roundToInt()} percent smoothing above ${(t * 100).roundToInt()} percent variation"
                            applyScopedAndClose(summary) { src -> StudioAudioProcessor.applySmoother(src, a, t) }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_apply_smoother")
                    ) { Text("Apply Smoother", fontWeight = FontWeight.Bold) }
                }

                CategoryUtilityEffectKey.INTERPOLATE -> {
                    Text(
                        "Mark a start and end first, then this fills that whole range with a line drawn between the sound on either side of it.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().accessibleToggleRow(view, "Smooth curve", interpolateSmooth) { interpolateSmooth = it },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Smooth curve (S shape)", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Switch(checked = interpolateSmooth, onCheckedChange = { interpolateSmooth = it }, modifier = Modifier.testTag("switch_fx_interpolate_smooth"))
                    }
                    PreviewEffectButton(activePreviewKey == "repair_interpolate", "Interpolate", "btn_fx_preview_interpolate") {
                        val sm = interpolateSmooth; val a = trimStartMs; val b = trimEndMs
                        onTogglePreview("repair_interpolate", "Interpolate") { src ->
                            StudioAudioProcessor.interpolateSelection(src, a, b, sm, sampleRate)
                        }
                    }
                    EffectPresetDropdown(
                        effectId = "ws_interpolate",
                        effectTitle = "Interpolate",
                        currentValues = interpolateSmooth,
                        presets = EffectPanelPresetsCatalog.interpolatePresets,
                        defaultOption = EffectPanelPresetsCatalog.interpolateDefault,
                        valuesEqual = { a, b -> a == b },
                        onApplyPreset = { smooth -> interpolateSmooth = smooth }
                    )
                    OutlinedButton(
                        onClick = {
                            interpolateSmooth = EffectPanelPresetsCatalog.interpolateDefault.values
                            AccessibilityHelper.announceAction(view, message = "Interpolate reset to its defaults.")
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_reset_ws_interpolate")
                    ) { Text("Reset sliders", fontWeight = FontWeight.Bold) }
                    Button(
                        onClick = {
                            if (!isSubRange) {
                                AccessibilityHelper.announceAction(view, message = "Mark a start and an end first, then press Apply Interpolate.")
                            } else {
                                val sm = interpolateSmooth; val a = trimStartMs; val b = trimEndMs
                                val seconds = "%.2f".format(((b - a) / 1000.0).coerceAtLeast(0.0))
                                val summary = "Interpolate: filled $seconds seconds between ${a / 1000.0} and ${b / 1000.0}, ${if (sm) "smooth curve" else "straight line"}"
                                applyScopedAndClose(summary) { src ->
                                    StudioAudioProcessor.interpolateSelection(src, a, b, sm, sampleRate)
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_apply_interpolate")
                    ) { Text("Apply Interpolate", fontWeight = FontWeight.Bold) }
                }

                CategoryUtilityEffectKey.TIME_STRETCH_PITCH -> {
                    AccessibleEffectSlider("Time Stretch Rate", timeStretchRate, { timeStretchRate = it }, 0.5f..2.0f, 0.05f, "%.2fx".format(timeStretchRate), "Time stretch %.2f times".format(timeStretchRate), "slider_fx_time_stretch_rate")
                    AccessibleEffectSlider("Pitch Offset (Semitones)", voicePitchSt.toFloat(), { voicePitchSt = it.roundToInt() }, -12f..12f, 1f, "%+d st".format(voicePitchSt), "%+d semitones pitch".format(voicePitchSt), "slider_fx_voice_pitch_st")
                    val runTimePitch: (ShortArray) -> ShortArray = { src ->
                        var out = if (abs(timeStretchRate - 1.0f) > 0.02f) WsolaStretch.stretch(src, timeStretchRate, sampleRate) else src
                        if (voicePitchSt != 0) out = StudioAudioProcessor.applyPitchShift(out, voicePitchSt)
                        out
                    }
                    PreviewEffectButton(activePreviewKey == "voice_time_pitch", "Time & Pitch", "btn_fx_preview_time_stretch") {
                        onTogglePreview("voice_time_pitch", "Time & Pitch", runTimePitch)
                    }
                    EffectPresetDropdown(
                        effectId = "ws_pro_pitch_time",
                        effectTitle = "Time & Pitch",
                        currentValues = EffectPanelPresetsCatalog.ProPitchTimeParams(voicePitchSt.toFloat(), timeStretchRate, sampleRate, 1.0f),
                        presets = EffectPanelPresetsCatalog.proPitchTimePresets,
                        defaultOption = EffectPanelPresetsCatalog.proPitchTimeDefault,
                        valuesEqual = { a, b -> EffectPresetResolver.approxEqual(a.pitchSt, b.pitchSt, 0.3f) && EffectPresetResolver.approxEqual(a.timeRate, b.timeRate, 0.03f) },
                        onApplyPreset = { p -> voicePitchSt = p.pitchSt.roundToInt(); timeStretchRate = p.timeRate }
                    )
                    OutlinedButton(
                        onClick = {
                            val p = EffectPanelPresetsCatalog.proPitchTimeDefault.values
                            voicePitchSt = p.pitchSt.roundToInt(); timeStretchRate = p.timeRate
                            AccessibilityHelper.announceAction(view, message = "Time & Pitch reset to its defaults.")
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_reset_ws_pro_pitch_time")
                    ) { Text("Reset sliders", fontWeight = FontWeight.Bold) }
                    Button(
                        onClick = { applyScopedAndClose("Applied Time Stretch & Pitch", runTimePitch) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_apply_time_stretch")
                    ) { Text("Apply Time Stretch & Pitch", fontWeight = FontWeight.Bold) }
                }

                CategoryUtilityEffectKey.MECHANIZE -> {
                    AccessibleEffectSlider("Carrier Frequency", mechanizeHz, { mechanizeHz = it }, 40f..400f, 10f, "${mechanizeHz.roundToInt()} Hz", "${mechanizeHz.roundToInt()} Hertz robot carrier", "slider_fx_mechanize_hz")
                    AccessibleEffectSlider("Modulation Depth", mechanizeDepth, { mechanizeDepth = it }, 0.1f..1.0f, 0.05f, "${(mechanizeDepth * 100).roundToInt()}%", "${(mechanizeDepth * 100).roundToInt()} percent modulation", "slider_fx_mechanize_depth")
                    PreviewEffectButton(activePreviewKey == "voice_mechanize", "Mechanize", "btn_fx_preview_mechanize") {
                        val hz = mechanizeHz; val d = mechanizeDepth
                        onTogglePreview("voice_mechanize", "Mechanize") { src -> StudioAudioProcessor.applyMechanize(src, hz, d, sampleRate) }
                    }
                    EffectPresetDropdown(
                        effectId = "ws_mechanize",
                        effectTitle = "Mechanize",
                        currentValues = EffectPanelPresetsCatalog.MechanizeParams(mechanizeHz, mechanizeDepth),
                        presets = EffectPanelPresetsCatalog.mechanizePresets,
                        defaultOption = EffectPanelPresetsCatalog.mechanizeDefault,
                        valuesEqual = { a, b -> EffectPresetResolver.approxEqual(a.carrierHz, b.carrierHz, 5f) && EffectPresetResolver.approxEqual(a.depth, b.depth) },
                        onApplyPreset = { p -> mechanizeHz = p.carrierHz; mechanizeDepth = p.depth }
                    )
                    OutlinedButton(
                        onClick = {
                            val p = EffectPanelPresetsCatalog.mechanizeDefault.values
                            mechanizeHz = p.carrierHz; mechanizeDepth = p.depth
                            AccessibilityHelper.announceAction(view, message = "Mechanize reset to its defaults.")
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_reset_ws_mechanize")
                    ) { Text("Reset sliders", fontWeight = FontWeight.Bold) }
                    Button(
                        onClick = {
                            val hz = mechanizeHz; val d = mechanizeDepth
                            applyScopedAndClose("Applied Mechanize (${hz.roundToInt()} Hz)") { src -> StudioAudioProcessor.applyMechanize(src, hz, d, sampleRate) }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_mechanize")
                    ) { Text("Apply Mechanize", fontWeight = FontWeight.Bold) }
                }

                CategoryUtilityEffectKey.SPEED_REVERSE -> {
                    AccessibleEffectSlider(
                        title = "Speed / Time Stretch",
                        value = customSpeed,
                        onValueChange = { nextSpd ->
                            customSpeed = nextSpd
                            onQueueScopedEffect("Speed ${"%.2fx".format(nextSpd)}", false) { src, _ -> audioProcessor.applySpeed(src, nextSpd) }
                        },
                        valueRange = 0.5f..2.0f,
                        step = 0.05f,
                        displayValue = "%.2fx".format(customSpeed),
                        spokenDescription = "Playback speed ${"%.2f".format(customSpeed)} times",
                        testTag = "slider_fx_speed"
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().accessibleToggleRow(view, "Reverse Audio", reverseToggle) { reverseToggle = it },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Reverse Direction", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Switch(checked = reverseToggle, onCheckedChange = { reverseToggle = it }, modifier = Modifier.testTag("switch_fx_reverse_toggle"))
                    }
                    PreviewEffectButton(activePreviewKey == "creative_speed_rev", "Speed & Reverse", "btn_fx_preview_speed_reverse") {
                        val spd = customSpeed; val rev = reverseToggle
                        onTogglePreview("creative_speed_rev", "Speed & Reverse") { src ->
                            val s = if (abs(spd - 1.0f) > 0.02f) audioProcessor.applySpeed(src, spd) else src
                            if (rev) StudioAudioProcessor.reverseAudio(s) else s
                        }
                    }
                    EffectPresetDropdown(
                        effectId = "ws_speed_reverse",
                        effectTitle = "Speed & Reverse",
                        currentValues = com.example.ui.components.SpeedReverseParams(customSpeed, reverseToggle),
                        presets = EffectPanelPresetsCatalog.speedReversePresets,
                        defaultOption = EffectPanelPresetsCatalog.speedReverseDefault,
                        valuesEqual = { a, b -> a.isReversed == b.isReversed && EffectPresetResolver.approxEqual(a.speedMultiplier, b.speedMultiplier) },
                        onApplyPreset = { p -> customSpeed = p.speedMultiplier; reverseToggle = p.isReversed }
                    )
                    OutlinedButton(
                        onClick = {
                            val p = EffectPanelPresetsCatalog.speedReverseDefault.values
                            customSpeed = p.speedMultiplier; reverseToggle = p.isReversed
                            AccessibilityHelper.announceAction(view, message = "Speed & Reverse reset to its defaults.")
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_reset_ws_speed_reverse")
                    ) { Text("Reset sliders", fontWeight = FontWeight.Bold) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { val spd = customSpeed; applyScopedAndClose("Applied ${"%.2fx".format(spd)} Speed") { audioProcessor.applySpeed(it, spd) } },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_fx_apply_speed")
                        ) { Text("Apply Speed", fontWeight = FontWeight.Bold) }
                        OutlinedButton(
                            onClick = { applyScopedAndClose("Reversed audio") { StudioAudioProcessor.reverseAudio(it) } },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_fx_reverse")
                                .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Reverse audio selection or track" }
                        ) { Text("Reverse") }
                    }
                    FeatureGuideButton("Speed & Reverse", onOpenSpeedReverseGuide, testTag = "btn_guide_fx_speed_reverse")
                }

                CategoryUtilityEffectKey.CHANNELS_PAN -> {
                    AccessibleEffectSlider("Left Channel Gain", panLeftGain, { panLeftGain = it }, 0f..2.0f, 0.05f, "${(panLeftGain * 100).roundToInt()}%", "${(panLeftGain * 100).roundToInt()} percent left gain", "slider_fx_channel_left")
                    AccessibleEffectSlider("Right Channel Gain", panRightGain, { panRightGain = it }, 0f..2.0f, 0.05f, "${(panRightGain * 100).roundToInt()}%", "${(panRightGain * 100).roundToInt()} percent right gain", "slider_fx_channel_right")
                    AccessibleEffectSlider("Stereo Pan Balance", stereoPan, { stereoPan = it }, -1f..1f, 0.1f, "${(stereoPan * 100).roundToInt()}%", "Stereo pan ${(stereoPan * 100).roundToInt()} percent", "slider_fx_stereo_pan")
                    AccessibleEffectSlider("Stereo Center Width", stereoWidth, { stereoWidth = it }, 0f..1f, 0.05f, "${(stereoWidth * 100).roundToInt()}%", "Stereo width ${(stereoWidth * 100).roundToInt()} percent", "slider_fx_stereo_width")
                    val runChannels: (ShortArray) -> ShortArray = { src ->
                        val ch = AudioEffectsProEngine.applyChannelMixer(src, panLeftGain, panRightGain)
                        AudioEffectsProEngine.applyPanAndStereoCenter(ch, stereoPan, stereoWidth, sampleRate)
                    }
                    PreviewEffectButton(activePreviewKey == "creative_channels", "Channels & Pan", "btn_fx_preview_channels") {
                        onTogglePreview("creative_channels", "Channels & Pan", runChannels)
                    }
                    EffectPresetDropdown(
                        effectId = "ws_pro_channels",
                        effectTitle = "Channels & Stereo",
                        currentValues = EffectPanelPresetsCatalog.ProChannelsParams(panLeftGain, panRightGain, stereoPan, stereoWidth, 1.0f, 0.8f),
                        presets = EffectPanelPresetsCatalog.proChannelsPresets,
                        defaultOption = EffectPanelPresetsCatalog.proChannelsDefault,
                        valuesEqual = { a, b -> EffectPresetResolver.approxEqual(a.leftGain, b.leftGain) && EffectPresetResolver.approxEqual(a.rightGain, b.rightGain) && EffectPresetResolver.approxEqual(a.pan, b.pan) && EffectPresetResolver.approxEqual(a.centerWidth, b.centerWidth) },
                        onApplyPreset = { p -> panLeftGain = p.leftGain; panRightGain = p.rightGain; stereoPan = p.pan; stereoWidth = p.centerWidth }
                    )
                    OutlinedButton(
                        onClick = {
                            val p = EffectPanelPresetsCatalog.proChannelsDefault.values
                            panLeftGain = p.leftGain; panRightGain = p.rightGain; stereoPan = p.pan; stereoWidth = p.centerWidth
                            AccessibilityHelper.announceAction(view, message = "Channels & Stereo reset to its defaults.")
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_reset_ws_pro_channels")
                    ) { Text("Reset sliders", fontWeight = FontWeight.Bold) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { applyScopedAndClose("Applied Channel & Stereo Balance", runChannels) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_fx_channel_mix")
                        ) { Text("Apply Mix", fontWeight = FontWeight.Bold) }
                        OutlinedButton(
                            onClick = { applyScopedAndClose("Inverted waveform phase") { AudioEffectsProEngine.invertPhase(it, sampleRate = sampleRate) } },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_fx_invert_phase")
                        ) { Text("Invert Phase") }
                    }
                }

                CategoryUtilityEffectKey.CENSOR -> {
                    AccessibleEffectSlider("Bleep Tone Frequency", censorHz, { censorHz = it }, 400f..2500f, 50f, "${censorHz.roundToInt()} Hz", "${censorHz.roundToInt()} Hertz bleep tone", "slider_fx_censor_hz")
                    PreviewEffectButton(activePreviewKey == "creative_censor", "Censor Tool", "btn_fx_preview_censor") {
                        val m = censorMode; val f = censorHz
                        onTogglePreview("creative_censor", "Censor") { src -> AudioEffectsProEngine.applyCensorEffect(src, m, f, sampleRate) }
                    }
                    EffectPresetDropdown(
                        effectId = "ws_censor",
                        effectTitle = "Censor Tool",
                        currentValues = censorMode,
                        presets = EffectPanelPresetsCatalog.censorPresets,
                        defaultOption = EffectPanelPresetsCatalog.censorDefault,
                        valuesEqual = { a, b -> a == b },
                        onApplyPreset = { censorMode = it }
                    )
                    OutlinedButton(
                        onClick = {
                            val it = EffectPanelPresetsCatalog.censorDefault.values
                            censorMode = it
                            AccessibilityHelper.announceAction(view, message = "Censor Tool reset to its defaults.")
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_reset_ws_censor")
                    ) { Text("Reset sliders", fontWeight = FontWeight.Bold) }
                    Button(
                        onClick = {
                            val m = censorMode; val f = censorHz
                            if (isSubRange) {
                                applyScopedAndClose("Censored selection ($m)") { region ->
                                    AudioEffectsProEngine.applyCensorEffect(region, m, f, sampleRate)
                                }
                            } else {
                                onFullTrackTransform("Censored intro ($m)") { src ->
                                    val e = (1000L).coerceAtMost(durationMs)
                                    StudioAudioProcessor.applyToSelectionRange(src, 0L, e, sampleRate, fadeMs = 4) { region ->
                                        AudioEffectsProEngine.applyCensorEffect(region, m, f, sampleRate)
                                    }
                                }
                                onAfterApplyEffect()
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_fx_censor_mute")
                    ) { Text("Apply Censor to Selection", fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}
