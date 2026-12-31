package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.accessibility.AccessibilityHelper
import com.example.accessibility.VibrationType
import com.example.accessibility.accessibleChipSemantics
import com.example.accessibility.accessibleToggleRow
import com.example.audio.AdaptiveSpectralDenoiser
import com.example.audio.AudioEditSettings
import com.example.audio.AudioEffectsProEngine
import com.example.audio.AudioPlayerManager
import com.example.audio.AudioRecorderManager
import com.example.audio.CuePoint
import com.example.audio.EqPreset
import com.example.audio.ScrubDirection
import com.example.audio.SpectralDenoiseParams
import com.example.audio.SpectralNoiseProfile
import com.example.audio.MaskSteps
import com.example.audio.MdxOnnxSeparator
import com.example.audio.StemSeparationMode
import com.example.audio.StudioAudioProcessor
import com.example.audio.StudioFxSettings
import com.example.audio.WavAudioProcessor
import com.example.data.MediaRepository
import com.example.data.StudioPreferences
import com.example.data.StudioSettingsState
import com.example.ui.components.AccessibleAudioPickerDialog
import com.example.ui.components.AccessibleAudioWaveform
import com.example.ui.components.AccessibleEffectSlider
import com.example.ui.components.AccessibleExportDialog
import com.example.ui.components.AccessiblePreviewPlaybackSlider
import com.example.ui.components.AccessibleTransportControls
import com.example.ui.components.AccessibleTrimSection
import com.example.ui.components.ActiveEffectChipData
import com.example.ui.components.ActiveEffectsLongPressBar
import com.example.ui.components.AudioControlDeckCard
import com.example.ui.components.AudioOpenDialog
import com.example.ui.components.AudioProjectTab
import com.example.ui.components.AudioStudioCommand
import com.example.ui.components.AudioVisualMode
import com.example.ui.components.MusicRebalancePanel
import com.example.ui.components.OpenProjectsTabBar
import com.example.ui.components.FeatureGuideButton
import com.example.ui.components.FeatureGuideTopic
import com.example.ui.components.SingleFeatureGuideDialog
import com.example.ui.components.StudioAudioPropertiesDialog
import com.example.ui.components.StudioAudioStatsDialog
import com.example.ui.components.StudioBlankProjectDialog
import com.example.ui.components.StudioCuePointsDialog
import com.example.ui.components.StudioEffectsRackDialog
import com.example.ui.components.StudioGainDialog
import com.example.ui.components.StudioInsertSilenceDialog
import com.example.ui.components.StudioMixAudioDialog
import com.example.ui.components.StudioSingleEffectKey
import com.example.ui.components.StudioSpecifyViewDialog
import com.example.ui.components.StudioToneGeneratorDialog
import com.example.ui.components.StudioVoiceOverDialog
import com.example.ui.components.VoiceOverSourceChoice
import com.example.ui.components.WaveformViewportMath
import com.example.ui.components.WaveformViewportSnapshot
import com.example.data.FxDefaultsStore
import com.example.storage.StorageExportManager
import com.example.ui.theme.LocalHighContrast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AudioStudioScreen(
    mediaRepository: MediaRepository,
    hapticsEnabled: Boolean,
    defaultExportFormat: String = "WAV",
    followCursor: Boolean = true,
    onNavigateToExports: () -> Unit,
    pendingCommand: AudioStudioCommand? = null,
    onCommandHandled: () -> Unit = {},
    onOpenHelpRequested: () -> Unit = {},
    initialPcm: ShortArray? = null,
    initialTitle: String? = null,
    initialBaseName: String? = null,
    initialSourceUri: Uri? = null,
    initialTrimStartMs: Long? = null,
    initialTrimEndMs: Long? = null,
    onSyncToProjectHub: ((String, String?, ShortArray, Int) -> Unit)? = null,
    onSyncTrimToProjectHub: ((Long, Long) -> Unit)? = null,
    visualModeEnabled: Boolean = true,
    showZoomControls: Boolean = true,
    showWaveformDisplay: Boolean = true,
    showTrimExtraControls: Boolean = true,
    recordingSettings: StudioSettingsState? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val isHighContrast = LocalHighContrast.current

    val audioProcessor = remember { WavAudioProcessor(context) }
    val playerManager = remember { AudioPlayerManager(context) }
    val recorderManager = remember { AudioRecorderManager(context) }

    DisposableEffect(Unit) {
        onDispose {
            playerManager.release()
        }
    }

    // Multi-Document Workspace & Track Data (Clean untitled starter project, no demo melody)
    val openProjects = remember { mutableStateListOf<AudioProjectTab>() }
    var activeProjectIndex by remember { mutableIntStateOf(0) }
    var mainTrackTitle by remember { mutableStateOf(initialTitle?.takeIf { it.isNotBlank() } ?: "Untitled Project") }
    var openedFileBaseName by remember { mutableStateOf<String?>(initialBaseName) }
    var currentTrackSourceUri by remember { mutableStateOf<Uri?>(initialSourceUri) }
    var rawOriginalPcm by remember { mutableStateOf<ShortArray?>(null) }
    // The untouched audio of the file he opened, kept for this session so Bypass can play it.
    var bypassOriginalPcm by remember { mutableStateOf<ShortArray?>(null) }
    var hearingOriginal by remember { mutableStateOf(false) }
    val workingSampleRate by playerManager.sampleRate.collectAsState()

    // Trim State (declared before LaunchedEffect so initial seed updates resolve cleanly)
    var trimStartMs by remember { mutableLongStateOf(initialTrimStartMs ?: 0L) }
    var trimEndMs by remember { mutableLongStateOf(initialTrimEndMs ?: 5000L) }

    LaunchedEffect(Unit) {
        if (rawOriginalPcm == null) {
            val seedPcm = initialPcm ?: ShortArray(5 * workingSampleRate)
            val seedTitle = initialTitle?.takeIf { it.isNotBlank() } ?: "Untitled Project"
            rawOriginalPcm = seedPcm
            mainTrackTitle = seedTitle
            playerManager.loadPcmData(seedPcm, workingSampleRate)
            val seedDurMs = ((seedPcm.size.toDouble() / workingSampleRate) * 1000.0).toLong()
            val resolvedStart = (initialTrimStartMs ?: 0L).coerceIn(0L, seedDurMs)
            val resolvedEnd = (initialTrimEndMs?.takeIf { it > resolvedStart } ?: seedDurMs).coerceIn(resolvedStart, seedDurMs)
            trimStartMs = resolvedStart
            trimEndMs = resolvedEnd
            if (openProjects.isEmpty()) {
                openProjects.add(
                    AudioProjectTab(
                        title = seedTitle,
                        baseFileName = initialBaseName,
                        pcm = seedPcm,
                        sampleRate = workingSampleRate,
                        trimStartMs = resolvedStart,
                        trimEndMs = resolvedEnd,
                        currentPositionMs = 0L,
                        cuePoints = emptyList(),
                        isBlankProject = initialPcm == null,
                        sourceUri = initialSourceUri
                    )
                )
            }
        }
    }

    val isPlaying by playerManager.isPlaying.collectAsState()
    val durationMs by playerManager.durationMs.collectAsState()
    val livePlaybackRate by playerManager.playbackRate.collectAsState()
    val liveVolumeLevel by playerManager.volumeLevel.collectAsState()
    val activeScrubDirection by playerManager.scrubDirection.collectAsState()
    var scrubSpeed by remember {
        mutableFloatStateOf(
            recordingSettings?.audioScrubSpeed ?: StudioPreferences.loadSettings(context).audioScrubSpeed
        )
    }
    LaunchedEffect(recordingSettings?.audioScrubSpeed) {
        recordingSettings?.audioScrubSpeed?.let { incoming ->
            val normalized = StudioPreferences.normalizeScrubSpeed(incoming)
            if (kotlin.math.abs(scrubSpeed - normalized) > 0.05f) {
                scrubSpeed = normalized
            }
        }
    }
    LaunchedEffect(scrubSpeed) {
        playerManager.setScrubSpeed(scrubSpeed)
    }
    LaunchedEffect(recordingSettings?.audioPlaybackRate) {
        val targetRate = recordingSettings?.audioPlaybackRate
            ?: StudioPreferences.loadSettings(context).audioPlaybackRate
        playerManager.setPlaybackRate(targetRate)
    }
    val savedExports by mediaRepository.exportedFiles.collectAsState()

    // View State
    var viewWindowStartMs by remember { mutableLongStateOf(0L) }
    var viewWindowSpanMs by remember { mutableStateOf<Long?>(null) }
    var verticalZoom by remember { mutableFloatStateOf(1.0f) }
    val viewHistoryStack = remember { mutableStateListOf<WaveformViewportSnapshot>() }
    var showSpecifyViewDialog by remember { mutableStateOf(false) }
    var visualMode by remember { mutableStateOf(AudioVisualMode.WAVEFORM) }
    var isLooping by remember { mutableStateOf(false) }

    val pushViewHistory: () -> Unit = {
        val snap = WaveformViewportSnapshot(viewWindowStartMs, viewWindowSpanMs, verticalZoom)
        if (viewHistoryStack.lastOrNull() != snap) {
            if (viewHistoryStack.size >= 20) viewHistoryStack.removeAt(0)
            viewHistoryStack.add(snap)
        }
    }

    val resetViewToAll: (Boolean) -> Unit = { recordHistory ->
        if (recordHistory) pushViewHistory()
        viewWindowStartMs = 0L
        viewWindowSpanMs = null
        if (!recordHistory) verticalZoom = 1.0f
    }

    val applyTimeSpanWindow: (Long, Long) -> Unit = { targetSpanMs, anchorMs ->
        val safeDur = durationMs.coerceAtLeast(100L)
        pushViewHistory()
        val clampedSpan = targetSpanMs.coerceIn(10L, safeDur)
        if (clampedSpan >= safeDur) {
            viewWindowStartMs = 0L
            viewWindowSpanMs = null
        } else {
            val maxStart = (safeDur - clampedSpan).coerceAtLeast(0L)
            viewWindowSpanMs = clampedSpan
            viewWindowStartMs = (anchorMs - clampedSpan / 2L).coerceIn(0L, maxStart)
        }
    }

    LaunchedEffect(isPlaying, isLooping, followCursor, viewWindowSpanMs, durationMs) {
        playerManager.currentPositionMs.collect { pos ->
            val span = viewWindowSpanMs
            if (followCursor && span != null && durationMs > 0L) {
                if (pos < viewWindowStartMs || pos > viewWindowStartMs + span) {
                    val maxStart = (durationMs - span).coerceAtLeast(0L)
                    viewWindowStartMs = (pos - span / 2L).coerceIn(0L, maxStart)
                }
            }
            if (isPlaying && isLooping && durationMs > 0 && pos >= durationMs - 120L) {
                playerManager.seekTo(0L)
                playerManager.play()
            }
        }
    }

    LaunchedEffect(durationMs) {
        if (durationMs <= 0L) {
            trimStartMs = 0L
            trimEndMs = 0L
        } else {
            trimStartMs = trimStartMs.coerceIn(0L, (durationMs - 1L).coerceAtLeast(0L))
            trimEndMs = if (trimEndMs in (trimStartMs + 1L)..durationMs) trimEndMs else durationMs
        }
    }

    // Effects & DSP Settings (Managed cleanly in Effect/Tools Modals)
    var masterVolume by remember { mutableFloatStateOf(1.0f) }
    var fadeInMs by remember { mutableLongStateOf(500L) }
    var fadeOutMs by remember { mutableLongStateOf(1000L) }
    var selectedEq by remember { mutableStateOf(FxDefaultsStore.loadEq(context)) }
    var echoEnabled by remember { mutableStateOf(false) }
    var echoDelayMs by remember { mutableLongStateOf(280L) }
    var echoFeedback by remember { mutableFloatStateOf(0.45f) }
    var echoMix by remember { mutableFloatStateOf(0.35f) }
    var reverbEnabled by remember { mutableStateOf(false) }
    var reverbRoomSize by remember { mutableFloatStateOf(0.65f) }
    var reverbDamping by remember { mutableFloatStateOf(0.40f) }
    var reverbMix by remember { mutableFloatStateOf(0.35f) }
    var noiseReductionEnabled by remember { mutableStateOf(false) }
    var noiseReductionIntensity by remember { mutableFloatStateOf(0.60f) }
    var denoiseParams by remember { mutableStateOf(SpectralDenoiseParams()) }
    var capturedNoiseProfile by remember(activeProjectIndex) { mutableStateOf<SpectralNoiseProfile?>(null) }
    var liveDenoiseArmed by remember { mutableStateOf(true) }
    var noiseGateEnabled by remember { mutableStateOf(false) }
    var noiseGateThreshold by remember { mutableFloatStateOf(0.08f) }
    var bassBoost by remember { mutableFloatStateOf(0.0f) }
    var trebleBoost by remember { mutableFloatStateOf(0.0f) }
    var speedMultiplier by remember { mutableFloatStateOf(1.0f) }
    var isReversed by remember { mutableStateOf(false) }
    var studioFxSettings by remember {
        mutableStateOf(FxDefaultsStore.loadFx(context) ?: StudioFxSettings())
    }
    // Saved as he changes it, so a restart opens the rack he left rather than the factory one.
    LaunchedEffect(studioFxSettings, selectedEq) {
        FxDefaultsStore.save(context, studioFxSettings, selectedEq)
    }

    // Cue Points & Clipboard
    var cuePoints by remember { mutableStateOf(listOf<CuePoint>()) }
    var clipboardPcm by remember { mutableStateOf<ShortArray?>(null) }

    // Modal Visibility Flags
    var showOpenAudioDialog by remember { mutableStateOf(false) }
    var showAccessibleAudioPicker by remember { mutableStateOf(false) }
    var accessibleAudioPickerPurpose by remember { mutableStateOf("open") }
    var openInNewTab by remember { mutableStateOf(true) }
    var isImportingAudio by remember { mutableStateOf(false) }
    var importingMessage by remember { mutableStateOf("") }
    val importMutex = remember { Mutex() }
    var showBlankProjectDialog by remember { mutableStateOf(false) }
    var showMixAudioDialog by remember { mutableStateOf(false) }
    var pickedMixTitle by remember { mutableStateOf<String?>(null) }
    var pickedMixPcm by remember { mutableStateOf<ShortArray?>(null) }
    var showSilenceDialog by remember { mutableStateOf(false) }
    var showToneDialog by remember { mutableStateOf(false) }
    var showGainDialog by remember { mutableStateOf(false) }
    var showStatsDialog by remember { mutableStateOf(false) }
    var currentAudioStats by remember { mutableStateOf<StudioAudioProcessor.AudioStats?>(null) }
    var showPropertiesDialog by remember { mutableStateOf(false) }
    var showCuePointsDialog by remember { mutableStateOf(false) }
    var showVoiceOverDialog by remember { mutableStateOf(false) }
    var pickedVoiceOverTitle by remember { mutableStateOf<String?>(null) }
    var pickedVoiceOverPcm by remember { mutableStateOf<ShortArray?>(null) }
    var pickedVoiceOverDurMs by remember { mutableLongStateOf(0L) }
    var isDecodingVoiceOverFile by remember { mutableStateOf(false) }
    var showEffectsRackDialog by remember { mutableStateOf(false) }
    var effectsCategoryIndex by remember { mutableIntStateOf(0) }
    var selectedSingleEffect by remember { mutableStateOf<StudioSingleEffectKey?>(null) }
    var isApplyingProFx by remember { mutableStateOf(false) }
    var showMusicRebalanceDialog by remember { mutableStateOf(false) }
    var activeGuideTopic by remember { mutableStateOf<FeatureGuideTopic?>(null) }

    LaunchedEffect(
        showEffectsRackDialog,
        effectsCategoryIndex,
        noiseReductionEnabled,
        denoiseParams,
        capturedNoiseProfile,
        liveDenoiseArmed
    ) {
        val liveActive = showEffectsRackDialog &&
            effectsCategoryIndex == 1 &&
            noiseReductionEnabled &&
            liveDenoiseArmed
        playerManager.setRealtimeDenoiseParams(denoiseParams)
        playerManager.setRealtimeNoiseProfile(capturedNoiseProfile)
        playerManager.setRealtimeDenoiseEnabled(liveActive)
    }
    DisposableEffect(Unit) {
        onDispose {
            playerManager.setRealtimeDenoiseEnabled(false)
        }
    }

    // Mic & Anti-Crackle Recording Parameters
    var showMicAdvancedSettings by remember { mutableStateOf(false) }
    var recordSelectionMode by remember { mutableStateOf(false) }
    var recentOpenedTitles by remember { mutableStateOf(listOf<String>()) }
    var micVolume by remember { mutableFloatStateOf(recordingSettings?.recordingInputGain ?: 1.0f) }
    var micAutoGain by remember { mutableStateOf(recordingSettings?.recordingAutoGainEnabled ?: true) }
    var micBufferSize by remember { mutableIntStateOf(2048) }
    val resolvedRecConfig by recorderManager.resolvedConfig.collectAsState()
    LaunchedEffect(recordingSettings) {
        if (recordingSettings != null) {
            recorderManager.applySettings(recordingSettings)
            micVolume = StudioPreferences.normalizeInputGain(recordingSettings.recordingInputGain)
            micAutoGain = recordingSettings.recordingAutoGainEnabled
        }
    }
    val micAmplitude by recorderManager.amplitude.collectAsState()
    val isTooLoud by recorderManager.isTooLoudWarning.collectAsState()
    val isRecording by recorderManager.isRecording.collectAsState()
    val recordedDurationMs by recorderManager.recordedDurationMs.collectAsState()

    // Export State
    var showExportDialog by remember { mutableStateOf(false) }
    var exportTargetFormat by remember { mutableStateOf(defaultExportFormat) }
    var isExporting by remember { mutableStateOf(false) }
    var exportProgress by remember { mutableFloatStateOf(0f) }
    var exportedFileResult by remember { mutableStateOf<File?>(null) }
    // Set when the Trim panel asks to save just the selection. Null means the whole track.
    var pendingExportPcm by remember { mutableStateOf<ShortArray?>(null) }

    // Undo / Redo PCM History Stacks, each snapshot with the name of the change that made it
    val undoStack = remember { mutableStateListOf<ShortArray>() }
    val redoStack = remember { mutableStateListOf<ShortArray>() }
    val undoLabels = remember { mutableStateListOf<String>() }
    val redoLabels = remember { mutableStateListOf<String>() }

    fun saveUndoSnapshot(label: String = "Edit") {
        rawOriginalPcm?.let { current ->
            try {
                val maxTotalSamples = 40_000_000L
                while (undoStack.size >= 6 || (undoStack.isNotEmpty() && undoStack.sumOf { it.size.toLong() } + current.size.toLong() > maxTotalSamples)) {
                    undoStack.removeAt(0)
                }
                if (current.size.toLong() <= maxTotalSamples) {
                    undoStack.add(current.clone())
                    undoLabels.add(label.ifBlank { "Edit" })
                }
                // A new change makes the forward steps impossible, so they go.
                redoStack.clear()
                redoLabels.clear()
            } catch (_: OutOfMemoryError) {
                undoStack.clear()
                undoLabels.clear()
                redoStack.clear()
                redoLabels.clear()
            }
        }
    }

    fun syncActiveProjectTab() {
        val currentPcm = rawOriginalPcm ?: return
        if (activeProjectIndex in openProjects.indices) {
            val old = openProjects[activeProjectIndex]
            openProjects[activeProjectIndex] = old.copy(
                title = mainTrackTitle,
                baseFileName = openedFileBaseName,
                pcm = currentPcm,
                sampleRate = playerManager.sampleRate.value,
                trimStartMs = trimStartMs,
                trimEndMs = trimEndMs,
                currentPositionMs = playerManager.currentPositionMs.value,
                cuePoints = cuePoints,
                isBlankProject = openedFileBaseName == null && (mainTrackTitle.startsWith("Untitled") || mainTrackTitle.startsWith("Blank")),
                sourceUri = currentTrackSourceUri
            )
        }
        onSyncToProjectHub?.invoke(mainTrackTitle, openedFileBaseName, currentPcm, playerManager.sampleRate.value)
    }

    fun ensurePcmReadyForPlayback(): Boolean {
        val pcm = rawOriginalPcm
        if (pcm == null || pcm.isEmpty()) return false
        val expectedSr = openProjects.getOrNull(activeProjectIndex)?.sampleRate ?: workingSampleRate
        if (!playerManager.hasPcmData()) {
            playerManager.loadPcmData(pcm, expectedSr)
        }
        return playerManager.durationMs.value > 0L
    }

    /**
     * Plays the untouched original in place of the processed audio, and back again.
     *
     * The original is kept from the moment a file is opened in this session. If it is not held,
     * the file it was opened from is read again. Where the two lengths differ the playhead is put
     * at the same moment in time and he is told so, rather than being left with silence.
     */
    fun playChosenSource(original: ShortArray, processed: ShortArray) {
        val sr = (openProjects.getOrNull(activeProjectIndex)?.sampleRate ?: workingSampleRate)
            .coerceAtLeast(8000)
        val positionMs = playerManager.currentPositionMs.value
        val wasPlaying = isPlaying
        val goingToOriginal = !hearingOriginal
        val target = if (goingToOriginal) original else processed
        val targetMs = ((target.size.toDouble() / sr.toDouble()) * 1000.0).toLong()
        playerManager.stop()
        playerManager.loadPcmData(target, sr)
        val place = positionMs.coerceIn(0L, targetMs)
        playerManager.seekTo(place)
        if (wasPlaying && targetMs > 0L) {
            playerManager.play(startFromMs = place, endLimitMs = targetMs, loopSegment = false)
        }
        hearingOriginal = goingToOriginal
        val head = if (goingToOriginal) {
            "Hearing the original, untouched audio, at " +
                AccessibilityHelper.formatTimeSpoken(place) + "."
        } else {
            "Hearing the processed audio, at " +
                AccessibilityHelper.formatTimeSpoken(place) + "."
        }
        val originalMs = ((original.size.toDouble() / sr.toDouble()) * 1000.0).toLong()
        val processedMs = ((processed.size.toDouble() / sr.toDouble()) * 1000.0).toLong()
        val lengthNote = if (original.size != processed.size) {
            " The original is " + AccessibilityHelper.formatTimeSpoken(originalMs) +
                " long and the processed audio is " +
                AccessibilityHelper.formatTimeSpoken(processedMs) +
                ", so the playhead is at the same moment, not the same place in the waveform."
        } else {
            ""
        }
        AccessibilityHelper.announceForAccessibility(context, head + lengthNote)
    }

    fun toggleOriginalPlayback() {
        val processed = rawOriginalPcm
        if (processed == null || processed.isEmpty()) {
            AccessibilityHelper.announceForAccessibility(
                context,
                "There is nothing to compare yet. Open a file or record something first."
            )
            return
        }
        val held = bypassOriginalPcm
        if (held != null && held.isNotEmpty()) {
            playChosenSource(held, processed)
            return
        }
        val uri = currentTrackSourceUri
        if (uri == null) {
            AccessibilityHelper.announceForAccessibility(
                context,
                "The original of this track is not held, and it was not opened from a file, " +
                    "so there is nothing to compare against."
            )
            return
        }
        AccessibilityHelper.announceForAccessibility(context, "Reading the original file to compare")
        scope.launch {
            val decoded = withContext(Dispatchers.IO) {
                try {
                    audioProcessor.decodeUriToPcm(uri)
                } catch (t: Throwable) {
                    if (t is kotlinx.coroutines.CancellationException) throw t
                    ShortArray(0)
                }
            }
            if (decoded.isEmpty()) {
                AccessibilityHelper.announceForAccessibility(
                    context,
                    "The original file could not be read, so there is nothing to compare against."
                )
                return@launch
            }
            bypassOriginalPcm = decoded
            playChosenSource(decoded, rawOriginalPcm ?: processed)
        }
    }

    fun saveOriginalCopy() {
        val uri = currentTrackSourceUri
        val exported = exportedFileResult
        if (uri == null) {
            Toast.makeText(
                context,
                "This track was not opened from a file, so there is no original to save.",
                Toast.LENGTH_LONG
            ).show()
            AccessibilityHelper.announceForAccessibility(
                context,
                "This track was not opened from a file, so there is no original to save."
            )
            return
        }
        scope.launch {
            try {
                val dir = exported?.parentFile ?: StorageExportManager.getAudioExportDirectory(context)
                if (!dir.exists()) dir.mkdirs()
                val base = (exported?.nameWithoutExtension ?: "Track") + " (original)"
                val sourceName = uri.lastPathSegment ?: ""
                val extension = sourceName.substringAfterLast('.', "").lowercase()
                val suffix = if (extension.isNotEmpty() && extension.length <= 5) "." + extension else ".wav"
                var target = File(dir, base + suffix)
                var counter = 2
                while (target.exists()) {
                    target = File(dir, base + " " + counter + suffix)
                    counter++
                }
                val made = target
                withContext(Dispatchers.IO) {
                    val input = context.contentResolver.openInputStream(uri)
                        ?: throw IllegalStateException("The original file could not be opened.")
                    input.use { source ->
                        made.outputStream().use { output ->
                            source.copyTo(output)
                        }
                    }
                }
                AccessibilityHelper.announceForAccessibility(
                    context,
                    "Saved the original as " + made.name
                )
                Toast.makeText(context, "Saved the original as " + made.name, Toast.LENGTH_LONG).show()
            } catch (t: Throwable) {
                val message = "The original could not be saved: " + (t.localizedMessage ?: "unknown error")
                AccessibilityHelper.announceForAccessibility(context, message)
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            }
        }
    }

    fun openExportFlow(targetFormat: String) {
        val pcm = rawOriginalPcm
        if (pcm == null || pcm.isEmpty()) {
            Toast.makeText(context, "Track is empty (0:00). Paste, mix, or record audio before saving.", Toast.LENGTH_SHORT).show()
            AccessibilityHelper.announceForAccessibility(context, "Track is empty. Add or record audio before saving.")
            return
        }
        exportedFileResult = null
        exportTargetFormat = targetFormat
        showExportDialog = true
    }

    fun safePlaySelection(loopSegment: Boolean) {
        if (!ensurePcmReadyForPlayback()) {
            Toast.makeText(context, "Audio canvas is empty. Paste, mix, or record audio first.", Toast.LENGTH_SHORT).show()
            AccessibilityHelper.announceForAccessibility(context, "Audio canvas is empty.")
            return
        }
        val activeDur = playerManager.durationMs.value.coerceAtLeast(durationMs)
        val start = trimStartMs.coerceIn(0L, activeDur)
        val rawEnd = trimEndMs.coerceIn(start, activeDur)
        val end = if (rawEnd > start) rawEnd else activeDur
        playerManager.stop()
        playerManager.seekTo(start)
        playerManager.play(startFromMs = start, endLimitMs = end, loopSegment = loopSegment)
    }

    fun previewAroundCursorOrSelection() {
        if (!ensurePcmReadyForPlayback()) {
            Toast.makeText(context, "Audio canvas is empty. Paste, mix, or record audio first.", Toast.LENGTH_SHORT).show()
            AccessibilityHelper.announceForAccessibility(context, "Audio canvas is empty.")
            return
        }
        val activeDur = playerManager.durationMs.value.coerceAtLeast(durationMs).coerceAtLeast(1L)
        val curPos = playerManager.currentPositionMs.value.coerceIn(0L, activeDur)
        val zoomedSpan = viewWindowSpanMs?.takeIf { it < activeDur && it <= 2500L }
        if (zoomedSpan != null) {
            val sliceDur = zoomedSpan.coerceIn(10L, activeDur)
            val winStart = (curPos - sliceDur / 2L).coerceIn(0L, (activeDur - sliceDur).coerceAtLeast(0L))
            playerManager.playShortFadedPreview(
                startMs = winStart,
                durationMs = sliceDur,
                returnCursorToMs = curPos
            )
            AccessibilityHelper.announceAction(
                view,
                context,
                "Previewing zoomed $sliceDur millisecond window at ${AccessibilityHelper.formatTimePrecise(winStart)}",
                VibrationType.CLICK
            )
            return
        }
        val hasSubSel = trimEndMs > trimStartMs && (trimStartMs > 0L || trimEndMs < activeDur)
        val (previewStart, previewEnd) = if (hasSubSel && curPos in trimStartMs..trimEndMs) {
            trimStartMs to trimEndMs
        } else {
            val s = if (curPos >= activeDur - 350L) (activeDur - 2500L).coerceAtLeast(0L) else curPos
            val e = (s + 3000L).coerceAtMost(activeDur)
            s to e
        }
        val span = (previewEnd - previewStart).coerceAtLeast(0L)
        if (span in 1L..400L) {
            playerManager.playShortFadedPreview(startMs = previewStart, durationMs = span, returnCursorToMs = curPos)
        } else {
            playerManager.stop()
            playerManager.play(startFromMs = previewStart, endLimitMs = previewEnd, loopSegment = false)
        }
        AccessibilityHelper.announceAction(
            view,
            context,
            "Previewing audio from ${AccessibilityHelper.formatTimeSpoken(previewStart)} to ${AccessibilityHelper.formatTimeSpoken(previewEnd)}",
            VibrationType.CLICK
        )
    }

    fun auditionStudioTrimMarkerStep(nextStart: Long, nextEnd: Long, isStart: Boolean, stepMs: Long) {
        if (!ensurePcmReadyForPlayback()) return
        val activeDur = playerManager.durationMs.value.coerceAtLeast(durationMs).coerceAtLeast(1L)
        val span = (nextEnd - nextStart).coerceAtLeast(1L)
        // Two seconds, so he hears where he landed rather than just that something moved.
        // It still cannot run past the selection or past the end of the file.
        val sliceDur = minOf(2000L, span.coerceAtLeast(25L)).coerceAtMost(activeDur)
        val previewStart = if (isStart) {
            nextStart.coerceIn(0L, (activeDur - sliceDur).coerceAtLeast(0L))
        } else {
            (nextEnd - sliceDur).coerceIn(nextStart.coerceAtMost(activeDur), (activeDur - sliceDur).coerceAtLeast(0L))
        }
        val restoreCursor = playerManager.currentPositionMs.value.coerceIn(0L, activeDur)
        playerManager.playShortFadedPreview(startMs = previewStart, durationMs = sliceDur, returnCursorToMs = restoreCursor)
    }

    fun setTrimStartSafe(candidateMs: Long) {
        if (durationMs <= 0L) {
            trimStartMs = 0L
            return
        }
        val minGap = minOf(1L, durationMs)
        val maxBound = (trimEndMs.coerceIn(0L, durationMs) - minGap).coerceAtLeast(0L)
        trimStartMs = candidateMs.coerceIn(0L, maxBound)
        syncActiveProjectTab()
        onSyncTrimToProjectHub?.invoke(trimStartMs, trimEndMs)
    }

    fun setTrimEndSafe(candidateMs: Long) {
        if (durationMs <= 0L) {
            trimEndMs = 0L
            return
        }
        val minGap = minOf(1L, durationMs)
        val minBound = (trimStartMs.coerceIn(0L, durationMs) + minGap).coerceAtMost(durationMs)
        trimEndMs = candidateMs.coerceIn(minBound, durationMs)
        syncActiveProjectTab()
        onSyncTrimToProjectHub?.invoke(trimStartMs, trimEndMs)
    }

    fun switchToProjectTab(targetIdx: Int) {
        if (targetIdx !in openProjects.indices || targetIdx == activeProjectIndex) return
        playerManager.stop()
        syncActiveProjectTab()
        val target = openProjects[targetIdx]
        activeProjectIndex = targetIdx
        bypassOriginalPcm = null
        hearingOriginal = false
        rawOriginalPcm = target.pcm
        mainTrackTitle = target.title
        openedFileBaseName = target.baseFileName
        currentTrackSourceUri = target.sourceUri
        playerManager.loadPcmData(target.pcm, target.sampleRate)
        val totalMs = playerManager.durationMs.value
        val restoredStart = target.trimStartMs.coerceIn(0L, totalMs)
        val restoredEnd = target.trimEndMs.coerceIn(restoredStart, totalMs)
        trimStartMs = if (totalMs > 0L && restoredEnd <= restoredStart) 0L else restoredStart
        trimEndMs = if (totalMs > 0L && restoredEnd <= restoredStart) totalMs else restoredEnd
        cuePoints = target.cuePoints
        undoStack.clear()
        undoLabels.clear()
        redoStack.clear()
        redoLabels.clear()
        viewHistoryStack.clear()
        resetViewToAll(false)
        if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.TICK)
        AccessibilityHelper.announceForAccessibility(
            context,
            "Switched to ${target.title}, duration ${AccessibilityHelper.formatTimeSpoken(totalMs)}"
        )
    }

    fun closeProjectTab(closeIdx: Int) {
        if (openProjects.size <= 1 || closeIdx !in openProjects.indices) return
        playerManager.stop()
        syncActiveProjectTab()
        val removed = openProjects.removeAt(closeIdx)
        val newActiveIdx = when {
            activeProjectIndex == closeIdx -> closeIdx.coerceAtMost(openProjects.lastIndex)
            activeProjectIndex > closeIdx -> activeProjectIndex - 1
            else -> activeProjectIndex
        }
        val target = openProjects[newActiveIdx]
        activeProjectIndex = newActiveIdx
        bypassOriginalPcm = null
        hearingOriginal = false
        rawOriginalPcm = target.pcm
        mainTrackTitle = target.title
        openedFileBaseName = target.baseFileName
        currentTrackSourceUri = target.sourceUri
        playerManager.loadPcmData(target.pcm, target.sampleRate)
        val totalMs = playerManager.durationMs.value
        val restoredStart = target.trimStartMs.coerceIn(0L, totalMs)
        val restoredEnd = target.trimEndMs.coerceIn(restoredStart, totalMs)
        trimStartMs = if (totalMs > 0L && restoredEnd <= restoredStart) 0L else restoredStart
        trimEndMs = if (totalMs > 0L && restoredEnd <= restoredStart) totalMs else restoredEnd
        cuePoints = target.cuePoints
        undoStack.clear()
        undoLabels.clear()
        redoStack.clear()
        redoLabels.clear()
        viewHistoryStack.clear()
        resetViewToAll(false)
        AccessibilityHelper.announceForAccessibility(context, "Closed ${removed.title}. Active track: ${target.title}")
    }

    val runProPcmTransform: (String, Boolean, Boolean, (ShortArray) -> ShortArray) -> Unit = { announcement, resetTrimStart, preserveSelection, transform ->
        val current = rawOriginalPcm
        if (current != null && !isApplyingProFx) {
            isApplyingProFx = true
            val prevPos = playerManager.currentPositionMs.value
            val prevTrimEnd = trimEndMs
            scope.launch {
                try {
                    playerManager.stop()
                    saveUndoSnapshot(announcement.removePrefix("Applied ").ifBlank { "Edit" })
                    val updated = withContext(Dispatchers.Default) { transform(current) }
                    rawOriginalPcm = updated
                    playerManager.loadPcmData(updated, workingSampleRate)
                    val newDurMs = playerManager.durationMs.value
                    trimStartMs = if (resetTrimStart || updated.isEmpty()) 0L else trimStartMs.coerceIn(0L, newDurMs)
                    trimEndMs = when {
                        updated.isEmpty() -> 0L
                        preserveSelection -> prevTrimEnd.coerceIn(trimStartMs, newDurMs)
                        else -> newDurMs
                    }
                    if (preserveSelection && prevPos in 1L..newDurMs) {
                        playerManager.seekTo(prevPos)
                    }
                    syncActiveProjectTab()
                    if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.SUCCESS)
                    AccessibilityHelper.announceForAccessibility(context, announcement)
                    Toast.makeText(context, announcement, Toast.LENGTH_SHORT).show()
                } catch (t: Throwable) {
                    if (t is kotlinx.coroutines.CancellationException) throw t
                    Toast.makeText(
                        context,
                        "Effect error: ${t.localizedMessage ?: "Not enough memory for this track"}",
                        Toast.LENGTH_LONG
                    ).show()
                } finally {
                    isApplyingProFx = false
                }
            }
        }
    }

    fun applyTransform(
        announcement: String,
        resetTrimStart: Boolean = false,
        preserveSelection: Boolean = false,
        transform: (ShortArray) -> ShortArray
    ) {
        runProPcmTransform(announcement, resetTrimStart, preserveSelection, transform)
    }

    fun applyScopedEffect(
        announcement: String,
        transform: (ShortArray) -> ShortArray
    ) {
        val current = rawOriginalPcm ?: return
        val s = trimStartMs
        val e = trimEndMs
        val sr = workingSampleRate
        val isSubRange = StudioAudioProcessor.isSubRangeSelection(current.size, s, e, sr)
        val scopeMsg = if (isSubRange) {
            "$announcement (${AccessibilityHelper.formatTimeVisual(s)}–${AccessibilityHelper.formatTimeVisual(e)})"
        } else {
            announcement
        }
        applyTransform(scopeMsg, resetTrimStart = false, preserveSelection = isSubRange) { pcm ->
            StudioAudioProcessor.applyToSelectionRange(pcm, s, e, sr, fadeMs = 8, transform)
        }
    }

    fun currentSettings(): AudioEditSettings {
        return AudioEditSettings(
            trimStartMs = trimStartMs,
            trimEndMs = trimEndMs,
            masterVolume = masterVolume,
            fadeInMs = fadeInMs,
            fadeOutMs = fadeOutMs,
            speedMultiplier = speedMultiplier,
            eqPreset = selectedEq,
            echoEnabled = echoEnabled,
            echoDelayMs = echoDelayMs,
            echoFeedback = echoFeedback,
            echoMix = echoMix,
            reverbEnabled = reverbEnabled,
            reverbRoomSize = reverbRoomSize,
            reverbDamping = reverbDamping,
            reverbMix = reverbMix,
            noiseReductionEnabled = noiseReductionEnabled,
            noiseReductionIntensity = noiseReductionIntensity,
            noiseThresholdDb = denoiseParams.thresholdDb,
            noiseReductionDb = denoiseParams.reductionDb,
            noiseSmoothing = denoiseParams.smoothing,
            noiseVoiceFocus = denoiseParams.voiceDialogueFocus,
            noiseBypass = denoiseParams.bypass,
            noiseFftSize = denoiseParams.fftSize,
            noiseGateEnabled = noiseGateEnabled,
            noiseGateThreshold = noiseGateThreshold,
            bassBoost = bassBoost,
            trebleBoost = trebleBoost,
            isReversed = isReversed,
            studioFx = studioFxSettings
        )
    }

    fun applyDspAndAudition() {
        val orig = rawOriginalPcm
        if (orig == null || orig.isEmpty()) {
            Toast.makeText(context, "Track is empty. Add or record audio to audition effects.", Toast.LENGTH_SHORT).show()
            return
        }
        if (isApplyingProFx) return
        val snapshotSettings = currentSettings()
        val profile = capturedNoiseProfile
        liveDenoiseArmed = false
        playerManager.setRealtimeDenoiseEnabled(false)
        isApplyingProFx = true
        val s = trimStartMs
        val e = trimEndMs
        val sr = workingSampleRate
        val isSubRange = StudioAudioProcessor.isSubRangeSelection(orig.size, s, e, sr)
        scope.launch {
            try {
                playerManager.stop()
                val processed = withContext(Dispatchers.Default) {
                    StudioAudioProcessor.applyToSelectionRange(orig, s, e, sr, fadeMs = 8) { region ->
                        val nrDone = if (snapshotSettings.noiseReductionEnabled && !snapshotSettings.noiseBypass) {
                            AdaptiveSpectralDenoiser.processOffline(
                                samples = region,
                                sampleRate = sr,
                                channels = 1,
                                params = snapshotSettings.effectiveDenoiseParams(),
                                noiseProfile = profile
                            )
                        } else {
                            region
                        }
                        audioProcessor.processPcm(
                            nrDone,
                            snapshotSettings.copy(noiseReductionEnabled = false),
                            sr
                        )
                    }
                }
                if (processed.isNotEmpty()) {
                    playerManager.loadPcmData(processed, sr)
                    if (isSubRange) {
                        playerManager.play(startFromMs = s, endLimitMs = e)
                    } else {
                        playerManager.play()
                    }
                    if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.SUCCESS)
                    AccessibilityHelper.announceForAccessibility(context, "Applied live effects preview. Playing updated audio.")
                }
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                Toast.makeText(
                    context,
                    "Preview error: ${t.localizedMessage ?: "Audio processing failed"}",
                    Toast.LENGTH_LONG
                ).show()
            } finally {
                isApplyingProFx = false
            }
        }
    }

    fun resetToEmptyProject() {
        playerManager.stop()
        playerManager.seekTo(0L)
        val blank = ShortArray(5 * StudioAudioProcessor.SAMPLE_RATE)
        bypassOriginalPcm = blank.clone()
        hearingOriginal = false
        rawOriginalPcm = blank
        mainTrackTitle = "Untitled Project"
        openedFileBaseName = null
        currentTrackSourceUri = null
        playerManager.loadPcmData(blank, StudioAudioProcessor.SAMPLE_RATE)
        trimStartMs = 0L
        trimEndMs = 5000L
        viewHistoryStack.clear()
        resetViewToAll(false)
        cuePoints = emptyList()
        undoStack.clear()
        undoLabels.clear()
        redoStack.clear()
        redoLabels.clear()
        syncActiveProjectTab()
        AccessibilityHelper.announceForAccessibility(context, "Reset workspace to empty untitled project")
    }

    fun loadImportedAudioUris(uris: List<Uri>, explicitTitle: String? = null, forceNewTab: Boolean? = null) {
        if (uris.isEmpty()) return
        scope.launch {
            importMutex.withLock {
                isImportingAudio = true
                var importedCount = 0
                var lastDecodedName = ""
                var lastDurMs = 0L
                try {
                    playerManager.stop()
                    uris.forEachIndexed { index, uri ->
                        val fallbackTitle = if (uris.size == 1) explicitTitle else null
                        val nameHint = fallbackTitle?.takeIf { it.isNotBlank() }
                            ?: audioProcessor.queryAudioDisplayName(uri)
                            ?: "Imported Audio ${index + 1}"
                        importingMessage = if (uris.size > 1) {
                            "Decoding file ${index + 1} of ${uris.size}: $nameHint..."
                        } else {
                            "Decoding $nameHint..."
                        }

                        // A real percentage from the decoder's position in the file, spoken at 25,
                        // 50 and 75 so it never talks over itself or the result.
                        var spokenImportStep = 0
                        val pcm = audioProcessor.decodeUriToPcm(uri) { fraction ->
                            val percent = (fraction * 100f).toInt().coerceIn(0, 100)
                            importingMessage = if (uris.size > 1) {
                                "Importing file ${index + 1} of ${uris.size}, $percent percent"
                            } else {
                                "Importing, $percent percent of your audio"
                            }
                            val step = percent / 25 * 25
                            if (step > spokenImportStep && step < 100) {
                                spokenImportStep = step
                                AccessibilityHelper.announceAction(
                                    view,
                                    context,
                                    "Importing, $step percent"
                                )
                            }
                        }
                        if (pcm.isNotEmpty()) {
                            val resolvedBase = StudioPreferences.extractBaseFileName(nameHint)
                                .takeIf { it.isNotBlank() }
                            val activeTab = openProjects.getOrNull(activeProjectIndex)
                            val isStarterBlankUntouched = activeTab != null &&
                                activeTab.isBlankProject &&
                                openedFileBaseName == null &&
                                undoStack.isEmpty()
                            val shouldOpenNewTab = (forceNewTab ?: openInNewTab) && !isStarterBlankUntouched

                            val decodedRate = StudioAudioProcessor.SAMPLE_RATE
                            val durMs = ((pcm.size.toDouble() / decodedRate) * 1000.0).toLong()

                            if (shouldOpenNewTab) {
                                syncActiveProjectTab()
                                val newTab = AudioProjectTab(
                                    title = nameHint,
                                    baseFileName = resolvedBase,
                                    pcm = pcm,
                                    sampleRate = decodedRate,
                                    trimStartMs = 0L,
                                    trimEndMs = durMs,
                                    currentPositionMs = 0L,
                                    cuePoints = emptyList(),
                                    isBlankProject = false,
                                    sourceUri = uri
                                )
                                openProjects.add(newTab)
                                activeProjectIndex = openProjects.lastIndex
                                undoStack.clear()
                                undoLabels.clear()
                                redoStack.clear()
                                redoLabels.clear()
                            } else if (!isStarterBlankUntouched) {
                                saveUndoSnapshot("Recording")
                            }

                            bypassOriginalPcm = try {
                                pcm.clone()
                            } catch (_: OutOfMemoryError) {
                                pcm
                            }
                            hearingOriginal = false
                            rawOriginalPcm = pcm
                            mainTrackTitle = nameHint
                            openedFileBaseName = resolvedBase
                            currentTrackSourceUri = uri
                            cuePoints = emptyList()
                            recentOpenedTitles = (listOf(nameHint) + recentOpenedTitles).distinct().take(6)
                            playerManager.loadPcmData(pcm, decodedRate)
                            val loadedDurMs = playerManager.durationMs.value
                            trimStartMs = 0L
                            trimEndMs = loadedDurMs
                            viewHistoryStack.clear()
                            resetViewToAll(false)
                            syncActiveProjectTab()
                            importedCount++
                            lastDecodedName = nameHint
                            lastDurMs = loadedDurMs
                        }
                    }

                    if (importedCount > 0) {
                        showOpenAudioDialog = false
                        if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.SUCCESS)
                        val msg = if (importedCount > 1) {
                            "Opened $importedCount audio files in tabs. Active: $lastDecodedName"
                        } else {
                            "$lastDecodedName imported (${AccessibilityHelper.formatTimeVisual(lastDurMs)}). Ready to play."
                        }
                        AccessibilityHelper.announceForAccessibility(context, msg)
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Could not decode selected audio file(s).", Toast.LENGTH_LONG).show()
                    }
                } catch (e: Throwable) {
                    e.printStackTrace()
                    Toast.makeText(context, "Audio import error: ${e.localizedMessage ?: "File cannot be opened"}", Toast.LENGTH_LONG).show()
                } finally {
                    isImportingAudio = false
                    importingMessage = ""
                }
            }
        }
    }

    fun loadImportedAudioUri(uri: Uri, explicitTitle: String? = null, forceNewTab: Boolean? = null) {
        loadImportedAudioUris(listOf(uri), explicitTitle = explicitTitle, forceNewTab = forceNewTab)
    }

    fun handlePickedMixAudioUri(uri: Uri, explicitTitle: String? = null) {
        scope.launch {
            try {
                val pcm = audioProcessor.decodeUriToPcm(uri)
                if (pcm.isNotEmpty()) {
                    val name = explicitTitle?.takeIf { it.isNotBlank() }
                        ?: audioProcessor.queryAudioDisplayName(uri)
                        ?: "Second Audio File"
                    pickedMixTitle = name
                    pickedMixPcm = pcm
                    if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.SUCCESS)
                    AccessibilityHelper.announceForAccessibility(context, "Loaded $name ready to mix")
                } else {
                    Toast.makeText(context, "Could not decode selected mix file.", Toast.LENGTH_LONG).show()
                }
            } catch (e: Throwable) {
                Toast.makeText(context, "Mix file decode error: ${e.localizedMessage ?: "Cannot read file"}", Toast.LENGTH_LONG).show()
            }
        }
    }

    fun handlePickedVoiceOverUri(uri: Uri, explicitTitle: String? = null) {
        isDecodingVoiceOverFile = true
        scope.launch {
            try {
                val sr = workingSampleRate.coerceAtLeast(8000)
                val pcm = audioProcessor.decodeUriToPcm(uri, sr)
                if (pcm.isNotEmpty()) {
                    val name = explicitTitle?.takeIf { it.isNotBlank() }
                        ?: audioProcessor.queryAudioDisplayName(uri)
                        ?: "Music Track"
                    pickedVoiceOverTitle = name
                    pickedVoiceOverPcm = pcm
                    pickedVoiceOverDurMs = ((pcm.size.toDouble() / sr) * 1000.0).toLong()
                    if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.SUCCESS)
                    AccessibilityHelper.announceForAccessibility(context, "Added $name to Voice Over")
                } else {
                    Toast.makeText(context, "Could not decode selected audio file.", Toast.LENGTH_LONG).show()
                }
            } catch (e: Throwable) {
                Toast.makeText(context, "Voice Over audio error: ${e.localizedMessage ?: "Cannot read file"}", Toast.LENGTH_LONG).show()
            } finally {
                isDecodingVoiceOverFile = false
            }
        }
    }

    val osDocumentAudioLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Throwable) {}
            loadImportedAudioUri(uri)
        }
    }

    val multiAudioPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            uris.forEach { uri ->
                try {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (_: Throwable) {}
            }
            loadImportedAudioUris(uris)
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            recorderManager.bufferSizeOption = micBufferSize
            recorderManager.autoGainEnabled = micAutoGain
            recorderManager.micGainVolume = micVolume
            recorderManager.startRecording(
                onSuccess = {
                    if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.HEAVY_CLICK)
                    AccessibilityHelper.announceForAccessibility(context, "Voice recording started.")
                },
                onError = { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
            )
        } else {
            Toast.makeText(context, "Microphone permission required", Toast.LENGTH_SHORT).show()
        }
    }

    fun startMicRecording(selectionMode: Boolean) {
        recordSelectionMode = selectionMode
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            recorderManager.bufferSizeOption = micBufferSize
            recorderManager.autoGainEnabled = micAutoGain
            recorderManager.micGainVolume = micVolume
            recorderManager.startRecording(
                onSuccess = {
                    if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.HEAVY_CLICK)
                    AccessibilityHelper.announceForAccessibility(context, if (selectionMode) "Record Selection punch-in started" else "Record New started")
                },
                onError = { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
            )
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun stopMicRecording() {
        val recordedPcm = recorderManager.stopRecording()
        if (recordedPcm != null && recordedPcm.isNotEmpty()) {
            val cleanedPcm = StudioAudioProcessor.gentleCleanup(recordedPcm)
            val existing = rawOriginalPcm
            if (recordSelectionMode && existing != null && trimEndMs > trimStartMs) {
                saveUndoSnapshot("Recording over a selection")
                val sIdx = ((trimStartMs.toDouble() / 1000.0) * workingSampleRate).toInt().coerceIn(0, existing.size)
                val eIdx = ((trimEndMs.toDouble() / 1000.0) * workingSampleRate).toInt().coerceIn(sIdx, existing.size)
                val merged = ShortArray(sIdx + cleanedPcm.size + (existing.size - eIdx))
                System.arraycopy(existing, 0, merged, 0, sIdx)
                System.arraycopy(cleanedPcm, 0, merged, sIdx, cleanedPcm.size)
                System.arraycopy(existing, eIdx, merged, sIdx + cleanedPcm.size, existing.size - eIdx)
                rawOriginalPcm = merged
                playerManager.loadPcmData(merged, StudioAudioProcessor.SAMPLE_RATE)
                val newDur = playerManager.durationMs.value
                trimStartMs = trimStartMs.coerceIn(0L, newDur)
                trimEndMs = newDur
                syncActiveProjectTab()
                AccessibilityHelper.announceForAccessibility(context, "Recorded selection spliced into track.")
            } else {
                saveUndoSnapshot("Recording")
                rawOriginalPcm = cleanedPcm
                mainTrackTitle = "Recording (${AccessibilityHelper.formatTimeVisual(recordedDurationMs)})"
                openedFileBaseName = null
                playerManager.loadPcmData(cleanedPcm, StudioAudioProcessor.SAMPLE_RATE)
                trimStartMs = 0L
                trimEndMs = playerManager.durationMs.value
                syncActiveProjectTab()
                AccessibilityHelper.announceForAccessibility(context, "Recorded audio cleanly.")
            }
            recordSelectionMode = false
            if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.SUCCESS)
        }
    }

    // Handle Top Dropdown Menu Commands
    LaunchedEffect(pendingCommand) {
        val cmd = pendingCommand ?: return@LaunchedEffect
        val current = rawOriginalPcm
        when (cmd) {
            AudioStudioCommand.NewBlankProject -> showBlankProjectDialog = true
            AudioStudioCommand.OpenAudioModal -> showOpenAudioDialog = true
            AudioStudioCommand.SaveWav -> openExportFlow(defaultExportFormat)
            AudioStudioCommand.SaveAsMp3 -> {
                openExportFlow(if (defaultExportFormat == "WAV") "MP3" else defaultExportFormat)
            }
            AudioStudioCommand.ExportFile -> openExportFlow(defaultExportFormat)
            AudioStudioCommand.OpenProperties -> showPropertiesDialog = true
            AudioStudioCommand.CloseProject -> resetToEmptyProject()

            AudioStudioCommand.Undo -> {
                if (undoStack.isNotEmpty()) {
                    val prev = undoStack.removeAt(undoStack.size - 1)
                    val undoneName = if (undoLabels.isNotEmpty()) undoLabels.removeAt(undoLabels.lastIndex) else "Edit"
                    try {
                        current?.let {
                            redoStack.add(it.clone())
                            redoLabels.add(undoneName)
                        }
                    } catch (_: OutOfMemoryError) {
                        redoStack.clear()
                        redoLabels.clear()
                    }
                    rawOriginalPcm = prev
                    hearingOriginal = false
                    playerManager.loadPcmData(prev, workingSampleRate)
                    val newDurMs = playerManager.durationMs.value
                    trimStartMs = if (prev.isEmpty()) 0L else trimStartMs.coerceIn(0L, newDurMs)
                    trimEndMs = if (prev.isEmpty()) 0L else newDurMs
                    syncActiveProjectTab()
                    val leftBack = undoStack.size
                    val backTail = when (leftBack) {
                        0 -> " Nothing else to undo."
                        1 -> " One more step can be undone."
                        else -> " $leftBack more steps can be undone."
                    }
                    AccessibilityHelper.announceForAccessibility(context, "Undid $undoneName.$backTail")
                }
            }
            AudioStudioCommand.Redo -> {
                if (redoStack.isNotEmpty()) {
                    val next = redoStack.removeAt(redoStack.size - 1)
                    val redoneName = if (redoLabels.isNotEmpty()) redoLabels.removeAt(redoLabels.lastIndex) else "Edit"
                    try {
                        current?.let {
                            undoStack.add(it.clone())
                            undoLabels.add(redoneName)
                        }
                    } catch (_: OutOfMemoryError) {
                        undoStack.clear()
                        undoLabels.clear()
                    }
                    rawOriginalPcm = next
                    hearingOriginal = false
                    playerManager.loadPcmData(next, workingSampleRate)
                    val newDurMs = playerManager.durationMs.value
                    trimStartMs = if (next.isEmpty()) 0L else trimStartMs.coerceIn(0L, newDurMs)
                    trimEndMs = if (next.isEmpty()) 0L else newDurMs
                    syncActiveProjectTab()
                    val leftFwd = redoStack.size
                    val fwdTail = when (leftFwd) {
                        0 -> " Nothing else to redo."
                        1 -> " One more step can be redone."
                        else -> " $leftFwd more steps can be redone."
                    }
                    AccessibilityHelper.announceForAccessibility(context, "Redid $redoneName.$fwdTail")
                }
            }
            AudioStudioCommand.CutSelection -> {
                if (current != null && current.isNotEmpty() && trimEndMs > trimStartMs) {
                    val sMs = trimStartMs
                    val eMs = trimEndMs
                    applyTransform("Cut selection to clipboard") { pcm ->
                        val cutClip = StudioAudioProcessor.cropToSelection(pcm, sMs, eMs, workingSampleRate)
                        if (cutClip.isNotEmpty()) clipboardPcm = cutClip
                        StudioAudioProcessor.deleteSelection(pcm, sMs, eMs, workingSampleRate)
                    }
                } else {
                    Toast.makeText(context, "Select audio range first (or tap Select All).", Toast.LENGTH_SHORT).show()
                }
            }
            AudioStudioCommand.CopySelection -> {
                if (current != null && current.isNotEmpty() && trimEndMs > trimStartMs) {
                    val copied = StudioAudioProcessor.cropToSelection(current, trimStartMs, trimEndMs, workingSampleRate)
                    if (copied.isNotEmpty()) {
                        clipboardPcm = copied
                        val sec = copied.size.toFloat() / workingSampleRate
                        val msg = "Copied %.1f seconds to clipboard".format(sec)
                        AccessibilityHelper.announceForAccessibility(context, msg)
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                } else {
                    Toast.makeText(context, "Select audio range first (or tap Select All).", Toast.LENGTH_SHORT).show()
                }
            }
            AudioStudioCommand.MuteSelection -> {
                if (current != null && current.isNotEmpty() && trimEndMs > trimStartMs) {
                    val start = trimStartMs
                    val end = trimEndMs
                    applyTransform(
                        announcement = "Muted selection (${AccessibilityHelper.formatTimeVisual(start)} to ${AccessibilityHelper.formatTimeVisual(end)})",
                        preserveSelection = true
                    ) { pcm ->
                        StudioAudioProcessor.muteSelection(pcm, start, end, workingSampleRate)
                    }
                } else {
                    Toast.makeText(context, "Select audio range between Start and End markers first.", Toast.LENGTH_SHORT).show()
                }
            }
            AudioStudioCommand.DeleteSelection -> {
                if (current != null && current.isNotEmpty() && trimEndMs > trimStartMs) {
                    val startToDelete = trimStartMs
                    val endToDelete = trimEndMs
                    val deletingEntireTrack = startToDelete <= 50L && endToDelete >= (durationMs - 50L)
                    applyTransform(
                        if (deletingEntireTrack) {
                            "Deleted entire track. Canvas is now empty (0:00) and ready to paste."
                        } else {
                            "Deleted selection from track"
                        }
                    ) { pcm ->
                        if (deletingEntireTrack) {
                            ShortArray(0)
                        } else {
                            StudioAudioProcessor.deleteSelection(pcm, startToDelete, endToDelete, workingSampleRate)
                        }
                    }
                } else {
                    Toast.makeText(context, "Select audio range first (or tap Select All).", Toast.LENGTH_SHORT).show()
                }
            }
            AudioStudioCommand.PasteAtCursor -> {
                val clip = clipboardPcm
                if (current != null && clip != null && clip.isNotEmpty()) {
                    applyTransform("Pasted clipboard audio at cursor") { pcm ->
                        val curPosMs = playerManager.currentPositionMs.value
                        val pos = if (pcm.isEmpty()) 0 else ((curPosMs.toDouble() / 1000.0) * workingSampleRate).toInt().coerceIn(0, pcm.size)
                        ShortArray(pcm.size + clip.size).also { out ->
                            System.arraycopy(pcm, 0, out, 0, pos)
                            System.arraycopy(clip, 0, out, pos, clip.size)
                            System.arraycopy(pcm, pos, out, pos + clip.size, pcm.size - pos)
                        }
                    }
                } else {
                    Toast.makeText(context, "Clipboard is empty. Copy or Cut audio first.", Toast.LENGTH_SHORT).show()
                }
            }
            AudioStudioCommand.PasteAtEnd -> {
                val clip = clipboardPcm
                if (current != null && clip != null && clip.isNotEmpty()) {
                    applyTransform("Pasted clipboard at end") { pcm ->
                        ShortArray(pcm.size + clip.size).also { out ->
                            System.arraycopy(pcm, 0, out, 0, pcm.size)
                            System.arraycopy(clip, 0, out, pcm.size, clip.size)
                        }
                    }
                } else {
                    Toast.makeText(context, "Clipboard is empty. Copy or Cut audio first.", Toast.LENGTH_SHORT).show()
                }
            }
            AudioStudioCommand.MixPaste -> {
                val clip = clipboardPcm
                if (current != null && clip != null && clip.isNotEmpty()) {
                    applyTransform("Mix pasted clipboard at cursor") { pcm ->
                        StudioAudioProcessor.mixAudioTracks(
                            main = pcm,
                            overlay = clip,
                            startMs = playerManager.currentPositionMs.value,
                            mainVolume = 1.0f,
                            overlayVolume = 0.85f,
                            applyPeakLimiter = true,
                            sampleRate = workingSampleRate
                        )
                    }
                } else {
                    Toast.makeText(context, "Clipboard is empty. Copy or Cut audio first.", Toast.LENGTH_SHORT).show()
                }
            }
            AudioStudioCommand.OpenMixAudioDialog -> showMixAudioDialog = true
            AudioStudioCommand.OpenSilenceDialog -> showSilenceDialog = true
            AudioStudioCommand.SelectAll -> {
                trimStartMs = 0L; trimEndMs = durationMs
                syncActiveProjectTab()
                onSyncTrimToProjectHub?.invoke(trimStartMs, trimEndMs)
                AccessibilityHelper.announceForAccessibility(context, "Selected entire track")
            }

            AudioStudioCommand.SetSelStart -> {
                setTrimStartSafe(playerManager.currentPositionMs.value)
                AccessibilityHelper.announceForAccessibility(
                    context,
                    "Trim start set to ${AccessibilityHelper.formatTimePrecise(trimStartMs)}"
                )
            }
            AudioStudioCommand.SetSelEnd -> {
                setTrimEndSafe(playerManager.currentPositionMs.value)
                AccessibilityHelper.announceForAccessibility(
                    context,
                    "Trim end set to ${AccessibilityHelper.formatTimePrecise(trimEndMs)}"
                )
            }
            AudioStudioCommand.CropSelection -> {
                if (current != null && current.isNotEmpty() && trimEndMs > trimStartMs) {
                    val start = trimStartMs
                    val end = trimEndMs
                    applyTransform("Cropped audio to selection", resetTrimStart = true) { pcm ->
                        StudioAudioProcessor.cropToSelection(pcm, start, end, workingSampleRate)
                    }
                } else {
                    Toast.makeText(context, "Select audio range first.", Toast.LENGTH_SHORT).show()
                }
            }
            AudioStudioCommand.OpenCuePointsDialog -> showCuePointsDialog = true

            // Repair / Cleaning
            AudioStudioCommand.RemoveHum60Hz -> applyScopedEffect("Removed 60 Hz mains hum") { StudioAudioProcessor.removeMainsHum(it, false, workingSampleRate) }
            AudioStudioCommand.HighPassFilter -> applyScopedEffect("Applied High-Pass filter (300 Hz)") { StudioAudioProcessor.applyHighPassFilter(it, 300f, workingSampleRate) }
            AudioStudioCommand.LowPassFilter -> applyScopedEffect("Applied Low-Pass filter (3 kHz)") { StudioAudioProcessor.applyLowPassFilter(it, 3000f, workingSampleRate) }
            AudioStudioCommand.BandPassFilter -> applyScopedEffect("Applied Band-Pass voice filter") { StudioAudioProcessor.applyBandPassFilter(it, 1800f, 3000f, workingSampleRate) }
            AudioStudioCommand.RemoveDcOffset -> applyScopedEffect("Removed DC Offset") { StudioAudioProcessor.removeDcOffset(it) }
            AudioStudioCommand.DeClick -> applyScopedEffect("Applied De-Click filter") { pcm ->
                StudioAudioProcessor.applyTruePeakLimiter(StudioAudioProcessor.deClickDeCrackle(pcm), -1.0f)
            }

            // Dynamics
            AudioStudioCommand.ApplyAutoGain -> applyScopedEffect("Applied Auto Gain leveling") { StudioAudioProcessor.applyAutoGain(it, sampleRate = workingSampleRate) }
            AudioStudioCommand.ApplyCompressor -> applyScopedEffect("Applied Dynamics Compressor") { pcm ->
                val compressed = StudioAudioProcessor.applyCompressor(
                    pcm,
                    studioFxSettings.compressorThresholdDb,
                    studioFxSettings.compressorRatio,
                    studioFxSettings.compressorMakeupGainDb,
                    peakLimiter = false
                )
                if (studioFxSettings.peakLimiterEnabled) {
                    StudioAudioProcessor.applyTruePeakLimiter(compressed, studioFxSettings.peakLimiterCeilingDb)
                } else {
                    compressed
                }
            }
            AudioStudioCommand.ApplyExpander -> applyScopedEffect("Applied Dynamic Expander") { StudioAudioProcessor.applyExpander(it, -28f, 2.0f) }
            AudioStudioCommand.NormalizePeak -> applyScopedEffect("Normalized Peak (-0.1 dB)") { StudioAudioProcessor.normalize(it) }
            AudioStudioCommand.NormalizeRms -> applyScopedEffect("Normalized RMS (-16 dBFS)") { StudioAudioProcessor.normalizeRms(it, -16f) }
            AudioStudioCommand.FadeIn -> applyTransform("Applied Fade In to selection", preserveSelection = true) { StudioAudioProcessor.fadeInSelection(it, trimStartMs, trimEndMs, workingSampleRate) }
            AudioStudioCommand.FadeOut -> applyTransform("Applied Fade Out to selection", preserveSelection = true) { StudioAudioProcessor.fadeOutSelection(it, trimStartMs, trimEndMs, workingSampleRate) }
            AudioStudioCommand.OpenGainDialog -> showGainDialog = true

            // Creative DSP
            AudioStudioCommand.ApplyMechanize -> applyScopedEffect("Applied Mechanize robot ring mod") { StudioAudioProcessor.applyMechanize(it, 120f, 0.85f, workingSampleRate) }
            AudioStudioCommand.ReverseTrack -> applyScopedEffect("Reversed audio track") { StudioAudioProcessor.reverseAudio(it) }

            // View (Time Zoom, Selection, Specify, Previous, Preset, Follow Cursor, Go To, Amplitude Zoom)
            AudioStudioCommand.ViewAll,
            AudioStudioCommand.ZoomReset -> {
                resetViewToAll(true)
                AccessibilityHelper.announceForAccessibility(context, "Viewing entire track")
            }
            AudioStudioCommand.ViewSelection -> {
                if (trimEndMs > trimStartMs && durationMs > 0L) {
                    pushViewHistory()
                    val minSpan = minOf(50L, durationMs)
                    val selSpan = (trimEndMs - trimStartMs).coerceIn(minSpan, durationMs)
                    viewWindowStartMs = trimStartMs.coerceIn(0L, (durationMs - selSpan).coerceAtLeast(0L))
                    viewWindowSpanMs = if (selSpan >= durationMs) null else selSpan
                    AccessibilityHelper.announceForAccessibility(context, "Zoomed to selection")
                } else {
                    Toast.makeText(context, "Select an audio range first.", Toast.LENGTH_SHORT).show()
                }
            }
            AudioStudioCommand.OpenSpecifyViewDialog -> {
                showSpecifyViewDialog = true
            }
            AudioStudioCommand.ViewPrevious -> {
                if (viewHistoryStack.isNotEmpty()) {
                    val prev = viewHistoryStack.removeAt(viewHistoryStack.lastIndex)
                    viewWindowStartMs = prev.startMs
                    viewWindowSpanMs = prev.spanMs
                    verticalZoom = prev.verticalZoom
                    AccessibilityHelper.announceForAccessibility(context, "Restored previous view")
                } else {
                    Toast.makeText(context, "No previous view in history.", Toast.LENGTH_SHORT).show()
                }
            }
            AudioStudioCommand.ViewPresetDefault -> {
                val safeDur = durationMs.coerceAtLeast(100L)
                applyTimeSpanWindow(minOf(10_000L, safeDur), playerManager.currentPositionMs.value)
                AccessibilityHelper.announceForAccessibility(context, "Applied default 10 second preset view")
            }
            AudioStudioCommand.ToggleFollowCursor -> {
                val stateLabel = if (followCursor) "Follow Cursor enabled" else "Follow Cursor paused"
                AccessibilityHelper.announceForAccessibility(context, stateLabel)
                Toast.makeText(context, stateLabel, Toast.LENGTH_SHORT).show()
            }
            AudioStudioCommand.ZoomIn -> {
                val safeDur = durationMs.coerceAtLeast(100L)
                val pos = playerManager.currentPositionMs.value
                val resolved = WaveformViewportMath.resolveWindow(safeDur, viewWindowStartMs, viewWindowSpanMs, pos, followCursor)
                val nextSpan = (resolved.spanMs / 2L).coerceAtLeast(10L)
                applyTimeSpanWindow(nextSpan, pos)
                val effectiveZoom = (safeDur.toFloat() / nextSpan.toFloat()).coerceAtLeast(1.0f)
                AccessibilityHelper.announceZoomIn(
                    context,
                    WaveformViewportMath.formatZoomFeedback(effectiveZoom, nextSpan, safeDur, pos)
                )
            }
            AudioStudioCommand.ZoomOut -> {
                val safeDur = durationMs.coerceAtLeast(100L)
                val pos = playerManager.currentPositionMs.value
                val resolved = WaveformViewportMath.resolveWindow(safeDur, viewWindowStartMs, viewWindowSpanMs, pos, followCursor)
                val nextSpan = resolved.spanMs * 2L
                if (nextSpan >= safeDur) {
                    resetViewToAll(true)
                    AccessibilityHelper.announceZoomOut(
                        context,
                        WaveformViewportMath.formatZoomFeedback(1.0f, safeDur, safeDur, pos)
                    )
                } else {
                    applyTimeSpanWindow(nextSpan, pos)
                    val effectiveZoom = (safeDur.toFloat() / nextSpan.toFloat()).coerceAtLeast(1.0f)
                    AccessibilityHelper.announceZoomOut(
                        context,
                        WaveformViewportMath.formatZoomFeedback(effectiveZoom, nextSpan, safeDur, pos)
                    )
                }
            }
            AudioStudioCommand.Zoom10To1 -> {
                val safeDur = durationMs.coerceAtLeast(100L)
                applyTimeSpanWindow((safeDur / 10L).coerceAtLeast(100L), playerManager.currentPositionMs.value)
                AccessibilityHelper.announceForAccessibility(context, "Time zoom 10 to 1")
            }
            AudioStudioCommand.Zoom1To1 -> {
                val safeDur = durationMs.coerceAtLeast(100L)
                applyTimeSpanWindow(minOf(1_000L, safeDur), playerManager.currentPositionMs.value)
                AccessibilityHelper.announceForAccessibility(context, "Time zoom 1 to 1")
            }
            is AudioStudioCommand.ViewTimeSpan -> {
                val safeDur = durationMs.coerceAtLeast(100L)
                if (cmd.spanMs >= safeDur) {
                    resetViewToAll(true)
                } else {
                    applyTimeSpanWindow(cmd.spanMs, playerManager.currentPositionMs.value)
                }
                AccessibilityHelper.announceForAccessibility(
                    context,
                    "View span set to ${WaveformViewportMath.formatWindowLabel(minOf(cmd.spanMs, safeDur), safeDur)}"
                )
            }
            AudioStudioCommand.GoToSelectionStart -> {
                val target = trimStartMs.coerceIn(0L, durationMs)
                playerManager.seekTo(target)
                viewWindowSpanMs?.let { span ->
                    viewWindowStartMs = (target - span / 2L).coerceIn(0L, (durationMs - span).coerceAtLeast(0L))
                }
                AccessibilityHelper.announceForAccessibility(context, "Moved cursor to selection start ${AccessibilityHelper.formatTimeSpoken(target)}")
            }
            AudioStudioCommand.GoToSelectionFinish -> {
                val target = trimEndMs.coerceIn(0L, durationMs)
                playerManager.seekTo(target)
                viewWindowSpanMs?.let { span ->
                    viewWindowStartMs = (target - span / 2L).coerceIn(0L, (durationMs - span).coerceAtLeast(0L))
                }
                AccessibilityHelper.announceForAccessibility(context, "Moved cursor to selection finish ${AccessibilityHelper.formatTimeSpoken(target)}")
            }
            AudioStudioCommand.GoToBeginning -> {
                playerManager.seekTo(0L)
                viewWindowStartMs = 0L
                AccessibilityHelper.announceForAccessibility(context, "Moved cursor to beginning of track")
            }
            AudioStudioCommand.GoToEnd -> {
                playerManager.seekTo(durationMs)
                viewWindowSpanMs?.let { span ->
                    viewWindowStartMs = (durationMs - span).coerceAtLeast(0L)
                }
                AccessibilityHelper.announceForAccessibility(context, "Moved cursor to end of track")
            }
            AudioStudioCommand.VerticalZoomIn -> {
                pushViewHistory()
                verticalZoom = (verticalZoom * 1.5f).coerceAtMost(8.0f)
                AccessibilityHelper.announceForAccessibility(context, "Amplitude vertical zoom ${"%.1f".format(verticalZoom)}x")
            }
            AudioStudioCommand.VerticalZoomOut -> {
                pushViewHistory()
                verticalZoom = (verticalZoom / 1.5f).coerceAtLeast(0.25f)
                AccessibilityHelper.announceForAccessibility(context, "Amplitude vertical zoom ${"%.1f".format(verticalZoom)}x")
            }
            AudioStudioCommand.VerticalZoomAll -> {
                pushViewHistory()
                verticalZoom = 1.0f
                AccessibilityHelper.announceForAccessibility(context, "Amplitude vertical zoom reset to 1.0x")
            }
            AudioStudioCommand.ToggleVisualMode -> {
                val modes = AudioVisualMode.values()
                visualMode = modes[(visualMode.ordinal + 1) % modes.size]
                AccessibilityHelper.announceForAccessibility(context, "Visual display switched to ${visualMode.displayName}")
            }

            // Tools & Modals
            AudioStudioCommand.OpenVoiceOverDialog -> showVoiceOverDialog = true
            AudioStudioCommand.OpenToneGenerator -> showToneDialog = true
            AudioStudioCommand.OpenStatsDialog -> {
                current?.let {
                    currentAudioStats = StudioAudioProcessor.computeStatistics(it)
                    showStatsDialog = true
                }
            }
            is AudioStudioCommand.OpenEffectsTab -> {
                selectedSingleEffect = null
                effectsCategoryIndex = cmd.tabIndex.coerceIn(0, 4)
                showEffectsRackDialog = true
            }
            is AudioStudioCommand.OpenSingleEffect -> {
                selectedSingleEffect = cmd.effectKey
                effectsCategoryIndex = cmd.effectKey.rackTabIndex
                showEffectsRackDialog = true
            }
            AudioStudioCommand.OpenMusicRebalance -> showMusicRebalanceDialog = true
            AudioStudioCommand.OpenFeatureGuide -> activeGuideTopic = FeatureGuideTopic.AUDIO_TRIM_CUT

            // Transport
            AudioStudioCommand.Play1Selection -> safePlaySelection(loopSegment = false)
            AudioStudioCommand.Play2Continuous -> {
                if (!ensurePcmReadyForPlayback()) {
                    Toast.makeText(context, "Audio canvas is empty. Paste, mix, or record audio first.", Toast.LENGTH_SHORT).show()
                } else {
                    playerManager.play(startFromMs = playerManager.currentPositionMs.value, endLimitMs = null)
                }
            }
            AudioStudioCommand.Play3Loop -> safePlaySelection(loopSegment = true)
            AudioStudioCommand.StopPlayback -> {
                playerManager.stop(); playerManager.seekTo(0L)
            }
            AudioStudioCommand.PlayPause -> {
                if (isPlaying) {
                    playerManager.pause()
                } else if (!ensurePcmReadyForPlayback()) {
                    Toast.makeText(context, "Audio canvas is empty. Paste, mix, or record audio first.", Toast.LENGTH_SHORT).show()
                } else {
                    playerManager.play()
                }
            }
            AudioStudioCommand.Rewind -> {
                if (current == null || current.isEmpty() || durationMs <= 0L) {
                    Toast.makeText(context, "Audio canvas is empty.", Toast.LENGTH_SHORT).show()
                } else {
                    playerManager.toggleScrub(ScrubDirection.REWIND)
                }
            }
            AudioStudioCommand.FastForward -> {
                if (current == null || current.isEmpty() || durationMs <= 0L) {
                    Toast.makeText(context, "Audio canvas is empty.", Toast.LENGTH_SHORT).show()
                } else {
                    playerManager.toggleScrub(ScrubDirection.FORWARD)
                }
            }
            AudioStudioCommand.RecordNew -> startMicRecording(selectionMode = false)
            AudioStudioCommand.RecordSelection -> startMicRecording(selectionMode = true)
        }
        onCommandHandled()
    }

    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. MINIMAL DAW STATUS HEADER (Track Title + Playhead + Duration + Sample Rate)
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("audio_track_header_card"),
            colors = CardDefaults.cardColors(
                containerColor = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.surface
            ),
            border = BorderStroke(
                if (isHighContrast) 2.dp else 1.dp,
                if (isHighContrast) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
            ),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Audiotrack,
                            contentDescription = null,
                            tint = if (isHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = mainTrackTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Black,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            color = if (isHighContrast) Color.White else MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        IconButton(
                            onClick = {
                                AccessibilityHelper.announceAction(view, context, "Opening Audio Trim and Cut Feature Guide")
                                activeGuideTopic = FeatureGuideTopic.AUDIO_TRIM_CUT
                            },
                            modifier = Modifier.size(48.dp).testTag("btn_header_audio_guide")
                                .semantics {
                                    role = Role.Button
                                    contentDescription = "Open Audio Trim and Cut Feature Guide"
                                }
                        ) {
                            Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(
                            onClick = {
                                AccessibilityHelper.announceAction(view, context, "Opening audio file picker")
                                showOpenAudioDialog = true
                            },
                            modifier = Modifier.size(48.dp).testTag("btn_header_open_audio")
                                .semantics {
                                    role = Role.Button
                                    contentDescription = "Open or import audio file"
                                }
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(
                            onClick = {
                                AccessibilityHelper.announceAction(view, context, "Opening save and export options")
                                openExportFlow(defaultExportFormat)
                            },
                            modifier = Modifier.size(48.dp).testTag("btn_header_save_audio")
                                .semantics {
                                    role = Role.Button
                                    contentDescription = "Save or export audio"
                                }
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                // Compact Minimal Status Indicators: Playhead | Duration | Sample Rate | Window/Zoom
                AudioStudioHeaderMetricsRow(
                    positionFlow = playerManager.currentPositionMs,
                    durationMs = durationMs,
                    workingSampleRate = workingSampleRate,
                    viewWindowStartMs = viewWindowStartMs,
                    viewWindowSpanMs = viewWindowSpanMs,
                    followCursor = followCursor,
                    isPlaying = isPlaying
                )
            }
        }

        // Open Project Tabs & Quick Blank/Mix Actions
        if (openProjects.isNotEmpty()) {
            OpenProjectsTabBar(
                projects = openProjects,
                activeIndex = activeProjectIndex,
                onSelectProject = { idx -> switchToProjectTab(idx) },
                onCloseProject = { idx -> closeProjectTab(idx) },
                onNewBlankProject = { showBlankProjectDialog = true },
                onOpenMixDialog = { showMixAudioDialog = true },
                showNewBlankTab = showTrimExtraControls
            )
        }

        AnimatedVisibility(visible = isImportingAudio) {
            Card(
                modifier = Modifier.fillMaxWidth().testTag("card_studio_importing_status"),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = importingMessage.ifBlank { "Importing and decoding audio..." },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
        }

        val studioResolvedWindow = WaveformViewportMath.resolveWindow(
            durationMs = durationMs.coerceAtLeast(100L),
            viewStartMs = viewWindowStartMs,
            viewSpanMs = viewWindowSpanMs,
            currentMs = playerManager.currentPositionMs.value,
            followCursor = followCursor
        )
        val zoomAlignedStepMs = WaveformViewportMath.recommendedStepMs(
            windowSpanMs = studioResolvedWindow.spanMs,
            durationMs = durationMs.coerceAtLeast(100L)
        )

        // 2. CENTER WORKSPACE: INTERACTIVE WAVEFORM & ACCESSIBLE TRIM HANDLES
        AccessibleAudioWaveform(
            currentMs = 0L,
            durationMs = durationMs,
            trimStartMs = trimStartMs,
            trimEndMs = trimEndMs,
            samples = rawOriginalPcm,
            visualMode = visualMode,
            windowStartMsOverride = viewWindowStartMs,
            windowSpanMsOverride = viewWindowSpanMs,
            verticalZoom = verticalZoom,
            followCursor = followCursor,
            visualModeEnabled = visualModeEnabled,
            showWaveformDisplay = showWaveformDisplay,
            showZoomControls = showZoomControls,
            onVerticalZoomChange = { verticalZoom = it },
            onZoomInAction = {
                val pos = playerManager.currentPositionMs.value
                val resolved = WaveformViewportMath.resolveWindow(durationMs, viewWindowStartMs, viewWindowSpanMs, pos, followCursor)
                applyTimeSpanWindow((resolved.spanMs / 2L).coerceAtLeast(10L), pos)
            },
            onZoomOutAction = {
                val safeDur = durationMs.coerceAtLeast(100L)
                val pos = playerManager.currentPositionMs.value
                val resolved = WaveformViewportMath.resolveWindow(safeDur, viewWindowStartMs, viewWindowSpanMs, pos, followCursor)
                val nextSpan = resolved.spanMs * 2L
                if (nextSpan >= safeDur) resetViewToAll(true) else applyTimeSpanWindow(nextSpan, pos)
            },
            onZoomFitAction = {
                pushViewHistory()
                viewWindowStartMs = 0L
                viewWindowSpanMs = null
                verticalZoom = 1.0f
            },
            onToggleVisualMode = {
                val modes = AudioVisualMode.values()
                visualMode = modes[(visualMode.ordinal + 1) % modes.size]
                if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.CLICK)
                AccessibilityHelper.announceForAccessibility(context, "Visual display switched to ${visualMode.displayName}")
            },
            onSeek = { seekPos ->
                playerManager.seekTo(seekPos)
                if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.TICK)
            },
            isPlaying = isPlaying,
            positionFlow = playerManager.currentPositionMs,
            showTrimExtraControls = showTrimExtraControls
        )

        val resolvedTrimDurationMs = maxOf(
            durationMs,
            rawOriginalPcm?.takeIf { it.isNotEmpty() }?.let {
                ((it.size.toDouble() / workingSampleRate.coerceAtLeast(8000).toDouble()) * 1000.0)
                    .toLong()
                    .coerceAtLeast(1L)
            } ?: 0L
        )
        AccessibleTrimSection(
            currentMs = 0L,
            durationMs = resolvedTrimDurationMs,
            trimStartMs = trimStartMs,
            trimEndMs = trimEndMs,
            currentPositionMsProvider = { playerManager.currentPositionMs.value },
            stepMs = zoomAlignedStepMs,
            onPreviewCursor = { previewAroundCursorOrSelection() },
            onSeekCursor = { playerManager.seekTo(it) },
            isPlaying = isPlaying,
            onTogglePlayPause = { if (isPlaying) playerManager.pause() else playerManager.play(startFromMs = playerManager.currentPositionMs.value) },
            onPlayFromCursor = { playerManager.play(startFromMs = playerManager.currentPositionMs.value) },
            onApplyTrim = {
                val trimS = trimStartMs
                val trimE = trimEndMs
                if (trimE > trimS) {
                    applyTransform("Cropped audio to selection", resetTrimStart = true) { src ->
                        StudioAudioProcessor.cropToSelection(src, trimS, trimE, workingSampleRate)
                    }
                }
            },
            onSetTrimStart = { pos ->
                setTrimStartSafe(pos)
                if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.DOUBLE_CLICK)
                AccessibilityHelper.announceForAccessibility(context, "Trim start set to ${AccessibilityHelper.formatTimeSpoken(trimStartMs)}")
            },
            onSetTrimEnd = { pos ->
                setTrimEndSafe(pos)
                if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.DOUBLE_CLICK)
                AccessibilityHelper.announceForAccessibility(context, "Trim end set to ${AccessibilityHelper.formatTimeSpoken(trimEndMs)}")
            },
            onFineTuneStart = { delta ->
                setTrimStartSafe(trimStartMs + delta)
                if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.TICK)
            },
            onFineTuneEnd = { delta ->
                setTrimEndSafe(trimEndMs + delta)
                if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.TICK)
            },
            onMarkerCommittedPreview = { s, e, isStart, step ->
                auditionStudioTrimMarkerStep(s, e, isStart, step)
            },
            onPreviewTrim = {
                safePlaySelection(loopSegment = false)
                if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.CLICK)
            },
            onSaveSelectionAsFile = {
                val source = rawOriginalPcm
                val start = trimStartMs.coerceIn(0L, durationMs.coerceAtLeast(0L))
                val end = trimEndMs.coerceIn(start, durationMs.coerceAtLeast(0L))
                if (source == null || source.isEmpty() || end <= start) {
                    AccessibilityHelper.announceForAccessibility(
                        context,
                        "Nothing to save. Set Start and Finish around the part you want."
                    )
                } else {
                    pendingExportPcm = StudioAudioProcessor.cropToSelection(source, start, end, workingSampleRate)
                    exportedFileResult = null
                    exportTargetFormat = defaultExportFormat
                    showExportDialog = true
                }
            },
            showTrimExtraControls = showTrimExtraControls
        )

        val activeAudioEffects = buildList {
            if (selectedEq != EqPreset.NORMAL) {
                add(ActiveEffectChipData("eq", "EQ: ${selectedEq.name}"))
            }
            if (noiseReductionEnabled) {
                add(ActiveEffectChipData("denoise", "De-Noise", "${denoiseParams.reductionDb.toInt()} dB"))
            }
            if (noiseGateEnabled) {
                add(ActiveEffectChipData("noisegate", "Noise Gate"))
            }
            if (echoEnabled || echoMix > 0.05f) {
                add(ActiveEffectChipData("echo", "Echo", "${echoDelayMs}ms"))
            }
            if (reverbEnabled || reverbMix > 0.05f) {
                add(ActiveEffectChipData("reverb", "Reverb", "${(reverbMix * 100).toInt()}%"))
            }
            if (bassBoost > 0.05f) {
                add(ActiveEffectChipData("bass", "Bass Boost"))
            }
            if (trebleBoost > 0.05f) {
                add(ActiveEffectChipData("treble", "Treble Boost"))
            }
            if (isReversed) {
                add(ActiveEffectChipData("reverse", "Reversed"))
            }
            if (studioFxSettings.compressorEnabled) {
                add(ActiveEffectChipData("compressor", "Compressor"))
            }
            if (studioFxSettings.peakLimiterEnabled) {
                add(ActiveEffectChipData("peak_limiter", "Peak Limiter"))
            }
            if (studioFxSettings.flangerEnabled) {
                add(ActiveEffectChipData("flanger", "Flanger"))
            }
            if (studioFxSettings.chorusEnabled) {
                add(ActiveEffectChipData("chorus", "Chorus"))
            }
            if (studioFxSettings.distortionEnabled) {
                add(ActiveEffectChipData("distortion", "Overdrive"))
            }
            if (studioFxSettings.eq7BandEnabled) {
                add(ActiveEffectChipData("eq7band", "7-Band EQ"))
            }
            if (studioFxSettings.pitchShiftSemitones != 0 || studioFxSettings.invertPhase) {
                add(ActiveEffectChipData("pitch_polarity", "Pitch/Polarity"))
            }
        }

        ActiveEffectsLongPressBar(
            effects = activeAudioEffects,
            onRemoveEffect = { chip ->
                when (chip.id) {
                    "eq" -> selectedEq = EqPreset.NORMAL
                    "denoise" -> {
                        noiseReductionEnabled = false
                        liveDenoiseArmed = false
                        playerManager.setRealtimeDenoiseEnabled(false)
                    }
                    "noisegate" -> noiseGateEnabled = false
                    "echo" -> {
                        echoEnabled = false
                        echoMix = 0f
                    }
                    "reverb" -> {
                        reverbEnabled = false
                        reverbMix = 0f
                    }
                    "bass" -> bassBoost = 0f
                    "treble" -> trebleBoost = 0f
                    "reverse" -> isReversed = false
                    "compressor" -> studioFxSettings = studioFxSettings.copy(compressorEnabled = false)
                    "peak_limiter" -> studioFxSettings = studioFxSettings.copy(peakLimiterEnabled = false)
                    "flanger" -> studioFxSettings = studioFxSettings.copy(flangerEnabled = false)
                    "chorus" -> studioFxSettings = studioFxSettings.copy(chorusEnabled = false)
                    "distortion" -> studioFxSettings = studioFxSettings.copy(distortionEnabled = false)
                    "eq7band" -> studioFxSettings = studioFxSettings.copy(eq7BandEnabled = false)
                    "pitch_polarity" -> studioFxSettings = studioFxSettings.copy(pitchShiftSemitones = 0, invertPhase = false)
                }
                AccessibilityHelper.announceForAccessibility(context, "Removed ${chip.label}")
            }
        )

        // 3. BOTTOM DOCK: TRANSPORT, SPEED/VOLUME & COMPACT MIC RECORDING PANEL
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("card_bottom_transport_dock"),
            colors = CardDefaults.cardColors(
                containerColor = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.surface
            ),
            border = BorderStroke(
                if (isHighContrast) 2.dp else 1.dp,
                if (isHighContrast) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
            ),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val livePosForSlider by playerManager.currentPositionMs.collectAsState()
                AccessiblePreviewPlaybackSlider(
                    currentPositionMs = livePosForSlider,
                    durationMs = durationMs,
                    onSeekTo = { playerManager.seekTo(it) },
                    isPlaying = isPlaying,
                    onTogglePlayPause = {
                        if (isPlaying) {
                            playerManager.pause()
                        } else if (ensurePcmReadyForPlayback()) {
                            playerManager.play()
                        }
                    },
                    onScrubPreviewPulse = { playerManager.scrubPreviewAt(it) },
                    zoomStepMs = zoomAlignedStepMs,
                    testTag = "slider_audio_studio_preview"
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { toggleOriginalPlayback() },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_main_bypass")
                            .semantics {
                                contentDescription = if (hearingOriginal) {
                                    "Bypass is on, hearing the original audio. Press to hear the processed audio"
                                } else {
                                    "Bypass is off, hearing the processed audio. Press to hear the original audio"
                                }
                            }
                    ) {
                        Text(
                            if (hearingOriginal) "Bypass: Original" else "Bypass",
                            fontWeight = FontWeight.Bold
                        )
                    }
                    OutlinedButton(
                        onClick = { toggleOriginalPlayback() },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_main_before_after")
                            .semantics {
                                contentDescription = if (hearingOriginal) {
                                    "Before and after. Hearing before, the original audio. Press for after, the processed audio"
                                } else {
                                    "Before and after. Hearing after, the processed audio. Press for before, the original audio"
                                }
                            }
                    ) {
                        Text(
                            if (hearingOriginal) "Before" else "After",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                AccessibleTransportControls(
                    isPlaying = isPlaying,
                    currentPositionMs = playerManager.currentPositionMs.value,
                    zoomStepMs = zoomAlignedStepMs,
                    showTrimExtraControls = showTrimExtraControls,
                    onStepSeek = { deltaMs ->
                        if (ensurePcmReadyForPlayback()) {
                            val newPos = (playerManager.currentPositionMs.value + deltaMs).coerceIn(0L, durationMs)
                            playerManager.seekTo(newPos)
                            AccessibilityHelper.announceAction(
                                view,
                                context,
                                "Cursor at ${AccessibilityHelper.formatTimeSpoken(newPos)}",
                                VibrationType.TICK
                            )
                        }
                    },
                    onPreviewCursor = { previewAroundCursorOrSelection() },
                    onPlayPause = {
                        if (isPlaying) {
                            playerManager.pause()
                            if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.CLICK)
                            AccessibilityHelper.announceForAccessibility(context, "Audio paused")
                        } else if (!ensurePcmReadyForPlayback()) {
                            Toast.makeText(context, "Audio canvas is empty. Paste, mix, or record audio first.", Toast.LENGTH_SHORT).show()
                        } else {
                            playerManager.play()
                            if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.CLICK)
                            AccessibilityHelper.announceForAccessibility(context, "Audio playing")
                        }
                    },
                    onStop = {
                        playerManager.stop()
                        playerManager.seekTo(0L)
                        if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.CLICK)
                        AccessibilityHelper.announceForAccessibility(context, "Stopped")
                    },
                    onRewind5s = {
                        if (ensurePcmReadyForPlayback()) {
                            val newPos = (playerManager.currentPositionMs.value - 5000L).coerceAtLeast(0L)
                            playerManager.seekTo(newPos)
                            if (!isPlaying) playerManager.play(startFromMs = newPos)
                        }
                        if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.TICK)
                    },
                    onForward5s = {
                        if (ensurePcmReadyForPlayback()) {
                            val newPos = (playerManager.currentPositionMs.value + 5000L).coerceAtMost(durationMs)
                            playerManager.seekTo(newPos)
                            if (!isPlaying) playerManager.play(startFromMs = newPos)
                        }
                        if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.TICK)
                    },
                    isLooping = isLooping,
                    onToggleLoop = {
                        isLooping = !isLooping
                        if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.CLICK)
                        AccessibilityHelper.announceForAccessibility(context, if (isLooping) "Repeat Loop On" else "Repeat Loop Off")
                    },
                    onNudge = { deltaMs ->
                        if (ensurePcmReadyForPlayback()) {
                            val newPos = (playerManager.currentPositionMs.value + deltaMs).coerceIn(0L, durationMs)
                            playerManager.seekTo(newPos)
                            if (!isPlaying) playerManager.play(startFromMs = newPos)
                        }
                        if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.TICK)
                    },
                    activeScrubDirection = activeScrubDirection,
                    scrubSpeed = scrubSpeed,
                    onChangeScrubSpeed = { newSpeed ->
                        val normalized = StudioPreferences.normalizeScrubSpeed(newSpeed)
                        scrubSpeed = normalized
                        playerManager.setScrubSpeed(normalized)
                        StudioPreferences.saveAudioScrubSpeed(context, normalized)
                        if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.TICK)
                        AccessibilityHelper.announceForAccessibility(
                            context,
                            "Rewind and fast forward speed set to ${StudioPreferences.formatScrubSpeedLabel(normalized)}"
                        )
                    },
                    onToggleScrubRewind = {
                        if (!ensurePcmReadyForPlayback()) {
                            Toast.makeText(context, "Audio canvas is empty.", Toast.LENGTH_SHORT).show()
                        } else {
                            playerManager.toggleScrub(ScrubDirection.REWIND)
                        }
                        if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.CLICK)
                    },
                    onToggleScrubForward = {
                        if (!ensurePcmReadyForPlayback()) {
                            Toast.makeText(context, "Audio canvas is empty.", Toast.LENGTH_SHORT).show()
                        } else {
                            playerManager.toggleScrub(ScrubDirection.FORWARD)
                        }
                        if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.CLICK)
                    },
                    onJumpStart = {
                        playerManager.seekTo(0L)
                        if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.HEAVY_CLICK)
                    },
                    onJumpEnd = {
                        playerManager.seekTo(durationMs)
                        if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.HEAVY_CLICK)
                    },
                    onPlaySelection = { safePlaySelection(loopSegment = false) },
                    onPlayContinuous = {
                        if (!ensurePcmReadyForPlayback()) {
                            Toast.makeText(context, "Audio canvas is empty. Paste, mix, or record audio first.", Toast.LENGTH_SHORT).show()
                        } else {
                            playerManager.play(startFromMs = playerManager.currentPositionMs.value, endLimitMs = null)
                        }
                    },
                    onPlayLoop = { safePlaySelection(loopSegment = true) }
                )

                AudioControlDeckCard(
                    playbackRate = livePlaybackRate,
                    masterVolume = liveVolumeLevel,
                    sampleRateHz = workingSampleRate,
                    visualMode = visualMode,
                    onPlaybackRateChange = { r ->
                        playerManager.setPlaybackRate(r)
                        if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.TICK)
                    },
                    onMasterVolumeChange = { v -> playerManager.setVolumeLevel(v) }
                )

                // Dedicated Compact Microphone Recording & Auto-Gain Panel
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("card_mic_settings"),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isHighContrast) Color(0xFF141414) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    ),
                    border = BorderStroke(1.dp, if (isHighContrast) Color.White else MaterialTheme.colorScheme.outlineVariant),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Microphone Recorder",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Black,
                                modifier = Modifier.weight(1f)
                            )
                            FeatureGuideButton(
                                featureTitle = "Voice Recording Studio",
                                onClick = { activeGuideTopic = FeatureGuideTopic.AUDIO_VOICE_RECORDER },
                                testTag = "btn_feature_guide_studio_recorder"
                            )
                        }
                        if (isRecording) {
                            Button(
                                onClick = {
                                    AccessibilityHelper.announceAction(view, context, "Stopping recording", VibrationType.CLICK)
                                    stopMicRecording()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_stop_record")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = if (recordSelectionMode) "Stop punch-in recording" else "Stop voice recording"
                                    },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                            ) {
                                Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "${if (recordSelectionMode) "Stop Punch-In" else "Stop Recording"} (${AccessibilityHelper.formatTimeVisual(recordedDurationMs)})",
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            LaunchedEffect(isTooLoud) {
                                if (isTooLoud) {
                                    AccessibilityHelper.announceForAccessibility(
                                        context,
                                        "Clipping. The recording is too loud."
                                    )
                                }
                            }
                            val micLevelWord = when {
                                isTooLoud -> "clipping"
                                micAmplitude >= 0.9f -> "loud"
                                micAmplitude >= 0.6f -> "fair"
                                micAmplitude >= 0.25f -> "quiet"
                                else -> "very quiet"
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .semantics(mergeDescendants = true) {
                                        contentDescription = "Microphone level"
                                        stateDescription = micLevelWord
                                    },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = if (isTooLoud) "CLIPPING" else "MIC",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Black,
                                    color = if (isTooLoud) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                )
                                LinearProgressIndicator(
                                    progress = { micAmplitude },
                                    modifier = Modifier.weight(1f).height(8.dp),
                                    color = if (isTooLoud) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.surface
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = {
                                        AccessibilityHelper.announceAction(view, context, "Starting microphone recording")
                                        startMicRecording(selectionMode = false)
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_record_audio")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Record audio with microphone"
                                        },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.errorContainer,
                                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                ) {
                                    Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Record", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }

                                OutlinedButton(
                                    onClick = {
                                        AccessibilityHelper.announceAction(view, context, "Starting punch-in recording over selection")
                                        startMicRecording(selectionMode = true)
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_record_selection")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Record Selection punch-in over trim range"
                                        }
                                ) {
                                    Text("Punch-In", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }

                                IconButton(
                                    onClick = {
                                        showMicAdvancedSettings = !showMicAdvancedSettings
                                        AccessibilityHelper.announceStateChange(
                                            view,
                                            "Microphone settings",
                                            if (showMicAdvancedSettings) "Expanded" else "Collapsed"
                                        )
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("btn_toggle_mic_advanced")
                                        .semantics {
                                            role = Role.Button
                                            stateDescription = if (showMicAdvancedSettings) "Expanded" else "Collapsed"
                                            contentDescription = if (showMicAdvancedSettings) "Hide microphone settings" else "Show microphone buffer and volume settings"
                                        }
                                ) {
                                    Icon(Icons.Default.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .accessibleToggleRow(
                                    view = view,
                                    label = "Auto-Gain and Anti-Crackle",
                                    checked = micAutoGain
                                ) { newVal ->
                                    micAutoGain = newVal
                                    recorderManager.autoGainEnabled = newVal
                                    if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.CLICK)
                                },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Auto-Gain & Anti-Crackle",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Switch(
                                checked = micAutoGain,
                                onCheckedChange = { newVal ->
                                    micAutoGain = newVal
                                    recorderManager.autoGainEnabled = newVal
                                    if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.CLICK)
                                    AccessibilityHelper.announceStateChange(view, "Auto-Gain and Anti-Crackle", newVal)
                                },
                                modifier = Modifier
                                    .testTag("switch_mic_auto_gain")
                                    .semantics {
                                        stateDescription = if (micAutoGain) "On" else "Off"
                                        contentDescription = "Auto-Gain & Anti-Crackle"
                                    }
                            )
                        }

                        Text(
                            text = "Profile: ${resolvedRecConfig.summaryLabel()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("txt_mic_resolved_profile")
                        )

                        AnimatedVisibility(visible = showMicAdvancedSettings) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text("Buffer:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.CenterVertically))
                                    listOf(1024, 2048, 4096).forEach { size ->
                                        val isBufSelected = micBufferSize == size
                                        FilterChip(
                                            selected = isBufSelected,
                                            onClick = {
                                                micBufferSize = size
                                                recorderManager.bufferSizeOption = size
                                                AccessibilityHelper.announceSelection(view, "Mic buffer", "$size samples")
                                            },
                                            label = { Text(if (size == 2048) "$size (Default)" else "$size", fontSize = 11.sp) },
                                            modifier = Modifier
                                                .testTag("chip_buffer_$size")
                                                .accessibleChipSemantics("Mic buffer $size samples", isBufSelected)
                                        )
                                    }
                                }

                                AccessibleEffectSlider(
                                    title = "Mic Gain",
                                    value = micVolume,
                                    onValueChange = {
                                        micVolume = it
                                        recorderManager.micGainVolume = it
                                    },
                                    valueRange = 0.2f..2.0f,
                                    step = 0.1f,
                                    displayValue = "${(micVolume * 100).toInt()}%",
                                    spokenDescription = "Microphone volume ${(micVolume * 100).toInt()} percent",
                                    testTag = "slider_mic_volume"
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))
    }

    // MODALS TRIGGERED FROM TOP DROPDOWN MENUS
    if (showOpenAudioDialog) {
        AudioOpenDialog(
            recentFiles = recentOpenedTitles,
            savedExports = savedExports,
            openInNewTab = openInNewTab,
            onOpenInNewTabChange = { openInNewTab = it },
            isImporting = isImportingAudio,
            importingMessage = importingMessage,
            onImportMultipleFiles = { multiAudioPickerLauncher.launch(arrayOf("audio/*")) },
            onImportFromOs = { osDocumentAudioLauncher.launch(arrayOf("audio/*")) },
            onImportFile = {
                showOpenAudioDialog = false
                accessibleAudioPickerPurpose = "open"
                showAccessibleAudioPicker = true
            },
            onBrowseOsFolder = { osDocumentAudioLauncher.launch(arrayOf("*/*")) },
            onOpenExportedFile = { exported ->
                loadImportedAudioUri(Uri.fromFile(File(exported.filePath)), explicitTitle = exported.title)
            },
            onClearRecent = { recentOpenedTitles = emptyList() },
            onGoHome = {
                showOpenAudioDialog = false
                resetToEmptyProject()
            },
            onHelp = {
                showOpenAudioDialog = false
                onOpenHelpRequested()
            },
            onDismiss = { showOpenAudioDialog = false }
        )
    }

    if (showExportDialog) {
        val sessionTimeStamp = remember(showExportDialog) {
            SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        }
        val resolvedDefaultFileName = openedFileBaseName?.takeIf { it.isNotBlank() } ?: "AudioStudio_$sessionTimeStamp"
        AccessibleExportDialog(
            defaultFileName = resolvedDefaultFileName,
            isVideo = false,
            isExporting = isExporting,
            exportProgress = exportProgress,
            exportedFile = exportedFileResult,
            initialFormat = exportTargetFormat,
            onDismiss = { showExportDialog = false; isExporting = false; pendingExportPcm = null },
            onConfirmExport = { chosenName, format ->
                val mainPcm = pendingExportPcm ?: rawOriginalPcm
                if (mainPcm == null || mainPcm.isEmpty()) {
                    Toast.makeText(context, "Track is empty (0:00). Paste, mix, or record audio first.", Toast.LENGTH_SHORT).show()
                    return@AccessibleExportDialog
                }
                isExporting = true
                exportProgress = 0.05f
                scope.launch {
                    try {
                        val file = audioProcessor.exportSingleAudioFile(
                            mainPcm = mainPcm,
                            bgTrackConfig = null,
                            bgPcm = null,
                            settings = currentSettings(),
                            outputFileName = chosenName,
                            format = format,
                            onProgress = { p -> exportProgress = p },
                            onNotice = { message -> AccessibilityHelper.announceForAccessibility(context, message) }
                        )
                        exportedFileResult = file
                        val folder = try { file.parentFile?.absolutePath ?: "" } catch (_: Throwable) { "" }
                        AccessibilityHelper.announceForAccessibility(
                            context,
                            "Saved ${file.name} in $folder"
                        )
                        openedFileBaseName = StudioPreferences.extractBaseFileName(file.name).takeIf { it.isNotBlank() }
                        mainTrackTitle = file.name
                        syncActiveProjectTab()
                        isExporting = false
                        mediaRepository.refreshExports()
                        if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.SUCCESS)
                        AccessibilityHelper.announceForAccessibility(context, "Export finished! Audio saved as ${file.name}")
                    } catch (t: Throwable) {
                        if (t is kotlinx.coroutines.CancellationException) throw t
                        isExporting = false
                        Toast.makeText(context, "Export error: ${t.localizedMessage ?: "Storage or processing error"}", Toast.LENGTH_LONG).show()
                    }
                }
            },
            onPlayExported = { file ->
                try {
                    playerManager.loadUri(Uri.fromFile(file))
                    playerManager.play()
                    showExportDialog = false
                } catch (t: Throwable) {
                    Toast.makeText(context, "Playback error: ${t.localizedMessage ?: "Cannot play file"}", Toast.LENGTH_LONG).show()
                }
            },
            onShareExported = { file ->
                try {
                    val media = mediaRepository.exportedFiles.value.find { it.filePath == file.absolutePath }
                    if (media != null) {
                        mediaRepository.shareExport(media)
                    } else {
                        val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                        val share = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                            type = "audio/*"
                            putExtra(android.content.Intent.EXTRA_STREAM, uri)
                            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(android.content.Intent.createChooser(share, "Share Exported Audio").apply {
                            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                        })
                    }
                } catch (t: Throwable) {
                    Toast.makeText(context, "Could not share file: ${t.localizedMessage ?: "File location restricted"}", Toast.LENGTH_LONG).show()
                }
            },
            onExportOriginal = { saveOriginalCopy() }
        )
    }

    if (showSilenceDialog) {
        val silenceInsertPosMs = playerManager.currentPositionMs.value
        StudioInsertSilenceDialog(
            currentPositionMs = silenceInsertPosMs,
            onDismiss = { showSilenceDialog = false },
            onConfirmInsert = { seconds ->
                showSilenceDialog = false
                applyTransform("Inserted $seconds seconds of silence") { pcm ->
                    StudioAudioProcessor.insertSilence(pcm, silenceInsertPosMs, seconds)
                }
            }
        )
    }

    if (showToneDialog) {
        StudioToneGeneratorDialog(
            onDismiss = { showToneDialog = false },
            onConfirmGenerate = { type, freq, durationSec ->
                showToneDialog = false
                val tonePcm = StudioAudioProcessor.generateTone(type, freq, durationSec)
                saveUndoSnapshot("Generated tone")
                rawOriginalPcm = tonePcm
                mainTrackTitle = "Generated: $type (${durationSec}s)"
                openedFileBaseName = null
                playerManager.loadPcmData(tonePcm, StudioAudioProcessor.SAMPLE_RATE)
                trimStartMs = 0L
                trimEndMs = playerManager.durationMs.value
                syncActiveProjectTab()
                if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.SUCCESS)
                AccessibilityHelper.announceForAccessibility(context, "Synthesized $type waveform")
            }
        )
    }

    if (showBlankProjectDialog) {
        StudioBlankProjectDialog(
            onDismiss = { showBlankProjectDialog = false },
            onConfirmCreate = { durationSec ->
                showBlankProjectDialog = false
                playerManager.stop()
                syncActiveProjectTab()
                val silenceSamples = ShortArray(durationSec * workingSampleRate)
                val blankNum = openProjects.count { it.isBlankProject } + 1
                val blankTitle = if (durationSec == 0) "Blank Project $blankNum (0s)" else "Blank Project $blankNum (${durationSec}s)"
                val activeTab = openProjects.getOrNull(activeProjectIndex)
                val replaceStarter = openProjects.size == 1 &&
                    activeTab != null &&
                    activeTab.isBlankProject &&
                    openedFileBaseName == null &&
                    undoStack.isEmpty()

                if (!replaceStarter) {
                    openProjects.add(
                        AudioProjectTab(
                            title = blankTitle,
                            baseFileName = null,
                            pcm = silenceSamples,
                            sampleRate = workingSampleRate,
                            trimStartMs = 0L,
                            trimEndMs = durationSec * 1000L,
                            currentPositionMs = 0L,
                            cuePoints = emptyList(),
                            isBlankProject = true
                        )
                    )
                    activeProjectIndex = openProjects.lastIndex
                }

                rawOriginalPcm = silenceSamples
                mainTrackTitle = blankTitle
                openedFileBaseName = null
                playerManager.loadPcmData(silenceSamples, workingSampleRate)
                trimStartMs = 0L
                trimEndMs = durationSec * 1000L
                viewHistoryStack.clear()
                resetViewToAll(false)
                cuePoints = emptyList()
                undoStack.clear()
                undoLabels.clear()
                redoStack.clear()
                redoLabels.clear()
                syncActiveProjectTab()
                if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.SUCCESS)
                AccessibilityHelper.announceForAccessibility(
                    context,
                    if (durationSec == 0) "Opened new empty blank project tab ready to paste" else "Opened new blank $durationSec second project tab"
                )
            }
        )
    }

    if (showMixAudioDialog) {
        syncActiveProjectTab()
        val otherTabs = openProjects.filterIndexed { idx, tab -> idx != activeProjectIndex && tab.pcm.isNotEmpty() }
        val mixLivePlaying by playerManager.isPlaying.collectAsState()
        var mixPreviewActive by remember { mutableStateOf(false) }

        fun restoreTrackAfterMixPreview() {
            playerManager.stop()
            if (mixPreviewActive) {
                rawOriginalPcm?.let { orig -> playerManager.loadPcmData(orig, workingSampleRate) }
                mixPreviewActive = false
            }
        }

        StudioMixAudioDialog(
            currentTrackTitle = mainTrackTitle,
            clipboardPcm = clipboardPcm,
            otherProjects = otherTabs,
            pickedMixTitle = pickedMixTitle,
            pickedMixPcm = pickedMixPcm,
            sampleRate = workingSampleRate,
            currentCursorMs = playerManager.currentPositionMs.value,
            isPreviewPlaying = mixPreviewActive && mixLivePlaying,
            onPreviewMix = { overlayPcm, startMs, mainVol, overlayVol, applyLimiter ->
                val basePcm = rawOriginalPcm
                if (basePcm != null && basePcm.isNotEmpty() && overlayPcm.isNotEmpty()) {
                    val previewFromMs = if (startMs > 0L) (startMs - 500L).coerceAtLeast(0L) else 0L
                    mixPreviewActive = true
                    playerManager.startLiveMixPreview(
                        main = basePcm,
                        overlay = overlayPcm,
                        startMs = startMs,
                        mainVolume = mainVol,
                        overlayVolume = overlayVol,
                        applyPeakLimiter = applyLimiter,
                        sampleRate = workingSampleRate,
                        startFromMs = previewFromMs
                    )
                }
            },
            onLiveVolumeChange = { mainVol, overlayVol, applyLimiter ->
                if (playerManager.isMixPreviewActive()) {
                    playerManager.updateMixPreviewVolumes(mainVol, overlayVol, applyLimiter)
                }
            },
            onStopPreview = {
                restoreTrackAfterMixPreview()
            },
            onPickFileToMix = {
                accessibleAudioPickerPurpose = "mix"
                showAccessibleAudioPicker = true
            },
            onConfirmMix = { overlayPcm, sourceName, startMs, mainVol, overlayVol, applyLimiter ->
                if (mixPreviewActive) {
                    playerManager.stop()
                    mixPreviewActive = false
                }
                showMixAudioDialog = false
                applyTransform("Mixed $sourceName into $mainTrackTitle") { pcm ->
                    StudioAudioProcessor.mixAudioTracks(
                        main = pcm,
                        overlay = overlayPcm,
                        startMs = startMs,
                        mainVolume = mainVol,
                        overlayVolume = overlayVol,
                        applyPeakLimiter = applyLimiter,
                        sampleRate = workingSampleRate
                    )
                }
            },
            onDismiss = {
                restoreTrackAfterMixPreview()
                showMixAudioDialog = false
            }
        )
    }

    if (showGainDialog) {
        StudioGainDialog(
            onDismiss = { showGainDialog = false },
            onConfirmGain = { gainDb ->
                showGainDialog = false
                val hasSelection = trimEndMs > trimStartMs && (trimStartMs > 0L || trimEndMs < durationMs)
                applyTransform(
                    announcement = "Applied %+.1f dB gain".format(gainDb),
                    preserveSelection = hasSelection
                ) { pcm ->
                    if (hasSelection) StudioAudioProcessor.applyGainDb(pcm, gainDb, trimStartMs, trimEndMs, workingSampleRate)
                    else StudioAudioProcessor.applyGainDb(pcm, gainDb, sampleRate = workingSampleRate)
                }
            }
        )
    }

    if (showStatsDialog && currentAudioStats != null) {
        StudioAudioStatsDialog(stats = currentAudioStats!!, onDismiss = { showStatsDialog = false })
    }

    if (showPropertiesDialog) {
        val pcm = rawOriginalPcm
        val fileSizeBytes = if (pcm != null) (pcm.size * 2L) + 44L else 0L
        StudioAudioPropertiesDialog(
            fileName = mainTrackTitle,
            durationMs = durationMs,
            sampleRate = workingSampleRate,
            channels = "Mono (1 Channel)",
            format = "16-bit Signed Linear PCM WAV",
            fileSizeBytes = fileSizeBytes,
            onDismiss = { showPropertiesDialog = false }
        )
    }

    if (showVoiceOverDialog) {
        val voiceOverPosMs = playerManager.currentPositionMs.value
        val voLivePlaying by playerManager.isPlaying.collectAsState()
        var voPreviewActive by remember { mutableStateOf(false) }

        fun restoreTrackAfterVoPreview() {
            playerManager.stop()
            if (voPreviewActive) {
                rawOriginalPcm?.let { orig -> playerManager.loadPcmData(orig, workingSampleRate) }
                voPreviewActive = false
            }
        }

        StudioVoiceOverDialog(
            hasClipboard = clipboardPcm != null && clipboardPcm!!.isNotEmpty(),
            trimStartMs = trimStartMs,
            trimEndMs = trimEndMs,
            currentPositionMs = voiceOverPosMs,
            mainAudioTitle = mainTrackTitle,
            pickedAudioTitle = pickedVoiceOverTitle,
            pickedAudioDurationMs = pickedVoiceOverDurMs,
            isDecodingAudio = isDecodingVoiceOverFile,
            isPreviewPlaying = voPreviewActive && voLivePlaying,
            onPreviewVoiceOver = { cfg ->
                val basePcm = rawOriginalPcm
                val pickedPcm = pickedVoiceOverPcm
                if (basePcm != null && basePcm.isNotEmpty() && pickedPcm != null && pickedPcm.isNotEmpty()) {
                    val sr = workingSampleRate.coerceAtLeast(8000)
                    voPreviewActive = true
                    playerManager.playVoiceoverDuckingPreview(
                        voiceTrack = basePcm,
                        musicPcm = pickedPcm,
                        duckLevel = cfg.duckFactor,
                        voiceGain = cfg.voiceGain,
                        musicBaseVolume = cfg.musicVolume,
                        autoDuckEnabled = cfg.autoDuckEnabled,
                        loopMusic = cfg.loopMusic,
                        sampleRate = sr,
                        startOffsetMs = cfg.syncOffsetMs,
                        startFromMs = 0L,
                        tuning = com.example.audio.DuckPresets.tuningFor(cfg.duckPresetId)
                    )
                }
            },
            onStopPreview = {
                restoreTrackAfterVoPreview()
            },
            onSelectMainAudio = {
                accessibleAudioPickerPurpose = "voiceover_main"
                showAccessibleAudioPicker = true
            },
            onPickAudioFile = {
                accessibleAudioPickerPurpose = "voiceover"
                showAccessibleAudioPicker = true
            },
            onClearPickedAudio = {
                restoreTrackAfterVoPreview()
                pickedVoiceOverTitle = null
                pickedVoiceOverPcm = null
                pickedVoiceOverDurMs = 0L
            },
            onApplyVoiceOver = { cfg ->
                if (voPreviewActive) {
                    playerManager.stop()
                    voPreviewActive = false
                }
                showVoiceOverDialog = false
                val pickedPcm = pickedVoiceOverPcm
                val clip = clipboardPcm
                when {
                    cfg.sourceChoice == VoiceOverSourceChoice.ADD_AUDIO_AS_MUSIC && pickedPcm != null && pickedPcm.isNotEmpty() -> {
                        val modeLabel = if (cfg.autoDuckEnabled) "Auto-Ducking" else "Steady"
                        applyTransform("Applied ${cfg.undoLabel} Voice Over ($modeLabel)") { pcm ->
                            AudioEffectsProEngine.applySmartMusicBedAutoDuck(
                                voiceTrack = pcm,
                                musicPcm = pickedPcm,
                                duckLevel = cfg.duckFactor,
                                voiceGain = cfg.voiceGain,
                                musicBaseVolume = cfg.musicVolume,
                                autoDuckEnabled = cfg.autoDuckEnabled,
                                loopMusic = cfg.loopMusic,
                                sampleRate = workingSampleRate,
                                startOffsetMs = cfg.syncOffsetMs,
                                tuning = com.example.audio.DuckPresets.tuningFor(cfg.duckPresetId)
                            )
                        }
                    }
                    cfg.sourceChoice == VoiceOverSourceChoice.ADD_AUDIO_AS_CLIP && pickedPcm != null && pickedPcm.isNotEmpty() -> {
                        applyTransform("Applied ${cfg.undoLabel} Voice Over") { pcm ->
                            AudioEffectsProEngine.applyVoiceOverDuck(
                                mainTrack = pcm,
                                voiceClip = pickedPcm,
                                insertAtMs = voiceOverPosMs + cfg.syncOffsetMs,
                                musicDuckFactor = if (cfg.autoDuckEnabled) cfg.duckFactor else 1.0f,
                                voiceGain = cfg.voiceGain,
                                sampleRate = workingSampleRate,
                                tuning = com.example.audio.DuckPresets.tuningFor(cfg.duckPresetId)
                            )
                        }
                    }
                    cfg.sourceChoice == VoiceOverSourceChoice.CLIPBOARD_CLIP && clip != null && clip.isNotEmpty() -> {
                        applyTransform("Applied ${cfg.undoLabel} Voice Over (Clipboard)") { pcm ->
                            AudioEffectsProEngine.applyVoiceOverDuck(
                                mainTrack = pcm,
                                voiceClip = clip,
                                insertAtMs = voiceOverPosMs + cfg.syncOffsetMs,
                                musicDuckFactor = if (cfg.autoDuckEnabled) cfg.duckFactor else 1.0f,
                                voiceGain = cfg.voiceGain,
                                sampleRate = workingSampleRate,
                                tuning = com.example.audio.DuckPresets.tuningFor(cfg.duckPresetId)
                            )
                        }
                    }
                    else -> {
                        applyTransform("Applied Auto-Ducking dip over selection") { pcm ->
                            AudioEffectsProEngine.applyShapeVolume(
                                pcm,
                                trimStartMs,
                                trimEndMs,
                                AudioEffectsProEngine.VolumeShapeType.DUCK_VALLEY,
                                depth = (1f - cfg.duckFactor).coerceIn(0.1f, 0.95f),
                                sampleRate = workingSampleRate
                            )
                        }
                    }
                }
            },
            onDismiss = {
                restoreTrackAfterVoPreview()
                showVoiceOverDialog = false
            }
        )
    }

    if (showAccessibleAudioPicker) {
        AccessibleAudioPickerDialog(
            exportedAudios = savedExports,
            onSelectAudio = { uri, title ->
                showAccessibleAudioPicker = false
                when (accessibleAudioPickerPurpose) {
                    "mix" -> handlePickedMixAudioUri(uri, title)
                    "voiceover" -> handlePickedVoiceOverUri(uri, title)
                    "voiceover_main" -> loadImportedAudioUri(uri, explicitTitle = title, forceNewTab = false)
                    else -> loadImportedAudioUri(uri, explicitTitle = title)
                }
            },
            onDismiss = { showAccessibleAudioPicker = false }
        )
    }

    if (showCuePointsDialog) {
        val cueDialogPosMs by playerManager.currentPositionMs.collectAsState()
        StudioCuePointsDialog(
            cuePoints = cuePoints,
            currentMs = cueDialogPosMs,
            onDropCue = {
                val posMs = playerManager.currentPositionMs.value
                val cueNum = cuePoints.size + 1
                val newCue = CuePoint(positionMs = posMs, name = "Cue $cueNum (${AccessibilityHelper.formatTimeMMSS(posMs)})")
                cuePoints = (cuePoints + newCue).sortedBy { it.positionMs }
                if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.SUCCESS)
                AccessibilityHelper.announceForAccessibility(context, "Dropped cue point $cueNum")
            },
            onJumpPrevCue = {
                val posMs = playerManager.currentPositionMs.value
                cuePoints.filter { it.positionMs < posMs - 150L }.maxByOrNull { it.positionMs }?.let { prev ->
                    playerManager.seekTo(prev.positionMs)
                }
            },
            onJumpNextCue = {
                val posMs = playerManager.currentPositionMs.value
                cuePoints.filter { it.positionMs > posMs + 150L }.minByOrNull { it.positionMs }?.let { next ->
                    playerManager.seekTo(next.positionMs)
                }
            },
            onSeekToCue = { cue -> playerManager.seekTo(cue.positionMs) },
            onDeleteCue = { cue -> cuePoints = cuePoints.filter { it.id != cue.id } },
            onDismiss = { showCuePointsDialog = false },
            isPlaying = isPlaying,
            onTogglePlayPause = {
                if (isPlaying) {
                    playerManager.pause()
                    AccessibilityHelper.announceAction(
                        view,
                        context,
                        "Paused audio at ${AccessibilityHelper.formatTimeSpoken(cueDialogPosMs)}"
                    )
                } else if (ensurePcmReadyForPlayback()) {
                    val startMs = if (durationMs > 0L && cueDialogPosMs >= durationMs - 20L) {
                        0L
                    } else {
                        cueDialogPosMs.coerceIn(0L, durationMs.coerceAtLeast(1L))
                    }
                    playerManager.play(
                        startFromMs = startMs,
                        endLimitMs = durationMs.takeIf { it > 0L },
                        loopSegment = false
                    )
                    AccessibilityHelper.announceAction(
                        view,
                        context,
                        "Playing audio from ${AccessibilityHelper.formatTimeSpoken(startMs)}"
                    )
                }
            }
        )
    }

    if (showEffectsRackDialog) {
        StudioEffectsRackDialog(
            selectedTabIndex = effectsCategoryIndex,
            onSelectTabIndex = { effectsCategoryIndex = it },
            echoEnabled = echoEnabled,
            onEchoEnabledChange = { echoEnabled = it },
            echoDelayMs = echoDelayMs,
            onEchoDelayChange = { echoDelayMs = it },
            echoFeedback = echoFeedback,
            onEchoFeedbackChange = { echoFeedback = it },
            echoMix = echoMix,
            onEchoMixChange = { echoMix = it },
            reverbEnabled = reverbEnabled,
            onReverbEnabledChange = { reverbEnabled = it },
            reverbRoomSize = reverbRoomSize,
            onReverbRoomSizeChange = { reverbRoomSize = it },
            reverbDamping = reverbDamping,
            onReverbDampingChange = { reverbDamping = it },
            reverbMix = reverbMix,
            onReverbMixChange = { reverbMix = it },
            noiseReductionEnabled = noiseReductionEnabled,
            onNoiseReductionEnabledChange = { enabled ->
                noiseReductionEnabled = enabled
                liveDenoiseArmed = enabled
                playerManager.setRealtimeDenoiseEnabled(enabled)
            },
            noiseReductionIntensity = noiseReductionIntensity,
            onNoiseReductionIntensityChange = { noiseReductionIntensity = it },
            denoiseParams = denoiseParams,
            onDenoiseParamsChange = { next ->
                denoiseParams = next
                noiseReductionIntensity = (next.reductionDb / 30f).coerceIn(0f, 1f)
                liveDenoiseArmed = true
                playerManager.setRealtimeDenoiseParams(next)
                playerManager.setRealtimeDenoiseEnabled(true)
            },
            learnedNoiseProfile = capturedNoiseProfile,
            isPlayingLivePreview = isPlaying && noiseReductionEnabled && liveDenoiseArmed,
            onToggleLivePreview = {
                if (isPlaying) {
                    playerManager.pause()
                } else {
                    if (!ensurePcmReadyForPlayback()) {
                        Toast.makeText(context, "Track is empty. Record or open audio first.", Toast.LENGTH_SHORT).show()
                    } else {
                        noiseReductionEnabled = true
                        liveDenoiseArmed = true
                        playerManager.setRealtimeDenoiseParams(denoiseParams)
                        playerManager.setRealtimeNoiseProfile(capturedNoiseProfile)
                        playerManager.setRealtimeDenoiseEnabled(true)
                        playerManager.play(startFromMs = playerManager.currentPositionMs.value, endLimitMs = null)
                    }
                }
            },
            onApplyAdaptiveNoiseReduction = { reqParams ->
                val applied = reqParams.copy(bypass = false).clamped()
                val profile = capturedNoiseProfile
                denoiseParams = applied
                liveDenoiseArmed = false
                playerManager.setRealtimeDenoiseEnabled(false)
                val sr = workingSampleRate
                applyScopedEffect("Applied Studio Adaptive De-Noise") { pcm ->
                    AdaptiveSpectralDenoiser.processOffline(
                        samples = pcm,
                        sampleRate = sr,
                        channels = 1,
                        params = applied,
                        noiseProfile = profile
                    )
                }
            },
            noiseGateEnabled = noiseGateEnabled,
            onNoiseGateEnabledChange = { noiseGateEnabled = it },
            noiseGateThreshold = noiseGateThreshold,
            onNoiseGateThresholdChange = { noiseGateThreshold = it },
            bassBoost = bassBoost,
            onBassBoostChange = { bassBoost = it },
            trebleBoost = trebleBoost,
            onTrebleBoostChange = { trebleBoost = it },
            selectedEq = selectedEq,
            onSelectEq = { selectedEq = it },
            speedMultiplier = speedMultiplier,
            onSpeedMultiplierChange = { speedMultiplier = it },
            isReversed = isReversed,
            onReversedChange = { isReversed = it },
            studioFxSettings = studioFxSettings,
            onStudioFxSettingsChange = { studioFxSettings = it },
            onAudition = { applyDspAndAudition() },
            onApplyDeClick = {
                applyScopedEffect("Applied De-Click filter with peak limiter") { pcm ->
                    StudioAudioProcessor.applyTruePeakLimiter(StudioAudioProcessor.deClickDeCrackle(pcm), -1.0f)
                }
            },
            onCaptureNoisePrint = {
                val pcm = rawOriginalPcm
                if (pcm != null && pcm.isNotEmpty() && trimEndMs - trimStartMs >= 120L) {
                    val snippet = StudioAudioProcessor.cropToSelection(pcm, trimStartMs, trimEndMs, workingSampleRate)
                    val profile = AdaptiveSpectralDenoiser.captureNoiseProfile(snippet, workingSampleRate, denoiseParams.fftSize)
                    if (profile != null) {
                        capturedNoiseProfile = profile
                        noiseReductionEnabled = true
                        liveDenoiseArmed = true
                        playerManager.setRealtimeNoiseProfile(profile)
                        playerManager.setRealtimeDenoiseEnabled(true)
                        val msg = "Noise Profile learned (${"%.1f".format(profile.durationMs / 1000f)}s): ${profile.bandSummary}"
                        AccessibilityHelper.announceForAccessibility(context, msg)
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                } else {
                    Toast.makeText(context, "Select a 0.2s–4s fan or noise-only gap between Start & End markers first.", Toast.LENGTH_SHORT).show()
                }
            },
            onClearNoisePrint = {
                capturedNoiseProfile = null
                liveDenoiseArmed = true
                playerManager.setRealtimeNoiseProfile(null)
                AccessibilityHelper.announceForAccessibility(context, "Switched to Auto Adaptive live noise tracking")
            },
            initialSingleEffect = selectedSingleEffect,
            onDismiss = {
                playerManager.setRealtimeDenoiseEnabled(false)
                selectedSingleEffect = null
                showEffectsRackDialog = false
            }
        )
    }

    if (showSpecifyViewDialog) {
        val currentWin = WaveformViewportMath.resolveWindow(
            durationMs = durationMs,
            viewStartMs = viewWindowStartMs,
            viewSpanMs = viewWindowSpanMs,
            currentMs = playerManager.currentPositionMs.value,
            followCursor = followCursor
        )
        StudioSpecifyViewDialog(
            durationMs = durationMs,
            currentStartMs = currentWin.startMs,
            currentEndMs = currentWin.endMs,
            currentVerticalZoom = verticalZoom,
            onConfirmView = { sMs, eMs, vZoom ->
                showSpecifyViewDialog = false
                pushViewHistory()
                val safeDur = durationMs.coerceAtLeast(100L)
                val newSpan = (eMs - sMs).coerceIn(50L, safeDur)
                viewWindowStartMs = sMs.coerceIn(0L, (safeDur - newSpan).coerceAtLeast(0L))
                viewWindowSpanMs = if (newSpan >= safeDur) null else newSpan
                verticalZoom = vZoom.coerceIn(0.25f, 8.0f)
                AccessibilityHelper.announceForAccessibility(
                    context,
                    "View set from ${AccessibilityHelper.formatTimeSpoken(viewWindowStartMs)} to ${AccessibilityHelper.formatTimeSpoken(viewWindowStartMs + newSpan)}"
                )
            },
            onDismiss = { showSpecifyViewDialog = false }
        )
    }

    if (showMusicRebalanceDialog) {
        var stemFiles by remember { mutableStateOf<Map<String, File>>(emptyMap()) }
        var stemProgress by remember { mutableFloatStateOf(0f) }
        var isStemBusy by remember { mutableStateOf(false) }
        var maskAvailable by remember { mutableStateOf(false) }
        var maskNote by remember { mutableStateOf("") }
        var maskLevel by remember { mutableIntStateOf(0) }
        var isMaskBusy by remember { mutableStateOf(false) }
        var maskThinSaid by remember { mutableStateOf(false) }
        var stemStereoRight by remember { mutableStateOf<ShortArray?>(null) }
        // The mask is a file next to the stems: leaving the Stem Extractor takes it with it.
        DisposableEffect(Unit) {
            onDispose { MdxOnnxSeparator.dropMask() }
        }

        Dialog(
            onDismissRequest = { if (!isStemBusy) showMusicRebalanceDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            BackHandler { if (!isStemBusy) showMusicRebalanceDialog = false }
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .heightIn(max = 660.dp)
                    .testTag("dialog_music_rebalance"),
                shape = RoundedCornerShape(20.dp),
                color = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.background,
                border = if (isHighContrast) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                tonalElevation = 8.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Stem Extractor",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Black,
                            color = if (isHighContrast) Color.White else MaterialTheme.colorScheme.onBackground
                        )
                        IconButton(
                            onClick = {
                                if (!isStemBusy) {
                                    AccessibilityHelper.announceAction(view, context, "Closed Stem Extractor")
                                    showMusicRebalanceDialog = false
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("btn_close_music_rebalance")
                                .semantics {
                                    role = Role.Button
                                    contentDescription = "Close Stem Extractor"
                                }
                        ) {
                            Icon(Icons.Default.Close, contentDescription = null)
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp)
                    ) {
                        MusicRebalancePanel(
                            hasAudioLoaded = rawOriginalPcm != null && rawOriginalPcm!!.isNotEmpty(),
                            isProcessing = isStemBusy || isApplyingProFx || isMaskBusy,
                            progress = stemProgress,
                            maskAvailable = maskAvailable,
                            maskNote = maskNote,
                            maskLevel = maskLevel,
                            isMaskBusy = isMaskBusy,
                            onMaskLess = {
                                val next = MaskSteps.clamp(maskLevel + 1)
                                if (next != maskLevel) {
                                    maskLevel = next
                                    val warn = next >= MaskSteps.THIN_FROM && !maskThinSaid
                                    if (warn) maskThinSaid = true
                                    AccessibilityHelper.announceForAccessibility(
                                        context,
                                        MaskSteps.spoken(next) + if (warn) {
                                            " " + MaskSteps.thinWarning(
                                                MdxOnnxSeparator.lastMaskSession?.vocalFirst ?: true
                                            )
                                        } else {
                                            ""
                                        }
                                    )
                                }
                            },
                            onMaskMore = {
                                val next = MaskSteps.clamp(maskLevel - 1)
                                if (next != maskLevel) {
                                    maskLevel = next
                                    AccessibilityHelper.announceForAccessibility(context, MaskSteps.spoken(next))
                                }
                            },
                            onMaskPreview = {
                                val sessionNow = MdxOnnxSeparator.lastMaskSession
                                val basePcm = rawOriginalPcm
                                if (sessionNow == null || basePcm == null || basePcm.isEmpty()) {
                                    AccessibilityHelper.announceForAccessibility(
                                        context,
                                        MdxOnnxSeparator.lastMaskNote ?: "Run a separation first."
                                    )
                                } else if (!isMaskBusy) {
                                    isMaskBusy = true
                                    scope.launch {
                                        try {
                                            val spec = MdxOnnxSeparator.selectedModel(context)
                                            val chunk = MdxOnnxSeparator.chunkIndexAt(
                                                spec,
                                                workingSampleRate,
                                                basePcm.size,
                                                playerManager.currentPositionMs.value
                                            )
                                            val startedAt = System.currentTimeMillis()
                                            val render = withContext(Dispatchers.Default) {
                                                MdxOnnxSeparator.renderMask(
                                                    spec = spec,
                                                    session = sessionNow,
                                                    samples = basePcm,
                                                    right = stemStereoRight,
                                                    sampleRate = workingSampleRate,
                                                    power = MaskSteps.powerOf(maskLevel),
                                                    chunkRange = chunk..chunk
                                                )
                                            }
                                            val took = (System.currentTimeMillis() - startedAt + 500L) / 1000L
                                            val pcm = render.pcm
                                            if (pcm == null || pcm.isEmpty()) {
                                                AccessibilityHelper.announceForAccessibility(
                                                    context,
                                                    "The preview could not be made. Run the separation again."
                                                )
                                            } else {
                                                playerManager.stop()
                                                playerManager.loadPcmData(pcm, MdxOnnxSeparator.MODEL_SAMPLE_RATE)
                                                // Separation finishes silently. Press Play to hear it.
                                                AccessibilityHelper.announceForAccessibility(
                                                    context,
                                                    MaskSteps.spoken(maskLevel) + " " +
                                                        MaskSteps.movedSentence(render.keptFraction) +
                                                        " Ready to hear five seconds from where you were, in one channel. " +
                                                        "Press Play. That took " + took + " seconds."
                                                )
                                            }
                                        } catch (t: Throwable) {
                                            if (t is CancellationException) throw t
                                            AccessibilityHelper.announceForAccessibility(
                                                context,
                                                "The preview failed: " + (t.localizedMessage ?: "error")
                                            )
                                        } finally {
                                            isMaskBusy = false
                                        }
                                    }
                                }
                            },
                            onMaskUse = {
                                val sessionNow = MdxOnnxSeparator.lastMaskSession
                                val basePcm = rawOriginalPcm
                                val targetsNow = stemFiles.values.toList()
                                if (sessionNow == null || basePcm == null ||
                                    basePcm.isEmpty() || targetsNow.size != 2
                                ) {
                                    AccessibilityHelper.announceForAccessibility(
                                        context,
                                        MdxOnnxSeparator.lastMaskNote ?: "Run a separation first."
                                    )
                                } else if (!isMaskBusy) {
                                    isMaskBusy = true
                                    stemProgress = 0.02f
                                    scope.launch {
                                        try {
                                            playerManager.stop()
                                            val spec = MdxOnnxSeparator.selectedModel(context)
                                            val render = withContext(Dispatchers.Default) {
                                                MdxOnnxSeparator.renderMask(
                                                    spec = spec,
                                                    session = sessionNow,
                                                    samples = basePcm,
                                                    right = stemStereoRight,
                                                    sampleRate = workingSampleRate,
                                                    power = MaskSteps.powerOf(maskLevel),
                                                    targets = targetsNow,
                                                    isCancelled = { !isActive },
                                                    onProgress = { stemProgress = it },
                                                    onEstimate = { secs ->
                                                        AccessibilityHelper.announceForAccessibility(
                                                            context,
                                                            "Working. About " + secs + " seconds."
                                                        )
                                                    }
                                                )
                                            }
                                            val filesNow = render.files
                                            if (filesNow != null) stemFiles = filesNow
                                            AccessibilityHelper.announceForAccessibility(
                                                context,
                                                "Done. " + MaskSteps.movedSentence(render.keptFraction) +
                                                    " Both files are updated and not saved yet."
                                            )
                                        } catch (t: Throwable) {
                                            if (t is CancellationException) throw t
                                            AccessibilityHelper.announceForAccessibility(
                                                context,
                                                "Music in vocals failed: " + (t.localizedMessage ?: "error")
                                            )
                                        } finally {
                                            isMaskBusy = false
                                            stemProgress = 0f
                                        }
                                    }
                                }
                            },
                            separatedStemNames = stemFiles.keys.toList(),
                            onSeparateStems = { mode ->
                                val basePcm = rawOriginalPcm
                                if (basePcm != null && basePcm.isNotEmpty() && !isStemBusy) {
                                    isStemBusy = true
                                    stemProgress = 0.02f
                                    scope.launch {
                                        try {
                                            val stemsDir = File(context.cacheDir, "stems/studio_active")
                                            val base = com.example.audio.MdxOnnxSeparator.cleanBaseName(
                                                openedFileBaseName?.takeIf { it.isNotBlank() } ?: "Track"
                                            )
                                            val srcUri = currentTrackSourceUri
                                            val stereoRight = if (srcUri == null) null else withContext(Dispatchers.IO) {
                                                val st = try {
                                                    audioProcessor.decodeUriToStereoPcm(srcUri, workingSampleRate)
                                                } catch (_: Throwable) {
                                                    null
                                                }
                                                if (st != null && st.first.size == basePcm.size) {
                                                    var bad = 0
                                                    val step = (st.first.size / 512).coerceAtLeast(1)
                                                    var i = 0
                                                    while (i < st.first.size) {
                                                        val mid = ((st.first[i].toInt() + st.second[i].toInt()) / 2).toShort()
                                                        if (mid != basePcm[i]) bad++
                                                        i += step
                                                    }
                                                    if (bad <= 5) st.second else null
                                                } else null
                                            }
                                            // No DSP fallback on this screen: when the small model cannot
                                            // run, say why and stop, rather than writing different stems.
                                            // The small model runs while its switch is on; the large AI model runs
                                            // while it is off. When the one that was asked for is not on the phone,
                                            // say so plainly and stop, rather than quietly running the other one.
                                            val plan = com.example.ui.components.planStemRun(
                                                context,
                                                com.example.audio.MdxOnnxSeparator.isEngineEnabled(context)
                                            )
                                            val blockedReason = plan.blockedReason
                                            if (blockedReason != null) {
                                                AccessibilityHelper.announceAction(view, context, blockedReason)
                                                Toast.makeText(context, blockedReason, Toast.LENGTH_LONG).show()
                                                return@launch
                                            }
                                            val onnxForRun = plan.onnxFile
                                            if (onnxForRun == null) {
                                                val nothingReady = "No model is ready to run. Download one in its card, then tap Separate again."
                                                AccessibilityHelper.announceAction(view, context, nothingReady)
                                                Toast.makeText(context, nothingReady, Toast.LENGTH_LONG).show()
                                                return@launch
                                            }
                                            // Said before the run starts, not after it: which engine this is.
                                            AccessibilityHelper.announceForAccessibility(
                                                context,
                                                "Separating with " + plan.spokenEngine + "."
                                            )
                                            val stems = withContext(Dispatchers.Default) {
                                                stemsDir.listFiles()?.forEach { try { it.delete() } catch (_: Throwable) {} }
                                                try {
                                                    com.example.audio.MdxOnnxSeparator.separateToFiles(
                                                        context = context,
                                                        onnxFile = onnxForRun,
                                                        samples = basePcm,
                                                        right = stereoRight,
                                                        sampleRate = workingSampleRate,
                                                        mode = plan.mode,
                                                        outputDir = stemsDir,
                                                        baseName = base,
                                                        isCancelled = { !isActive }
                                                    ) { stemProgress = it }
                                                } catch (ce: CancellationException) {
                                                    throw ce
                                                } catch (t: Throwable) {
                                                    com.example.audio.showAiErrorDialog(context, t)
                                                    throw IllegalStateException("AI separation failed", t)
                                                }
                                            }
                                            stemStereoRight = stereoRight
                                            maskAvailable = MdxOnnxSeparator.lastMaskSession != null
                                            maskNote = MdxOnnxSeparator.lastMaskNote ?: ""
                                            maskLevel = 0
                                            maskThinSaid = false
                                            stemFiles = stems
                                            // The announced name and the written name are the same string now.
                                            val saveBase = base
                                            val savedNames = stems.keys.map {
                                                "${saveBase}_${it.replace(" ", "_")}_${plan.mode.stemCount}stems.wav"
                                            }
                                            AccessibilityHelper.announceForAccessibility(context, "Separated " + stems.size + " stems with " + com.example.audio.MdxOnnxSeparator.lastEngineSpoken + ": " + savedNames.joinToString(" and ") + ".")
                                            Toast.makeText(context, "Separated " + stems.size + " stems with " + com.example.audio.MdxOnnxSeparator.lastEngineSpoken + ": " + savedNames.joinToString(" and ") + ". Ready to audition or save", Toast.LENGTH_LONG).show()
                                        } catch (t: Throwable) {
                                            if (t is CancellationException) throw t
                                            Toast.makeText(context, "Stem separation failed: ${t.localizedMessage ?: "Error"}", Toast.LENGTH_LONG).show()
                                        } finally {
                                            isStemBusy = false
                                        }
                                    }
                                }
                            },
                            onAuditionStem = { stemName ->
                                val stemFile = stemFiles[stemName]
                                if (stemFile != null && stemFile.exists()) {
                                    playerManager.stop()
                                    playerManager.loadUri(Uri.fromFile(stemFile))
                                    playerManager.play()
                                    AccessibilityHelper.announceForAccessibility(context, "Playing $stemName stem")
                                }
                            },
                            onExportStems = { mode ->
                                if (stemFiles.isNotEmpty() && !isStemBusy) {
                                    isStemBusy = true
                                    stemProgress = 0.05f
                                    scope.launch {
                                        try {
                                            val base = com.example.audio.MdxOnnxSeparator.cleanBaseName(
                                                openedFileBaseName?.takeIf { it.isNotBlank() } ?: "Track"
                                            )
                                            withContext(Dispatchers.IO) {
                                                var idx = 0
                                                stemFiles.forEach { (stemName, stemFile) ->
                                                    idx++
                                                    val safeStem = stemName.replace(" ", "_")
                                                    val targetName = "${base}_${safeStem}_${mode.stemCount}stems.wav"
                                                    StorageExportManager.saveAudioFile(
                                                        context = context,
                                                        sourceFile = stemFile,
                                                        targetFileName = targetName,
                                                        mimeType = "audio/wav"
                                                    )
                                                    stemProgress = idx.toFloat() / stemFiles.size.coerceAtLeast(1)
                                                }
                                            }
                                            mediaRepository.refreshExports()
                                            Toast.makeText(context, "Saved ${stemFiles.size} separated stem files", Toast.LENGTH_LONG).show()
                                            AccessibilityHelper.announceForAccessibility(
                                                context,
                                                "Saved " + stemFiles.size + " stem files in Music, in the Audio Studio folder."
                                            )
                                        } catch (t: Throwable) {
                                            if (t is CancellationException) throw t
                                            Toast.makeText(context, "Stem export error: ${t.localizedMessage ?: "Failed"}", Toast.LENGTH_LONG).show()
                                        } finally {
                                            isStemBusy = false
                                        }
                                    }
                                }
                            },
                            onOpenGuide = { activeGuideTopic = FeatureGuideTopic.AUDIO_MUSIC_REBALANCE }
                        )
                        Spacer(Modifier.height(12.dp))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Button(
                            enabled = !isStemBusy,
                            onClick = {
                                AccessibilityHelper.announceAction(view, context, "Closed Stem Extractor")
                                showMusicRebalanceDialog = false
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_done_music_rebalance")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Done with Stem Extractor"
                                }
                        ) {
                            Text("Done", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    activeGuideTopic?.let { topic ->
        SingleFeatureGuideDialog(
            topic = topic,
            onDismiss = { activeGuideTopic = null }
        )
    }
}

@Composable
private fun StatusMetricCell(label: String, value: String, highlight: Boolean) {
    val isHighContrast = LocalHighContrast.current
    Column(horizontalAlignment = Alignment.Start) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = if (highlight) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Black,
            color = when {
                isHighContrast && highlight -> MaterialTheme.colorScheme.secondary
                isHighContrast -> Color.White
                highlight -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurface
            }
        )
    }
}

@Composable
private fun AudioStudioHeaderMetricsRow(
    positionFlow: StateFlow<Long>,
    durationMs: Long,
    workingSampleRate: Int,
    viewWindowStartMs: Long,
    viewWindowSpanMs: Long?,
    followCursor: Boolean,
    isPlaying: Boolean
) {
    val livePosMs by positionFlow.collectAsState()
    val currentViewport = WaveformViewportMath.resolveWindow(
        durationMs = durationMs,
        viewStartMs = viewWindowStartMs,
        viewSpanMs = viewWindowSpanMs,
        currentMs = livePosMs,
        followCursor = followCursor
    )
    val rowSemantics = if (isPlaying) {
        Modifier.clearAndSetSemantics {
            contentDescription = "Playing audio, total duration ${AccessibilityHelper.formatTimeSpoken(durationMs)}, sample rate $workingSampleRate Hertz"
        }
    } else {
        Modifier.semantics(mergeDescendants = true) {
            contentDescription = "Playhead ${AccessibilityHelper.formatTimeSpoken(livePosMs)} of ${AccessibilityHelper.formatTimeSpoken(durationMs)}, sample rate $workingSampleRate Hertz"
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("time_readout_card")
            .then(rowSemantics),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        StatusMetricCell("PLAYHEAD", AccessibilityHelper.formatTimeVisual(livePosMs), highlight = true)
        StatusMetricCell("DURATION", AccessibilityHelper.formatTimeVisual(durationMs), highlight = false)
        StatusMetricCell("SAMPLE RATE", "${workingSampleRate / 1000.0} kHz", highlight = false)
        StatusMetricCell("ZOOM", WaveformViewportMath.formatWindowLabel(currentViewport.spanMs, durationMs), highlight = false)
    }
}
