package com.example.ui.studio

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.accessibility.AccessibilityHelper
import com.example.data.EffectPanelSettingsStore
import com.example.accessibility.EffectProgress
import com.example.accessibility.EffectSpeech
import com.example.util.StudioErrorReport
import com.example.accessibility.accessibleChipSemantics
import com.example.audio.AdaptiveSpectralDenoiser
import com.example.audio.NotchFinder
import com.example.audio.ChainedDenoiseBlockTransform
import com.example.audio.ChainedAfterBlockTransform
import com.example.audio.applyChainToArray
import com.example.audio.ExpanderBand
import com.example.audio.MultiBandExpander
import com.example.audio.PodcastCleaner
import com.example.audio.PodcastStrength
import com.example.audio.NeuralCleanerHolder
import com.example.audio.NeuralStrengthPreference
import com.example.audio.SpectrumCleanerBlockTransform
import com.example.audio.SpectrumDenoiser
import com.example.audio.SpectrumModel
import com.example.ui.components.DenoiseCleaner
import com.example.audio.AudioEditSettings
import com.example.audio.AudioEffectPresetsCatalog
import com.example.audio.AudioEffectsProEngine
import com.example.audio.EqPreset
import com.example.audio.SpectralDenoiseParams
import com.example.audio.SpectralNoiseProfile
import com.example.audio.StudioAudioProcessor
import com.example.audio.StudioDspChainStep
import com.example.audio.StudioDspConfig
import com.example.audio.StudioDspEffectType
import com.example.audio.StudioFxSettings
import com.example.audio.BandExpanderBlockTransform
import com.example.audio.DenoiseBlockTransform
import com.example.audio.PodcastCleanBlockTransform
import com.example.audio.VoiceCleanerBlockTransform
import com.example.audio.StudioMasteringDspEngine
import com.example.audio.WavAudioProcessor
import com.example.ui.components.AdaptiveNoiseReductionPanel
import com.example.ui.components.DenoisePanelMode
import com.example.ui.components.ChorusEffectCard
import com.example.ui.components.CompressorEffectCard
import com.example.ui.components.DistortionEffectCard
import com.example.ui.components.EchoEffectCard
import com.example.ui.components.Eq10BandEffectCard
import com.example.ui.components.Eq7BandEffectCard
import com.example.ui.components.FeatureGuideTopic
import com.example.ui.components.FlangerEffectCard
import com.example.ui.components.PeakLimiterEffectCard
import com.example.ui.components.PitchPolarityEffectCard
import com.example.ui.components.ReverbEffectCard
import com.example.ui.components.SingleFeatureGuideDialog
import com.example.ui.components.StudioMasteringDspRackCard
import com.example.audio.ChorusBlockTransform
import com.example.audio.DeClickBlockTransform
import com.example.audio.Eq7BandBlockTransform
import com.example.audio.DeEsserBlockTransform
import com.example.audio.DynamicEqBlockTransform
import com.example.audio.GraphicEq10BlockTransform
import com.example.audio.MaximizerBlockTransform
import com.example.audio.MultibandCompressorBlockTransform
import com.example.audio.TransientShaperBlockTransform
import com.example.audio.PolarityBlockTransform
import com.example.audio.FlangerBlockTransform
import com.example.audio.LiveEffectChain
import com.example.audio.ReverbBlockTransform
import com.example.audio.StreamingAudioFile
import com.example.ui.components.StudioSingleEffectKey
import com.example.ui.theme.LocalHighContrast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** How much of a track a preview renders when no range is marked. */
private const val PREVIEW_CAP_SECONDS = 30
// How much audio the live de-noise slider re-renders each time it settles, so a change is
// heard at once without rendering a whole track again.
private const val LIVE_PREVIEW_SECONDS = 4

/** How much of a long recording the preview plays, from the playhead. */
private const val PREVIEW_WINDOW_MS = 4000L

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
    EffectsWorkspaceCategory.EQ -> key == StudioSingleEffectKey.EQ_7_BAND ||
        key == StudioSingleEffectKey.EQ_10_BAND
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
    onLiveEffectChain: ((LiveEffectChain?) -> Unit)? = null,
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
    /** Runs a transform that needs both stereo channels together, such as loudness normalisation. */
    onApplyStereoTransform: ((announcement: String, transform: (ShortArray, ShortArray) -> Pair<ShortArray, ShortArray>) -> Unit)? = null,
    /** True when the open recording has two channels. */
    hasStereo: Boolean = false,
    onApplyFullTrackTransform: (announcement: String, transform: (ShortArray) -> ShortArray) -> Unit,
    onAuditionTransform: (announcement: String, transform: (ShortArray) -> ShortArray) -> Unit,
    onAuditionPreviewBuffer: (ShortArray, String) -> Unit,
    /** Plays a buffer as a preview without announcing anything, for live slider updates. */
    onLivePreviewBuffer: ((ShortArray) -> Unit)? = null,
    /** Four seconds of a long recording, read from the file, for the preview on a long file. */
    onReadPreviewWindow: ((startMs: Long, lengthMs: Long) -> ShortArray?)? = null,
    learnedNoiseProfile: SpectralNoiseProfile? = null,
    onLearnedNoiseProfileChange: ((SpectralNoiseProfile?) -> Unit)? = null,
    isPlayingAudio: Boolean = false,
    onSetLiveDenoise: ((SpectralDenoiseParams?, Boolean) -> Unit)? = null,
    isAuditioningPreview: Boolean = false,
    onStopPreview: (() -> Unit)? = null,
    onTogglePlayback: (() -> Unit)? = null,
    onUpdatePendingQueueEdit: ((QueuedAudioEdit?) -> Unit)? = null,
    onApplyBlockTransform: ((announcement: String, transformFactory: () -> StreamingAudioFile.BlockTransform, fallbackTransform: (ShortArray) -> ShortArray) -> Unit)? = null
) {
    val context = LocalContext.current
    val view = LocalView.current
    val isHighContrast = LocalHighContrast.current
    val previewScope = rememberCoroutineScope()

    var activeCategory by remember { mutableStateOf(EffectsWorkspaceCategory.ALL) }
    var focusedAdaptiveDenoise by remember { mutableStateOf(false) }
    // Which of the two entries he opened: Noise Reduction, or Auto Adaptive.
    var denoisePanelMode by remember { mutableStateOf(DenoisePanelMode.NOISE_REDUCTION) }
    var focusedUtilityKey by remember { mutableStateOf<CategoryUtilityEffectKey?>(null) }
    var focusedRackKey by remember { mutableStateOf<StudioSingleEffectKey?>(null) }
    var focusedDspEffect by remember { mutableStateOf<StudioDspEffectType?>(null) }
    var showProChains by remember { mutableStateOf(false) }
    var showPresetBrowser by remember { mutableStateOf(false) }

    val listFocusRequester = remember { FocusRequester() }
    var shouldRestoreListFocus by remember { mutableStateOf(false) }

    var internalNoiseProfile by remember { mutableStateOf<SpectralNoiseProfile?>(null) }
    val activeNoiseProfile = learnedNoiseProfile ?: internalNoiseProfile
    fun updateNoiseProfile(next: SpectralNoiseProfile?) {
        internalNoiseProfile = next
        onLearnedNoiseProfileChange?.invoke(next)
    }

    var isAbPlayingPreview by remember { mutableStateOf(false) }
    var activePreviewKey by remember { mutableStateOf<String?>(null) }
    var isPreviewGenerating by remember { mutableStateOf(false) }
    // The live slider: while the de-noise preview is playing, a short piece is re-rendered each
    // time the slider settles, so the change is heard straight away.
    var livePreviewJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var livePreviewGeneration by remember { mutableStateOf(0) }
    var livePreviewSpokeOnce by remember { mutableStateOf(false) }
    // Preview state is cleared when an audition ends, not whenever playback changes. Clearing it on
    // every playback change recomposed the whole panel under him and lost his place.
    var wasAuditioning by remember { mutableStateOf(false) }
    LaunchedEffect(isPlayingAudio, isAuditioningPreview) {
        if (isAuditioningPreview) {
            wasAuditioning = true
        } else if (wasAuditioning) {
            wasAuditioning = false
            isAbPlayingPreview = false
            activePreviewKey = null
        }
    }

    val isSingleEffectOpen = focusedAdaptiveDenoise ||
        focusedUtilityKey != null ||
        focusedRackKey != null ||
        focusedDspEffect != null ||
        showProChains

    LaunchedEffect(isSingleEffectOpen, shouldRestoreListFocus) {
        if (!isSingleEffectOpen && shouldRestoreListFocus) {
            delay(80L)
            try {
                listFocusRequester.requestFocus()
            } catch (_: Throwable) {
            }
            shouldRestoreListFocus = false
        }
    }

    /** The name of the cleaner a preview is about to run, so it is never called the wrong thing. */
    fun previewCleanerName(cleaner: DenoiseCleaner, neuralReady: Boolean): String = when {
        cleaner == DenoiseCleaner.NEURAL && neuralReady -> "Voice Cleaner"
        cleaner == DenoiseCleaner.PODCAST -> "Podcast Clean"
        cleaner == DenoiseCleaner.BAND -> "Band Expander"
        cleaner == DenoiseCleaner.DPDFNET -> "DPDFNet"
        cleaner == DenoiseCleaner.GTCRN -> "GTCRN"
        else -> "Regular De-Noise"
    }

    /** Runs the cleaner that is selected, so a preview plays what Apply will do. */
    fun previewClean(
        region: ShortArray,
        sr: Int,
        cleaner: DenoiseCleaner,
        neuralReady: Boolean,
        neuralStrengthPct: Int,
        podcastStrengthValue: PodcastStrength,
        bands: List<ExpanderBand>,
        anticipate: Boolean,
        smoother: Boolean,
        params: SpectralDenoiseParams,
        profile: SpectralNoiseProfile?
    ): ShortArray {
        val spectral = {
            AdaptiveSpectralDenoiser.processOffline(
                samples = region,
                sampleRate = sr,
                channels = 1,
                params = params.copy(bypass = false),
                noiseProfile = profile
            )
        }
        return when {
            cleaner == DenoiseCleaner.NEURAL && neuralReady ->
                NeuralCleanerHolder.denoise(context, region, sr, neuralStrengthPct) ?: spectral()
            cleaner == DenoiseCleaner.PODCAST ->
                PodcastCleaner.processOffline(region, sr, podcastStrengthValue) ?: spectral()
            cleaner == DenoiseCleaner.BAND ->
                MultiBandExpander.processOffline(region, sr, bands, anticipate, smoother) ?: spectral()
            cleaner == DenoiseCleaner.DPDFNET ->
                SpectrumDenoiser.denoise(context, region, sr, SpectrumModel.DPDFNET, neuralStrengthPct / 100f) ?: spectral()
            cleaner == DenoiseCleaner.GTCRN ->
                SpectrumDenoiser.denoise(context, region, sr, SpectrumModel.GTCRN, neuralStrengthPct / 100f) ?: spectral()
            else -> spectral()
        }
    }

    fun closeSingleEffectPanel(announceBack: Boolean) {
        focusedAdaptiveDenoise = false
        focusedUtilityKey = null
        focusedRackKey = null
        focusedDspEffect = null
        showProChains = false
        shouldRestoreListFocus = true
        if (announceBack) {
            AccessibilityHelper.announceAction(
                view,
                context,
                "Returned to ${activeCategory.label} effects list"
            )
        }
    }

    var showSpeedReverseGuide by remember { mutableStateOf(false) }
    var showNoiseGateGuide by remember { mutableStateOf(false) }

    var sharedDspConfig by remember { mutableStateOf(StudioDspConfig()) }

    // Live adjust: while the audio plays, a change to the mastering panel is handed to the player
    // at once, so it is heard without pressing Apply. Only what he has changed is carried, so an
    // untouched panel leaves the recording exactly as it is. A short wait lets a dragged slider
    // settle before the chain is rebuilt.
    LaunchedEffect(sharedDspConfig, isPlayingAudio) {
        if (!isPlayingAudio) {
            onLiveEffectChain?.invoke(null)
            return@LaunchedEffect
        }
        if (sharedDspConfig == StudioDspConfig()) {
            onLiveEffectChain?.invoke(null)
            return@LaunchedEffect
        }
        kotlinx.coroutines.delay(100)
        onLiveEffectChain?.invoke(LiveEffectChain(LiveEffectChain.fromStudioDsp(sharedDspConfig)))
    }
    val sharedDspChain = remember {
        mutableStateListOf(
            StudioDspChainStep("ws_eq", StudioDspEffectType.PARAMETRIC_EQ, enabled = true, config = StudioDspConfig()),
            StudioDspChainStep("ws_comp", StudioDspEffectType.COMPRESSOR, enabled = true, config = StudioDspConfig()),
            StudioDspChainStep("ws_lim", StudioDspEffectType.MASTERING_LIMITER, enabled = true, config = StudioDspConfig())
        )
    }

    var denoiseCleaner by EffectPanelSettingsStore.state("denoiseCleaner", DenoiseCleaner.SPECTRAL)

    // The studio chain: notch the room's tones, clean, then gate. The notch set is found in the
    // recording itself, so it is his fan and not a fixed list.
    var chainNotchDepth by remember { mutableStateOf(0.8f) }
    var chainGateDb by remember { mutableStateOf(-50f) }
    var chainStrength by remember { mutableStateOf(0.6f) }
    var chainNotches by remember { mutableStateOf<List<Float>>(emptyList()) }

    // Find the room's tones once for each recording, off the main thread, so the panel can say
    // what it is about to notch before he applies anything.
    LaunchedEffect(pcm, sampleRate) {
        if (pcm.isEmpty()) {
            chainNotches = emptyList()
        } else {
            val found = withContext(Dispatchers.Default) { NotchFinder.detect(pcm, sampleRate) }
            chainNotches = found
        }
    }
    var podcastStrength by EffectPanelSettingsStore.state("podcastStrength", PodcastStrength.MEDIUM)
    var neuralStrength by remember { mutableStateOf(NeuralStrengthPreference.load(context)) }
    var bandSettings by EffectPanelSettingsStore.bands("bandSettings", MultiBandExpander.defaultSettings())
    var bandAnticipate by EffectPanelSettingsStore.state("bandAnticipate", true)
    var bandSmoother by EffectPanelSettingsStore.state("bandSmoother", true)
    val neuralCleanerReady = remember { NeuralCleanerHolder.isReady(context) }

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

    // Live adjust while the plain Play runs. The player has a realtime denoise stage; it runs the
    // app's own spectral cleaner, so it is armed only when the noise panel is open on Regular
    // De-Noise, and the panel says so.
    val noiseHeadingFocus = remember { FocusRequester() }
    val noisePanelOpen = focusedAdaptiveDenoise && denoisePanelMode == DenoisePanelMode.NOISE_REDUCTION
    val liveAdjustEligible = noisePanelOpen && denoiseCleaner == DenoiseCleaner.SPECTRAL
    LaunchedEffect(isPlayingAudio, liveAdjustEligible, denoiseParams, onSetLiveDenoise) {
        val setter = onSetLiveDenoise ?: return@LaunchedEffect
        if (isPlayingAudio && liveAdjustEligible) {
            setter(denoiseParams.copy(bypass = false), true)
        } else {
            setter(null, false)
        }
    }
    // After Play starts, focus goes back to the panel heading instead of being thrown to the top.
    LaunchedEffect(isPlayingAudio) {
        if (isPlayingAudio && noisePanelOpen) {
            delay(150)
            try {
                noiseHeadingFocus.requestFocus()
            } catch (_: Throwable) {
            }
        }
    }


    val measuredDcOffsetPct = remember(pcm) { StudioAudioProcessor.measureDcOffsetPercent(pcm) }
    val isSubRange = StudioAudioProcessor.isSubRangeSelection(pcm.size, trimStartMs, trimEndMs, sampleRate)
    val scopeLabel = if (isSubRange) {
        "Active Selection Range: ${AccessibilityHelper.formatTimeVisual(trimStartMs)} to ${AccessibilityHelper.formatTimeVisual(trimEndMs)}"
    } else {
        "Full Track: 00:00.0 to ${AccessibilityHelper.formatTimeVisual(durationMs)}"
    }

    /**
     * A preview that runs the same block transform Apply runs, so the two cannot sound different
     * and the spoken percentage comes from the block loop rather than an estimate.
     */
    fun toggleEffectPreviewWithBlock(
        key: String,
        label: String,
        blockTransform: (() -> StreamingAudioFile.BlockTransform)?,
        transform: (ShortArray) -> ShortArray
    ) {
        if (activePreviewKey == key && isPlayingAudio && isAuditioningPreview) {
            activePreviewKey = null
            onStopPreview?.invoke()
            return
        }
        if (isPreviewGenerating) {
            AccessibilityHelper.announceAction(
                view,
                context,
                "A preview is already being prepared. Wait for it to finish."
            )
            return
        }
        val pcmSnap = pcm
        val srSnap = sampleRate
        val sMs = trimStartMs
        val eMs = trimEndMs
        val subRangeSnap = isSubRange
        val windowSnap = onReadPreviewWindow
        val posSnap = currentPosMs
        previewScope.launch {
            isPreviewGenerating = true
            try {
                // A preview plays at most the first thirty seconds when nothing is marked, so
                // pressing Preview can never render a whole long track to play a few seconds.
                val cap = PREVIEW_CAP_SECONDS * srSnap
                // A recording that lives in a file is not held in memory, so the preview reads a
                // few seconds from the playhead. Without this the preview had nothing to render
                // and still said "Preview of ..." and then played silence.
                val held = if (pcmSnap.isNotEmpty()) {
                    pcmSnap
                } else {
                    windowSnap?.invoke(posSnap, PREVIEW_WINDOW_MS) ?: ShortArray(0)
                }
                if (held.isEmpty()) {
                    activePreviewKey = null
                    AccessibilityHelper.announceAction(
                        view,
                        context,
                        "There is nothing to preview here. Move the playhead into the recording."
                    )
                    return@launch
                }
                val wanted = if (subRangeSnap && pcmSnap.isNotEmpty()) {
                    StudioAudioProcessor.cropToSelection(held, sMs, eMs, srSnap)
                } else {
                    held
                }
                // The cap now covers a marked range as well, so a preview can never spend minutes
                // on a long selection: it plays the first thirty seconds of whatever is marked.
                val capped = wanted.size > cap
                val what = if (capped) {
                    "Preview of the first " + PREVIEW_CAP_SECONDS + " seconds of " + label
                } else {
                    "Preview of " + label
                }
                val previewPcm = EffectSpeech.track(view, context, what) {
                    withContext(Dispatchers.Default) {
                        val region = if (capped) wanted.copyOf(cap) else wanted
                        val factory = blockTransform
                        if (factory != null) {
                            // The same block transform Apply runs, over the preview region, so a
                            // preview cannot sound different from Apply and both speak the same
                            // percentage from the same block loop.
                            StreamingAudioFile.processInMemory(region, srSnap, factory()) { percent ->
                                EffectProgress.report(percent)
                            }
                        } else {
                            transform(region)
                        }
                    }
                }
                if (previewPcm.isEmpty()) {
                    activePreviewKey = null
                    AccessibilityHelper.announceAction(
                        view,
                        context,
                        "The preview could not be prepared, so nothing was played."
                    )
                    return@launch
                }
                activePreviewKey = key
                isAbPlayingPreview = false
                onAuditionPreviewBuffer(previewPcm, what)
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                val msg = if (t is OutOfMemoryError) {
                    "Audio selection too large to preview — select a shorter range."
                } else {
                    "Preview failed: ${t.localizedMessage ?: "Unsupported audio range"}"
                }
                StudioErrorReport.report(context, "previewing an effect", t, detail = "preview of " + label, spoken = msg)
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                AccessibilityHelper.announceAction(view, context, msg)
            } finally {
                EffectProgress.clear()
                isPreviewGenerating = false
            }
        }
    }

    fun toggleEffectPreview(key: String, label: String, transform: (ShortArray) -> ShortArray) {
        toggleEffectPreviewWithBlock(key, label, null, transform)
    }

    // Off by default. When on, a whole-track effect is queued instead of applied, and the queue
    // runs it at Apply to All Edits in the order he made it. Range changes are never queued: the
    // queue carries positions captured now, and an earlier trim would move the audio under them.
    var queueEffects by remember {
        mutableStateOf(com.example.data.StudioPreferences.isQueueEffectsEnabled(context))
    }
    var queuedEffectEdits by remember {
        mutableStateOf<List<Pair<String, (ShortArray) -> ShortArray>>>(emptyList())
    }

    // The last marked range, kept so "Selection" can bring it back after "Full Track" clears it.
    var lastSelectionStart by remember { mutableStateOf(-1L) }
    var lastSelectionEnd by remember { mutableStateOf(-1L) }
    LaunchedEffect(isSubRange, trimStartMs, trimEndMs) {
        if (isSubRange) {
            lastSelectionStart = trimStartMs
            lastSelectionEnd = trimEndMs
        }
    }

    fun queueWholeTrackChange(label: String, fn: (ShortArray) -> ShortArray) {
        val next = queuedEffectEdits + (label to fn)
        queuedEffectEdits = next
        onUpdatePendingQueueEdit?.invoke(
            QueuedAudioEdit(
                toolTitle = AudioFeatureTool.EFFECTS_CLEANING.title,
                summary = next.joinToString("; ") { it.first },
                transform = { src, _ -> next.fold(src) { acc, item -> item.second(acc) } }
            )
        )
        AccessibilityHelper.announceAction(
            view,
            context,
            label + ". Queued, " + next.size + " waiting for Apply to All Edits."
        )
    }

    fun scopedTransform(label: String, fn: (ShortArray) -> ShortArray) {
        if (queueEffects && !isSubRange) {
            queueWholeTrackChange(label, fn)
            return
        }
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

    fun scopedBlockTransform(
        label: String,
        transformFactory: () -> StreamingAudioFile.BlockTransform,
        fn: (ShortArray) -> ShortArray
    ) {
        if (queueEffects && !isSubRange) {
            queueWholeTrackChange(label, fn)
            return
        }
        val blockRunner = onApplyBlockTransform
        if (!isSubRange && blockRunner != null) {
            blockRunner(label, transformFactory, fn)
        } else {
            // A marked range runs the same counted block transform, so it speaks a real
            // percentage instead of only saying how long it has been going.
            scopedTransform(label) { region ->
                try {
                    StreamingAudioFile.processInMemory(region, sampleRate, transformFactory()) { percent ->
                        EffectProgress.report(percent)
                    }
                } catch (t: Throwable) {
                    if (t is CancellationException) throw t
                    EffectProgress.clear()
                    fn(region)
                }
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
        // The Effects Scope card carries the whole flow at his request: play, mark start and end,
        // pick the scope, and run the queue.
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("card_effects_target_scope"),
            colors = CardDefaults.cardColors(
                containerColor = if (isHighContrast) Color(0xFF141414) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Effects Scope", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = scopeLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("txt_effects_scope_summary")
                    )
                }
            }

            Button(
                onClick = {
                    val toggle = onTogglePlayback
                    if (isAuditioningPreview) {
                        onStopPreview?.invoke()
                        AccessibilityHelper.announceAction(view, context, "Preview stopped")
                    } else if (toggle == null) {
                        AccessibilityHelper.announceAction(
                            view,
                            context,
                            "Playback is not available on this screen"
                        )
                    } else if (isPlayingAudio) {
                        toggle()
                        AccessibilityHelper.announceAction(
                            view,
                            context,
                            "Stopped at " + AccessibilityHelper.formatTimeSpoken(currentPosMs)
                        )
                    } else {
                        AccessibilityHelper.announceAction(
                            view,
                            context,
                            "Playing from " + AccessibilityHelper.formatTimeSpoken(currentPosMs)
                        )
                        toggle()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .heightIn(min = 48.dp)
                    .testTag("btn_effects_play")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        // One name that never changes under his finger; the state is separate.
                        contentDescription = "Play or stop the track from the playhead"
                        stateDescription = if (isPlayingAudio) "Playing" else "Stopped"
                    }
            ) {
                Text(
                    text = if (isPlayingAudio) "Stop" else "Play",
                    fontWeight = FontWeight.SemiBold
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = {
                        val newStart = currentPosMs.coerceIn(0L, durationMs)
                        val keepEnd = if (trimEndMs > newStart) trimEndMs else durationMs
                        onSetTrimRange(newStart, keepEnd)
                        AccessibilityHelper.announceAction(
                            view,
                            context,
                            "Start marker set at " + AccessibilityHelper.formatTimeSpoken(newStart)
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_effects_set_start")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Set start marker at the playhead"
                        }
                ) { Text("Set start here", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                OutlinedButton(
                    onClick = {
                        val newEnd = currentPosMs.coerceIn(0L, durationMs)
                        val keepStart = if (trimStartMs < newEnd) trimStartMs else 0L
                        onSetTrimRange(keepStart, newEnd)
                        AccessibilityHelper.announceAction(
                            view,
                            context,
                            "End marker set at " + AccessibilityHelper.formatTimeSpoken(newEnd)
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_effects_set_end")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Set end marker at the playhead"
                        }
                ) { Text("Set end here", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = {
                        if (lastSelectionStart >= 0L && lastSelectionEnd > lastSelectionStart) {
                            onSetTrimRange(lastSelectionStart, lastSelectionEnd)
                            AccessibilityHelper.announceAction(
                                view,
                                context,
                                "Effects scope set to the marked selection, " +
                                    AccessibilityHelper.formatTimeSpoken(lastSelectionStart) + " to " +
                                    AccessibilityHelper.formatTimeSpoken(lastSelectionEnd)
                            )
                        } else {
                            AccessibilityHelper.announceAction(
                                view,
                                context,
                                "No marked range yet. Play to a point and press Set start here, " +
                                    "then Set end here."
                            )
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_effects_selection_scope")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Set the effects target scope back to the marked selection"
                        }
                ) { Text("Selection", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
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
                ) { Text("Full Track", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
            }

            Button(
                onClick = {
                    val pending = queuedEffectEdits
                    if (pending.isEmpty()) {
                        AccessibilityHelper.announceAction(
                            view,
                            context,
                            "Nothing is waiting for Apply to All Edits. Turn on Queue effects, " +
                                "then press a whole-track effect."
                        )
                    } else {
                        queuedEffectEdits = emptyList()
                        val noun = if (pending.size == 1) " queued effect" else " queued effects"
                        onApplyPcmTransform(
                            "Applied " + pending.size + noun + " in the order you made them"
                        ) { source ->
                            pending.fold(source) { acc, item -> item.second(acc) }
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .heightIn(min = 48.dp)
                    .testTag("btn_effects_apply_all")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Apply to All Edits, " + queuedEffectEdits.size + " waiting"
                    }
            ) {
                Text(
                    text = "Apply to All Edits (" + queuedEffectEdits.size + ")",
                    fontWeight = FontWeight.Bold
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        "Queue effects instead of applying them",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        "Off, every effect changes the audio as you press it. On, whole-track " +
                            "effects wait for Apply to All Edits and run in the order you made them. " +
                            "Effects on a marked part always apply at once, and anything still " +
                            "waiting is dropped if you leave Effects.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Switch(
                    checked = queueEffects,
                    onCheckedChange = { wanted ->
                        queueEffects = wanted
                        com.example.data.StudioPreferences.setQueueEffectsEnabled(context, wanted)
                        AccessibilityHelper.announceAction(
                            view,
                            context,
                            if (wanted) {
                                "Queue effects on. Whole-track effects wait for Apply to All Edits."
                            } else {
                                "Queue effects off. Effects change the audio as you press them."
                            }
                        )
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("switch_queue_effects")
                        .semantics {
                            contentDescription = if (queueEffects) {
                                "Queue effects instead of applying them, on"
                            } else {
                                "Queue effects instead of applying them, off"
                            }
                        }
                )
            }
        }

        // The preview speaks its start, its quarters and its elapsed seconds through
        // EffectSpeech, so the bar below stays out of the announcements.
        if (isPreviewGenerating) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics {
                        contentDescription = "Generating the preview"
                    }
            ) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }

        // ================= FOCUSED SINGLE-EFFECT PANEL =================
        if (isSingleEffectOpen) {
            BackHandler {
                closeSingleEffectPanel(announceBack = true)
            }

            OutlinedButton(
                onClick = { closeSingleEffectPanel(announceBack = true) },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_fx_back_to_list")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Back to ${activeCategory.label} effects list"
                    }
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Back to ${activeCategory.label}", fontWeight = FontWeight.Bold)
            }

            when {
                focusedAdaptiveDenoise -> {
                    // One live re-render for every slider in this panel. It runs the cleaner he
                    // has chosen, so a slider moved during the preview is heard at once and the
                    // preview is the same cleaner Apply will run. A short wait lets a dragged
                    // slider settle before any work starts.
                    fun rerenderLivePreview() {
                        if (!(isAbPlayingPreview && isPlayingAudio && pcm.isNotEmpty() &&
                                onLivePreviewBuffer != null && !denoiseParams.bypass)
                        ) {
                            return
                        }
                        livePreviewGeneration += 1
                        val generation = livePreviewGeneration
                        val cleanerSnap = denoiseCleaner
                        val neuralReadySnap = neuralCleanerReady
                        val neuralSnap = neuralStrength
                        val podcastSnap = podcastStrength
                        val bandsSnap = bandSettings
                        val anticipateSnap = bandAnticipate
                        val smootherSnap = bandSmoother
                        val paramsForLive = denoiseParams.copy(bypass = false)
                        val profSnap = activeNoiseProfile
                        val pcmForLive = pcm
                        val srForLive = sampleRate.coerceAtLeast(8000)
                        val startForLive = ((trimStartMs.toDouble() / 1000.0) * srForLive)
                            .toInt()
                            .coerceIn(0, pcmForLive.size)
                        livePreviewJob?.cancel()
                        livePreviewJob = previewScope.launch {
                            delay(250L)
                            if (generation != livePreviewGeneration) return@launch
                            val buf = withContext(Dispatchers.Default) {
                                val window = (srForLive.toLong() * LIVE_PREVIEW_SECONDS).toInt()
                                val end = (startForLive + window).coerceAtMost(pcmForLive.size)
                                if (end - startForLive <= 0) {
                                    ShortArray(0)
                                } else {
                                    previewClean(
                                        region = pcmForLive.copyOfRange(startForLive, end),
                                        sr = srForLive,
                                        cleaner = cleanerSnap,
                                        neuralReady = neuralReadySnap,
                                        neuralStrengthPct = neuralSnap,
                                        podcastStrengthValue = podcastSnap,
                                        bands = bandsSnap,
                                        anticipate = anticipateSnap,
                                        smoother = smootherSnap,
                                        params = paramsForLive,
                                        profile = profSnap
                                    )
                                }
                            }
                            if (generation != livePreviewGeneration || buf.isEmpty()) return@launch
                            onLivePreviewBuffer?.invoke(buf)
                            if (!livePreviewSpokeOnce) {
                                livePreviewSpokeOnce = true
                                AccessibilityHelper.announceAction(
                                    view,
                                    context,
                                    "Live preview. The slider now changes what you hear."
                                )
                            }
                        }
                    }

                    AdaptiveNoiseReductionPanel(
                        mode = denoisePanelMode,
                        headingFocusRequester = noiseHeadingFocus,
                        params = denoiseParams,
                        cleaner = denoiseCleaner,
                        onCleanerChange = { denoiseCleaner = it },
                        neuralAvailable = neuralCleanerReady,
                        podcastStrength = podcastStrength,
                        onPodcastStrengthChange = { podcastStrength = it },
                        neuralStrength = neuralStrength,
                        onNeuralStrengthChange = {
                            neuralStrength = it
                            NeuralStrengthPreference.save(context, it)
                            // The strength slider used to only store its value, so moving it while
                            // the preview played changed nothing he could hear.
                            rerenderLivePreview()
                        },
                        chainNotchDepth = chainNotchDepth,
                        onChainNotchDepthChange = { chainNotchDepth = it },
                        chainGateDb = chainGateDb,
                        onChainGateDbChange = { chainGateDb = it },
                        chainStrength = chainStrength,
                        onChainStrengthChange = { chainStrength = it },
                        detectedNotches = chainNotches,
                        bandSettings = bandSettings,
                        onBandSettingsChange = { bandSettings = it },
                        bandAnticipate = bandAnticipate,
                        onBandAnticipateChange = { bandAnticipate = it },
                        bandSmoother = bandSmoother,
                        onBandSmootherChange = { bandSmoother = it },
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
                            // While the preview is playing, the piece he is listening to is
                            // rendered again with the new setting, so the slider is heard at once
                            // instead of only after Apply. It goes through the same path as the
                            // strength slider, so it runs the cleaner he actually chose.
                            rerenderLivePreview()
                        },
                        learnedProfile = activeNoiseProfile,
                        isPlayingLivePreview = isAbPlayingPreview && isPlayingAudio,
                        onToggleLivePreview = {
                            if (isAbPlayingPreview && isPlayingAudio) {
                                isAbPlayingPreview = false
                                livePreviewGeneration += 1
                                livePreviewJob?.cancel()
                                onStopPreview?.invoke()
                            } else if (isPreviewGenerating) {
                                AccessibilityHelper.announceAction(
                                    view,
                                    context,
                                    "A preview is already being prepared. Wait for it to finish."
                                )
                            } else {
                                val pcmSnap = pcm
                                val srSnap = sampleRate
                                val sMs = trimStartMs
                                val eMs = trimEndMs
                                val subSnap = isSubRange
                                val paramsSnap = denoiseParams
                                val profSnap = activeNoiseProfile
                                val windowSnap = onReadPreviewWindow
                                val posSnap = currentPosMs
                                val cleanerSnap = denoiseCleaner
                                val neuralReadySnap = neuralCleanerReady
                                val neuralSnap = neuralStrength
                                val podcastSnap = podcastStrength
                                val bandsSnap = bandSettings
                                val anticipateSnap = bandAnticipate
                                val smootherSnap = bandSmoother
                                previewScope.launch {
                                    isPreviewGenerating = true
                                    AccessibilityHelper.announceAction(
                                        view,
                                        context,
                                        "Preparing four seconds with " + previewCleanerName(cleanerSnap, neuralReadySnap) + "."
                                    )
                                    try {
                                        val buf = withContext(Dispatchers.Default) {
                                            // Four seconds from the playhead, always. This preview
                                            // used to clean the whole recording when it was held in
                                            // memory, which was instant with the old cleaner and can
                                            // be minutes with a spectrum model, so the button looked
                                            // dead. A marked range is still cleaned whole, because
                                            // that is what he marked.
                                            val held = when {
                                                pcmSnap.isEmpty() ->
                                                    windowSnap?.invoke(posSnap, PREVIEW_WINDOW_MS) ?: ShortArray(0)
                                                subSnap -> pcmSnap
                                                else -> {
                                                    val startSample = ((posSnap.toDouble() / 1000.0) * srSnap)
                                                        .toInt()
                                                        .coerceIn(0, (pcmSnap.size - 1).coerceAtLeast(0))
                                                    val wantSamples = ((PREVIEW_WINDOW_MS.toDouble() / 1000.0) * srSnap)
                                                        .toInt()
                                                        .coerceAtLeast(1)
                                                    val endSample = (startSample + wantSamples).coerceAtMost(pcmSnap.size)
                                                    if (endSample > startSample) pcmSnap.copyOfRange(startSample, endSample) else pcmSnap
                                                }
                                            }
                                            val region = if (subSnap && pcmSnap.isNotEmpty()) {
                                                StudioAudioProcessor.cropToSelection(held, sMs, eMs, srSnap)
                                            } else held
                                            if (paramsSnap.bypass) {
                                                region
                                            } else {
                                                // The preview runs the cleaner that is selected, so
                                                // what he hears is what Apply will do. It used to run
                                                // the spectral cleaner whatever was chosen.
                                                previewClean(
                                                    region = region,
                                                    sr = srSnap,
                                                    cleaner = cleanerSnap,
                                                    neuralReady = neuralReadySnap,
                                                    neuralStrengthPct = neuralSnap,
                                                    podcastStrengthValue = podcastSnap,
                                                    bands = bandsSnap,
                                                    anticipate = anticipateSnap,
                                                    smoother = smootherSnap,
                                                    params = paramsSnap,
                                                    profile = profSnap
                                                )
                                            }
                                        }
                                        if (buf.isEmpty()) {
                                            isAbPlayingPreview = false
                                            AccessibilityHelper.announceAction(
                                                view,
                                                context,
                                                "There is nothing to preview here. Move the playhead into the recording."
                                            )
                                            return@launch
                                        }
                                        isAbPlayingPreview = true
                                        livePreviewSpokeOnce = false
                                        val modelFailure = when (cleanerSnap) {
                                            DenoiseCleaner.DPDFNET -> SpectrumDenoiser.failureReason(context, SpectrumModel.DPDFNET)
                                            DenoiseCleaner.GTCRN -> SpectrumDenoiser.failureReason(context, SpectrumModel.GTCRN)
                                            else -> null
                                        }
                                        onAuditionPreviewBuffer(
                                            buf,
                                            if (paramsSnap.bypass) {
                                                "A/B Preview Original, four seconds"
                                            } else if (modelFailure != null) {
                                                "A/B Preview, four seconds. " + previewCleanerName(cleanerSnap, neuralReadySnap) +
                                                    " could not start, so Regular De-Noise was used: " + modelFailure
                                            } else {
                                                "A/B Preview " + previewCleanerName(cleanerSnap, neuralReadySnap) + ", four seconds"
                                            }
                                        )
                                    } catch (t: Throwable) {
                                        if (t is CancellationException) throw t
                                        isAbPlayingPreview = false
                                        val msg = if (t is OutOfMemoryError) {
                                            "Selection too large for de-noise preview — select a shorter range."
                                        } else {
                                            "De-noise preview failed: ${t.localizedMessage ?: "Unsupported format"}"
                                        }
                                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                        AccessibilityHelper.announceAction(view, context, msg)
                                    } finally {
                                        isPreviewGenerating = false
                                    }
                                }
                            }
                        },
                        onLearnNoiseProfile = {
                            val pcmSnap = pcm
                            val srSnap = sampleRate
                            val sMs = trimStartMs
                            val eMs = trimEndMs
                            val durSnap = durationMs
                            val fftSnap = denoiseParams.fftSize
                            val subSnap = isSubRange
                            previewScope.launch {
                                isPreviewGenerating = true
                                try {
                                    val profile = withContext(Dispatchers.Default) {
                                        val slice = if (subSnap) {
                                            StudioAudioProcessor.cropToSelection(pcmSnap, sMs, eMs, srSnap)
                                        } else {
                                            val endLearn = (1200L).coerceAtMost(durSnap)
                                            StudioAudioProcessor.cropToSelection(pcmSnap, 0L, endLearn, srSnap)
                                        }
                                        AdaptiveSpectralDenoiser.captureNoiseProfile(slice, srSnap, fftSnap)
                                    }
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
                                } catch (t: Throwable) {
                                    if (t is CancellationException) throw t
                                    val msg = if (t is OutOfMemoryError) {
                                        "Selection too large to analyze noise profile."
                                    } else {
                                        "Noise profile capture failed: ${t.localizedMessage ?: "Error"}"
                                    }
                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                    AccessibilityHelper.announceAction(view, context, msg)
                                } finally {
                                    isPreviewGenerating = false
                                }
                            }
                        },
                        onClearNoiseProfile = {
                            updateNoiseProfile(null)
                            AccessibilityHelper.announceAction(view, context, "Cleared learned noise profile, Auto Adaptive active")
                        },
                        onApplyOfflineClean = {
                            val profSnap = activeNoiseProfile
                            val paramsSnap = denoiseParams.copy(bypass = false)
                            val useBand = denoiseCleaner == DenoiseCleaner.BAND
                            val usePodcast = denoiseCleaner == DenoiseCleaner.PODCAST
                            val useNeural = denoiseCleaner == DenoiseCleaner.NEURAL && neuralCleanerReady
                            // One set of chain settings for every cleaner, so the three sliders
                            // mean the same thing whichever cleaner runs.
                            val chainNotchesSnap = if (chainNotches.isEmpty() && pcm.isNotEmpty()) {
                                NotchFinder.detect(pcm, sampleRate).also { found ->
                                    if (found.isNotEmpty()) chainNotches = found
                                }
                            } else {
                                chainNotches
                            }
                            val chainDepthSnap = chainNotchDepth
                            val chainGateSnap = chainGateDb
                            // A long or file-backed recording goes block by block through the
                            // file-to-file runner; a selection or a short recording still takes
                            // the in-memory path exactly as it does today.
                            if (useBand) {
                                val bandsSnap = bandSettings
                                val anticipateSnap = bandAnticipate
                                val smootherSnap = bandSmoother
                                scopedBlockTransform(
                                    label = "Applied Band Expander",
                                    transformFactory = {
                                        ChainedAfterBlockTransform(
                                            BandExpanderBlockTransform(
                                                bandsSnap,
                                                anticipateSnap,
                                                smootherSnap,
                                                paramsSnap,
                                                profSnap
                                            ),
                                            chainNotchesSnap,
                                            chainDepthSnap,
                                            chainGateSnap
                                        )
                                    }
                                ) { src ->
                                    applyChainToArray(
                                        MultiBandExpander.processOffline(src, sampleRate, bandsSnap, anticipateSnap, smootherSnap)
                                            ?: AdaptiveSpectralDenoiser.processOffline(
                                                samples = src,
                                                sampleRate = sampleRate,
                                                channels = 1,
                                                params = paramsSnap,
                                                noiseProfile = profSnap
                                            ),
                                        sampleRate,
                                        chainNotchesSnap,
                                        chainDepthSnap,
                                        chainGateSnap
                                    )
                                }
                            } else if (usePodcast) {
                                val strengthSnap = podcastStrength
                                scopedBlockTransform(
                                    label = "Applied Podcast Clean",
                                    transformFactory = {
                                        ChainedAfterBlockTransform(
                                            PodcastCleanBlockTransform(strengthSnap, paramsSnap, profSnap),
                                            chainNotchesSnap,
                                            chainDepthSnap,
                                            chainGateSnap
                                        )
                                    }
                                ) { src ->
                                    applyChainToArray(
                                        PodcastCleaner.processOffline(src, sampleRate, strengthSnap)
                                            ?: AdaptiveSpectralDenoiser.processOffline(
                                                samples = src,
                                                sampleRate = sampleRate,
                                                channels = 1,
                                                params = paramsSnap,
                                                noiseProfile = profSnap
                                            ),
                                        sampleRate,
                                        chainNotchesSnap,
                                        chainDepthSnap,
                                        chainGateSnap
                                    )
                                }
                            } else if (denoiseCleaner == DenoiseCleaner.DPDFNET || denoiseCleaner == DenoiseCleaner.GTCRN) {
                                val modelSnap = if (denoiseCleaner == DenoiseCleaner.DPDFNET) SpectrumModel.DPDFNET else SpectrumModel.GTCRN
                                val strengthSnap = neuralStrength
                                // Ask the model whether it can start before naming it. A model that
                                // cannot start falls back to the spectral cleaner, and Apply used to
                                // say the model's name anyway, so what he heard was a different
                                // cleaner from the one the app announced.
                                val modelReady = SpectrumDenoiser.isReady(context, modelSnap)
                                val modelWhy = if (modelReady) null else SpectrumDenoiser.failureReason(context, modelSnap)
                                val appliedLabel = when {
                                    modelReady -> "Applied " + modelSnap.spoken
                                    modelWhy.isNullOrBlank() ->
                                        "Applied Regular De-Noise, because " + modelSnap.spoken + " could not start"
                                    else ->
                                        "Applied Regular De-Noise, because " + modelSnap.spoken + " could not start: " + modelWhy
                                }
                                scopedBlockTransform(
                                    label = appliedLabel,
                                    transformFactory = {
                                        ChainedAfterBlockTransform(
                                            SpectrumCleanerBlockTransform(context, modelSnap, strengthSnap, paramsSnap, profSnap),
                                            chainNotchesSnap,
                                            chainDepthSnap,
                                            chainGateSnap
                                        )
                                    }
                                ) { src ->
                                    applyChainToArray(
                                        SpectrumDenoiser.denoise(context, src, sampleRate, modelSnap, strengthSnap / 100f)
                                            ?: AdaptiveSpectralDenoiser.processOffline(
                                                samples = src,
                                                sampleRate = sampleRate,
                                                channels = 1,
                                                params = paramsSnap,
                                                noiseProfile = profSnap
                                            ),
                                        sampleRate,
                                        chainNotchesSnap,
                                        chainDepthSnap,
                                        chainGateSnap
                                    )
                                }
                            } else if (useNeural) {
                                val strengthSnap = neuralStrength
                                scopedBlockTransform(
                                    label = "Applied Voice Cleaner",
                                    transformFactory = {
                                        ChainedAfterBlockTransform(
                                            VoiceCleanerBlockTransform(context, strengthSnap, paramsSnap, profSnap),
                                            chainNotchesSnap,
                                            chainDepthSnap,
                                            chainGateSnap
                                        )
                                    }
                                ) { src ->
                                    applyChainToArray(
                                        NeuralCleanerHolder.denoise(context, src, sampleRate, strengthSnap)
                                            ?: AdaptiveSpectralDenoiser.processOffline(
                                                samples = src,
                                                sampleRate = sampleRate,
                                                channels = 1,
                                                params = paramsSnap,
                                                noiseProfile = profSnap
                                            ),
                                        sampleRate,
                                        chainNotchesSnap,
                                        chainDepthSnap,
                                        chainGateSnap
                                    )
                                }
                            } else {
                                // The cleaner on its own, with the chain around it: notch first,
                                // then the cleaner at the strength he set, then the gate.
                                val strengthScale = chainStrength.coerceIn(0f, 1f)
                                scopedBlockTransform(
                                    label = "Applied Adaptive Spectral De-Noise",
                                    transformFactory = {
                                        ChainedDenoiseBlockTransform(
                                            paramsSnap.copy(reductionDb = paramsSnap.reductionDb * strengthScale),
                                            profSnap,
                                            chainNotchesSnap,
                                            chainDepthSnap,
                                            chainGateSnap
                                        )
                                    }
                                ) { src ->
                                    applyChainToArray(
                                        AdaptiveSpectralDenoiser.processOffline(
                                            samples = src,
                                            sampleRate = sampleRate,
                                            channels = 1,
                                            params = paramsSnap.copy(reductionDb = paramsSnap.reductionDb * strengthScale),
                                            noiseProfile = profSnap
                                        ),
                                        sampleRate,
                                        chainNotchesSnap,
                                        chainDepthSnap,
                                        chainGateSnap
                                    )
                                }
                            }
                        },
                        onApplyDeClick = {
                            scopedBlockTransform(
                                label = "Applied De-Click and De-Crackle",
                                transformFactory = { DeClickBlockTransform() }
                            ) { src ->
                                StudioAudioProcessor.deClickDeCrackle(src)
                            }
                        },
                        isEnabled = true,
                        onEnabledChange = null
                    )
                }

                focusedUtilityKey != null -> {
                    val key = focusedUtilityKey!!
                    CategoryUtilitySingleEffectPanel(
                        effectKey = key,
                        sampleRate = sampleRate,
                        durationMs = durationMs,
                        trimStartMs = trimStartMs,
                        trimEndMs = trimEndMs,
                        isSubRange = isSubRange,
                        editSettings = editSettings,
                        selectedEq = selectedEq,
                        audioProcessor = audioProcessor,
                        activePreviewKey = if (isPlayingAudio && isAuditioningPreview) activePreviewKey else null,
                        onTogglePreview = ::toggleEffectPreview,
                        onSelectEq = onSelectEq,
                        onUpdateEditSettings = onUpdateEditSettings,
                        onQueueScopedEffect = ::queueScopedEffect,
                        onScopedTransform = ::scopedTransform,
                        onScopedStereoTransform = { label, fn ->
                            if (queueEffects && !isSubRange) {
                                scopedTransform(label) { src -> fn(src, src).first }
                            } else if (hasStereo && onApplyStereoTransform != null) {
                                val stereoApply = onApplyStereoTransform
                                if (stereoApply != null) stereoApply.invoke(label, fn) else scopedTransform(label) { src -> fn(src, src).first }
                            } else {
                                scopedTransform(label) { src -> fn(src, src).first }
                            }
                        },
                        onFullTrackTransform = onApplyFullTrackTransform,
                        onAfterApplyEffect = { },
                        onScopedCompute = { fn, onResult ->
                            val pcmSnap = pcm
                            val srSnap = sampleRate
                            val sMs = trimStartMs
                            val eMs = trimEndMs
                            val subSnap = isSubRange
                            previewScope.launch {
                                val prepared = withContext(Dispatchers.Default) {
                                    val region = if (subSnap) {
                                        StudioAudioProcessor.cropToSelection(pcmSnap, sMs, eMs, srSnap)
                                    } else {
                                        pcmSnap
                                    }
                                    fn(region)
                                }
                                onResult(prepared)
                            }
                        },
                        onOpenNoiseGateGuide = { showNoiseGateGuide = true },
                        onOpenSpeedReverseGuide = { showSpeedReverseGuide = true },
                        measuredDcOffsetPct = measuredDcOffsetPct,
                        onApplyBlockTransform = onApplyBlockTransform
                    )
                }

                focusedDspEffect != null || showProChains -> {
                    StudioMasteringDspRackCard(
                        sampleRate = sampleRate,
                        onApplyDspTransform = { ann, fn ->
                            val eff = focusedDspEffect
                            val cfg = sharedDspConfig
                            if (!showProChains && eff != null) {
                                when (eff) {
                                    StudioDspEffectType.PARAMETRIC_EQ -> scopedBlockTransform(
                                        label = ann,
                                        transformFactory = {
                                            LiveEffectChain(
                                                LiveEffectChain.Spec(
                                                    eqEnabled = true,
                                                    eqLowShelfDb = cfg.paramLowShelfDb,
                                                    eqLowMidDb = cfg.paramLowMidDb,
                                                    eqHighMidDb = cfg.paramHighMidDb,
                                                    eqHighShelfDb = cfg.paramHighShelfDb
                                                )
                                            )
                                        },
                                        fn = fn
                                    )
                                    StudioDspEffectType.COMPRESSOR -> scopedBlockTransform(
                                        label = ann,
                                        transformFactory = {
                                            LiveEffectChain(
                                                LiveEffectChain.Spec(
                                                    compressorEnabled = true,
                                                    compressorThresholdDb = cfg.compThresholdDb,
                                                    compressorRatio = cfg.compRatio,
                                                    compressorMakeupGainDb = cfg.compMakeupDb,
                                                    compressorPeakLimiter = true
                                                )
                                            )
                                        },
                                        fn = fn
                                    )
                                    StudioDspEffectType.NOISE_GATE -> scopedBlockTransform(
                                        label = ann,
                                        transformFactory = {
                                            LiveEffectChain(
                                                LiveEffectChain.Spec(
                                                    gateEnabled = true,
                                                    gateThresholdDb = cfg.gateThresholdDb,
                                                    gateRangeDb = cfg.gateRangeDb
                                                )
                                            )
                                        },
                                        fn = fn
                                    )
                                    StudioDspEffectType.MASTERING_LIMITER -> scopedBlockTransform(
                                        label = ann,
                                        transformFactory = {
                                            LiveEffectChain(
                                                LiveEffectChain.Spec(
                                                    limiterEnabled = true,
                                                    limiterCeilingDb = cfg.limiterCeilingDb
                                                )
                                            )
                                        },
                                        fn = fn
                                    )
                                    StudioDspEffectType.STEREO_DELAY -> scopedBlockTransform(
                                        label = ann,
                                        transformFactory = {
                                            LiveEffectChain(
                                                LiveEffectChain.Spec(
                                                    echoEnabled = true,
                                                    echoDelayMs = cfg.delayMs,
                                                    echoFeedback = cfg.delayFeedback,
                                                    echoMix = cfg.delayMix
                                                )
                                            )
                                        },
                                        fn = fn
                                    )
                                    StudioDspEffectType.MULTIBAND_COMPRESSOR -> scopedBlockTransform(
                                        label = ann,
                                        transformFactory = {
                                            MultibandCompressorBlockTransform(
                                                cfg.mbLowCompDb,
                                                cfg.mbMidCompDb,
                                                cfg.mbHighCompDb,
                                                cfg.mbRatio
                                            )
                                        },
                                        fn = fn
                                    )
                                    StudioDspEffectType.TRANSIENT_SHAPER -> scopedBlockTransform(
                                        label = ann,
                                        transformFactory = {
                                            TransientShaperBlockTransform(
                                                cfg.transientAttack,
                                                cfg.transientSustain
                                            )
                                        },
                                        fn = fn
                                    )
                                    StudioDspEffectType.MASTERING_MAXIMIZER -> scopedBlockTransform(
                                        label = ann,
                                        transformFactory = {
                                            MaximizerBlockTransform(
                                                cfg.maximizerPushDb,
                                                cfg.maximizerCeilingDb
                                            )
                                        },
                                        fn = fn
                                    )
                                    StudioDspEffectType.DYNAMIC_EQ -> scopedBlockTransform(
                                        label = ann,
                                        transformFactory = {
                                            DynamicEqBlockTransform(
                                                cfg.dynamicEqFreqHz,
                                                cfg.dynamicEqThresholdDb,
                                                cfg.dynamicEqRangeDb
                                            )
                                        },
                                        fn = fn
                                    )
                                    StudioDspEffectType.DE_ESSER -> scopedBlockTransform(
                                        label = ann,
                                        transformFactory = {
                                            DeEsserBlockTransform(
                                                cfg.deEsserFreqHz,
                                                cfg.deEsserThresholdDb,
                                                cfg.deEsserReductionDb
                                            )
                                        },
                                        fn = fn
                                    )
                                    StudioDspEffectType.CONVOLUTION_REVERB -> scopedBlockTransform(
                                        label = ann,
                                        transformFactory = {
                                            ReverbBlockTransform(
                                                roomSize = cfg.reverbRoomSize,
                                                damping = cfg.reverbDamping,
                                                mix = cfg.reverbMix
                                            )
                                        },
                                        fn = fn
                                    )
                                    else -> scopedTransform(ann, fn)
                                }
                            } else {
                                scopedTransform(ann, fn)
                            }
                        },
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
                        externalChain = sharedDspChain,
                        onAfterApplySingleEffect = { }
                    )
                }

                focusedRackKey != null -> {
                    // Each effect builds its block transform and its in-memory transform once, so
                    // the preview and Apply run the same code over the same settings. The preview
                    // reports the block loop's own percentage, which is what makes the spoken
                    // number true rather than estimated.
                    val echoFactory: () -> StreamingAudioFile.BlockTransform = {
                        LiveEffectChain(
                            LiveEffectChain.Spec(
                                echoEnabled = true,
                                echoDelayMs = editSettings.echoDelayMs,
                                echoFeedback = editSettings.echoFeedback,
                                echoMix = editSettings.echoMix
                            )
                        )
                    }
                    val echoFn: (ShortArray) -> ShortArray = { src ->
                        audioProcessor.applyEcho(src, editSettings.echoDelayMs, editSettings.echoFeedback, editSettings.echoMix, sampleRate)
                    }
                    val reverbFactory: () -> StreamingAudioFile.BlockTransform = {
                        ReverbBlockTransform(editSettings.reverbRoomSize, editSettings.reverbDamping, editSettings.reverbMix)
                    }
                    val reverbFn: (ShortArray) -> ShortArray = { src ->
                        audioProcessor.applyReverb(src, editSettings.reverbRoomSize, editSettings.reverbDamping, editSettings.reverbMix, sampleRate)
                    }
                    val compressorFactory: () -> StreamingAudioFile.BlockTransform = {
                        LiveEffectChain(
                            LiveEffectChain.Spec(
                                compressorEnabled = true,
                                compressorThresholdDb = fxSettings.compressorThresholdDb,
                                compressorRatio = fxSettings.compressorRatio,
                                compressorMakeupGainDb = fxSettings.compressorMakeupGainDb,
                                compressorPeakLimiter = false
                            )
                        )
                    }
                    val compressorFn: (ShortArray) -> ShortArray = { src ->
                        StudioAudioProcessor.applyCompressor(
                            src,
                            fxSettings.compressorThresholdDb,
                            fxSettings.compressorRatio,
                            fxSettings.compressorMakeupGainDb,
                            peakLimiter = false
                        )
                    }
                    val limiterFactory: () -> StreamingAudioFile.BlockTransform = {
                        LiveEffectChain(
                            LiveEffectChain.Spec(
                                limiterEnabled = true,
                                limiterCeilingDb = fxSettings.peakLimiterCeilingDb
                            )
                        )
                    }
                    val limiterFn: (ShortArray) -> ShortArray = { src ->
                        StudioAudioProcessor.applyTruePeakLimiter(src, fxSettings.peakLimiterCeilingDb)
                    }
                    val flangerFactory: () -> StreamingAudioFile.BlockTransform = {
                        FlangerBlockTransform(
                            fxSettings.flangerRateHz,
                            fxSettings.flangerDepthMs,
                            fxSettings.flangerFeedback,
                            fxSettings.flangerMix
                        )
                    }
                    val flangerFn: (ShortArray) -> ShortArray = { src ->
                        StudioAudioProcessor.applyFlanger(
                            src,
                            fxSettings.flangerRateHz,
                            fxSettings.flangerDepthMs,
                            fxSettings.flangerFeedback,
                            fxSettings.flangerMix,
                            sampleRate
                        )
                    }
                    val chorusFactory: () -> StreamingAudioFile.BlockTransform = {
                        ChorusBlockTransform(fxSettings.chorusRateHz, fxSettings.chorusDepthMs, fxSettings.chorusMix)
                    }
                    val chorusFn: (ShortArray) -> ShortArray = { src ->
                        StudioAudioProcessor.applyChorus(src, fxSettings.chorusRateHz, fxSettings.chorusDepthMs, fxSettings.chorusMix, sampleRate)
                    }
                    val distortionFactory: () -> StreamingAudioFile.BlockTransform = {
                        LiveEffectChain(
                            LiveEffectChain.Spec(
                                overdriveEnabled = true,
                                overdriveDrive = fxSettings.distortionDrive,
                                overdriveTone = fxSettings.distortionTone
                            )
                        )
                    }
                    val distortionFn: (ShortArray) -> ShortArray = { src ->
                        StudioAudioProcessor.applyDistortion(src, fxSettings.distortionDrive, fxSettings.distortionTone)
                    }
                    val eq7Factory: () -> StreamingAudioFile.BlockTransform = {
                        Eq7BandBlockTransform(
                            fxSettings.eqBand60Hz,
                            fxSettings.eqBand150Hz,
                            fxSettings.eqBand400Hz,
                            fxSettings.eqBand1kHz,
                            fxSettings.eqBand2_5kHz,
                            fxSettings.eqBand6kHz,
                            fxSettings.eqBand15kHz
                        )
                    }
                    val eq7Fn: (ShortArray) -> ShortArray = { src ->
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
                    val eq10Factory: () -> StreamingAudioFile.BlockTransform = {
                        GraphicEq10BlockTransform(
                            listOf(
                                fxSettings.eq10Band31Hz,
                                fxSettings.eq10Band62Hz,
                                fxSettings.eq10Band125Hz,
                                fxSettings.eq10Band250Hz,
                                fxSettings.eq10Band500Hz,
                                fxSettings.eq10Band1kHz,
                                fxSettings.eq10Band2kHz,
                                fxSettings.eq10Band4kHz,
                                fxSettings.eq10Band8kHz,
                                fxSettings.eq10Band16kHz
                            ).toFloatArray(),
                            fxSettings.eq10BandLowCut
                        )
                    }
                    val eq10Fn: (ShortArray) -> ShortArray = { src ->
                        StudioAudioProcessor.apply10BandEq(
                            src,
                            listOf(
                                fxSettings.eq10Band31Hz,
                                fxSettings.eq10Band62Hz,
                                fxSettings.eq10Band125Hz,
                                fxSettings.eq10Band250Hz,
                                fxSettings.eq10Band500Hz,
                                fxSettings.eq10Band1kHz,
                                fxSettings.eq10Band2kHz,
                                fxSettings.eq10Band4kHz,
                                fxSettings.eq10Band8kHz,
                                fxSettings.eq10Band16kHz
                            ),
                            fxSettings.eq10BandLowCut
                        )
                    }
                    when (focusedRackKey) {
                        StudioSingleEffectKey.ECHO -> EchoEffectCard(
                            echoEnabled = editSettings.echoEnabled,
                            onEchoEnabledChange = {
                                val next = editSettings.copy(echoEnabled = it)
                                onUpdateEditSettings(next)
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
                                toggleEffectPreviewWithBlock("rack_echo", "Echo Delay", echoFactory, echoFn)
                            },
                            isPreviewPlaying = activePreviewKey == "rack_echo" && isPlayingAudio && isAuditioningPreview,
                            onApplySingleEffect = {
                                scopedBlockTransform(
                                    label = "Applied Echo delay",
                                    transformFactory = echoFactory,
                                    fn = echoFn
                                )
                            }
                        )
                        StudioSingleEffectKey.REVERB -> ReverbEffectCard(
                            reverbEnabled = editSettings.reverbEnabled,
                            onReverbEnabledChange = {
                                val next = editSettings.copy(reverbEnabled = it)
                                onUpdateEditSettings(next)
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
                                toggleEffectPreviewWithBlock("rack_reverb", "Reverb", reverbFactory, reverbFn)
                            },
                            isPreviewPlaying = activePreviewKey == "rack_reverb" && isPlayingAudio && isAuditioningPreview,
                            onApplySingleEffect = {
                                scopedBlockTransform(
                                    label = "Applied Reverb",
                                    transformFactory = reverbFactory,
                                    fn = reverbFn
                                )
                            }
                        )
                        StudioSingleEffectKey.COMPRESSOR -> CompressorEffectCard(
                            settings = fxSettings,
                            onSettingsChanged = { next ->
                                val onlySwitchChanged = next.copy(compressorEnabled = fxSettings.compressorEnabled) == fxSettings

                                onUpdateFxSettings(next)
                                onUpdateEditSettings(editSettings.copy(studioFx = next))
                                if (!onlySwitchChanged) queueScopedEffect("Apply Dynamics Compressor") { src, _ ->
                                    StudioAudioProcessor.applyCompressor(
                                        src,
                                        next.compressorThresholdDb,
                                        next.compressorRatio,
                                        next.compressorMakeupGainDb,
                                        peakLimiter = false
                                    )
                                }
                            },
                            alwaysExpanded = true,
                            onPreviewSingleEffect = {
                                toggleEffectPreviewWithBlock("rack_compressor", "Dynamics Compressor", compressorFactory, compressorFn)
                            },
                            isPreviewPlaying = activePreviewKey == "rack_compressor" && isPlayingAudio && isAuditioningPreview,
                            onApplySingleEffect = {
                                scopedBlockTransform(
                                    label = "Applied Dynamics Compressor",
                                    transformFactory = compressorFactory,
                                    fn = compressorFn
                                )
                            }
                        )
                        StudioSingleEffectKey.PEAK_LIMITER -> PeakLimiterEffectCard(
                            settings = fxSettings,
                            onSettingsChanged = { next ->
                                val onlySwitchChanged = next.copy(peakLimiterEnabled = fxSettings.peakLimiterEnabled) == fxSettings

                                onUpdateFxSettings(next)
                                onUpdateEditSettings(editSettings.copy(studioFx = next))
                                if (!onlySwitchChanged) queueScopedEffect("Apply Peak Limiter") { src, _ ->
                                    StudioAudioProcessor.applyTruePeakLimiter(src, next.peakLimiterCeilingDb)
                                }
                            },
                            alwaysExpanded = true,
                            onPreviewSingleEffect = {
                                toggleEffectPreviewWithBlock("rack_peak_limiter", "Peak Limiter", limiterFactory, limiterFn)
                            },
                            isPreviewPlaying = activePreviewKey == "rack_peak_limiter" && isPlayingAudio && isAuditioningPreview,
                            onApplySingleEffect = {
                                scopedBlockTransform(
                                    label = "Applied Peak Limiter",
                                    transformFactory = limiterFactory,
                                    fn = limiterFn
                                )
                            }
                        )
                        StudioSingleEffectKey.FLANGER -> FlangerEffectCard(
                            settings = fxSettings,
                            onSettingsChanged = { next ->
                                val onlySwitchChanged = next.copy(flangerEnabled = fxSettings.flangerEnabled) == fxSettings

                                onUpdateFxSettings(next)
                                onUpdateEditSettings(editSettings.copy(studioFx = next))
                                if (!onlySwitchChanged) queueScopedEffect("Apply Flanger") { src, sr ->
                                    StudioAudioProcessor.applyFlanger(src, next.flangerRateHz, next.flangerDepthMs, next.flangerFeedback, next.flangerMix, sr)
                                }
                            },
                            alwaysExpanded = true,
                            onPreviewSingleEffect = {
                                toggleEffectPreviewWithBlock("rack_flanger", "Flanger", flangerFactory, flangerFn)
                            },
                            isPreviewPlaying = activePreviewKey == "rack_flanger" && isPlayingAudio && isAuditioningPreview,
                            onApplySingleEffect = {
                                scopedBlockTransform(
                                    label = "Applied Flanger",
                                    transformFactory = flangerFactory,
                                    fn = flangerFn
                                )
                            }
                        )
                        StudioSingleEffectKey.CHORUS -> ChorusEffectCard(
                            settings = fxSettings,
                            onSettingsChanged = { next ->
                                val onlySwitchChanged = next.copy(chorusEnabled = fxSettings.chorusEnabled) == fxSettings

                                onUpdateFxSettings(next)
                                onUpdateEditSettings(editSettings.copy(studioFx = next))
                                if (!onlySwitchChanged) queueScopedEffect("Apply Chorus") { src, sr ->
                                    StudioAudioProcessor.applyChorus(src, next.chorusRateHz, next.chorusDepthMs, next.chorusMix, sr)
                                }
                            },
                            alwaysExpanded = true,
                            onPreviewSingleEffect = {
                                toggleEffectPreviewWithBlock("rack_chorus", "Chorus", chorusFactory, chorusFn)
                            },
                            isPreviewPlaying = activePreviewKey == "rack_chorus" && isPlayingAudio && isAuditioningPreview,
                            onApplySingleEffect = {
                                scopedBlockTransform(
                                    label = "Applied Chorus",
                                    transformFactory = chorusFactory,
                                    fn = chorusFn
                                )
                            }
                        )
                        StudioSingleEffectKey.DISTORTION -> DistortionEffectCard(
                            settings = fxSettings,
                            onSettingsChanged = { next ->
                                val onlySwitchChanged = next.copy(distortionEnabled = fxSettings.distortionEnabled) == fxSettings

                                onUpdateFxSettings(next)
                                onUpdateEditSettings(editSettings.copy(studioFx = next))
                                if (!onlySwitchChanged) queueScopedEffect("Apply Overdrive Distortion") { src, _ ->
                                    StudioAudioProcessor.applyDistortion(src, next.distortionDrive, next.distortionTone)
                                }
                            },
                            alwaysExpanded = true,
                            onPreviewSingleEffect = {
                                toggleEffectPreviewWithBlock("rack_distortion", "Distortion", distortionFactory, distortionFn)
                            },
                            isPreviewPlaying = activePreviewKey == "rack_distortion" && isPlayingAudio && isAuditioningPreview,
                            onApplySingleEffect = {
                                scopedBlockTransform(
                                    label = "Applied Overdrive Distortion",
                                    transformFactory = distortionFactory,
                                    fn = distortionFn
                                )
                            }
                        )
                        StudioSingleEffectKey.EQ_7_BAND -> Eq7BandEffectCard(
                            settings = fxSettings,
                            onSettingsChanged = { next ->
                                val onlySwitchChanged = next.copy(eq7BandEnabled = fxSettings.eq7BandEnabled) == fxSettings

                                onUpdateFxSettings(next)
                                onUpdateEditSettings(editSettings.copy(studioFx = next))
                                if (!onlySwitchChanged) queueScopedEffect("Apply 7-Band Graphic EQ") { src, _ ->
                                    StudioAudioProcessor.apply7BandEq(
                                        src,
                                        next.eqBand60Hz,
                                        next.eqBand150Hz,
                                        next.eqBand400Hz,
                                        next.eqBand1kHz,
                                        next.eqBand2_5kHz,
                                        next.eqBand6kHz,
                                        next.eqBand15kHz
                                    )
                                }
                            },
                            alwaysExpanded = true,
                            onPreviewSingleEffect = {
                                toggleEffectPreviewWithBlock("rack_eq7band", "7-Band EQ", eq7Factory, eq7Fn)
                            },
                            isPreviewPlaying = activePreviewKey == "rack_eq7band" && isPlayingAudio && isAuditioningPreview,
                            onApplySingleEffect = {
                                scopedBlockTransform(
                                    label = "Applied 7-Band Graphic EQ",
                                    transformFactory = eq7Factory,
                                    fn = eq7Fn
                                )
                            }
                        )
                        StudioSingleEffectKey.EQ_10_BAND -> Eq10BandEffectCard(
                            settings = fxSettings,
                            onSettingsChanged = { next ->
                                val onlySwitchChanged = next.copy(eq10BandEnabled = fxSettings.eq10BandEnabled) == fxSettings

                                onUpdateFxSettings(next)
                                onUpdateEditSettings(editSettings.copy(studioFx = next))
                                if (!onlySwitchChanged) queueScopedEffect("Apply 10-Band Graphic EQ") { src, _ ->
                                    StudioAudioProcessor.apply10BandEq(
                                        src,
                                        listOf(
                                            next.eq10Band31Hz,
                                            next.eq10Band62Hz,
                                            next.eq10Band125Hz,
                                            next.eq10Band250Hz,
                                            next.eq10Band500Hz,
                                            next.eq10Band1kHz,
                                            next.eq10Band2kHz,
                                            next.eq10Band4kHz,
                                            next.eq10Band8kHz,
                                            next.eq10Band16kHz
                                        ),
                                        next.eq10BandLowCut
                                    )
                                }
                            },
                            alwaysExpanded = true,
                            onPreviewSingleEffect = {
                                toggleEffectPreviewWithBlock("rack_eq10band", "10-Band EQ", eq10Factory, eq10Fn)
                            },
                            isPreviewPlaying = activePreviewKey == "rack_eq10band" && isPlayingAudio && isAuditioningPreview,
                            onApplySingleEffect = {
                                scopedBlockTransform(
                                    label = "Applied 10-Band Graphic EQ",
                                    transformFactory = eq10Factory,
                                    fn = eq10Fn
                                )
                            }
                        )
                        StudioSingleEffectKey.PITCH_POLARITY -> PitchPolarityEffectCard(
                            settings = fxSettings,
                            onSettingsChanged = { next ->
                                onUpdateFxSettings(next)
                                onUpdateEditSettings(editSettings.copy(studioFx = next))
                                queueScopedEffect("Apply Pitch & Polarity") { src, sr ->
                                    var out = src
                                    if (next.pitchShiftSemitones != 0) {
                                        out = StudioAudioProcessor.applyPitchShift(out, next.pitchShiftSemitones)
                                    }
                                    if (next.invertPhase) {
                                        out = AudioEffectsProEngine.invertPhase(out, sampleRate = sr)
                                    }
                                    out
                                }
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
                                val semitones = fxSettings.pitchShiftSemitones
                                val invert = fxSettings.invertPhase
                                if (semitones == 0 && invert) {
                                    // Polarity on its own is a counted pass, so it says a percentage.
                                    scopedBlockTransform(
                                        label = "Applied Pitch and Polarity",
                                        transformFactory = { PolarityBlockTransform() }
                                    ) { src ->
                                        AudioEffectsProEngine.invertPhase(src, sampleRate = sampleRate)
                                    }
                                } else {
                                    scopedTransform("Applied Pitch and Polarity") { src ->
                                        var out = src
                                        if (semitones != 0) {
                                            out = StudioAudioProcessor.applyPitchShift(out, semitones)
                                        }
                                        if (invert) {
                                            out = AudioEffectsProEngine.invertPhase(out, sampleRate = sampleRate)
                                        }
                                        out
                                    }
                                }
                            }
                        )
                        null -> Unit
                    }
                }
            }
            return@Column
        }

        // ================= CATEGORY-BASED INDIVIDUAL BUTTONS LIST =================
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(listFocusRequester)
                .focusable()
                .testTag("card_effects_category_list"),
            colors = CardDefaults.cardColors(
                containerColor = if (isHighContrast) Color(0xFF121212) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
            ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Effect Categories",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.semantics { heading() }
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
                OutlinedButton(
                    onClick = {
                        showPresetBrowser = true
                        AccessibilityHelper.announceAction(view, context, "Presets opened")
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_fx_presets_browser")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Presets, browse ready-made effect chains, " +
                                AudioEffectPresetsCatalog.groups.size + " groups"
                        }
                ) {
                    Text("Presets", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (showPresetBrowser) {
            AudioPresetBrowserDialog(
                groups = AudioEffectPresetsCatalog.groups,
                onDismiss = { showPresetBrowser = false },
                onApply = { preset ->
                    scopedTransform("Applied " + preset.name) { source ->
                        preset.applyTransform(source, WavAudioProcessor(), 0L, 0L)
                    }
                }
            )
        }

        val categoriesToShow = remember(activeCategory) {
            if (activeCategory == EffectsWorkspaceCategory.ALL) {
                EffectsWorkspaceCategory.entries.filter { it != EffectsWorkspaceCategory.ALL }
            } else {
                listOf(activeCategory)
            }
        }

        categoriesToShow.forEach { category ->
            val utilityEffects = remember(category) {
                CategoryUtilityEffectKey.entries.filter { it.category == category }
            }
            val rackKeys = remember(category) {
                StudioSingleEffectKey.entries.filter { category.matchesRackKey(it) }
            }
            val dspEffects = remember(category) {
                StudioDspEffectType.entries.filter { category.matchesDspEffect(it) }
            }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("card_fx_cat_buttons_${category.id}"),
                colors = CardDefaults.cardColors(
                    containerColor = if (isHighContrast) Color(0xFF141414) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = category.label,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.semantics { heading() }
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (category == EffectsWorkspaceCategory.REPAIR) {
                            OutlinedButton(
                                onClick = {
                                    denoisePanelMode = DenoisePanelMode.NOISE_REDUCTION
                                    focusedAdaptiveDenoise = true
                                    AccessibilityHelper.announceAction(view, context, "Noise Reduction selected")
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_fx_tab_noise_reduction")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = "Noise Reduction"
                                    }
                            ) {
                                Text("Noise Reduction", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }

                            OutlinedButton(
                                onClick = {
                                    denoisePanelMode = DenoisePanelMode.AUTO_ADAPTIVE
                                    focusedAdaptiveDenoise = true
                                    AccessibilityHelper.announceAction(view, context, "Auto Adaptive selected")
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_fx_tab_auto_adaptive")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = "Auto Adaptive"
                                    }
                            ) {
                                Text("Auto Adaptive", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }

                            OutlinedButton(
                                onClick = {
                                    previewScope.launch {
                                        val result = withContext(Dispatchers.Default) {
                                            StudioAudioProcessor.reduceBreaths(
                                                pcm,
                                                sampleRate,
                                                trimStartMs,
                                                trimEndMs
                                            )
                                        }
                                        if (result.count == 0) {
                                            AccessibilityHelper.announceAction(
                                                view,
                                                context,
                                                "No breaths found. Nothing was changed."
                                            )
                                        } else {
                                            val breaths = if (result.count == 1) {
                                                "1 breath"
                                            } else {
                                                result.count.toString() + " breaths"
                                            }
                                            onApplyPcmTransform(
                                                "Lowered " + breaths + " by " +
                                                    result.attenuationDb +
                                                    " decibels. Undo puts them back."
                                            ) { source ->
                                                StudioAudioProcessor.reduceBreaths(
                                                    source,
                                                    sampleRate,
                                                    trimStartMs,
                                                    trimEndMs
                                                ).pcm
                                            }
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_fx_tab_reduce_breaths")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription =
                                            "Reduce Breaths, lowers breaths between words and never touches a voiced sound"
                                    }
                            ) {
                                Text("Reduce Breaths", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }

                            OutlinedButton(
                                onClick = {
                                    onApplyPcmTransform(
                                        "Podcast Voice applied: hum notched at 50 and 60 hertz, " +
                                            "rumble out, gentle compression, de-essed, presence added, " +
                                            "set to minus 16 LUFS."
                                    ) { source ->
                                        StudioAudioProcessor.applyPodcastVoicePreset(source, sampleRate)
                                    }
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_fx_tab_podcast_voice")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription =
                                            "Podcast Voice, one tap: high pass, gentle compression, de-ess, presence, minus 16 LUFS"
                                    }
                            ) {
                                Text("Podcast Voice", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }

                            OutlinedButton(
                                onClick = {
                                    val analysisScope = if (isSubRange) {
                                        StudioAudioProcessor.cropToSelection(
                                            pcm,
                                            trimStartMs,
                                            trimEndMs,
                                            sampleRate
                                        )
                                    } else {
                                        pcm
                                    }
                                    val analysis = StudioAudioProcessor.proToneAnalysis(
                                        analysisScope,
                                        sampleRate
                                    )
                                    if (analysis.nothingToDo) {
                                        AccessibilityHelper.announceAction(
                                            view,
                                            context,
                                            analysis.summary
                                        )
                                    } else {
                                        scopedTransform(analysis.summary) { source ->
                                            StudioAudioProcessor.applyProTone(
                                                source,
                                                analysis.gainsDb
                                            )
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_fx_tab_pro_tone")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription =
                                            "Pro Tone, one tap: analyses the balance of the sound and corrects it"
                                    }
                            ) {
                                Text("Pro Tone", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        utilityEffects.forEach { uKey ->
                            OutlinedButton(
                                onClick = {
                                    focusedUtilityKey = uKey
                                    AccessibilityHelper.announceAction(view, context, "${uKey.title} selected")
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_fx_tab_${uKey.tag}")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = uKey.title
                                    }
                            ) {
                                Text(uKey.shortLabel, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        rackKeys.forEach { rKey ->
                            OutlinedButton(
                                onClick = {
                                    focusedRackKey = rKey
                                    AccessibilityHelper.announceAction(view, context, "${rKey.title} selected")
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_fx_tab_${rKey.tag}")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = rKey.title
                                    }
                            ) {
                                Text(rKey.shortLabel, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        dspEffects.forEach { effect ->
                            OutlinedButton(
                                onClick = {
                                    focusedDspEffect = effect
                                    AccessibilityHelper.announceAction(view, context, "${effect.titleEn} selected")
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_fx_tab_dsp_${effect.id}")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = effect.titleEn
                                    }
                            ) {
                                Text(effect.titleEn, fontSize = 12.sp)
                            }
                        }

                        if (category == EffectsWorkspaceCategory.CREATIVE) {
                            Button(
                                onClick = {
                                    showProChains = true
                                    AccessibilityHelper.announceAction(view, context, "Effect Chains & Presets Builder selected")
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_fx_tab_pro_chains")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = "Effect Chains & Presets"
                                    }
                            ) {
                                Text("Effect Chains & Presets", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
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
