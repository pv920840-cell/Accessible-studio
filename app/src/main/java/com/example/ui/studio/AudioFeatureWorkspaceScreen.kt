package com.example.ui.studio

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Transform
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.accessibility.AccessibilityHelper
import com.example.accessibility.VibrationType
import com.example.accessibility.accessibleChipSemantics
import com.example.accessibility.accessibleToggleRow
import com.example.audio.AdaptiveSpectralDenoiser
import com.example.audio.AudioEditSettings
import com.example.audio.AudioEffectsProEngine
import com.example.audio.AudioExportOptions
import com.example.audio.AudioPlayerManager
import com.example.audio.AudioRecorderManager
import com.example.audio.CuePoint
import com.example.ui.components.AccessibleProSuiteSection
import com.example.ui.components.AdaptiveNoiseReductionPanel
import com.example.ui.components.AudioVisualMode
import com.example.ui.components.ChorusEffectCard
import com.example.ui.components.CompressorEffectCard
import com.example.ui.components.DistortionEffectCard
import com.example.ui.components.EchoParams
import com.example.ui.components.EffectPanelPresetsCatalog
import com.example.ui.components.EffectPresetDropdown
import com.example.ui.components.EffectPresetResolver
import com.example.ui.components.Eq7BandEffectCard
import com.example.ui.components.FlangerEffectCard
import com.example.ui.components.MixSyncOffsetControl
import com.example.ui.components.PanelPresetOption
import com.example.ui.components.PeakLimiterEffectCard
import com.example.ui.components.PitchPolarityEffectCard
import com.example.ui.components.ReverbParams
import com.example.audio.EqPreset
import com.example.audio.MusicRebalanceProcessor
import com.example.audio.ScrubDirection
import com.example.audio.SpectralDenoiseParams
import com.example.audio.SpectralNoiseProfile
import com.example.audio.StemSeparationMode
import com.example.audio.StudioAudioProcessor
import com.example.audio.StudioDspChainStep
import com.example.audio.StudioDspConfig
import com.example.audio.StudioDspEffectType
import com.example.audio.StudioFxSettings
import com.example.audio.WavAudioProcessor
import com.example.data.MediaRepository
import com.example.data.StudioPreferences
import com.example.data.StudioSettingsState
import com.example.ui.components.AccessibleAudioPickerDialog
import com.example.ui.components.AccessibleAudioWaveform
import com.example.ui.components.AccessibleEffectSlider
import com.example.ui.components.AccessiblePreviewPlaybackSlider
import com.example.ui.components.AccessibleTimeReadout
import com.example.ui.components.AccessibleTrimSection
import com.example.ui.components.ActiveEffectChipData
import com.example.ui.components.ActiveEffectsLongPressBar
import com.example.ui.components.AudioStudioCommand
import com.example.ui.components.FeatureGuideButton
import com.example.ui.components.FeatureGuideCatalog
import com.example.ui.components.FeatureGuideTopic
import com.example.ui.components.MusicRebalancePanel
import com.example.ui.components.SingleFeatureGuideDialog
import com.example.ui.components.StudioAudioStatsDialog
import com.example.ui.components.StudioCuePointsDialog
import com.example.ui.components.StudioDawTopBar
import com.example.ui.components.StudioGainDialog
import com.example.ui.components.StudioInsertSilenceDialog
import com.example.ui.components.StudioMasteringDspRackCard
import com.example.ui.components.StudioToneGeneratorDialog
import com.example.ui.components.VoiceOverSourceChoice
import com.example.ui.components.WaveformViewportMath
import com.example.ui.screens.AudioStudioScreen
import com.example.storage.StorageExportManager
import com.example.ui.theme.LocalHighContrast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AudioFeatureWorkspaceScreen(
    tool: AudioFeatureTool,
    session: AudioProjectSessionState,
    projectSourceUri: Uri? = null,
    audioProcessor: WavAudioProcessor,
    playerManager: AudioPlayerManager,
    recorderManager: AudioRecorderManager,
    mediaRepository: MediaRepository,
    hapticsEnabled: Boolean,
    isHighContrast: Boolean,
    defaultExportFormat: String,
    followCursor: Boolean,
    onToggleHighContrast: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenHelp: () -> Unit,
    onOpenWhatsNew: () -> Unit,
    onOpenBatchProcessing: () -> Unit,
    onSaveAndReturn: (AudioProjectSessionState) -> Unit,
    onCancelBack: () -> Unit,
    onQueueEditAndReturn: ((AudioProjectSessionState, QueuedAudioEdit) -> Unit)? = null,
    onApplyAllQueuedAndReturn: ((AudioProjectSessionState) -> Unit)? = null,
    visualModeEnabled: Boolean = true,
    showZoomControls: Boolean = true,
    showWaveformDisplay: Boolean = true,
    recordingSettings: StudioSettingsState? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    var workingPcm by remember(session.projectId, tool) { mutableStateOf(session.pcm) }
    var workingTitle by remember(session.projectId, tool) { mutableStateOf(session.title) }
    var workingBaseName by remember(session.projectId, tool) { mutableStateOf(session.baseFileName) }
    var trimStartMs by remember(session.projectId, tool) { mutableLongStateOf(session.trimStartMs) }
    var trimEndMs by remember(session.projectId, tool) { mutableLongStateOf(session.trimEndMs) }
    var editSettings by remember(session.projectId, tool) { mutableStateOf(session.editSettings) }
    var selectedEq by remember(session.projectId, tool) { mutableStateOf(session.selectedEq) }
    var localModified by remember(session.projectId, tool) { mutableStateOf(false) }
    var didInlineApplyThisSession by remember(session.projectId, tool) { mutableStateOf(false) }
    var hasPendingTrimRange by remember(session.projectId, tool) {
        val totalMs = ((session.pcm.size.toDouble() / session.sampleRate.coerceAtLeast(8000)) * 1000.0).toLong()
        mutableStateOf(session.trimStartMs > 0L || (session.trimEndMs in 1L until totalMs))
    }

    var clipboardPcm by remember(session.projectId) { mutableStateOf(session.clipboardPcm) }
    var cuePoints by remember(session.projectId) { mutableStateOf(session.cuePoints) }
    var isLoopSelection by remember(session.projectId, tool) { mutableStateOf(false) }
    var showInsertSilenceDialog by remember { mutableStateOf(false) }
    var showToneGeneratorDialog by remember { mutableStateOf(false) }
    var showCuePointsDialog by remember { mutableStateOf(false) }
    var showGainDialog by remember { mutableStateOf(false) }
    var showStatsDialog by remember { mutableStateOf(false) }
    var showInlineLoadAudioDialog by remember(session.projectId, tool) { mutableStateOf(false) }
    val workspaceInlineExportedFiles by mediaRepository.exportedFiles.collectAsState()
    var currentAudioStats by remember { mutableStateOf<StudioAudioProcessor.AudioStats?>(null) }
    var visualMode by remember(session.projectId) { mutableStateOf(AudioVisualMode.WAVEFORM) }
    var waveformViewStartMs by remember(session.projectId, tool) { mutableLongStateOf(0L) }
    var waveformViewSpanMs by remember(session.projectId, tool) { mutableStateOf<Long?>(null) }
    var waveformVerticalZoom by remember(session.projectId, tool) { mutableFloatStateOf(1.0f) }

    val undoHistory = remember(session.projectId, tool) { mutableStateListOf<ShortArray>() }
    val redoHistory = remember(session.projectId, tool) { mutableStateListOf<ShortArray>() }
    var isApplyingTransform by remember(session.projectId, tool) { mutableStateOf(false) }
    var activeWorkspaceGuideTopic by remember { mutableStateOf<FeatureGuideTopic?>(null) }
    val pendingTransformHolder = remember(session.projectId, tool) {
        object {
            var provider: (() -> Pair<String, (ShortArray, Int) -> ShortArray>?)? = null
        }
    }

    val isPlaying by playerManager.isPlaying.collectAsState()
    val durationMs by playerManager.durationMs.collectAsState()
    val currentPositionMs by playerManager.currentPositionMs.collectAsState()
    val activeScrubDirection by playerManager.scrubDirection.collectAsState()
    val livePlaybackRate by playerManager.playbackRate.collectAsState()
    val scrubSpeed = recordingSettings?.audioScrubSpeed
        ?: StudioPreferences.loadSettings(context).audioScrubSpeed
    val playbackRateSetting = recordingSettings?.audioPlaybackRate
        ?: StudioPreferences.loadSettings(context).audioPlaybackRate
    LaunchedEffect(scrubSpeed) {
        playerManager.setScrubSpeed(scrubSpeed)
    }
    LaunchedEffect(playbackRateSetting) {
        playerManager.setPlaybackRate(playbackRateSetting)
    }
    val sampleRate = session.sampleRate.coerceAtLeast(8000)

    LaunchedEffect(workingPcm) {
        try {
            playerManager.loadPcmData(workingPcm, sampleRate)
            val dur = playerManager.durationMs.value
            if (trimEndMs <= 0L || trimEndMs > dur) trimEndMs = dur
            if (trimStartMs > trimEndMs) trimStartMs = 0L
        } catch (_: Throwable) {}
    }

    fun pushSnapshotTo(targetList: MutableList<ShortArray>, snapshot: ShortArray) {
        try {
            val maxTotalSamples = 40_000_000L
            while (targetList.size >= 6 || (targetList.isNotEmpty() && targetList.sumOf { it.size.toLong() } + snapshot.size.toLong() > maxTotalSamples)) {
                targetList.removeAt(0)
            }
            if (snapshot.size.toLong() <= maxTotalSamples) {
                targetList.add(snapshot.clone())
            }
        } catch (_: OutOfMemoryError) {
            targetList.clear()
        }
    }

    fun pushUndoSnapshotSafely(snapshot: ShortArray) {
        pushSnapshotTo(undoHistory, snapshot)
        redoHistory.clear()
    }

    fun pushUndoAndApply(
        label: String,
        preserveSelection: Boolean = false,
        allowEmptyInput: Boolean = false,
        transform: (ShortArray) -> ShortArray
    ) {
        if (isApplyingTransform) {
            Toast.makeText(context, "Processing in progress, please wait...", Toast.LENGTH_SHORT).show()
            return
        }
        val current = workingPcm
        if (!allowEmptyInput && current.isEmpty()) {
            Toast.makeText(context, "Audio track is empty.", Toast.LENGTH_SHORT).show()
            return
        }
        isApplyingTransform = true
        scope.launch(Dispatchers.Main) {
            try {
                playerManager.stop()
                val updated = withContext(Dispatchers.Default) { transform(current) }
                pushUndoSnapshotSafely(current)
                workingPcm = updated
                localModified = true
                didInlineApplyThisSession = true
                val newDur = ((updated.size.toDouble() / sampleRate) * 1000.0).toLong()
                if (!preserveSelection) {
                    trimStartMs = 0L
                    trimEndMs = newDur
                } else {
                    trimStartMs = trimStartMs.coerceIn(0L, newDur)
                    trimEndMs = trimEndMs.coerceIn(trimStartMs, newDur)
                }
                if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.SUCCESS)
                AccessibilityHelper.announceForAccessibility(context, label)
                Toast.makeText(context, label, Toast.LENGTH_SHORT).show()
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                Toast.makeText(
                    context,
                    "Could not apply effect: ${t.localizedMessage ?: "Audio too long for available memory"}",
                    Toast.LENGTH_LONG
                ).show()
            } finally {
                isApplyingTransform = false
            }
        }
    }

    fun playSelectionRange(loopSegment: Boolean) {
        if (workingPcm.isEmpty()) {
            Toast.makeText(context, "Audio track is empty.", Toast.LENGTH_SHORT).show()
            return
        }
        val safeDur = durationMs.coerceAtLeast(1L)
        val start = trimStartMs.coerceIn(0L, safeDur)
        val rawEnd = trimEndMs.coerceIn(start, safeDur)
        val end = if (rawEnd > start) rawEnd else safeDur
        playerManager.stop()
        playerManager.seekTo(start)
        playerManager.play(startFromMs = start, endLimitMs = end, loopSegment = loopSegment)
    }

    fun previewAroundCursorOrSelection() {
        if (workingPcm.isEmpty()) {
            AccessibilityHelper.announceAction(view, context, "Audio track is empty")
            Toast.makeText(context, "Audio track is empty.", Toast.LENGTH_SHORT).show()
            return
        }
        val safeDur = durationMs.coerceAtLeast(1L)
        val curPos = playerManager.currentPositionMs.value.coerceIn(0L, safeDur)
        val hasSubSel = trimEndMs > trimStartMs && (trimStartMs > 0L || trimEndMs < safeDur)
        val (previewStart, previewEnd) = if (hasSubSel && curPos in trimStartMs..trimEndMs) {
            trimStartMs to trimEndMs
        } else {
            val s = if (curPos >= safeDur - 350L) (safeDur - 2500L).coerceAtLeast(0L) else curPos
            val e = (s + 3000L).coerceAtMost(safeDur)
            s to e
        }
        playerManager.stop()
        playerManager.play(startFromMs = previewStart, endLimitMs = previewEnd, loopSegment = false)
        AccessibilityHelper.announceAction(
            view,
            context,
            "Previewing audio from ${AccessibilityHelper.formatTimeSpoken(previewStart)} to ${AccessibilityHelper.formatTimeSpoken(previewEnd)}",
            VibrationType.CLICK
        )
    }

    fun buildCurrentSessionSnapshot(
        overridePcm: ShortArray = workingPcm,
        overrideTrimStart: Long = trimStartMs,
        overrideTrimEnd: Long = trimEndMs,
        overrideModified: Boolean = localModified
    ): AudioProjectSessionState {
        return session.copy(
            title = workingTitle,
            baseFileName = workingBaseName,
            pcm = overridePcm,
            trimStartMs = overrideTrimStart,
            trimEndMs = overrideTrimEnd,
            editSettings = editSettings.copy(eqPreset = selectedEq),
            selectedEq = selectedEq,
            clipboardPcm = clipboardPcm,
            cuePoints = cuePoints,
            hasUnsavedChanges = session.hasUnsavedChanges || overrideModified
        )
    }

    fun commitAndSave() {
        try {
            playerManager.stop()
        } catch (_: Throwable) {}
        val totalDurMs = ((workingPcm.size.toDouble() / sampleRate) * 1000.0).toLong()
        val shouldMaterializeTrim =
            hasPendingTrimRange &&
                workingPcm.isNotEmpty() &&
                trimEndMs > trimStartMs &&
                (trimStartMs > 0L || trimEndMs < totalDurMs)

        var finalPcm: ShortArray = workingPcm
        var finalTrimStart: Long = trimStartMs
        var finalTrimEnd: Long = trimEndMs
        var finalModified: Boolean = localModified

        if (shouldMaterializeTrim) {
            try {
                val cropped = StudioAudioProcessor.cropToSelection(workingPcm, trimStartMs, trimEndMs, sampleRate)
                if (cropped.isNotEmpty()) {
                    finalPcm = cropped
                    finalTrimStart = 0L
                    finalTrimEnd = ((cropped.size.toDouble() / sampleRate) * 1000.0).toLong()
                    finalModified = true
                }
            } catch (t: Throwable) {
                Toast.makeText(context, "Trim could not be finalized (${t.localizedMessage ?: "Memory limit"}). Saving full track.", Toast.LENGTH_SHORT).show()
            }
        }

        onSaveAndReturn(
            buildCurrentSessionSnapshot(
                overridePcm = finalPcm,
                overrideTrimStart = finalTrimStart,
                overrideTrimEnd = finalTrimEnd,
                overrideModified = finalModified
            )
        )
    }

    BackHandler {
        playerManager.stop()
        onCancelBack()
    }

    if (tool == AudioFeatureTool.FULL_DAW_STUDIO) {
        var dawPendingCommand by remember { mutableStateOf<AudioStudioCommand?>(null) }
        Column(modifier = modifier.fillMaxSize()) {
            WorkspaceHeaderBar(
                title = tool.title,
                subtitle = "Complete Workstation Mode",
                canUndo = false,
                onUndo = {},
                onBack = {
                    playerManager.stop()
                    onCancelBack()
                },
                onSave = { commitAndSave() }
            )
            StudioDawTopBar(
                currentTab = com.example.StudioTab.AUDIO,
                isHighContrast = isHighContrast,
                defaultExportFormat = defaultExportFormat,
                followCursor = followCursor,
                onToggleHighContrast = onToggleHighContrast,
                onOpenAbout = onOpenAbout,
                onOpenSettings = onOpenSettings,
                onOpenHelp = onOpenHelp,
                onOpenWhatsNew = onOpenWhatsNew,
                onSelectTab = {},
                onOpenBatchProcessing = onOpenBatchProcessing,
                onAudioCommand = { dawPendingCommand = it }
            )
            AudioStudioScreen(
                mediaRepository = mediaRepository,
                hapticsEnabled = hapticsEnabled,
                defaultExportFormat = defaultExportFormat,
                followCursor = followCursor,
                onNavigateToExports = {},
                pendingCommand = dawPendingCommand,
                onCommandHandled = { dawPendingCommand = null },
                onOpenHelpRequested = onOpenHelp,
                initialPcm = workingPcm,
                initialTitle = workingTitle,
                initialBaseName = workingBaseName,
                initialSourceUri = if (!localModified) projectSourceUri else null,
                initialTrimStartMs = trimStartMs,
                initialTrimEndMs = trimEndMs,
                onSyncToProjectHub = { syncedTitle, syncedBase, syncedPcm, _ ->
                    workingTitle = syncedTitle
                    workingBaseName = syncedBase
                    workingPcm = syncedPcm
                    localModified = true
                    hasPendingTrimRange = false
                },
                onSyncTrimToProjectHub = { syncedStart, syncedEnd ->
                    val durMs = ((workingPcm.size.toDouble() / sampleRate) * 1000.0).toLong()
                    trimStartMs = syncedStart.coerceIn(0L, durMs)
                    trimEndMs = syncedEnd.coerceIn(trimStartMs, durMs)
                    hasPendingTrimRange = trimStartMs > 0L || (trimEndMs in 1L until durMs)
                    if (hasPendingTrimRange) localModified = true
                },
                visualModeEnabled = visualModeEnabled,
                showZoomControls = showZoomControls,
                showWaveformDisplay = showWaveformDisplay,
                recordingSettings = recordingSettings,
                modifier = Modifier.weight(1f)
            )
        }
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(if (isHighContrast) Color.Black else MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        WorkspaceHeaderBar(
            title = tool.title,
            subtitle = workingTitle,
            canUndo = undoHistory.isNotEmpty(),
            onUndo = {
                if (undoHistory.isNotEmpty()) {
                    pushSnapshotTo(redoHistory, workingPcm)
                    workingPcm = undoHistory.removeAt(undoHistory.lastIndex)
                    localModified = true
                    AccessibilityHelper.announceForAccessibility(context, "Undid last change")
                }
            },
            canRedo = redoHistory.isNotEmpty(),
            onRedo = {
                if (redoHistory.isNotEmpty()) {
                    pushSnapshotTo(undoHistory, workingPcm)
                    workingPcm = redoHistory.removeAt(redoHistory.lastIndex)
                    localModified = true
                    AccessibilityHelper.announceForAccessibility(context, "Redid change")
                }
            },
            onBack = {
                playerManager.stop()
                onCancelBack()
            },
            onSave = { commitAndSave() },
            onHelp = { activeWorkspaceGuideTopic = FeatureGuideCatalog.forAudioTool(tool) }
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .widthIn(max = 760.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isApplyingTransform) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().testTag("progress_workspace_processing"))
            }

            if (workingPcm.isEmpty() && tool !in setOf(AudioFeatureTool.RECORD_VOICE, AudioFeatureTool.TONE_GENERATOR)) {
                Card(
                    modifier = Modifier.fillMaxWidth().testTag("card_workspace_load_audio_inline"),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "No Audio Loaded Yet",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Black
                        )
                        Text(
                            text = "Load an audio file from your device or exports, or start a 5-second blank track to demonstrate or edit right here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { showInlineLoadAudioDialog = true },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_workspace_inline_pick_audio")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = "Load audio file into ${tool.title}"
                                    }
                            ) {
                                Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Load Audio File", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = {
                                    workingPcm = ShortArray(5 * sampleRate)
                                    workingTitle = "Blank Audio (5s)"
                                    workingBaseName = null
                                    trimStartMs = 0L
                                    trimEndMs = 5000L
                                    hasPendingTrimRange = false
                                    localModified = true
                                    AccessibilityHelper.announceForAccessibility(view, "Started 5 second blank audio track")
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_workspace_inline_blank_audio")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = "Start 5 second blank audio canvas"
                                    }
                            ) {
                                Text("Start 5s Blank Audio", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            } else if (workingPcm.isNotEmpty() && tool !in setOf(AudioFeatureTool.RECORD_VOICE, AudioFeatureTool.TONE_GENERATOR)) {
                OutlinedButton(
                    onClick = { showInlineLoadAudioDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_workspace_change_audio_file")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Load a different audio file for ${tool.title}"
                        }
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Load Different Audio File", fontWeight = FontWeight.Bold)
                }
            }

            AccessibleTimeReadout(
                currentMs = 0L,
                durationMs = durationMs,
                label = workingTitle,
                isPlaying = isPlaying,
                positionFlow = playerManager.currentPositionMs
            )

            val safeWorkspaceDur = durationMs.coerceAtLeast(100L)
            val resolvedWorkspaceWindow = WaveformViewportMath.resolveWindow(
                durationMs = safeWorkspaceDur,
                viewStartMs = waveformViewStartMs,
                viewSpanMs = waveformViewSpanMs,
                currentMs = currentPositionMs,
                followCursor = followCursor
            )
            val zoomAlignedStepMs = WaveformViewportMath.recommendedStepMs(
                windowSpanMs = resolvedWorkspaceWindow.spanMs,
                durationMs = safeWorkspaceDur
            )
            val zoomStepLabel = WaveformViewportMath.formatStepLabel(zoomAlignedStepMs)
            val zoomStepSpoken = WaveformViewportMath.formatStepSpoken(zoomAlignedStepMs)

            if (tool != AudioFeatureTool.RECORD_VOICE) {
            val activeSpeedLabel = StudioPreferences.formatScrubSpeedLabel(scrubSpeed)
            val isRewActive = activeScrubDirection == ScrubDirection.REWIND
            val isFwdActive = activeScrubDirection == ScrubDirection.FORWARD

            @Composable
            fun TransportRewindButton(buttonModifier: Modifier) {
                OutlinedButton(
                    onClick = {
                        if (workingPcm.isNotEmpty()) {
                            playerManager.toggleScrub(ScrubDirection.REWIND)
                            if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.CLICK)
                            AccessibilityHelper.announceAction(
                                view,
                                context,
                                if (isRewActive) "Resumed normal playback" else "Rewinding at $activeSpeedLabel"
                            )
                        } else {
                            AccessibilityHelper.announceAction(view, context, "Audio track is empty")
                        }
                    },
                    modifier = buttonModifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_workspace_rewind_scrub")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            stateDescription = if (isRewActive) "Active" else "Off"
                            contentDescription = if (isRewActive) {
                                "Rewinding at $activeSpeedLabel speed. Press to resume normal playback."
                            } else {
                                "Rewind at $activeSpeedLabel speed"
                            }
                        },
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (isRewActive) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                    )
                ) {
                    Icon(Icons.Default.FastRewind, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (isRewActive) "Rew $activeSpeedLabel" else "Rewind $activeSpeedLabel",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        maxLines = 1
                    )
                }
            }

            @Composable
            fun TransportPlayPauseButton(buttonModifier: Modifier) {
                Button(
                    onClick = {
                        if (isPlaying) {
                            playerManager.pause()
                            AccessibilityHelper.announceAction(view, context, "Paused")
                        } else if (workingPcm.isNotEmpty()) {
                            if (isLoopSelection && trimEndMs > trimStartMs) {
                                playSelectionRange(loopSegment = true)
                            } else {
                                playerManager.play()
                            }
                            AccessibilityHelper.announceAction(view, context, "Playing audio")
                        } else {
                            AccessibilityHelper.announceAction(view, context, "Audio track is empty")
                        }
                    },
                    modifier = buttonModifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_workspace_play_pause")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = if (isPlaying) "Pause audio" else "Play audio"
                        }
                ) {
                    Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (isPlaying) "Pause" else "Play", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
                }
            }

            @Composable
            fun TransportForwardButton(buttonModifier: Modifier) {
                OutlinedButton(
                    onClick = {
                        if (workingPcm.isNotEmpty()) {
                            playerManager.toggleScrub(ScrubDirection.FORWARD)
                            if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.CLICK)
                            AccessibilityHelper.announceAction(
                                view,
                                context,
                                if (isFwdActive) "Resumed normal playback" else "Fast forwarding at $activeSpeedLabel"
                            )
                        } else {
                            AccessibilityHelper.announceAction(view, context, "Audio track is empty")
                        }
                    },
                    modifier = buttonModifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_workspace_forward_scrub")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            stateDescription = if (isFwdActive) "Active" else "Off"
                            contentDescription = if (isFwdActive) {
                                "Fast forwarding at $activeSpeedLabel speed. Press to resume normal playback."
                            } else {
                                "Fast forward at $activeSpeedLabel speed"
                            }
                        },
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (isFwdActive) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                    )
                ) {
                    Icon(Icons.Default.FastForward, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (isFwdActive) "FF $activeSpeedLabel" else "Forward $activeSpeedLabel",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        maxLines = 1
                    )
                }
            }

            @Composable
            fun TransportStopButton(buttonModifier: Modifier) {
                OutlinedButton(
                    onClick = {
                        playerManager.stop()
                        playerManager.seekTo(0L)
                        AccessibilityHelper.announceAction(view, context, "Stopped audio")
                    },
                    modifier = buttonModifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_workspace_stop")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Stop audio playback"
                        }
                ) {
                    Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Stop", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
                }
            }

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("row_workspace_transport_controls")
            ) {
                if (maxWidth >= 480.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TransportRewindButton(Modifier.weight(1f))
                        TransportPlayPauseButton(Modifier.weight(1f))
                        TransportForwardButton(Modifier.weight(1f))
                        TransportStopButton(Modifier.weight(1f))
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TransportRewindButton(Modifier.weight(1f))
                            TransportPlayPauseButton(Modifier.weight(1f))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TransportForwardButton(Modifier.weight(1f))
                            TransportStopButton(Modifier.weight(1f))
                        }
                    }
                }
            }

            AccessiblePreviewPlaybackSlider(
                currentPositionMs = currentPositionMs,
                durationMs = durationMs,
                onSeekTo = { playerManager.seekTo(it) },
                isPlaying = isPlaying,
                onTogglePlayPause = {
                    if (isPlaying) {
                        playerManager.pause()
                    } else if (workingPcm.isNotEmpty()) {
                        playerManager.play()
                    }
                },
                onScrubPreviewPulse = { playerManager.scrubPreviewAt(it) },
                zoomStepMs = zoomAlignedStepMs,
                testTag = "slider_audio_workspace_preview"
            )

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        if (workingPcm.isNotEmpty()) {
                            val target = (playerManager.currentPositionMs.value - zoomAlignedStepMs).coerceIn(0L, durationMs)
                            playerManager.seekTo(target)
                            if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.TICK)
                            AccessibilityHelper.announceForAccessibility(
                                view,
                                "Stepped back $zoomStepSpoken to ${AccessibilityHelper.formatTimeSpoken(target)}"
                            )
                        } else {
                            AccessibilityHelper.announceAction(view, context, "Audio track is empty")
                        }
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_workspace_step_back")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Step back $zoomStepSpoken at current zoom scale"
                        }
                ) {
                    Text("Step -$zoomStepLabel", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                Button(
                    onClick = { previewAroundCursorOrSelection() },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_workspace_preview")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Preview audio around current cursor or selection before editing"
                        }
                ) {
                    Icon(Icons.Default.Hearing, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Preview", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = {
                        if (workingPcm.isNotEmpty()) {
                            val target = (playerManager.currentPositionMs.value + zoomAlignedStepMs).coerceIn(0L, durationMs)
                            playerManager.seekTo(target)
                            if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.TICK)
                            AccessibilityHelper.announceForAccessibility(
                                view,
                                "Stepped forward $zoomStepSpoken to ${AccessibilityHelper.formatTimeSpoken(target)}"
                            )
                        } else {
                            AccessibilityHelper.announceAction(view, context, "Audio track is empty")
                        }
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_workspace_step_forward")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Step forward $zoomStepSpoken at current zoom scale"
                        }
                ) {
                    Text("Step +$zoomStepLabel", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = {
                        isLoopSelection = false
                        playSelectionRange(loopSegment = false)
                        AccessibilityHelper.announceForAccessibility(view, "Playing selection from ${AccessibilityHelper.formatTimeSpoken(trimStartMs)} to ${AccessibilityHelper.formatTimeSpoken(trimEndMs)}")
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_workspace_play_selection")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Play Selection from ${AccessibilityHelper.formatTimeSpoken(trimStartMs)} to ${AccessibilityHelper.formatTimeSpoken(trimEndMs)}"
                        }
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Play Selection", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                if (isLoopSelection) {
                    Button(
                        onClick = {
                            isLoopSelection = false
                            if (isPlaying) playerManager.pause()
                            AccessibilityHelper.announceForAccessibility(view, "Selection loop turned off")
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_workspace_loop_selection")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Loop On. Tap to stop looping selection"
                            }
                    ) {
                        Icon(Icons.Default.Repeat, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Loop On", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                } else {
                    OutlinedButton(
                        onClick = {
                            isLoopSelection = true
                            playSelectionRange(loopSegment = true)
                            AccessibilityHelper.announceForAccessibility(view, "Looping selection")
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_workspace_loop_selection")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Loop Selection. Plays selected range continuously"
                            }
                    ) {
                        Icon(Icons.Default.Repeat, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Loop Selection", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
                OutlinedButton(
                    onClick = {
                        playerManager.seekTo(0L)
                        AccessibilityHelper.announceForAccessibility(view, "Moved playhead to Start, 0 seconds")
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_workspace_jump_start")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Start. Jump playhead to beginning of track"
                        }
                ) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Start", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = {
                        playerManager.seekTo(durationMs)
                        AccessibilityHelper.announceForAccessibility(view, "Moved playhead to End, ${AccessibilityHelper.formatTimeSpoken(durationMs)}")
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_workspace_jump_end")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "End. Jump playhead to end of track"
                        }
                ) {
                    Icon(Icons.Default.SkipNext, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("End", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
            }

            when (tool) {
                AudioFeatureTool.TRIM_CUT -> {
                    run {
                        val totalDurMs = ((workingPcm.size.toDouble() / sampleRate) * 1000.0).toLong()
                        val s = trimStartMs
                        val e = trimEndMs
                        pendingTransformHolder.provider = if (hasPendingTrimRange && workingPcm.isNotEmpty() && e > s && (s > 0L || e < totalDurMs)) {
                            {
                                "Trim ${AccessibilityHelper.formatTimeVisual(s)}–${AccessibilityHelper.formatTimeVisual(e)}" to { pcm, sr ->
                                    StudioAudioProcessor.cropToSelection(pcm, s, e, sr)
                                }
                            }
                        } else {
                            null
                        }
                    }
                    FeatureGuideButton(
                        featureTitle = "Audio Trim & Cut",
                        onClick = { activeWorkspaceGuideTopic = FeatureGuideTopic.AUDIO_TRIM_CUT },
                        testTag = "btn_feature_guide_audio_trim"
                    )
                    AccessibleAudioWaveform(
                        currentMs = 0L,
                        durationMs = durationMs,
                        trimStartMs = trimStartMs,
                        trimEndMs = trimEndMs,
                        samples = workingPcm,
                        visualMode = visualMode,
                        onToggleVisualMode = {
                            val modes = AudioVisualMode.values()
                            visualMode = modes[(visualMode.ordinal + 1) % modes.size]
                            AccessibilityHelper.announceForAccessibility(view, "Visual display switched to ${visualMode.displayName}")
                        },
                        windowStartMsOverride = waveformViewStartMs,
                        windowSpanMsOverride = waveformViewSpanMs,
                        verticalZoom = waveformVerticalZoom,
                        followCursor = followCursor,
                        onVerticalZoomChange = { waveformVerticalZoom = it },
                        onZoomInAction = {
                            val safeDur = durationMs.coerceAtLeast(100L)
                            val curSpan = (waveformViewSpanMs ?: safeDur).coerceIn(50L, safeDur)
                            val nextSpan = (curSpan / 2L).coerceAtLeast(50L)
                            val focusMs = playerManager.currentPositionMs.value
                            waveformViewSpanMs = nextSpan
                            waveformViewStartMs = (focusMs - nextSpan / 2L).coerceIn(0L, (safeDur - nextSpan).coerceAtLeast(0L))
                        },
                        onZoomOutAction = {
                            val safeDur = durationMs.coerceAtLeast(100L)
                            val curSpan = (waveformViewSpanMs ?: safeDur).coerceIn(50L, safeDur)
                            val nextSpan = (curSpan * 2L).coerceAtMost(safeDur)
                            if (nextSpan >= safeDur) {
                                waveformViewSpanMs = null
                                waveformViewStartMs = 0L
                            } else {
                                val focusMs = playerManager.currentPositionMs.value
                                waveformViewSpanMs = nextSpan
                                waveformViewStartMs = (focusMs - nextSpan / 2L).coerceIn(0L, (safeDur - nextSpan).coerceAtLeast(0L))
                            }
                        },
                        onZoomFitAction = {
                            waveformViewSpanMs = null
                            waveformViewStartMs = 0L
                            waveformVerticalZoom = 1.0f
                        },
                        visualModeEnabled = visualModeEnabled,
                        showWaveformDisplay = showWaveformDisplay,
                        showZoomControls = showZoomControls,
                        onSeek = { playerManager.seekTo(it) },
                        isPlaying = isPlaying,
                        positionFlow = playerManager.currentPositionMs
                    )
                    AccessibleTrimSection(
                        currentMs = 0L,
                        durationMs = durationMs,
                        trimStartMs = trimStartMs,
                        trimEndMs = trimEndMs,
                        onSetTrimStart = {
                            trimStartMs = it.coerceIn(0L, trimEndMs)
                            hasPendingTrimRange = true
                            localModified = true
                        },
                        onSetTrimEnd = {
                            trimEndMs = it.coerceIn(trimStartMs, durationMs)
                            hasPendingTrimRange = true
                            localModified = true
                        },
                        onFineTuneStart = {
                            trimStartMs = (trimStartMs + it).coerceIn(0L, trimEndMs)
                            hasPendingTrimRange = true
                            localModified = true
                        },
                        onFineTuneEnd = {
                            trimEndMs = (trimEndMs + it).coerceIn(trimStartMs, durationMs)
                            hasPendingTrimRange = true
                            localModified = true
                        },
                        currentPositionMsProvider = { playerManager.currentPositionMs.value },
                        stepMs = zoomAlignedStepMs,
                        onPreviewCursor = { previewAroundCursorOrSelection() },
                        onPreviewTrim = {
                            if (workingPcm.isNotEmpty() && trimEndMs > trimStartMs) {
                                playerManager.stop()
                                playerManager.seekTo(trimStartMs)
                                playerManager.play(startFromMs = trimStartMs, endLimitMs = trimEndMs)
                            }
                        }
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val s = trimStartMs; val e = trimEndMs
                                if (e > s) {
                                    hasPendingTrimRange = false
                                    pushUndoAndApply("Cropped audio to selection") { StudioAudioProcessor.cropToSelection(it, s, e, sampleRate) }
                                } else {
                                    AccessibilityHelper.announceAction(view, context, "Set trim start and end markers first")
                                }
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("btn_workspace_crop")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Crop Selection. Keeps only audio between trim start and end"
                                }
                        ) {
                            Icon(Icons.Default.Crop, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Crop Selection", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                val s = trimStartMs; val e = trimEndMs
                                if (e > s) {
                                    hasPendingTrimRange = false
                                    pushUndoAndApply("Muted selected region", preserveSelection = true) { StudioAudioProcessor.muteSelection(it, s, e, sampleRate) }
                                } else {
                                    AccessibilityHelper.announceAction(view, context, "Set trim start and end markers first")
                                }
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("btn_workspace_mute_selection")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Mute Selection. Silences selected audio region"
                                }
                        ) {
                            Icon(Icons.AutoMirrored.Filled.VolumeOff, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Mute Selection", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                val s = trimStartMs; val e = trimEndMs
                                if (e > s) {
                                    hasPendingTrimRange = false
                                    pushUndoAndApply("Deleted selected region") { StudioAudioProcessor.deleteSelection(it, s, e) }
                                } else {
                                    AccessibilityHelper.announceAction(view, context, "Set trim start and end markers first")
                                }
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("btn_workspace_delete_selection")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Delete Selection. Removes selected audio region"
                                }
                        ) {
                            Icon(Icons.Default.ContentCut, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Delete Selection", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                trimStartMs = 0L
                                trimEndMs = durationMs
                                hasPendingTrimRange = false
                                AccessibilityHelper.announceForAccessibility(view, "Selected full track from 0 seconds to ${AccessibilityHelper.formatTimeSpoken(durationMs)}")
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("btn_workspace_select_all")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Select All track duration"
                                }
                        ) {
                            Icon(Icons.Default.SelectAll, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Select All", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                if (workingPcm.isNotEmpty()) {
                                    val (snappedStart, snappedEnd) = StudioAudioProcessor.snapRangeToZeroCrossings(
                                        workingPcm,
                                        trimStartMs,
                                        trimEndMs,
                                        sampleRate
                                    )
                                    trimStartMs = snappedStart
                                    trimEndMs = snappedEnd
                                    hasPendingTrimRange = true
                                    localModified = true
                                    val msg = "Snapped selection to zero-crossings: ${AccessibilityHelper.formatTimeVisual(snappedStart)} to ${AccessibilityHelper.formatTimeVisual(snappedEnd)}"
                                    AccessibilityHelper.announceForAccessibility(view, msg)
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("btn_workspace_snap_zero_crossing")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Snap trim markers to nearest zero crossings to prevent clicks"
                                }
                        ) {
                            Text("Snap Zero-Cross", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                if (workingPcm.isNotEmpty()) {
                                    val preStart = (trimStartMs - 1500L).coerceAtLeast(0L)
                                    val preEnd = (trimStartMs + 2000L).coerceAtMost(durationMs)
                                    playerManager.stop()
                                    playerManager.seekTo(preStart)
                                    playerManager.play(startFromMs = preStart, endLimitMs = preEnd)
                                    AccessibilityHelper.announceForAccessibility(view, "Pre-roll preview playing around ${AccessibilityHelper.formatTimeSpoken(trimStartMs)}")
                                }
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("btn_workspace_pre_roll")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Pre-Roll Preview. Plays 1.5 seconds before trim start marker"
                                }
                        ) {
                            Text("Pre-Roll 1.5s", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                pushUndoAndApply("Truncated silent gaps") { pcm ->
                                    StudioAudioProcessor.truncateSilence(pcm, sampleRate = sampleRate)
                                }
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("btn_workspace_truncate_silence")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Truncate Silence. Trims dead air and tightens long silent pauses"
                                }
                        ) {
                            Text("Truncate Silence", fontWeight = FontWeight.Bold)
                        }
                    }

                    Card(
                        modifier = Modifier.fillMaxWidth().testTag("card_trim_clipboard_silence"),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            val clipSecText = clipboardPcm?.let { clip ->
                                if (clip.isNotEmpty()) "Clipboard Ready (${"%.1f".format(clip.size.toFloat() / sampleRate)}s)" else null
                            } ?: "Clipboard Empty"
                            Text(
                                text = "Cut, Copy, Paste, Silence & Cues • $clipSecText",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Black
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        val s = trimStartMs; val e = trimEndMs
                                        if (workingPcm.isNotEmpty() && e > s) {
                                            val cutClip = StudioAudioProcessor.cropToSelection(workingPcm, s, e, sampleRate)
                                            if (cutClip.isNotEmpty()) clipboardPcm = cutClip
                                            hasPendingTrimRange = false
                                            pushUndoAndApply("Cut selection to clipboard") {
                                                StudioAudioProcessor.deleteSelection(it, s, e)
                                            }
                                        } else {
                                            AccessibilityHelper.announceAction(view, context, "Select an audio range first")
                                            Toast.makeText(context, "Select an audio range first.", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("btn_workspace_cut")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Cut selection to clipboard"
                                        }
                                ) {
                                    Icon(Icons.Default.ContentCut, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Cut", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = {
                                        val s = trimStartMs; val e = trimEndMs
                                        if (workingPcm.isNotEmpty() && e > s) {
                                            val copied = StudioAudioProcessor.cropToSelection(workingPcm, s, e, sampleRate)
                                            if (copied.isNotEmpty()) {
                                                clipboardPcm = copied
                                                localModified = true
                                                val msg = "Copied ${"%.1f".format(copied.size.toFloat() / sampleRate)}s to clipboard"
                                                AccessibilityHelper.announceForAccessibility(context, msg)
                                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                            }
                                        } else {
                                            AccessibilityHelper.announceAction(view, context, "Select an audio range first")
                                            Toast.makeText(context, "Select an audio range first.", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("btn_workspace_copy")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Copy selection to clipboard"
                                        }
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Copy", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = {
                                        val clip = clipboardPcm
                                        if (clip == null || clip.isEmpty()) {
                                            AccessibilityHelper.announceAction(view, context, "Clipboard is empty. Copy or Cut audio first")
                                            Toast.makeText(context, "Clipboard is empty. Copy or Cut audio first.", Toast.LENGTH_SHORT).show()
                                        } else {
                                            val cursorMs = playerManager.currentPositionMs.value
                                            pushUndoAndApply("Pasted clipboard at cursor", allowEmptyInput = true) { pcm ->
                                                val pos = if (pcm.isEmpty()) 0 else ((cursorMs.toDouble() / 1000.0) * sampleRate).toInt().coerceIn(0, pcm.size)
                                                ShortArray(pcm.size + clip.size).also { out ->
                                                    System.arraycopy(pcm, 0, out, 0, pos)
                                                    System.arraycopy(clip, 0, out, pos, clip.size)
                                                    System.arraycopy(pcm, pos, out, pos + clip.size, pcm.size - pos)
                                                }
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("btn_workspace_paste_cursor")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Paste clipboard audio at playhead cursor"
                                        }
                                ) {
                                    Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Paste Cursor", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = {
                                        val clip = clipboardPcm
                                        if (clip == null || clip.isEmpty()) {
                                            AccessibilityHelper.announceAction(view, context, "Clipboard is empty. Copy or Cut audio first")
                                            Toast.makeText(context, "Clipboard is empty. Copy or Cut audio first.", Toast.LENGTH_SHORT).show()
                                        } else {
                                            pushUndoAndApply("Pasted clipboard at end", allowEmptyInput = true) { pcm ->
                                                ShortArray(pcm.size + clip.size).also { out ->
                                                    System.arraycopy(pcm, 0, out, 0, pcm.size)
                                                    System.arraycopy(clip, 0, out, pcm.size, clip.size)
                                                }
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("btn_workspace_paste_end")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Paste clipboard audio at end of track"
                                        }
                                ) {
                                    Text("Paste End", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = {
                                        val clip = clipboardPcm
                                        if (clip == null || clip.isEmpty()) {
                                            AccessibilityHelper.announceAction(view, context, "Clipboard is empty. Copy or Cut audio first")
                                            Toast.makeText(context, "Clipboard is empty. Copy or Cut audio first.", Toast.LENGTH_SHORT).show()
                                        } else {
                                            val cursorMs = playerManager.currentPositionMs.value
                                            pushUndoAndApply("Mix pasted clipboard at cursor", allowEmptyInput = true) { pcm ->
                                                StudioAudioProcessor.mixAudioTracks(
                                                    main = pcm,
                                                    overlay = clip,
                                                    startMs = cursorMs,
                                                    mainVolume = 1.0f,
                                                    overlayVolume = 0.85f,
                                                    applyPeakLimiter = true,
                                                    sampleRate = sampleRate
                                                )
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("btn_workspace_mix_paste")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Mix Paste clipboard audio at cursor"
                                        }
                                ) {
                                    Text("Mix Paste", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = {
                                        showInsertSilenceDialog = true
                                        AccessibilityHelper.announceAction(view, context, "Insert Silence options")
                                    },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("btn_workspace_insert_silence")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Insert Silence at cursor"
                                        }
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Insert Silence", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = {
                                        showCuePointsDialog = true
                                        AccessibilityHelper.announceAction(view, context, "Cue Points dialog")
                                    },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("btn_workspace_cue_points")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Cue Points, ${cuePoints.size} saved"
                                        }
                                ) {
                                    Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Cue Points (${cuePoints.size})", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = {
                                        val clip = clipboardPcm
                                        if (clip == null || clip.isEmpty()) {
                                            Toast.makeText(context, "Clipboard is empty. Copy or Cut audio first.", Toast.LENGTH_SHORT).show()
                                        } else {
                                            pushUndoAndApply("Crossfade joined clipboard at end", allowEmptyInput = true) { pcm ->
                                                StudioAudioProcessor.crossfadeJoin(pcm, clip, crossfadeMs = 45L, sampleRate = sampleRate)
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("btn_workspace_crossfade_paste")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Crossfade Paste clipboard smoothly onto end of track"
                                        }
                                ) {
                                    Text("Crossfade Join", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = {
                                        playerManager.seekTo(trimStartMs)
                                        AccessibilityHelper.announceForAccessibility(view, "Moved playhead to selection start, ${AccessibilityHelper.formatTimeSpoken(trimStartMs)}")
                                    },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("btn_workspace_go_sel_start")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Go Selection Start. Seek playhead to ${AccessibilityHelper.formatTimeSpoken(trimStartMs)}"
                                        }
                                ) {
                                    Text("Go Sel Start", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = {
                                        playerManager.seekTo(trimEndMs)
                                        AccessibilityHelper.announceForAccessibility(view, "Moved playhead to selection end, ${AccessibilityHelper.formatTimeSpoken(trimEndMs)}")
                                    },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("btn_workspace_go_sel_end")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Go Selection End. Seek playhead to ${AccessibilityHelper.formatTimeSpoken(trimEndMs)}"
                                        }
                                ) {
                                    Text("Go Sel End", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                AudioFeatureTool.MIX_TRACKS -> {
                    var mixOverlayPcm by remember { mutableStateOf<ShortArray?>(null) }
                    var mixOverlayTitle by remember { mutableStateOf<String?>(null) }
                    var mainVol by remember { mutableFloatStateOf(1.0f) }
                    var overlayVol by remember { mutableFloatStateOf(0.85f) }
                    var startOffsetMs by remember { mutableLongStateOf(0L) }
                    var limiterOn by remember { mutableStateOf(true) }
                    var mixPreviewActive by remember { mutableStateOf(false) }

                    var showMixAudioPickerDialog by remember { mutableStateOf(false) }
                    val workspaceExportedFiles by mediaRepository.exportedFiles.collectAsState()

                    fun loadMixAudioFromUri(uri: Uri, explicitTitle: String? = null) {
                        scope.launch {
                            try {
                                val decodedRaw = audioProcessor.decodeUriToPcm(uri)
                                val decoded = if (decodedRaw.isNotEmpty() && sampleRate != 44100) {
                                    StudioAudioProcessor.resamplePcmLinear(decodedRaw, 44100, sampleRate)
                                } else {
                                    decodedRaw
                                }
                                if (decoded.isNotEmpty()) {
                                    mixOverlayPcm = decoded
                                    mixOverlayTitle = explicitTitle?.takeIf { it.isNotBlank() }
                                        ?: audioProcessor.queryAudioDisplayName(uri)
                                        ?: "Overlay Track"
                                } else {
                                    Toast.makeText(context, "Could not decode selected mix file.", Toast.LENGTH_SHORT).show()
                                }
                            } catch (t: Throwable) {
                                if (t is CancellationException) throw t
                                Toast.makeText(context, "Mix load error: ${t.localizedMessage ?: "Unsupported file"}", Toast.LENGTH_LONG).show()
                            }
                        }
                    }

                    if (showMixAudioPickerDialog) {
                        AccessibleAudioPickerDialog(
                            exportedAudios = workspaceExportedFiles,
                            onSelectAudio = { uri, title ->
                                showMixAudioPickerDialog = false
                                loadMixAudioFromUri(uri, title)
                            },
                            onDismiss = { showMixAudioPickerDialog = false }
                        )
                    }

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Mix Second Audio File",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.weight(1f)
                                )
                                FeatureGuideButton(
                                    featureTitle = "Audio Mix & Overdub",
                                    onClick = { activeWorkspaceGuideTopic = FeatureGuideTopic.AUDIO_MIX_OVERDUB },
                                    testTag = "btn_feature_guide_audio_mix"
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    showMixAudioPickerDialog = true
                                    AccessibilityHelper.announceAction(view, context, "Choosing audio file to mix")
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("btn_mix_browse_file")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = mixOverlayTitle ?: "Browse Audio File to Mix"
                                    }
                            ) {
                                Icon(Icons.Default.FolderOpen, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(mixOverlayTitle ?: "Browse Audio File to Mix", fontWeight = FontWeight.Bold)
                            }
                            val clipForMix = clipboardPcm
                            if (clipForMix != null && clipForMix.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = {
                                        mixOverlayPcm = clipForMix
                                        mixOverlayTitle = "Clipboard Audio (${"%.1f".format(clipForMix.size.toFloat() / sampleRate)}s)"
                                        AccessibilityHelper.announceForAccessibility(context, "Loaded clipboard audio ready to mix")
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("btn_mix_use_clipboard")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Use Clipboard Audio (${"%.1f".format(clipForMix.size.toFloat() / sampleRate)} seconds)"
                                        }
                                ) {
                                    Icon(Icons.Default.ContentPaste, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Use Clipboard Audio (${"%.1f".format(clipForMix.size.toFloat() / sampleRate)}s)", fontWeight = FontWeight.Bold)
                                }
                            }
                            AccessibleEffectSlider(
                                title = "Main Track Volume",
                                value = mainVol,
                                onValueChange = { mainVol = it },
                                valueRange = 0.0f..1.5f,
                                step = 0.05f,
                                displayValue = "${(mainVol * 100).toInt()}%",
                                spokenDescription = "Main track volume ${(mainVol * 100).toInt()} percent",
                                testTag = "slider_mix_main_vol"
                            )
                            AccessibleEffectSlider(
                                title = "Mix Track Volume",
                                value = overlayVol,
                                onValueChange = { overlayVol = it },
                                valueRange = 0.0f..1.5f,
                                step = 0.05f,
                                displayValue = "${(overlayVol * 100).toInt()}%",
                                spokenDescription = "Mix track volume ${(overlayVol * 100).toInt()} percent",
                                testTag = "slider_mix_overlay_vol"
                            )
                            MixSyncOffsetControl(
                                offsetMs = startOffsetMs,
                                onOffsetChange = { startOffsetMs = it },
                                baseStartMs = 0L,
                                minOffsetMs = -60_000L,
                                maxOffsetMs = maxOf(60_000L, durationMs)
                            )
                            val maxOffsetSec = (durationMs / 1000f).coerceAtLeast(10f)
                            AccessibleEffectSlider(
                                title = "Fine Start Position Slider",
                                value = (startOffsetMs / 1000f).coerceIn(-30f, maxOffsetSec),
                                onValueChange = { startOffsetMs = kotlin.math.round(it * 1000.0).toLong() },
                                valueRange = -30f..maxOffsetSec,
                                step = 0.05f,
                                displayValue = "${if (startOffsetMs >= 0) "+" else "-"}${"%.2f".format(kotlin.math.abs(startOffsetMs) / 1000f)}s",
                                spokenDescription = "Mix start offset ${"%.2f".format(startOffsetMs / 1000f)} seconds",
                                testTag = "slider_mix_offset"
                            )
                            OutlinedButton(
                                enabled = mixOverlayPcm != null && mixOverlayPcm!!.isNotEmpty(),
                                onClick = {
                                    val overlay = mixOverlayPcm ?: return@OutlinedButton
                                    if (mixPreviewActive && isPlaying) {
                                        playerManager.stop()
                                        playerManager.loadPcmData(workingPcm, sampleRate)
                                        mixPreviewActive = false
                                        AccessibilityHelper.announceAction(view, context, "Stopped mix preview")
                                    } else {
                                        scope.launch {
                                            playerManager.stop()
                                            val previewPcm = withContext(Dispatchers.Default) {
                                                StudioAudioProcessor.mixAudioTracks(
                                                    main = workingPcm,
                                                    overlay = overlay,
                                                    startMs = startOffsetMs,
                                                    mainVolume = mainVol,
                                                    overlayVolume = overlayVol,
                                                    applyPeakLimiter = limiterOn,
                                                    sampleRate = sampleRate
                                                )
                                            }
                                            mixPreviewActive = true
                                            playerManager.loadPcmData(previewPcm, sampleRate)
                                            playerManager.seekTo(if (startOffsetMs > 0L) (startOffsetMs - 500L).coerceAtLeast(0L) else 0L)
                                            playerManager.play()
                                            AccessibilityHelper.announceAction(view, context, "Playing mix preview")
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("btn_workspace_mix_preview")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = if (mixPreviewActive && isPlaying) "Stop Mix Preview" else "Preview Mix Sync"
                                    }
                            ) {
                                Icon(
                                    imageVector = if (mixPreviewActive && isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                                    contentDescription = null
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (mixPreviewActive && isPlaying) "Stop Mix Preview" else "Preview Mix Sync",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .accessibleToggleRow(
                                        view = view,
                                        label = "Anti-Clip Peak Limiter",
                                        checked = limiterOn,
                                        onToggle = { limiterOn = it }
                                    ),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Anti-Clip Peak Limiter", fontWeight = FontWeight.Bold)
                                Switch(
                                    checked = limiterOn,
                                    onCheckedChange = { next ->
                                        limiterOn = next
                                        AccessibilityHelper.announceStateChange(view, "Anti-Clip Peak Limiter", next)
                                    },
                                    modifier = Modifier.semantics {
                                        stateDescription = if (limiterOn) "On" else "Off"
                                        contentDescription = "Anti-Clip Peak Limiter"
                                    }
                                )
                            }
                            Button(
                                onClick = {
                                    val overlay = mixOverlayPcm
                                    if (overlay == null || overlay.isEmpty()) {
                                        AccessibilityHelper.announceAction(view, context, "Select an audio file to mix first")
                                        Toast.makeText(context, "Select an audio file to mix first.", Toast.LENGTH_SHORT).show()
                                    } else {
                                        if (mixPreviewActive) {
                                            playerManager.stop()
                                            mixPreviewActive = false
                                        }
                                        pushUndoAndApply("Mixed ${mixOverlayTitle ?: "audio"} into track") { pcm ->
                                            StudioAudioProcessor.mixAudioTracks(
                                                main = pcm,
                                                overlay = overlay,
                                                startMs = startOffsetMs,
                                                mainVolume = mainVol,
                                                overlayVolume = overlayVol,
                                                applyPeakLimiter = limiterOn,
                                                sampleRate = sampleRate
                                            )
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("btn_workspace_apply_mix")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = "Apply Mix to Track"
                                    }
                            ) {
                                Icon(Icons.Default.Layers, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Apply Mix to Track", fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    pendingTransformHolder.provider = mixOverlayPcm?.takeIf { it.isNotEmpty() }?.let { ov ->
                        val off = startOffsetMs
                        val mV = mainVol
                        val oV = overlayVol
                        val lim = limiterOn
                        val ovTitle = mixOverlayTitle ?: "audio"
                        {
                            "Mix ($ovTitle)" to { pcm, sr ->
                                StudioAudioProcessor.mixAudioTracks(
                                    main = pcm,
                                    overlay = ov,
                                    startMs = off,
                                    mainVolume = mV,
                                    overlayVolume = oV,
                                    applyPeakLimiter = lim,
                                    sampleRate = sr
                                )
                            }
                        }
                    }
                }

                AudioFeatureTool.EFFECTS_CLEANING -> {
                    var denoiseParams by remember(session.projectId, tool) {
                        mutableStateOf(editSettings.effectiveDenoiseParams())
                    }
                    var learnedNoiseProfile by remember(session.projectId, tool) {
                        mutableStateOf<SpectralNoiseProfile?>(null)
                    }
                    var liveDenoiseArmed by remember(session.projectId, tool) { mutableStateOf(true) }
                    var echoEnabled by remember(session.projectId, tool) { mutableStateOf(editSettings.echoEnabled) }
                    var echoDelayMs by remember(session.projectId, tool) { mutableLongStateOf(editSettings.echoDelayMs) }
                    var echoFeedback by remember(session.projectId, tool) { mutableFloatStateOf(editSettings.echoFeedback) }
                    var echoMix by remember(session.projectId, tool) { mutableFloatStateOf(editSettings.echoMix) }
                    var reverbEnabled by remember(session.projectId, tool) { mutableStateOf(editSettings.reverbEnabled) }
                    var reverbRoomSize by remember(session.projectId, tool) { mutableFloatStateOf(editSettings.reverbRoomSize) }
                    var reverbDamping by remember(session.projectId, tool) { mutableFloatStateOf(editSettings.reverbDamping) }
                    var reverbMix by remember(session.projectId, tool) { mutableFloatStateOf(editSettings.reverbMix) }
                    var studioFxSettings by remember(session.projectId, tool) { mutableStateOf(editSettings.studioFx) }

                    LaunchedEffect(
                        echoEnabled, echoDelayMs, echoFeedback, echoMix,
                        reverbEnabled, reverbRoomSize, reverbDamping, reverbMix,
                        studioFxSettings, selectedEq
                    ) {
                        editSettings = editSettings.copy(
                            eqPreset = selectedEq,
                            echoEnabled = echoEnabled,
                            echoDelayMs = echoDelayMs,
                            echoFeedback = echoFeedback,
                            echoMix = echoMix,
                            reverbEnabled = reverbEnabled,
                            reverbRoomSize = reverbRoomSize,
                            reverbDamping = reverbDamping,
                            reverbMix = reverbMix,
                            studioFx = studioFxSettings
                        )
                    }

                    LaunchedEffect(denoiseParams, learnedNoiseProfile, liveDenoiseArmed) {
                        playerManager.setRealtimeDenoiseParams(denoiseParams)
                        playerManager.setRealtimeNoiseProfile(learnedNoiseProfile)
                        playerManager.setRealtimeDenoiseEnabled(liveDenoiseArmed)
                    }
                    DisposableEffect(tool) {
                        onDispose {
                            playerManager.setRealtimeDenoiseEnabled(false)
                        }
                    }

                    var focusedEffectPanel by remember(session.projectId, tool) {
                        mutableStateOf<String?>(null)
                    }
                    var fxProCategoryIndex by remember(session.projectId, tool) {
                        mutableIntStateOf(0)
                    }
                    var dspConfig by remember(session.projectId, tool) {
                        mutableStateOf(StudioDspConfig())
                    }
                    val dspEffectChain = remember(session.projectId, tool) {
                        mutableStateListOf<StudioDspChainStep>().apply {
                            add(StudioDspChainStep("init_eq", StudioDspEffectType.PARAMETRIC_EQ, enabled = true, config = StudioDspConfig()))
                            add(StudioDspChainStep("init_comp", StudioDspEffectType.COMPRESSOR, enabled = true, config = StudioDspConfig()))
                            add(StudioDspChainStep("init_limit", StudioDspEffectType.MASTERING_LIMITER, enabled = true, config = StudioDspConfig()))
                        }
                    }

                    val isSubRangeSelected = StudioAudioProcessor.isSubRangeSelection(workingPcm.size, trimStartMs, trimEndMs, sampleRate)
                    val targetStartSnap = trimStartMs
                    val targetEndSnap = trimEndMs
                    fun applyScopedEffect(
                        label: String,
                        transform: (ShortArray) -> ShortArray
                    ) {
                        val s = targetStartSnap
                        val e = targetEndSnap
                        val sr = sampleRate
                        val scopeMsg = if (isSubRangeSelected) {
                            "$label (${AccessibilityHelper.formatTimeVisual(s)}–${AccessibilityHelper.formatTimeVisual(e)})"
                        } else {
                            label
                        }
                        pushUndoAndApply(scopeMsg, preserveSelection = isSubRangeSelected) { pcm ->
                            StudioAudioProcessor.applyToSelectionRange(pcm, s, e, sr, fadeMs = 8, transform)
                        }
                    }

                    // 0. Waveform Zoom & Target Selection Scope Control Card (Selection vs Full Track)
                    AccessibleAudioWaveform(
                        currentMs = 0L,
                        durationMs = durationMs,
                        trimStartMs = trimStartMs,
                        trimEndMs = trimEndMs,
                        samples = workingPcm,
                        visualMode = visualMode,
                        onToggleVisualMode = {
                            val modes = AudioVisualMode.values()
                            visualMode = modes[(visualMode.ordinal + 1) % modes.size]
                            AccessibilityHelper.announceForAccessibility(view, "Visual display switched to ${visualMode.displayName}")
                        },
                        windowStartMsOverride = waveformViewStartMs,
                        windowSpanMsOverride = waveformViewSpanMs,
                        verticalZoom = waveformVerticalZoom,
                        followCursor = followCursor,
                        onVerticalZoomChange = { waveformVerticalZoom = it },
                        onZoomInAction = {
                            val safeDur = durationMs.coerceAtLeast(100L)
                            val curSpan = (waveformViewSpanMs ?: safeDur).coerceIn(50L, safeDur)
                            val nextSpan = (curSpan / 2L).coerceAtLeast(50L)
                            val focusMs = playerManager.currentPositionMs.value
                            waveformViewSpanMs = nextSpan
                            waveformViewStartMs = (focusMs - nextSpan / 2L).coerceIn(0L, (safeDur - nextSpan).coerceAtLeast(0L))
                        },
                        onZoomOutAction = {
                            val safeDur = durationMs.coerceAtLeast(100L)
                            val curSpan = (waveformViewSpanMs ?: safeDur).coerceIn(50L, safeDur)
                            val nextSpan = (curSpan * 2L).coerceAtMost(safeDur)
                            if (nextSpan >= safeDur) {
                                waveformViewSpanMs = null
                                waveformViewStartMs = 0L
                            } else {
                                val focusMs = playerManager.currentPositionMs.value
                                waveformViewSpanMs = nextSpan
                                waveformViewStartMs = (focusMs - nextSpan / 2L).coerceIn(0L, (safeDur - nextSpan).coerceAtLeast(0L))
                            }
                        },
                        onZoomFitAction = {
                            waveformViewSpanMs = null
                            waveformViewStartMs = 0L
                            waveformVerticalZoom = 1.0f
                        },
                        visualModeEnabled = visualModeEnabled,
                        showWaveformDisplay = showWaveformDisplay,
                        showZoomControls = showZoomControls,
                        onSeek = { playerManager.seekTo(it) },
                        isPlaying = isPlaying,
                        positionFlow = playerManager.currentPositionMs
                    )

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("card_effects_target_scope"),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSubRangeSelected) {
                                MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            }
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (isSubRangeSelected) {
                                    "Effect Target Scope: Selection (${AccessibilityHelper.formatTimeVisual(trimStartMs)} – ${AccessibilityHelper.formatTimeVisual(trimEndMs)})"
                                } else {
                                    "Effect Target Scope: Full Track (00:00.0 – ${AccessibilityHelper.formatTimeVisual(durationMs)})"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Black,
                                modifier = Modifier.testTag("txt_effects_target_scope")
                            )
                            Text(
                                text = if (isSubRangeSelected) {
                                    "All applied effects affect only the selected Start–End range, leaving the rest of the track untouched."
                                } else {
                                    "Set Start/End around a section to apply effects only to that segment, or keep Full Track."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        val pos = playerManager.currentPositionMs.value.coerceIn(0L, trimEndMs)
                                        trimStartMs = pos
                                        hasPendingTrimRange = pos > 0L || trimEndMs < durationMs
                                        AccessibilityHelper.announceForAccessibility(view, "Effect target start set to ${AccessibilityHelper.formatTimeSpoken(pos)}")
                                    },
                                    modifier = Modifier.height(48.dp).testTag("btn_effects_set_start")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Set effect target start marker to current playhead"
                                        }
                                ) {
                                    Text("Set Start", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = {
                                        val pos = playerManager.currentPositionMs.value.coerceIn(trimStartMs, durationMs)
                                        trimEndMs = pos
                                        hasPendingTrimRange = trimStartMs > 0L || pos < durationMs
                                        AccessibilityHelper.announceForAccessibility(view, "Effect target end set to ${AccessibilityHelper.formatTimeSpoken(pos)}")
                                    },
                                    modifier = Modifier.height(48.dp).testTag("btn_effects_set_end")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Set effect target end marker to current playhead"
                                        }
                                ) {
                                    Text("Set End", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = {
                                        trimStartMs = 0L
                                        trimEndMs = durationMs
                                        hasPendingTrimRange = false
                                        AccessibilityHelper.announceForAccessibility(
                                            view,
                                            if (learnedNoiseProfile != null) {
                                                "Target scope set to Full Track. Captured noise profile preserved."
                                            } else {
                                                "Target scope set to Full Track"
                                            }
                                        )
                                    },
                                    modifier = Modifier.height(48.dp).testTag("btn_effects_full_track")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Reset effect target scope to Full Track without clearing captured noise profile"
                                        }
                                ) {
                                    Icon(Icons.Default.SelectAll, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Full Track", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    // 1. Individual Quick Effects & Cleaning Buttons
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Quick Effects & Cleaning Buttons",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.weight(1f)
                                )
                                FeatureGuideButton(
                                    featureTitle = "Quick Effects & Cleaning",
                                    onClick = { activeWorkspaceGuideTopic = FeatureGuideTopic.AUDIO_EFFECTS_CLEANING },
                                    testTag = "btn_feature_guide_quick_effects"
                                )
                            }
                            var quickFxSelected by remember(session.projectId, tool) {
                                mutableStateOf(EffectPanelPresetsCatalog.quickFxDefault.values)
                            }
                            EffectPresetDropdown(
                                effectId = "quick_fx",
                                effectTitle = "Quick Effects & Cleaning",
                                currentValues = quickFxSelected,
                                presets = EffectPanelPresetsCatalog.quickFxPresets,
                                defaultOption = EffectPanelPresetsCatalog.quickFxDefault,
                                valuesEqual = { a, b -> a.id == b.id },
                                onApplyPreset = { preset ->
                                    quickFxSelected = preset
                                    when (preset.id) {
                                        "auto_gain" -> applyScopedEffect("Applied Auto Gain leveling") { StudioAudioProcessor.applyAutoGain(it, sampleRate = sampleRate) }
                                        "normalize_peak" -> applyScopedEffect("Normalized Peak (-0.1 dB)") { StudioAudioProcessor.normalize(it) }
                                        "normalize_lufs" -> applyScopedEffect("Normalized Integrated Loudness (-16 LUFS)") { StudioAudioProcessor.normalizeLufs(it, -16f, sampleRate) }
                                        "de_hum_60" -> applyScopedEffect("Removed 60 Hz hum") { StudioAudioProcessor.removeMainsHum(it, false, sampleRate) }
                                        "de_click" -> applyScopedEffect("Applied De-Click / De-Crackle") { StudioAudioProcessor.deClickDeCrackle(it) }
                                        else -> Unit
                                    }
                                }
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { applyScopedEffect("Applied Auto Gain leveling") { StudioAudioProcessor.applyAutoGain(it, sampleRate = sampleRate) } },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("btn_fx_auto_gain")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Auto Gain. Automatically levels quiet and loud parts of the audio to an even volume."
                                        }
                                ) { Text("Auto Gain", fontWeight = FontWeight.Black) }
                                OutlinedButton(
                                    onClick = { applyScopedEffect("Normalized Peak (-0.1 dB)") { StudioAudioProcessor.normalize(it) } },
                                    modifier = Modifier.height(48.dp).testTag("btn_fx_normalize")
                                        .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Normalize Peak to minus 0.1 decibels" }
                                ) { Text("Normalize Peak", fontWeight = FontWeight.Bold) }
                                OutlinedButton(
                                    onClick = { applyScopedEffect("Removed 60 Hz hum") { StudioAudioProcessor.removeMainsHum(it, false, sampleRate) } },
                                    modifier = Modifier.height(48.dp).testTag("btn_fx_dehum")
                                        .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "De-Hum 60 Hertz mains hum filter" }
                                ) { Text("De-Hum 60Hz", fontWeight = FontWeight.Bold) }
                                OutlinedButton(
                                    onClick = { applyScopedEffect("Applied Compressor & Limiter") { StudioAudioProcessor.applyCompressor(it, -18f, 4f, 4f, true) } },
                                    modifier = Modifier.height(48.dp).testTag("btn_fx_compressor")
                                        .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Apply Quick Dynamics Compressor" }
                                ) { Text("Compressor", fontWeight = FontWeight.Bold) }
                                OutlinedButton(
                                    onClick = { applyScopedEffect("Applied True Peak Limiter (-1 dB)") { StudioAudioProcessor.applyTruePeakLimiter(it, -1.0f) } },
                                    modifier = Modifier.height(48.dp).testTag("btn_fx_limiter")
                                        .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Apply True Peak Limiter minus 1 decibel" }
                                ) { Text("Peak Limiter", fontWeight = FontWeight.Bold) }
                                OutlinedButton(
                                    onClick = { applyScopedEffect("Boosted Gain +3 dB") { StudioAudioProcessor.applyGainDb(it, 3f, sampleRate = sampleRate) } },
                                    modifier = Modifier.height(48.dp).testTag("btn_fx_gain_up")
                                        .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Boost Gain plus 3 decibels" }
                                ) { Text("Gain +3 dB", fontWeight = FontWeight.Bold) }
                                OutlinedButton(
                                    onClick = { applyScopedEffect("Lowered Gain -3 dB") { StudioAudioProcessor.applyGainDb(it, -3f, sampleRate = sampleRate) } },
                                    modifier = Modifier.height(48.dp).testTag("btn_fx_gain_down")
                                        .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Lower Gain minus 3 decibels" }
                                ) { Text("Gain -3 dB", fontWeight = FontWeight.Bold) }
                                OutlinedButton(
                                    onClick = { applyScopedEffect("Applied Flanger effect") { StudioAudioProcessor.applyFlanger(it, sampleRate = sampleRate) } },
                                    modifier = Modifier.height(48.dp).testTag("btn_fx_flanger")
                                        .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Apply Quick Flanger effect" }
                                ) { Text("Flanger", fontWeight = FontWeight.Bold) }
                                OutlinedButton(
                                    onClick = { applyScopedEffect("Applied Chorus effect") { StudioAudioProcessor.applyChorus(it, sampleRate = sampleRate) } },
                                    modifier = Modifier.height(48.dp).testTag("btn_fx_chorus")
                                        .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Apply Quick Chorus effect" }
                                ) { Text("Chorus", fontWeight = FontWeight.Bold) }
                                OutlinedButton(
                                    onClick = { applyScopedEffect("Applied De-Click / De-Crackle") { StudioAudioProcessor.deClickDeCrackle(it) } },
                                    modifier = Modifier.height(48.dp).testTag("btn_fx_declick")
                                        .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Apply De-Click and De-Crackle repair" }
                                ) { Text("De-Click", fontWeight = FontWeight.Bold) }
                                OutlinedButton(
                                    onClick = { applyScopedEffect("Removed DC Offset") { StudioAudioProcessor.removeDcOffset(it) } },
                                    modifier = Modifier.height(48.dp).testTag("btn_fx_dc_offset")
                                        .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Remove DC Offset" }
                                ) { Text("DC Offset", fontWeight = FontWeight.Bold) }
                                OutlinedButton(
                                    onClick = { applyScopedEffect("Reversed Audio") { StudioAudioProcessor.reverseAudio(it) } },
                                    modifier = Modifier.height(48.dp).testTag("btn_fx_reverse")
                                        .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Reverse Audio backwards" }
                                ) { Text("Reverse", fontWeight = FontWeight.Bold) }
                                OutlinedButton(
                                    onClick = {
                                        val s = trimStartMs; val e = trimEndMs
                                        pushUndoAndApply("Applied Fade In", preserveSelection = isSubRangeSelected) {
                                            StudioAudioProcessor.fadeInSelection(it, s, e, sampleRate)
                                        }
                                    },
                                    modifier = Modifier.height(48.dp).testTag("btn_fx_fade_in")
                                        .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Apply smooth Fade In" }
                                ) { Text("Fade In", fontWeight = FontWeight.Bold) }
                                OutlinedButton(
                                    onClick = {
                                        val s = trimStartMs; val e = trimEndMs
                                        pushUndoAndApply("Applied Fade Out", preserveSelection = isSubRangeSelected) {
                                            StudioAudioProcessor.fadeOutSelection(it, s, e, sampleRate)
                                        }
                                    },
                                    modifier = Modifier.height(48.dp).testTag("btn_fx_fade_out")
                                        .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Apply smooth Fade Out" }
                                ) { Text("Fade Out", fontWeight = FontWeight.Bold) }
                                OutlinedButton(
                                    onClick = {
                                        showGainDialog = true
                                        AccessibilityHelper.announceAction(view, context, "Custom Gain dialog")
                                    },
                                    modifier = Modifier.height(48.dp).testTag("btn_fx_custom_gain")
                                        .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Custom Gain plus or minus decibels" }
                                ) { Text("Custom Gain ±dB", fontWeight = FontWeight.Bold) }
                                OutlinedButton(
                                    onClick = { applyScopedEffect("Normalized Loudness (-16 RMS)") { StudioAudioProcessor.normalizeRms(it, -16f) } },
                                    modifier = Modifier.height(48.dp).testTag("btn_fx_normalize_rms")
                                        .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Normalize RMS loudness to minus 16 decibels" }
                                ) { Text("Normalize RMS", fontWeight = FontWeight.Bold) }
                                OutlinedButton(
                                    onClick = { applyScopedEffect("Normalized Integrated Loudness (-16 LUFS)") { StudioAudioProcessor.normalizeLufs(it, -16f, sampleRate) } },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("btn_fx_normalize_lufs")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Normalize Loudness to minus 16 LUFS"
                                        }
                                ) { Text("Normalize -16 LUFS", fontWeight = FontWeight.Bold) }
                                OutlinedButton(
                                    onClick = { applyScopedEffect("Applied Dynamic Expander") { StudioAudioProcessor.applyExpander(it, -28f, 2.0f) } },
                                    modifier = Modifier.height(48.dp).testTag("btn_fx_expander")
                                        .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Apply Dynamic Expander" }
                                ) { Text("Expander", fontWeight = FontWeight.Bold) }
                                OutlinedButton(
                                    onClick = { applyScopedEffect("Applied 300 Hz High-Pass Rumble Filter") { StudioAudioProcessor.applyHighPassFilter(it, 300f, sampleRate) } },
                                    modifier = Modifier.height(48.dp).testTag("btn_fx_highpass")
                                        .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Apply 300 Hertz High-Pass Rumble Filter" }
                                ) { Text("High-Pass 300Hz", fontWeight = FontWeight.Bold) }
                                OutlinedButton(
                                    onClick = { applyScopedEffect("Applied 3000 Hz Low-Pass Warm Filter") { StudioAudioProcessor.applyLowPassFilter(it, 3000f, sampleRate) } },
                                    modifier = Modifier.height(48.dp).testTag("btn_fx_lowpass")
                                        .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Apply 3 kilohertz Low-Pass Warm Filter" }
                                ) { Text("Low-Pass 3kHz", fontWeight = FontWeight.Bold) }
                                OutlinedButton(
                                    onClick = { applyScopedEffect("Applied Radio / Telephone Band-Pass") { StudioAudioProcessor.applyBandPassFilter(it, 1800f, 3000f, sampleRate) } },
                                    modifier = Modifier.height(48.dp).testTag("btn_fx_bandpass")
                                        .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Apply Band-Pass Voice filter" }
                                ) { Text("Band-Pass Voice", fontWeight = FontWeight.Bold) }
                                OutlinedButton(
                                    onClick = { applyScopedEffect("Applied Mechanize Robot Voice") { StudioAudioProcessor.applyMechanize(it, 120f, 0.85f, sampleRate) } },
                                    modifier = Modifier.height(48.dp).testTag("btn_fx_mechanize")
                                        .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Apply Mechanize Robot Voice effect" }
                                ) { Text("Mechanize Robot", fontWeight = FontWeight.Bold) }
                            }

                            HorizontalDivider()

                            Text("Effects & Studio Pro Rack Buttons", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val rackButtons = buildList<Pair<String?, String>> {
                                    add(null to "All Effects")
                                    add("denoise" to "Adaptive De-Noise")
                                    add("eq" to "EQ Presets")
                                    add("echo" to "Echo (Delay)")
                                    add("reverb" to "Reverb (Acoustic Space)")
                                    add("compressor" to "Dynamics Compressor")
                                    add("peak_limiter" to "Peak Limiter (Anti-Clip)")
                                    add("flanger" to "Flanger")
                                    add("chorus" to "Chorus (Multi-Voice)")
                                    add("distortion" to "Overdrive & Distortion")
                                    add("eq7band" to "7-Band Graphic EQ")
                                    add("pitch_polarity" to "Pitch & Polarity")
                                    add("pro_suite" to "Time Stretch, Pitch & Pro DSP")
                                    add("pro_channels" to "Channels, Pan & Stereo")
                                    add("pro_filter" to "Parametric EQ & Filters")
                                    add("pro_volume" to "Volume Shaping & Loudness")
                                    StudioDspEffectType.entries.forEach { effect ->
                                        add("dsp_${effect.id}" to effect.titleEn)
                                    }
                                    add("pro_chains" to "Mastering Presets & Chain")
                                }
                                rackButtons.forEach { (key, title) ->
                                    val selected = focusedEffectPanel == key
                                    val tag = "btn_fx_tab_${key ?: "all"}"
                                    if (selected) {
                                        Button(
                                            onClick = {
                                                focusedEffectPanel = null
                                                AccessibilityHelper.announceSelection(view, "Effect Panel", "All Effects")
                                            },
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag(tag)
                                                .semantics(mergeDescendants = true) {
                                                    role = Role.Button
                                                    stateDescription = "Selected"
                                                    contentDescription = "$title effect panel"
                                                }
                                        ) { Text(title, fontWeight = FontWeight.Bold) }
                                    } else {
                                        OutlinedButton(
                                            onClick = {
                                                focusedEffectPanel = key
                                                when (key) {
                                                    "pro_suite" -> fxProCategoryIndex = 0
                                                    "pro_channels" -> fxProCategoryIndex = 1
                                                    "pro_filter" -> fxProCategoryIndex = 2
                                                    "pro_volume" -> fxProCategoryIndex = 3
                                                }
                                                AccessibilityHelper.announceSelection(view, "Effect Panel", title)
                                            },
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag(tag)
                                                .semantics(mergeDescendants = true) {
                                                    role = Role.Button
                                                    stateDescription = "Not selected"
                                                    contentDescription = "$title effect panel"
                                                }
                                        ) { Text(title, fontWeight = FontWeight.SemiBold) }
                                    }
                                }
                            }
                        }
                    }

                    // 2. Adaptive De-Noise Card
                    if (focusedEffectPanel == null || focusedEffectPanel == "denoise") {
                        Card(
                            modifier = Modifier.fillMaxWidth().testTag("card_fx_denoise"),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                AdaptiveNoiseReductionPanel(
                                    params = denoiseParams,
                                    onParamsChange = { next ->
                                        denoiseParams = next
                                        liveDenoiseArmed = true
                                        playerManager.setRealtimeDenoiseParams(next)
                                        playerManager.setRealtimeDenoiseEnabled(true)
                                    },
                                    learnedProfile = learnedNoiseProfile,
                                    isPlayingLivePreview = isPlaying && liveDenoiseArmed,
                                    onToggleLivePreview = {
                                        if (isPlaying) {
                                            playerManager.pause()
                                        } else {
                                            liveDenoiseArmed = true
                                            playerManager.setRealtimeDenoiseParams(denoiseParams)
                                            playerManager.setRealtimeNoiseProfile(learnedNoiseProfile)
                                            playerManager.setRealtimeDenoiseEnabled(true)
                                            playerManager.play(startFromMs = playerManager.currentPositionMs.value, endLimitMs = null)
                                        }
                                    },
                                    onLearnNoiseProfile = {
                                        val s = trimStartMs
                                        val e = trimEndMs
                                        if (e - s < 120L) {
                                            Toast.makeText(context, "Mark a 0.2s–4s fan or noise-only gap using Trim Start/End first.", Toast.LENGTH_SHORT).show()
                                        } else {
                                            val snippet = StudioAudioProcessor.cropToSelection(workingPcm, s, e, sampleRate)
                                            val profile = AdaptiveSpectralDenoiser.captureNoiseProfile(snippet, sampleRate, denoiseParams.fftSize)
                                            if (profile != null) {
                                                learnedNoiseProfile = profile
                                                liveDenoiseArmed = true
                                                playerManager.setRealtimeNoiseProfile(profile)
                                                playerManager.setRealtimeDenoiseEnabled(true)
                                                val msg = "Learned noise profile (${"%.1f".format(profile.durationMs / 1000f)}s): ${profile.bandSummary}"
                                                AccessibilityHelper.announceForAccessibility(context, msg)
                                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    },
                                    onClearNoiseProfile = {
                                        learnedNoiseProfile = null
                                        liveDenoiseArmed = true
                                        playerManager.setRealtimeNoiseProfile(null)
                                        playerManager.setRealtimeDenoiseEnabled(true)
                                        AccessibilityHelper.announceForAccessibility(context, "Switched to Auto Adaptive live noise tracking")
                                    },
                                    onApplyOfflineClean = {
                                        val applied = denoiseParams.copy(bypass = false).clamped()
                                        val profile = learnedNoiseProfile
                                        denoiseParams = applied
                                        liveDenoiseArmed = false
                                        playerManager.setRealtimeDenoiseEnabled(false)
                                        editSettings = editSettings.copy(
                                            noiseReductionEnabled = true,
                                            noiseThresholdDb = applied.thresholdDb,
                                            noiseReductionDb = applied.reductionDb,
                                            noiseSmoothing = applied.smoothing,
                                            noiseVoiceFocus = applied.voiceDialogueFocus,
                                            noiseBypass = false,
                                            noiseFftSize = applied.fftSize
                                        )
                                         applyScopedEffect("Applied Studio Adaptive De-Noise") { region ->
                                             AdaptiveSpectralDenoiser.processOffline(
                                                 samples = region,
                                                 sampleRate = sampleRate,
                                                 channels = 1,
                                                 params = applied,
                                                 noiseProfile = profile
                                             )
                                         }
                                    }
                                )
                            }
                        }
                    }

                    // 3. EQ Presets Separate Card
                    if (focusedEffectPanel == null || focusedEffectPanel == "eq") {
                        Card(
                            modifier = Modifier.fillMaxWidth().testTag("card_fx_eq"),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "EQ Presets",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Black,
                                        modifier = Modifier.weight(1f)
                                    )
                                    FeatureGuideButton(
                                        featureTitle = "EQ Presets",
                                        onClick = { activeWorkspaceGuideTopic = FeatureGuideTopic.AUDIO_EQ_PRESETS },
                                        testTag = "btn_feature_guide_eq_presets"
                                    )
                                }
                                EffectPresetDropdown(
                                    effectId = "eq_presets",
                                    effectTitle = "EQ Presets",
                                    currentValues = selectedEq,
                                    presets = EqPreset.values().filter { it != EqPreset.NORMAL }.map { p ->
                                        PanelPresetOption(
                                            id = p.name.lowercase(),
                                            label = p.displayName,
                                            summary = "Equalizer preset: ${p.displayName}",
                                            values = p
                                        )
                                    },
                                    defaultOption = PanelPresetOption(
                                        id = "normal",
                                        label = EqPreset.NORMAL.displayName,
                                        summary = "Flat normal response",
                                        values = EqPreset.NORMAL
                                    ),
                                    valuesEqual = { a, b -> a == b },
                                    onApplyPreset = { preset ->
                                        selectedEq = preset
                                        localModified = true
                                        AccessibilityHelper.announceForAccessibility(view, "Selected EQ preset ${preset.displayName}")
                                    }
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    EqPreset.values().forEach { preset ->
                                        val isEqSelected = selectedEq == preset
                                        val tag = "btn_fx_eq_${preset.name.lowercase()}"
                                        if (isEqSelected) {
                                            Button(
                                                onClick = {
                                                    selectedEq = preset
                                                    localModified = true
                                                    AccessibilityHelper.announceSelection(view, "EQ preset", preset.displayName)
                                                },
                                                modifier = Modifier
                                                    .height(48.dp)
                                                    .testTag(tag)
                                                    .semantics(mergeDescendants = true) {
                                                        role = Role.Button
                                                        stateDescription = "Selected"
                                                        contentDescription = "EQ preset ${preset.displayName}, selected"
                                                    }
                                            ) { Text(preset.displayName, fontWeight = FontWeight.Bold) }
                                        } else {
                                            OutlinedButton(
                                                onClick = {
                                                    selectedEq = preset
                                                    localModified = true
                                                    AccessibilityHelper.announceSelection(view, "EQ preset", preset.displayName)
                                                },
                                                modifier = Modifier
                                                    .height(48.dp)
                                                    .testTag(tag)
                                                    .semantics(mergeDescendants = true) {
                                                        role = Role.Button
                                                        stateDescription = "Not selected"
                                                        contentDescription = "Select EQ preset ${preset.displayName}"
                                                    }
                                            ) { Text(preset.displayName, fontWeight = FontWeight.SemiBold) }
                                        }
                                    }
                                }
                                Button(
                                    onClick = {
                                        val eqOnlySettings = AudioEditSettings(eqPreset = selectedEq)
                                        editSettings = editSettings.copy(eqPreset = selectedEq)
                                        AccessibilityHelper.announceAction(view, context, "Applying ${selectedEq.displayName} EQ", VibrationType.CLICK)
                                        applyScopedEffect("Applied EQ: ${selectedEq.displayName}") { region ->
                                            audioProcessor.processPcm(region, eqOnlySettings, sampleRate)
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("btn_apply_eq_only")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Apply selected EQ preset ${selectedEq.displayName}"
                                        }
                                ) {
                                    Text("Apply Selected EQ (${selectedEq.displayName})", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    // 4. Echo (Delay) Separate Card
                    if (focusedEffectPanel == null || focusedEffectPanel == "echo") {
                        Card(
                            modifier = Modifier.fillMaxWidth().testTag("card_fx_echo"),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "Echo (Delay)",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Black,
                                        modifier = Modifier.weight(1f)
                                    )
                                    FeatureGuideButton(
                                        featureTitle = "Echo (Delay)",
                                        onClick = { activeWorkspaceGuideTopic = FeatureGuideTopic.AUDIO_EFFECT_ECHO },
                                        testTag = "btn_feature_guide_workspace_echo"
                                    )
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
                                        echoEnabled = true
                                        echoDelayMs = preset.delayMs
                                        echoFeedback = preset.feedback
                                        echoMix = preset.mix
                                    }
                                )
                                AccessibleEffectSlider(
                                    title = "Echo Delay Time",
                                    value = echoDelayMs.toFloat(),
                                    onValueChange = { echoEnabled = true; echoDelayMs = it.toLong() },
                                    valueRange = 50f..800f,
                                    step = 25f,
                                    displayValue = "$echoDelayMs ms",
                                    spokenDescription = "$echoDelayMs milliseconds echo delay",
                                    testTag = "slider_fx_echo_delay"
                                )
                                AccessibleEffectSlider(
                                    title = "Echo Feedback Repeat",
                                    value = echoFeedback,
                                    onValueChange = { echoEnabled = true; echoFeedback = it },
                                    valueRange = 0.1f..0.85f,
                                    step = 0.05f,
                                    displayValue = "${(echoFeedback * 100).toInt()}%",
                                    spokenDescription = "${(echoFeedback * 100).toInt()} percent feedback",
                                    testTag = "slider_fx_echo_feedback"
                                )
                                AccessibleEffectSlider(
                                    title = "Echo Mix",
                                    value = echoMix,
                                    onValueChange = { echoEnabled = it > 0.05f; echoMix = it },
                                    valueRange = 0f..0.9f,
                                    step = 0.05f,
                                    displayValue = "${(echoMix * 100).toInt()}%",
                                    spokenDescription = "Echo mix ${(echoMix * 100).toInt()} percent",
                                    testTag = "slider_fx_echo"
                                )
                                Button(
                                    onClick = {
                                        val echoAmt = echoMix.coerceAtLeast(0.15f)
                                        echoMix = echoAmt
                                        echoEnabled = true
                                        editSettings = editSettings.copy(
                                            echoEnabled = true,
                                            echoDelayMs = echoDelayMs,
                                            echoFeedback = echoFeedback,
                                            echoMix = echoAmt
                                        )
                                        AccessibilityHelper.announceAction(view, context, "Applying echo effect at ${(echoAmt * 100).toInt()} percent", VibrationType.CLICK)
                                        applyScopedEffect("Applied Echo (${(echoAmt * 100).toInt()}%)") { region ->
                                            audioProcessor.processPcm(
                                                region,
                                                AudioEditSettings(
                                                    echoEnabled = true,
                                                    echoDelayMs = echoDelayMs,
                                                    echoFeedback = echoFeedback,
                                                    echoMix = echoAmt
                                                ),
                                                sampleRate
                                            )
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("btn_apply_echo_only")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Apply Echo at ${(echoMix * 100).toInt()} percent"
                                        }
                                ) {
                                    Text("Apply Echo (${(echoMix * 100).toInt()}%)", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    // 5. Reverb (Acoustic Space) Separate Card
                    if (focusedEffectPanel == null || focusedEffectPanel == "reverb") {
                        Card(
                            modifier = Modifier.fillMaxWidth().testTag("card_fx_reverb"),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "Reverb (Acoustic Space)",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Black,
                                        modifier = Modifier.weight(1f)
                                    )
                                    FeatureGuideButton(
                                        featureTitle = "Reverb (Acoustic Space)",
                                        onClick = { activeWorkspaceGuideTopic = FeatureGuideTopic.AUDIO_EFFECT_REVERB },
                                        testTag = "btn_feature_guide_workspace_reverb"
                                    )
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
                                        reverbEnabled = true
                                        reverbRoomSize = preset.roomSize
                                        reverbDamping = preset.damping
                                        reverbMix = preset.mix
                                    }
                                )
                                AccessibleEffectSlider(
                                    title = "Room Size / Space",
                                    value = reverbRoomSize,
                                    onValueChange = { reverbEnabled = true; reverbRoomSize = it },
                                    valueRange = 0.1f..0.95f,
                                    step = 0.05f,
                                    displayValue = "${(reverbRoomSize * 100).toInt()}%",
                                    spokenDescription = "${(reverbRoomSize * 100).toInt()} percent room size",
                                    testTag = "slider_fx_reverb_room"
                                )
                                AccessibleEffectSlider(
                                    title = "Reverb Damping",
                                    value = reverbDamping,
                                    onValueChange = { reverbEnabled = true; reverbDamping = it },
                                    valueRange = 0.1f..0.8f,
                                    step = 0.05f,
                                    displayValue = "${(reverbDamping * 100).toInt()}%",
                                    spokenDescription = "${(reverbDamping * 100).toInt()} percent damping",
                                    testTag = "slider_fx_reverb_damping"
                                )
                                AccessibleEffectSlider(
                                    title = "Reverb Mix",
                                    value = reverbMix,
                                    onValueChange = { reverbEnabled = it > 0.05f; reverbMix = it },
                                    valueRange = 0f..0.9f,
                                    step = 0.05f,
                                    displayValue = "${(reverbMix * 100).toInt()}%",
                                    spokenDescription = "Reverb mix ${(reverbMix * 100).toInt()} percent",
                                    testTag = "slider_fx_reverb"
                                )
                                Button(
                                    onClick = {
                                        val revAmt = reverbMix.coerceAtLeast(0.15f)
                                        reverbMix = revAmt
                                        reverbEnabled = true
                                        editSettings = editSettings.copy(
                                            reverbEnabled = true,
                                            reverbRoomSize = reverbRoomSize,
                                            reverbDamping = reverbDamping,
                                            reverbMix = revAmt
                                        )
                                        AccessibilityHelper.announceAction(view, context, "Applying reverb effect at ${(revAmt * 100).toInt()} percent", VibrationType.CLICK)
                                        applyScopedEffect("Applied Reverb (${(revAmt * 100).toInt()}%)") { region ->
                                            audioProcessor.processPcm(
                                                region,
                                                AudioEditSettings(
                                                    reverbEnabled = true,
                                                    reverbRoomSize = reverbRoomSize,
                                                    reverbDamping = reverbDamping,
                                                    reverbMix = revAmt
                                                ),
                                                sampleRate
                                            )
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("btn_apply_reverb_only")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Apply Reverb at ${(reverbMix * 100).toInt()} percent"
                                        }
                                ) {
                                    Text("Apply Reverb (${(reverbMix * 100).toInt()}%)", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    // 6. Individual Studio Pro Rack Cards (Focused by individual buttons)
                    when (focusedEffectPanel) {
                        "compressor" -> CompressorEffectCard(
                            settings = studioFxSettings,
                            onSettingsChanged = { studioFxSettings = it; localModified = true },
                            alwaysExpanded = true,
                            onApplySingleEffect = {
                                val nextFx = studioFxSettings.copy(compressorEnabled = true)
                                studioFxSettings = nextFx
                                editSettings = editSettings.copy(studioFx = nextFx)
                                val isolated = StudioFxSettings(
                                    compressorEnabled = true,
                                    compressorThresholdDb = nextFx.compressorThresholdDb,
                                    compressorRatio = nextFx.compressorRatio,
                                    compressorMakeupGainDb = nextFx.compressorMakeupGainDb
                                )
                                applyScopedEffect("Applied Dynamics Compressor") { region ->
                                    StudioAudioProcessor.applyStudioRack(region, isolated, sampleRate)
                                }
                            }
                        )
                        "peak_limiter" -> PeakLimiterEffectCard(
                            settings = studioFxSettings,
                            onSettingsChanged = { studioFxSettings = it; localModified = true },
                            alwaysExpanded = true,
                            onApplySingleEffect = {
                                val nextFx = studioFxSettings.copy(peakLimiterEnabled = true)
                                studioFxSettings = nextFx
                                editSettings = editSettings.copy(studioFx = nextFx)
                                val isolated = StudioFxSettings(
                                    peakLimiterEnabled = true,
                                    peakLimiterCeilingDb = nextFx.peakLimiterCeilingDb
                                )
                                applyScopedEffect("Applied Peak Limiter (${"%.1f".format(nextFx.peakLimiterCeilingDb)} dBFS)") { region ->
                                    StudioAudioProcessor.applyStudioRack(region, isolated, sampleRate)
                                }
                            }
                        )
                        "flanger" -> FlangerEffectCard(
                            settings = studioFxSettings,
                            onSettingsChanged = { studioFxSettings = it; localModified = true },
                            alwaysExpanded = true,
                            onApplySingleEffect = {
                                val nextFx = studioFxSettings.copy(flangerEnabled = true)
                                studioFxSettings = nextFx
                                editSettings = editSettings.copy(studioFx = nextFx)
                                val isolated = StudioFxSettings(
                                    flangerEnabled = true,
                                    flangerRateHz = nextFx.flangerRateHz,
                                    flangerDepthMs = nextFx.flangerDepthMs,
                                    flangerFeedback = nextFx.flangerFeedback,
                                    flangerMix = nextFx.flangerMix
                                )
                                applyScopedEffect("Applied Flanger") { region ->
                                    StudioAudioProcessor.applyStudioRack(region, isolated, sampleRate)
                                }
                            }
                        )
                        "chorus" -> ChorusEffectCard(
                            settings = studioFxSettings,
                            onSettingsChanged = { studioFxSettings = it; localModified = true },
                            alwaysExpanded = true,
                            onApplySingleEffect = {
                                val nextFx = studioFxSettings.copy(chorusEnabled = true)
                                studioFxSettings = nextFx
                                editSettings = editSettings.copy(studioFx = nextFx)
                                val isolated = StudioFxSettings(
                                    chorusEnabled = true,
                                    chorusRateHz = nextFx.chorusRateHz,
                                    chorusDepthMs = nextFx.chorusDepthMs,
                                    chorusMix = nextFx.chorusMix
                                )
                                applyScopedEffect("Applied Chorus (Multi-Voice)") { region ->
                                    StudioAudioProcessor.applyStudioRack(region, isolated, sampleRate)
                                }
                            }
                        )
                        "distortion" -> DistortionEffectCard(
                            settings = studioFxSettings,
                            onSettingsChanged = { studioFxSettings = it; localModified = true },
                            alwaysExpanded = true,
                            onApplySingleEffect = {
                                val nextFx = studioFxSettings.copy(distortionEnabled = true)
                                studioFxSettings = nextFx
                                editSettings = editSettings.copy(studioFx = nextFx)
                                val isolated = StudioFxSettings(
                                    distortionEnabled = true,
                                    distortionDrive = nextFx.distortionDrive,
                                    distortionTone = nextFx.distortionTone
                                )
                                applyScopedEffect("Applied Overdrive & Distortion") { region ->
                                    StudioAudioProcessor.applyStudioRack(region, isolated, sampleRate)
                                }
                            }
                        )
                        "eq7band" -> Eq7BandEffectCard(
                            settings = studioFxSettings,
                            onSettingsChanged = { studioFxSettings = it; localModified = true },
                            alwaysExpanded = true,
                            onApplySingleEffect = {
                                val nextFx = studioFxSettings.copy(eq7BandEnabled = true)
                                studioFxSettings = nextFx
                                editSettings = editSettings.copy(studioFx = nextFx)
                                val isolated = StudioFxSettings(
                                    eq7BandEnabled = true,
                                    eqBand60Hz = nextFx.eqBand60Hz,
                                    eqBand150Hz = nextFx.eqBand150Hz,
                                    eqBand400Hz = nextFx.eqBand400Hz,
                                    eqBand1kHz = nextFx.eqBand1kHz,
                                    eqBand2_5kHz = nextFx.eqBand2_5kHz,
                                    eqBand6kHz = nextFx.eqBand6kHz,
                                    eqBand15kHz = nextFx.eqBand15kHz
                                )
                                applyScopedEffect("Applied 7-Band Graphic EQ") { region ->
                                    StudioAudioProcessor.applyStudioRack(region, isolated, sampleRate)
                                }
                            }
                        )
                        "pitch_polarity" -> PitchPolarityEffectCard(
                            settings = studioFxSettings,
                            onSettingsChanged = { studioFxSettings = it; localModified = true },
                            onApplySingleEffect = {
                                editSettings = editSettings.copy(studioFx = studioFxSettings)
                                val isolated = StudioFxSettings(
                                    pitchShiftSemitones = studioFxSettings.pitchShiftSemitones,
                                    invertPhase = studioFxSettings.invertPhase
                                )
                                applyScopedEffect("Applied Pitch Shifter & Polarity") { region ->
                                    StudioAudioProcessor.applyStudioRack(region, isolated, sampleRate)
                                }
                            }
                        )
                    }

                    val activeAudioEffects = buildList {
                        if (selectedEq != EqPreset.NORMAL) {
                            add(ActiveEffectChipData("eq", "EQ: ${selectedEq.name}"))
                        }
                        if (denoiseParams.reductionDb >= 0.5f && liveDenoiseArmed) {
                            add(ActiveEffectChipData("denoise", "De-Noise", "${denoiseParams.reductionDb.toInt()} dB"))
                        }
                        if (echoEnabled || echoMix > 0.05f) {
                            add(ActiveEffectChipData("echo", "Echo", "${echoDelayMs}ms"))
                        }
                        if (reverbEnabled || reverbMix > 0.05f) {
                            add(ActiveEffectChipData("reverb", "Reverb", "${(reverbMix * 100).toInt()}%"))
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
                                    liveDenoiseArmed = false
                                    playerManager.setRealtimeDenoiseEnabled(false)
                                    denoiseParams = denoiseParams.copy(reductionDb = 0f, bypass = true)
                                }
                                "echo" -> {
                                    echoEnabled = false
                                    echoMix = 0f
                                }
                                "reverb" -> {
                                    reverbEnabled = false
                                    reverbMix = 0f
                                }
                                "compressor" -> studioFxSettings = studioFxSettings.copy(compressorEnabled = false)
                                "peak_limiter" -> studioFxSettings = studioFxSettings.copy(peakLimiterEnabled = false)
                                "flanger" -> studioFxSettings = studioFxSettings.copy(flangerEnabled = false)
                                "chorus" -> studioFxSettings = studioFxSettings.copy(chorusEnabled = false)
                                "distortion" -> studioFxSettings = studioFxSettings.copy(distortionEnabled = false)
                                "eq7band" -> studioFxSettings = studioFxSettings.copy(eq7BandEnabled = false)
                                "pitch_polarity" -> studioFxSettings = studioFxSettings.copy(pitchShiftSemitones = 0, invertPhase = false)
                            }
                            localModified = true
                            AccessibilityHelper.announceForAccessibility(context, "Removed ${chip.label}")
                        }
                    )

                    if (focusedEffectPanel == null || focusedEffectPanel in setOf("pro_suite", "pro_channels", "pro_filter", "pro_volume")) {
                        AccessibleProSuiteSection(
                            selectedCategoryIndex = fxProCategoryIndex,
                            onSelectCategoryIndex = { idx ->
                                fxProCategoryIndex = idx
                                if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.TICK)
                            },
                            hasClipboard = clipboardPcm != null && clipboardPcm!!.isNotEmpty(),
                            trimStartMs = trimStartMs,
                            trimEndMs = trimEndMs,
                            currentPositionMs = playerManager.currentPositionMs.value,
                            currentSampleRate = sampleRate,
                            currentPlaybackRate = livePlaybackRate,
                            clipboardPcm = clipboardPcm,
                            onApplyPcmTransform = { msg, fn ->
                                pushUndoAndApply(msg, preserveSelection = isSubRangeSelected, transform = fn)
                            },
                            onSetSampleRate = { sr -> playerManager.setWorkingSampleRate(sr) },
                            onSetPlaybackRate = { rate -> playerManager.setPlaybackRate(rate) },
                            onOpenEchoReverbTab = { focusedEffectPanel = "echo" },
                            onOpenNoiseTab = { focusedEffectPanel = "denoise" },
                            onOpenEqTab = { focusedEffectPanel = "eq" },
                            onOpenGainDialog = { showGainDialog = true },
                            onApplyEcho = {
                                applyScopedEffect("Applied Echo (${echoDelayMs}ms)") { region ->
                                    audioProcessor.applyEcho(region, echoDelayMs, echoFeedback, echoMix)
                                }
                            },
                            onApplyReverb = {
                                applyScopedEffect("Applied Acoustic Reverb") { region ->
                                    audioProcessor.applyReverb(region, reverbRoomSize, reverbDamping, reverbMix)
                                }
                            },
                            onApplyNoiseGate = {
                                applyScopedEffect("Applied Noise Gate") { region ->
                                    audioProcessor.applyNoiseGate(region, 0.08f)
                                }
                            },
                            onApplyNoiseReduction = {
                                val applied = denoiseParams.copy(bypass = false).clamped()
                                val profile = learnedNoiseProfile
                                liveDenoiseArmed = false
                                playerManager.setRealtimeDenoiseEnabled(false)
                                applyScopedEffect("Applied Studio Adaptive De-Noise") { region ->
                                    AdaptiveSpectralDenoiser.processOffline(
                                        samples = region,
                                        sampleRate = sampleRate,
                                        channels = 1,
                                        params = applied,
                                        noiseProfile = profile
                                    )
                                }
                            },
                            onApplyEqualizer = {
                                applyScopedEffect("Applied EQ (${selectedEq.name})") { region ->
                                    audioProcessor.processPcm(region, editSettings.copy(eqPreset = selectedEq), sampleRate)
                                }
                            }
                        )
                    }

                    val focusedDspEffect = StudioDspEffectType.entries.firstOrNull { "dsp_${it.id}" == focusedEffectPanel }
                    if (focusedEffectPanel == null || focusedDspEffect != null || focusedEffectPanel == "pro_chains") {
                        StudioMasteringDspRackCard(
                            sampleRate = sampleRate,
                            focusedEffect = focusedDspEffect,
                            showChainBuilderOnly = focusedEffectPanel == "pro_chains",
                            externalConfig = dspConfig,
                            onExternalConfigChange = { dspConfig = it },
                            externalChain = dspEffectChain,
                            onApplyDspTransform = { msg, fn ->
                                liveDenoiseArmed = false
                                playerManager.setRealtimeDenoiseEnabled(false)
                                applyScopedEffect(msg, fn)
                            },
                            onAuditionDspTransform = { msg, fn ->
                                if (workingPcm.isEmpty()) {
                                    AccessibilityHelper.announceAction(view, context, "Track is empty")
                                    Toast.makeText(context, "Track is empty.", Toast.LENGTH_SHORT).show()
                                } else {
                                    liveDenoiseArmed = false
                                    playerManager.setRealtimeDenoiseEnabled(false)
                                    val s = targetStartSnap
                                    val e = targetEndSnap
                                    scope.launch {
                                        try {
                                            playerManager.stop()
                                            val preview = withContext(Dispatchers.Default) {
                                                StudioAudioProcessor.applyToSelectionRange(workingPcm, s, e, sampleRate, fadeMs = 8, fn)
                                            }
                                            playerManager.loadPcmData(preview, sampleRate)
                                            if (isSubRangeSelected) {
                                                playerManager.play(startFromMs = s, endLimitMs = e)
                                            } else {
                                                playerManager.play()
                                            }
                                            AccessibilityHelper.announceAction(view, context, msg, VibrationType.CLICK)
                                        } catch (t: Throwable) {
                                            if (t is CancellationException) throw t
                                            Toast.makeText(
                                                context,
                                                "Preview error: ${t.localizedMessage ?: "Audio processing failed"}",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                }
                            }
                        )
                    }

                    // Audition Preview (non-destructive audition using current settings)
                    OutlinedButton(
                        onClick = {
                            if (workingPcm.isEmpty()) {
                                AccessibilityHelper.announceAction(view, context, "Track is empty")
                                Toast.makeText(context, "Track is empty.", Toast.LENGTH_SHORT).show()
                                return@OutlinedButton
                            }
                            liveDenoiseArmed = false
                            playerManager.setRealtimeDenoiseEnabled(false)
                            val previewSettings = editSettings.copy(
                                eqPreset = selectedEq,
                                echoEnabled = echoEnabled || echoMix > 0.05f,
                                echoDelayMs = echoDelayMs,
                                echoFeedback = echoFeedback,
                                echoMix = echoMix,
                                reverbEnabled = reverbEnabled || reverbMix > 0.05f,
                                reverbRoomSize = reverbRoomSize,
                                reverbDamping = reverbDamping,
                                reverbMix = reverbMix,
                                studioFx = studioFxSettings
                            )
                            scope.launch {
                                try {
                                    playerManager.stop()
                                    val s = targetStartSnap
                                    val e = targetEndSnap
                                    val preview = withContext(Dispatchers.Default) {
                                        StudioAudioProcessor.applyToSelectionRange(workingPcm, s, e, sampleRate, fadeMs = 8) { region ->
                                            audioProcessor.processPcm(region, previewSettings, sampleRate)
                                        }
                                    }
                                    playerManager.loadPcmData(preview, sampleRate)
                                    if (isSubRangeSelected) {
                                        playerManager.play(startFromMs = s, endLimitMs = e)
                                    } else {
                                        playerManager.play()
                                    }
                                    AccessibilityHelper.announceAction(view, context, "Playing effects audition preview", VibrationType.CLICK)
                                } catch (t: Throwable) {
                                    if (t is CancellationException) throw t
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("btn_workspace_audition_fx")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Audition effects preview on current track"
                            }
                    ) {
                        Icon(Icons.Default.Hearing, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Audition Effects Preview", fontWeight = FontWeight.Bold)
                    }

                    if (focusedEffectPanel == null) {
                        Button(
                            onClick = {
                                val activeDenoise = denoiseParams.copy(bypass = false).clamped()
                                val profile = learnedNoiseProfile
                                liveDenoiseArmed = false
                                playerManager.setRealtimeDenoiseEnabled(false)
                                val newSettings = editSettings.copy(
                                    eqPreset = selectedEq,
                                    noiseReductionEnabled = activeDenoise.reductionDb >= 0.5f,
                                    noiseThresholdDb = activeDenoise.thresholdDb,
                                    noiseReductionDb = activeDenoise.reductionDb,
                                    noiseSmoothing = activeDenoise.smoothing,
                                    noiseVoiceFocus = activeDenoise.voiceDialogueFocus,
                                    noiseBypass = false,
                                    noiseFftSize = activeDenoise.fftSize,
                                    echoEnabled = echoEnabled || echoMix > 0.05f,
                                    echoDelayMs = echoDelayMs,
                                    echoFeedback = echoFeedback,
                                    echoMix = echoMix,
                                    reverbEnabled = reverbEnabled || reverbMix > 0.05f,
                                    reverbRoomSize = reverbRoomSize,
                                    reverbDamping = reverbDamping,
                                    reverbMix = reverbMix,
                                    studioFx = studioFxSettings
                                )
                                editSettings = newSettings
                                AccessibilityHelper.announceAction(view, context, "Applying studio effects chain to track", VibrationType.CLICK)
                                applyScopedEffect("Applied Studio Effects Chain") { region ->
                                    val nrDone = if (newSettings.noiseReductionEnabled) {
                                        AdaptiveSpectralDenoiser.processOffline(
                                            samples = region,
                                            sampleRate = sampleRate,
                                            channels = 1,
                                            params = activeDenoise,
                                            noiseProfile = profile
                                        )
                                    } else {
                                        region
                                    }
                                    audioProcessor.processPcm(nrDone, newSettings.copy(noiseReductionEnabled = false), sampleRate)
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("btn_workspace_apply_fx")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Apply all configured effects to track"
                                }
                        ) {
                            Icon(Icons.Default.GraphicEq, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Apply Effects to Track", fontWeight = FontWeight.Bold)
                        }
                    }

                    run {
                        val snapEq = selectedEq
                        val snapDenoise = denoiseParams.copy(bypass = false).clamped()
                        val snapProfile = learnedNoiseProfile
                        val snapStart = targetStartSnap
                        val snapEnd = targetEndSnap
                        val snapSettings = editSettings.copy(
                            eqPreset = snapEq,
                            noiseReductionEnabled = snapDenoise.reductionDb >= 0.5f && editSettings.noiseReductionEnabled,
                            noiseThresholdDb = snapDenoise.thresholdDb,
                            noiseReductionDb = snapDenoise.reductionDb,
                            noiseSmoothing = snapDenoise.smoothing,
                            noiseVoiceFocus = snapDenoise.voiceDialogueFocus,
                            noiseBypass = false,
                            noiseFftSize = snapDenoise.fftSize,
                            echoEnabled = echoEnabled || echoMix > 0.05f,
                            echoDelayMs = echoDelayMs,
                            echoFeedback = echoFeedback,
                            echoMix = echoMix,
                            reverbEnabled = reverbEnabled || reverbMix > 0.05f,
                            reverbRoomSize = reverbRoomSize,
                            reverbDamping = reverbDamping,
                            reverbMix = reverbMix,
                            studioFx = studioFxSettings
                        )
                        val hasPendingFx = snapEq != EqPreset.NORMAL ||
                            snapSettings.echoEnabled ||
                            snapSettings.reverbEnabled ||
                            snapSettings.noiseReductionEnabled ||
                            snapSettings.studioFx != StudioFxSettings()
                        pendingTransformHolder.provider = if (hasPendingFx) {
                            {
                                "Effects (${snapEq.displayName})" to { pcm, sr ->
                                    StudioAudioProcessor.applyToSelectionRange(pcm, snapStart, snapEnd, sr, fadeMs = 8) { region ->
                                        val nrDone = if (snapSettings.noiseReductionEnabled) {
                                            AdaptiveSpectralDenoiser.processOffline(
                                                samples = region,
                                                sampleRate = sr,
                                                channels = 1,
                                                params = snapDenoise,
                                                noiseProfile = snapProfile
                                            )
                                        } else {
                                            region
                                        }
                                        audioProcessor.processPcm(nrDone, snapSettings.copy(noiseReductionEnabled = false), sr)
                                    }
                                }
                            }
                        } else {
                            null
                        }
                    }
                }

                AudioFeatureTool.RECORD_VOICE -> {
                    val isRecording by recorderManager.isRecording.collectAsState()
                    val recDurMs by recorderManager.recordedDurationMs.collectAsState()
                    val recAmp by recorderManager.amplitude.collectAsState()
                    val isTooLoud by recorderManager.isTooLoudWarning.collectAsState()
                    val resolvedRecConfig by recorderManager.resolvedConfig.collectAsState()
                    var recordMode by remember(session.projectId, tool) { mutableStateOf("replace") }
                    var autoGain by remember {
                        mutableStateOf(recordingSettings?.recordingAutoGainEnabled ?: recorderManager.autoGainEnabled)
                    }
                    var micBufferSize by remember { mutableIntStateOf(recorderManager.bufferSizeOption) }
                    var micGain by remember {
                        mutableFloatStateOf(recordingSettings?.recordingInputGain ?: recorderManager.micGainVolume)
                    }
                    LaunchedEffect(recordingSettings) {
                        if (recordingSettings != null) {
                            recorderManager.applySettings(recordingSettings)
                            autoGain = recordingSettings.recordingAutoGainEnabled
                            micGain = StudioPreferences.normalizeInputGain(recordingSettings.recordingInputGain)
                        }
                    }

                    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                        if (granted) {
                            recorderManager.bufferSizeOption = micBufferSize
                            recorderManager.autoGainEnabled = autoGain
                            recorderManager.micGainVolume = micGain
                            recorderManager.startRecording(onSuccess = {}, onError = { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() })
                        } else {
                            Toast.makeText(context, "Microphone permission required.", Toast.LENGTH_SHORT).show()
                        }
                    }

                    fun startWorkspaceRecording(mode: String) {
                        recordMode = mode
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                            recorderManager.bufferSizeOption = micBufferSize
                            recorderManager.autoGainEnabled = autoGain
                            recorderManager.micGainVolume = micGain
                            recorderManager.startRecording(
                                onSuccess = {
                                    if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.HEAVY_CLICK)
                                    val msg = when (mode) {
                                        "append" -> "Append recording started"
                                        "punch_in" -> "Punch-In recording started over selection"
                                        else -> "Voice recording started"
                                    }
                                    AccessibilityHelper.announceForAccessibility(context, msg)
                                },
                                onError = { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
                            )
                        } else {
                            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    }

                    fun stopActiveWorkspaceRecording(): Boolean {
                        val recorded = recorderManager.stopRecording()
                        if (recorded != null && recorded.isNotEmpty()) {
                            val cleaned = StudioAudioProcessor.gentleCleanup(recorded)
                            pushUndoSnapshotSafely(workingPcm)
                            when {
                                recordMode == "punch_in" && workingPcm.isNotEmpty() && trimEndMs > trimStartMs -> {
                                    val sIdx = ((trimStartMs.toDouble() / 1000.0) * sampleRate).toInt().coerceIn(0, workingPcm.size)
                                    val eIdx = ((trimEndMs.toDouble() / 1000.0) * sampleRate).toInt().coerceIn(sIdx, workingPcm.size)
                                    val merged = ShortArray(sIdx + cleaned.size + (workingPcm.size - eIdx))
                                    System.arraycopy(workingPcm, 0, merged, 0, sIdx)
                                    System.arraycopy(cleaned, 0, merged, sIdx, cleaned.size)
                                    System.arraycopy(workingPcm, eIdx, merged, sIdx + cleaned.size, workingPcm.size - eIdx)
                                    workingPcm = merged
                                    AccessibilityHelper.announceAction(view, context, "Punch-in recording spliced into track", VibrationType.SUCCESS)
                                }
                                recordMode == "append" && workingPcm.isNotEmpty() -> {
                                    val combined = ShortArray(workingPcm.size + cleaned.size)
                                    System.arraycopy(workingPcm, 0, combined, 0, workingPcm.size)
                                    System.arraycopy(cleaned, 0, combined, workingPcm.size, cleaned.size)
                                    workingPcm = combined
                                    AccessibilityHelper.announceAction(view, context, "Appended recording to track end", VibrationType.SUCCESS)
                                }
                                else -> {
                                    workingPcm = cleaned
                                    workingTitle = "Voice Recording (${AccessibilityHelper.formatTimeVisual(recDurMs)})"
                                    AccessibilityHelper.announceAction(view, context, "Recorded new voice track cleanly", VibrationType.SUCCESS)
                                }
                            }
                            localModified = true
                            return true
                        } else {
                            AccessibilityHelper.announceAction(view, context, "Recording stopped", VibrationType.CLICK)
                            return false
                        }
                    }

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Voice Recording Studio",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.weight(1f)
                                )
                                FeatureGuideButton(
                                    featureTitle = "Voice Recording Studio",
                                    onClick = { activeWorkspaceGuideTopic = FeatureGuideTopic.AUDIO_VOICE_RECORDER },
                                    testTag = "btn_feature_guide_voice_recorder"
                                )
                            }
                            Text(
                                text = "Active Profile: ${resolvedRecConfig.summaryLabel()} • Input Gain ${(micGain * 100).toInt()}% • Buffer $micBufferSize",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("txt_workspace_rec_profile")
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .accessibleToggleRow(
                                        view = view,
                                        label = "Auto-Gain and Anti-Crackle",
                                        checked = autoGain
                                    ) { newVal ->
                                        autoGain = newVal
                                        recorderManager.autoGainEnabled = newVal
                                        if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.CLICK)
                                    },
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Auto-Gain & Anti-Crackle", fontWeight = FontWeight.Bold)
                                Switch(
                                    checked = autoGain,
                                    onCheckedChange = { newVal ->
                                        autoGain = newVal
                                        recorderManager.autoGainEnabled = newVal
                                        if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.CLICK)
                                        AccessibilityHelper.announceStateChange(view, "Auto-Gain and Anti-Crackle", newVal)
                                    },
                                    modifier = Modifier
                                        .testTag("switch_workspace_rec_auto_gain")
                                        .semantics {
                                            stateDescription = if (autoGain) "On" else "Off"
                                            contentDescription = "Auto-Gain & Anti-Crackle"
                                        }
                                )
                            }
                            if (isRecording) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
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
                                        progress = { recAmp },
                                        modifier = Modifier.weight(1f).height(8.dp),
                                        color = if (isTooLoud) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Button(
                                onClick = { startWorkspaceRecording("replace") },
                                enabled = !isRecording,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("btn_workspace_start_record")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = "Start new or replace voice recording"
                                        stateDescription = if (isRecording) "Recording in progress" else "Ready to record"
                                    }
                            ) {
                                Icon(Icons.Default.Mic, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Start Recording (New / Replace)", fontWeight = FontWeight.Bold)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { startWorkspaceRecording("append") },
                                    enabled = !isRecording,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_workspace_append_record")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Record and append to end of track"
                                        }
                                ) {
                                    Text("Append to End", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                                OutlinedButton(
                                    onClick = { startWorkspaceRecording("punch_in") },
                                    enabled = !isRecording,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_workspace_punch_in_record")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Record punch-in over selected range"
                                        }
                                ) {
                                    Text("Punch-In Range", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }

                            Button(
                                onClick = { stopActiveWorkspaceRecording() },
                                enabled = isRecording,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("btn_workspace_stop_record")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = if (isRecording) {
                                            when (recordMode) {
                                                "punch_in" -> "Stop Punch-In recording"
                                                "append" -> "Stop Append recording"
                                                else -> "Stop voice recording"
                                            }
                                        } else {
                                            "Stop Recording"
                                        }
                                        stateDescription = if (isRecording) {
                                            "Recording active, ${AccessibilityHelper.formatTimeVisual(recDurMs)}"
                                        } else {
                                            "Not currently recording"
                                        }
                                    },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError
                                )
                            ) {
                                Icon(Icons.Default.Stop, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (isRecording) {
                                        when (recordMode) {
                                            "punch_in" -> "Stop Punch-In (${AccessibilityHelper.formatTimeVisual(recDurMs)})"
                                            "append" -> "Stop Append (${AccessibilityHelper.formatTimeVisual(recDurMs)})"
                                            else -> "Stop Recording (${AccessibilityHelper.formatTimeVisual(recDurMs)})"
                                        }
                                    } else {
                                        "Stop Recording"
                                    },
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Button(
                                onClick = {
                                    if (isRecording) {
                                        stopActiveWorkspaceRecording()
                                    }
                                    if (workingPcm.isNotEmpty()) {
                                        AccessibilityHelper.announceAction(view, context, "Saving recording to project", VibrationType.SUCCESS)
                                        commitAndSave()
                                    } else {
                                        AccessibilityHelper.announceAction(view, context, "No recording captured yet", VibrationType.CLICK)
                                        Toast.makeText(context, "Record audio first before saving.", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                enabled = isRecording || workingPcm.isNotEmpty(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("btn_workspace_save_recording")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = "Save Recording"
                                        stateDescription = if (isRecording || workingPcm.isNotEmpty()) {
                                            "Ready to save recording"
                                        } else {
                                            "Record audio first"
                                        }
                                    },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                Icon(Icons.Default.Save, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Save Recording", fontWeight = FontWeight.Bold)
                            }

                            HorizontalDivider()

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    "Mic Buffer:",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.align(Alignment.CenterVertically)
                                )
                                listOf(1024, 2048, 4096).forEach { size ->
                                    val bufferSelected = micBufferSize == size
                                    FilterChip(
                                        selected = bufferSelected,
                                        onClick = {
                                            micBufferSize = size
                                            recorderManager.bufferSizeOption = size
                                            AccessibilityHelper.announceSelection(view, "Mic buffer", "$size samples")
                                        },
                                        label = { Text(if (size == 2048) "$size (Default)" else "$size", fontSize = 11.sp) },
                                        modifier = Modifier
                                            .testTag("chip_workspace_buffer_$size")
                                            .accessibleChipSemantics("Mic buffer $size samples", bufferSelected)
                                    )
                                }
                            }

                            AccessibleEffectSlider(
                                title = "Mic Input Gain",
                                value = micGain,
                                onValueChange = {
                                    micGain = it
                                    recorderManager.micGainVolume = it
                                },
                                valueRange = 0.2f..2.0f,
                                step = 0.1f,
                                displayValue = "${(micGain * 100).toInt()}%",
                                spokenDescription = "Microphone input gain ${(micGain * 100).toInt()} percent",
                                testTag = "slider_workspace_mic_gain"
                            )
                        }
                    }
                }

                AudioFeatureTool.MUSIC_REBALANCE -> {
                    var selectedStemMode by remember(session.projectId) { mutableStateOf(StemSeparationMode.FOUR_STEMS) }
                    var stemFiles by remember(session.projectId) { mutableStateOf<Map<String, File>>(emptyMap()) }
                    var stemProgress by remember { mutableFloatStateOf(0f) }

                    MusicRebalancePanel(
                        hasAudioLoaded = workingPcm.isNotEmpty(),
                        isProcessing = isApplyingTransform,
                        progress = stemProgress,
                        selectedStemMode = selectedStemMode,
                        onSelectStemMode = { selectedStemMode = it },
                        separatedStemNames = stemFiles.keys.toList(),
                        onPreviewRebalance = { vGain, bGain, pGain, oGain ->
                            if (workingPcm.isNotEmpty() && !isApplyingTransform) {
                                isApplyingTransform = true
                                stemProgress = 0.05f
                                scope.launch {
                                    try {
                                        playerManager.stop()
                                        val preview = withContext(Dispatchers.Default) {
                                            MusicRebalanceProcessor.rebalanceMix(
                                                samples = workingPcm,
                                                sampleRate = sampleRate,
                                                vocalsGain = vGain,
                                                bassGain = bGain,
                                                percussionGain = pGain,
                                                otherGain = oGain,
                                                isCancelled = { !isActive }
                                            ) { stemProgress = it }
                                        }
                                        playerManager.loadPcmData(preview, sampleRate)
                                        playerManager.play()
                                    } catch (t: Throwable) {
                                        if (t is CancellationException) throw t
                                        Toast.makeText(context, "Rebalance preview failed: ${t.localizedMessage ?: "Error"}", Toast.LENGTH_LONG).show()
                                    } finally {
                                        isApplyingTransform = false
                                    }
                                }
                            }
                        },
                        onApplyRebalance = { vGain, bGain, pGain, oGain ->
                            pushUndoAndApply("Applied Music Rebalance mix") { pcm ->
                                MusicRebalanceProcessor.rebalanceMix(pcm, sampleRate, vGain, bGain, pGain, oGain)
                            }
                        },
                        onSeparateStems = { mode ->
                            if (workingPcm.isNotEmpty() && !isApplyingTransform) {
                                isApplyingTransform = true
                                stemProgress = 0.02f
                                scope.launch {
                                    try {
                                        val stemsDir = File(context.cacheDir, "stems/${session.projectId}")
                                        val base = workingBaseName?.takeIf { it.isNotBlank() } ?: "Track"
                                        val stems = withContext(Dispatchers.Default) {
                                            stemsDir.listFiles()?.forEach { try { it.delete() } catch (_: Throwable) {} }
                                            MusicRebalanceProcessor.separateStemsStreamingToFiles(
                                                samples = workingPcm,
                                                sampleRate = sampleRate,
                                                mode = mode,
                                                outputDir = stemsDir,
                                                baseName = base,
                                                isCancelled = { !isActive }
                                            ) { stemProgress = it }
                                        }
                                        stemFiles = stems
                                        AccessibilityHelper.announceForAccessibility(context, "Separated ${stems.size} stems")
                                        Toast.makeText(context, "Separated ${stems.size} stems ready to play or save", Toast.LENGTH_SHORT).show()
                                    } catch (t: Throwable) {
                                        if (t is CancellationException) throw t
                                        Toast.makeText(context, "Stem separation failed: ${t.localizedMessage ?: "Error"}", Toast.LENGTH_LONG).show()
                                    } finally {
                                        isApplyingTransform = false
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
                            if (stemFiles.isNotEmpty() && !isApplyingTransform) {
                                isApplyingTransform = true
                                stemProgress = 0.05f
                                scope.launch {
                                    try {
                                        val base = workingBaseName?.takeIf { it.isNotBlank() } ?: "Stems"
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
                                    } catch (t: Throwable) {
                                        if (t is CancellationException) throw t
                                        Toast.makeText(context, "Stem export error: ${t.localizedMessage ?: "Failed"}", Toast.LENGTH_LONG).show()
                                    } finally {
                                        isApplyingTransform = false
                                    }
                                }
                            }
                        },
                        onOpenGuide = { activeWorkspaceGuideTopic = FeatureGuideTopic.AUDIO_MUSIC_REBALANCE }
                    )
                }

                AudioFeatureTool.VOICE_OVER -> {
                    var selectedPreset by remember(session.projectId, tool) {
                        mutableStateOf(AudioEffectsProEngine.VoiceOverPreset.TUTORIAL)
                    }
                    var sourceChoice by remember(session.projectId, tool) {
                        mutableStateOf(VoiceOverSourceChoice.ADD_AUDIO_AS_MUSIC)
                    }
                    var pickedVoPcm by remember(session.projectId, tool) { mutableStateOf<ShortArray?>(null) }
                    var pickedVoTitle by remember(session.projectId, tool) { mutableStateOf<String?>(null) }
                    var autoDuckEnabled by remember(session.projectId, tool) { mutableStateOf(selectedPreset.autoDuckEnabled) }
                    var duckFactor by remember(session.projectId, tool) { mutableFloatStateOf(selectedPreset.duckFactor) }
                    var voiceGain by remember(session.projectId, tool) { mutableFloatStateOf(selectedPreset.voiceGain) }
                    var musicVolume by remember(session.projectId, tool) { mutableFloatStateOf(selectedPreset.musicVolume) }
                    var loopMusic by remember(session.projectId, tool) { mutableStateOf(true) }
                    var syncOffsetMs by remember(session.projectId, tool) { mutableLongStateOf(0L) }
                    var showVoPickerDialog by remember { mutableStateOf(false) }
                    val voExportedFiles by mediaRepository.exportedFiles.collectAsState()

                    if (showVoPickerDialog) {
                        AccessibleAudioPickerDialog(
                            exportedAudios = voExportedFiles,
                            onSelectAudio = { uri, title ->
                                showVoPickerDialog = false
                                scope.launch {
                                    try {
                                        val decodedRaw = audioProcessor.decodeUriToPcm(uri)
                                        val decoded = if (decodedRaw.isNotEmpty() && sampleRate != 44100) {
                                            StudioAudioProcessor.resamplePcmLinear(decodedRaw, 44100, sampleRate)
                                        } else {
                                            decodedRaw
                                        }
                                        if (decoded.isNotEmpty()) {
                                            pickedVoPcm = decoded
                                            pickedVoTitle = title?.takeIf { it.isNotBlank() }
                                                ?: audioProcessor.queryAudioDisplayName(uri)
                                                ?: "Music / Voice Track"
                                        } else {
                                            Toast.makeText(context, "Could not decode selected audio.", Toast.LENGTH_SHORT).show()
                                        }
                                    } catch (t: Throwable) {
                                        if (t is CancellationException) throw t
                                        Toast.makeText(context, "Voice Over load error: ${t.localizedMessage ?: "Unsupported file"}", Toast.LENGTH_LONG).show()
                                    }
                                }
                            },
                            onDismiss = { showVoPickerDialog = false }
                        )
                    }

                    fun buildVoiceOverResult(basePcm: ShortArray, cursorPosMs: Long): ShortArray {
                        val pickedPcm = pickedVoPcm
                        val clip = clipboardPcm
                        return when {
                            sourceChoice == VoiceOverSourceChoice.ADD_AUDIO_AS_MUSIC && pickedPcm != null && pickedPcm.isNotEmpty() -> {
                                AudioEffectsProEngine.applySmartMusicBedAutoDuck(
                                    voiceTrack = basePcm,
                                    musicPcm = pickedPcm,
                                    duckLevel = duckFactor,
                                    voiceGain = voiceGain,
                                    musicBaseVolume = musicVolume,
                                    autoDuckEnabled = autoDuckEnabled,
                                    loopMusic = loopMusic,
                                    sampleRate = sampleRate,
                                    startOffsetMs = syncOffsetMs
                                )
                            }
                            sourceChoice == VoiceOverSourceChoice.ADD_AUDIO_AS_CLIP && pickedPcm != null && pickedPcm.isNotEmpty() -> {
                                AudioEffectsProEngine.applyVoiceOverDuck(
                                    mainTrack = basePcm,
                                    voiceClip = pickedPcm,
                                    insertAtMs = cursorPosMs + syncOffsetMs,
                                    musicDuckFactor = if (autoDuckEnabled) duckFactor else 1.0f,
                                    voiceGain = voiceGain,
                                    sampleRate = sampleRate
                                )
                            }
                            sourceChoice == VoiceOverSourceChoice.CLIPBOARD_CLIP && clip != null && clip.isNotEmpty() -> {
                                AudioEffectsProEngine.applyVoiceOverDuck(
                                    mainTrack = basePcm,
                                    voiceClip = clip,
                                    insertAtMs = cursorPosMs + syncOffsetMs,
                                    musicDuckFactor = if (autoDuckEnabled) duckFactor else 1.0f,
                                    voiceGain = voiceGain,
                                    sampleRate = sampleRate
                                )
                            }
                            else -> {
                                AudioEffectsProEngine.applyShapeVolume(
                                    samples = basePcm,
                                    startMs = trimStartMs,
                                    endMs = trimEndMs,
                                    shapeType = AudioEffectsProEngine.VolumeShapeType.DUCK_VALLEY,
                                    depth = (1f - duckFactor).coerceIn(0.1f, 0.95f),
                                    sampleRate = sampleRate
                                )
                            }
                        }
                    }

                    Card(
                        modifier = Modifier.fillMaxWidth().testTag("card_workspace_voice_over"),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Voice Over & Auto-Ducking",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.weight(1f)
                                )
                                FeatureGuideButton(
                                    featureTitle = "Voice Over & Auto-Ducking",
                                    onClick = { activeWorkspaceGuideTopic = FeatureGuideTopic.AUDIO_VOICE_OVER },
                                    testTag = "btn_feature_guide_voice_over"
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    AccessibilityHelper.announceAction(view, context, "Opening audio file browser")
                                    showVoPickerDialog = true
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("btn_vo_workspace_pick_audio")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = pickedVoTitle ?: "Browse Audio File for Music or Voice Clip"
                                    }
                            ) {
                                Icon(Icons.Default.FolderOpen, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(pickedVoTitle ?: "Browse Audio File (Music or Voice Clip)", fontWeight = FontWeight.Bold)
                            }

                            if (pickedVoPcm != null) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    val roleMusicSelected = sourceChoice == VoiceOverSourceChoice.ADD_AUDIO_AS_MUSIC
                                    FilterChip(
                                        selected = roleMusicSelected,
                                        onClick = {
                                            sourceChoice = VoiceOverSourceChoice.ADD_AUDIO_AS_MUSIC
                                            AccessibilityHelper.announceSelection(view, "Voice-over track role", "As Background Music")
                                        },
                                        label = { Text("As Background Music") },
                                        modifier = Modifier
                                            .testTag("chip_vo_workspace_role_music")
                                            .accessibleChipSemantics("Use audio as background music", roleMusicSelected)
                                    )
                                    val roleClipSelected = sourceChoice == VoiceOverSourceChoice.ADD_AUDIO_AS_CLIP
                                    FilterChip(
                                        selected = roleClipSelected,
                                        onClick = {
                                            sourceChoice = VoiceOverSourceChoice.ADD_AUDIO_AS_CLIP
                                            AccessibilityHelper.announceSelection(view, "Voice-over track role", "Insert Voice Clip")
                                        },
                                        label = { Text("Insert Voice Clip") },
                                        modifier = Modifier
                                            .testTag("chip_vo_workspace_role_clip")
                                            .accessibleChipSemantics("Insert audio as voice clip", roleClipSelected)
                                    )
                                }
                            }

                            val voClip = clipboardPcm
                            OutlinedButton(
                                onClick = {
                                    sourceChoice = VoiceOverSourceChoice.CLIPBOARD_CLIP
                                    AccessibilityHelper.announceSelection(view, "Voice-over source", "Clipboard Audio")
                                },
                                enabled = voClip != null && voClip.isNotEmpty(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("btn_vo_workspace_use_clipboard")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = if (voClip != null && voClip.isNotEmpty()) "Use Clipboard Audio" else "Clipboard Empty"
                                    }
                            ) {
                                Icon(Icons.Default.ContentPaste, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (voClip != null && voClip.isNotEmpty()) {
                                        if (sourceChoice == VoiceOverSourceChoice.CLIPBOARD_CLIP) "Using Clipboard Audio (Selected)"
                                        else "Use Clipboard Audio (${"%.1f".format(voClip.size.toFloat() / sampleRate)}s)"
                                    } else {
                                        "Clipboard Empty (Copy audio first or Browse above)"
                                    },
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Text("Voice-Over Presets", fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleSmall)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                AudioEffectsProEngine.VoiceOverPreset.values().forEach { preset ->
                                    val presetSelected = selectedPreset == preset
                                    FilterChip(
                                        selected = presetSelected,
                                        onClick = {
                                            selectedPreset = preset
                                            voiceGain = preset.voiceGain
                                            musicVolume = preset.musicVolume
                                            duckFactor = preset.duckFactor
                                            autoDuckEnabled = preset.autoDuckEnabled
                                            AccessibilityHelper.announceSelection(view, "Voice-over preset", preset.displayName)
                                        },
                                        label = { Text(preset.displayName, fontWeight = FontWeight.Bold) },
                                        modifier = Modifier
                                            .testTag("chip_vo_workspace_preset_${preset.name}")
                                            .accessibleChipSemantics("Voice-over preset ${preset.displayName}", presetSelected)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .accessibleToggleRow(
                                        view = view,
                                        label = "Auto-Ducking",
                                        checked = autoDuckEnabled,
                                        description = "Automatically dips background music during speech"
                                    ) { autoDuckEnabled = it },
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Auto-Ducking", fontWeight = FontWeight.Bold)
                                    Text(
                                        "Automatically dips background music during speech",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = autoDuckEnabled,
                                    onCheckedChange = { newVal ->
                                        autoDuckEnabled = newVal
                                        AccessibilityHelper.announceStateChange(view, "Auto-Ducking", newVal)
                                    },
                                    modifier = Modifier
                                        .testTag("switch_vo_workspace_auto_duck")
                                        .semantics {
                                            stateDescription = if (autoDuckEnabled) "On" else "Off"
                                            contentDescription = "Auto-Ducking"
                                        }
                                )
                            }

                            if (autoDuckEnabled) {
                                AccessibleEffectSlider(
                                    title = "Background Duck Level",
                                    value = duckFactor,
                                    onValueChange = { duckFactor = it },
                                    valueRange = 0.10f..0.85f,
                                    step = 0.05f,
                                    displayValue = "${(duckFactor * 100).toInt()}%",
                                    spokenDescription = "Background volume dipped to ${(duckFactor * 100).toInt()} percent during speech",
                                    testTag = "slider_vo_workspace_duck"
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
                                testTag = "slider_vo_workspace_gain"
                            )

                            if (sourceChoice == VoiceOverSourceChoice.ADD_AUDIO_AS_MUSIC) {
                                AccessibleEffectSlider(
                                    title = "Background Music Volume",
                                    value = musicVolume,
                                    onValueChange = { musicVolume = it },
                                    valueRange = 0.10f..1.00f,
                                    step = 0.05f,
                                    displayValue = "${(musicVolume * 100).toInt()}%",
                                    spokenDescription = "Background music volume ${(musicVolume * 100).toInt()} percent",
                                    testTag = "slider_vo_workspace_music_vol"
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .accessibleToggleRow(
                                            view = view,
                                            label = "Loop Music to Match Voice",
                                            checked = loopMusic
                                        ) { loopMusic = it },
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Loop Music to Match Voice", fontWeight = FontWeight.Bold)
                                    Switch(
                                        checked = loopMusic,
                                        onCheckedChange = { newVal ->
                                            loopMusic = newVal
                                            AccessibilityHelper.announceStateChange(view, "Loop Music to Match Voice", newVal)
                                        },
                                        modifier = Modifier
                                            .testTag("switch_vo_workspace_loop")
                                            .semantics {
                                                stateDescription = if (loopMusic) "On" else "Off"
                                                contentDescription = "Loop Music to Match Voice"
                                            }
                                    )
                                }
                            }

                            if (pickedVoPcm != null || (voClip != null && voClip.isNotEmpty() && sourceChoice == VoiceOverSourceChoice.CLIPBOARD_CLIP)) {
                                MixSyncOffsetControl(
                                    offsetMs = syncOffsetMs,
                                    onOffsetChange = { syncOffsetMs = it },
                                    baseStartMs = if (sourceChoice == VoiceOverSourceChoice.ADD_AUDIO_AS_MUSIC) 0L else currentPositionMs,
                                    title = "Added Audio Sync Timing"
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    if (workingPcm.isEmpty()) {
                                        AccessibilityHelper.announceAction(view, context, "Track is empty")
                                        Toast.makeText(context, "Track is empty.", Toast.LENGTH_SHORT).show()
                                    } else {
                                        val curPos = playerManager.currentPositionMs.value
                                        AccessibilityHelper.announceAction(view, context, "Previewing voice over", VibrationType.CLICK)
                                        scope.launch {
                                            try {
                                                playerManager.stop()
                                                val preview = withContext(Dispatchers.Default) {
                                                    buildVoiceOverResult(workingPcm, curPos)
                                                }
                                                playerManager.loadPcmData(preview, sampleRate)
                                                playerManager.play()
                                            } catch (t: Throwable) {
                                                if (t is CancellationException) throw t
                                            }
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("btn_vo_workspace_preview")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = "Preview Voice Over"
                                    }
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Preview Voice Over", fontWeight = FontWeight.Bold)
                            }

                            Button(
                                onClick = {
                                    val curPos = playerManager.currentPositionMs.value
                                    AccessibilityHelper.announceAction(view, context, "Applying ${selectedPreset.displayName} voice over", VibrationType.CLICK)
                                    pushUndoAndApply("Applied ${selectedPreset.displayName} Voice Over") { pcm ->
                                        buildVoiceOverResult(pcm, curPos)
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("btn_vo_workspace_apply")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = "Apply Voice Over"
                                    }
                            ) {
                                Icon(Icons.Default.RecordVoiceOver, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Apply Voice Over", fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    pendingTransformHolder.provider = run {
                        val voPresetName = selectedPreset.displayName
                        val curPos = playerManager.currentPositionMs.value
                        val choiceSnap = sourceChoice
                        val pickedSnap = pickedVoPcm
                        val clipSnap = clipboardPcm
                        val hasSource = (pickedSnap != null && pickedSnap.isNotEmpty()) ||
                            (choiceSnap == VoiceOverSourceChoice.CLIPBOARD_CLIP && clipSnap != null && clipSnap.isNotEmpty()) ||
                            hasPendingTrimRange
                        if (hasSource) {
                            {
                                "Voice Over ($voPresetName)" to { pcm, _ ->
                                    buildVoiceOverResult(pcm, curPos)
                                }
                            }
                        } else null
                    }
                }

                AudioFeatureTool.TONE_GENERATOR -> {
                    var toneType by remember(session.projectId, tool) { mutableStateOf("Sine") }
                    var frequencyHz by remember(session.projectId, tool) { mutableFloatStateOf(440f) }
                    var durationSec by remember(session.projectId, tool) { mutableIntStateOf(5) }
                    pendingTransformHolder.provider = run {
                        val tType = toneType; val fHz = frequencyHz; val dSec = durationSec
                        {
                            "Tone $tType (${dSec}s)" to { _, _ ->
                                StudioAudioProcessor.generateTone(tType, fHz, dSec)
                            }
                        }
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth().testTag("card_workspace_tone_generator"),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Tone & Noise Generator",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.weight(1f)
                                )
                                FeatureGuideButton(
                                    featureTitle = "Tone & Noise Generator",
                                    onClick = { activeWorkspaceGuideTopic = FeatureGuideTopic.AUDIO_TONE_GENERATOR },
                                    testTag = "btn_feature_guide_tone_generator"
                                )
                            }

                            Text("Waveform Type:", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                listOf("Sine", "Square", "Noise").forEach { type ->
                                    val toneSelected = toneType == type
                                    FilterChip(
                                        selected = toneSelected,
                                        onClick = {
                                            toneType = type
                                            AccessibilityHelper.announceSelection(view, "Waveform type", type)
                                        },
                                        label = { Text(type, fontWeight = FontWeight.Bold) },
                                        modifier = Modifier
                                            .testTag("chip_tone_type_${type.lowercase()}")
                                            .accessibleChipSemantics("$type waveform", toneSelected)
                                    )
                                }
                            }

                            if (toneType != "Noise") {
                                AccessibleEffectSlider(
                                    title = "Frequency",
                                    value = frequencyHz,
                                    onValueChange = { frequencyHz = it },
                                    valueRange = 100f..2000f,
                                    step = 20f,
                                    displayValue = "%.0f Hz".format(frequencyHz),
                                    spokenDescription = "%.0f Hertz frequency".format(frequencyHz),
                                    testTag = "slider_workspace_tone_freq"
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    listOf(220f, 440f, 880f, 1000f).forEach { freq ->
                                        OutlinedButton(
                                            onClick = {
                                                frequencyHz = freq
                                                AccessibilityHelper.announceSelection(view, "Frequency", "${freq.toInt()} Hertz")
                                            },
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .semantics(mergeDescendants = true) {
                                                    role = Role.Button
                                                    contentDescription = "Set frequency to ${freq.toInt()} Hertz"
                                                }
                                        ) {
                                            Text("%.0f Hz".format(freq), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            AccessibleEffectSlider(
                                title = "Duration",
                                value = durationSec.toFloat(),
                                onValueChange = { durationSec = it.toInt().coerceIn(1, 15) },
                                valueRange = 1f..15f,
                                step = 1f,
                                displayValue = "${durationSec}s",
                                spokenDescription = "$durationSec seconds duration",
                                testTag = "slider_workspace_tone_duration"
                            )

                            Button(
                                onClick = {
                                    AccessibilityHelper.announceAction(view, context, "Synthesizing $toneType for $durationSec seconds", VibrationType.CLICK)
                                    pushUndoAndApply("Synthesized $toneType (${durationSec}s)", allowEmptyInput = true) { _ ->
                                        StudioAudioProcessor.generateTone(toneType, frequencyHz, durationSec)
                                    }
                                    workingTitle = "Generated: $toneType (${durationSec}s)"
                                    workingBaseName = null
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("btn_tools_tone_generator")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = "Synthesize $toneType for $durationSec seconds"
                                    }
                            ) {
                                Icon(Icons.Default.Waves, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Synthesize Tone / Noise ($toneType, ${durationSec}s)", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                AudioFeatureTool.INSERT_SILENCE -> {
                    var selectedSilenceSeconds by remember(session.projectId, tool) { mutableIntStateOf(2) }
                    pendingTransformHolder.provider = run {
                        val posMs = playerManager.currentPositionMs.value
                        val sec = selectedSilenceSeconds
                        {
                            "Insert ${sec}s Silence" to { pcm, _ ->
                                StudioAudioProcessor.insertSilence(pcm, posMs, sec)
                            }
                        }
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth().testTag("card_workspace_insert_silence"),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Insert Digital Silence",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.weight(1f)
                                )
                                FeatureGuideButton(
                                    featureTitle = "Insert Silence",
                                    onClick = { activeWorkspaceGuideTopic = FeatureGuideTopic.AUDIO_INSERT_SILENCE },
                                    testTag = "btn_feature_guide_insert_silence"
                                )
                            }

                            Text(
                                text = "Insert clean silence at current playhead: ${AccessibilityHelper.formatTimeMMSS(currentPositionMs)}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )

                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                listOf(1, 2, 3, 5, 10).forEach { sec ->
                                    val secSelected = selectedSilenceSeconds == sec
                                    FilterChip(
                                        selected = secSelected,
                                        onClick = {
                                            selectedSilenceSeconds = sec
                                            AccessibilityHelper.announceSelection(view, "Silence duration", "$sec seconds")
                                        },
                                        label = { Text("${sec}s", fontWeight = FontWeight.Bold) },
                                        modifier = Modifier
                                            .testTag("chip_silence_sec_$sec")
                                            .accessibleChipSemantics("$sec seconds of silence", secSelected)
                                    )
                                }
                            }

                            AccessibleEffectSlider(
                                title = "Silence Duration",
                                value = selectedSilenceSeconds.toFloat(),
                                onValueChange = { selectedSilenceSeconds = it.toInt().coerceIn(1, 30) },
                                valueRange = 1f..30f,
                                step = 1f,
                                displayValue = "${selectedSilenceSeconds}s",
                                spokenDescription = "$selectedSilenceSeconds seconds of silence",
                                testTag = "slider_workspace_silence_duration"
                            )

                            Button(
                                onClick = {
                                    val silenceInsertPosMs = playerManager.currentPositionMs.value
                                    AccessibilityHelper.announceAction(view, context, "Inserting $selectedSilenceSeconds seconds of silence", VibrationType.CLICK)
                                    pushUndoAndApply("Inserted $selectedSilenceSeconds seconds of silence", allowEmptyInput = true) { pcm ->
                                        StudioAudioProcessor.insertSilence(pcm, silenceInsertPosMs, selectedSilenceSeconds)
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("btn_tools_insert_silence")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = "Insert $selectedSilenceSeconds seconds of digital silence at playhead"
                                    }
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Insert Digital Silence at Playhead (${selectedSilenceSeconds}s)", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                AudioFeatureTool.CUE_POINTS -> {
                    Card(
                        modifier = Modifier.fillMaxWidth().testTag("card_workspace_cue_points"),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Cue Points & Bookmarks (${cuePoints.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.weight(1f)
                                )
                                FeatureGuideButton(
                                    featureTitle = "Cue Points & Bookmarks",
                                    onClick = { activeWorkspaceGuideTopic = FeatureGuideTopic.AUDIO_CUE_POINTS },
                                    testTag = "btn_feature_guide_cue_points_workspace"
                                )
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        val posMs = playerManager.currentPositionMs.value
                                        val cueNum = cuePoints.size + 1
                                        val newCue = CuePoint(
                                            positionMs = posMs,
                                            name = "Cue $cueNum (${AccessibilityHelper.formatTimeMMSS(posMs)})"
                                        )
                                        cuePoints = (cuePoints + newCue).sortedBy { it.positionMs }
                                        localModified = true
                                        AccessibilityHelper.announceAction(view, context, "Dropped cue point $cueNum", VibrationType.SUCCESS)
                                    },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("btn_tools_drop_cue")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Drop cue marker at current playhead"
                                        }
                                ) {
                                    Icon(Icons.Default.BookmarkAdd, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Drop Cue Here", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = {
                                        val posMs = playerManager.currentPositionMs.value
                                        val prev = cuePoints.filter { it.positionMs < posMs - 150L }.maxByOrNull { it.positionMs }
                                        if (prev != null) {
                                            playerManager.seekTo(prev.positionMs)
                                            AccessibilityHelper.announceAction(view, context, "Jumped to ${prev.name}", VibrationType.TICK)
                                        } else {
                                            AccessibilityHelper.announceAction(view, context, "No previous cue point")
                                        }
                                    },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("btn_tools_prev_cue")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Jump to previous cue point"
                                        }
                                ) { Text("Prev Cue", fontWeight = FontWeight.Bold) }
                                OutlinedButton(
                                    onClick = {
                                        val posMs = playerManager.currentPositionMs.value
                                        val next = cuePoints.filter { it.positionMs > posMs + 150L }.minByOrNull { it.positionMs }
                                        if (next != null) {
                                            playerManager.seekTo(next.positionMs)
                                            AccessibilityHelper.announceAction(view, context, "Jumped to ${next.name}", VibrationType.TICK)
                                        } else {
                                            AccessibilityHelper.announceAction(view, context, "No next cue point")
                                        }
                                    },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("btn_tools_next_cue")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Jump to next cue point"
                                        }
                                ) { Text("Next Cue", fontWeight = FontWeight.Bold) }
                            }

                            OutlinedButton(
                                onClick = {
                                    AccessibilityHelper.announceAction(view, context, "Opening cue points manager")
                                    showCuePointsDialog = true
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("btn_tools_cue_points")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = "Manage Cue Points and Bookmarks (${cuePoints.size})"
                                    }
                            ) {
                                Icon(Icons.Default.BookmarkAdd, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Manage Cue Points & Bookmarks (${cuePoints.size})", fontWeight = FontWeight.Bold)
                            }

                            if (cuePoints.isEmpty()) {
                                Text(
                                    text = "No cue markers dropped yet. Play or scrub and tap Drop Cue Here.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                cuePoints.forEach { cue ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = cue.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedButton(
                                            onClick = {
                                                playerManager.seekTo(cue.positionMs)
                                                AccessibilityHelper.announceAction(view, context, "Seeked to ${cue.name}", VibrationType.TICK)
                                            },
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .semantics(mergeDescendants = true) {
                                                    role = Role.Button
                                                    contentDescription = "Seek to ${cue.name}"
                                                }
                                        ) { Text("Seek") }
                                        IconButton(
                                            onClick = {
                                                cuePoints = cuePoints.filter { it.id != cue.id }
                                                localModified = true
                                                AccessibilityHelper.announceAction(view, context, "Deleted ${cue.name}", VibrationType.CLICK)
                                            },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .semantics {
                                                    role = Role.Button
                                                    contentDescription = "Delete ${cue.name}"
                                                }
                                        ) {
                                            Icon(Icons.Default.Close, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                AudioFeatureTool.AUDIO_STATS -> {
                    val liveStats = remember(workingPcm) {
                        if (workingPcm.isNotEmpty()) StudioAudioProcessor.computeStatistics(workingPcm) else null
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth().testTag("card_workspace_audio_stats"),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Peak & RMS Statistics",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.weight(1f)
                                )
                                FeatureGuideButton(
                                    featureTitle = "Peak & RMS Stats",
                                    onClick = { activeWorkspaceGuideTopic = FeatureGuideTopic.AUDIO_STATS_INSPECTOR },
                                    testTag = "btn_feature_guide_audio_stats"
                                )
                            }

                            if (liveStats != null) {
                                Text("Peak Level: %.1f dBFS (%d / 32767)".format(liveStats.peakDb, liveStats.peakValue), fontWeight = FontWeight.Bold)
                                Text("RMS Power: %.1f dBFS".format(liveStats.rmsDb), fontWeight = FontWeight.SemiBold)
                                Text("Total Duration: %.2f seconds (%d samples)".format(liveStats.durationSeconds, liveStats.sampleCount))
                                Text("Sample Rate: $sampleRate Hz (16-bit Mono)")
                                Text(
                                    text = if (liveStats.isClipped) "WARNING: Peak Clipped (> 0 dBFS)" else "Headroom: Safe (No Clipping)",
                                    color = if (liveStats.isClipped) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                            } else {
                                Text("Track is empty. Record, load audio, or generate a tone to inspect Peak and RMS statistics.")
                            }

                            Button(
                                onClick = {
                                    if (workingPcm.isEmpty()) {
                                        AccessibilityHelper.announceAction(view, context, "Track is empty")
                                        Toast.makeText(context, "Track is empty.", Toast.LENGTH_SHORT).show()
                                    } else {
                                        val computed = StudioAudioProcessor.computeStatistics(workingPcm)
                                        currentAudioStats = computed
                                        showStatsDialog = true
                                        AccessibilityHelper.announceForAccessibility(
                                            view,
                                            "Peak %.1f decibels, RMS %.1f decibels, ${if (computed.isClipped) "clipping detected" else "headroom safe"}".format(computed.peakDb, computed.rmsDb)
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("btn_tools_audio_stats")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = "Inspect Peak Level and RMS Statistics"
                                    }
                            ) {
                                Icon(Icons.Default.Tune, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Peak Level & RMS Statistics", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                AudioFeatureTool.MULTI_TRIM -> {
                    val multiTrimClips = remember(session.projectId, tool) {
                        mutableStateListOf<Pair<Long, Long>>()
                    }
                    var clipStartMs by remember(session.projectId, tool) { mutableLongStateOf(0L) }
                    var clipEndMs by remember(session.projectId, tool) {
                        mutableLongStateOf(((session.pcm.size.toDouble() / sampleRate) * 1000.0).toLong().coerceAtLeast(500L))
                    }
                    LaunchedEffect(durationMs) {
                        if (durationMs > 0L && clipEndMs > durationMs) clipEndMs = durationMs
                    }
                    val multiTrimSnapshot = multiTrimClips.toList()
                    pendingTransformHolder.provider = if (multiTrimSnapshot.isNotEmpty()) {
                        {
                            "Multi Trim (${multiTrimSnapshot.size} clips)" to { pcm, sr ->
                                StudioAudioProcessor.multiTrimKeepRanges(pcm, multiTrimSnapshot, sr)
                            }
                        }
                    } else null

                    Card(
                        modifier = Modifier.fillMaxWidth().testTag("card_workspace_multi_trim"),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Multi Trim (${multiTrimClips.size} Highlights)",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.weight(1f)
                                )
                                FeatureGuideButton(
                                    featureTitle = "Multi Trim",
                                    onClick = { activeWorkspaceGuideTopic = FeatureGuideTopic.AUDIO_MULTI_TRIM },
                                    testTag = "btn_feature_guide_multi_trim"
                                )
                            }
                            Text(
                                "Mark multiple keep segments using playhead or sliders, preview each clip or stitched result, then Apply.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val maxSec = (durationMs / 1000f).coerceAtLeast(1f)
                            AccessibleEffectSlider(
                                title = "Clip Start",
                                value = (clipStartMs / 1000f).coerceIn(0f, maxSec),
                                onValueChange = {
                                    clipStartMs = (it * 1000L).toLong().coerceIn(0L, durationMs)
                                    if (clipEndMs <= clipStartMs) clipEndMs = (clipStartMs + 250L).coerceAtMost(durationMs)
                                },
                                valueRange = 0f..maxSec,
                                step = 0.1f,
                                displayValue = AccessibilityHelper.formatTimeVisual(clipStartMs),
                                spokenDescription = "Multi trim clip start ${AccessibilityHelper.formatTimeSpoken(clipStartMs)}",
                                testTag = "slider_multi_trim_start"
                            )
                            AccessibleEffectSlider(
                                title = "Clip End",
                                value = (clipEndMs / 1000f).coerceIn(0f, maxSec),
                                onValueChange = {
                                    clipEndMs = (it * 1000L).toLong().coerceIn(clipStartMs + 100L, durationMs.coerceAtLeast(clipStartMs + 100L))
                                },
                                valueRange = 0f..maxSec,
                                step = 0.1f,
                                displayValue = AccessibilityHelper.formatTimeVisual(clipEndMs),
                                spokenDescription = "Multi trim clip end ${AccessibilityHelper.formatTimeSpoken(clipEndMs)}",
                                testTag = "slider_multi_trim_end"
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        val pos = playerManager.currentPositionMs.value
                                        clipStartMs = pos.coerceIn(0L, durationMs)
                                        if (clipEndMs <= clipStartMs) clipEndMs = durationMs
                                        AccessibilityHelper.announceAction(view, context, "Clip start set to ${AccessibilityHelper.formatTimeSpoken(clipStartMs)}", VibrationType.TICK)
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_multi_trim_set_start")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Set multi-trim clip start at playhead"
                                        }
                                ) { Text("Start at Playhead", fontWeight = FontWeight.Bold) }
                                OutlinedButton(
                                    onClick = {
                                        val pos = playerManager.currentPositionMs.value
                                        clipEndMs = pos.coerceIn(clipStartMs + 50L, durationMs.coerceAtLeast(clipStartMs + 50L))
                                        AccessibilityHelper.announceAction(view, context, "Clip end set to ${AccessibilityHelper.formatTimeSpoken(clipEndMs)}", VibrationType.TICK)
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_multi_trim_set_end")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Set multi-trim clip end at playhead"
                                        }
                                ) { Text("End at Playhead", fontWeight = FontWeight.Bold) }
                                Button(
                                    onClick = {
                                        val s = clipStartMs.coerceIn(0L, durationMs)
                                        val e = clipEndMs.coerceIn(s, durationMs)
                                        if (e > s) {
                                            multiTrimClips.add(s to e)
                                            AccessibilityHelper.announceAction(
                                                view,
                                                context,
                                                "Added clip ${multiTrimClips.size}: ${AccessibilityHelper.formatTimeSpoken(s)} to ${AccessibilityHelper.formatTimeSpoken(e)}",
                                                VibrationType.SUCCESS
                                            )
                                        }
                                    },
                                    enabled = workingPcm.isNotEmpty() && clipEndMs > clipStartMs,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_multi_trim_add_clip")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Add highlight clip to multi-trim list"
                                        }
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Add Highlight Clip", fontWeight = FontWeight.Bold)
                                }
                            }
                            multiTrimClips.forEachIndexed { idx, (s, e) ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Clip ${idx + 1}: ${AccessibilityHelper.formatTimeVisual(s)} – ${AccessibilityHelper.formatTimeVisual(e)}",
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            playerManager.stop()
                                            playerManager.seekTo(s)
                                            playerManager.play(startFromMs = s, endLimitMs = e)
                                            AccessibilityHelper.announceAction(view, context, "Playing clip ${idx + 1}", VibrationType.CLICK)
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("btn_multi_trim_play_$idx")
                                            .semantics(mergeDescendants = true) {
                                                role = Role.Button
                                                contentDescription = "Play highlight clip ${idx + 1}"
                                            }
                                    ) { Text("Play") }
                                    IconButton(
                                        onClick = {
                                            multiTrimClips.removeAt(idx)
                                            AccessibilityHelper.announceAction(view, context, "Removed clip ${idx + 1}", VibrationType.CLICK)
                                        },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("btn_multi_trim_remove_$idx")
                                            .semantics {
                                                role = Role.Button
                                                contentDescription = "Remove clip ${idx + 1}"
                                            }
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                            if (multiTrimClips.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = {
                                        AccessibilityHelper.announceAction(view, context, "Previewing stitched highlights", VibrationType.CLICK)
                                        scope.launch {
                                            playerManager.stop()
                                            val preview = withContext(Dispatchers.Default) {
                                                StudioAudioProcessor.multiTrimKeepRanges(workingPcm, multiTrimClips.toList(), sampleRate)
                                            }
                                            playerManager.loadPcmData(preview, sampleRate)
                                            playerManager.play()
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("btn_multi_trim_preview")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Preview stitched highlight clips"
                                        }
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Preview Stitched Highlights", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                AudioFeatureTool.DELETE_PART_MULTI -> {
                    val deleteRanges = remember(session.projectId, tool) {
                        mutableStateListOf<Pair<Long, Long>>()
                    }
                    var delStartMs by remember(session.projectId, tool) { mutableLongStateOf(0L) }
                    var delEndMs by remember(session.projectId, tool) { mutableLongStateOf(500L) }
                    LaunchedEffect(durationMs) {
                        if (durationMs > 0L && delEndMs > durationMs) delEndMs = (durationMs / 2L).coerceAtLeast(100L)
                    }
                    val deleteRangesSnapshot = deleteRanges.toList()
                    pendingTransformHolder.provider = if (deleteRangesSnapshot.isNotEmpty()) {
                        {
                            "Delete ${deleteRangesSnapshot.size} part(s)" to { pcm, sr ->
                                StudioAudioProcessor.deleteMultipleRanges(pcm, deleteRangesSnapshot, sr)
                            }
                        }
                    } else null

                    Card(
                        modifier = Modifier.fillMaxWidth().testTag("card_workspace_delete_part_multi"),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Delete Part / Multi Delete (${deleteRanges.size} Ranges)",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.weight(1f)
                                )
                                FeatureGuideButton(
                                    featureTitle = "Delete Part / Multi Delete",
                                    onClick = { activeWorkspaceGuideTopic = FeatureGuideTopic.AUDIO_DELETE_PART_MULTI },
                                    testTag = "btn_feature_guide_delete_part_multi"
                                )
                            }
                            Text(
                                "Mark one or more unwanted sections (coughs, mistakes, long gaps) and remove all of them seamlessly.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val maxSec = (durationMs / 1000f).coerceAtLeast(1f)
                            AccessibleEffectSlider(
                                title = "Delete Start",
                                value = (delStartMs / 1000f).coerceIn(0f, maxSec),
                                onValueChange = {
                                    delStartMs = (it * 1000L).toLong().coerceIn(0L, durationMs)
                                    if (delEndMs <= delStartMs) delEndMs = (delStartMs + 250L).coerceAtMost(durationMs)
                                },
                                valueRange = 0f..maxSec,
                                step = 0.1f,
                                displayValue = AccessibilityHelper.formatTimeVisual(delStartMs),
                                spokenDescription = "Delete range start ${AccessibilityHelper.formatTimeSpoken(delStartMs)}",
                                testTag = "slider_delete_multi_start"
                            )
                            AccessibleEffectSlider(
                                title = "Delete End",
                                value = (delEndMs / 1000f).coerceIn(0f, maxSec),
                                onValueChange = {
                                    delEndMs = (it * 1000L).toLong().coerceIn(delStartMs + 50L, durationMs.coerceAtLeast(delStartMs + 50L))
                                },
                                valueRange = 0f..maxSec,
                                step = 0.1f,
                                displayValue = AccessibilityHelper.formatTimeVisual(delEndMs),
                                spokenDescription = "Delete range end ${AccessibilityHelper.formatTimeSpoken(delEndMs)}",
                                testTag = "slider_delete_multi_end"
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        delStartMs = playerManager.currentPositionMs.value.coerceIn(0L, durationMs)
                                        if (delEndMs <= delStartMs) delEndMs = durationMs
                                        AccessibilityHelper.announceAction(view, context, "Delete start set to ${AccessibilityHelper.formatTimeSpoken(delStartMs)}", VibrationType.TICK)
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_delete_multi_set_start")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Set delete range start at playhead"
                                        }
                                ) { Text("Start at Playhead", fontWeight = FontWeight.Bold) }
                                OutlinedButton(
                                    onClick = {
                                        delEndMs = playerManager.currentPositionMs.value.coerceIn(delStartMs + 50L, durationMs.coerceAtLeast(delStartMs + 50L))
                                        AccessibilityHelper.announceAction(view, context, "Delete end set to ${AccessibilityHelper.formatTimeSpoken(delEndMs)}", VibrationType.TICK)
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_delete_multi_set_end")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Set delete range end at playhead"
                                        }
                                ) { Text("End at Playhead", fontWeight = FontWeight.Bold) }
                                Button(
                                    onClick = {
                                        val s = delStartMs.coerceIn(0L, durationMs)
                                        val e = delEndMs.coerceIn(s, durationMs)
                                        if (e > s) {
                                            deleteRanges.add(s to e)
                                            AccessibilityHelper.announceAction(
                                                view,
                                                context,
                                                "Marked delete range ${deleteRanges.size}: ${AccessibilityHelper.formatTimeSpoken(s)} to ${AccessibilityHelper.formatTimeSpoken(e)}",
                                                VibrationType.SUCCESS
                                            )
                                        }
                                    },
                                    enabled = workingPcm.isNotEmpty() && delEndMs > delStartMs,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_delete_multi_add_range")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Add part to delete list"
                                        }
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Add Part to Delete", fontWeight = FontWeight.Bold)
                                }
                            }
                            deleteRanges.forEachIndexed { idx, (s, e) ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Remove ${idx + 1}: ${AccessibilityHelper.formatTimeVisual(s)} – ${AccessibilityHelper.formatTimeVisual(e)}",
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            playerManager.stop()
                                            playerManager.seekTo(s)
                                            playerManager.play(startFromMs = s, endLimitMs = e)
                                            AccessibilityHelper.announceAction(view, context, "Playing delete range ${idx + 1}", VibrationType.CLICK)
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("btn_delete_multi_audition_$idx")
                                            .semantics(mergeDescendants = true) {
                                                role = Role.Button
                                                contentDescription = "Play marked delete range ${idx + 1}"
                                            }
                                    ) { Text("Play") }
                                    IconButton(
                                        onClick = {
                                            deleteRanges.removeAt(idx)
                                            AccessibilityHelper.announceAction(view, context, "Removed delete mark ${idx + 1}", VibrationType.CLICK)
                                        },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("btn_delete_multi_remove_$idx")
                                            .semantics {
                                                role = Role.Button
                                                contentDescription = "Remove delete mark ${idx + 1}"
                                            }
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                            if (deleteRanges.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = {
                                        AccessibilityHelper.announceAction(view, context, "Previewing remaining track after delete", VibrationType.CLICK)
                                        scope.launch {
                                            playerManager.stop()
                                            val preview = withContext(Dispatchers.Default) {
                                                StudioAudioProcessor.deleteMultipleRanges(workingPcm, deleteRanges.toList(), sampleRate)
                                            }
                                            playerManager.loadPcmData(preview, sampleRate)
                                            playerManager.play()
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("btn_delete_multi_preview")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Preview track with marked parts removed"
                                        }
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Preview Remaining Track", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                AudioFeatureTool.SPLITTER -> {
                    val splitMarkersMs = remember(session.projectId, tool) { mutableStateListOf<Long>() }
                    val splitParts = remember(workingPcm, splitMarkersMs.toList()) {
                        if (workingPcm.isEmpty()) emptyList()
                        else StudioAudioProcessor.splitAtPoints(workingPcm, splitMarkersMs.toList(), sampleRate)
                    }
                    pendingTransformHolder.provider = null

                    Card(
                        modifier = Modifier.fillMaxWidth().testTag("card_workspace_splitter"),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Audio Splitter (${splitParts.size} Parts)",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.weight(1f)
                                )
                                FeatureGuideButton(
                                    featureTitle = "Splitter",
                                    onClick = { activeWorkspaceGuideTopic = FeatureGuideTopic.AUDIO_SPLITTER },
                                    testTag = "btn_feature_guide_splitter"
                                )
                            }
                            Text(
                                "Play or scrub to any point and tap Add Split Point to divide the track into numbered parts.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        val pos = playerManager.currentPositionMs.value.coerceIn(1L, (durationMs - 1L).coerceAtLeast(1L))
                                        if (!splitMarkersMs.contains(pos)) {
                                            splitMarkersMs.add(pos)
                                            splitMarkersMs.sort()
                                            AccessibilityHelper.announceAction(view, context, "Added split marker at ${AccessibilityHelper.formatTimeSpoken(pos)}", VibrationType.SUCCESS)
                                        }
                                    },
                                    enabled = workingPcm.isNotEmpty() && durationMs > 200L,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_splitter_add_point")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Add split point at current playhead"
                                        }
                                ) {
                                    Icon(Icons.Default.ContentCut, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Add Split Point (${AccessibilityHelper.formatTimeVisual(currentPositionMs)})", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = {
                                        splitMarkersMs.clear()
                                        AccessibilityHelper.announceAction(view, context, "Cleared all split points", VibrationType.CLICK)
                                    },
                                    enabled = splitMarkersMs.isNotEmpty(),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_splitter_clear_points")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Clear all split markers"
                                        }
                                ) { Text("Clear Points", fontWeight = FontWeight.Bold) }
                            }
                            splitParts.forEachIndexed { idx, (sMs, eMs, partPcm) ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Part ${idx + 1}: ${AccessibilityHelper.formatTimeVisual(sMs)} – ${AccessibilityHelper.formatTimeVisual(eMs)}",
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            playerManager.stop()
                                            playerManager.loadPcmData(partPcm, sampleRate)
                                            playerManager.play()
                                            AccessibilityHelper.announceAction(view, context, "Playing split part ${idx + 1}", VibrationType.CLICK)
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("btn_split_play_part_$idx")
                                            .semantics(mergeDescendants = true) {
                                                role = Role.Button
                                                contentDescription = "Play split part ${idx + 1}"
                                            }
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Play Part")
                                    }
                                }
                            }
                            Button(
                                onClick = {
                                    if (splitParts.isNotEmpty() && !isApplyingTransform) {
                                        isApplyingTransform = true
                                        AccessibilityHelper.announceAction(view, context, "Exporting ${splitParts.size} split parts")
                                        scope.launch {
                                            try {
                                                val base = workingBaseName?.takeIf { it.isNotBlank() } ?: "SplitTrack"
                                                splitParts.forEachIndexed { index, (_, _, partPcm) ->
                                                    audioProcessor.exportSingleAudioFile(
                                                        mainPcm = partPcm,
                                                        bgTrackConfig = null,
                                                        bgPcm = null,
                                                        settings = AudioEditSettings(eqPreset = selectedEq),
                                                        outputFileName = "${base}_Part_${index + 1}",
                                                        format = defaultExportFormat,
                                                        exportOptions = AudioExportOptions(sampleRate = sampleRate, bitDepth = 16, stereoOutput = false)
                                                    ) {}
                                                }
                                                mediaRepository.refreshExports()
                                                localModified = true
                                                AccessibilityHelper.announceAction(view, context, "Exported ${splitParts.size} split parts", VibrationType.SUCCESS)
                                                Toast.makeText(context, "Saved ${splitParts.size} split parts to Exports", Toast.LENGTH_LONG).show()
                                            } catch (t: Throwable) {
                                                if (t is CancellationException) throw t
                                                Toast.makeText(context, "Split export failed: ${t.localizedMessage ?: "Error"}", Toast.LENGTH_LONG).show()
                                            } finally {
                                                isApplyingTransform = false
                                            }
                                        }
                                    }
                                },
                                enabled = splitParts.size >= 2 && !isApplyingTransform,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("btn_splitter_export_parts")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = "Export all ${splitParts.size} split parts"
                                    }
                            ) {
                                Text("Export All ${splitParts.size} Split Parts", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                AudioFeatureTool.AUTO_SPLITTER -> {
                    var autoSplitMode by remember(session.projectId, tool) { mutableIntStateOf(0) } // 0=Interval, 1=Count, 2=Silence
                    var intervalSeconds by remember(session.projectId, tool) { mutableIntStateOf(15) }
                    var equalPartCount by remember(session.projectId, tool) { mutableIntStateOf(4) }
                    var silenceThreshDb by remember(session.projectId, tool) { mutableFloatStateOf(-38f) }
                    val autoParts = remember(workingPcm, autoSplitMode, intervalSeconds, equalPartCount, silenceThreshDb) {
                        if (workingPcm.isEmpty()) emptyList()
                        else when (autoSplitMode) {
                            0 -> StudioAudioProcessor.autoSplitByIntervalOrCount(workingPcm, sampleRate, intervalMs = intervalSeconds * 1000L, partCount = null)
                            1 -> StudioAudioProcessor.autoSplitByIntervalOrCount(workingPcm, sampleRate, intervalMs = null, partCount = equalPartCount)
                            else -> StudioAudioProcessor.autoSplitBySilence(workingPcm, thresholdDb = silenceThreshDb, minSilenceMs = 500L, sampleRate = sampleRate)
                        }
                    }
                    pendingTransformHolder.provider = null

                    Card(
                        modifier = Modifier.fillMaxWidth().testTag("card_workspace_auto_splitter"),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Auto Splitter (${autoParts.size} Parts)",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.weight(1f)
                                )
                                FeatureGuideButton(
                                    featureTitle = "Auto Splitter",
                                    onClick = { activeWorkspaceGuideTopic = FeatureGuideTopic.AUDIO_AUTO_SPLITTER },
                                    testTag = "btn_feature_guide_auto_splitter"
                                )
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(0 to "By Interval", 1 to "Equal Parts", 2 to "By Silence").forEach { (mode, label) ->
                                    val modeSelected = autoSplitMode == mode
                                    FilterChip(
                                        selected = modeSelected,
                                        onClick = {
                                            autoSplitMode = mode
                                            AccessibilityHelper.announceSelection(view, "Auto split mode", label)
                                        },
                                        label = { Text(label, fontWeight = FontWeight.Bold) },
                                        modifier = Modifier
                                            .testTag("chip_auto_split_mode_$mode")
                                            .accessibleChipSemantics("Auto split $label", modeSelected)
                                    )
                                }
                            }
                            when (autoSplitMode) {
                                0 -> AccessibleEffectSlider(
                                    title = "Chunk Interval (sec)",
                                    value = intervalSeconds.toFloat(),
                                    onValueChange = { intervalSeconds = it.toInt().coerceIn(2, 120) },
                                    valueRange = 2f..120f,
                                    step = 1f,
                                    displayValue = "${intervalSeconds}s",
                                    spokenDescription = "Split every $intervalSeconds seconds",
                                    testTag = "slider_auto_split_interval"
                                )
                                1 -> AccessibleEffectSlider(
                                    title = "Number of Equal Parts",
                                    value = equalPartCount.toFloat(),
                                    onValueChange = { equalPartCount = it.toInt().coerceIn(2, 12) },
                                    valueRange = 2f..12f,
                                    step = 1f,
                                    displayValue = "$equalPartCount parts",
                                    spokenDescription = "Split into $equalPartCount equal parts",
                                    testTag = "slider_auto_split_count"
                                )
                                else -> AccessibleEffectSlider(
                                    title = "Silence Detection Threshold",
                                    value = silenceThreshDb,
                                    onValueChange = { silenceThreshDb = it },
                                    valueRange = -55f..-20f,
                                    step = 1f,
                                    displayValue = "${silenceThreshDb.toInt()} dB",
                                    spokenDescription = "Split at silence pauses quieter than ${silenceThreshDb.toInt()} decibels",
                                    testTag = "slider_auto_split_silence_db"
                                )
                            }
                            autoParts.take(12).forEachIndexed { idx, (sMs, eMs, partPcm) ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Part ${idx + 1}: ${AccessibilityHelper.formatTimeVisual(sMs)} – ${AccessibilityHelper.formatTimeVisual(eMs)}",
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            playerManager.stop()
                                            playerManager.loadPcmData(partPcm, sampleRate)
                                            playerManager.play()
                                            AccessibilityHelper.announceAction(view, context, "Playing auto-split part ${idx + 1}", VibrationType.CLICK)
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("btn_auto_split_play_part_$idx")
                                            .semantics(mergeDescendants = true) {
                                                role = Role.Button
                                                contentDescription = "Play auto-split part ${idx + 1}"
                                            }
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Play Part")
                                    }
                                }
                            }
                            Button(
                                onClick = {
                                    if (autoParts.isNotEmpty() && !isApplyingTransform) {
                                        isApplyingTransform = true
                                        AccessibilityHelper.announceAction(view, context, "Exporting ${autoParts.size} auto-split parts")
                                        scope.launch {
                                            try {
                                                val base = workingBaseName?.takeIf { it.isNotBlank() } ?: "AutoSplit"
                                                autoParts.forEachIndexed { index, (_, _, partPcm) ->
                                                    audioProcessor.exportSingleAudioFile(
                                                        mainPcm = partPcm,
                                                        bgTrackConfig = null,
                                                        bgPcm = null,
                                                        settings = AudioEditSettings(eqPreset = selectedEq),
                                                        outputFileName = "${base}_AutoPart_${index + 1}",
                                                        format = defaultExportFormat,
                                                        exportOptions = AudioExportOptions(sampleRate = sampleRate, bitDepth = 16, stereoOutput = false)
                                                    ) {}
                                                }
                                                mediaRepository.refreshExports()
                                                localModified = true
                                                AccessibilityHelper.announceAction(view, context, "Exported ${autoParts.size} auto-split parts", VibrationType.SUCCESS)
                                                Toast.makeText(context, "Saved ${autoParts.size} auto-split files", Toast.LENGTH_LONG).show()
                                            } catch (t: Throwable) {
                                                if (t is CancellationException) throw t
                                                Toast.makeText(context, "Auto-split export error: ${t.localizedMessage ?: "Error"}", Toast.LENGTH_LONG).show()
                                            } finally {
                                                isApplyingTransform = false
                                            }
                                        }
                                    }
                                },
                                enabled = autoParts.isNotEmpty() && !isApplyingTransform,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("btn_auto_splitter_export_parts")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = "Export all ${autoParts.size} auto-split parts"
                                    }
                            ) {
                                Text("Export All ${autoParts.size} Auto-Split Parts", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                AudioFeatureTool.JOIN_MERGE_AUDIO -> {
                    val joinExtraTracks = remember(session.projectId, tool) {
                        mutableStateListOf<Pair<String, ShortArray>>()
                    }
                    var crossfadeMs by remember(session.projectId, tool) { mutableLongStateOf(20L) }
                    var showJoinPicker by remember { mutableStateOf(false) }
                    val joinExported by mediaRepository.exportedFiles.collectAsState()

                    if (showJoinPicker) {
                        AccessibleAudioPickerDialog(
                            exportedAudios = joinExported,
                            onSelectAudio = { uri, title ->
                                showJoinPicker = false
                                scope.launch {
                                    try {
                                        val decodedRaw = audioProcessor.decodeUriToPcm(uri)
                                        val decoded = if (decodedRaw.isNotEmpty() && sampleRate != 44100) {
                                            StudioAudioProcessor.resamplePcmLinear(decodedRaw, 44100, sampleRate)
                                        } else decodedRaw
                                        if (decoded.isNotEmpty()) {
                                            val name = title?.takeIf { it.isNotBlank() }
                                                ?: audioProcessor.queryAudioDisplayName(uri)
                                                ?: "Added Track ${joinExtraTracks.size + 1}"
                                            joinExtraTracks.add(name to decoded)
                                            AccessibilityHelper.announceForAccessibility(view, "Added $name to join list")
                                        }
                                    } catch (t: Throwable) {
                                        if (t is CancellationException) throw t
                                        Toast.makeText(context, "Join load error: ${t.localizedMessage ?: "Unsupported"}", Toast.LENGTH_LONG).show()
                                    }
                                }
                            },
                            onDismiss = { showJoinPicker = false }
                        )
                    }

                    pendingTransformHolder.provider = if (joinExtraTracks.isNotEmpty()) {
                        val extras = joinExtraTracks.map { it.second }
                        val cf = crossfadeMs
                        {
                            "Join ${extras.size + 1} Tracks (${cf}ms crossfade)" to { pcm, sr ->
                                StudioAudioProcessor.joinAudioTracks(listOf(pcm) + extras, cf, sr)
                            }
                        }
                    } else null

                    Card(
                        modifier = Modifier.fillMaxWidth().testTag("card_workspace_join_merge"),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Join / Merge Audio (${joinExtraTracks.size + if (workingPcm.isNotEmpty()) 1 else 0} Tracks)",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.weight(1f)
                                )
                                FeatureGuideButton(
                                    featureTitle = "Join / Merge Audio",
                                    onClick = { activeWorkspaceGuideTopic = FeatureGuideTopic.AUDIO_JOIN_MERGE },
                                    testTag = "btn_feature_guide_join_merge"
                                )
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        AccessibilityHelper.announceAction(view, context, "Opening audio file browser to join")
                                        showJoinPicker = true
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_join_add_audio_file")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Add audio file to join list"
                                        }
                                ) {
                                    Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Add Audio File to Join", fontWeight = FontWeight.Bold)
                                }
                                val clip = clipboardPcm
                                OutlinedButton(
                                    onClick = {
                                        if (clip != null && clip.isNotEmpty()) {
                                            joinExtraTracks.add("Clipboard Clip" to clip)
                                            AccessibilityHelper.announceAction(view, context, "Added clipboard clip to join list", VibrationType.SUCCESS)
                                        }
                                    },
                                    enabled = clip != null && clip.isNotEmpty(),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_join_add_clipboard")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Add clipboard clip to join list"
                                        }
                                ) { Text("Add Clipboard Clip", fontWeight = FontWeight.Bold) }
                            }
                            if (workingPcm.isNotEmpty()) {
                                Text("1. Base Track: $workingTitle", fontWeight = FontWeight.Bold)
                            }
                            joinExtraTracks.forEachIndexed { idx, (name, trackPcm) ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "${idx + 2}. $name (${"%.1f".format(trackPcm.size.toFloat() / sampleRate)}s)",
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = {
                                            if (idx > 0) {
                                                val item = joinExtraTracks.removeAt(idx)
                                                joinExtraTracks.add(idx - 1, item)
                                                AccessibilityHelper.announceAction(view, context, "Moved $name up to position ${idx + 1}", VibrationType.TICK)
                                            }
                                        },
                                        enabled = idx > 0,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("btn_join_move_up_$idx")
                                            .semantics {
                                                role = Role.Button
                                                contentDescription = "Move $name up"
                                            }
                                    ) { Icon(Icons.Default.KeyboardArrowUp, contentDescription = null) }
                                    IconButton(
                                        onClick = {
                                            if (idx < joinExtraTracks.lastIndex) {
                                                val item = joinExtraTracks.removeAt(idx)
                                                joinExtraTracks.add(idx + 1, item)
                                                AccessibilityHelper.announceAction(view, context, "Moved $name down to position ${idx + 3}", VibrationType.TICK)
                                            }
                                        },
                                        enabled = idx < joinExtraTracks.lastIndex,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("btn_join_move_down_$idx")
                                            .semantics {
                                                role = Role.Button
                                                contentDescription = "Move $name down"
                                            }
                                    ) { Icon(Icons.Default.KeyboardArrowDown, contentDescription = null) }
                                    IconButton(
                                        onClick = {
                                            joinExtraTracks.removeAt(idx)
                                            AccessibilityHelper.announceAction(view, context, "Removed $name from join list", VibrationType.CLICK)
                                        },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("btn_join_remove_$idx")
                                            .semantics {
                                                role = Role.Button
                                                contentDescription = "Remove $name"
                                            }
                                    ) { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) }
                                }
                            }
                            AccessibleEffectSlider(
                                title = "Crossfade Join Smoothness",
                                value = crossfadeMs.toFloat(),
                                onValueChange = { crossfadeMs = it.toLong().coerceIn(0L, 250L) },
                                valueRange = 0f..250f,
                                step = 10f,
                                displayValue = "${crossfadeMs} ms",
                                spokenDescription = "Crossfade join duration $crossfadeMs milliseconds",
                                testTag = "slider_join_crossfade_ms"
                            )
                            if (joinExtraTracks.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = {
                                        AccessibilityHelper.announceAction(view, context, "Previewing joined audio track", VibrationType.CLICK)
                                        scope.launch {
                                            playerManager.stop()
                                            val preview = withContext(Dispatchers.Default) {
                                                StudioAudioProcessor.joinAudioTracks(
                                                    listOf(workingPcm) + joinExtraTracks.map { it.second },
                                                    crossfadeMs,
                                                    sampleRate
                                                )
                                            }
                                            playerManager.loadPcmData(preview, sampleRate)
                                            playerManager.play()
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("btn_join_preview")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Preview joined audio track"
                                        }
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Preview Joined Track", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                AudioFeatureTool.SILENCE_TRIMMER -> {
                    var stripMode by remember(session.projectId, tool) { mutableIntStateOf(1) } // 0=Edges, 1=Strip All
                    var thresholdDb by remember(session.projectId, tool) { mutableFloatStateOf(-40f) }
                    var minSilenceMs by remember(session.projectId, tool) { mutableFloatStateOf(450f) }
                    var targetGapMs by remember(session.projectId, tool) { mutableFloatStateOf(160f) }

                    run {
                        val m = stripMode; val th = thresholdDb; val minS = minSilenceMs.toLong(); val gap = targetGapMs.toLong()
                        pendingTransformHolder.provider = {
                            if (m == 0) {
                                "Trim Start/End Silence (${th.toInt()} dB)" to { pcm, sr ->
                                    StudioAudioProcessor.trimLeadingTrailingSilence(pcm, th, 50L, sr)
                                }
                            } else {
                                "Strip All Silence Gaps (${gap}ms)" to { pcm, sr ->
                                    StudioAudioProcessor.truncateSilence(pcm, th, minS, gap, sr)
                                }
                            }
                        }
                    }

                    Card(
                        modifier = Modifier.fillMaxWidth().testTag("card_workspace_silence_trimmer"),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Silence Trimmer / Strip Silence",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.weight(1f)
                                )
                                FeatureGuideButton(
                                    featureTitle = "Silence Trimmer / Strip Silence",
                                    onClick = { activeWorkspaceGuideTopic = FeatureGuideTopic.AUDIO_SILENCE_TRIMMER },
                                    testTag = "btn_feature_guide_silence_trimmer"
                                )
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val trimEdgesSelected = stripMode == 0
                                FilterChip(
                                    selected = trimEdgesSelected,
                                    onClick = {
                                        stripMode = 0
                                        AccessibilityHelper.announceSelection(view, "Silence trimmer mode", "Trim Start and End Only")
                                    },
                                    label = { Text("Trim Start & End Only", fontWeight = FontWeight.Bold) },
                                    modifier = Modifier
                                        .testTag("chip_silence_trim_edges")
                                        .accessibleChipSemantics("Trim start and end silence only", trimEdgesSelected)
                                )
                                val stripAllSelected = stripMode == 1
                                FilterChip(
                                    selected = stripAllSelected,
                                    onClick = {
                                        stripMode = 1
                                        AccessibilityHelper.announceSelection(view, "Silence trimmer mode", "Strip All Internal Gaps")
                                    },
                                    label = { Text("Strip All Internal Gaps", fontWeight = FontWeight.Bold) },
                                    modifier = Modifier
                                        .testTag("chip_silence_strip_all")
                                        .accessibleChipSemantics("Strip all internal silence gaps", stripAllSelected)
                                )
                            }
                            AccessibleEffectSlider(
                                title = "Silence Threshold",
                                value = thresholdDb,
                                onValueChange = { thresholdDb = it },
                                valueRange = -55f..-20f,
                                step = 1f,
                                displayValue = "${thresholdDb.toInt()} dB",
                                spokenDescription = "Silence threshold ${thresholdDb.toInt()} decibels",
                                testTag = "slider_silence_threshold_db"
                            )
                            if (stripMode == 1) {
                                AccessibleEffectSlider(
                                    title = "Minimum Pause to Strip",
                                    value = minSilenceMs,
                                    onValueChange = { minSilenceMs = it },
                                    valueRange = 200f..1500f,
                                    step = 50f,
                                    displayValue = "${minSilenceMs.toInt()} ms",
                                    spokenDescription = "Minimum pause ${minSilenceMs.toInt()} milliseconds",
                                    testTag = "slider_silence_min_ms"
                                )
                                AccessibleEffectSlider(
                                    title = "Target Remaining Gap",
                                    value = targetGapMs,
                                    onValueChange = { targetGapMs = it },
                                    valueRange = 60f..600f,
                                    step = 20f,
                                    displayValue = "${targetGapMs.toInt()} ms",
                                    spokenDescription = "Target pause length ${targetGapMs.toInt()} milliseconds",
                                    testTag = "slider_silence_target_gap_ms"
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    if (workingPcm.isNotEmpty()) {
                                        AccessibilityHelper.announceAction(view, context, "Previewing tightened audio", VibrationType.CLICK)
                                        scope.launch {
                                            playerManager.stop()
                                            val preview = withContext(Dispatchers.Default) {
                                                if (stripMode == 0) {
                                                    StudioAudioProcessor.trimLeadingTrailingSilence(workingPcm, thresholdDb, 50L, sampleRate)
                                                } else {
                                                    StudioAudioProcessor.truncateSilence(
                                                        workingPcm,
                                                        thresholdDb,
                                                        minSilenceMs.toLong(),
                                                        targetGapMs.toLong(),
                                                        sampleRate
                                                    )
                                                }
                                            }
                                            playerManager.loadPcmData(preview, sampleRate)
                                            playerManager.play()
                                        }
                                    }
                                },
                                enabled = workingPcm.isNotEmpty(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("btn_silence_trimmer_preview")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = "Preview tightened audio with silence removed"
                                    }
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Preview Tightened Audio", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                AudioFeatureTool.FORMAT_CONVERTER -> {
                    var targetFormat by remember(session.projectId, tool) { mutableStateOf(defaultExportFormat.uppercase().ifBlank { "MP3" }) }
                    var targetRate by remember(session.projectId, tool) { mutableIntStateOf(44100) }
                    var targetBitDepth by remember(session.projectId, tool) { mutableIntStateOf(16) }
                    var targetStereo by remember(session.projectId, tool) { mutableStateOf(false) }
                    var customOutputName by remember(session.projectId, tool) {
                        mutableStateOf((workingBaseName ?: workingTitle.substringBeforeLast('.')).ifBlank { "Converted_Audio" })
                    }
                    pendingTransformHolder.provider = null

                    Card(
                        modifier = Modifier.fillMaxWidth().testTag("card_workspace_format_converter"),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Offline Audio Format Converter",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.weight(1f)
                                )
                                FeatureGuideButton(
                                    featureTitle = "Format Converter",
                                    onClick = { activeWorkspaceGuideTopic = FeatureGuideTopic.AUDIO_FORMAT_CONVERTER },
                                    testTag = "btn_feature_guide_format_converter"
                                )
                            }
                            OutlinedTextField(
                                value = customOutputName,
                                onValueChange = { customOutputName = it },
                                label = { Text("Output File Name") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("input_format_converter_name")
                            )
                            Text("Target Format", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf("WAV", "MP3", "FLAC", "AAC", "OPUS", "M4A").forEach { fmt ->
                                    val fmtSelected = targetFormat == fmt
                                    FilterChip(
                                        selected = fmtSelected,
                                        onClick = {
                                            targetFormat = fmt
                                            AccessibilityHelper.announceSelection(view, "Target audio format", fmt)
                                        },
                                        label = { Text(fmt, fontWeight = FontWeight.Bold) },
                                        modifier = Modifier
                                            .testTag("chip_convert_fmt_${fmt.lowercase()}")
                                            .accessibleChipSemantics("$fmt target format", fmtSelected)
                                    )
                                }
                            }
                            Text("Sample Rate & Bit Depth", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(22050, 44100, 48000).forEach { rate ->
                                    val rateSelected = targetRate == rate
                                    FilterChip(
                                        selected = rateSelected,
                                        onClick = {
                                            targetRate = rate
                                            AccessibilityHelper.announceSelection(view, "Sample rate", "${rate / 1000.0} kilohertz")
                                        },
                                        label = { Text("${rate / 1000.0} kHz", fontWeight = FontWeight.Bold) },
                                        modifier = Modifier
                                            .testTag("chip_convert_rate_$rate")
                                            .accessibleChipSemantics("${rate / 1000.0} kilohertz sample rate", rateSelected)
                                    )
                                }
                                listOf(16, 24).forEach { bits ->
                                    val bitsSelected = targetBitDepth == bits
                                    FilterChip(
                                        selected = bitsSelected,
                                        onClick = {
                                            targetBitDepth = bits
                                            AccessibilityHelper.announceSelection(view, "Bit depth", "$bits-bit")
                                        },
                                        label = { Text("$bits-bit", fontWeight = FontWeight.Bold) },
                                        modifier = Modifier
                                            .testTag("chip_convert_bits_$bits")
                                            .accessibleChipSemantics("$bits bit depth", bitsSelected)
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .accessibleToggleRow(
                                        view = view,
                                        label = "Stereo Channels",
                                        checked = targetStereo
                                    ) { targetStereo = it },
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Stereo Channels", fontWeight = FontWeight.Bold)
                                Switch(
                                    checked = targetStereo,
                                    onCheckedChange = { newVal ->
                                        targetStereo = newVal
                                        AccessibilityHelper.announceStateChange(view, "Stereo Channels", newVal)
                                    },
                                    modifier = Modifier
                                        .testTag("switch_convert_stereo")
                                        .semantics {
                                            stateDescription = if (targetStereo) "On" else "Off"
                                            contentDescription = "Stereo Channels"
                                        }
                                )
                            }
                            Button(
                                onClick = {
                                    if (workingPcm.isNotEmpty() && !isApplyingTransform) {
                                        isApplyingTransform = true
                                        AccessibilityHelper.announceAction(view, context, "Converting and saving $targetFormat file")
                                        scope.launch {
                                            try {
                                                val outFile = audioProcessor.exportSingleAudioFile(
                                                    mainPcm = workingPcm,
                                                    bgTrackConfig = null,
                                                    bgPcm = null,
                                                    settings = editSettings.copy(
                                                        trimStartMs = trimStartMs,
                                                        trimEndMs = trimEndMs,
                                                        eqPreset = selectedEq
                                                    ),
                                                    outputFileName = customOutputName.ifBlank { "Converted_Audio" },
                                                    format = targetFormat,
                                                    exportOptions = AudioExportOptions(
                                                        sampleRate = targetRate,
                                                        bitDepth = targetBitDepth,
                                                        stereoOutput = targetStereo
                                                    )
                                                ) {}
                                                mediaRepository.refreshExports()
                                                localModified = true
                                                AccessibilityHelper.announceAction(view, context, "Converted and saved ${outFile.name}", VibrationType.SUCCESS)
                                                Toast.makeText(context, "Saved ${outFile.name}", Toast.LENGTH_LONG).show()
                                            } catch (t: Throwable) {
                                                if (t is CancellationException) throw t
                                                Toast.makeText(context, "Conversion error: ${t.localizedMessage ?: "Error"}", Toast.LENGTH_LONG).show()
                                            } finally {
                                                isApplyingTransform = false
                                            }
                                        }
                                    }
                                },
                                enabled = workingPcm.isNotEmpty() && !isApplyingTransform,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("btn_format_convert_save")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = "Convert and save $targetFormat file"
                                    }
                            ) {
                                Icon(Icons.Default.Transform, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Convert & Save $targetFormat File", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                AudioFeatureTool.FULL_DAW_STUDIO -> Unit
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                1.dp,
                if (isHighContrast) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth().testTag("row_workspace_apply_actions"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            val pending = if (!didInlineApplyThisSession) pendingTransformHolder.provider?.invoke() else null
                            if (pending != null && (workingPcm.isNotEmpty() || tool == AudioFeatureTool.TONE_GENERATOR || tool == AudioFeatureTool.INSERT_SILENCE)) {
                                if (!isApplyingTransform) {
                                    isApplyingTransform = true
                                    scope.launch(Dispatchers.Main) {
                                        try {
                                            playerManager.stop()
                                            val updated = withContext(Dispatchers.Default) {
                                                pending.second(workingPcm, sampleRate)
                                            }
                                            workingPcm = updated
                                            localModified = true
                                            hasPendingTrimRange = false
                                            val newDur = ((updated.size.toDouble() / sampleRate) * 1000.0).toLong()
                                            trimStartMs = 0L
                                            trimEndMs = newDur
                                            commitAndSave()
                                        } catch (t: Throwable) {
                                            if (t is CancellationException) throw t
                                            Toast.makeText(context, "Apply error: ${t.localizedMessage ?: "Failed"}", Toast.LENGTH_LONG).show()
                                        } finally {
                                            isApplyingTransform = false
                                        }
                                    }
                                }
                            } else {
                                commitAndSave()
                            }
                        },
                        enabled = !isApplyingTransform,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_workspace_apply")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Apply ${tool.title} and return for Save Project or Export"
                            }
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Apply", fontWeight = FontWeight.Black)
                    }

                    if (onQueueEditAndReturn != null && tool !in setOf(
                            AudioFeatureTool.SPLITTER,
                            AudioFeatureTool.AUTO_SPLITTER,
                            AudioFeatureTool.FORMAT_CONVERTER,
                            AudioFeatureTool.CUE_POINTS,
                            AudioFeatureTool.AUDIO_STATS,
                            AudioFeatureTool.RECORD_VOICE
                        )
                    ) {
                        OutlinedButton(
                            onClick = {
                                val pending = pendingTransformHolder.provider?.invoke()
                                if (pending != null) {
                                    onQueueEditAndReturn(
                                        buildCurrentSessionSnapshot(),
                                        QueuedAudioEdit(
                                            toolTitle = tool.title,
                                            summary = pending.first,
                                            transform = pending.second
                                        )
                                    )
                                } else {
                                    Toast.makeText(context, "Set a range or effect parameter first, or tap Apply.", Toast.LENGTH_SHORT).show()
                                }
                            },
                            enabled = !isApplyingTransform,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_workspace_queue_edit")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Queue this edit to combine later with Apply to All Edits"
                                }
                        ) {
                            Icon(Icons.Default.PlaylistAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Queue Edit", fontWeight = FontWeight.Bold)
                        }
                    }

                    if (session.queuedEdits.isNotEmpty() && onApplyAllQueuedAndReturn != null) {
                        Button(
                            onClick = { onApplyAllQueuedAndReturn(buildCurrentSessionSnapshot()) },
                            enabled = !isApplyingTransform,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary,
                                contentColor = MaterialTheme.colorScheme.onSecondary
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_workspace_apply_all_edits")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Apply to All Edits. Renders all ${session.queuedEdits.size} queued edits into the final audio track"
                                }
                        ) {
                            Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Apply to All Edits (${session.queuedEdits.size})", fontWeight = FontWeight.Black)
                        }
                    }
                }
            }
        }
    }

    if (showInlineLoadAudioDialog && tool != AudioFeatureTool.RECORD_VOICE) {
        AccessibleAudioPickerDialog(
            exportedAudios = workspaceInlineExportedFiles,
            onSelectAudio = { uri, title ->
                showInlineLoadAudioDialog = false
                scope.launch {
                    try {
                        val decodedRaw = audioProcessor.decodeUriToPcm(uri)
                        val decoded = if (decodedRaw.isNotEmpty() && sampleRate != 44100) {
                            StudioAudioProcessor.resamplePcmLinear(decodedRaw, 44100, sampleRate)
                        } else {
                            decodedRaw
                        }
                        if (decoded.isNotEmpty()) {
                            pushUndoSnapshotSafely(workingPcm)
                            workingPcm = decoded
                            workingTitle = title?.takeIf { it.isNotBlank() }
                                ?: audioProcessor.queryAudioDisplayName(uri)
                                ?: "Loaded Audio"
                            workingBaseName = workingTitle.substringBeforeLast('.').ifBlank { null }
                            val newDur = ((decoded.size.toDouble() / sampleRate) * 1000.0).toLong()
                            trimStartMs = 0L
                            trimEndMs = newDur
                            hasPendingTrimRange = false
                            localModified = true
                            AccessibilityHelper.announceForAccessibility(view, "Loaded audio $workingTitle")
                        } else {
                            Toast.makeText(context, "Could not decode selected audio.", Toast.LENGTH_SHORT).show()
                        }
                    } catch (t: Throwable) {
                        if (t is CancellationException) throw t
                        Toast.makeText(context, "Load error: ${t.localizedMessage ?: "Unsupported file"}", Toast.LENGTH_LONG).show()
                    }
                }
            },
            onDismiss = { showInlineLoadAudioDialog = false }
        )
    }

    if (showInsertSilenceDialog) {
        val silenceInsertPosMs = playerManager.currentPositionMs.value
        StudioInsertSilenceDialog(
            currentPositionMs = silenceInsertPosMs,
            onDismiss = { showInsertSilenceDialog = false },
            onConfirmInsert = { seconds ->
                showInsertSilenceDialog = false
                pushUndoAndApply("Inserted $seconds seconds of silence", allowEmptyInput = true) { pcm ->
                    StudioAudioProcessor.insertSilence(pcm, silenceInsertPosMs, seconds)
                }
            }
        )
    }

    if (showToneGeneratorDialog) {
        StudioToneGeneratorDialog(
            onDismiss = { showToneGeneratorDialog = false },
            onConfirmGenerate = { type, freq, durationSec ->
                showToneGeneratorDialog = false
                pushUndoAndApply("Synthesized $type (${durationSec}s)", allowEmptyInput = true) { _ ->
                    StudioAudioProcessor.generateTone(type, freq, durationSec)
                }
                workingTitle = "Generated: $type (${durationSec}s)"
                workingBaseName = null
            }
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
                val newCue = CuePoint(
                    positionMs = posMs,
                    name = "Cue $cueNum (${AccessibilityHelper.formatTimeMMSS(posMs)})"
                )
                cuePoints = (cuePoints + newCue).sortedBy { it.positionMs }
                localModified = true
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
            onDeleteCue = { cue ->
                cuePoints = cuePoints.filter { it.id != cue.id }
                localModified = true
            },
            onDismiss = { showCuePointsDialog = false }
        )
    }

    if (showGainDialog) {
        StudioGainDialog(
            onDismiss = { showGainDialog = false },
            onConfirmGain = { gainDb ->
                showGainDialog = false
                val hasSelection = trimEndMs > trimStartMs && (trimStartMs > 0L || trimEndMs < durationMs)
                val s = trimStartMs
                val e = trimEndMs
                pushUndoAndApply("Applied %+.1f dB gain".format(gainDb), preserveSelection = hasSelection) { pcm ->
                    if (hasSelection) StudioAudioProcessor.applyGainDb(pcm, gainDb, s, e, sampleRate)
                    else StudioAudioProcessor.applyGainDb(pcm, gainDb, sampleRate = sampleRate)
                }
            }
        )
    }

    if (showStatsDialog && currentAudioStats != null) {
        StudioAudioStatsDialog(
            stats = currentAudioStats!!,
            onDismiss = { showStatsDialog = false }
        )
    }

    activeWorkspaceGuideTopic?.let { topic ->
        SingleFeatureGuideDialog(
            topic = topic,
            onDismiss = { activeWorkspaceGuideTopic = null }
        )
    }
}

@Composable
fun WorkspaceHeaderBar(
    title: String,
    subtitle: String,
    canUndo: Boolean,
    onUndo: () -> Unit,
    canRedo: Boolean = false,
    onRedo: () -> Unit = {},
    onBack: () -> Unit,
    onSave: () -> Unit,
    onHelp: (() -> Unit)? = null
) {
    val isHighContrast = LocalHighContrast.current
    val view = LocalView.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            if (isHighContrast) 2.dp else 1.dp,
            if (isHighContrast) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = {
                    AccessibilityHelper.announceAction(view, message = "Returning from $title")
                    onBack()
                },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("btn_workspace_back")
                    .semantics {
                        role = Role.Button
                        contentDescription = "Back to Project Hub without discarding project"
                    }
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .testTag("workspace_title")
                        .semantics { heading() }
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (onHelp != null) {
                IconButton(
                    onClick = {
                        AccessibilityHelper.announceAction(view, message = "Feature Guide")
                        onHelp()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("btn_workspace_guide")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Feature Guide and Studio Quality Help"
                        }
                ) {
                    Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = null)
                }
            }

            if (canUndo) {
                IconButton(
                    onClick = {
                        AccessibilityHelper.announceAction(view, message = "Undid last change")
                        onUndo()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("btn_workspace_undo")
                        .semantics {
                            role = Role.Button
                            contentDescription = "Undo last change in workspace"
                        }
                ) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null)
                }
            }

            if (canRedo) {
                IconButton(
                    onClick = {
                        AccessibilityHelper.announceAction(view, message = "Redid last change")
                        onRedo()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("btn_workspace_redo")
                        .semantics {
                            role = Role.Button
                            contentDescription = "Redo last undone change in workspace"
                        }
                ) {
                    Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = null)
                }
            }

            Button(
                onClick = {
                    AccessibilityHelper.announceAction(view, message = "Saving changes")
                    onSave()
                },
                modifier = Modifier
                    .height(48.dp)
                    .testTag("btn_workspace_save")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Save changes and return to Main Project Screen"
                    },
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Save", fontWeight = FontWeight.Black)
            }
        }
    }
}
