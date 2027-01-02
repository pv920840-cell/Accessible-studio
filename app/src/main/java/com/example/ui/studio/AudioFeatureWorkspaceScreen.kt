package com.example.ui.studio

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.accessibility.AccessibilityHelper
import com.example.accessibility.EffectProgress
import com.example.accessibility.EffectSpeech
import com.example.accessibility.VibrationType
import com.example.audio.LiveEffectChain
import com.example.audio.AdaptiveSpectralDenoiser
import com.example.audio.AudioEffectsProEngine
import com.example.audio.AudioPlayerManager
import com.example.audio.AudioRecorderManager
import com.example.audio.EqPreset
import com.example.audio.ScrubDirection
import com.example.audio.SpectralDenoiseParams
import com.example.audio.SpectralNoiseProfile
import com.example.audio.AudioTimelineMixdown
import com.example.audio.Chapter
import com.example.audio.LongRecording
import com.example.audio.LongRecordingDecoder
import com.example.audio.ToneFinder
import com.example.audio.StreamingAudioFile
import com.example.audio.StudioAudioProcessor
import com.example.audio.WavAudioProcessor
import java.io.File
import com.example.data.EffectPanelSettingsStore
import com.example.data.FxDefaultsStore
import com.example.data.MediaRepository
import com.example.data.StudioSettingsState
import com.example.data.StudioPreferences
import com.example.ui.components.AccessibleAudioWaveform
import com.example.ui.components.AccessibleTransportControls
import com.example.ui.components.AccessibleTrimSection
import com.example.ui.components.AudioVisualMode
import com.example.ui.components.FeatureGuideButton
import com.example.ui.components.FeatureGuideCatalog
import com.example.ui.components.HearResultCard
import com.example.ui.components.SingleFeatureGuideDialog
import com.example.ui.components.WaveformViewportMath
import com.example.ui.theme.LocalHighContrast
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun resolveTrimDeleteRangeMs(
    trimStartMs: Long,
    trimEndMs: Long,
    durationMs: Long,
    currentPlayheadMs: Long,
    hasExplicitEndMarker: Boolean,
    gapInitialMarkMs: Long?
): Pair<Long, Long>? {
    val dur = durationMs.coerceAtLeast(0L)
    if (dur <= 0L) return null
    val clampedStart = trimStartMs.coerceIn(0L, dur)
    val clampedEnd = trimEndMs.coerceIn(clampedStart, dur)
    if (hasExplicitEndMarker) {
        return if (clampedEnd > clampedStart) clampedStart to clampedEnd else null
    }
    val anchor = (gapInitialMarkMs ?: clampedStart).coerceIn(0L, dur)
    val livePos = currentPlayheadMs.coerceIn(0L, dur)
    val delStart = minOf(anchor, clampedStart)
    val delEnd = maxOf(anchor, clampedStart, livePos)
    return if (delEnd > delStart) delStart to delEnd else null
}

/**
 * What he hears after anything is applied, in one sentence he can act on: hear it, keep it, or
 * undo it. Every tool in this screen ends its spoken line with this, so the next step is never a
 * guess, and it is the same sentence everywhere.
 */
private const val AFTER_APPLY_WORDS =
    "Press Play to hear it. It stays on the recording until you Undo it, and Save project or Export keeps it."

/**
 * How much audio the one-press tools run on in memory, in bytes across both channels. Above this
 * they are run in pieces through a work file instead, so a long take cannot run the phone out of
 * memory. Clean Audio works in place so it gets the larger budget; Broadcast Ready's stages still
 * make whole copies, so its budget is smaller.
 */
private const val CLEAN_ONE_PRESS_MEMORY_BYTES = 24L * 1024 * 1024
private const val BROADCAST_ONE_PRESS_MEMORY_BYTES = 6L * 1024 * 1024

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AudioFeatureWorkspaceScreen(
    tool: AudioFeatureTool,
    session: AudioProjectSessionState,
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
    projectSourceUri: Uri? = null,
    visualModeEnabled: Boolean = true,
    showZoomControls: Boolean = true,
    showWaveformDisplay: Boolean = true,
    showTrimExtraControls: Boolean = true,
    recordingSettings: StudioSettingsState? = null,
    onQueueEditAndReturn: ((AudioProjectSessionState, QueuedAudioEdit) -> Unit)? = null,
    onApplyAllQueuedAndReturn: ((AudioProjectSessionState) -> Unit)? = null
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    var workingTitle by remember(session.projectId) { mutableStateOf(session.title) }
    var workingBaseFile by remember(session.projectId) { mutableStateOf(session.baseFileName) }
    var workingPcm by remember(session.projectId) { mutableStateOf(session.pcm) }
    var workingRightPcm by remember(session.projectId) { mutableStateOf(session.rightPcm) }
    var workingFilePath by remember(session.projectId) { mutableStateOf(session.sourceFilePath) }
    var workingSampleRate by remember(session.projectId) { mutableStateOf(session.sampleRate.coerceAtLeast(8000)) }
    var workingFileDurationMs by remember(session.projectId) { mutableLongStateOf(session.durationMsOverride) }
    val isFileBacked = workingFilePath != null && File(workingFilePath!!).exists()
    val hasAudioLoaded = workingPcm.isNotEmpty() || isFileBacked
    // A recording too long to hold in memory lives in a work file, and this is the handle to it.
    // workingPcm stays empty in that case, and every editing tool refuses with one plain line.
    var longRecording by remember(session.projectId) { mutableStateOf<LongRecording?>(null) }
    val initialDurationMs = remember(workingPcm, workingSampleRate, longRecording, workingFileDurationMs, isFileBacked) {
        val longMs = longRecording?.durationMs ?: 0L
        when {
            longMs > 0L -> longMs
            isFileBacked && workingFileDurationMs > 0L -> workingFileDurationMs
            workingPcm.isEmpty() -> 0L
            else -> ((workingPcm.size.toDouble() / workingSampleRate.coerceAtLeast(8000).toDouble()) * 1000.0)
                .toLong()
                .coerceAtLeast(1L)
        }
    }
    var trimStartMs by remember(session.projectId) { mutableLongStateOf(session.trimStartMs.coerceIn(0L, initialDurationMs)) }
    var trimEndMs by remember(session.projectId) {
        mutableLongStateOf(if (session.trimEndMs > 0L) session.trimEndMs.coerceIn(0L, initialDurationMs) else initialDurationMs)
    }
    var longMarkStartMs by remember(session.projectId) { mutableLongStateOf(-1L) }
    var longMarkEndMs by remember(session.projectId) { mutableLongStateOf(-1L) }
    var longGainDb by remember(session.projectId) { mutableStateOf(0f) }
    var longBassDb by remember(session.projectId) { mutableStateOf(0f) }
    var longMidDb by remember(session.projectId) { mutableStateOf(0f) }
    var longTrebleDb by remember(session.projectId) { mutableStateOf(0f) }
    var longRoomPercent by remember(session.projectId) { mutableStateOf(25) }
    var ringSummary by remember(session.projectId) { mutableStateOf("") }
    var silencePauses by remember(session.projectId) { mutableStateOf<List<com.example.audio.SilenceSpan>>(emptyList()) }
    var silenceScanning by remember(session.projectId) { mutableStateOf(false) }
    /** The threshold the last automatic set chose, so the panel can say it was set from the recording. */
    var autoSilenceThresholdDb by remember(session.projectId) { mutableStateOf<Float?>(null) }
    var silenceScanProgress by remember(session.projectId) { mutableStateOf(0) }
    var roomStrength by remember(session.projectId) { mutableFloatStateOf(0.5f) }
    var ringHz by remember(session.projectId) { mutableStateOf(0.0) }
    var longUndoFiles by remember(session.projectId) { mutableStateOf<List<java.io.File>>(emptyList()) }
    var backingRecording by remember(session.projectId) { mutableStateOf<LongRecording?>(null) }
    var backingTitle by remember(session.projectId) { mutableStateOf("") }
    var backingPlaying by remember(session.projectId) { mutableStateOf(false) }
    var takeFiles by remember(session.projectId) { mutableStateOf(com.example.audio.Takes.list(context, session.projectId)) }
    var editSettings by remember(session.projectId) { mutableStateOf(session.editSettings) }
    // The effect panels keep their values here, so closing a panel no longer throws them away.
    remember(session.projectId) { EffectPanelSettingsStore.openProject(context, session.projectId) }
    // His own saved rack and EQ, so a project opens where he left them rather than at the factory.
    var fxSettings by remember(session.projectId) { mutableStateOf(FxDefaultsStore.loadFx(context) ?: session.fxSettings) }
    var selectedEq by remember(session.projectId) { mutableStateOf(FxDefaultsStore.loadEq(context)) }
    var clipboardPcm by remember(session.projectId) { mutableStateOf(session.clipboardPcm) }
    var cuePoints by remember(session.projectId) { mutableStateOf(session.cuePoints) }
    var chapters by remember(session.projectId) { mutableStateOf(listOf<Chapter>()) }
    var chapterScanBusy by remember(session.projectId) { mutableStateOf(false) }
    var chapterScanProgress by remember(session.projectId) { mutableStateOf(0) }
    var chapterSummary by remember(session.projectId) { mutableStateOf("") }

    // His saved rack and EQ are written down once the changes settle.
    LaunchedEffect(fxSettings, selectedEq) {
        kotlinx.coroutines.delay(600L)
        FxDefaultsStore.save(context, fxSettings, selectedEq)
    }
    DisposableEffect(Unit) {
        onDispose { EffectPanelSettingsStore.save(context) }
    }

    fun spokenCount(n: Int): String = when (n) {
        0 -> "No"; 1 -> "One"; 2 -> "Two"; 3 -> "Three"; 4 -> "Four"; 5 -> "Five"
        6 -> "Six"; 7 -> "Seven"; 8 -> "Eight"; 9 -> "Nine"; 10 -> "Ten"
        11 -> "Eleven"; 12 -> "Twelve"; 13 -> "Thirteen"; 14 -> "Fourteen"; 15 -> "Fifteen"
        16 -> "Sixteen"; 17 -> "Seventeen"; 18 -> "Eighteen"; 19 -> "Nineteen"; 20 -> "Twenty"
        else -> n.toString()
    }

    fun spokenMarksLeft(left: Int): String = when (left) {
        0 -> "No marks left"
        1 -> "One mark left"
        else -> spokenCount(left) + " marks left"
    }

    var learnedNoiseProfile by remember(session.projectId) { mutableStateOf(session.learnedNoiseProfile) }
    var hasChanges by remember(session.projectId) { mutableStateOf(session.hasUnsavedChanges) }
    var trimMarkersDirtySinceLastEdit by remember(session.projectId) { mutableStateOf(false) }
    var hasExplicitEndMarker by remember(session.projectId) {
        mutableStateOf(session.trimEndMs in 1L until initialDurationMs)
    }
    var gapInitialMarkMs by remember(session.projectId) { mutableStateOf<Long?>(null) }
    var playFromMovedStartMarker by remember(session.projectId) { mutableStateOf(false) }
    var isMarkerStepAuditioning by remember(session.projectId) { mutableStateOf(false) }
    var pendingSeekAfterPcmUpdate by remember(session.projectId) { mutableStateOf<Long?>(null) }

    val undoStack = remember(session.projectId) { mutableStateListOf<ShortArray>() }
    val rightUndoStack = remember(session.projectId) { mutableStateListOf<ShortArray?>() }
    // One name per snapshot, in step with the stacks, so Undo can say what it is undoing and the
    // history can list several steps back by name.
    val undoLabels = remember(session.projectId) { mutableStateListOf<String>() }
    // The other direction: what Undo has taken off, kept by name so Redo can say what it puts back.
    val redoStack = remember(session.projectId) { mutableStateListOf<ShortArray>() }
    val redoRightStack = remember(session.projectId) { mutableStateListOf<ShortArray?>() }
    val redoLabels = remember(session.projectId) { mutableStateListOf<String>() }
    var showUndoHistory by remember(session.projectId) { mutableStateOf(false) }
    val fileUndoStack = remember(session.projectId) { mutableStateListOf<File>() }
    val fileUndoDir = remember(context) { File(context.filesDir, "working_audio_undo") }
    DisposableEffect(session.projectId) {
        onDispose {
            undoStack.clear()
            rightUndoStack.clear()
            undoLabels.clear()
            redoStack.clear()
            redoRightStack.clear()
            redoLabels.clear()
            fileUndoStack.clear()
        }
    }
    var isProcessing by remember { mutableStateOf(false) }
    var liveProgress by remember { mutableStateOf(-1) }
    var liveSeconds by remember { mutableStateOf(0) }
    var isAuditioningPreview by remember { mutableStateOf(false) }
    var pendingQueueEdit by remember(session.projectId, tool) { mutableStateOf<QueuedAudioEdit?>(null) }
    var statusText by remember { mutableStateOf("") }
    var showGuideDialog by remember { mutableStateOf(false) }
    var showExportPickerDialog by remember { mutableStateOf(false) }
    var showLeaveDialog by remember { mutableStateOf(false) }

    // Viewport zoom state (NEVER auto-plays!)
    var viewportStartMs by remember { mutableLongStateOf(0L) }
    var viewportSpanMs by remember { mutableStateOf<Long?>(null) }
    var verticalZoom by remember { mutableFloatStateOf(1.0f) }
    var visualMode by remember { mutableStateOf(AudioVisualMode.WAVEFORM) }

    val isPlaying by playerManager.isPlaying.collectAsState()
    val currentPosMs by playerManager.currentPositionMs.collectAsState()

    // Where the playhead is, written down for this project, so it opens where it was left.
    LaunchedEffect(session.projectId, currentPosMs) {
        if (session.projectId.isNotBlank() && currentPosMs > 0L) {
            StudioPreferences.saveListeningPositionMs(context, session.projectId, currentPosMs)
        }
    }
    val scrubDir by playerManager.scrubDirection.collectAsState()
    val exports by mediaRepository.exportedFiles.collectAsState()
    val audioExports = remember(exports) { exports.filter { !it.isVideo } }

    // Keep PlayerManager & RecorderManager synchronized with user's StudioSettingsState
    LaunchedEffect(recordingSettings) {
        recordingSettings?.let { settings ->
            playerManager.setScrubSpeed(settings.audioScrubSpeed)
            playerManager.setPlaybackRate(settings.audioPlaybackRate)
            recorderManager.applySettings(settings)
        }
    }

    // A project opens where it was left, once, and says where that is.
    val resumeHandledFor = remember(session.projectId) { mutableStateOf(false) }
    LaunchedEffect(session.projectId, hasAudioLoaded, initialDurationMs) {
        if (resumeHandledFor.value || !hasAudioLoaded || initialDurationMs <= 4000L) return@LaunchedEffect
        val saved = StudioPreferences.loadListeningPositionMs(context, session.projectId)
        if (saved <= 2000L || saved >= initialDurationMs - 2000L) {
            resumeHandledFor.value = true
            return@LaunchedEffect
        }
        resumeHandledFor.value = true
        playerManager.seekTo(saved)
        AccessibilityHelper.announceAction(
            view,
            context,
            "Resumed where you left off, ${AccessibilityHelper.formatTimeSpoken(saved)} of ${AccessibilityHelper.formatTimeSpoken(initialDurationMs)}."
        )
    }

    // Sync the long recording card handle when opening a file-backed mono or stereo 16-bit WAV session.
    LaunchedEffect(session.projectId, session.sourceFilePath) {
        val path = session.sourceFilePath ?: return@LaunchedEffect
        if (workingPcm.isNotEmpty() || longRecording?.file?.absolutePath == path) return@LaunchedEffect
        val opened = withContext(Dispatchers.IO) {
            val file = File(path)
            val info = if (file.exists()) StreamingAudioFile.info(file) else null
            if (info != null && info.channels in 1..2) {
                LongRecording.openWav(file, info.sampleRate, info.frames, info.dataOffset, session.title, info.channels)
            } else {
                null
            }
        }
        if (opened != null && workingFilePath == path && workingPcm.isEmpty() && longRecording == null) {
            longRecording = opened
            workingSampleRate = opened.sampleRate
            workingFileDurationMs = opened.durationMs
            if (trimEndMs <= 0L) trimEndMs = opened.durationMs
            playerManager.loadRecording(opened)
        }
    }

    // Load working PCM or stream working file into PlayerManager cleanly when workspace opens or buffer changes
    LaunchedEffect(workingPcm, workingRightPcm, workingFilePath, workingSampleRate, longRecording) {
        val currentLong = longRecording
        if (isFileBacked && workingFilePath != null && currentLong != null && currentLong.file.absolutePath == workingFilePath) {
            isAuditioningPreview = false
            isMarkerStepAuditioning = false
            playerManager.loadRecording(currentLong)
        } else if (isFileBacked && workingFilePath != null) {
            isAuditioningPreview = false
            isMarkerStepAuditioning = false
            playerManager.loadUri(Uri.fromFile(File(workingFilePath!!)))
        } else if (workingPcm.isNotEmpty()) {
            isAuditioningPreview = false
            isMarkerStepAuditioning = false
            playerManager.loadPcmData(workingPcm, workingSampleRate, workingRightPcm)
            val seekTarget = pendingSeekAfterPcmUpdate
            if (seekTarget != null) {
                pendingSeekAfterPcmUpdate = null
                val dur = ((workingPcm.size.toDouble() / workingSampleRate.coerceAtLeast(8000).toDouble()) * 1000.0)
                    .toLong()
                    .coerceAtLeast(0L)
                playerManager.seekTo(seekTarget.coerceIn(0L, dur))
            }
        }
    }

    LaunchedEffect(isPlaying) {
        if (!isPlaying) {
            isMarkerStepAuditioning = false
        }
    }

    // Restore main working PCM or working file when audition preview stops so transport Play plays the real track
    LaunchedEffect(isPlaying, isAuditioningPreview) {
        if (!isPlaying && isAuditioningPreview) {
            isAuditioningPreview = false
            if (isFileBacked && workingFilePath != null) {
                playerManager.loadUri(Uri.fromFile(File(workingFilePath!!)))
            } else if (workingPcm.isNotEmpty()) {
                playerManager.loadPcmData(workingPcm, workingSampleRate, workingRightPcm)
            }
        }
    }

    var pendingRecordCallback by remember { mutableStateOf<(() -> Unit)?>(null) }
    val micPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            pendingRecordCallback?.invoke()
            pendingRecordCallback = null
        } else {
            pendingRecordCallback = null
            Toast.makeText(context, "Microphone permission is required to record audio", Toast.LENGTH_LONG).show()
        }
    }

    val openAudioFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        isProcessing = true
        scope.launch {
            try {
                val titleGuess = withContext(Dispatchers.IO) {
                    audioProcessor.queryAudioDisplayName(uri) ?: "Imported Audio"
                }
                val longWav = withContext(Dispatchers.IO) {
                    StreamingAudioFile.copyUriToWorkingWavIfLong(
                        context = context,
                        uri = uri,
                        workDir = File(context.filesDir, "working_audio"),
                        baseNameHint = titleGuess.substringBeforeLast('.')
                    )
                }
                if (longWav != null) {
                    val (file, wavInfo) = longWav
                    val openedWav = if (wavInfo.channels in 1..2) {
                        LongRecording.openWav(file, wavInfo.sampleRate, wavInfo.frames, wavInfo.dataOffset, titleGuess, wavInfo.channels)
                    } else {
                        null
                    }
                    longRecording?.delete()
                    longRecording = openedWav
                    longUndoFiles = emptyList()
                    undoStack.clear()
                    rightUndoStack.clear()
                    undoLabels.clear()
                    redoStack.clear()
                    redoRightStack.clear()
                    redoLabels.clear()
                    fileUndoStack.clear()
                    workingTitle = titleGuess
                    workingBaseFile = titleGuess.substringBeforeLast('.')
                    workingPcm = ShortArray(0)
                    workingRightPcm = null
                    workingFilePath = file.absolutePath
                    workingFileDurationMs = wavInfo.durationMs
                    workingSampleRate = wavInfo.sampleRate
                    trimStartMs = 0L
                    trimEndMs = wavInfo.durationMs
                    longMarkStartMs = -1L
                    longMarkEndMs = -1L
                    trimMarkersDirtySinceLastEdit = false
                    hasExplicitEndMarker = false
                    gapInitialMarkMs = null
                    playFromMovedStartMarker = false
                    pendingSeekAfterPcmUpdate = null
                    viewportSpanMs = null
                    openedWav?.let { playerManager.loadRecording(it) }
                    hasChanges = true
                    AccessibilityHelper.announceAction(
                        view,
                        context,
                        if (openedWav != null) {
                            val chNote = if (wavInfo.channels == 2) " in stereo" else ""
                            "Loaded " + titleGuess + chNote + ". This is a long recording. The long recording card below has its edits: keep the marked range, delete it, silence it, insert a pause, split, and save."
                        } else {
                            "Loaded $titleGuess"
                        }
                    )
                    return@launch
                }
                val lengthMs = withContext(Dispatchers.IO) {
                    LongRecordingDecoder.durationMs(context, uri)
                }
                if (LongRecording.isLong(lengthMs)) {
                    var quarter = -1
                    val prepared = withContext(Dispatchers.IO) {
                        LongRecordingDecoder.decode(context, uri, StudioAudioProcessor.SAMPLE_RATE, titleGuess) { progress ->
                            val step = ((progress * 100f).toInt() / 25) * 25
                            if (step > quarter && step < 100) {
                                quarter = step
                                AccessibilityHelper.announceAction(view, context, "Preparing the recording, " + step + " percent.")
                            }
                        }
                    }
                    if (prepared == null) {
                        AccessibilityHelper.announceAction(view, context, "This recording could not be prepared. Try a different file.")
                        return@launch
                    }
                    longRecording?.delete()
                    longRecording = prepared
                    workingFilePath = null
                    workingFileDurationMs = 0L
                    undoStack.clear()
                    rightUndoStack.clear()
                    undoLabels.clear()
                    redoStack.clear()
                    redoRightStack.clear()
                    redoLabels.clear()
                    fileUndoStack.clear()
                    workingTitle = titleGuess
                    workingBaseFile = titleGuess.substringBeforeLast('.')
                    workingPcm = ShortArray(0)
                    workingRightPcm = null
                    workingSampleRate = prepared.sampleRate
                    trimStartMs = 0L
                    trimEndMs = prepared.durationMs
                    playerManager.loadRecording(prepared)
                    hasChanges = false
                    AccessibilityHelper.announceAction(
                        view,
                        context,
                        "Loaded " + titleGuess + ". This is a long recording. The long recording card below has its edits: keep the marked range, delete it, silence it, insert a pause, split, and save."
                    )
                    return@launch
                }
                val (stereoPair, decoded, title) = withContext(Dispatchers.IO) {
                    val stereo = audioProcessor.decodeUriToStereoPcm(uri, StudioAudioProcessor.SAMPLE_RATE)
                    val pcmRes = stereo?.first ?: audioProcessor.decodeUriToPcm(uri, StudioAudioProcessor.SAMPLE_RATE)
                    Triple(stereo, pcmRes, titleGuess)
                }
                val sr = StudioAudioProcessor.SAMPLE_RATE
                val newDur = ((decoded.size.toDouble() / sr.toDouble()) * 1000.0).toLong()
                if (decoded.isNotEmpty()) {
                    val decodedRight = stereoPair?.second?.takeIf { it.size == decoded.size }
                    longRecording?.delete()
                    longRecording = null
                    longUndoFiles = emptyList()
                    undoStack.clear()
                    rightUndoStack.clear()
                    undoLabels.clear()
                    redoStack.clear()
                    redoRightStack.clear()
                    redoLabels.clear()
                    workingTitle = title
                    workingBaseFile = title.substringBeforeLast('.')
                    workingFilePath = null
                    workingFileDurationMs = 0L
                    fileUndoStack.clear()
                    workingPcm = decoded
                    workingRightPcm = decodedRight
                    workingSampleRate = sr
                    trimStartMs = 0L
                    trimEndMs = newDur
                    trimMarkersDirtySinceLastEdit = false
                    hasExplicitEndMarker = false
                    gapInitialMarkMs = null
                    playFromMovedStartMarker = false
                    pendingSeekAfterPcmUpdate = null
                    viewportSpanMs = null
                    hasChanges = true
                    AccessibilityHelper.announceAction(
                        view,
                        context,
                        if (decodedRight != null) "Loaded $title in stereo" else "Loaded $title"
                    )
                } else {
                    Toast.makeText(context, "Could not decode selected audio file.", Toast.LENGTH_LONG).show()
                }
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                val msg = if (t is OutOfMemoryError) {
                    "Not enough memory to load this audio file."
                } else {
                    "Failed to load audio: ${t.localizedMessage ?: "Unsupported format"}"
                }
                AccessibilityHelper.announceAction(view, context, msg)
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            } finally {
                isProcessing = false
            }
        }
    }

    fun pushUndoSnapshot(snapshot: ShortArray, rightSnapshot: ShortArray? = null, label: String = "Edit") {
        if (snapshot.isEmpty()) return
        undoStack.add(snapshot)
        rightUndoStack.add(rightSnapshot?.takeIf { it.size == snapshot.size })
        undoLabels.add(label.ifBlank { "Edit" })
        // A new change makes the forward steps impossible, so they go.
        redoStack.clear()
        redoRightStack.clear()
        redoLabels.clear()
        while (undoStack.size > 5 || (undoStack.size > 1 && undoStack.sumOf { it.size.toLong() } > 6_000_000L)) {
            undoStack.removeAt(0)
            if (rightUndoStack.isNotEmpty()) rightUndoStack.removeAt(0)
            if (undoLabels.isNotEmpty()) undoLabels.removeAt(0)
        }
    }

    // The state being left behind is put back on the stack with the same name, so a step can be
    // taken in either direction and still be called what it is.
    fun applyRestoredPcm(target: ShortArray, targetRight: ShortArray?) {
        val dur = ((target.size.toDouble() / workingSampleRate.toDouble()) * 1000.0).toLong()
        workingFilePath = null
        workingFileDurationMs = 0L
        workingPcm = target
        workingRightPcm = targetRight?.takeIf { it.size == target.size }
        trimStartMs = 0L
        trimEndMs = dur
        trimMarkersDirtySinceLastEdit = false
        hasExplicitEndMarker = false
        gapInitialMarkMs = null
        playFromMovedStartMarker = false
        pendingSeekAfterPcmUpdate = null
        hasChanges = true
    }

    fun undoOneMemoryStep(): String? {
        if (undoStack.isEmpty()) return null
        val prev = undoStack.removeAt(undoStack.lastIndex)
        val prevRight = if (rightUndoStack.isNotEmpty()) rightUndoStack.removeAt(rightUndoStack.lastIndex) else null
        val name = if (undoLabels.isNotEmpty()) undoLabels.removeAt(undoLabels.lastIndex) else "Edit"
        if (workingPcm.isNotEmpty()) {
            redoStack.add(workingPcm)
            redoRightStack.add(workingRightPcm)
            redoLabels.add(name)
        }
        applyRestoredPcm(prev, prevRight)
        return name
    }

    fun redoOneMemoryStep(): String? {
        if (redoStack.isEmpty()) return null
        val next = redoStack.removeAt(redoStack.lastIndex)
        val nextRight = if (redoRightStack.isNotEmpty()) redoRightStack.removeAt(redoRightStack.lastIndex) else null
        val name = if (redoLabels.isNotEmpty()) redoLabels.removeAt(redoLabels.lastIndex) else "Edit"
        if (workingPcm.isNotEmpty()) {
            undoStack.add(workingPcm)
            rightUndoStack.add(workingRightPcm)
            undoLabels.add(name)
        }
        applyRestoredPcm(next, nextRight)
        return name
    }

    fun applyTransform(
        announcement: String,
        resetTrimFlags: Boolean = true,
        postEditStartMs: Long? = null,
        postEditSeekMs: Long? = null,
        /**
         * When the effect has a block transform, the audio in memory is run through it a slice at a
         * time and each slice reports how far along the work is, so the percentage is real instead
         * of the elapsed seconds. The transform keeps its own state between slices, so the result
         * is the same as the whole-array call, which stays as the fallback if anything goes wrong.
         */
        countedFactory: (() -> StreamingAudioFile.BlockTransform)? = null,
        /**
         * A transform that has to see both channels together, such as loudness normalisation, which
         * measures the stereo pair as one recording and gives both channels the same gain. When it
         * is given, a stereo recording runs it instead of the per-channel [transform].
         */
        stereoPair: ((ShortArray, ShortArray) -> Pair<ShortArray, ShortArray>)? = null,
        transform: (ShortArray) -> ShortArray
    ) {
        if (isProcessing) {
            AccessibilityHelper.announceAction(
                view,
                context,
                "One moment, something else is still running. The change was not applied."
            )
            return
        }
        if (longRecording != null) {
            AccessibilityHelper.announceAction(
                view,
                context,
                "Effects on a long recording are coming. Use the long recording card for keep, delete, silence, insert a pause, split and save."
            )
            return
        }
        val sourceSnapshot = workingPcm
        val rightSnapshot = workingRightPcm?.takeIf { it.size == sourceSnapshot.size }
        val srSnapshot = workingSampleRate
        val prevDuration = initialDurationMs
        val countedRun: ((ShortArray) -> ShortArray)? = countedFactory?.let { factory ->
            { src ->
                try {
                    StreamingAudioFile.processInMemory(src, srSnapshot, factory()) { percent ->
                        EffectProgress.report(percent)
                    }
                } catch (t: Throwable) {
                    if (t is kotlinx.coroutines.CancellationException) throw t
                    EffectProgress.clear()
                    transform(src)
                }
            }
        }
        val runOne: (ShortArray) -> ShortArray = countedRun ?: transform
        if (rightSnapshot != null) {
            // Said before the work, not after: on a stereo recording the result is mono whenever
            // the effect changes the length of a channel, and he should know that before committing.
            AccessibilityHelper.announceAction(
                view,
                context,
                "This recording is stereo. Both channels are processed, and if the effect changes their length the result will be mono."
            )
        }
        isProcessing = true
        liveProgress = -1
        liveSeconds = 0
        com.example.audio.ProcessingKeepAlive.begin(context, announcement)
        scope.launch {
            try {
                val what = announcement.removePrefix("Applied ").ifBlank { "The change" }
                var monoFallbackNote = ""
                val (out, outRight) = EffectSpeech.track(view, context, what, onTick = { percent, seconds ->
                    liveProgress = percent
                    liveSeconds = seconds
                }) {
                    withContext(Dispatchers.Default) {
                        if (rightSnapshot != null) {
                            val pairFn = stereoPair
                            if (pairFn != null) {
                                val pair = pairFn(sourceSnapshot, rightSnapshot)
                                if (pair.first.size == pair.second.size) {
                                    pair.first to pair.second
                                } else {
                                    monoFallbackNote = " This effect changed channel lengths, so it ran in mono."
                                    val monoMix = ShortArray(sourceSnapshot.size) { i ->
                                        ((sourceSnapshot[i].toInt() + rightSnapshot[i].toInt()) / 2).toShort()
                                    }
                                    runOne(monoMix) to null
                                }
                            } else {
                                val leftOut = runOne(sourceSnapshot)
                                val rightOut = runOne(rightSnapshot)
                                if (leftOut.size == rightOut.size) {
                                    leftOut to rightOut
                                } else {
                                    monoFallbackNote = " This effect changed channel lengths, so it ran in mono."
                                    val monoMix = ShortArray(sourceSnapshot.size) { i ->
                                        ((sourceSnapshot[i].toInt() + rightSnapshot[i].toInt()) / 2).toShort()
                                    }
                                    runOne(monoMix) to null
                                }
                            }
                        } else {
                            runOne(sourceSnapshot) to null
                        }
                    }
                }
                pushUndoSnapshot(
                    sourceSnapshot,
                    rightSnapshot,
                    label = announcement.removePrefix("Applied ").ifBlank { "Edit" }
                )
                val newDur = ((out.size.toDouble() / srSnapshot.toDouble()) * 1000.0).toLong().coerceAtLeast(0L)
                if (out.isEmpty()) {
                    playerManager.stop()
                }
                workingPcm = out
                workingRightPcm = outRight
                pendingQueueEdit = null
                if (resetTrimFlags) {
                    trimMarkersDirtySinceLastEdit = false
                    hasExplicitEndMarker = false
                    gapInitialMarkMs = null
                    playFromMovedStartMarker = false
                }
                if (postEditStartMs != null) {
                    val targetPos = postEditStartMs.coerceIn(0L, newDur)
                    trimStartMs = targetPos
                    trimEndMs = newDur
                    pendingSeekAfterPcmUpdate = targetPos
                } else {
                    trimStartMs = trimStartMs.coerceIn(0L, newDur)
                    trimEndMs = if (trimEndMs == prevDuration || trimEndMs > newDur) newDur else trimEndMs.coerceIn(trimStartMs, newDur)
                    // Only an edit that asks for a spot moves the playhead. Everything else keeps
                    // starting at zero, exactly as it does today.
                    postEditSeekMs?.let { pendingSeekAfterPcmUpdate = it.coerceIn(0L, newDur) }
                }
                hasChanges = true
                val applied = if (out.isEmpty()) {
                    "$announcement (track is now empty — tap Undo to restore)"
                } else {
                    announcement.trimEnd('.', ' ') + ". " + AFTER_APPLY_WORDS
                }
                val finalMsg = applied + monoFallbackNote
                statusText = finalMsg
                if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.CLICK)
                AccessibilityHelper.announceAction(view, context, finalMsg)
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                val msg = if (t is OutOfMemoryError) {
                    "Not enough memory to process this selection. Try a shorter segment."
                } else {
                    "Processing failed: ${t.localizedMessage ?: "Audio error"}"
                }
                AccessibilityHelper.announceAction(view, context, msg)
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            } finally {
                EffectProgress.clear()
                liveProgress = -1
                liveSeconds = 0
                com.example.audio.ProcessingKeepAlive.end(context)
                isProcessing = false
            }
        }
    }

    fun pushFileUndoSnapshot(file: File) {
        if (!file.exists()) return
        fileUndoStack.add(file)
        while (fileUndoStack.size > 2) {
            val evicted = fileUndoStack.removeAt(0)
            if (evicted.absolutePath != workingFilePath && evicted.absolutePath != session.sourceFilePath) {
                try {
                    if (evicted.parentFile?.absolutePath == fileUndoDir.absolutePath) {
                        evicted.delete()
                    }
                } catch (_: Throwable) {
                }
            }
        }
    }

    /**
     * Keeps a copy of a long recording's work file before a change, so it can be put back.
     * The copy itself runs off the main thread; the list of copies is updated on it.
     */
    suspend fun snapshotLongRecording() {
        val recording = longRecording ?: return
        val previous = longUndoFiles
        val target = withContext(Dispatchers.IO) {
            try {
                val folder = java.io.File(context.cacheDir, "long_undo")
                folder.mkdirs()
                val file = java.io.File(folder, "snapshot_" + System.currentTimeMillis() + ".pcm")
                recording.copyTo(file)
                file
            } catch (_: Throwable) {
                null
            }
        }
        if (target == null) return
        val kept = (previous + target).takeLast(1)
        longUndoFiles = kept
        withContext(Dispatchers.IO) {
            for (old in previous) {
                if (!kept.contains(old)) {
                    try {
                        old.delete()
                    } catch (_: Throwable) {
                    }
                }
            }
        }
    }

    /**
     * Keeps the file a change leaves behind as the undo copy, instead of copying the whole
     * recording a second time. The file-to-file runner writes a new file, so this one stays.
     */
    fun rememberFileUndo(file: File) {
        val previous = longUndoFiles
        val kept = (previous + file).takeLast(2)
        longUndoFiles = kept
        for (old in previous) {
            if (kept.contains(old)) continue
            if (old.absolutePath == workingFilePath || old.absolutePath == session.sourceFilePath) continue
            if (old.parentFile?.absolutePath == fileUndoDir.absolutePath) {
                try {
                    old.delete()
                } catch (_: Throwable) {
                }
            }
        }
    }

    /**
     * Opens an undo copy whichever way it was kept: a raw snapshot of the samples, or a whole WAV
     * the file-to-file runner left behind.
     */
    fun openUndoFile(file: File, reference: LongRecording): LongRecording? {
        val info = StreamingAudioFile.info(file)
        return if (info != null) {
            LongRecording.openWav(
                file,
                info.sampleRate,
                info.frames,
                info.dataOffset,
                reference.title,
                info.channels
            )
        } else {
            LongRecording.open(file, reference.sampleRate, reference.title, reference.channels)
        }
    }

    fun applyStreamTransform(
        announcement: String,
        transformFactory: () -> StreamingAudioFile.BlockTransform,
        fallbackTransform: (ShortArray) -> ShortArray
    ) {
        val currentFilePath = workingFilePath
        val currentFile = currentFilePath?.let { File(it) }?.takeIf { it.exists() }
        val exceedsThreshold = currentFile != null ||
            workingPcm.size.toLong() > StreamingAudioFile.thresholdSamples(workingSampleRate)

        // A short recording takes the in-memory path, through the same block transform a slice at
        // a time, so it says a real percentage. A recording with no block transform keeps the
        // exact path it has today.
        if (!exceedsThreshold) {
            applyTransform(
                announcement,
                resetTrimFlags = true,
                transform = fallbackTransform,
                countedFactory = transformFactory
            )
            return
        }

        if (isProcessing) return
        isProcessing = true
        liveProgress = 0
        liveSeconds = 0
        val srSnapshot = workingSampleRate
        val prevPcm = workingPcm
        val baseHint = (workingBaseFile ?: "audio").replace(Regex("[^A-Za-z0-9._-]"), "_").take(36).ifBlank { "audio" }

        scope.launch {
            // Nothing in this body may leave the screen busy: the finally below always clears it.
            var handedOff = false
            var swapped = false
            try {
            var tempInput: File? = null
            var streamedOk = false
            var outputFile: File? = null
            var outputInfo: StreamingAudioFile.WavInfo? = null
            var lastQuarter = 0
            try {
                val inputFile = currentFile ?: withContext(Dispatchers.IO) {
                    val tmp = File(fileUndoDir.apply { mkdirs() }, "${baseHint}_in_${System.currentTimeMillis()}.wav")
                    // Both channels go into the work file, so an effect that runs a slice at a
                    // time keeps a stereo take stereo instead of reading the left channel alone.
                    val rightSnapshot = workingRightPcm?.takeIf { it.size == prevPcm.size }
                    if (rightSnapshot != null) {
                        audioProcessor.writeWavStereoFile(tmp, prevPcm, rightSnapshot, srSnapshot)
                    } else {
                        audioProcessor.writeWavFile(tmp, prevPcm, srSnapshot, 1)
                    }
                    tempInput = tmp
                    tmp
                }
                val out = File(fileUndoDir.apply { mkdirs() }, "${baseHint}_fx_${System.currentTimeMillis()}.wav")
                streamedOk = withContext(Dispatchers.IO) {
                    StreamingAudioFile.processWithProgress(
                        input = inputFile,
                        output = out,
                        transformFactory = transformFactory
                    ) { pct ->
                        liveProgress = pct
                        val quarter = when {
                            pct >= 100 -> 4
                            pct >= 75 -> 3
                            pct >= 50 -> 2
                            pct >= 25 -> 1
                            else -> 0
                        }
                        if (quarter > lastQuarter) {
                            lastQuarter = quarter
                            AccessibilityHelper.announceAction(view, context, "Processing ${quarter * 25}%")
                        }
                    }
                }
                if (streamedOk) {
                    outputFile = out
                    outputInfo = withContext(Dispatchers.IO) { StreamingAudioFile.info(out) }
                } else {
                    try { if (out.exists()) out.delete() } catch (_: Throwable) {}
                }
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                streamedOk = false
            }

            if (streamedOk && outputFile != null && outputInfo != null) {
                val outFile = outputFile
                val outInfo = outputInfo
                // The runner writes a new file and leaves this one untouched, so this file is
                // already the undo copy. Keeping it beats copying a whole recording a second time.
                AccessibilityHelper.announceAction(view, context, "The effect is done. Finishing the file now.")
                if (currentFile != null) {
                    if (longRecording != null) {
                        rememberFileUndo(currentFile)
                    } else {
                        pushFileUndoSnapshot(currentFile)
                    }
                } else if (prevPcm.isNotEmpty()) {
                    pushUndoSnapshot(prevPcm)
                }
                try { tempInput?.delete() } catch (_: Throwable) {}
                val newLongRec = if (outInfo.channels in 1..2) {
                    LongRecording.openWav(outFile, outInfo.sampleRate, outInfo.frames, outInfo.dataOffset, workingTitle, outInfo.channels)
                } else {
                    null
                }
                if (newLongRec != null) {
                    // The file being replaced may be the undo copy now, so it is left alone.
                    if (longUndoFiles.none { it.absolutePath == currentFile?.absolutePath }) {
                        longRecording?.delete()
                    }
                    longRecording = newLongRec
                }
                workingFilePath = outFile.absolutePath
                workingFileDurationMs = outInfo.durationMs
                workingSampleRate = outInfo.sampleRate
                workingPcm = ShortArray(0)
                workingRightPcm = null
                trimStartMs = trimStartMs.coerceIn(0L, outInfo.durationMs)
                trimEndMs = if (trimEndMs <= 0L || trimEndMs > outInfo.durationMs) outInfo.durationMs else trimEndMs
                trimMarkersDirtySinceLastEdit = false
                hasExplicitEndMarker = false
                gapInitialMarkMs = null
                playFromMovedStartMarker = false
                pendingQueueEdit = null
                if (newLongRec != null) {
                    playerManager.loadRecording(newLongRec)
                }
                swapped = true
                hasChanges = true
                statusText = announcement
                if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.CLICK)
                AccessibilityHelper.announceAction(view, context, announcement)
                EffectProgress.clear()
                liveProgress = -1
                liveSeconds = 0
                isProcessing = false
            } else {
                // Streaming failed: fall back to the existing in-memory path rather than failing the edit.
                try { tempInput?.delete() } catch (_: Throwable) {}
                EffectProgress.clear()
                liveProgress = -1
                liveSeconds = 0
                if (prevPcm.isNotEmpty()) {
                    handedOff = true
                    isProcessing = false
                    applyTransform(announcement, resetTrimFlags = true, transform = fallbackTransform)
                } else if (currentFile != null) {
                    try {
                        val stereoDecoded = withContext(Dispatchers.IO) {
                            audioProcessor.decodeUriToStereoPcm(Uri.fromFile(currentFile), srSnapshot)
                        }
                        val decoded = stereoDecoded?.first ?: withContext(Dispatchers.IO) {
                            audioProcessor.decodeUriToPcm(Uri.fromFile(currentFile), srSnapshot)
                        }
                        longRecording?.delete()
                        longRecording = null
                        longUndoFiles = emptyList()
                        workingPcm = decoded
                        workingRightPcm = stereoDecoded?.second?.takeIf { it.size == decoded.size }
                        workingFilePath = null
                        workingFileDurationMs = 0L
                        handedOff = true
                        isProcessing = false
                        applyTransform(announcement, resetTrimFlags = true, transform = fallbackTransform)
                    } catch (t: Throwable) {
                        if (t is kotlinx.coroutines.CancellationException) throw t
                        val msg = if (t is OutOfMemoryError) {
                            "Not enough memory to process this recording."
                        } else {
                            "Processing failed: ${t.localizedMessage ?: "Audio error"}"
                        }
                        AccessibilityHelper.announceAction(view, context, msg)
                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        isProcessing = false
                    }
                } else {
                    isProcessing = false
                }
            }
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                val spokenFailure = if (swapped) {
                    "The effect was applied and saved. Reopen the recording to carry on."
                } else {
                    "That effect could not be finished. Your recording has not been changed."
                }
                val failure = com.example.util.StudioErrorReport.report(
                    context,
                    announcement,
                    t,
                    "The file-to-file effect stopped after it had started. The session was " +
                        (if (swapped) "already on the new file." else "still on the original file."),
                    spokenFailure
                )
                AccessibilityHelper.announceAction(view, context, failure.spoken)
                Toast.makeText(context, failure.spoken, Toast.LENGTH_LONG).show()
            } finally {
                if (!handedOff) {
                    EffectProgress.clear()
                    liveProgress = -1
                    liveSeconds = 0
                    isProcessing = false
                }
            }
        }
    }


    /** Says a decibel setting the way a person would. */
    fun spokenDecibels(value: Float): String = when {
        value > 0f -> "plus " + value.toInt() + " decibels"
        value < 0f -> "minus " + (-value).toInt() + " decibels"
        else -> "no change"
    }

    /**
     * Writes a card-edited raw work file out as a new working WAV off the main thread so the card
     * and the played audio stay identical. Deletes the temporary raw file when [deleteSourceOnFinish]
     * is true; on failure deletes any partial WAV and leaves the caller's existing audio untouched.
     */
    suspend fun commitLongRecordingToWorkingWav(
        next: LongRecording,
        deleteSourceOnFinish: Boolean = true
    ): Pair<File, LongRecording>? {
        val baseHint = (workingBaseFile ?: "audio")
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .take(36)
            .ifBlank { "audio" }
        return withContext(Dispatchers.IO) {
            val targetWav = File(fileUndoDir.apply { mkdirs() }, "${baseHint}_card_${System.currentTimeMillis()}.wav")
            try {
                next.saveWav(targetWav)
                val info = StreamingAudioFile.info(targetWav)
                val wavRec = if (info != null && info.channels in 1..2) {
                    LongRecording.openWav(targetWav, info.sampleRate, info.frames, info.dataOffset, next.title, info.channels)
                } else {
                    null
                }
                if (wavRec == null) {
                    try { targetWav.delete() } catch (_: Throwable) {}
                    if (deleteSourceOnFinish) next.delete()
                    null
                } else {
                    if (deleteSourceOnFinish && next.file.absolutePath != targetWav.absolutePath) {
                        next.delete()
                    }
                    targetWav to wavRec
                }
            } catch (_: Throwable) {
                try { targetWav.delete() } catch (_: Throwable) {}
                if (deleteSourceOnFinish) next.delete()
                null
            }
        }
    }

    /** Puts a long recording back the way it was before the last change. */
    fun undoLongRecording() {
        val recording = longRecording ?: return
        if (isProcessing) return
        val newest = longUndoFiles.lastOrNull()
        if (newest == null) {
            AccessibilityHelper.announceAction(view, context, "There is nothing to undo on this recording.")
            return
        }
        val restored = openUndoFile(newest, recording)
        if (restored == null) {
            AccessibilityHelper.announceAction(view, context, "The undo copy could not be opened, so the recording is unchanged.")
            return
        }
        if (isFileBacked) {
            scope.launch {
                isProcessing = true
                try {
                    val committed = commitLongRecordingToWorkingWav(restored, deleteSourceOnFinish = false)
                    if (committed == null) {
                        AccessibilityHelper.announceAction(
                            view,
                            context,
                            "The change could not be saved, so the recording is as it was."
                        )
                        return@launch
                    }
                    val (newWavFile, newWavRec) = committed
                    longUndoFiles = longUndoFiles.dropLast(1)
                    withContext(Dispatchers.IO) {
                        val ours = newest.parentFile?.absolutePath == fileUndoDir.absolutePath &&
                            newest.absolutePath != session.sourceFilePath
                        if (ours) {
                            try { newest.delete() } catch (_: Throwable) {}
                        }
                    }
                    workingFilePath = newWavFile.absolutePath
                    workingFileDurationMs = newWavRec.durationMs
                    workingSampleRate = newWavRec.sampleRate
                    longRecording = newWavRec
                    trimStartMs = 0L
                    trimEndMs = newWavRec.durationMs
                    longMarkStartMs = -1L
                    longMarkEndMs = -1L
                    playerManager.loadRecording(newWavRec)
                    hasChanges = true
                    AccessibilityHelper.announceAction(view, context, "Undone. The recording is as it was before the last change.")
                } finally {
                    isProcessing = false
                }
            }
            return
        }
        longUndoFiles = longUndoFiles.dropLast(1)
        longRecording = restored
        trimStartMs = 0L
        trimEndMs = restored.durationMs
        longMarkStartMs = -1L
        longMarkEndMs = -1L
        playerManager.loadRecording(restored)
        hasChanges = true
        AccessibilityHelper.announceAction(view, context, "Undone. The recording is as it was before the last change.")
    }

    /** Finds the one ringing frequency and says it in words. */
    fun findRingingTone() {
        val recording = longRecording
        val rate = workingSampleRate.coerceAtLeast(8000)
        val hasRange = trimEndMs > trimStartMs
        val from = if (hasRange) (trimStartMs.toDouble() / 1000.0 * rate).toInt() else 0
        val to = if (hasRange) (trimEndMs.toDouble() / 1000.0 * rate).toInt() else workingPcm.size
        scope.launch {
            isProcessing = true
            try {
                val tone = withContext(Dispatchers.Default) {
                    if (recording != null) {
                        ToneFinder.findIn(recording)
                    } else {
                        ToneFinder.find(workingPcm, rate, from, to)
                    }
                }
                if (tone == null) {
                    ringHz = 0.0
                    ringSummary = "No single ringing tone stood out in this recording."
                } else {
                    ringHz = tone.frequencyHz
                    ringSummary = ToneFinder.sentence(tone)
                }
                AccessibilityHelper.announceAction(view, context, ringSummary)
            } catch (_: Throwable) {
                ringHz = 0.0
                ringSummary = "The ringing tone could not be found."
                AccessibilityHelper.announceAction(view, context, ringSummary)
            } finally {
                isProcessing = false
            }
        }
    }

    /** Finds the pauses in the open recording and starts a chapter where the words come back. */
    fun findChapters(thresholdDb: Float, minPauseMs: Long, minChapterMs: Long) {
        val recording = longRecording
        val rate = workingSampleRate.coerceAtLeast(8000)
        val shortPcm = workingPcm
        if (recording == null && shortPcm.isEmpty()) {
            AccessibilityHelper.announceAction(view, context, "Open or record something first, then find its chapters.")
            return
        }
        scope.launch {
            chapterScanBusy = true
            chapterScanProgress = 0
            chapterSummary = ""
            AccessibilityHelper.announceAction(view, context, "Finding chapters. Starting.")
            try {
                val found = withContext(Dispatchers.Default) {
                    if (recording != null) {
                        com.example.audio.ChapterFinder.findIn(recording, thresholdDb, minPauseMs, minChapterMs) { percent ->
                            chapterScanProgress = percent
                        }
                    } else {
                        com.example.audio.ChapterFinder.find(shortPcm, rate, thresholdDb, minPauseMs, minChapterMs) { percent ->
                            chapterScanProgress = percent
                        }
                    }
                }
                chapters = found
                chapterSummary = com.example.audio.ChapterFinder.sentence(found)
                chapterScanProgress = 100
                AccessibilityHelper.announceAction(view, context, chapterSummary)
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                chapters = emptyList()
                chapterSummary = "The chapters could not be found: " + (t.localizedMessage ?: "unknown error")
                AccessibilityHelper.announceAction(view, context, chapterSummary)
            } finally {
                chapterScanBusy = false
            }
        }
    }

    /** Cuts the frequency that was found, with a notch, without drawing anything. */
    fun cutRingingTone() {
        val hz = ringHz
        if (hz <= 0.0) return
        val recording = longRecording
        if (recording != null) {
            AccessibilityHelper.announceAction(
                view,
                context,
                "Cutting a single frequency on a long recording is coming. Reduce the Room works on it now."
            )
            return
        }
        val rate = workingSampleRate.coerceAtLeast(8000)
        applyTransform("Cut the ringing tone") { src ->
            com.example.audio.StudioAudioProcessor.applySpectrumCut(src, hz.toFloat(), 0.5f, 18f, rate)
        }
    }


    val backingTrackLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { picked ->
        if (picked == null) return@rememberLauncherForActivityResult
        scope.launch {
            isProcessing = true
            try {
                val guess = withContext(Dispatchers.IO) {
                    audioProcessor.queryAudioDisplayName(picked) ?: "Backing track"
                }
                val prepared = withContext(Dispatchers.IO) {
                    LongRecordingDecoder.decode(context, picked, StudioAudioProcessor.SAMPLE_RATE, guess)
                }
                if (prepared == null) {
                    AccessibilityHelper.announceAction(view, context, "That backing track could not be prepared. Try a different file.")
                    return@launch
                }
                backingRecording?.delete()
                backingRecording = prepared
                backingTitle = guess
                backingPlaying = false
                AccessibilityHelper.announceAction(
                    view,
                    context,
                    "Backing track ready: " + guess + ". Press Play the Backing Track, then start recording."
                )
            } finally {
                isProcessing = false
            }
        }
    }

    /** Speaks progress at each quarter while a long effect runs. */
    fun longProgress(label: String): (Int) -> Unit {
        // A chunked pass reports whatever number it happens to reach, so waiting for an exact 25
        // meant most effects never spoke at all. Speak each quarter the first time it is passed.
        var spoken = 0
        return { percent ->
            val quarter = (percent.coerceIn(0, 100) / 25) * 25
            if (quarter > spoken && quarter > 0) {
                spoken = quarter
                view.post {
                    AccessibilityHelper.announceAction(view, context, label + ", " + quarter + " percent.")
                }
            }
        }
    }

    /** Runs one of the long recording effects off the main thread and swaps in the result. */
    fun applyLongEffect(
        label: String,
        doneLine: (() -> String)? = null,
        work: (LongRecording, (Int) -> Unit) -> LongRecording?
    ) {
        val current = longRecording ?: return
        if (isProcessing) {
            AccessibilityHelper.announceAction(view, context, "One moment, something else is still running.")
            com.example.util.StudioErrorReport.report(
                context,
                label,
                null,
                "Pressed while another operation was still running.",
                "One moment, something else is still running."
            )
            return
        }
        AccessibilityHelper.announceAction(view, context, label + ". Starting.")
        scope.launch {
            isProcessing = true
            // Keep the work alive with the notification the platform requires, so the screen going
            // off or the app going to the background cannot stop it or lose it.
            com.example.audio.ProcessingKeepAlive.begin(context, label)
            // A slow pass used to be silent from the press to the end. Say it is still going, every
            // ten seconds, so a long effect can never look like a dead button.
            val ticker = launch {
                var seconds = 0
                while (true) {
                    kotlinx.coroutines.delay(10_000L)
                    seconds += 10
                    view.post {
                        AccessibilityHelper.announceAction(view, context, "Still working, " + seconds + " seconds.")
                    }
                }
            }
            try {
                snapshotLongRecording()
                val next = withContext(Dispatchers.Default) { work(current, longProgress(label)) }
                if (next == null) {
                    AccessibilityHelper.announceAction(view, context, "That effect could not be applied, so the recording is as it was.")
                    return@launch
                }
                val finalRec: LongRecording
                if (isFileBacked && next !== current) {
                    val committed = commitLongRecordingToWorkingWav(next)
                    if (committed == null) {
                        AccessibilityHelper.announceAction(
                            view,
                            context,
                            "The change could not be saved, so the recording is as it was."
                        )
                        return@launch
                    }
                    val (newWavFile, newWavRec) = committed
                    workingFilePath = newWavFile.absolutePath
                    workingFileDurationMs = newWavRec.durationMs
                    workingSampleRate = newWavRec.sampleRate
                    finalRec = newWavRec
                } else {
                    finalRec = next
                }
                longRecording = finalRec
                longMarkStartMs = -1L
                longMarkEndMs = -1L
                trimStartMs = 0L
                trimEndMs = finalRec.durationMs
                playerManager.loadRecording(finalRec)
                hasChanges = true
                val line = doneLine?.invoke()
                AccessibilityHelper.announceAction(
                    view,
                    context,
                    if (line.isNullOrBlank()) label + ". Done. " + AFTER_APPLY_WORDS else line.trimEnd('.', ' ') + ". " + AFTER_APPLY_WORDS
                )
                if (next !== current) current.delete()
            } catch (t: Throwable) {
                com.example.util.StudioErrorReport.report(
                    context,
                    label,
                    t,
                    "The long effect stopped.",
                    "That effect could not be applied, so the recording is as it was."
                )
                AccessibilityHelper.announceAction(view, context, "That effect could not be applied, so the recording is as it was.")
            } finally {
                ticker.cancel()
                com.example.audio.ProcessingKeepAlive.end(context)
                isProcessing = false
            }
        }
    }

    /** Keeps what is open now as a take. */
    fun keepTake() {
        if (workingPcm.isEmpty()) {
            AccessibilityHelper.announceAction(view, context, "Open or record something first, then keep it as a take.")
            return
        }
        val saved = com.example.audio.Takes.save(context, session.projectId, workingPcm, workingSampleRate.coerceAtLeast(8000))
        if (saved == null) {
            AccessibilityHelper.announceAction(view, context, "The take could not be kept.")
            return
        }
        takeFiles = com.example.audio.Takes.list(context, session.projectId)
        AccessibilityHelper.announceAction(view, context, "Kept as take " + takeFiles.size + ".")
    }

    /** Replaces the marked range with a take. */
    fun useTake(index: Int) {
        val file = takeFiles.getOrNull(index) ?: return
        val loaded = com.example.audio.Takes.load(file)
        if (loaded == null) {
            AccessibilityHelper.announceAction(view, context, "That take could not be read.")
            return
        }
        val takePcm = loaded.first
        val takeRate = loaded.second
        val rate = workingSampleRate.coerceAtLeast(8000)
        if (takeRate != rate) {
            AccessibilityHelper.announceAction(view, context, "That take was made at a different sample rate, so it cannot be dropped in.")
            return
        }
        val from = (trimStartMs.toDouble() / 1000.0 * rate).toInt().coerceIn(0, workingPcm.size)
        val to = (trimEndMs.toDouble() / 1000.0 * rate).toInt().coerceIn(0, workingPcm.size)
        if (to - from < 2) {
            AccessibilityHelper.announceAction(view, context, "Mark a range first, then use the take for it.")
            return
        }
        applyTransform("Used take " + (index + 1) + " for the marked range") { base ->
            val merged = base.copyOf()
            var at = from
            var fromTake = 0
            while (at < to && fromTake < takePcm.size) {
                merged[at] = takePcm[fromTake]
                at++
                fromTake++
            }
            merged
        }
    }

    /** Vocodes the recording: a steady tone or a hiss carries the words. */
    fun vocodeRecording(withHiss: Boolean) {
        val label = if (withHiss) "Vocoded with a hiss" else "Vocoded with a tone"
        val recording = longRecording
        if (recording != null) {
            applyLongEffect(label) { rec, progress ->
                com.example.audio.Vocoder.apply(context, rec, 120f, withHiss, 1f, progress)
            }
        } else {
            val leftSrc = workingPcm
            val rightSrc = workingRightPcm?.takeIf { it.size == leftSrc.size }
            if (rightSrc != null) {
                if (isProcessing) return
                val rate = workingSampleRate.coerceAtLeast(8000)
                scope.launch {
                    isProcessing = true
                    try {
                        val (outL, outR) = withContext(Dispatchers.Default) {
                            com.example.audio.Vocoder.applyStereo(leftSrc.copyOf(), rightSrc.copyOf(), rate, 120f, withHiss, 1f)
                        }
                        pushUndoSnapshot(leftSrc, rightSrc, label = "Vocoder")
                        workingPcm = outL
                        workingRightPcm = outR
                        hasChanges = true
                        AccessibilityHelper.announceAction(view, context, label)
                    } catch (_: Throwable) {
                        AccessibilityHelper.announceAction(view, context, "That could not be applied, so the recording is as it was.")
                    } finally {
                        isProcessing = false
                    }
                }
            } else {
                applyTransform(label) { src ->
                    com.example.audio.Vocoder.apply(src, workingSampleRate.coerceAtLeast(8000), 120f, withHiss, 1f)
                }
            }
        }
    }

    /** Chooses the music that will play while recording. */
    fun chooseBackingTrack() {
        backingTrackLauncher.launch(arrayOf("audio/*"))
    }

    /** Plays the backing track so it can be recorded over. */
    fun playBackingTrack() {
        val track = backingRecording ?: return
        playerManager.loadRecording(track)
        playerManager.play()
        backingPlaying = true
        AccessibilityHelper.announceAction(
            view,
            context,
            "Playing " + backingTitle + ". Start recording now, then press Stop the Backing Track when you are done."
        )
    }

    /** Stops the backing track and puts the recording back in the player. */
    fun stopBackingTrack() {
        playerManager.stop()
        backingPlaying = false
        val main = longRecording
        if (main != null) {
            playerManager.loadRecording(main)
        } else if (workingPcm.isNotEmpty()) {
            playerManager.loadPcmData(workingPcm, workingSampleRate, workingRightPcm)
        }
        AccessibilityHelper.announceAction(view, context, "Backing track stopped.")
    }

    /** Takes some of the room off the recording, short or long. */
    fun reduceTheRoom() {
        val percent = (roomStrength * 100f).toInt()
        AccessibilityHelper.announceAction(
            view,
            context,
            "Taking room off at " + percent + " percent. Higher takes more room and more of the voice."
        )
        val recording = longRecording
        if (recording != null) {
            applyLongEffect("Reduced the room") { rec, progress ->
                com.example.audio.RoomReducer.reduce(context, rec, roomStrength, progress)
            }
        } else {
            val leftSrc = workingPcm
            val rightSrc = workingRightPcm?.takeIf { it.size == leftSrc.size }
            if (rightSrc != null) {
                if (isProcessing) return
                val rate = workingSampleRate.coerceAtLeast(8000)
                scope.launch {
                    isProcessing = true
                    try {
                        val (outL, outR) = withContext(Dispatchers.Default) {
                            com.example.audio.RoomReducer.reduceStereo(leftSrc, rightSrc, rate, roomStrength)
                        }
                        pushUndoSnapshot(leftSrc, rightSrc, label = "Room Reduction")
                        workingPcm = outL
                        workingRightPcm = outR
                        hasChanges = true
                        AccessibilityHelper.announceAction(view, context, "Reduced the room")
                    } catch (_: Throwable) {
                        AccessibilityHelper.announceAction(view, context, "That could not be applied, so the recording is as it was.")
                    } finally {
                        isProcessing = false
                    }
                }
            } else {
                applyTransform("Reduced the room") { src ->
                    com.example.audio.RoomReducer.reduce(src, workingSampleRate.coerceAtLeast(8000), roomStrength)
                }
            }
        }
    }

    /** Takes the dead air out of the recording, long or short, and says what it did. */
    fun removeSilence(settings: com.example.audio.SilenceSettings) {
        if (isProcessing) return
        val recording = longRecording
        if (recording != null) {
            var line = ""
            applyLongEffect(
                label = "Removed silence",
                doneLine = { line }
            ) { rec, progress ->
                val result = com.example.audio.SilenceRemover.removeSilenceLong(context, rec, settings, progress)
                line = com.example.audio.SilenceRemover.describe(result.second)
                result.first
            }
            return
        }
        if (workingPcm.isEmpty()) {
            AccessibilityHelper.announceAction(view, context, "There is nothing held in memory to work on. Open a recording first.")
            return
        }
        val source = workingPcm
        val rightSource = workingRightPcm?.takeIf { it.size == source.size }
        val rate = workingSampleRate.coerceAtLeast(8000)
        scope.launch {
            isProcessing = true
            try {
                if (rightSource != null) {
                    val result = withContext(Dispatchers.Default) {
                        com.example.audio.SilenceRemover.removeSilenceOutcomeStereo(source, rightSource, rate, settings)
                    }
                    val newDur = ((result.first.size.toDouble() / rate.toDouble()) * 1000.0).toLong().coerceAtLeast(0L)
                    pushUndoSnapshot(source, rightSource, label = "Remove Silence")
                    workingPcm = result.first
                    workingRightPcm = result.second
                    trimMarkersDirtySinceLastEdit = false
                    hasExplicitEndMarker = false
                    trimStartMs = 0L
                    trimEndMs = newDur
                    pendingSeekAfterPcmUpdate = 0L
                    playerManager.loadPcmData(result.first, rate, result.second)
                    hasChanges = true
                    AccessibilityHelper.announceAction(
                        view,
                        context,
                        com.example.audio.SilenceRemover.describe(result.third)
                    )
                } else {
                    val result = withContext(Dispatchers.Default) {
                        com.example.audio.SilenceRemover.removeSilenceOutcome(source, rate, settings)
                    }
                    val newDur = ((result.first.size.toDouble() / rate.toDouble()) * 1000.0).toLong().coerceAtLeast(0L)
                    pushUndoSnapshot(source, label = "Remove Silence")
                    workingPcm = result.first
                    workingRightPcm = null
                    trimMarkersDirtySinceLastEdit = false
                    hasExplicitEndMarker = false
                    trimStartMs = 0L
                    trimEndMs = newDur
                    pendingSeekAfterPcmUpdate = 0L
                    playerManager.loadPcmData(result.first, rate)
                    hasChanges = true
                    AccessibilityHelper.announceAction(
                        view,
                        context,
                        com.example.audio.SilenceRemover.describe(result.second)
                    )
                }
            } catch (_: Throwable) {
                AccessibilityHelper.announceAction(view, context, "That could not be applied, so the recording is as it was.")
            } finally {
                isProcessing = false
            }
        }
    }

    /**
     * GoldWave's Trim Silence: takes the silence off the start, the end, or both, leaving the amount
     * asked for and touching nothing else in the recording. A long recording is read and written a
     * chunk at a time, so it behaves like a short one.
     */
    fun trimSilenceEdge(thresholdDb: Float, keepMs: Long, edge: com.example.audio.EdgeTrim) {
        val label = when (edge) {
            com.example.audio.EdgeTrim.BEGINNING -> "Removed the silence at the start"
            com.example.audio.EdgeTrim.END -> "Removed the silence at the end"
            com.example.audio.EdgeTrim.BOTH -> "Removed the silence at the start and the end"
        }
        val recording = longRecording
        if (recording != null) {
            applyLongEffect(label) { rec, progress ->
                com.example.audio.SilenceRemover.trimEdgeLong(context, rec, thresholdDb, keepMs, edge, progress)
            }
            return
        }
        val leftSrc = workingPcm
        if (leftSrc.isEmpty()) {
            AccessibilityHelper.announceAction(view, context, "There is nothing held in memory to work on. Open a recording first.")
            return
        }
        val rightSrc = workingRightPcm?.takeIf { it.size == leftSrc.size }
        if (rightSrc != null) {
            if (isProcessing) {
                AccessibilityHelper.announceAction(view, context, "One moment, something else is still running. The change was not applied.")
                return
            }
            val rate = workingSampleRate.coerceAtLeast(8000)
            scope.launch {
                isProcessing = true
                try {
                    val (outL, outR) = withContext(Dispatchers.Default) {
                        com.example.audio.SilenceRemover.trimEdgeStereo(
                            leftSrc,
                            rightSrc,
                            rate,
                            thresholdDb,
                            keepMs,
                            edge
                        )
                    }
                    val newDur = ((outL.size.toDouble() / rate.toDouble()) * 1000.0).toLong().coerceAtLeast(0L)
                    pushUndoSnapshot(leftSrc, rightSrc, label = label)
                    workingPcm = outL
                    workingRightPcm = outR
                    trimMarkersDirtySinceLastEdit = false
                    hasExplicitEndMarker = false
                    trimStartMs = 0L
                    trimEndMs = newDur
                    hasChanges = true
                    AccessibilityHelper.announceAction(view, context, label + ". " + AFTER_APPLY_WORDS)
                } catch (t: Throwable) {
                    com.example.util.StudioErrorReport.report(
                        context,
                        label,
                        t,
                        "Trimming the silence stopped on a stereo recording held in memory.",
                        "That could not be applied, so the recording is as it was."
                    )
                    AccessibilityHelper.announceAction(view, context, "That could not be applied, so the recording is as it was.")
                } finally {
                    isProcessing = false
                }
            }
        } else {
            applyTransform(label) { src ->
                com.example.audio.SilenceRemover.trimEdge(
                    src,
                    workingSampleRate.coerceAtLeast(8000),
                    thresholdDb,
                    keepMs,
                    edge
                )
            }
        }
    }

    fun describeFoundPauses(count: Int, thresholdDb: Float, floorDb: Float?): String = when {
        count == 1 -> "Found one pause. It is listed with where it starts and where it ends."
        count > 1 -> "Found " + count + " pauses. Each one is listed with where it starts and where it ends."
        floorDb == null -> "No pauses were found at " + thresholdDb.roundToInt() + " decibels."
        else -> "No pauses were found at " + thresholdDb.roundToInt() + " decibels. The quietest tenth of " +
            "this recording sits at " + com.example.audio.NoiseFloor.words(floorDb) + " decibels, so nothing " +
            "in it is quieter than that. Raise the Silence Threshold above " +
            com.example.audio.NoiseFloor.words(floorDb) + " decibels and find the pauses again."
    }

    /** The quietest tenth of the open recording, in dBFS, or null when nothing is open. */
    fun measureNoiseFloor(): Float? {
        val recording = longRecording
        if (recording != null) {
            val levels = com.example.audio.NoiseFloor.Levels()
            val ch = recording.channels.coerceIn(1, 2)
            val rate = recording.sampleRate.coerceIn(8000, 96000)
            val chunk = 65536
            val buffer = ShortArray(chunk * ch)
            val lane = ShortArray(chunk)
            var position = 0L
            while (position < recording.sampleCount) {
                val wanted = minOf(chunk.toLong(), recording.sampleCount - position).toInt()
                val got = recording.read(position, buffer, wanted)
                if (got <= 0) break
                for (c in 0 until ch) {
                    var f = 0
                    while (f < got) {
                        lane[f] = buffer[f * ch + c]
                        f++
                    }
                    levels.addAll(lane, got, rate)
                }
                position += got
            }
            return if (levels.isEmpty()) null else levels.quietDb()
        }
        val pcm = workingPcm
        if (pcm.isEmpty()) return null
        val rate = workingSampleRate.coerceAtLeast(8000)
        val levels = com.example.audio.NoiseFloor.measure(pcm, rate)
        val right = workingRightPcm?.takeIf { it.size == pcm.size }
        if (right != null) levels.addAll(right, right.size, rate)
        return if (levels.isEmpty()) null else levels.quietDb()
    }

    /** Sets the Silence Threshold from the recording's own noise floor and says why. */
    fun setSilenceThresholdFromRecording() {
        scope.launch {
            val floor = withContext(Dispatchers.Default) { measureNoiseFloor() }
            if (floor == null) {
                AccessibilityHelper.announceAction(view, context, "Open a recording first, then the threshold can be set from it.")
                return@launch
            }
            val threshold = com.example.audio.NoiseFloor.trimThresholdDb(floor)
            autoSilenceThresholdDb = threshold
            AccessibilityHelper.announceAction(
                view,
                context,
                "The quietest tenth of this recording sits at " + com.example.audio.NoiseFloor.words(floor) +
                    " decibels. The Silence Threshold is now set to " + com.example.audio.NoiseFloor.words(threshold) +
                    " decibels, two decibels above that, so the room tone counts as silence and the voice does not."
            )
        }
    }

    /** Finds the pauses and lists each one with where it starts and where it ends. */
    fun findSilences(settings: com.example.audio.SilenceSettings) {
        if (isProcessing || silenceScanning) return
        val recording = longRecording
        val rate = workingSampleRate.coerceAtLeast(8000)
        if (recording != null) {
            silenceScanning = true
            silenceScanProgress = 0
            scope.launch {
                try {
                    val found = withContext(Dispatchers.Default) {
                        com.example.audio.SilenceRemover.findSilencesLong(recording, settings) { percent ->
                            silenceScanProgress = percent
                        }
                    }
                    silencePauses = found
                    val floor = withContext(Dispatchers.Default) { measureNoiseFloor() }
                    AccessibilityHelper.announceAction(
                        view,
                        context,
                        describeFoundPauses(found.size, settings.thresholdDb, floor)
                    )
                } catch (_: Throwable) {
                    AccessibilityHelper.announceAction(view, context, "The pauses could not be found.")
                } finally {
                    silenceScanning = false
                }
            }
            return
        }
        if (workingPcm.isEmpty()) {
            AccessibilityHelper.announceAction(view, context, "There is nothing held in memory to work on. Open a recording first.")
            return
        }
        val leftSrc = workingPcm
        val rightSrc = workingRightPcm?.takeIf { it.size == leftSrc.size }
        silenceScanning = true
        silenceScanProgress = 0
        scope.launch {
            try {
                val found = withContext(Dispatchers.Default) {
                    if (rightSrc != null) {
                        com.example.audio.SilenceRemover.findSilencesStereo(leftSrc, rightSrc, rate, settings)
                    } else {
                        com.example.audio.SilenceRemover.findSilences(leftSrc, rate, settings)
                    }
                }
                silencePauses = found
                val floor = withContext(Dispatchers.Default) { measureNoiseFloor() }
                AccessibilityHelper.announceAction(
                    view,
                    context,
                    describeFoundPauses(found.size, settings.thresholdDb, floor)
                )
            } catch (_: Throwable) {
                AccessibilityHelper.announceAction(view, context, "The pauses could not be found.")
            } finally {
                silenceScanning = false
            }
        }
    }

    /** Removes one of the listed pauses, leaving every other one alone. */
    fun removeSilencePause(span: com.example.audio.SilenceSpan, settings: com.example.audio.SilenceSettings) {
        if (isProcessing) {
            AccessibilityHelper.announceAction(view, context, "One moment, something else is still running.")
            return
        }
        val recording = longRecording
        if (recording != null) {
            applyLongEffect("Removed one pause") { rec, progress ->
                com.example.audio.SilenceRemover.removeSilenceSpansLong(context, rec, settings, listOf(span), progress).first
            }
            silencePauses = emptyList()
            AccessibilityHelper.announceAction(
                view,
                context,
                "One pause removed. Find the silences again to see where the rest are now."
            )
            return
        }
        if (workingPcm.isEmpty()) return
        val rate = workingSampleRate.coerceAtLeast(8000)
        applyTransform("Removed one pause") { src ->
            com.example.audio.SilenceRemover.removeSilenceSpans(src, rate, settings, listOf(span))
        }
        silencePauses = emptyList()
        AccessibilityHelper.announceAction(
            view,
            context,
            "One pause removed. Find the silences again to see where the rest are now."
        )
    }

    /** Writes the recording held in memory into a work file, so a large take can run in pieces. */
    fun inMemoryToWorkRecording(left: ShortArray, right: ShortArray?, rate: Int, title: String): LongRecording? {
        val ch = if (right != null && right.size == left.size) 2 else 1
        val writer = LongRecording.writer(context, rate, ch)
        return try {
            val block = 65536
            val inter = ShortArray(block * ch)
            var pos = 0
            while (pos < left.size) {
                val n = minOf(block, left.size - pos)
                for (i in 0 until n) {
                    if (ch == 2) {
                        inter[i * 2] = left[pos + i]
                        inter[i * 2 + 1] = right!![pos + i]
                    } else {
                        inter[i] = left[pos + i]
                    }
                }
                writer.append(inter, n)
                pos += n
            }
            writer.finish(title)
        } catch (_: Throwable) {
            try { writer.close() } catch (_: Throwable) {}
            null
        }
    }

    /** Switches the open recording to a work file and returns to the long-recording tools. */
    fun adoptWorkRecording(rec: LongRecording) {
        longRecording?.delete()
        longRecording = rec
        workingPcm = ShortArray(0)
        workingRightPcm = null
        workingFilePath = null
        workingFileDurationMs = 0L
        undoStack.clear()
        rightUndoStack.clear()
        undoLabels.clear()
        redoStack.clear()
        redoRightStack.clear()
        redoLabels.clear()
        fileUndoStack.clear()
        trimStartMs = 0L
        trimEndMs = rec.durationMs
        longMarkStartMs = -1L
        longMarkEndMs = -1L
        trimMarkersDirtySinceLastEdit = false
        hasExplicitEndMarker = false
        gapInitialMarkMs = null
        playFromMovedStartMarker = false
        hasChanges = true
        playerManager.loadRecording(rec)
    }

    /** Studio Voice: the gap trim if it is on, then the voice chain, long or short, stereo or mono. */
    fun applyStudioVoice(
        trimGaps: Boolean,
        gapSettings: com.example.audio.SilenceSettings,
        voice: com.example.audio.StudioVoiceSettings
    ) {
        if (isProcessing) {
            AccessibilityHelper.announceAction(view, context, "One moment, something else is still running.")
            return
        }
        val recording = longRecording
        if (recording != null) {
            var line = "Studio voice. Done."
            applyLongEffect("Studio voice", doneLine = { line }) { rec, progress ->
                com.example.audio.StudioVoiceLong.run(
                    context,
                    rec,
                    voice,
                    trimGaps,
                    gapSettings,
                    progress,
                    onSummary = { spoken -> line = spoken }
                )
            }
            return
        }
        if (workingPcm.isEmpty()) {
            AccessibilityHelper.announceAction(view, context, "There is nothing held in memory to work on. Open a recording first.")
            return
        }
        val source = workingPcm
        val rightSource = workingRightPcm?.takeIf { it.size == source.size }
        val rate = workingSampleRate.coerceAtLeast(8000)
        val voiceBytes = (source.size.toLong() + (rightSource?.size ?: 0).toLong()) * 2L
        if (voiceBytes > BROADCAST_ONE_PRESS_MEMORY_BYTES) {
            // A large take is written to a work file and run in pieces, so the chain's working
            // copies cannot run the phone out of memory.
            scope.launch {
                isProcessing = true
                AccessibilityHelper.announceAction(
                    view,
                    context,
                    "This recording is large, so Studio Voice runs in pieces through a work file to keep memory safe."
                )
                var left: ShortArray? = source
                var right: ShortArray? = rightSource
                val rec = withContext(Dispatchers.IO) {
                    val r = inMemoryToWorkRecording(left!!, right, rate, workingTitle)
                    left = null
                    right = null
                    r
                }
                if (rec == null) {
                    isProcessing = false
                    AccessibilityHelper.announceAction(view, context, "This recording is too large to process in memory, and the work file could not be made.")
                    return@launch
                }
                adoptWorkRecording(rec)
                isProcessing = false
                var line = "Studio voice. Done."
                applyLongEffect("Studio voice", doneLine = { line }) { recording, progress ->
                    com.example.audio.StudioVoiceLong.run(
                        context,
                        recording,
                        voice,
                        trimGaps,
                        gapSettings,
                        progress,
                        onSummary = { spoken -> line = spoken }
                    )
                }
            }
            return
        }
        scope.launch {
            isProcessing = true
            try {
                if (rightSource != null) {
                    val result = withContext(Dispatchers.Default) {
                        com.example.audio.StudioVoiceChain.runStereo(
                            source,
                            rightSource,
                            rate,
                            voice,
                            trimGaps,
                            gapSettings
                        )
                    }
                    val refused = result.refused
                    if (refused != null) {
                        com.example.util.StudioErrorReport.report(context, "Studio Voice", null, refused, refused)
                        AccessibilityHelper.announceAction(view, context, refused)
                        return@launch
                    }
                    pushUndoSnapshot(source, rightSource, label = "Studio Voice")
                    workingPcm = result.left
                    workingRightPcm = result.right
                    val newDur = ((result.left.size.toDouble() / rate.toDouble()) * 1000.0).toLong().coerceAtLeast(0L)
                    trimMarkersDirtySinceLastEdit = false
                    hasExplicitEndMarker = false
                    trimStartMs = 0L
                    trimEndMs = newDur
                    pendingSeekAfterPcmUpdate = 0L
                    playerManager.loadPcmData(result.left, rate, result.right)
                    hasChanges = true
                    AccessibilityHelper.announceAction(
                        view,
                        context,
                        result.summary.trimEnd('.', ' ') + ". " + AFTER_APPLY_WORDS
                    )
                } else {
                    val result = withContext(Dispatchers.Default) {
                        com.example.audio.StudioVoiceChain.run(source, rate, voice, trimGaps, gapSettings)
                    }
                    val refused = result.refused
                    if (refused != null) {
                        com.example.util.StudioErrorReport.report(context, "Studio Voice", null, refused, refused)
                        AccessibilityHelper.announceAction(view, context, refused)
                        return@launch
                    }
                    pushUndoSnapshot(source, label = "Studio Voice")
                    workingPcm = result.pcm
                    workingRightPcm = null
                    val newDur = ((result.pcm.size.toDouble() / rate.toDouble()) * 1000.0).toLong().coerceAtLeast(0L)
                    trimMarkersDirtySinceLastEdit = false
                    hasExplicitEndMarker = false
                    trimStartMs = 0L
                    trimEndMs = newDur
                    pendingSeekAfterPcmUpdate = 0L
                    playerManager.loadPcmData(result.pcm, rate)
                    hasChanges = true
                    AccessibilityHelper.announceAction(
                        view,
                        context,
                        result.summary.trimEnd('.', ' ') + ". " + AFTER_APPLY_WORDS
                    )
                }
            } catch (t: Throwable) {
                // A failure here used to be a spoken line and nothing else, which on a big recording
                // looked like the button doing nothing at all. It is written down as well now.
                com.example.util.StudioErrorReport.report(
                    context,
                    "Studio Voice",
                    t,
                    "Studio Voice stopped on a recording held in memory.",
                    "That could not be applied, so the recording is as it was."
                )
                AccessibilityHelper.announceAction(view, context, "That could not be applied, so the recording is as it was.")
            } finally {
                isProcessing = false
            }
        }
    }

    /** One press from an ordinary recording to a finished one. */
    fun makeBroadcastReady() {
        if (longRecording != null) {
            // A class recording is two or three hours, so the one press runs over the file a chunk
            // at a time rather than refusing the recording that needs it most. The steps, their
            // order and their settings are the ones the short recording gets.
            var longLine = "Broadcast ready. Done."
            applyLongEffect("Broadcast Ready", doneLine = { longLine }) { recording, progress ->
                com.example.audio.BroadcastReadyLong.run(
                    context,
                    recording,
                    progress,
                    onSummary = { line -> longLine = line }
                )
            }
            return
        }
        if (workingPcm.isEmpty()) {
            AccessibilityHelper.announceAction(view, context, "There is nothing held in memory to work on. Open a recording first.")
            return
        }
        if (isProcessing) {
            AccessibilityHelper.announceAction(view, context, "One moment, something else is still running.")
            com.example.util.StudioErrorReport.report(
                context,
                "Broadcast Ready",
                null,
                "Pressed while another operation was still running.",
                "One moment, something else is still running."
            )
            return
        }
        com.example.util.StudioErrorReport.report(
            context,
            "Broadcast Ready pressed",
            null,
            "The button was pressed; the chain is starting.",
            "Working on it."
        )
        val source = workingPcm
        val rightSnap = workingRightPcm?.takeIf { it.size == source.size }
        val rate = workingSampleRate.coerceAtLeast(8000)
        val totalBytes = (source.size.toLong() + (rightSnap?.size ?: 0).toLong()) * 2L
        if (totalBytes > BROADCAST_ONE_PRESS_MEMORY_BYTES) {
            scope.launch {
                isProcessing = true
                AccessibilityHelper.announceAction(
                    view,
                    context,
                    "This recording is large, so Make It Broadcast Ready runs in pieces through a work file to keep memory safe."
                )
                var left: ShortArray? = source
                var right: ShortArray? = rightSnap
                val rec = withContext(Dispatchers.IO) {
                    val r = inMemoryToWorkRecording(left!!, right, rate, workingTitle)
                    left = null
                    right = null
                    r
                }
                if (rec == null) {
                    isProcessing = false
                    AccessibilityHelper.announceAction(view, context, "This recording is too large to process in memory, and the work file could not be made.")
                    return@launch
                }
                adoptWorkRecording(rec)
                isProcessing = false
                var longLine = "Broadcast ready. Done."
                applyLongEffect("Broadcast Ready", doneLine = { longLine }) { recording, progress ->
                    com.example.audio.BroadcastReadyLong.run(
                        context,
                        recording,
                        progress,
                        onSummary = { line -> longLine = line }
                    )
                }
            }
            return
        }
        scope.launch {
            isProcessing = true
            var spoken = 0
            try {
                var resultLeft: ShortArray = source
                var resultRight: ShortArray? = null
                var resultSummary = ""
                var refused: String? = null
                com.example.accessibility.EffectSpeech.track(
                    view,
                    context,
                    "Broadcast Ready"
                ) {
                    withContext(Dispatchers.Default) {
                        if (rightSnap != null) {
                            val r = com.example.audio.BroadcastReady.runStereo(source, rightSnap, rate) { percent ->
                                com.example.accessibility.EffectProgress.report(percent)
                            }
                            resultLeft = r.left
                            resultRight = r.right.takeIf { it.isNotEmpty() && it.size == r.left.size }
                            resultSummary = r.summary
                            refused = r.refused
                        } else {
                            val r = com.example.audio.BroadcastReady.run(source, rate) { percent ->
                                com.example.accessibility.EffectProgress.report(percent)
                            }
                            resultLeft = r.pcm
                            resultRight = null
                            resultSummary = r.summary
                            refused = r.refused
                        }
                    }
                }
                if (refused != null) {
                    AccessibilityHelper.announceAction(view, context, refused!!)
                    return@launch
                }
                pushUndoSnapshot(source, rightSnap, label = "Broadcast Ready")
                pendingQueueEdit = null
                trimMarkersDirtySinceLastEdit = false
                hasExplicitEndMarker = false
                gapInitialMarkMs = null
                playFromMovedStartMarker = false
                workingPcm = resultLeft
                workingRightPcm = resultRight
                trimStartMs = 0L
                trimEndMs = ((resultLeft.size.toDouble() / rate.toDouble()) * 1000.0).toLong().coerceAtLeast(0L)
                hasChanges = true
                AccessibilityHelper.announceAction(
                    view,
                    context,
                    resultSummary.trimEnd('.', ' ') + ". " + AFTER_APPLY_WORDS
                )
            } catch (t: Throwable) {
                val failure = com.example.util.StudioErrorReport.report(
                    context,
                    "Broadcast Ready",
                    t,
                    "The one-press chain stopped.",
                    "That could not be finished, so the recording is as it was."
                )
                AccessibilityHelper.announceAction(view, context, failure.spoken)
            } finally {
                isProcessing = false
            }
        }
    }

    /** The five steps of the tutorial in one press, and nothing else. */
    fun cleanAudioOneClick() {
        if (longRecording != null) {
            // A class recording is two or three hours, so the one press runs over the file a chunk
            // at a time rather than refusing the recording that needs it most. The five steps, their
            // order and their numbers are the ones the short recording gets.
            var longLine = "Cleaned in one click. Done."
            applyLongEffect("Clean Audio in One Click", doneLine = { longLine }) { recording, progress ->
                com.example.audio.BroadcastReadyLong.runClean(
                    context,
                    recording,
                    progress,
                    onSummary = { line -> longLine = line }
                )
            }
            return
        }
        if (workingPcm.isEmpty()) {
            AccessibilityHelper.announceAction(view, context, "There is nothing held in memory to work on. Open a recording first.")
            return
        }
        if (isProcessing) {
            AccessibilityHelper.announceAction(view, context, "One moment, something else is still running.")
            return
        }
        val source = workingPcm
        val rightSnap = workingRightPcm?.takeIf { it.size == source.size }
        val rate = workingSampleRate.coerceAtLeast(8000)
        val totalBytes = (source.size.toLong() + (rightSnap?.size ?: 0).toLong()) * 2L
        if (totalBytes > CLEAN_ONE_PRESS_MEMORY_BYTES) {
            // Too large to hold a working copy of in memory: write it to a work file and run the
            // same five steps a chunk at a time through the long-recording path.
            scope.launch {
                isProcessing = true
                AccessibilityHelper.announceAction(
                    view,
                    context,
                    "This recording is large, so Clean Audio in One Click runs in pieces through a work file to keep memory safe."
                )
                var left: ShortArray? = source
                var right: ShortArray? = rightSnap
                val rec = withContext(Dispatchers.IO) {
                    val r = inMemoryToWorkRecording(left!!, right, rate, workingTitle)
                    left = null
                    right = null
                    r
                }
                if (rec == null) {
                    isProcessing = false
                    AccessibilityHelper.announceAction(view, context, "This recording is too large to clean in memory, and the work file could not be made.")
                    return@launch
                }
                adoptWorkRecording(rec)
                isProcessing = false
                var longLine = "Cleaned in one click. Done."
                applyLongEffect("Clean Audio in One Click", doneLine = { longLine }) { recording, progress ->
                    com.example.audio.BroadcastReadyLong.runClean(
                        context,
                        recording,
                        progress,
                        onSummary = { line -> longLine = line }
                    )
                }
            }
            return
        }
        scope.launch {
            isProcessing = true
            try {
                var resultLeft: ShortArray = source
                var resultRight: ShortArray? = null
                var resultSummary = ""
                var refused: String? = null
                com.example.accessibility.EffectSpeech.track(
                    view,
                    context,
                    "Clean Audio in One Click"
                ) {
                    withContext(Dispatchers.Default) {
                        if (rightSnap != null) {
                            val r = com.example.audio.CleanAudioOneClick.runStereo(
                                left = source,
                                right = rightSnap,
                                sampleRate = rate,
                                blendPercent = 0,
                                modelName = "DPDFNet at forty eight kilohertz",
                                denoise = { samples, sampleRate ->
                                    com.example.audio.SpectrumDenoiser.denoise(
                                        context,
                                        samples,
                                        sampleRate,
                                        com.example.audio.SpectrumModel.DPDFNET,
                                        1f
                                    )
                                },
                                onProgress = { percent ->
                                    com.example.accessibility.EffectProgress.report(percent)
                                }
                            )
                            resultLeft = r.left
                            resultRight = r.right.takeIf { it.isNotEmpty() && it.size == r.left.size }
                            resultSummary = r.summary
                            refused = r.refused
                        } else {
                            val r = com.example.audio.CleanAudioOneClick.run(
                                pcm = source,
                                sampleRate = rate,
                                blendPercent = 0,
                                modelName = "DPDFNet at forty eight kilohertz",
                                denoise = { samples, sampleRate ->
                                    com.example.audio.SpectrumDenoiser.denoise(
                                        context,
                                        samples,
                                        sampleRate,
                                        com.example.audio.SpectrumModel.DPDFNET,
                                        1f
                                    )
                                },
                                onProgress = { percent ->
                                    com.example.accessibility.EffectProgress.report(percent)
                                }
                            )
                            resultLeft = r.pcm
                            resultRight = null
                            resultSummary = r.summary
                            refused = r.refused
                        }
                    }
                }
                if (refused != null) {
                    AccessibilityHelper.announceAction(view, context, refused!!)
                    return@launch
                }
                pushUndoSnapshot(source, rightSnap, label = "Clean Audio in One Click")
                pendingQueueEdit = null
                trimMarkersDirtySinceLastEdit = false
                hasExplicitEndMarker = false
                gapInitialMarkMs = null
                playFromMovedStartMarker = false
                workingPcm = resultLeft
                workingRightPcm = resultRight
                trimStartMs = 0L
                trimEndMs = ((resultLeft.size.toDouble() / rate.toDouble()) * 1000.0).toLong().coerceAtLeast(0L)
                hasChanges = true
                AccessibilityHelper.announceAction(
                    view,
                    context,
                    resultSummary.trimEnd('.', ' ') + ". " + AFTER_APPLY_WORDS
                )
            } catch (t: Throwable) {
                val failure = com.example.util.StudioErrorReport.report(
                    context,
                    "Clean Audio in One Click",
                    t,
                    "The one-click chain stopped.",
                    "That could not be finished, so the recording is as it was."
                )
                AccessibilityHelper.announceAction(view, context, failure.spoken)
            } finally {
                isProcessing = false
            }
        }
    }

    /** Saves a long recording into the app's export folder as a WAV, copying it in pieces. */
    fun saveLongRecording() {
        val recording = longRecording ?: return
        scope.launch {
            isProcessing = true
            try {
                val folder = com.example.storage.StorageExportManager.getAudioExportDirectory(context)
                val base = workingBaseFile ?: workingTitle.substringBeforeLast('.')
                val target = java.io.File(folder, base + ".wav")
                val saved = withContext(Dispatchers.IO) {
                    try {
                        recording.saveWav(target)
                        true
                    } catch (_: Throwable) {
                        false
                    }
                }
                AccessibilityHelper.announceAction(
                    view,
                    context,
                    if (saved) "Saved " + target.name else "The recording could not be saved."
                )
            } finally {
                isProcessing = false
            }
        }
    }

    /** Runs one of the long recording edits off the main thread and swaps in the result. */
    fun applyLongEdit(announcement: String, work: (LongRecording) -> LongRecording?) {
        val current = longRecording ?: return
        if (isProcessing) return
        scope.launch {
            isProcessing = true
            try {
                snapshotLongRecording()
                val next = withContext(Dispatchers.Default) { work(current) }
                if (next == null) {
                    AccessibilityHelper.announceAction(view, context, "That change could not be made, so the recording is as it was.")
                    return@launch
                }
                val finalRec: LongRecording
                if (isFileBacked && next !== current) {
                    val committed = commitLongRecordingToWorkingWav(next)
                    if (committed == null) {
                        AccessibilityHelper.announceAction(
                            view,
                            context,
                            "The change could not be saved, so the recording is as it was."
                        )
                        return@launch
                    }
                    val (newWavFile, newWavRec) = committed
                    workingFilePath = newWavFile.absolutePath
                    workingFileDurationMs = newWavRec.durationMs
                    workingSampleRate = newWavRec.sampleRate
                    finalRec = newWavRec
                } else {
                    finalRec = next
                }
                longRecording = finalRec
                trimStartMs = 0L
                trimEndMs = finalRec.durationMs
                longMarkStartMs = -1L
                longMarkEndMs = -1L
                playerManager.loadRecording(finalRec)
                hasChanges = true
                AccessibilityHelper.announceAction(view, context, announcement)
                if (next !== current) current.delete()
            } catch (_: Throwable) {
                AccessibilityHelper.announceAction(view, context, "That change could not be made, so the recording is as it was.")
            } finally {
                isProcessing = false
            }
        }
    }

    fun buildUpdatedSession(forceCropTrimMarkers: Boolean = false): AudioProjectSessionState {
        var finalPcm = workingPcm
        var finalRightPcm = workingRightPcm?.takeIf { it.size == finalPcm.size }
        var finalStart = trimStartMs
        var finalEnd = trimEndMs
        val currentDur = ((finalPcm.size.toDouble() / workingSampleRate.toDouble()) * 1000.0).toLong().coerceAtLeast(0L)

        if (forceCropTrimMarkers &&
            tool == AudioFeatureTool.TRIM_CUT &&
            trimMarkersDirtySinceLastEdit &&
            finalPcm.isNotEmpty() &&
            (finalStart > 0L || (finalEnd in 1L until currentDur))
        ) {
            val safeEnd = finalEnd.coerceIn((finalStart + 1L).coerceAtMost(currentDur), currentDur)
            val cropped = StudioAudioProcessor.cropToSelection(finalPcm, finalStart, safeEnd, workingSampleRate)
            val croppedRight = finalRightPcm?.let {
                StudioAudioProcessor.cropToSelection(it, finalStart, safeEnd, workingSampleRate)
            }
            if (cropped.isNotEmpty()) {
                finalPcm = cropped
                finalRightPcm = croppedRight?.takeIf { it.size == cropped.size }
                finalStart = 0L
                finalEnd = ((finalPcm.size.toDouble() / workingSampleRate.toDouble()) * 1000.0).toLong()
                hasChanges = true
            }
        }

        val syncedEditSettings = editSettings.copy(
            trimStartMs = finalStart,
            trimEndMs = finalEnd,
            studioFx = fxSettings,
            eqPreset = selectedEq
        )
        return session.copy(
            title = workingTitle,
            baseFileName = workingBaseFile,
            pcm = finalPcm,
            sampleRate = workingSampleRate,
            trimStartMs = finalStart,
            trimEndMs = finalEnd,
            editSettings = syncedEditSettings,
            fxSettings = fxSettings,
            selectedEq = selectedEq,
            clipboardPcm = clipboardPcm,
            cuePoints = cuePoints,
            learnedNoiseProfile = learnedNoiseProfile,
            hasUnsavedChanges = hasChanges || undoStack.isNotEmpty() || fileUndoStack.isNotEmpty() || longUndoFiles.isNotEmpty(),
            sourceFilePath = workingFilePath,
            durationMsOverride = if (isFileBacked) workingFileDurationMs else 0L,
            rightPcm = finalRightPcm
        )
    }

    /**
     * Saves the workspace for real: the audio is written to the project file and the project is
     * marked saved, then the workspace returns to the hub. The Save button in the top bar and the
     * Save button beside the changes line both come here.
     */
    fun performWorkspaceSave() {
        playerManager.stop()
        val longNow = longRecording
        if (longNow != null) {
            // A long recording lives in a work file, so it is written to a WAV the project can keep
            // before the workspace returns, and the project is pointed at that file.
            scope.launch {
                isProcessing = true
                try {
                    val folder = java.io.File(context.filesDir, "working_audio").apply { mkdirs() }
                    val base = (workingBaseFile ?: "audio")
                        .replace(Regex("[^A-Za-z0-9._-]"), "_")
                        .take(40)
                        .ifBlank { "audio" }
                    val target = java.io.File(folder, base + "_" + System.currentTimeMillis() + ".wav")
                    val ok = withContext(Dispatchers.IO) {
                        try {
                            longNow.saveWav(target)
                            true
                        } catch (_: Throwable) {
                            false
                        }
                    }
                    if (ok) {
                        workingFilePath = target.absolutePath
                        workingFileDurationMs = longNow.durationMs
                        workingSampleRate = longNow.sampleRate
                        AccessibilityHelper.announceAction(view, context, "Saved.")
                        onSaveAndReturn(buildUpdatedSession(forceCropTrimMarkers = true))
                    } else {
                        AccessibilityHelper.announceAction(view, context, "The recording could not be saved.")
                    }
                } finally {
                    isProcessing = false
                }
            }
        } else {
            onSaveAndReturn(buildUpdatedSession(forceCropTrimMarkers = true))
        }
    }

    fun ensureMainBufferLoadedForTransport(force: Boolean = false) {
        if (force || isAuditioningPreview) {
            isAuditioningPreview = false
            if (isFileBacked && workingFilePath != null) {
                playerManager.loadUri(Uri.fromFile(File(workingFilePath!!)))
            } else if (workingPcm.isNotEmpty()) {
                playerManager.loadPcmData(workingPcm, workingSampleRate, workingRightPcm)
            }
        }
    }

    // The one transport toggle the Effects Scope card reuses, so play there behaves exactly like
    // play in the transport bar.
    fun toggleTransportPlayback() {
        // Play is one honest toggle. If anything is audible - the transport, a preview, or a
        // marker audition that started on its own - the press stops it and nothing starts.
        // A second press is what plays, so a button that says Play can never add a second stream.
        val anythingAudible = playerManager.isPlaying.value || isAuditioningPreview || isMarkerStepAuditioning
        if (anythingAudible) {
            playerManager.pause()
            val resumeAt = currentPosMs
            isAuditioningPreview = false
            isMarkerStepAuditioning = false
            playFromMovedStartMarker = false
            ensureMainBufferLoadedForTransport(force = true)
            playerManager.seekTo(resumeAt.coerceAtLeast(0L))
        } else {
            ensureMainBufferLoadedForTransport()
            val startMs = if (playFromMovedStartMarker) {
                trimStartMs.coerceIn(0L, initialDurationMs)
            } else {
                currentPosMs
            }
            playFromMovedStartMarker = false
            isMarkerStepAuditioning = false
            playerManager.play(startFromMs = startMs, endLimitMs = initialDurationMs, loopSegment = false)
        }
    }

    fun triggerPreviewAroundCursorOrSelection() {
        if (workingPcm.isEmpty()) return
        ensureMainBufferLoadedForTransport()
        val totalMs = initialDurationMs
        if (isPlaying) {
            playerManager.pause()
            AccessibilityHelper.announceAction(view, context, "Preview paused")
            return
        }
        val zoomedSpan = viewportSpanMs?.takeIf { it < totalMs && it <= 2500L }
        if (zoomedSpan != null && totalMs > 0L) {
            val sliceDur = zoomedSpan.coerceIn(10L, totalMs)
            val winStart = (currentPosMs - sliceDur / 2L).coerceIn(0L, (totalMs - sliceDur).coerceAtLeast(0L))
            playerManager.playShortFadedPreview(
                startMs = winStart,
                durationMs = sliceDur,
                returnCursorToMs = currentPosMs
            )
            AccessibilityHelper.announceAction(
                view,
                context,
                "Previewing zoomed $sliceDur millisecond window at ${AccessibilityHelper.formatTimePrecise(winStart)}"
            )
            return
        }
        val useSelection = tool == AudioFeatureTool.TRIM_CUT && trimEndMs > trimStartMs + 1L
        val start = if (useSelection) trimStartMs else (currentPosMs - 1000L).coerceAtLeast(0L)
        val end = if (useSelection) trimEndMs else (currentPosMs + 3000L).coerceAtMost(totalMs)
        val span = (end - start).coerceAtLeast(0L)
        if (span in 1L..400L) {
            playerManager.playShortFadedPreview(startMs = start, durationMs = span, returnCursorToMs = currentPosMs)
        } else {
            playerManager.play(startFromMs = start, endLimitMs = end, loopSegment = false)
        }
        AccessibilityHelper.announceAction(
            view,
            context,
            "Playing preview from ${AccessibilityHelper.formatTimeVisual(start)} to ${AccessibilityHelper.formatTimeVisual(end)}"
        )
    }

    fun auditionTrimMarkerStep(nextStart: Long, nextEnd: Long, isStart: Boolean, stepMs: Long) {
        if (workingPcm.isEmpty() || initialDurationMs <= 0L) return
        // Keep continuous playback uninterrupted while marking/moving across unwanted sections/gaps
        if (isPlaying && !isAuditioningPreview && !isMarkerStepAuditioning) return
        ensureMainBufferLoadedForTransport()
        val span = (nextEnd - nextStart).coerceAtLeast(1L)
        // Two seconds, so he hears where he landed rather than just that something moved.
        // It still cannot run past the selection or past the end of the file.
        val sliceDur = minOf(2000L, span.coerceAtLeast(25L)).coerceAtMost(initialDurationMs)
        val previewStart = if (isStart) {
            nextStart.coerceIn(0L, (initialDurationMs - sliceDur).coerceAtLeast(0L))
        } else {
            (nextEnd - sliceDur).coerceIn(nextStart.coerceAtMost(initialDurationMs), (initialDurationMs - sliceDur).coerceAtLeast(0L))
        }
        val restoreCursor = if (isStart) {
            nextStart.coerceIn(0L, initialDurationMs)
        } else {
            playerManager.currentPositionMs.value.coerceIn(0L, initialDurationMs)
        }
        isMarkerStepAuditioning = true
        playerManager.playShortFadedPreview(
            startMs = previewStart,
            durationMs = sliceDur,
            returnCursorToMs = restoreCursor
        )
    }

    /** Leaves the workspace, asking first when there are edits that are not saved yet. */
    fun requestLeave() {
        playerManager.stop()
        if (tool == AudioFeatureTool.RECORD_VOICE) {
            recorderManager.discardRecording()
        }
        val dirty = hasChanges || undoStack.isNotEmpty() || fileUndoStack.isNotEmpty() || longUndoFiles.isNotEmpty()
        if (dirty) {
            showLeaveDialog = true
            AccessibilityHelper.announceAction(
                view,
                context,
                "You have unsaved changes. Save, or leave without saving."
            )
        } else {
            onCancelBack()
        }
    }

    BackHandler {
        requestLeave()
    }

    val viewport = WaveformViewportMath.resolveWindow(
        durationMs = initialDurationMs.coerceAtLeast(1L),
        viewStartMs = viewportStartMs,
        viewSpanMs = viewportSpanMs,
        currentMs = currentPosMs,
        followCursor = followCursor
    )
    val activeStepMs = WaveformViewportMath.recommendedStepMs(viewport.spanMs, initialDurationMs.coerceAtLeast(1L))

    Scaffold(
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = { requestLeave() },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_workspace_back")
                        .semantics { contentDescription = "Back to Studio Hub" }
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }

                Column(modifier = Modifier.weight(1f).padding(horizontal = 6.dp)) {
                    Text(
                        text = tool.title,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("workspace_title")
                    )
                    Text(
                        text = if (!hasAudioLoaded && longRecording == null) "No audio loaded" else "$workingTitle • ${AccessibilityHelper.formatTimeVisual(initialDurationMs)}",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // One press says what this file is, for anyone who cannot see the title bar.
                IconButton(
                    onClick = {
                        val channels = when {
                            longRecording?.channels == 2 -> "stereo"
                            workingRightPcm != null && workingRightPcm?.size == workingPcm.size && workingPcm.isNotEmpty() -> "stereo"
                            else -> "mono"
                        }
                        val lengthText = AccessibilityHelper.formatTimeSpoken(initialDurationMs)
                        val rateText = "${(workingSampleRate / 1000.0)} kilohertz".replace(".0 ", " ")
                        val where = when {
                            !hasAudioLoaded && longRecording == null -> "No file is open."
                            longRecording != null -> "It is a long recording, held in a work file on the phone."
                            isFileBacked -> "It came from a file on the phone."
                            else -> "It was recorded or built in the app and is held in memory."
                        }
                        val unsaved = if (hasChanges) " There are changes not saved yet." else ""
                        AccessibilityHelper.announceAction(
                            view,
                            context,
                            "This file is ${workingTitle.ifBlank { "untitled" }}. It is $lengthText long, $channels, $rateText. $where$unsaved"
                        )
                    },
                    modifier = Modifier
                        .semantics { contentDescription = "Speak the status of this file" }
                ) {
                    Icon(Icons.Default.Info, contentDescription = null)
                }

                if (undoStack.isNotEmpty() || longUndoFiles.isNotEmpty() || fileUndoStack.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            if (longRecording != null && longUndoFiles.isNotEmpty()) {
                                undoLongRecording()
                                return@IconButton
                            }
                            if (fileUndoStack.isNotEmpty()) {
                                val prevFile = fileUndoStack.removeAt(fileUndoStack.lastIndex)
                                val info = StreamingAudioFile.info(prevFile)
                                val prevDur = info?.durationMs ?: workingFileDurationMs
                                val restoredLong = if (info != null && info.channels in 1..2) {
                                    LongRecording.openWav(prevFile, info.sampleRate, info.frames, info.dataOffset, workingTitle, info.channels)
                                } else {
                                    null
                                }
                                longRecording?.delete()
                                longRecording = restoredLong
                                workingFilePath = prevFile.absolutePath
                                workingFileDurationMs = prevDur
                                workingSampleRate = info?.sampleRate ?: workingSampleRate
                                workingPcm = ShortArray(0)
                                workingRightPcm = null
                                trimStartMs = 0L
                                trimEndMs = prevDur
                                longMarkStartMs = -1L
                                longMarkEndMs = -1L
                                trimMarkersDirtySinceLastEdit = false
                                hasExplicitEndMarker = false
                                gapInitialMarkMs = null
                                playFromMovedStartMarker = false
                                pendingSeekAfterPcmUpdate = null
                                if (restoredLong != null) {
                                    playerManager.loadRecording(restoredLong)
                                }
                                hasChanges = true
                                AccessibilityHelper.announceAction(view, context, "Undid last audio edit")
                                return@IconButton
                            }
                            if (longRecording != null) {
                                undoLongRecording()
                                return@IconButton
                            }
                            if (undoStack.isEmpty()) return@IconButton
                            val undoneLabel = undoOneMemoryStep() ?: return@IconButton
                            val leftSteps = undoStack.size
                            val tail = when (leftSteps) {
                                0 -> " Nothing else to undo."
                                1 -> " One more step can be undone."
                                else -> " $leftSteps more steps can be undone."
                            }
                            AccessibilityHelper.announceAction(view, context, "Undid " + undoneLabel + "." + tail)
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_workspace_undo")
                            .semantics { contentDescription = "Undo last edit" }
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
                    }
                }

                if (redoStack.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            val name = redoOneMemoryStep() ?: return@IconButton
                            val leftSteps = redoStack.size
                            val tail = when (leftSteps) {
                                0 -> " Nothing else to redo."
                                1 -> " One more step can be redone."
                                else -> " $leftSteps more steps can be redone."
                            }
                            AccessibilityHelper.announceAction(view, context, "Redid " + name + "." + tail)
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_workspace_redo")
                            .semantics { contentDescription = "Redo the last undone step" }
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo")
                    }
                }

                // Undo history: the last few changes by name, so several steps can be undone at
                // once instead of pressing Undo again and again.
                OutlinedButton(
                    onClick = {
                        if (undoStack.isEmpty() && redoStack.isEmpty() && longRecording == null) {
                            AccessibilityHelper.announceAction(view, context, "No changes to show yet.")
                        } else {
                            showUndoHistory = true
                            AccessibilityHelper.announceAction(view, context, "History opened")
                        }
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_workspace_undo_history")
                        .semantics { contentDescription = "History, choose how many steps to go back or forward" }
                ) {
                    Text("History")
                }
                if (showUndoHistory) {
                    val backSteps = undoStack.size
                    val fwdSteps = redoStack.size
                    AlertDialog(
                        onDismissRequest = { showUndoHistory = false },
                        title = { Text("History", fontWeight = FontWeight.Bold) },
                        text = {
                            Column {
                                Text("Back", fontWeight = FontWeight.Bold)
                                if (backSteps == 0) {
                                    Text("Nothing to go back to.")
                                } else {
                                    Text("The newest change is first.")
                                    for (i in backSteps - 1 downTo 0) {
                                        val back = backSteps - i
                                        val stepName = undoLabels.getOrNull(i) ?: "Edit"
                                        OutlinedButton(
                                            onClick = {
                                                var lastName = stepName
                                                repeat(back) { undoOneMemoryStep()?.let { lastName = it } }
                                                showUndoHistory = false
                                                AccessibilityHelper.announceAction(
                                                    view, context,
                                                    "Went back " + back + (if (back == 1) " step. Undid " else " steps. Undid ") + lastName + "."
                                                )
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("btn_undo_step_$back")
                                        ) {
                                            Text(
                                                if (back == 1) "Back 1 step: $stepName" else "Back $back steps, newest is $stepName",
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                                Text("Forward", fontWeight = FontWeight.Bold)
                                if (fwdSteps == 0) {
                                    Text("Nothing to go forward to.")
                                } else {
                                    Text("The nearest step is first.")
                                    for (fwd in 1..fwdSteps) {
                                        val stepName = redoLabels.getOrNull(fwdSteps - fwd) ?: "Edit"
                                        OutlinedButton(
                                            onClick = {
                                                var lastName = stepName
                                                repeat(fwd) { redoOneMemoryStep()?.let { lastName = it } }
                                                showUndoHistory = false
                                                AccessibilityHelper.announceAction(
                                                    view, context,
                                                    "Went forward " + fwd + (if (fwd == 1) " step. Redid " else " steps. Redid ") + lastName + "."
                                                )
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("btn_redo_step_$fwd")
                                        ) {
                                            Text(
                                                if (fwd == 1) "Forward 1 step: $stepName" else "Forward $fwd steps, nearest is $stepName",
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { showUndoHistory = false }) { Text("Close") }
                        }
                    )
                }

                Button(
                    onClick = { performWorkspaceSave() },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_workspace_save")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Save workspace changes and return"
                        }
                ) {
                    Icon(Icons.Default.Check, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Save", fontWeight = FontWeight.Bold)
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(scrollState)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // The start, the quarters and the elapsed seconds are spoken by EffectSpeech
            // while the work runs, so the bar itself stays out of the announcements: a live
            // region around it is what gave him the endless "in progress, in progress".
            // It fills when the effect reports a real percentage and stays indeterminate when
            // the effect cannot measure itself.
            if (isProcessing) {
                val live = liveProgress
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics {
                            contentDescription = when {
                                live >= 0 -> "Working, " + live + " percent"
                                liveSeconds > 0 -> "Working, " + liveSeconds + " seconds"
                                else -> "Working"
                            }
                        }
                ) {
                    if (live >= 0) {
                        LinearProgressIndicator(
                            progress = { live / 100f },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            if (tool != AudioFeatureTool.RECORD_VOICE && statusText.isNotEmpty()) {
                Text(statusText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
            // The changes line says the work is not saved yet; the Save button sits right under it,
            // so the way to keep it is where the question about it is.
            val workHasUnsaved = hasChanges || undoStack.isNotEmpty() || fileUndoStack.isNotEmpty() || longUndoFiles.isNotEmpty()
            if (tool != AudioFeatureTool.RECORD_VOICE && workHasUnsaved) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Changes not saved yet.",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f).testTag("txt_workspace_unsaved")
                    )
                    Button(
                        onClick = { performWorkspaceSave() },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_workspace_save_inline")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Save changes now"
                            }
                    ) { Text("Save", fontWeight = FontWeight.Bold) }
                }
            }

            if (tool != AudioFeatureTool.RECORD_VOICE) {
                FeatureGuideButton(
                    featureTitle = tool.title,
                    onClick = { showGuideDialog = true },
                    testTag = "btn_workspace_feature_guide"
                )
            }


            val longNow = longRecording
            if (longNow != null) {
                val longRate = workingSampleRate.coerceAtLeast(8000)
                val longPlaySample = (currentPosMs.toDouble() / 1000.0 * longRate).toLong()
                val longHasRange = longMarkStartMs >= 0L && longMarkEndMs > longMarkStartMs
                val longStartSample = if (longHasRange) (longMarkStartMs.toDouble() / 1000.0 * longRate).toLong() else 0L
                val longEndSample = if (longHasRange) (longMarkEndMs.toDouble() / 1000.0 * longRate).toLong() else 0L
                LongRecordingPanel(
                    hasRange = longHasRange,
                    rangeText = if (longHasRange) {
                        "Marked range: " + AccessibilityHelper.formatTimeVisual(longMarkStartMs) +
                            " to " + AccessibilityHelper.formatTimeVisual(longMarkEndMs)
                    } else {
                        "No range marked yet."
                    },
                    onMarkStart = {
                        longMarkStartMs = currentPosMs
                        if (longMarkEndMs <= longMarkStartMs) longMarkEndMs = -1L
                        AccessibilityHelper.announceAction(
                            view,
                            context,
                            "Start marked at " + AccessibilityHelper.formatTimeVisual(longMarkStartMs)
                        )
                    },
                    onMarkEnd = {
                        if (longMarkStartMs < 0L) {
                            AccessibilityHelper.announceAction(view, context, "Mark the start first.")
                        } else if (currentPosMs <= longMarkStartMs) {
                            AccessibilityHelper.announceAction(view, context, "Move the playhead past the marked start, then mark the end.")
                        } else {
                            longMarkEndMs = currentPosMs
                            AccessibilityHelper.announceAction(
                                view,
                                context,
                                "End marked at " + AccessibilityHelper.formatTimeVisual(longMarkEndMs)
                            )
                        }
                    },
                    onClearMark = {
                        longMarkStartMs = -1L
                        longMarkEndMs = -1L
                        AccessibilityHelper.announceAction(view, context, "Marked range cleared.")
                    },
                    onTrim = {
                        applyLongEdit("Kept the marked range.") { it.trimmed(context, longStartSample, longEndSample) }
                    },
                    onDeleteRange = {
                        applyLongEdit("Deleted the marked range.") { it.without(context, longStartSample, longEndSample) }
                    },
                    onMuteRange = {
                        scope.launch {
                            isProcessing = true
                            try {
                                snapshotLongRecording()
                                withContext(Dispatchers.Default) { longNow.mute(longStartSample, longEndSample) }
                                longMarkStartMs = -1L
                                longMarkEndMs = -1L
                                playerManager.loadRecording(longNow)
                                hasChanges = true
                                AccessibilityHelper.announceAction(view, context, "Silenced the marked range.")
                            } finally {
                                isProcessing = false
                            }
                        }
                    },
                    onInsertSilence = {
                        applyLongEdit("Inserted one second of silence.") {
                            it.withSilence(context, longPlaySample, longRate.toLong())
                        }
                    },
                    onSplitAtPlayhead = {
                        scope.launch {
                            isProcessing = true
                            try {
                                val folder = com.example.storage.StorageExportManager.getAudioExportDirectory(context)
                                val base = workingBaseFile ?: workingTitle.substringBeforeLast('.')
                                val first = java.io.File(folder, base + " part 1.wav")
                                val second = java.io.File(folder, base + " part 2.wav")
                                val ok = withContext(Dispatchers.IO) {
                                    try {
                                        longNow.saveWavRange(first, 0L, longPlaySample)
                                        longNow.saveWavRange(second, longPlaySample, longNow.sampleCount)
                                        true
                                    } catch (_: Throwable) {
                                        false
                                    }
                                }
                                AccessibilityHelper.announceAction(
                                    view,
                                    context,
                                    if (ok) "Saved " + first.name + " and " + second.name else "The split could not be saved."
                                )
                            } finally {
                                isProcessing = false
                            }
                        }
                    },
                    onSave = { saveLongRecording() }
                )
            }

            val longFx = longRecording
            if (longFx != null) {
                val fxRate = workingSampleRate.coerceAtLeast(8000)
                val fxHasRange = longMarkStartMs >= 0L && longMarkEndMs > longMarkStartMs
                val fxStartSample = if (fxHasRange) (longMarkStartMs.toDouble() / 1000.0 * fxRate).toLong() else 0L
                val fxEndSample = if (fxHasRange) (longMarkEndMs.toDouble() / 1000.0 * fxRate).toLong() else 0L
                LongRecordingEffectsPanel(
                    gainDb = longGainDb,
                    onGainSet = { next ->
                        longGainDb = next.coerceIn(-12f, 12f)
                        AccessibilityHelper.announceAction(view, context, "Volume, " + spokenDecibels(longGainDb))
                    },
                    onApplyGain = {
                        val db = longGainDb
                        if (db == 0f) {
                            AccessibilityHelper.announceAction(view, context, "The volume is at no change. Move the Volume slider first.")
                        } else {
                            applyLongEffect("Volume set to " + spokenDecibels(db)) { rec, progress ->
                                com.example.audio.LongRecordingEffects.gain(context, rec, db, 0L, rec.sampleCount, progress)
                            }
                        }
                    },
                    hasRange = fxHasRange,
                    onFadeIn = {
                        applyLongEffect("Faded in over the marked range") { rec, progress ->
                            com.example.audio.LongRecordingEffects.fadeIn(context, rec, fxStartSample, fxEndSample, progress)
                        }
                    },
                    onFadeOut = {
                        applyLongEffect("Faded out over the marked range") { rec, progress ->
                            com.example.audio.LongRecordingEffects.fadeOut(context, rec, fxStartSample, fxEndSample, progress)
                        }
                    },
                    onNormalize = {
                        applyLongEffect("Normalized to full volume") { rec, progress ->
                            com.example.audio.LongRecordingEffects.normalize(context, rec, 0.98f, progress)
                        }
                    },
                    bassDb = longBassDb,
                    onBassSet = { next ->
                        longBassDb = next.coerceIn(-12f, 12f)
                        AccessibilityHelper.announceAction(view, context, "Bass, " + spokenDecibels(longBassDb))
                    },
                    midDb = longMidDb,
                    onMidSet = { next ->
                        longMidDb = next.coerceIn(-12f, 12f)
                        AccessibilityHelper.announceAction(view, context, "Middle, " + spokenDecibels(longMidDb))
                    },
                    trebleDb = longTrebleDb,
                    onTrebleSet = { next ->
                        longTrebleDb = next.coerceIn(-12f, 12f)
                        AccessibilityHelper.announceAction(view, context, "Treble, " + spokenDecibels(longTrebleDb))
                    },
                    onApplyTone = {
                        val bass = longBassDb
                        val mid = longMidDb
                        val treble = longTrebleDb
                        if (bass == 0f && mid == 0f && treble == 0f) {
                            AccessibilityHelper.announceAction(view, context, "The tone controls are at no change. Set at least one first.")
                        } else {
                            applyLongEffect("Tone controls applied") { rec, progress ->
                                val gains = floatArrayOf(bass, bass, mid, mid, mid, treble, treble)
                                com.example.audio.LongRecordingEffects.equalizer(context, rec, gains, progress)
                            }
                        }
                    },
                    onCompress = {
                        applyLongEffect("Evened out the loud and quiet parts") { rec, progress ->
                            com.example.audio.LongRecordingEffects.compressor(context, rec, -12f, 4f, 3f, true, progress)
                        }
                    },
                    roomPercent = longRoomPercent,
                    onRoomSet = { next ->
                        longRoomPercent = next.coerceIn(0, 60)
                        AccessibilityHelper.announceAction(view, context, "Room, " + longRoomPercent + " percent.")
                    },
                    onApplyReverb = {
                        val mix = longRoomPercent.toFloat() / 100f
                        if (mix <= 0f) {
                            AccessibilityHelper.announceAction(view, context, "The room is at zero percent. Move the Room slider first.")
                        } else {
                            applyLongEffect("Room added at " + longRoomPercent + " percent") { rec, progress ->
                                com.example.audio.LongRecordingEffects.reverb(context, rec, 0.45f, 0.40f, mix, progress)
                            }
                        }
                    }
                )
            }

            // These panels used to be drawn for every tool whenever audio was loaded, with no
            // button of their own. Each one now has a button, and only appears when it is chosen.
            var extraPanel by androidx.compose.runtime.remember {
                androidx.compose.runtime.mutableStateOf<String?>(null)
            }
            val showExtras = tool == AudioFeatureTool.EFFECTS_CLEANING
            if (showExtras && (workingPcm.isNotEmpty() || longRecording != null)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { extraPanel = if (extraPanel == "silence") null else "silence" },
                        modifier = Modifier.testTag("btn_fx_remove_silence")
                    ) { Text("Remove Silence") }
                    Button(
                        onClick = { extraPanel = if (extraPanel == "room") null else "room" },
                        modifier = Modifier.testTag("btn_fx_room_and_ring")
                    ) { Text("Room & Ring") }
                    Button(
                        onClick = { extraPanel = if (extraPanel == "broadcast") null else "broadcast" },
                        modifier = Modifier.testTag("btn_fx_broadcast_ready")
                    ) { Text("Make It Broadcast Ready") }
                }
                // Its own button, on its own line: it used to sit inside the Make It Broadcast
                // Ready card, where nobody would look for it.
                Button(
                    onClick = { extraPanel = if (extraPanel == "cleanone") null else "cleanone" },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_fx_clean_audio_one_click")
                ) { Text("Clean Audio in One Click") }
            }
            if (showExtras && extraPanel == "cleanone" && (workingPcm.isNotEmpty() || longRecording != null)) {
                CleanAudioOneClickPanel(onRun = { cleanAudioOneClick() })
            }
            if (showExtras && extraPanel == "room" && (workingPcm.isNotEmpty() || longRecording != null)) {
                RoomAndRingPanel(
                    ringSummary = ringSummary,
                    canCutRing = ringHz > 0.0 && longRecording == null,
                    roomStrength = roomStrength,
                    onRoomStrengthChange = { roomStrength = it },
                    onResetRoomStrength = { roomStrength = 0.5f },
                    onReduceRoom = { reduceTheRoom() },
                    onFindRing = { findRingingTone() },
                    onCutRing = { cutRingingTone() },
                    onVocode = { vocodeRecording(false) },
                    onVocodeWithHiss = { vocodeRecording(true) }
                )
            }
            if (showExtras && extraPanel == "silence") {
                RemoveSilencePanel(
                    busy = isProcessing,
                    onRemoveSilence = { settings -> removeSilence(settings) },
                    onTrimEdges = { thresholdDb, keepMs -> trimSilenceEdge(thresholdDb, keepMs, com.example.audio.EdgeTrim.BOTH) },
                    pauses = silencePauses,
                    scanning = silenceScanning,
                    scanProgress = silenceScanProgress,
                    onFindPauses = { settings -> findSilences(settings) },
                    onRemovePause = { span, settings -> removeSilencePause(span, settings) },
                    onClearPauses = { silencePauses = emptyList() }
                )
            }
            if (tool == AudioFeatureTool.BACKING_TRACK) {
                BackingTrackPanel(
                    trackTitle = backingTitle,
                    isPlaying = backingPlaying,
                    onChoose = { chooseBackingTrack() },
                    onPlay = { playBackingTrack() },
                    onStop = { stopBackingTrack() }
                )
            }
            if (tool == AudioFeatureTool.TAKES) {
                TakesPanel(
                    takeLabels = takeFiles.mapIndexed { index, take ->
                        "take " + (index + 1) + ", " + com.example.audio.Takes.seconds(take) + " seconds"
                    },
                    onKeep = { keepTake() },
                    onUse = { index -> useTake(index) }
                )
            }
            if (showExtras && extraPanel == "broadcast" && (workingPcm.isNotEmpty() || longRecording != null)) {
                BroadcastReadyPanel(onRun = { makeBroadcastReady() })
            }

            // Direct Entry Inline Audio Loader (NEVER shown on RECORD_VOICE or VOICE_OVER!)
            if (tool != AudioFeatureTool.RECORD_VOICE && tool != AudioFeatureTool.VOICE_OVER && !hasAudioLoaded && longRecording == null) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("card_workspace_load_audio_inline"),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isHighContrast) Color(0xFF141414) else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                    ),
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Load Audio to Start Editing", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        Text("Select an audio file from your device, pick an export, or create a 5-second canvas right here without going back.")
                        Button(
                            onClick = { openAudioFileLauncher.launch(arrayOf("audio/*")) },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_inline_pick_audio")
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Choose Audio File", fontWeight = FontWeight.Bold)
                        }
                        if (audioExports.isNotEmpty()) {
                            OutlinedButton(
                                onClick = { showExportPickerDialog = true },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_inline_pick_export")
                            ) { Text("Pick from Saved Exports (${audioExports.size})") }
                        }
                        OutlinedButton(
                            onClick = {
                                val sr = StudioAudioProcessor.SAMPLE_RATE
                                longRecording?.delete()
                                longRecording = null
                                longUndoFiles = emptyList()
                                workingTitle = "Blank Track 5s"
                                workingBaseFile = "BlankTrack"
                                workingFilePath = null
                                workingFileDurationMs = 0L
                                fileUndoStack.clear()
                                workingPcm = ShortArray(sr * 5)
                                workingRightPcm = null
                                undoStack.clear()
                                rightUndoStack.clear()
                                undoLabels.clear()
                                redoStack.clear()
                                redoRightStack.clear()
                                redoLabels.clear()
                                workingSampleRate = sr
                                trimStartMs = 0L
                                trimEndMs = 5000L
                                trimMarkersDirtySinceLastEdit = false
                                hasExplicitEndMarker = false
                                gapInitialMarkMs = null
                                playFromMovedStartMarker = false
                                pendingSeekAfterPcmUpdate = null
                                hasChanges = true
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_inline_blank_canvas")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Create 5s Blank Audio Canvas")
                        }
                    }
                }
            }

            val isCuttingNavigationTool = tool in setOf(
                AudioFeatureTool.TRIM_CUT,
                AudioFeatureTool.MULTI_TRIM,
                AudioFeatureTool.DELETE_PART_MULTI,
                AudioFeatureTool.SPLITTER,
                AudioFeatureTool.AUTO_SPLITTER
            )

            // Waveform + Step Controls + Dedicated Preview + Transport strictly for cutting/splitting workspaces
            if (workingPcm.isNotEmpty() && isCuttingNavigationTool) {
                AccessibleAudioWaveform(
                    currentMs = currentPosMs,
                    durationMs = initialDurationMs,
                    trimStartMs = trimStartMs,
                    trimEndMs = trimEndMs,
                    samples = workingPcm,
                    visualMode = visualMode,
                    windowStartMsOverride = viewport.startMs,
                    windowSpanMsOverride = viewportSpanMs,
                    verticalZoom = verticalZoom,
                    followCursor = followCursor,
                    visualModeEnabled = visualModeEnabled,
                    showWaveformDisplay = showWaveformDisplay,
                    showZoomControls = showZoomControls,
                    onVerticalZoomChange = { verticalZoom = it },
                    onZoomInAction = {
                        // NEVER auto-play on Zoom In; preserve exact currentPosMs and announce feedback
                        val curSpan = viewportSpanMs ?: initialDurationMs.coerceAtLeast(10L)
                        val nextSpan = (curSpan / 2L).coerceAtLeast(10L)
                        viewportSpanMs = nextSpan
                        viewportStartMs = (currentPosMs - nextSpan / 2L).coerceIn(0L, (initialDurationMs - nextSpan).coerceAtLeast(0L))
                        val zoomFactor = (initialDurationMs.toFloat() / nextSpan.toFloat()).coerceAtLeast(1.0f)
                        val detail = WaveformViewportMath.formatZoomFeedback(zoomFactor, nextSpan, initialDurationMs, currentPosMs)
                        AccessibilityHelper.announceZoomIn(view, detail)
                        if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.CLICK)
                    },
                    onZoomOutAction = {
                        // NEVER auto-play on Zoom Out; preserve exact currentPosMs and announce feedback
                        val curSpan = viewportSpanMs ?: initialDurationMs.coerceAtLeast(200L)
                        val nextSpan = (curSpan * 2L).coerceAtMost(initialDurationMs)
                        if (nextSpan >= initialDurationMs) {
                            viewportSpanMs = null
                            viewportStartMs = 0L
                            val detail = WaveformViewportMath.formatZoomFeedback(1.0f, initialDurationMs, initialDurationMs, currentPosMs)
                            AccessibilityHelper.announceZoomOut(view, detail)
                        } else {
                            viewportSpanMs = nextSpan
                            viewportStartMs = (currentPosMs - nextSpan / 2L).coerceIn(0L, (initialDurationMs - nextSpan).coerceAtLeast(0L))
                            val zoomFactor = (initialDurationMs.toFloat() / nextSpan.toFloat()).coerceAtLeast(1.0f)
                            val detail = WaveformViewportMath.formatZoomFeedback(zoomFactor, nextSpan, initialDurationMs, currentPosMs)
                            AccessibilityHelper.announceZoomOut(view, detail)
                        }
                        if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.CLICK)
                    },
                    onZoomFitAction = {
                        viewportSpanMs = null
                        viewportStartMs = 0L
                        val detail = WaveformViewportMath.formatZoomFeedback(1.0f, initialDurationMs, initialDurationMs, currentPosMs)
                        AccessibilityHelper.announceAction(view, context, "Fit Full Track, $detail")
                    },
                    onToggleVisualMode = {
                        visualMode = if (visualMode == AudioVisualMode.WAVEFORM) AudioVisualMode.SPECTRUM else AudioVisualMode.WAVEFORM
                    },
                    onSeek = { targetMs ->
                        playFromMovedStartMarker = false
                        isMarkerStepAuditioning = false
                        playerManager.seekTo(targetMs)
                    },
                    isPlaying = isPlaying,
                    positionFlow = playerManager.currentPositionMs,
                    showTrimExtraControls = showTrimExtraControls
                )

                AccessibleTransportControls(
                    isPlaying = isPlaying,
                    currentPositionMs = currentPosMs,
                    onPlayPause = { toggleTransportPlayback() },
                    onStop = {
                        playFromMovedStartMarker = false
                        isMarkerStepAuditioning = false
                        playerManager.stop()
                        ensureMainBufferLoadedForTransport()
                        playerManager.seekTo(0L)
                    },
                    onRewind5s = {
                        playFromMovedStartMarker = false
                        ensureMainBufferLoadedForTransport()
                        playerManager.seekTo((currentPosMs - 5000L).coerceAtLeast(0L))
                    },
                    onForward5s = {
                        playFromMovedStartMarker = false
                        ensureMainBufferLoadedForTransport()
                        playerManager.seekTo((currentPosMs + 5000L).coerceAtMost(initialDurationMs))
                    },
                    onNudge = { delta ->
                        playFromMovedStartMarker = false
                        ensureMainBufferLoadedForTransport()
                        playerManager.seekTo((currentPosMs + delta).coerceIn(0L, initialDurationMs))
                    },
                    activeScrubDirection = scrubDir,
                    scrubSpeed = recordingSettings?.audioScrubSpeed ?: 3.5f,
                    onChangeScrubSpeed = null,
                    onToggleScrubRewind = {
                        playFromMovedStartMarker = false
                        ensureMainBufferLoadedForTransport()
                        playerManager.toggleScrub(ScrubDirection.REWIND)
                    },
                    onToggleScrubForward = {
                        playFromMovedStartMarker = false
                        ensureMainBufferLoadedForTransport()
                        playerManager.toggleScrub(ScrubDirection.FORWARD)
                    },
                    onJumpStart = {
                        playFromMovedStartMarker = false
                        ensureMainBufferLoadedForTransport()
                        playerManager.seekTo(0L)
                    },
                    onJumpEnd = {
                        playFromMovedStartMarker = false
                        ensureMainBufferLoadedForTransport()
                        playerManager.seekTo(initialDurationMs)
                    },
                    onPlaySelection = {
                        playFromMovedStartMarker = false
                        isMarkerStepAuditioning = false
                        ensureMainBufferLoadedForTransport()
                        val s = trimStartMs.coerceIn(0L, initialDurationMs)
                        val e = trimEndMs.coerceIn(s, initialDurationMs)
                        playerManager.play(startFromMs = s, endLimitMs = e, loopSegment = false)
                    },
                    onPlayLoop = {
                        playFromMovedStartMarker = false
                        isMarkerStepAuditioning = false
                        ensureMainBufferLoadedForTransport()
                        val s = trimStartMs.coerceIn(0L, initialDurationMs)
                        val e = trimEndMs.coerceIn(s, initialDurationMs)
                        playerManager.play(startFromMs = s, endLimitMs = e, loopSegment = true)
                    },
                    zoomStepMs = activeStepMs,
                    onStepSeek = { delta ->
                        playFromMovedStartMarker = false
                        ensureMainBufferLoadedForTransport()
                        val next = (currentPosMs + delta).coerceIn(0L, initialDurationMs)
                        playerManager.seekTo(next)
                    },
                    onPreviewCursor = {
                        playFromMovedStartMarker = false
                        triggerPreviewAroundCursorOrSelection()
                    },
                    showTrimExtraControls = showTrimExtraControls
                )
            }

            // Tool-Specific Content
            fun spokenCount(n: Int): String = when (n) {
                0 -> "No"; 1 -> "One"; 2 -> "Two"; 3 -> "Three"; 4 -> "Four"; 5 -> "Five"
                6 -> "Six"; 7 -> "Seven"; 8 -> "Eight"; 9 -> "Nine"; 10 -> "Ten"
                11 -> "Eleven"; 12 -> "Twelve"; 13 -> "Thirteen"; 14 -> "Fourteen"; 15 -> "Fifteen"
                16 -> "Sixteen"; 17 -> "Seventeen"; 18 -> "Eighteen"; 19 -> "Nineteen"; 20 -> "Twenty"
                else -> n.toString()
            }

            fun spokenMarksLeft(left: Int): String = when (left) {
                0 -> "No marks left"
                1 -> "One mark left"
                else -> spokenCount(left) + " marks left"
            }

            // With cue marks placed, Mute takes the earliest one and silences from it to the playhead,
            // then parks the playhead at the end of what it silenced so playback carries on after it.
            fun muteSelectionOrMarkedPart() {
                val mark = cuePoints.minByOrNull { it.positionMs }?.positionMs
                if (mark == null) {
                    // Start marker to the playhead while the playhead sits inside the selection, so the
                    // same press can be repeated down the song. Playhead outside the selection still
                    // mutes the whole Start to Finish range.
                    val s0 = trimStartMs
                    val e0 = trimEndMs
                    val pos = currentPosMs
                    val inside = pos > s0 && pos < e0
                    val toMs = if (inside) pos else e0
                    if (toMs <= s0) {
                        AccessibilityHelper.announceAction(
                            view,
                            context,
                            "Nothing to mute yet. Put Start where the part begins, then play on and press Mute Selection."
                        )
                        return
                    }
                    applyTransform("Muted selection", postEditSeekMs = toMs) { src ->
                        StudioAudioProcessor.muteSelection(src, s0, toMs, workingSampleRate)
                    }
                    if (inside) trimStartMs = toMs
                    AccessibilityHelper.announceAction(
                        view,
                        context,
                        "Silenced " + AccessibilityHelper.formatTimeSpoken(s0) + " to " +
                            AccessibilityHelper.formatTimeSpoken(toMs) + ". " +
                            (if (inside) "Start moved to " + AccessibilityHelper.formatTimeSpoken(toMs) + ". Play on to the next part, then press Mute Selection again." else "Start and Finish are unchanged.")
                    )
                    return
                }
                if (currentPosMs <= mark) {
                    AccessibilityHelper.announceAction(view, context, "The playhead is not past the mark yet. Let it play into the part, then press Mute again.")
                    return
                }
                val endMs = currentPosMs
                trimStartMs = mark
                trimEndMs = endMs
                applyTransform("Muted marked part", postEditSeekMs = endMs) { src ->
                    StudioAudioProcessor.muteSelection(src, mark, endMs, workingSampleRate)
                }
                cuePoints = cuePoints.filterNot { it.positionMs == mark }
                AccessibilityHelper.announceAction(
                    view,
                    context,
                    "Marked part silenced, " + AccessibilityHelper.formatTimeSpoken(mark) + " to " +
                        AccessibilityHelper.formatTimeSpoken(endMs) + ". " + spokenMarksLeft(cuePoints.size) + "."
                )
            }

            when (tool) {
                AudioFeatureTool.TRIM_CUT -> {
                    if (workingPcm.isNotEmpty()) {
                        val trimMinGap = if (initialDurationMs > 0L) 1L else 0L
                        AccessibleTrimSection(
                            currentMs = currentPosMs,
                            durationMs = initialDurationMs,
                            trimStartMs = trimStartMs,
                            trimEndMs = trimEndMs,
                            currentPositionMsProvider = { playerManager.currentPositionMs.value },
                            stepMs = activeStepMs,
                            onPreviewCursor = { triggerPreviewAroundCursorOrSelection() },
                onSeekCursor = { playerManager.seekTo(it) },
                isPlaying = isPlaying,
                onTogglePlayPause = { toggleTransportPlayback() },
                onPlayFromCursor = { playerManager.play(startFromMs = playerManager.currentPositionMs.value) },
                onSaveSelectionAsFile = {
                    val start = trimStartMs.coerceIn(0L, initialDurationMs.coerceAtLeast(0L))
                    val end = trimEndMs.coerceIn(start, initialDurationMs.coerceAtLeast(0L))
                    if (workingPcm.isEmpty() || end <= start) {
                        AccessibilityHelper.announceAction(
                            view,
                            "Nothing to save. Set Start and Finish around the part you want."
                        )
                    } else {
                        val selection = StudioAudioProcessor.cropToSelection(
                            workingPcm,
                            start,
                            end,
                            workingSampleRate
                        )
                        // The right channel is cut the same way, so a stereo take is saved stereo.
                        val rightSelection = workingRightPcm
                            ?.takeIf { it.size == workingPcm.size }
                            ?.let {
                                StudioAudioProcessor.cropToSelection(
                                    it,
                                    start,
                                    end,
                                    workingSampleRate
                                )
                            }
                            ?.takeIf { it.size == selection.size }
                        if (selection.isEmpty()) {
                            AccessibilityHelper.announceAction(
                                view,
                                "Nothing to save. Set Start and Finish around the part you want."
                            )
                        } else {
                            val folder = com.example.storage.StorageExportManager.getAudioExportDirectory(context)
                            runCatching { folder.mkdirs() }
                            val stamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US)
                                .format(java.util.Date())
                            val base = workingTitle.ifBlank { "Selection" }.replace(' ', '_')
                            val target = java.io.File(folder, base + "_selection_" + stamp + ".wav")
                            scope.launch {
                                try {
                                    withContext(kotlinx.coroutines.Dispatchers.IO) {
                                        if (rightSelection != null) {
                                            audioProcessor.writeWavStereoFile(
                                                target,
                                                selection,
                                                rightSelection,
                                                workingSampleRate
                                            )
                                        } else {
                                            audioProcessor.writeWavFile(
                                                target,
                                                selection,
                                                workingSampleRate
                                            )
                                        }
                                    }
                                    runCatching { mediaRepository.refreshExports() }
                                    AccessibilityHelper.announceAction(
                                        view,
                                        "Saved the selection as " + target.name + " in " + folder.name + "."
                                    )
                                } catch (t: Throwable) {
                                    com.example.util.StudioErrorReport.report(
                                        context,
                                        "Save selection as new file",
                                        t,
                                        detail = "Writing the marked range to " + target.absolutePath
                                    )
                                    AccessibilityHelper.announceAction(
                                        view,
                                        "The selection could not be saved. Copy Error copies the details."
                                    )
                                }
                            }
                        }
                    }
                },
                onApplyTrim = {
                    val trimS = trimStartMs
                    val trimE = trimEndMs
                    if (trimE > trimS) {
                        applyTransform("Trimmed to selection", resetTrimFlags = true, postEditStartMs = 0L) { src ->
                            StudioAudioProcessor.cropToSelection(src, trimS, trimE, workingSampleRate)
                        }
                    }
                },
                            onSetTrimStart = { next ->
                                val clamped = next.coerceIn(0L, (trimEndMs - trimMinGap).coerceAtLeast(0L))
                                trimStartMs = clamped
                                trimMarkersDirtySinceLastEdit = true
                                val playingContinuously = isPlaying && !isAuditioningPreview && !isMarkerStepAuditioning
                                gapInitialMarkMs = clamped
                                if (!playingContinuously) {
                                    playFromMovedStartMarker = true
                                    playerManager.seekTo(clamped)
                                }
                            },
                            onSetTrimEnd = { next ->
                                trimEndMs = next.coerceIn((trimStartMs + trimMinGap).coerceAtMost(initialDurationMs), initialDurationMs)
                                trimMarkersDirtySinceLastEdit = true
                                hasExplicitEndMarker = true
                            },
                            onFineTuneStart = { delta ->
                                val oldStart = trimStartMs
                                val clamped = (oldStart + delta).coerceIn(0L, (trimEndMs - trimMinGap).coerceAtLeast(0L))
                                trimStartMs = clamped
                                trimMarkersDirtySinceLastEdit = true
                                val playingContinuously = isPlaying && !isAuditioningPreview && !isMarkerStepAuditioning
                                if (playingContinuously) {
                                    if (gapInitialMarkMs == null) {
                                        gapInitialMarkMs = minOf(oldStart, clamped)
                                    }
                                } else {
                                    gapInitialMarkMs = clamped
                                    playFromMovedStartMarker = true
                                    playerManager.seekTo(clamped)
                                }
                            },
                            onFineTuneEnd = { delta ->
                                trimEndMs = (trimEndMs + delta).coerceIn((trimStartMs + trimMinGap).coerceAtMost(initialDurationMs), initialDurationMs)
                                trimMarkersDirtySinceLastEdit = true
                                hasExplicitEndMarker = true
                            },
                            onMarkerCommittedPreview = { s, e, isStart, step ->
                                auditionTrimMarkerStep(s, e, isStart, step)
                            },
                            onPreviewTrim = {
                                val selSpan = (trimEndMs - trimStartMs).coerceAtLeast(0L)
                                if (selSpan in 1L..400L) {
                                    playerManager.playShortFadedPreview(trimStartMs, selSpan, returnCursorToMs = currentPosMs)
                                } else {
                                    playerManager.play(startFromMs = trimStartMs, endLimitMs = trimEndMs, loopSegment = false)
                                }
                            },
                            showTrimExtraControls = showTrimExtraControls
                        )

                        // Trim Selection Actions (strictly Trim/Cut/Edit actions; NO effects here!)
                        Card(
                            modifier = Modifier.fillMaxWidth().testTag("card_trim_edit_actions"),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isHighContrast) Color(0xFF141414) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                            )
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Selection Edit Actions", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            trimStartMs = 0L
                                            trimEndMs = initialDurationMs
                                            trimMarkersDirtySinceLastEdit = false
                                            hasExplicitEndMarker = initialDurationMs > 0L
                                            gapInitialMarkMs = null
                                            playFromMovedStartMarker = false
                                            AccessibilityHelper.announceAction(view, context, "Selected full track")
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("btn_workspace_select_all").semantics(mergeDescendants = true) {
                                            role = Role.Button; contentDescription = "Select all audio"
                                        }
                                    ) { Text("Select All") }

                                    OutlinedButton(
                                        onClick = {
                                            val (snappedS, snappedE) = StudioAudioProcessor.snapRangeToZeroCrossings(
                                                workingPcm, trimStartMs, trimEndMs, workingSampleRate
                                            )
                                            trimStartMs = snappedS
                                            trimEndMs = snappedE
                                            AccessibilityHelper.announceAction(view, context, "Snapped markers to zero crossings")
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("btn_workspace_snap_zero_crossing").semantics(mergeDescendants = true) {
                                            role = Role.Button; contentDescription = "Snap selection markers to zero crossing"
                                        }
                                    ) { Text("Snap Zero-Crossing") }

                                    if (showTrimExtraControls) {
                                        OutlinedButton(
                                            onClick = {
                                                val pre = (trimStartMs - 1500L).coerceAtLeast(0L)
                                                playerManager.play(startFromMs = pre, endLimitMs = trimStartMs.coerceAtLeast(pre + 200L), loopSegment = false)
                                                AccessibilityHelper.announceAction(view, context, "Playing pre-roll before start marker")
                                            },
                                            modifier = Modifier.heightIn(min = 48.dp).testTag("btn_workspace_pre_roll").semantics(mergeDescendants = true) {
                                                role = Role.Button; contentDescription = "Play 1.5 second pre-roll before start marker"
                                            }
                                        ) { Text("Pre-Roll") }
                                    }

                                    OutlinedButton(
                                        onClick = { muteSelectionOrMarkedPart() },
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("btn_workspace_mute_selection").semantics(mergeDescendants = true) {
                                            role = Role.Button; contentDescription = "Mute selected audio region"
                                        }
                                    ) { Text("Mute Selection") }

                                    OutlinedButton(
                                        onClick = {
                                            val mark = cuePoints.minByOrNull { it.positionMs }?.positionMs
                                            if (mark == null) {
                                                AccessibilityHelper.announceAction(view, context, "No marks. Place a cue mark where the part starts, then press this again.")
                                            } else if (currentPosMs <= mark) {
                                                AccessibilityHelper.announceAction(view, context, "The playhead is not past the mark yet. Let it play into the part, then press again.")
                                            } else {
                                                val fromMs = mark
                                                val toMs = currentPosMs
                                                trimStartMs = fromMs
                                                trimEndMs = toMs
                                                applyTransform("Muted marked part", postEditSeekMs = toMs) { src ->
                                                    StudioAudioProcessor.muteSelection(src, fromMs, toMs, workingSampleRate)
                                                }
                                                cuePoints = cuePoints.filterNot { it.positionMs == mark }
                                                AccessibilityHelper.announceAction(
                                                    view,
                                                    context,
                                                    "Marked part silenced, " +
                                                        AccessibilityHelper.formatTimeSpoken(fromMs) + " to " +
                                                        AccessibilityHelper.formatTimeSpoken(toMs) + ". " +
                                                        spokenMarksLeft(cuePoints.size) + "."
                                                )
                                            }
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("btn_workspace_mute_marked").semantics(mergeDescendants = true) {
                                            role = Role.Button; contentDescription = "Mute from the earliest mark to the playhead, then clear that mark"
                                        }
                                    ) { Text("Mute from Mark to Here") }

                                    OutlinedButton(
                                        onClick = {
                                            val mark = cuePoints.minByOrNull { it.positionMs }?.positionMs
                                            if (mark == null) {
                                                AccessibilityHelper.announceAction(view, context, "No marks. Place a cue mark where the part starts, then press this again.")
                                            } else if (currentPosMs <= mark) {
                                                AccessibilityHelper.announceAction(view, context, "The playhead is not past the mark yet. Let it play into the part, then press again.")
                                            } else {
                                                val fromMs = mark
                                                val toMs = currentPosMs
                                                trimStartMs = fromMs
                                                trimEndMs = toMs
                                                applyTransform("Deleted marked part", postEditSeekMs = fromMs) { src ->
                                                    StudioAudioProcessor.deleteSelection(src, fromMs, toMs, workingSampleRate)
                                                }
                                                cuePoints = cuePoints.filterNot { it.positionMs == mark }
                                                AccessibilityHelper.announceAction(
                                                    view,
                                                    context,
                                                    "Marked part deleted, " +
                                                        AccessibilityHelper.formatTimeSpoken(fromMs) + " to " +
                                                        AccessibilityHelper.formatTimeSpoken(toMs) + ", the gap closed. " +
                                                        spokenMarksLeft(cuePoints.size) + "."
                                                )
                                            }
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("btn_workspace_delete_marked").semantics(mergeDescendants = true) {
                                            role = Role.Button; contentDescription = "Delete from the earliest mark to the playhead and close the gap"
                                        }
                                    ) { Text("Delete from Mark to Here") }

                                    OutlinedButton(
                                        onClick = {
                                            val had = cuePoints.size
                                            cuePoints = emptyList()
                                            AccessibilityHelper.announceAction(view, context, if (had == 0) "There were no marks to clear." else "Cleared " + spokenCount(had) + " marks.")
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("btn_workspace_clear_marks").semantics(mergeDescendants = true) {
                                            role = Role.Button; contentDescription = "Clear all cue marks"
                                        }
                                    ) { Text("Clear Marks") }

                                    OutlinedButton(
                                        onClick = {
                                            val s = trimStartMs
                                            val e = trimEndMs
                                            clipboardPcm = StudioAudioProcessor.cropToSelection(workingPcm, s, e, workingSampleRate)
                                            AccessibilityHelper.announceAction(view, context, "Copied selection to clipboard")
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("btn_workspace_copy").semantics(mergeDescendants = true) {
                                            role = Role.Button; contentDescription = "Copy selection"
                                        }
                                    ) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = null)
                                        Spacer(Modifier.width(4.dp))
                                        Text("Copy")
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            val livePos = playerManager.currentPositionMs.value.coerceIn(0L, initialDurationMs)
                                            val range = resolveTrimDeleteRangeMs(
                                                trimStartMs = trimStartMs,
                                                trimEndMs = trimEndMs,
                                                durationMs = initialDurationMs,
                                                currentPlayheadMs = livePos,
                                                hasExplicitEndMarker = hasExplicitEndMarker,
                                                gapInitialMarkMs = gapInitialMarkMs
                                            )
                                            if (range == null) {
                                                AccessibilityHelper.announceAction(
                                                    view,
                                                    context,
                                                    "Play across the section to cut or set Finish marker first"
                                                )
                                            } else {
                                                val (s, e) = range
                                                playerManager.stop()
                                                clipboardPcm = StudioAudioProcessor.cropToSelection(workingPcm, s, e, workingSampleRate)
                                                applyTransform("Cut selection to clipboard", resetTrimFlags = true, postEditStartMs = s) { src ->
                                                    StudioAudioProcessor.deleteSelection(src, s, e, workingSampleRate)
                                                }
                                            }
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("btn_workspace_cut").semantics(mergeDescendants = true) {
                                            role = Role.Button; contentDescription = "Cut selection"
                                        }
                                    ) {
                                        Icon(Icons.Default.ContentCut, contentDescription = null)
                                        Spacer(Modifier.width(4.dp))
                                        Text("Cut")
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            val clip = clipboardPcm
                                            if (clip != null && clip.isNotEmpty()) {
                                                val idx = ((currentPosMs.toDouble() / 1000.0) * workingSampleRate).toInt().coerceIn(0, workingPcm.size)
                                                applyTransform("Pasted clipboard at cursor") { src ->
                                                    src.copyOfRange(0, idx) + clip + src.copyOfRange(idx, src.size)
                                                }
                                            }
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("btn_workspace_paste").semantics(mergeDescendants = true) {
                                            role = Role.Button; contentDescription = "Paste at cursor"
                                        }
                                    ) {
                                        Icon(Icons.Default.ContentPaste, contentDescription = null)
                                        Spacer(Modifier.width(4.dp))
                                        Text("Paste")
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            val livePos = playerManager.currentPositionMs.value.coerceIn(0L, initialDurationMs)
                                            val range = resolveTrimDeleteRangeMs(
                                                trimStartMs = trimStartMs,
                                                trimEndMs = trimEndMs,
                                                durationMs = initialDurationMs,
                                                currentPlayheadMs = livePos,
                                                hasExplicitEndMarker = hasExplicitEndMarker,
                                                gapInitialMarkMs = gapInitialMarkMs
                                            )
                                            if (range == null) {
                                                AccessibilityHelper.announceAction(
                                                    view,
                                                    context,
                                                    "Play across the section to delete or set Finish marker first"
                                                )
                                            } else {
                                                val (s, e) = range
                                                playerManager.stop()
                                                val announcement = if (hasExplicitEndMarker) {
                                                    "Deleted selection with ripple adjustment"
                                                } else {
                                                    "Deleted marked gap with ripple adjustment"
                                                }
                                                applyTransform(announcement, resetTrimFlags = true, postEditStartMs = s) { src ->
                                                    StudioAudioProcessor.deleteSelection(src, s, e, workingSampleRate)
                                                }
                                            }
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("btn_workspace_delete").semantics(mergeDescendants = true) {
                                            role = Role.Button; contentDescription = "Delete selection"
                                        }
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = null)
                                        Spacer(Modifier.width(4.dp))
                                        Text("Delete")
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            val s = trimStartMs
                                            val e = trimEndMs
                                            applyTransform("Cropped to selection", postEditStartMs = 0L) { src ->
                                                StudioAudioProcessor.cropToSelection(src, s, e, workingSampleRate)
                                            }
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("btn_workspace_crop").semantics(mergeDescendants = true) {
                                            role = Role.Button; contentDescription = "Crop to selection"
                                        }
                                    ) {
                                        Icon(Icons.Default.Crop, contentDescription = null)
                                        Spacer(Modifier.width(4.dp))
                                        Text("Crop Keep")
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            applyTransform("Truncated long silence pauses") { src ->
                                                StudioAudioProcessor.truncateSilence(src, -40f, 450L, 160L, workingSampleRate)
                                            }
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("btn_workspace_truncate_silence").semantics(mergeDescendants = true) {
                                            role = Role.Button; contentDescription = "Truncate silence pauses"
                                        }
                                    ) { Text("Truncate Silence") }
                                }
                            }
                        }
                    }
                }

                AudioFeatureTool.EFFECTS_CLEANING -> {
                    if (hasAudioLoaded) {
                        AudioWorkspaceEffectsSection(
                            onLiveEffectChain = { chain ->
                                if (chain == null) playerManager.clearLiveEffectChain()
                                else playerManager.setLiveEffectChain(chain)
                            },
                            pcm = workingPcm,
                            sampleRate = workingSampleRate,
                            currentPosMs = currentPosMs,
                            durationMs = initialDurationMs,
                            trimStartMs = trimStartMs,
                            trimEndMs = trimEndMs,
                            editSettings = editSettings,
                            fxSettings = fxSettings,
                            selectedEq = selectedEq,
                            audioProcessor = audioProcessor,
                            learnedNoiseProfile = learnedNoiseProfile,
                            onLearnedNoiseProfileChange = {
                                learnedNoiseProfile = it
                                hasChanges = true
                            },
                            isPlayingAudio = isPlaying,
                            onSetLiveDenoise = { params, on ->
                                if (on && params != null) {
                                    playerManager.setRealtimeDenoiseParams(params)
                                    playerManager.setRealtimeNoiseProfile(learnedNoiseProfile)
                                    playerManager.setRealtimeDenoiseEnabled(true)
                                } else {
                                    playerManager.setRealtimeDenoiseEnabled(false)
                                }
                            },
                            isAuditioningPreview = isAuditioningPreview,
                            onTogglePlayback = { toggleTransportPlayback() },
                            onStopPreview = {
                                playerManager.stop()
                                ensureMainBufferLoadedForTransport()
                            },
                            onUpdateEditSettings = {
                                editSettings = it
                                hasChanges = true
                            },
                            onUpdateFxSettings = {
                                fxSettings = it
                                hasChanges = true
                            },
                            onSelectEq = {
                                selectedEq = it
                                hasChanges = true
                            },
                            onSetTrimRange = { s, e ->
                                trimStartMs = s
                                trimEndMs = e
                            },
                            onApplyPcmTransform = { ann, fn -> applyTransform(ann, resetTrimFlags = true, transform = fn) },
                            onApplyStereoTransform = { ann, fn -> applyTransform(ann, resetTrimFlags = true, stereoPair = fn, transform = { it }) },
                            hasStereo = workingRightPcm != null && workingRightPcm?.size == workingPcm.size,
                            onApplyFullTrackTransform = { ann, fn -> applyTransform(ann, resetTrimFlags = true, transform = fn) },
                            onApplyBlockTransform = { ann, transformFactory, fallbackFn ->
                                // A recording that lives only in a work file, with no working WAV
                                // behind it, is run through the same block transform a chunk at a
                                // time instead of being refused, and says its percentage as it goes.
                                if (longRecording != null && workingFilePath == null) {
                                    applyLongEffect(ann, { ann }) { recording, progress ->
                                        com.example.audio.LongRecordingEffects.blockTransform(
                                            context,
                                            recording,
                                            transformFactory,
                                            progress
                                        )
                                    }
                                } else {
                                    applyStreamTransform(ann, transformFactory, fallbackFn)
                                }
                            },
                            onAuditionTransform = { ann, fn ->
                                val srcSnap = workingPcm
                                val srSnap = workingSampleRate
                                val sMs = trimStartMs
                                val eMs = trimEndMs
                                scope.launch {
                                    isProcessing = true
                                    try {
                                        val rendered = withContext(Dispatchers.Default) {
                                            val previewSlice = if (StudioAudioProcessor.isSubRangeSelection(srcSnap.size, sMs, eMs, srSnap)) {
                                                StudioAudioProcessor.cropToSelection(srcSnap, sMs, eMs, srSnap)
                                            } else {
                                                srcSnap
                                            }
                                            fn(previewSlice)
                                        }
                                        isAuditioningPreview = true
                                        playerManager.loadPcmData(rendered, srSnap)
                                        playerManager.play(startFromMs = 0L, endLimitMs = null, loopSegment = false)
                                         AccessibilityHelper.announceAction(view, context, "Auditioning: $ann")
                                    } catch (t: Throwable) {
                                        if (t is kotlinx.coroutines.CancellationException) throw t
                                        val msg = if (t is OutOfMemoryError) {
                                            "Not enough memory to preview this selection."
                                        } else {
                                            "Preview failed: ${t.localizedMessage ?: "Audio error"}"
                                        }
                                        AccessibilityHelper.announceAction(view, context, msg)
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    } finally {
                                        isProcessing = false
                                    }
                                }
                            },
                            onAuditionPreviewBuffer = { buffer, ann ->
                                isAuditioningPreview = true
                                playerManager.loadPcmData(buffer, workingSampleRate)
                                playerManager.play(startFromMs = 0L, endLimitMs = null, loopSegment = false)
                                AccessibilityHelper.announceAction(view, context, ann)
                            },
                            onReadPreviewWindow = { startMs, lengthMs ->
                                val rec = longRecording
                                if (rec == null) {
                                    null
                                } else {
                                    val rate = workingSampleRate.coerceAtLeast(8000)
                                    val channels = rec.channels.coerceIn(1, 2)
                                    val fromFrame = ((startMs.toDouble() / 1000.0) * rate).toLong()
                                        .coerceIn(0L, (rec.sampleCount - 1L).coerceAtLeast(0L))
                                    val wantFrames = ((lengthMs.toDouble() / 1000.0) * rate).toLong()
                                        .coerceAtLeast(1L)
                                    val frames = minOf(wantFrames, rec.sampleCount - fromFrame)
                                        .toInt().coerceAtLeast(1)
                                    val buffer = ShortArray(frames * channels)
                                    val got = rec.read(fromFrame, buffer, frames)
                                    if (got <= 0) {
                                        null
                                    } else if (channels == 2) {
                                        ShortArray(got) { i ->
                                            ((buffer[i * 2].toInt() + buffer[i * 2 + 1].toInt()) / 2).toShort()
                                        }
                                    } else {
                                        buffer.copyOf(got)
                                    }
                                }
                            },
                            onLivePreviewBuffer = { buffer ->
                                isAuditioningPreview = true
                                playerManager.loadPcmData(buffer, workingSampleRate)
                                playerManager.play(startFromMs = 0L, endLimitMs = null, loopSegment = false)
                            },
                            onUpdatePendingQueueEdit = { pendingQueueEdit = it }
                        )
                    }
                }

                else -> {
                    if (workingPcm.isNotEmpty() || tool == AudioFeatureTool.RECORD_VOICE || tool == AudioFeatureTool.VOICE_OVER || tool == AudioFeatureTool.TONE_GENERATOR || tool == AudioFeatureTool.CHAPTERS || tool == AudioFeatureTool.AB_COMPARE || tool == AudioFeatureTool.SILENCE_TRIMMER) {
                        // These screens carry no transport bar, so a tool that changed the sound
                        // could not be heard without leaving the screen. One Play, the same one the
                        // cutting screens have, and it never plays by itself.
                        if (workingPcm.isNotEmpty() || longRecording != null) {
                            HearResultCard(
                                isPlaying = isPlaying,
                                onPlayPause = { toggleTransportPlayback() }
                            )
                        }
                        if (workingPcm.isNotEmpty() && tool == AudioFeatureTool.MULTI_TRIM) {
                            val multiTrimMinGap = if (initialDurationMs > 0L) 1L else 0L
                            AccessibleTrimSection(
                                currentMs = currentPosMs,
                                durationMs = initialDurationMs,
                                trimStartMs = trimStartMs,
                                trimEndMs = trimEndMs,
                                currentPositionMsProvider = { playerManager.currentPositionMs.value },
                                stepMs = activeStepMs,
                                onPreviewCursor = { triggerPreviewAroundCursorOrSelection() },
                onSeekCursor = { playerManager.seekTo(it) },
                isPlaying = isPlaying,
                onTogglePlayPause = { toggleTransportPlayback() },
                onPlayFromCursor = { playerManager.play(startFromMs = playerManager.currentPositionMs.value) },
                onApplyTrim = {
                    val trimS = trimStartMs
                    val trimE = trimEndMs
                    if (trimE > trimS) {
                        applyTransform("Trimmed to selection", resetTrimFlags = true, postEditStartMs = 0L) { src ->
                            StudioAudioProcessor.cropToSelection(src, trimS, trimE, workingSampleRate)
                        }
                    }
                },
                                onSetTrimStart = { next ->
                                    val clamped = next.coerceIn(0L, (trimEndMs - multiTrimMinGap).coerceAtLeast(0L))
                                    trimStartMs = clamped
                                    trimMarkersDirtySinceLastEdit = true
                                    val playingContinuously = isPlaying && !isAuditioningPreview && !isMarkerStepAuditioning
                                    gapInitialMarkMs = clamped
                                    if (!playingContinuously) {
                                        playFromMovedStartMarker = true
                                        playerManager.seekTo(clamped)
                                    }
                                },
                                onSetTrimEnd = { next ->
                                    trimEndMs = next.coerceIn((trimStartMs + multiTrimMinGap).coerceAtMost(initialDurationMs), initialDurationMs)
                                    trimMarkersDirtySinceLastEdit = true
                                    hasExplicitEndMarker = true
                                },
                                onFineTuneStart = { delta ->
                                    val oldStart = trimStartMs
                                    val clamped = (oldStart + delta).coerceIn(0L, (trimEndMs - multiTrimMinGap).coerceAtLeast(0L))
                                    trimStartMs = clamped
                                    trimMarkersDirtySinceLastEdit = true
                                    val playingContinuously = isPlaying && !isAuditioningPreview && !isMarkerStepAuditioning
                                    if (playingContinuously) {
                                        if (gapInitialMarkMs == null) {
                                            gapInitialMarkMs = minOf(oldStart, clamped)
                                        }
                                    } else {
                                        gapInitialMarkMs = clamped
                                        playFromMovedStartMarker = true
                                        playerManager.seekTo(clamped)
                                    }
                                },
                                onFineTuneEnd = { delta ->
                                    trimEndMs = (trimEndMs + delta).coerceIn((trimStartMs + multiTrimMinGap).coerceAtMost(initialDurationMs), initialDurationMs)
                                    trimMarkersDirtySinceLastEdit = true
                                    hasExplicitEndMarker = true
                                },
                                onMarkerCommittedPreview = { s, e, isStart, step ->
                                    auditionTrimMarkerStep(s, e, isStart, step)
                                },
                                onPreviewTrim = {
                                    val selSpan = (trimEndMs - trimStartMs).coerceAtLeast(0L)
                                    if (selSpan in 1L..400L) {
                                        playerManager.playShortFadedPreview(trimStartMs, selSpan, returnCursorToMs = currentPosMs)
                                    } else {
                                        playerManager.play(startFromMs = trimStartMs, endLimitMs = trimEndMs, loopSegment = false)
                                    }
                                },
                                showTrimExtraControls = showTrimExtraControls
                            )
                        }
                        AudioWorkspaceToolsSection(
                            tool = tool,
                            sessionTitle = workingTitle,
                            listeningFileKey = session.projectId,
                            pcm = workingPcm,
                            rightPcm = workingRightPcm,
                            sampleRate = workingSampleRate,
                            currentPosMs = currentPosMs,
                            durationMs = initialDurationMs,
                            trimStartMs = trimStartMs,
                            trimEndMs = trimEndMs,
                            clipboardPcm = clipboardPcm,
                            cuePoints = cuePoints,
                            chapters = chapters,
                            chapterScanBusy = chapterScanBusy,
                            chapterScanProgress = chapterScanProgress,
                            chapterSummary = chapterSummary,
                            onFindChapters = { thresholdDb, minPauseMs, minChapterMs ->
                                findChapters(thresholdDb, minPauseMs, minChapterMs)
                            },
                            onClearChapters = {
                                chapters = emptyList()
                                chapterSummary = ""
                            },
                            audioProcessor = audioProcessor,
                            playerManager = playerManager,
                            recorderManager = recorderManager,
                            mediaRepository = mediaRepository,
                            defaultExportFormat = defaultExportFormat,
                            onUpdateCuePoints = {
                                cuePoints = it
                                hasChanges = true
                            },
                            onApplyPcmTransform = { ann, fn -> applyTransform(ann, resetTrimFlags = true, transform = fn) },
                            onApplyStereoTransform = { ann, fn -> applyTransform(ann, resetTrimFlags = true, stereoPair = fn, transform = { it }) },
                            mainIsLongRecording = longRecording != null,
                            longRecordingForStats = longRecording,
                            onApplyLongAudioTool = { label, work ->
                                applyLongEffect(label, { label }) { recording, progress -> work(recording, progress) }
                            },
                            onRemoveSilenceAll = { settings -> removeSilence(settings) },
                            onTrimSilenceEnds = { thresholdDb, keepMs -> trimSilenceEdge(thresholdDb, keepMs, com.example.audio.EdgeTrim.BOTH) },
                            onTrimSilenceEdge = { thresholdDb, keepMs, edge -> trimSilenceEdge(thresholdDb, keepMs, edge) },
                            autoThresholdDb = autoSilenceThresholdDb,
                            onAutoThreshold = { setSilenceThresholdFromRecording() },
                            onFindSilences = { settings -> findSilences(settings) },
                            onRemoveSilenceSpan = { span, settings -> removeSilencePause(span, settings) },
                            onClearSilencePauses = { silencePauses = emptyList() },
                            silencePauses = silencePauses,
                            silenceScanning = silenceScanning,
                            silenceScanProgress = silenceScanProgress,
                            onRunStudioVoice = { trimGaps, gapSettings, voice ->
                                applyStudioVoice(trimGaps, gapSettings, voice)
                            },
                            onMixDownTimeline = { project, stereo ->
                                if (longRecording != null) {
                                    applyLongEffect("Timeline mixed down") { _, progress ->
                                        AudioTimelineMixdown.render(
                                            context = context,
                                            project = project,
                                            sampleRate = workingSampleRate,
                                            stereo = stereo,
                                            title = "Timeline mixdown"
                                        ) { progress(it) }
                                    }
                                } else {
                                    scope.launch {
                                        AccessibilityHelper.announceAction(view, context, "Mixing the timeline down. Starting.")
                                        val rendered = withContext(Dispatchers.Default) {
                                            AudioTimelineMixdown.render(
                                                context = context,
                                                project = project,
                                                sampleRate = workingSampleRate,
                                                stereo = stereo,
                                                title = "Timeline mixdown"
                                            )
                                        }
                                        if (rendered == null) {
                                            AccessibilityHelper.announceAction(view, context, "There was nothing to mix down, so the recording is as it was.")
                                        } else {
                                            val frames = rendered.sampleCount
                                            val channels = rendered.channels.coerceIn(1, 2)
                                            if (frames <= 0L || frames > 40_000_000L) {
                                                rendered.delete()
                                                AccessibilityHelper.announceAction(view, context, "That mixdown was too long to open here, so the recording is as it was.")
                                            } else {
                                                val interleaved = ShortArray((frames * channels).toInt())
                                                rendered.read(0L, interleaved, frames.toInt())
                                                rendered.delete()
                                                val left: ShortArray
                                                val right: ShortArray?
                                                if (channels == 2) {
                                                    left = ShortArray(frames.toInt())
                                                    right = ShortArray(frames.toInt())
                                                    var i = 0
                                                    while (i < frames.toInt()) {
                                                        left[i] = interleaved[i * 2]
                                                        right[i] = interleaved[i * 2 + 1]
                                                        i++
                                                    }
                                                } else {
                                                    left = interleaved
                                                    right = null
                                                }
                                                longRecording?.delete()
                                                longRecording = null
                                                longUndoFiles = emptyList()
                                                undoStack.clear()
                                                rightUndoStack.clear()
                                                undoLabels.clear()
                                                redoStack.clear()
                                                redoRightStack.clear()
                                                redoLabels.clear()
                                                fileUndoStack.clear()
                                                workingFilePath = null
                                                workingFileDurationMs = 0L
                                                workingTitle = "Timeline mixdown"
                                                workingBaseFile = "Timeline mixdown"
                                                workingPcm = left
                                                workingRightPcm = right
                                                trimStartMs = 0L
                                                trimEndMs = ((left.size.toDouble() / workingSampleRate.toDouble()) * 1000.0).toLong().coerceAtLeast(0L)
                                                trimMarkersDirtySinceLastEdit = false
                                                hasExplicitEndMarker = false
                                                gapInitialMarkMs = null
                                                playFromMovedStartMarker = false
                                                pendingSeekAfterPcmUpdate = null
                                                viewportSpanMs = null
                                                hasChanges = true
                                                AccessibilityHelper.announceAction(view, context, "Timeline mixed down to one recording")
                                            }
                                        }
                                    }
                                }
                            },
                            onAuditionPreviewBuffer = { buffer, ann ->
                                isAuditioningPreview = true
                                playerManager.loadPcmData(buffer, workingSampleRate)
                                playerManager.play(startFromMs = 0L, endLimitMs = null, loopSegment = false)
                                AccessibilityHelper.announceAction(view, context, ann)
                            },
                            onStreamVoiceOverPreview = { voicePcm, musicPcm, duckLevel, voiceGain, musicVol, autoDuck, loopMusic, offsetMs, sr, fromMs ->
                                isAuditioningPreview = false
                                playerManager.playVoiceoverDuckingPreview(
                                    voiceTrack = voicePcm,
                                    musicPcm = musicPcm,
                                    duckLevel = duckLevel,
                                    voiceGain = voiceGain,
                                    musicBaseVolume = musicVol,
                                    autoDuckEnabled = autoDuck,
                                    loopMusic = loopMusic,
                                    sampleRate = sr,
                                    startOffsetMs = offsetMs,
                                    startFromMs = fromMs
                                )
                                AccessibilityHelper.announceAction(view, context, "Playing voiceover audio preview")
                            },
                            onSeekTo = {
                                playFromMovedStartMarker = false
                                ensureMainBufferLoadedForTransport()
                                playerManager.seekTo(it)
                            },
                            onOpenRecordPermissionRequest = { grantedAction ->
                                if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                    grantedAction()
                                } else {
                                    pendingRecordCallback = grantedAction
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            onUpdatePendingQueueEdit = { pendingQueueEdit = it },
                            onScrubPreview = { pos ->
                                ensureMainBufferLoadedForTransport()
                                playerManager.scrubPreviewAt(pos, 110L)
                            },
                            onToggleCuePlayPause = {
                                ensureMainBufferLoadedForTransport()
                                if (isPlaying) {
                                    playerManager.pause()
                                    AccessibilityHelper.announceAction(
                                        view,
                                        context,
                                        "Paused at ${AccessibilityHelper.formatTimeSpoken(currentPosMs)}. Tap Drop Cue Marker to mark here."
                                    )
                                } else if (workingPcm.isNotEmpty()) {
                                    playFromMovedStartMarker = false
                                    isMarkerStepAuditioning = false
                                    if (!playerManager.hasPcmData()) {
                                        playerManager.loadPcmData(workingPcm, workingSampleRate)
                                    }
                                    val startMs = if (initialDurationMs > 0L && currentPosMs >= initialDurationMs - 20L) {
                                        0L
                                    } else {
                                        currentPosMs.coerceIn(0L, initialDurationMs.coerceAtLeast(1L))
                                    }
                                    playerManager.play(
                                        startFromMs = startMs,
                                        endLimitMs = initialDurationMs.takeIf { it > 0L },
                                        loopSegment = false
                                    )
                                    AccessibilityHelper.announceAction(
                                        view,
                                        context,
                                        "Playing audio from ${AccessibilityHelper.formatTimeSpoken(startMs)}"
                                    )
                                } else {
                                    AccessibilityHelper.announceAction(view, context, "No audio loaded to play")
                                }
                            },
                            onUpdateTrimRange = { s, e ->
                                trimStartMs = s
                                trimEndMs = e
                                trimMarkersDirtySinceLastEdit = true
                                if (e < initialDurationMs) {
                                    hasExplicitEndMarker = true
                                }
                            },
                            onLoadMainAudioPcm = { decoded, sr, title ->
                                val newDur = ((decoded.size.toDouble() / sr.toDouble()) * 1000.0).toLong().coerceAtLeast(0L)
                                longRecording?.delete()
                                longRecording = null
                                longUndoFiles = emptyList()
                                undoStack.clear()
                                rightUndoStack.clear()
                                undoLabels.clear()
                                redoStack.clear()
                                redoRightStack.clear()
                                redoLabels.clear()
                                fileUndoStack.clear()
                                workingFilePath = null
                                workingFileDurationMs = 0L
                                workingTitle = title
                                workingBaseFile = title.substringBeforeLast('.')
                                workingPcm = decoded
                                workingRightPcm = null
                                workingSampleRate = sr
                                trimStartMs = 0L
                                trimEndMs = newDur
                                trimMarkersDirtySinceLastEdit = false
                                hasExplicitEndMarker = false
                                gapInitialMarkMs = null
                                playFromMovedStartMarker = false
                                pendingSeekAfterPcmUpdate = null
                                viewportSpanMs = null
                                hasChanges = true
                            },
                            showTrimExtraControls = showTrimExtraControls
                        )
                    }
                }
            }

            if (onQueueEditAndReturn != null && workingPcm.isNotEmpty() && tool != AudioFeatureTool.RECORD_VOICE) {
                OutlinedButton(
                    onClick = {
                        val snapshot = buildUpdatedSession(forceCropTrimMarkers = false)
                        val capStart = trimStartMs
                        val capEnd = trimEndMs
                        val capEditSettings = editSettings.copy(studioFx = fxSettings, eqPreset = selectedEq)
                        val capProfile = learnedNoiseProfile
                        val queued = pendingQueueEdit ?: when (tool) {
                            AudioFeatureTool.TRIM_CUT -> {
                                if (StudioAudioProcessor.isSubRangeSelection(workingPcm.size, capStart, capEnd, workingSampleRate)) {
                                    QueuedAudioEdit(
                                        toolTitle = tool.title,
                                        summary = "Crop selection (${AccessibilityHelper.formatTimeVisual(capStart)}–${AccessibilityHelper.formatTimeVisual(capEnd)})",
                                        transform = { src, sr -> StudioAudioProcessor.cropToSelection(src, capStart, capEnd, sr) }
                                    )
                                } else {
                                    QueuedAudioEdit(
                                        toolTitle = tool.title,
                                        summary = "Trim pass on $workingTitle",
                                        transform = { src, _ -> src }
                                    )
                                }
                            }
                            AudioFeatureTool.EFFECTS_CLEANING -> {
                                val scopedSub = StudioAudioProcessor.isSubRangeSelection(workingPcm.size, capStart, capEnd, workingSampleRate)
                                val hasDenoise = capEditSettings.noiseReductionEnabled && !capEditSettings.noiseBypass
                                val hasEq = capEditSettings.eqPreset != EqPreset.NORMAL
                                val hasStudioFx = capEditSettings.studioFx != com.example.audio.StudioFxSettings()
                                val hasAnySetting = capEditSettings.echoEnabled || capEditSettings.reverbEnabled ||
                                    capEditSettings.noiseGateEnabled || hasDenoise || hasEq || hasStudioFx ||
                                    kotlin.math.abs(capEditSettings.speedMultiplier - 1.0f) > 0.02f ||
                                    kotlin.math.abs(capEditSettings.masterVolume - 1.0f) > 0.01f ||
                                    capEditSettings.isReversed
                                val scopeTag = if (scopedSub) "selection ${AccessibilityHelper.formatTimeVisual(capStart)}–${AccessibilityHelper.formatTimeVisual(capEnd)}" else "full track"
                                QueuedAudioEdit(
                                    toolTitle = tool.title,
                                    summary = if (hasAnySetting) "Apply configured effects ($scopeTag)" else "Queued effects ($scopeTag)",
                                    transform = { src, sr ->
                                        val applyBlock: (ShortArray) -> ShortArray = { region ->
                                            var cur = audioProcessor.processPcm(region, capEditSettings.copy(trimStartMs = 0L, trimEndMs = 0L), sr, 1)
                                            if (hasDenoise && capProfile != null) {
                                                cur = AdaptiveSpectralDenoiser.processOffline(
                                                    samples = cur,
                                                    sampleRate = sr,
                                                    channels = 1,
                                                    params = capEditSettings.effectiveDenoiseParams(),
                                                    noiseProfile = capProfile
                                                )
                                            }
                                            cur
                                        }
                                        if (StudioAudioProcessor.isSubRangeSelection(src.size, capStart, capEnd, sr)) {
                                            StudioAudioProcessor.applyToSelectionRange(src, capStart, capEnd, sr, fadeMs = 8, applyBlock)
                                        } else {
                                            applyBlock(src)
                                        }
                                    }
                                )
                            }
                            AudioFeatureTool.SILENCE_TRIMMER -> QueuedAudioEdit(
                                toolTitle = tool.title,
                                summary = "Truncate silence pauses",
                                transform = { src, sr -> StudioAudioProcessor.truncateSilence(src, -40f, 450L, 160L, sr) }
                            )
                            AudioFeatureTool.AUDIO_STATS -> QueuedAudioEdit(
                                toolTitle = tool.title,
                                summary = "Normalize loudness to -16 LUFS",
                                transform = { src, sr -> StudioAudioProcessor.normalizeLufs(src, -16f, sr) }
                            )
                            else -> QueuedAudioEdit(
                                toolTitle = tool.title,
                                summary = "Queued ${tool.title} on $workingTitle",
                                transform = { src, _ -> src }
                            )
                        }
                        onQueueEditAndReturn(snapshot, queued)
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_workspace_queue_edit")
                ) { Text("Queue Edit to Pipeline (${session.queuedEdits.size} pending)") }
            }
            if (onApplyAllQueuedAndReturn != null && session.queuedEdits.isNotEmpty()) {
                Button(
                    onClick = { onApplyAllQueuedAndReturn(buildUpdatedSession(forceCropTrimMarkers = true)) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_workspace_apply_all_queued")
                ) { Text("Apply All ${session.queuedEdits.size} Queued Edits", fontWeight = FontWeight.Bold) }
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    if (showExportPickerDialog) {
        AlertDialog(
            onDismissRequest = { showExportPickerDialog = false },
            title = { Text("Select Audio Export") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    audioExports.take(8).forEach { exp ->
                        OutlinedButton(
                            onClick = {
                                showExportPickerDialog = false
                                val uri = exp.contentUri ?: Uri.fromFile(java.io.File(exp.filePath))
                                isProcessing = true
                                scope.launch {
                                    try {
                                        val (stereoPair, decoded) = withContext(Dispatchers.IO) {
                                            val stereo = audioProcessor.decodeUriToStereoPcm(uri, StudioAudioProcessor.SAMPLE_RATE)
                                            val pcmRes = stereo?.first ?: audioProcessor.decodeUriToPcm(uri, StudioAudioProcessor.SAMPLE_RATE)
                                            stereo to pcmRes
                                        }
                                        val dur = ((decoded.size.toDouble() / StudioAudioProcessor.SAMPLE_RATE) * 1000.0).toLong()
                                        if (decoded.isNotEmpty()) {
                                            val decodedRight = stereoPair?.second?.takeIf { it.size == decoded.size }
                                            longRecording?.delete()
                                            longRecording = null
                                            longUndoFiles = emptyList()
                                            undoStack.clear()
                                            rightUndoStack.clear()
                                            undoLabels.clear()
                                            redoStack.clear()
                                            redoRightStack.clear()
                                            redoLabels.clear()
                                            workingFilePath = null
                                            workingFileDurationMs = 0L
                                            fileUndoStack.clear()
                                            workingTitle = exp.title
                                            workingBaseFile = exp.title
                                            workingPcm = decoded
                                            workingRightPcm = decodedRight
                                            workingSampleRate = StudioAudioProcessor.SAMPLE_RATE
                                            trimStartMs = 0L
                                            trimEndMs = dur
                                            trimMarkersDirtySinceLastEdit = false
                                            hasExplicitEndMarker = false
                                            gapInitialMarkMs = null
                                            playFromMovedStartMarker = false
                                            pendingSeekAfterPcmUpdate = null
                                            hasChanges = true
                                        } else {
                                            Toast.makeText(context, "Selected export could not be decoded.", Toast.LENGTH_LONG).show()
                                        }
                                    } catch (t: Throwable) {
                                        if (t is kotlinx.coroutines.CancellationException) throw t
                                        val msg = if (t is OutOfMemoryError) {
                                            "Not enough memory to load this exported audio."
                                        } else {
                                            "Could not load export: ${t.localizedMessage ?: "Decode failed"}"
                                        }
                                        AccessibilityHelper.announceAction(view, context, msg)
                                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                    } finally {
                                        isProcessing = false
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) { Text("${exp.title} (${exp.durationFormatted})") }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showExportPickerDialog = false }) { Text("Close") }
            }
        )
    }

    if (showGuideDialog) {
        SingleFeatureGuideDialog(
            topic = FeatureGuideCatalog.forAudioTool(tool),
            onDismiss = { showGuideDialog = false }
        )
    }

    if (showLeaveDialog) {
        AlertDialog(
            onDismissRequest = { showLeaveDialog = false },
            title = { Text("Unsaved changes", fontWeight = FontWeight.Bold) },
            text = { Text("Your changes are not saved yet. Save them, or leave without saving.") },
            confirmButton = {
                Button(
                    onClick = {
                        showLeaveDialog = false
                        performWorkspaceSave()
                    },
                    modifier = Modifier.testTag("btn_leave_save_first")
                ) { Text("Save", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            showLeaveDialog = false
                            onCancelBack()
                        },
                        modifier = Modifier.testTag("btn_leave_without_saving")
                    ) { Text("Leave without saving") }
                    OutlinedButton(
                        onClick = { showLeaveDialog = false },
                        modifier = Modifier.testTag("btn_leave_stay")
                    ) { Text("Stay") }
                }
            }
        )
    }
}
