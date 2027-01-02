package com.example.ui.studio

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Help
import androidx.compose.material.icons.filled.InvertColors
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.accessibility.AccessibilityHelper
import com.example.accessibility.LongOperationSpeech
import com.example.accessibility.VibrationType
import com.example.audio.AudioEditSettings
import com.example.audio.AudioExportOptions
import com.example.audio.AudioPlayerManager
import com.example.audio.AudioRecorderManager
import com.example.audio.StreamingAudioFile
import com.example.audio.StudioAudioProcessor
import com.example.audio.WavAudioProcessor
import com.example.data.MediaRepository
import com.example.data.StudioPreferences
import com.example.data.StudioProjectStorage
import com.example.data.StudioSettingsState
import com.example.storage.StorageExportManager
import com.example.ui.components.AccessibleAudioPickerDialog
import com.example.ui.components.AccessibleExportDialog
import com.example.ui.components.AccessibleVideoPickerDialog
import com.example.ui.screens.ExportedFilesScreen
import com.example.ui.theme.LocalHighContrast
import com.example.video.CompressorQuality
import com.example.video.FullRenderRequest
import com.example.video.MultiMusicPreviewController
import com.example.video.CaptionStyle
import com.example.video.buildFullRenderRequestFromSession
import com.example.video.canStreamCopySession
import com.example.video.resolveTimelineAudioMix
import com.example.video.VideoAspectRatio
import com.example.video.VideoAudioMixer
import com.example.video.VideoAudioOption
import com.example.video.VideoCutMath
import com.example.video.VideoCutSegment
import com.example.video.VideoEditSettings
import com.example.video.VideoFilter
import com.example.video.VideoFormatOption
import com.example.video.VideoPlayerManager
import com.example.video.VideoProcessor
import com.example.video.VideoRenderEngine
import com.example.video.VideoExportReport
import com.example.video.VideoResolutionPreset
import com.example.video.VideoRotation
import com.example.video.VideoStudioFeatureButton
import com.example.video.VideoToolkitProcessor
import com.example.video.VideoTransitionType
import com.example.video.VideoVfx
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Exports a recording that is kept in a file rather than in memory, in the format the
 * person asked for and with the details they typed.
 *
 * A format that has to have the whole recording in memory at once is used whenever the
 * recording fits. When it does not fit, the file is saved as WAV and the reason is said
 * out loud, so nobody is handed a file in a format they did not ask for without hearing it.
 */
private suspend fun exportFileBackedAudio(
    context: android.content.Context,
    processor: WavAudioProcessor,
    session: AudioProjectSessionState,
    chosenName: String,
    format: String,
    options: AudioExportOptions,
    onProgress: (Float) -> Unit,
    onNotice: (String) -> Unit
): File {
    // An export can run for minutes on a long recording, so it is kept alive with the notification.
    com.example.audio.ProcessingKeepAlive.begin(context, "Exporting your recording")
    return try {
        exportFileBackedAudioInner(context, processor, session, chosenName, format, options, onProgress, onNotice)
    } finally {
        com.example.audio.ProcessingKeepAlive.end(context)
    }
}

private suspend fun exportFileBackedAudioInner(
    context: android.content.Context,
    processor: WavAudioProcessor,
    session: AudioProjectSessionState,
    chosenName: String,
    format: String,
    options: AudioExportOptions,
    onProgress: (Float) -> Unit,
    onNotice: (String) -> Unit
): File {
    val path = session.sourceFilePath ?: throw IllegalStateException("No working audio file to export.")
    val srcFile = File(path)
    if (!srcFile.exists()) throw IllegalStateException("The working audio file is missing.")
    val baseName = chosenName.substringBeforeLast('.').ifBlank { chosenName }
    val wanted = format.trim().uppercase().ifBlank { "WAV" }
    val info = StreamingAudioFile.info(srcFile)
    val frameBytes = info?.frameBytes?.toLong() ?: 2L
    val frames = info?.frames ?: 0L
    val neededBytes = frames * frameBytes * 3L
    val fitsInMemory = frames > 0L && neededBytes <= Runtime.getRuntime().maxMemory() / 2L

    if (wanted == "WAV" || !fitsInMemory) {
        val stagingFile = File(context.cacheDir, "export_stage_${System.currentTimeMillis()}.wav")
        val copied = withContext(Dispatchers.IO) {
            StreamingAudioFile.copyFileWithProgress(srcFile, stagingFile) { pct ->
                onProgress((pct / 100f).coerceIn(0f, 0.95f))
            }
        }
        if (!copied) {
            try { stagingFile.delete() } catch (_: Throwable) {}
            throw IllegalStateException("Could not read working audio file for export.")
        }
        try {
            val saved = withContext(Dispatchers.IO) {
                StorageExportManager.saveAudioFile(
                    context = context,
                    sourceFile = stagingFile,
                    targetFileName = "$baseName.wav",
                    mimeType = "audio/wav",
                    titleTag = options.title.takeIf { it.isNotBlank() } ?: baseName,
                    artistTag = options.artist.takeIf { it.isNotBlank() },
                    albumTag = options.album.takeIf { it.isNotBlank() }
                )
            }
            onProgress(1f)
            if (wanted != "WAV") {
                onNotice("This recording is too long to make $wanted on this phone. Saved as WAV instead.")
            }
            return saved
        } finally {
            try { stagingFile.delete() } catch (_: Throwable) {}
        }
    }

    val stereoPair = if (info?.channels == 2) {
        withContext(Dispatchers.IO) {
            processor.decodeUriToStereoPcm(Uri.fromFile(srcFile), info.sampleRate)
        }
    } else {
        null
    }
    val pcm = stereoPair?.first ?: withContext(Dispatchers.IO) {
        processor.decodeUriToPcm(Uri.fromFile(srcFile), info!!.sampleRate)
    }
    if (pcm.isEmpty()) throw IllegalStateException("Could not read working audio file for export.")
    return processor.exportSingleAudioFile(
        mainPcm = pcm,
        outputFileName = chosenName,
        format = wanted,
        onProgress = onProgress,
        exportOptions = options,
        onNotice = onNotice,
        rightPcm = stereoPair?.second
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioRootCoordinator(
    mediaRepository: MediaRepository,
    isHighContrast: Boolean,
    hapticsEnabled: Boolean,
    defaultExportFormat: String,
    followCursor: Boolean,
    onToggleHighContrast: () -> Unit,
    onOpenAbout: () -> Unit = {},
    onOpenRecordingSettings: () -> Unit = {},
    onOpenSettings: () -> Unit,
    onOpenHelp: () -> Unit,
    onOpenWhatsNew: () -> Unit,
    onOpenBatchProcessing: () -> Unit,
    studioSettings: StudioSettingsState = StudioSettingsState(),
    /** A file handed over by another app, opened as soon as the studio is ready. */
    openFileUri: Uri? = null,
    /** Started from the home-screen shortcut, so the recorder opens straight away. */
    startWithRecorder: Boolean = false
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val useHighContrast = LocalHighContrast.current

    // Existing Backend Managers (Completely Unmodified)
    val audioProcessor = remember { WavAudioProcessor(context) }
    val audioPlayer = remember { AudioPlayerManager(context) }
    val recorderManager = remember { AudioRecorderManager(context) }
    val videoProcessor = remember { VideoProcessor(context) }
    val videoRenderEngine = remember { VideoRenderEngine(context) }
    val videoToolkit = remember { VideoToolkitProcessor(context) }
    val videoAudioMixer = remember { VideoAudioMixer(context) }
    val videoPlayer = remember { VideoPlayerManager(context) }
    val videoMultiMusicPreview = remember { MultiMusicPreviewController(context) }

    DisposableEffect(Unit) {
        onDispose {
            audioPlayer.release()
            videoMultiMusicPreview.stopAll()
            videoPlayer.release()
            if (recorderManager.isRecording.value) recorderManager.stopRecording()
        }
    }

    LaunchedEffect(Unit) {
        mediaRepository.refreshExports()
        delay(2200L)
        AccessibilityHelper.announceForAccessibility(
            view,
            "Your offline audio & video studio — made with care by Venus Patel"
        )
    }

    LaunchedEffect(studioSettings) {
        recorderManager.applySettings(studioSettings)
        audioPlayer.setScrubSpeed(studioSettings.audioScrubSpeed)
        audioPlayer.setPlaybackRate(studioSettings.audioPlaybackRate)
    }

    val exportedMedia by mediaRepository.exportedFiles.collectAsState()
    val sessionProjects = remember {
        mutableStateListOf<StudioProjectSummary>().apply {
            addAll(StudioProjectStorage.loadSavedProjects(context))
        }
    }

    // The projects list holds the projects he saved. Exported files are not projects: they live in
    // Exported Files, and a project delete never touches a file on the phone.
    val allProjects = remember(sessionProjects.toList()) {
        sessionProjects.distinctBy { it.id }.sortedByDescending { it.lastModifiedMillis }
    }

    var destination by remember { mutableStateOf(StudioRootDestination.HOME) }
    var activeProject by remember { mutableStateOf<StudioProjectSummary?>(null) }
    var activeAudioSession by remember { mutableStateOf<AudioProjectSessionState?>(null) }
    var activeVideoSession by remember { mutableStateOf<VideoProjectSessionState?>(null) }
    var activeFeatureWorkspace by remember { mutableStateOf<ActiveFeatureWorkspace?>(null) }
    var pendingAudioToolAfterLoad by remember { mutableStateOf<AudioFeatureTool?>(null) }
    var pendingVideoToolAfterLoad by remember { mutableStateOf<VideoFeatureTool?>(null) }
    var pendingVideoFeatureAfterLoad by remember { mutableStateOf<VideoStudioFeatureButton?>(null) }
    var showAudioToolSourcePrompt by remember { mutableStateOf<AudioFeatureTool?>(null) }
    var showVideoToolSourcePrompt by remember { mutableStateOf<Pair<VideoFeatureTool, VideoStudioFeatureButton?>?>(null) }
    var createBackDestination by remember { mutableStateOf(StudioRootDestination.HOME) }

    // Step 2 Create Flow State
    var createSelectedType by remember { mutableStateOf<ProjectMediaType?>(ProjectMediaType.AUDIO) }
    var createNameDraft by remember { mutableStateOf("") }
    var isCreateLoading by remember { mutableStateOf(false) }
    var createLoadingMsg by remember { mutableStateOf("") }
    // Null means the decoder cannot say how far along it is, and the bar stays indeterminate
    // instead of pretending.
    var createLoadingProgress by remember { mutableStateOf<Float?>(null) }
    var showCreateAudioPickerDialog by remember { mutableStateOf(false) }
    var showCreateVideoPickerDialog by remember { mutableStateOf(false) }

    // Hub Export Modal State
    var showHubExportDialog by remember { mutableStateOf(false) }
    var showBinDialog by remember { mutableStateOf(false) }
    var isHubExporting by remember { mutableStateOf(false) }
    var hubExportProgress by remember { mutableFloatStateOf(0f) }
    var hubExportedFile by remember { mutableStateOf<File?>(null) }
    var hubLoudnessTarget by remember { mutableStateOf<Float?>(null) }
    var hubLoudnessStatus by remember { mutableStateOf("") }

    val audioIsPlaying by audioPlayer.isPlaying.collectAsState()
    val audioDurationMs by audioPlayer.durationMs.collectAsState()
    val videoIsPlaying by videoPlayer.isPlaying.collectAsState()
    val videoDurationMs by videoPlayer.durationMs.collectAsState()
    var hubBaseSpeechBins by remember(activeVideoSession?.sourceUri) { mutableStateOf(BooleanArray(0)) }

    LaunchedEffect(
        activeVideoSession?.sourceUri,
        activeVideoSession?.musicTracks,
        activeVideoSession?.timelineTracks,
        activeVideoSession?.smartDucking
    ) {
        val vs = activeVideoSession
        val uri = vs?.sourceUri
        val mix = vs?.let { resolveTimelineAudioMix(it) }
        if (uri == null || mix == null || mix.effectiveMusicTracks.isEmpty() || !vs.smartDucking) {
            hubBaseSpeechBins = BooleanArray(0)
            return@LaunchedEffect
        }
        try {
            hubBaseSpeechBins = videoAudioMixer.scanSpeechActivityBinsStreaming(uri)
        } catch (_: Throwable) {
            hubBaseSpeechBins = BooleanArray(0)
        }
    }

    LaunchedEffect(activeVideoSession?.timelineTracks, activeVideoSession?.audioOption) {
        val vs = activeVideoSession
        if (vs != null) {
            videoPlayer.setMute(resolveTimelineAudioMix(vs).isOriginalAudioMuted)
        }
    }

    LaunchedEffect(
        destination,
        videoIsPlaying,
        activeVideoSession,
        hubBaseSpeechBins
    ) {
        val vs = activeVideoSession
        if (destination == StudioRootDestination.PROJECT_HUB && vs != null) {
            val mix = resolveTimelineAudioMix(vs)
            videoPlayer.setMute(mix.isOriginalAudioMuted)
            fun syncNow() {
                val posMs = videoPlayer.currentPositionMs.value
                videoMultiMusicPreview.syncTimelinePlayback(
                    isVideoPlaying = videoIsPlaying,
                    videoPositionMs = posMs,
                    musicTracks = mix.effectiveMusicTracks,
                    smartDucking = vs.smartDucking,
                    duckDepth = vs.autoDuckDepth,
                    narrations = mix.effectiveNarrations,
                    audioOption = mix.effectiveAudioOption,
                    baseAudioActiveAtPlayhead = MultiMusicPreviewController.isBinActive(hubBaseSpeechBins, posMs),
                    videoDurationMs = vs.durationMs.coerceAtLeast(videoDurationMs)
                )
            }
            syncNow()
            while (isActive && videoIsPlaying && mix.effectiveMusicTracks.isNotEmpty()) {
                delay(200L)
                syncNow()
            }
        }
    }

    fun upsertSessionProject(summary: StudioProjectSummary) {
        val idx = sessionProjects.indexOfFirst { it.id == summary.id }
        if (idx >= 0) sessionProjects[idx] = summary else sessionProjects.add(0, summary)
        activeProject = summary
    }

    fun renameProjectItem(project: StudioProjectSummary, rawTitle: String) {
        val newTitle = rawTitle.trim().takeIf { it.isNotEmpty() } ?: return
        val updated = StudioProjectStorage.renameProject(context, project.id, newTitle).find { it.id == project.id }
        val idx = sessionProjects.indexOfFirst { it.id == project.id }
        if (idx >= 0) {
            sessionProjects[idx] = updated ?: sessionProjects[idx].copy(
                title = newTitle,
                lastModifiedMillis = System.currentTimeMillis()
            )
        }
        if (activeProject?.id == project.id) {
            activeProject = activeProject?.copy(title = newTitle)
        }
        if (activeAudioSession?.projectId == project.id) {
            activeAudioSession = activeAudioSession?.copy(title = newTitle)
        }
        if (activeVideoSession?.projectId == project.id) {
            activeVideoSession = activeVideoSession?.copy(title = newTitle)
        }
        val exportedItem = mediaRepository.exportedFiles.value.find { it.id == project.id }
        if (exportedItem != null) {
            scope.launch {
                withContext(Dispatchers.IO) {
                    val oldFile = File(exportedItem.filePath)
                    if (oldFile.exists()) {
                        val ext = oldFile.extension.ifBlank { if (exportedItem.isVideo) "mp4" else "wav" }
                        val safeBase = newTitle.replace(Regex("[^a-zA-Z0-9._ -]"), "_").trim().ifBlank { "Renamed_Project" }
                        val cleanBase = if (safeBase.endsWith(".$ext", ignoreCase = true)) {
                            safeBase.dropLast(ext.length + 1)
                        } else {
                            safeBase
                        }
                        val targetFile = File(oldFile.parentFile, "$cleanBase.$ext")
                        if (targetFile.absolutePath != oldFile.absolutePath && !targetFile.exists()) {
                            oldFile.renameTo(targetFile)
                        }
                    }
                }
                mediaRepository.refreshExports()
            }
        }
        if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.CLICK)
        AccessibilityHelper.announceAction(view, context, "Renamed project to $newTitle")
        Toast.makeText(context, "Renamed to $newTitle", Toast.LENGTH_SHORT).show()
    }

    fun changeProjectItemType(project: StudioProjectSummary, newType: ProjectMediaType) {
        if (project.mediaType == newType) return
        val updated = StudioProjectStorage.updateProjectType(context, project.id, newType).find { it.id == project.id }
        val idx = sessionProjects.indexOfFirst { it.id == project.id }
        if (idx >= 0) {
            sessionProjects[idx] = updated ?: sessionProjects[idx].copy(
                mediaType = newType,
                lastModifiedMillis = System.currentTimeMillis()
            )
        } else {
            sessionProjects.add(0, project.copy(mediaType = newType, lastModifiedMillis = System.currentTimeMillis()))
        }
        if (activeProject?.id == project.id) {
            activeProject = activeProject?.copy(mediaType = newType)
        }
        if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.CLICK)
        AccessibilityHelper.announceAction(view, context, "Project type set to ${newType.label}")
        Toast.makeText(context, "Project type changed to ${newType.label}", Toast.LENGTH_SHORT).show()
    }

    fun deleteProjectItem(project: StudioProjectSummary) {
        sessionProjects.removeAll { it.id == project.id }
        StudioProjectStorage.deleteProject(context, project.id)
        if (activeProject?.id == project.id) {
            audioPlayer.stop()
            videoMultiMusicPreview.stopAll()
            videoPlayer.pause()
            activeProject = null
            activeAudioSession = null
            activeVideoSession = null
        }
        if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.CLICK)
        AccessibilityHelper.announceAction(view, context, "Removed ${project.title}. It is in the Bin if you want it back.")
        Toast.makeText(context, "Removed ${project.title}", Toast.LENGTH_SHORT).show()
    }

    fun deleteProjectsItems(projects: List<StudioProjectSummary>) {
        if (projects.isEmpty()) return
        val ids = projects.map { it.id }.toSet()
        sessionProjects.removeAll { it.id in ids }
        projects.forEach { StudioProjectStorage.deleteProject(context, it.id) }
        val activeId = activeProject?.id
        if (activeId != null && activeId in ids) {
            audioPlayer.stop()
            videoMultiMusicPreview.stopAll()
            videoPlayer.pause()
            activeProject = null
            activeAudioSession = null
            activeVideoSession = null
        }
        scope.launch {
            val exported = mediaRepository.exportedFiles.value.filter { it.id in ids }
            exported.forEach { item -> mediaRepository.deleteExport(item) }
        }
        if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.CLICK)
        val message = if (projects.size == 1) "Removed 1 project" else "Removed ${projects.size} projects"
        AccessibilityHelper.announceAction(view, context, message)
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    fun shareProjectItem(project: StudioProjectSummary) {
        try {
            val exportedItem = mediaRepository.exportedFiles.value.find {
                it.id == project.id || (!project.filePath.isNullOrBlank() && it.filePath == project.filePath)
            }
            if (exportedItem != null) {
                mediaRepository.shareExport(exportedItem)
                return
            }
            val localFile = project.filePath
                ?.takeIf { it.isNotBlank() }
                ?.let(::File)
                ?.takeIf { it.exists() && it.length() > 0L }
            if (localFile != null) {
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", localFile)
                val share = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                    type = if (project.mediaType == ProjectMediaType.VIDEO) "video/*" else "audio/*"
                    putExtra(android.content.Intent.EXTRA_STREAM, uri)
                    addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(
                    android.content.Intent.createChooser(share, "Share ${project.title}").apply {
                        addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
                return
            }
            val uri = project.sourceUri
            if (uri != null && uri.scheme != "file") {
                val share = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                    type = if (project.mediaType == ProjectMediaType.VIDEO) "video/*" else "audio/*"
                    putExtra(android.content.Intent.EXTRA_STREAM, uri)
                    addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(
                    android.content.Intent.createChooser(share, "Share ${project.title}").apply {
                        addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
                return
            }
            val textShare = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(
                    android.content.Intent.EXTRA_TEXT,
                    "${project.title} (${project.mediaType.label} Project, ${project.statusBadge}) — Accessible Studio"
                )
            }
            context.startActivity(
                android.content.Intent.createChooser(textShare, "Share ${project.title}").apply {
                    addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        } catch (t: Throwable) {
            Toast.makeText(context, "Could not share project: ${t.localizedMessage ?: "Unsupported file"}", Toast.LENGTH_LONG).show()
        }
    }

    fun openAudioProjectIntoHub(
        project: StudioProjectSummary,
        preloadedPcm: ShortArray? = null,
        targetAudioTool: AudioFeatureTool? = null,
        preloadedRightPcm: ShortArray? = null
    ) {
        scope.launch {
            try {
                audioPlayer.stop()
                videoMultiMusicPreview.stopAll()
                videoPlayer.pause()
                val baseName = StudioPreferences.extractBaseFileName(project.title).takeIf { it.isNotBlank() }
                val existingLongFile = if (preloadedPcm == null) {
                    val candidateFile = project.filePath?.let { File(it) }?.takeIf { it.exists() }
                    val info = candidateFile?.let { StreamingAudioFile.info(it) }
                    if (candidateFile != null && info != null && info.channels in 1..2 && StreamingAudioFile.isLongDuration(info.durationMs)) {
                        candidateFile to info
                    } else {
                        val uri = project.sourceUri ?: candidateFile?.let { Uri.fromFile(it) }
                        if (uri != null) {
                            withContext(Dispatchers.IO) {
                                StreamingAudioFile.copyUriToWorkingWavIfLong(
                                    context = context,
                                    uri = uri,
                                    workDir = File(context.filesDir, "working_audio"),
                                    baseNameHint = baseName ?: project.title
                                )
                            }
                        } else null
                    }
                } else null

                if (existingLongFile != null) {
                    val (workFile, wavInfo) = existingLongFile
                    audioPlayer.loadUri(Uri.fromFile(workFile))
                    activeAudioSession = AudioProjectSessionState(
                        projectId = project.id,
                        title = project.title,
                        baseFileName = baseName,
                        pcm = ShortArray(0),
                        sampleRate = wavInfo.sampleRate,
                        trimStartMs = 0L,
                        trimEndMs = wavInfo.durationMs,
                        hasUnsavedChanges = false,
                        sourceFilePath = workFile.absolutePath,
                        durationMsOverride = wavInfo.durationMs
                    )
                    activeVideoSession = null
                    upsertSessionProject(project.copy(filePath = workFile.absolutePath, durationMillis = wavInfo.durationMs))
                } else {
                    val stereoDecoded = if (preloadedPcm == null) {
                        val uri = project.sourceUri ?: project.filePath?.let { Uri.fromFile(File(it)) }
                        if (uri != null) audioProcessor.decodeUriToStereoPcm(uri) else null
                    } else null
                    val pcm = preloadedPcm ?: stereoDecoded?.first ?: run {
                        val uri = project.sourceUri ?: project.filePath?.let { Uri.fromFile(File(it)) }
                        if (uri != null) audioProcessor.decodeUriToPcm(uri) else ShortArray(0)
                    }
                    val rightPcm = if (preloadedPcm != null) {
                        preloadedRightPcm?.takeIf { it.size == pcm.size }
                    } else {
                        stereoDecoded?.second?.takeIf { it.size == pcm.size }
                    }
                    val sr = StudioAudioProcessor.SAMPLE_RATE
                    val durMs = ((pcm.size.toDouble() / sr) * 1000.0).toLong()
                    audioPlayer.loadPcmData(pcm, sr, rightPcm)
                    activeAudioSession = AudioProjectSessionState(
                        projectId = project.id,
                        title = project.title,
                        baseFileName = baseName,
                        pcm = pcm,
                        sampleRate = sr,
                        trimStartMs = 0L,
                        trimEndMs = durMs,
                        hasUnsavedChanges = false,
                        rightPcm = rightPcm
                    )
                    activeVideoSession = null
                    upsertSessionProject(project.copy(durationMillis = durMs))
                }
                if (targetAudioTool != null) {
                    activeFeatureWorkspace = ActiveFeatureWorkspace.AudioTool(targetAudioTool)
                    destination = StudioRootDestination.FEATURE_WORKSPACE
                } else {
                    destination = StudioRootDestination.PROJECT_HUB
                }
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                Toast.makeText(
                    context,
                    "Could not open audio project: ${t.localizedMessage ?: "Unsupported or unreadable file"}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    // A file handed over by another app opens straight into the audio editor.
    LaunchedEffect(openFileUri) {
        val uri = openFileUri ?: return@LaunchedEffect
        try {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: Throwable) {
        }
        val rawName = uri.lastPathSegment?.substringAfterLast('/').orEmpty()
        val title = StudioPreferences.extractBaseFileName(rawName).ifBlank { "Opened file" }
        val summary = StudioProjectSummary(
            id = "audio_open_${UUID.randomUUID()}",
            title = title,
            mediaType = ProjectMediaType.AUDIO,
            sourceUri = uri,
            filePath = null,
            durationMillis = 0L,
            fileSizeBytes = 0L,
            lastModifiedMillis = System.currentTimeMillis(),
            statusBadge = "Active"
        )
        AccessibilityHelper.announceAction(view, context, "Opening $title, handed over by another app.")
        openAudioProjectIntoHub(summary)
    }

    // The home-screen shortcut opens the recorder on a fresh take, with nothing to hunt for.
    LaunchedEffect(startWithRecorder) {
        if (!startWithRecorder) return@LaunchedEffect
        audioPlayer.stop()
        val tool = AudioFeatureTool.RECORD_VOICE
        val hasActiveAudio = activeAudioSession != null && activeProject?.mediaType == ProjectMediaType.AUDIO
        if (!hasActiveAudio) {
            val newId = "audio_direct_${UUID.randomUUID()}"
            val newTitle = "Voice Recording"
            val summary = StudioProjectSummary(
                id = newId,
                title = newTitle,
                mediaType = ProjectMediaType.AUDIO,
                sourceUri = null,
                filePath = null,
                durationMillis = 0L,
                fileSizeBytes = 0L,
                lastModifiedMillis = System.currentTimeMillis(),
                statusBadge = "Active"
            )
            activeAudioSession = AudioProjectSessionState(
                projectId = newId,
                title = newTitle,
                baseFileName = null,
                pcm = ShortArray(0),
                sampleRate = StudioAudioProcessor.SAMPLE_RATE,
                trimStartMs = 0L,
                trimEndMs = 0L,
                hasUnsavedChanges = false
            )
            activeVideoSession = null
            upsertSessionProject(summary)
        }
        activeFeatureWorkspace = ActiveFeatureWorkspace.AudioTool(tool)
        destination = StudioRootDestination.FEATURE_WORKSPACE
        AccessibilityHelper.announceAction(view, context, "Voice Recorder open. Tap Start Recording when you are ready.")
    }

    fun openVideoProjectIntoHub(
        project: StudioProjectSummary,
        targetVideoTool: VideoFeatureTool? = null,
        targetVideoFeature: VideoStudioFeatureButton? = null
    ) {
        scope.launch {
            try {
                audioPlayer.stop()
                videoMultiMusicPreview.stopAll()
                val localFile = project.filePath
                    ?.takeIf { it.isNotBlank() }
                    ?.let(::File)
                    ?.takeIf { it.exists() && it.length() > 0L }
                val uri = localFile?.let { Uri.fromFile(it) }
                    ?: project.sourceUri
                    ?: project.filePath?.let { Uri.fromFile(File(it)) }
                val baseName = StudioPreferences.extractBaseFileName(project.title).takeIf { it.isNotBlank() }
                val meta = if (uri != null) videoToolkit.inspectDetailedMetadata(uri) else com.example.video.VideoMetadataDetails()
                val resolvedDur = meta.durationMs.takeIf { it > 0L } ?: project.durationMillis
                if (uri != null) {
                    videoPlayer.loadUri(uri) {}
                }
                val baseSession = VideoProjectSessionState(
                    projectId = project.id,
                    title = project.title,
                    baseFileName = baseName,
                    sourceUri = uri,
                    durationMs = resolvedDur,
                    metadata = meta,
                    trimStartMs = 0L,
                    trimEndMs = resolvedDur.coerceAtLeast(1000L)
                )
                activeVideoSession = StudioProjectStorage.applyVideoProjectDraftIfPresent(context, baseSession)
                activeAudioSession = null
                upsertSessionProject(project.copy(durationMillis = resolvedDur))
                if (targetVideoFeature != null) {
                    activeFeatureWorkspace = ActiveFeatureWorkspace.VideoTool(targetVideoFeature.toParentTool(), targetVideoFeature)
                    destination = StudioRootDestination.FEATURE_WORKSPACE
                } else if (targetVideoTool != null) {
                    activeFeatureWorkspace = ActiveFeatureWorkspace.VideoTool(targetVideoTool)
                    destination = StudioRootDestination.FEATURE_WORKSPACE
                } else {
                    destination = StudioRootDestination.PROJECT_HUB
                }
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                Toast.makeText(
                    context,
                    "Could not open video project: ${t.localizedMessage ?: "Unsupported or unreadable file"}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    fun saveCurrentAudioProject() {
        val proj = activeProject ?: return
        val aSession = activeAudioSession
        val stampNow = System.currentTimeMillis()
        if (aSession != null) {
            activeAudioSession = aSession.copy(hasUnsavedChanges = false)
        }
        val optimistic = proj.copy(
            lastModifiedMillis = stampNow,
            statusBadge = "Saved"
        )
        upsertSessionProject(optimistic)
        scope.launch {
            val savedSummary = withContext(Dispatchers.IO) {
                if (aSession != null && aSession.isFileBacked) {
                    val srcFile = File(aSession.sourceFilePath!!)
                    optimistic.copy(
                        filePath = srcFile.absolutePath,
                        sourceUri = Uri.fromFile(srcFile),
                        durationMillis = aSession.effectiveDurationMs,
                        fileSizeBytes = srcFile.length()
                    )
                } else {
                    StudioProjectStorage.saveAudioProject(
                        context = context,
                        project = optimistic,
                        pcm = aSession?.pcm ?: ShortArray(0),
                        sampleRate = aSession?.sampleRate ?: StudioAudioProcessor.SAMPLE_RATE,
                        writeWav = { file, samples, sr, ch ->
                            audioProcessor.writeWavFile(file, samples, sr, ch)
                        },
                        rightPcm = aSession?.rightPcm,
                        writeWavStereo = { file, left, right, sr ->
                            audioProcessor.writeWavStereoFile(file, left, right, sr)
                        }
                    )
                }
            }
            upsertSessionProject(savedSummary)
        }
        if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.SUCCESS)
        AccessibilityHelper.announceForAccessibility(context, "Project saved")
        Toast.makeText(context, "Project saved", Toast.LENGTH_SHORT).show()
    }

    fun saveCurrentVideoProject() {
        val proj = activeProject ?: return
        val vSession = activeVideoSession
        val stampNow = System.currentTimeMillis()
        if (vSession != null) {
            activeVideoSession = vSession.copy(hasUnsavedChanges = false)
        }
        val optimistic = proj.copy(
            sourceUri = vSession?.sourceUri ?: proj.sourceUri,
            durationMillis = (vSession?.durationMs ?: 0L).takeIf { it > 0L } ?: proj.durationMillis,
            lastModifiedMillis = stampNow,
            statusBadge = "Saved"
        )
        upsertSessionProject(optimistic)
        scope.launch {
            val savedSummary = withContext(Dispatchers.IO) {
                if (vSession != null) {
                    StudioProjectStorage.saveVideoProjectDraft(context, vSession.copy(hasUnsavedChanges = false))
                }
                StudioProjectStorage.saveVideoProject(
                    context = context,
                    project = optimistic,
                    sourceUri = vSession?.sourceUri,
                    durationMs = vSession?.durationMs ?: optimistic.durationMillis
                )
            }
            upsertSessionProject(savedSummary)
        }
        if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.SUCCESS)
        AccessibilityHelper.announceForAccessibility(context, "Project saved")
        Toast.makeText(context, "Project saved", Toast.LENGTH_SHORT).show()
    }

    fun applyAllQueuedVideoEdits(
        sessionOverride: VideoProjectSessionState? = activeVideoSession,
        returnToHub: Boolean = false
    ) {
        val vSession = sessionOverride ?: activeVideoSession ?: return
        val report = if (vSession.queuedEdits.isNotEmpty()) {
            vSession.applyAllQueuedVideoEditsWithReport()
        } else {
            QueuedVideoApplyResult(
                session = vSession.copy(
                    queuedEdits = emptyList(),
                    appliedEditsReadyToExport = true,
                    hasUnsavedChanges = true
                ),
                appliedCount = 0,
                skippedLockedTracks = emptyList()
            )
        }
        val applied = report.session
        activeVideoSession = applied
        videoPlayer.setPlaybackSpeed(applied.selectedSpeed)
        videoPlayer.setMute(resolveTimelineAudioMix(applied).isOriginalAudioMuted)
        StudioProjectStorage.saveVideoProjectDraft(context, applied)
        activeProject?.let { cur ->
            upsertSessionProject(
                cur.copy(
                    title = applied.title,
                    sourceUri = applied.sourceUri,
                    durationMillis = applied.durationMs,
                    lastModifiedMillis = System.currentTimeMillis(),
                    statusBadge = "Edited"
                )
            )
        }
        if (returnToHub) destination = StudioRootDestination.PROJECT_HUB
        if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.SUCCESS)
        val skippedNote = if (report.skippedLockedTracks.isNotEmpty()) {
            " Skipped locked track(s): ${report.skippedLockedTracks.joinToString { it.label }}."
        } else {
            ""
        }
        val msg = if (report.appliedCount > 0) {
            "Applied ${report.appliedCount} queued edit${if (report.appliedCount == 1) "" else "s"} — ready to choose export quality.$skippedNote"
        } else {
            "Edits applied — ready to choose export quality.$skippedNote"
        }
        AccessibilityHelper.announceForAccessibility(context, msg)
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    fun applyAllQueuedAudioEdits(
        sessionOverride: AudioProjectSessionState? = activeAudioSession,
        returnToHub: Boolean = false
    ) {
        val aSession = sessionOverride ?: activeAudioSession ?: return
        val queue = aSession.queuedEdits
        if (queue.isEmpty()) {
            if (returnToHub) destination = StudioRootDestination.PROJECT_HUB
            return
        }
        if (aSession.pcm.isEmpty()) {
            Toast.makeText(context, "Load or record audio before applying queued edits.", Toast.LENGTH_SHORT).show()
            return
        }
        scope.launch(Dispatchers.Main) {
            try {
                audioPlayer.stop()
                val sr = aSession.sampleRate.coerceAtLeast(8000)
                val renderedPcm = withContext(Dispatchers.Default) {
                    var current = aSession.pcm
                    for (edit in queue) {
                        current = edit.transform(current, sr)
                    }
                    current
                }
                val newDur = ((renderedPcm.size.toDouble() / sr) * 1000.0).toLong()
                val updatedSession = aSession.copy(
                    pcm = renderedPcm,
                    trimStartMs = 0L,
                    trimEndMs = newDur,
                    queuedEdits = emptyList(),
                    hasUnsavedChanges = true
                )
                activeAudioSession = updatedSession
                try {
                    audioPlayer.loadPcmData(renderedPcm, sr)
                } catch (_: Throwable) {}
                activeProject?.let { cur ->
                    upsertSessionProject(
                        cur.copy(
                            title = updatedSession.title,
                            durationMillis = newDur,
                            lastModifiedMillis = System.currentTimeMillis(),
                            statusBadge = "Edited"
                        )
                    )
                }
                if (returnToHub) destination = StudioRootDestination.PROJECT_HUB
                if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.SUCCESS)
                val msg = "Applied all ${queue.size} queued edit${if (queue.size == 1) "" else "s"} to final audio"
                AccessibilityHelper.announceForAccessibility(context, msg)
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                val msg = if (t is OutOfMemoryError) {
                    "Not enough memory to render queued edits. Try removing heavy steps or using a shorter clip."
                } else {
                    "Could not render queued edits: ${t.localizedMessage ?: "Audio processing error"}"
                }
                AccessibilityHelper.announceForAccessibility(context, msg)
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
        }
    }

    fun startBlankAudioProject(targetAudioTool: AudioFeatureTool? = null) {
        val blank = ShortArray(5 * StudioAudioProcessor.SAMPLE_RATE)
        val title = createNameDraft.trim().ifBlank { "Blank Audio Project" }
        val summary = StudioProjectSummary(
            id = "audio_blank_${UUID.randomUUID()}",
            title = title,
            mediaType = ProjectMediaType.AUDIO,
            sourceUri = null,
            filePath = null,
            durationMillis = 5000L,
            fileSizeBytes = blank.size * 2L,
            lastModifiedMillis = System.currentTimeMillis(),
            statusBadge = "Blank"
        )
        createNameDraft = ""
        openAudioProjectIntoHub(summary, preloadedPcm = blank, targetAudioTool = targetAudioTool)
    }

    fun startDemoVideoProject(
        targetVideoTool: VideoFeatureTool? = null,
        targetVideoFeature: VideoStudioFeatureButton? = null
    ) {
        scope.launch {
            try {
                isCreateLoading = true
                createLoadingMsg = "Generating demo video clip..."
                val demoFile = videoProcessor.generateDemoVideoClip(settings = VideoEditSettings(), durationSec = 6) {}
                isCreateLoading = false
                createLoadingMsg = ""
                val title = createNameDraft.trim().ifBlank { "Demo Video Project" }
                val summary = StudioProjectSummary(
                    id = "video_demo_${UUID.randomUUID()}",
                    title = title,
                    mediaType = ProjectMediaType.VIDEO,
                    sourceUri = Uri.fromFile(demoFile),
                    filePath = demoFile.absolutePath,
                    durationMillis = 6000L,
                    fileSizeBytes = demoFile.length(),
                    lastModifiedMillis = System.currentTimeMillis(),
                    statusBadge = "Demo"
                )
                createNameDraft = ""
                openVideoProjectIntoHub(
                    project = summary,
                    targetVideoTool = targetVideoTool,
                    targetVideoFeature = targetVideoFeature
                )
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                isCreateLoading = false
                createLoadingMsg = ""
                Toast.makeText(
                    context,
                    "Could not create demo video: ${t.localizedMessage ?: "Encoder unavailable"}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    fun handleSelectedCreateAudioUri(uri: Uri, explicitTitle: String? = null) {
        try {
            context.contentResolver.takePersistableUriPermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: Throwable) {}
        val nextTool = pendingAudioToolAfterLoad
        pendingAudioToolAfterLoad = null
        scope.launch {
            try {
                isCreateLoading = true
                val displayName = explicitTitle?.takeIf { it.isNotBlank() }
                    ?: audioProcessor.queryAudioDisplayName(uri)
                    ?: "Imported Audio"
                createLoadingMsg = "Checking $displayName..."
                createLoadingProgress = null
                val longWav = withContext(Dispatchers.IO) {
                    StreamingAudioFile.copyUriToWorkingWavIfLong(
                        context = context,
                        uri = uri,
                        workDir = File(context.filesDir, "working_audio"),
                        baseNameHint = displayName.substringBeforeLast('.')
                    )
                }
                if (longWav != null) {
                    val (workFile, wavInfo) = longWav
                    isCreateLoading = false
                    createLoadingMsg = ""
                    createLoadingProgress = null
                    val chosenTitle = createNameDraft.trim().ifBlank { displayName }
                    val summary = StudioProjectSummary(
                        id = "audio_${UUID.randomUUID()}",
                        title = chosenTitle,
                        mediaType = ProjectMediaType.AUDIO,
                        sourceUri = Uri.fromFile(workFile),
                        filePath = workFile.absolutePath,
                        durationMillis = wavInfo.durationMs,
                        fileSizeBytes = workFile.length(),
                        lastModifiedMillis = System.currentTimeMillis(),
                        statusBadge = "Active"
                    )
                    createNameDraft = ""
                    LongOperationSpeech.finished(
                        view,
                        context,
                        "Opening",
                        "Opened " + chosenTitle + ", " + AccessibilityHelper.formatTimeSpoken(wavInfo.durationMs) + "."
                    )
                    openAudioProjectIntoHub(summary, preloadedPcm = null, targetAudioTool = nextTool)
                    return@launch
                }
                createLoadingMsg = "Decoding $displayName..."
                createLoadingProgress = null
                LongOperationSpeech.started(view, context, "Decoding " + displayName)
                var lastDecodeStep = 0
                val stereoDecoded = audioProcessor.decodeUriToStereoPcm(uri)
                val pcm = stereoDecoded?.first ?: audioProcessor.decodeUriToPcm(uri) { fraction ->
                    val safeFraction = fraction.coerceIn(0f, 1f)
                    val pct = (safeFraction * 100f).toInt()
                    createLoadingProgress = safeFraction
                    createLoadingMsg = "Decoding $displayName, $pct percent"
                    lastDecodeStep = LongOperationSpeech.progress(
                        view, context, "Decoding " + displayName, safeFraction, lastDecodeStep
                    )
                }
                val rightPcm = stereoDecoded?.second?.takeIf { it.size == pcm.size }
                isCreateLoading = false
                createLoadingMsg = ""
                createLoadingProgress = null
                if (pcm.isNotEmpty()) {
                    val chosenTitle = createNameDraft.trim().ifBlank { displayName }
                    val durMs = ((pcm.size.toDouble() / StudioAudioProcessor.SAMPLE_RATE) * 1000.0).toLong()
                    val summary = StudioProjectSummary(
                        id = "audio_${UUID.randomUUID()}",
                        title = chosenTitle,
                        mediaType = ProjectMediaType.AUDIO,
                        sourceUri = uri,
                        filePath = null,
                        durationMillis = durMs,
                        fileSizeBytes = pcm.size * 2L * if (rightPcm != null) 2L else 1L,
                        lastModifiedMillis = System.currentTimeMillis(),
                        statusBadge = "Active"
                    )
                    createNameDraft = ""
                    LongOperationSpeech.finished(
                        view,
                        context,
                        "Decoding",
                        if (rightPcm != null) {
                            "Opened " + chosenTitle + " in stereo, " + AccessibilityHelper.formatTimeSpoken(durMs) + "."
                        } else {
                            "Opened " + chosenTitle + ", " + AccessibilityHelper.formatTimeSpoken(durMs) + "."
                        }
                    )
                    openAudioProjectIntoHub(summary, preloadedPcm = pcm, targetAudioTool = nextTool, preloadedRightPcm = rightPcm)
                } else {
                    Toast.makeText(context, "Could not decode selected audio file.", Toast.LENGTH_LONG).show()
                }
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                isCreateLoading = false
                createLoadingMsg = ""
                createLoadingProgress = null
                Toast.makeText(
                    context,
                    "Could not import audio: ${t.localizedMessage ?: "Out of memory or unsupported format"}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    // Audio & Video pickers are presented cleanly via AccessibleAudioPickerDialog & AccessibleVideoPickerDialog (no Navigate up button, zero permissions)

    // Top-Level Back Navigation
    if (destination != StudioRootDestination.HOME && destination != StudioRootDestination.FEATURE_WORKSPACE) {
        BackHandler {
            audioPlayer.stop()
            videoMultiMusicPreview.stopAll()
            videoPlayer.pause()
            destination = StudioRootDestination.HOME
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            if (destination == StudioRootDestination.HOME || destination == StudioRootDestination.EXPORTS) {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (destination == StudioRootDestination.EXPORTS) {
                                IconButton(
                                    onClick = {
                                        AccessibilityHelper.announceAction(view, context, "Returning to Home")
                                        destination = StudioRootDestination.HOME
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("btn_exports_back_home")
                                        .semantics {
                                            role = Role.Button
                                            contentDescription = "Back to Home"
                                        }
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                                }
                                Spacer(Modifier.width(4.dp))
                            }
                            Column {
                                Text(
                                    text = if (destination == StudioRootDestination.EXPORTS) "Exported Files" else "Accessible Studio",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Black
                                )
                                Text(
                                    text = "Your offline audio & video studio — made with care by Venus Patel",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .testTag("studio_header_subtitle")
                                        .semantics {
                                            contentDescription = "Your offline audio & video studio — made with care by Venus Patel"
                                        }
                                )
                            }
                        }
                    },
                    actions = {},
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = if (useHighContrast) Color.Black else MaterialTheme.colorScheme.surface
                    )
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (destination) {
                StudioRootDestination.HOME -> {
                    StudioHomeScreen(
                        projects = allProjects,
                        onCreateNewProject = {
                            pendingAudioToolAfterLoad = null
                            pendingVideoToolAfterLoad = null
                            pendingVideoFeatureAfterLoad = null
                            createBackDestination = StudioRootDestination.HOME
                            createNameDraft = ""
                            createSelectedType = ProjectMediaType.AUDIO
                            destination = StudioRootDestination.CREATE_PROJECT
                        },
                        onOpenExistingProject = { project ->
                            if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.CLICK)
                            if (project.mediaType == ProjectMediaType.VIDEO) {
                                openVideoProjectIntoHub(project)
                            } else {
                                openAudioProjectIntoHub(project)
                            }
                        },
                        onOpenExports = { destination = StudioRootDestination.EXPORTS },
                        onOpenBin = { showBinDialog = true },
                        onOpenAbout = onOpenAbout,
                        onOpenRecordingSettings = onOpenRecordingSettings,
                        onOpenSettings = onOpenSettings,
                        onOpenWhatsNew = onOpenWhatsNew,
                        onOpenHelp = onOpenHelp,
                        onOpenAudioEditor = {
                            if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.CLICK)
                            destination = StudioRootDestination.AUDIO_EDITOR
                        },
                        onOpenVideoEditor = {
                            if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.CLICK)
                            destination = StudioRootDestination.VIDEO_EDITOR
                        },
                        hasActiveProject = activeProject != null,
                        activeProjectTitle = activeProject?.title,
                        onSaveActiveProject = {
                            val proj = activeProject
                            if (proj?.mediaType == ProjectMediaType.VIDEO) {
                                saveCurrentVideoProject()
                            } else {
                                saveCurrentAudioProject()
                            }
                        },
                        onResumeActiveProject = {
                            if (activeProject != null) {
                                destination = StudioRootDestination.PROJECT_HUB
                            }
                        },
                        onRenameProject = { proj, newName -> renameProjectItem(proj, newName) },
                        onChangeProjectType = { proj, newType -> changeProjectItemType(proj, newType) },
                        onDeleteProject = { proj -> deleteProjectItem(proj) },
                        onDeleteProjects = { items -> deleteProjectsItems(items) },
                        onShareProject = { proj -> shareProjectItem(proj) }
                    )
                }

                StudioRootDestination.AUDIO_EDITOR -> {
                    val activeAudioSummary = activeProject?.takeIf { it.mediaType == ProjectMediaType.AUDIO }
                    val audioProjects = allProjects.filter { it.mediaType == ProjectMediaType.AUDIO }
                    AudioEditorScreen(
                        activeAudioProject = activeAudioSummary,
                        hasUnsavedChanges = activeAudioSession?.hasUnsavedChanges ?: false,
                        audioProjects = audioProjects,
                        onBack = { destination = StudioRootDestination.HOME },
                        onCreateOrPickAudioProject = {
                            pendingAudioToolAfterLoad = null
                            createBackDestination = StudioRootDestination.AUDIO_EDITOR
                            createNameDraft = ""
                            createSelectedType = ProjectMediaType.AUDIO
                            destination = StudioRootDestination.CREATE_PROJECT
                        },
                        onOpenExistingAudioProject = { proj ->
                            if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.CLICK)
                            openAudioProjectIntoHub(proj)
                        },
                        onOpenAudioTool = { tool ->
                            audioPlayer.stop()
                            val hasActiveAudio = activeAudioSession != null && activeProject?.mediaType == ProjectMediaType.AUDIO
                            if (!hasActiveAudio) {
                                val newId = "audio_direct_${UUID.randomUUID()}"
                                val newTitle = if (tool == AudioFeatureTool.RECORD_VOICE) "Voice Recording" else "${tool.title} Project"
                                val summary = StudioProjectSummary(
                                    id = newId,
                                    title = newTitle,
                                    mediaType = ProjectMediaType.AUDIO,
                                    sourceUri = null,
                                    filePath = null,
                                    durationMillis = 0L,
                                    fileSizeBytes = 0L,
                                    lastModifiedMillis = System.currentTimeMillis(),
                                    statusBadge = "Active"
                                )
                                activeAudioSession = AudioProjectSessionState(
                                    projectId = newId,
                                    title = newTitle,
                                    baseFileName = null,
                                    pcm = ShortArray(0),
                                    sampleRate = StudioAudioProcessor.SAMPLE_RATE,
                                    trimStartMs = 0L,
                                    trimEndMs = 0L,
                                    hasUnsavedChanges = false
                                )
                                activeVideoSession = null
                                upsertSessionProject(summary)
                            }
                            activeFeatureWorkspace = ActiveFeatureWorkspace.AudioTool(tool)
                            destination = StudioRootDestination.FEATURE_WORKSPACE
                        },
                        onOpenBatchProcessing = onOpenBatchProcessing,
                        onSaveProject = { saveCurrentAudioProject() },
                        onExportAudio = {
                            val aSession = activeAudioSession
                            if (aSession == null || !aSession.hasAudio) {
                                Toast.makeText(context, "Audio track is empty. Record or import audio first.", Toast.LENGTH_SHORT).show()
                            } else {
                                hubExportProgress = 0f
                                hubExportedFile = null
                                showHubExportDialog = true
                            }
                        },
                        queuedEditsCount = activeAudioSession?.queuedEdits?.size ?: 0,
                        queuedEditsSummary = activeAudioSession?.queuedEdits?.mapIndexed { idx, e -> "${idx + 1}. ${e.toolTitle}: ${e.summary}" } ?: emptyList(),
                        onApplyAllQueuedEdits = { applyAllQueuedAudioEdits() },
                        onRenameProject = { proj, newName -> renameProjectItem(proj, newName) },
                        onChangeProjectType = { proj, newType -> changeProjectItemType(proj, newType) },
                        onDeleteProject = { proj -> deleteProjectItem(proj) },
                        onShareProject = { proj -> shareProjectItem(proj) }
                    )
                }

                StudioRootDestination.VIDEO_EDITOR -> {
                    val activeVideoSummary = activeProject?.takeIf { it.mediaType == ProjectMediaType.VIDEO }
                    val videoProjects = allProjects.filter { it.mediaType == ProjectMediaType.VIDEO }
                    VideoEditorScreen(
                        activeVideoProject = activeVideoSummary,
                        hasUnsavedChanges = activeVideoSession?.hasUnsavedChanges ?: false,
                        videoProjects = videoProjects,
                        onBack = { destination = StudioRootDestination.HOME },
                        onCreateOrPickVideoProject = {
                            pendingVideoToolAfterLoad = null
                            pendingVideoFeatureAfterLoad = null
                            createBackDestination = StudioRootDestination.VIDEO_EDITOR
                            createNameDraft = ""
                            createSelectedType = ProjectMediaType.VIDEO
                            destination = StudioRootDestination.CREATE_PROJECT
                        },
                        onOpenExistingVideoProject = { proj ->
                            if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.CLICK)
                            openVideoProjectIntoHub(proj)
                        },
                        onOpenVideoTool = { tool ->
                            videoPlayer.pause()
                            videoMultiMusicPreview.stopAll()
                            if (activeVideoSession != null && activeProject?.mediaType == ProjectMediaType.VIDEO) {
                                activeFeatureWorkspace = ActiveFeatureWorkspace.VideoTool(tool)
                                destination = StudioRootDestination.FEATURE_WORKSPACE
                            } else {
                                showVideoToolSourcePrompt = tool to null
                            }
                        },
                        onOpenVideoFeature = { feat ->
                            videoPlayer.pause()
                            videoMultiMusicPreview.stopAll()
                            if (activeVideoSession != null && activeProject?.mediaType == ProjectMediaType.VIDEO) {
                                activeFeatureWorkspace = ActiveFeatureWorkspace.VideoTool(feat.toParentTool(), feat)
                                destination = StudioRootDestination.FEATURE_WORKSPACE
                            } else {
                                showVideoToolSourcePrompt = feat.toParentTool() to feat
                            }
                        },
                        onSaveProject = { saveCurrentVideoProject() },
                        onExportVideo = {
                            videoPlayer.pause()
                            videoMultiMusicPreview.stopAll()
                            hubExportProgress = 0f
                            hubExportedFile = null
                            showHubExportDialog = true
                        },
                        onRenameProject = { proj, newName -> renameProjectItem(proj, newName) },
                        onChangeProjectType = { proj, newType -> changeProjectItemType(proj, newType) },
                        onDeleteProject = { proj -> deleteProjectItem(proj) },
                        onShareProject = { proj -> shareProjectItem(proj) },
                        queuedEditsCount = activeVideoSession?.queuedEdits?.size ?: 0,
                        queuedEditsSummary = activeVideoSession?.queuedEdits?.mapIndexed { idx, e -> "${idx + 1}. ${e.toolTitle}: ${e.summary}" } ?: emptyList(),
                        onApplyAllQueuedEdits = { applyAllQueuedVideoEdits() }
                    )
                }

                StudioRootDestination.CREATE_PROJECT -> {
                    CreateProjectScreen(
                        selectedType = createSelectedType,
                        projectNameDraft = createNameDraft,
                        isLoadingMedia = isCreateLoading,
                        loadingMessage = createLoadingMsg,
                        loadingProgress = createLoadingProgress,
                        onSelectType = { createSelectedType = it },
                        onProjectNameChange = { createNameDraft = it },
                        onBrowseAndSelectFile = {
                            when (createSelectedType) {
                                ProjectMediaType.AUDIO -> showCreateAudioPickerDialog = true
                                ProjectMediaType.VIDEO -> showCreateVideoPickerDialog = true
                                null -> Unit
                            }
                        },
                        onStartQuickBlankOrDemo = {
                            when (createSelectedType) {
                                ProjectMediaType.AUDIO -> {
                                    val target = pendingAudioToolAfterLoad
                                    pendingAudioToolAfterLoad = null
                                    startBlankAudioProject(targetAudioTool = target)
                                }
                                ProjectMediaType.VIDEO -> {
                                    val target = pendingVideoToolAfterLoad
                                    val targetFeat = pendingVideoFeatureAfterLoad
                                    pendingVideoToolAfterLoad = null
                                    pendingVideoFeatureAfterLoad = null
                                    startDemoVideoProject(targetVideoTool = target, targetVideoFeature = targetFeat)
                                }
                                null -> Unit
                            }
                        },
                        onBack = {
                            pendingAudioToolAfterLoad = null
                            pendingVideoToolAfterLoad = null
                            pendingVideoFeatureAfterLoad = null
                            destination = createBackDestination
                        }
                    )
                }

                StudioRootDestination.PROJECT_HUB -> {
                    val proj = activeProject
                    if (proj == null) {
                        destination = StudioRootDestination.HOME
                    } else if (proj.mediaType == ProjectMediaType.VIDEO) {
                        val vSession = activeVideoSession
                        val dur = (vSession?.durationMs ?: 0L).coerceAtLeast(videoDurationMs)
                        ProjectHubScreen(
                            project = proj,
                            durationMs = dur,
                            currentPositionMs = 0L,
                            positionFlow = videoPlayer.currentPositionMs,
                            isPlaying = videoIsPlaying,
                            hasUnsavedChanges = vSession?.hasUnsavedChanges ?: false,
                            videoPlayer = videoPlayer,
                            onTogglePreviewPlay = {
                                if (videoIsPlaying) {
                                    videoPlayer.pause()
                                } else {
                                    val resolvedUri = vSession?.sourceUri
                                        ?: proj.filePath?.takeIf { File(it).exists() }?.let { Uri.fromFile(File(it)) }
                                        ?: proj.sourceUri
                                    if (!videoPlayer.hasLoadedSource() && resolvedUri != null) {
                                        videoPlayer.loadUri(resolvedUri, autoPlay = true)
                                    } else {
                                        videoPlayer.play()
                                    }
                                }
                            },
                            onOpenAudioTool = {},
                            onOpenVideoTool = { tool ->
                                videoPlayer.pause()
                                videoMultiMusicPreview.stopSoloPreview()
                                videoMultiMusicPreview.pauseTimelineTracks()
                                activeFeatureWorkspace = ActiveFeatureWorkspace.VideoTool(tool)
                                destination = StudioRootDestination.FEATURE_WORKSPACE
                            },
                            onOpenVideoFeature = { feat ->
                                videoPlayer.pause()
                                videoMultiMusicPreview.stopSoloPreview()
                                videoMultiMusicPreview.pauseTimelineTracks()
                                activeFeatureWorkspace = ActiveFeatureWorkspace.VideoTool(feat.toParentTool(), feat)
                                destination = StudioRootDestination.FEATURE_WORKSPACE
                            },
                            onSaveProject = { saveCurrentVideoProject() },
                            onExportProject = {
                                videoPlayer.pause()
                                videoMultiMusicPreview.stopSoloPreview()
                                videoMultiMusicPreview.pauseTimelineTracks()
                                hubExportProgress = 0f
                                hubExportedFile = null
                                showHubExportDialog = true
                            },
                            onBackToHome = {
                                videoMultiMusicPreview.stopAll()
                                videoPlayer.pause()
                                destination = StudioRootDestination.HOME
                            },
                            queuedEditsCount = vSession?.queuedEdits?.size ?: 0,
                            queuedEditsSummary = vSession?.queuedEdits?.mapIndexed { idx, e -> "${idx + 1}. ${e.toolTitle}: ${e.summary}" } ?: emptyList(),
                            onApplyAllQueuedEdits = { applyAllQueuedVideoEdits() },
                            videoAppliedReadyToExport = vSession?.appliedEditsReadyToExport ?: false,
                            onOpenBin = { showBinDialog = true }
                        )
                    } else {
                        val aSession = activeAudioSession
                        val dur = audioDurationMs.takeIf { it > 0L } ?: (aSession?.effectiveDurationMs ?: 0L)
                        ProjectHubScreen(
                            project = proj,
                            durationMs = dur,
                            currentPositionMs = 0L,
                            positionFlow = audioPlayer.currentPositionMs,
                            isPlaying = audioIsPlaying,
                            hasUnsavedChanges = aSession?.hasUnsavedChanges ?: false,
                            onTogglePreviewPlay = {
                                if (audioIsPlaying) {
                                    audioPlayer.pause()
                                } else if (aSession != null && aSession.hasAudio) {
                                    if (aSession.isFileBacked) {
                                        audioPlayer.loadUri(Uri.fromFile(File(aSession.sourceFilePath!!)))
                                    } else if (!audioPlayer.hasPcmData()) {
                                        audioPlayer.loadPcmData(aSession.pcm, aSession.sampleRate)
                                    }
                                    audioPlayer.play()
                                }
                            },
                            onOpenAudioTool = { tool ->
                                audioPlayer.stop()
                                activeFeatureWorkspace = ActiveFeatureWorkspace.AudioTool(tool)
                                destination = StudioRootDestination.FEATURE_WORKSPACE
                            },
                            onOpenVideoTool = {},
                            onOpenBatchProcessing = onOpenBatchProcessing,
                            onSaveProject = { saveCurrentAudioProject() },
                            onExportProject = {
                                if (aSession == null || !aSession.hasAudio) {
                                    Toast.makeText(context, "Audio track is empty. Record or import audio first.", Toast.LENGTH_SHORT).show()
                                } else {
                                    hubExportProgress = 0f
                                    hubExportedFile = null
                                    showHubExportDialog = true
                                }
                            },
                            onBackToHome = {
                                audioPlayer.stop()
                                destination = StudioRootDestination.HOME
                            },
                            queuedEditsCount = aSession?.queuedEdits?.size ?: 0,
                            queuedEditsSummary = aSession?.queuedEdits?.mapIndexed { idx, e -> "${idx + 1}. ${e.toolTitle}: ${e.summary}" } ?: emptyList(),
                            onApplyAllQueuedEdits = { applyAllQueuedAudioEdits() },
                            onOpenBin = { showBinDialog = true }
                        )
                    }
                }

                StudioRootDestination.FEATURE_WORKSPACE -> {
                    when (val ws = activeFeatureWorkspace) {
                        is ActiveFeatureWorkspace.AudioTool -> {
                            val aSession = activeAudioSession
                            if (aSession == null) {
                                destination = StudioRootDestination.PROJECT_HUB
                            } else {
                                AudioFeatureWorkspaceScreen(
                                    tool = ws.tool,
                                    session = aSession,
                                    projectSourceUri = activeProject?.sourceUri,
                                    audioProcessor = audioProcessor,
                                    playerManager = audioPlayer,
                                    recorderManager = recorderManager,
                                    mediaRepository = mediaRepository,
                                    hapticsEnabled = hapticsEnabled,
                                    isHighContrast = isHighContrast,
                                    defaultExportFormat = defaultExportFormat,
                                    followCursor = followCursor,
                                    onToggleHighContrast = onToggleHighContrast,
                                    onOpenAbout = onOpenAbout,
                                    onOpenSettings = onOpenSettings,
                                    onOpenHelp = onOpenHelp,
                                    onOpenWhatsNew = onOpenWhatsNew,
                                    onOpenBatchProcessing = onOpenBatchProcessing,
                                    visualModeEnabled = studioSettings.visualModeEnabled,
                                    showZoomControls = studioSettings.showZoomControls,
                                    showWaveformDisplay = studioSettings.showWaveformDisplay,
                                    showTrimExtraControls = studioSettings.showTrimExtraControls,
                                    recordingSettings = studioSettings,
                                    onSaveAndReturn = { updated ->
                                        try {
                                            val savedSession = updated.copy(hasUnsavedChanges = false)
                                            activeAudioSession = savedSession
                                            val safeSr = savedSession.sampleRate.coerceAtLeast(8000)
                                            val newDur = savedSession.effectiveDurationMs
                                            val baseSummary = activeProject?.let { cur ->
                                                cur.copy(
                                                    title = savedSession.title,
                                                    filePath = savedSession.sourceFilePath ?: cur.filePath,
                                                    durationMillis = newDur,
                                                    lastModifiedMillis = System.currentTimeMillis(),
                                                    statusBadge = "Saved"
                                                )
                                            }
                                            if (baseSummary != null) {
                                                upsertSessionProject(baseSummary)
                                                // The workspace Save writes the project for real now: the WAV is
                                                // written to the project folder (or the work file is kept, for a
                                                // long recording) and the project is marked saved, so closing
                                                // the app cannot lose what was applied.
                                                scope.launch {
                                                    val persisted = withContext(Dispatchers.IO) {
                                                        try {
                                                            if (savedSession.isFileBacked) {
                                                                val srcFile = File(savedSession.sourceFilePath!!)
                                                                baseSummary.copy(
                                                                    filePath = srcFile.absolutePath,
                                                                    sourceUri = Uri.fromFile(srcFile),
                                                                    durationMillis = savedSession.effectiveDurationMs,
                                                                    fileSizeBytes = srcFile.length(),
                                                                    lastModifiedMillis = System.currentTimeMillis(),
                                                                    statusBadge = "Saved"
                                                                )
                                                            } else {
                                                                StudioProjectStorage.saveAudioProject(
                                                                    context = context,
                                                                    project = baseSummary,
                                                                    pcm = savedSession.pcm,
                                                                    sampleRate = savedSession.sampleRate,
                                                                    writeWav = { file, samples, sr, ch ->
                                                                        audioProcessor.writeWavFile(file, samples, sr, ch)
                                                                    },
                                                                    rightPcm = savedSession.rightPcm,
                                                                    writeWavStereo = { file, left, right, sr ->
                                                                        audioProcessor.writeWavStereoFile(file, left, right, sr)
                                                                    }
                                                                )
                                                            }
                                                        } catch (_: Throwable) {
                                                            baseSummary
                                                        }
                                                    }
                                                    upsertSessionProject(persisted)
                                                    activeAudioSession = activeAudioSession?.copy(hasUnsavedChanges = false)
                                                    AccessibilityHelper.announceForAccessibility(context, "Project saved")
                                                }
                                            }
                                            try {
                                                if (savedSession.isFileBacked) {
                                                    audioPlayer.loadUri(Uri.fromFile(File(savedSession.sourceFilePath!!)))
                                                } else {
                                                    audioPlayer.loadPcmData(savedSession.pcm, safeSr)
                                                }
                                            } catch (_: Throwable) {}
                                            destination = StudioRootDestination.PROJECT_HUB
                                            if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.SUCCESS)
                                            Toast.makeText(context, "Saved workspace changes", Toast.LENGTH_SHORT).show()
                                        } catch (t: Throwable) {
                                            destination = StudioRootDestination.PROJECT_HUB
                                            Toast.makeText(
                                                context,
                                                "Save warning: ${t.localizedMessage ?: "Audio reload failed"}",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        }
                                    },
                                    onCancelBack = {
                                        try {
                                            if (aSession.isFileBacked) {
                                                audioPlayer.loadUri(Uri.fromFile(File(aSession.sourceFilePath!!)))
                                            } else {
                                                aSession.let { audioPlayer.loadPcmData(it.pcm, it.sampleRate.coerceAtLeast(8000)) }
                                            }
                                        } catch (_: Throwable) {}
                                        destination = StudioRootDestination.PROJECT_HUB
                                    },
                                    onQueueEditAndReturn = { updated, queuedEdit ->
                                        val nextSession = updated.copy(
                                            queuedEdits = updated.queuedEdits + queuedEdit,
                                            hasUnsavedChanges = true
                                        )
                                        activeAudioSession = nextSession
                                        val safeSr = nextSession.sampleRate.coerceAtLeast(8000)
                                        val newDur = ((nextSession.pcm.size.toDouble() / safeSr) * 1000.0).toLong()
                                        activeProject?.let { cur ->
                                            upsertSessionProject(
                                                cur.copy(
                                                    title = nextSession.title,
                                                    durationMillis = newDur,
                                                    lastModifiedMillis = System.currentTimeMillis(),
                                                    statusBadge = "Edited"
                                                )
                                            )
                                        }
                                        destination = StudioRootDestination.PROJECT_HUB
                                        if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.SUCCESS)
                                        val msg = "Queued ${queuedEdit.toolTitle} (${nextSession.queuedEdits.size} pending)"
                                        AccessibilityHelper.announceForAccessibility(context, msg)
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    },
                                    onApplyAllQueuedAndReturn = { updated ->
                                        applyAllQueuedAudioEdits(sessionOverride = updated, returnToHub = true)
                                    }
                                )
                            }
                        }

                        is ActiveFeatureWorkspace.VideoTool -> {
                            val vSession = activeVideoSession
                            if (vSession == null) {
                                destination = StudioRootDestination.PROJECT_HUB
                            } else {
                                VideoFeatureWorkspaceScreen(
                                    tool = ws.tool,
                                    session = vSession,
                                    videoPlayer = videoPlayer,
                                    renderEngine = videoRenderEngine,
                                    toolkit = videoToolkit,
                                    audioMixer = videoAudioMixer,
                                    recorder = recorderManager,
                                    mediaRepository = mediaRepository,
                                    hapticsEnabled = hapticsEnabled,
                                    onSaveAndReturn = { updated ->
                                        activeVideoSession = updated
                                        StudioProjectStorage.saveVideoProjectDraft(context, updated)
                                        activeProject?.let { cur ->
                                            upsertSessionProject(
                                                cur.copy(
                                                    title = updated.title,
                                                    sourceUri = updated.sourceUri,
                                                    durationMillis = updated.durationMs,
                                                    lastModifiedMillis = System.currentTimeMillis(),
                                                    statusBadge = if (updated.hasUnsavedChanges) "Edited" else cur.statusBadge
                                                )
                                            )
                                        }
                                        if (ws.returnToTimelineHub) {
                                            activeFeatureWorkspace = ActiveFeatureWorkspace.VideoTool(
                                                tool = VideoFeatureTool.TRIM_TIMELINE,
                                                initialFeature = VideoStudioFeatureButton.MULTI_TRACK_TIMELINE,
                                                returnToTimelineHub = false
                                            )
                                            AccessibilityHelper.announceForAccessibility(
                                                context,
                                                "Saved changes. Returned to Multi-Track Timeline."
                                            )
                                        } else {
                                            destination = StudioRootDestination.PROJECT_HUB
                                            Toast.makeText(context, "Saved video workspace progress", Toast.LENGTH_SHORT).show()
                                        }
                                        if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.SUCCESS)
                                    },
                                    onCancelBack = {
                                        if (ws.returnToTimelineHub) {
                                            activeFeatureWorkspace = ActiveFeatureWorkspace.VideoTool(
                                                tool = VideoFeatureTool.TRIM_TIMELINE,
                                                initialFeature = VideoStudioFeatureButton.MULTI_TRACK_TIMELINE,
                                                returnToTimelineHub = false
                                            )
                                            AccessibilityHelper.announceForAccessibility(context, "Returned to Multi-Track Timeline")
                                        } else {
                                            destination = StudioRootDestination.PROJECT_HUB
                                        }
                                    },
                                    onNavigateToExports = {
                                        destination = StudioRootDestination.EXPORTS
                                    },
                                    multiMusicPreview = videoMultiMusicPreview,
                                    initialFeature = ws.initialFeature,
                                    showTrimExtraControls = studioSettings.showTrimExtraControls,
                                    onApplyEdits = { updated ->
                                        activeVideoSession = updated
                                        StudioProjectStorage.saveVideoProjectDraft(context, updated)
                                        activeProject?.let { cur ->
                                            upsertSessionProject(
                                                cur.copy(
                                                    title = updated.title,
                                                    sourceUri = updated.sourceUri,
                                                    durationMillis = updated.durationMs,
                                                    lastModifiedMillis = System.currentTimeMillis(),
                                                    statusBadge = if (updated.hasUnsavedChanges) "Edited" else cur.statusBadge
                                                )
                                            )
                                        }
                                        if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.SUCCESS)
                                    },
                                    onQueueVideoEdit = { updatedDraft, queuedEdit ->
                                        activeVideoSession = updatedDraft
                                        StudioProjectStorage.saveVideoProjectDraft(context, updatedDraft)
                                        activeProject?.let { cur ->
                                            upsertSessionProject(
                                                cur.copy(
                                                    title = updatedDraft.title,
                                                    sourceUri = updatedDraft.sourceUri,
                                                    durationMillis = updatedDraft.durationMs,
                                                    lastModifiedMillis = System.currentTimeMillis(),
                                                    statusBadge = "Edited"
                                                )
                                            )
                                        }
                                        AccessibilityHelper.announceForAccessibility(context, "Queued ${queuedEdit.toolTitle} (${updatedDraft.queuedEdits.size} total)")
                                    },
                                    onRemoveQueuedEdit = { removedId ->
                                        val next = activeVideoSession?.let {
                                            it.copy(queuedEdits = it.queuedEdits.filterNot { q -> q.id == removedId })
                                        }
                                        if (next != null) {
                                            activeVideoSession = next
                                            StudioProjectStorage.saveVideoProjectDraft(context, next)
                                        }
                                    },
                                    onApplyAllQueuedEdits = { updated ->
                                        applyAllQueuedVideoEdits(sessionOverride = updated, returnToHub = false)
                                    },
                                    onRequestQualityExport = { updated ->
                                        activeVideoSession = updated
                                        StudioProjectStorage.saveVideoProjectDraft(context, updated)
                                        videoPlayer.pause()
                                        videoMultiMusicPreview.stopAll()
                                        hubExportProgress = 0f
                                        hubExportedFile = null
                                        showHubExportDialog = true
                                    },
                                    onSaveDraft = { updated ->
                                        activeVideoSession = updated
                                        StudioProjectStorage.saveVideoProjectDraft(context, updated)
                                    },
                                    onResumeDraft = {
                                        val base = activeVideoSession ?: vSession
                                        val resumed = StudioProjectStorage.applyVideoProjectDraftIfPresent(context, base)
                                        activeVideoSession = resumed
                                        resumed
                                    },
                                    returnToTimelineHub = ws.returnToTimelineHub,
                                    onOpenTimelineShortcut = { currentTimelineDraft, shortcutFeature ->
                                        val synced = currentTimelineDraft.copy(hasUnsavedChanges = true)
                                        activeVideoSession = synced
                                        StudioProjectStorage.saveVideoProjectDraft(context, synced)
                                        activeFeatureWorkspace = ActiveFeatureWorkspace.VideoTool(
                                            tool = shortcutFeature.toParentTool(),
                                            initialFeature = shortcutFeature,
                                            returnToTimelineHub = true
                                        )
                                    },
                                    onReturnToTimelineHub = { updatedDraft ->
                                        activeVideoSession = updatedDraft
                                        StudioProjectStorage.saveVideoProjectDraft(context, updatedDraft)
                                        activeFeatureWorkspace = ActiveFeatureWorkspace.VideoTool(
                                            tool = VideoFeatureTool.TRIM_TIMELINE,
                                            initialFeature = VideoStudioFeatureButton.MULTI_TRACK_TIMELINE,
                                            returnToTimelineHub = false
                                        )
                                    }
                                )
                            }
                        }

                        null -> destination = StudioRootDestination.PROJECT_HUB
                    }
                }

                StudioRootDestination.EXPORTS -> {
                    ExportedFilesScreen(
                        mediaRepository = mediaRepository,
                        hapticsEnabled = hapticsEnabled,
                        onNavigateToAudio = {
                            createSelectedType = ProjectMediaType.AUDIO
                            destination = StudioRootDestination.CREATE_PROJECT
                        },
                        onNavigateToVideo = {
                            createSelectedType = ProjectMediaType.VIDEO
                            destination = StudioRootDestination.CREATE_PROJECT
                        }
                    )
                }
            }
        }
    }

    // The bin: deleted projects and exports, waiting to be put back.
    if (showBinDialog) {
        StudioBinDialog(onDismiss = { showBinDialog = false })
    }

    // Export Dialog from Project Hub
    if (showHubExportDialog) {
        val proj = activeProject
        val isVideo = proj?.mediaType == ProjectMediaType.VIDEO
        val stamp = remember(showHubExportDialog) { SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) }
        val defaultName = if (isVideo) {
            activeVideoSession?.baseFileName ?: "VideoStudio_$stamp"
        } else {
            activeAudioSession?.baseFileName ?: "AudioStudio_$stamp"
        }

        AccessibleExportDialog(
            defaultFileName = defaultName,
            isVideo = isVideo,
            isExporting = isHubExporting,
            exportProgress = hubExportProgress,
            exportedFile = hubExportedFile,
            initialFormat = defaultExportFormat,
            initialVideoFormat = activeVideoSession?.outputFormat ?: VideoFormatOption.MP4,
            initialVideoQualityPreset = activeVideoSession?.resolutionPreset ?: VideoResolutionPreset.ORIGINAL,
            initialCompressorQuality = activeVideoSession?.compressorQuality ?: CompressorQuality.HIGH,
            videoSessionSummary = if (isVideo) activeVideoSession else null,
            initialLoudnessTarget = hubLoudnessTarget,
            loudnessStatus = hubLoudnessStatus,
            onMeasureLoudness = if (isVideo) {
                {
                    val src = activeVideoSession?.sourceUri
                    if (src == null) {
                        hubLoudnessStatus = "Choose a video first, then measure its loudness."
                        AccessibilityHelper.announceForAccessibility(context, hubLoudnessStatus)
                    } else {
                        hubLoudnessStatus = "Measuring the video's loudness."
                        AccessibilityHelper.announceForAccessibility(context, hubLoudnessStatus)
                        scope.launch {
                            try {
                                val pcm = withContext(Dispatchers.IO) {
                                    com.example.video.VideoAudioMixer(context).decodeUriToPcm(src)
                                }
                                hubLoudnessStatus = if (pcm.isEmpty()) {
                                    "This video has no sound to measure."
                                } else {
                                    val lufs = withContext(Dispatchers.Default) {
                                        com.example.audio.StudioAudioProcessor.computeIntegratedLufs(
                                            pcm,
                                            com.example.audio.StudioAudioProcessor.SAMPLE_RATE
                                        )
                                    }
                                    "This video's integrated loudness is %.1f LUFS.".format(lufs)
                                }
                            } catch (t: Throwable) {
                                if (t is CancellationException) throw t
                                hubLoudnessStatus = "The loudness could not be measured: ${t.localizedMessage ?: "unknown reason"}"
                            }
                            AccessibilityHelper.announceForAccessibility(context, hubLoudnessStatus)
                        }
                    }
                }
            } else null,
            onDismiss = { showHubExportDialog = false; isHubExporting = false; hubExportProgress = 0f },
            onConfirmVideoExport = { chosenName, vidFmt, vidRes, vidQual, loudnessTarget ->
                val vs = activeVideoSession
                if (vs == null) {
                    Toast.makeText(context, "No active video project to export.", Toast.LENGTH_LONG).show()
                    return@AccessibleExportDialog
                }
                val updatedVs = vs.copy(
                    outputFormat = vidFmt,
                    resolutionPreset = vidRes,
                    compressorQuality = vidQual
                )
                activeVideoSession = updatedVs
                hubLoudnessTarget = loudnessTarget
                isHubExporting = true
                hubExportProgress = 0.05f
                LongOperationSpeech.started(view, context, "Exporting " + chosenName)
                scope.launch {
                    try {
                        var spokenExportStep = 0
                        val sourceUri = updatedVs.sourceUri ?: throw IllegalStateException("Please select or create a video clip before exporting.")
                        val keepRanges = VideoCutMath.computeMultiTrimKeepRanges(
                            multiTrimClips = updatedVs.multiTrimClips,
                            cutSegments = updatedVs.cutSegments,
                            fallbackStartMs = updatedVs.trimStartMs,
                            fallbackEndMs = updatedVs.trimEndMs
                        )
                        val keepSegments = keepRanges.map { VideoCutSegment(startMs = it.first, endMs = it.second) }
                        val outFile = if (loudnessTarget == null && canStreamCopySession(updatedVs)) {
                            videoToolkit.exportStreamCopyRanges(
                                sourceUri = sourceUri,
                                keepRangesMs = keepSegments,
                                outputFileName = chosenName,
                                formatOption = updatedVs.outputFormat,
                                onProgress = { p ->
                                    hubExportProgress = p
                                    spokenExportStep = LongOperationSpeech.progress(
                                        view, context, "Exporting " + chosenName, p, spokenExportStep
                                    )
                                }
                            )
                        } else {
                            val req = buildFullRenderRequestFromSession(
                                updatedVs, keepSegments, CaptionStyle.load(context), loudnessTarget
                            )
                            videoRenderEngine.renderVideo(req, chosenName) { p ->
                                hubExportProgress = p
                                spokenExportStep = LongOperationSpeech.progress(
                                    view, context, "Exporting " + chosenName, p, spokenExportStep
                                )
                            }
                        }
                        hubExportedFile = outFile
                        isHubExporting = false
                        mediaRepository.refreshExports()
                        if (hapticsEnabled) AccessibilityHelper.vibrate(view.context, VibrationType.SUCCESS)
                        LongOperationSpeech.finished(view, context, "Export", VideoExportReport.describe(context, outFile))
                    } catch (t: Throwable) {
                        if (t is CancellationException) throw t
                        isHubExporting = false
                        val msg = if (t is OutOfMemoryError) {
                            "Export failed: Not enough memory. Try 720p or Medium quality preset."
                        } else {
                            "Export error: ${t.localizedMessage ?: "Storage or encoding error"}"
                        }
                        com.example.util.StudioErrorReport.report(
                            context,
                            "Export",
                            t,
                            detail = "The timeline export stopped. " + msg
                        )
                        AccessibilityHelper.announceForAccessibility(context, msg)
                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                    }
                }
            },
            onConfirmExport = { chosenName, format ->
                isHubExporting = true
                hubExportProgress = 0.05f
                scope.launch {
                    try {
                        val outFile = if (isVideo) {
                            val vs = activeVideoSession ?: throw IllegalStateException("No active video project to export.")
                            val sourceUri = vs.sourceUri ?: throw IllegalStateException("Please select or create a video clip before exporting.")
                            val keepRanges = VideoCutMath.computeMultiTrimKeepRanges(
                                multiTrimClips = vs.multiTrimClips,
                                cutSegments = vs.cutSegments,
                                fallbackStartMs = vs.trimStartMs,
                                fallbackEndMs = vs.trimEndMs
                            )
                            val keepSegments = keepRanges.map { VideoCutSegment(startMs = it.first, endMs = it.second) }
                            if (canStreamCopySession(vs)) {
                                videoToolkit.exportStreamCopyRanges(
                                    sourceUri = sourceUri,
                                    keepRangesMs = keepSegments,
                                    outputFileName = chosenName,
                                    formatOption = vs.outputFormat,
                                    onProgress = { hubExportProgress = it }
                                )
                            } else {
                                val req = buildFullRenderRequestFromSession(vs, keepSegments, CaptionStyle.load(context))
                                videoRenderEngine.renderVideo(req, chosenName) { hubExportProgress = it }
                            }
                        } else {
                            val asess = activeAudioSession ?: throw IllegalStateException("No active audio project to export.")
                            if (!asess.hasAudio) throw IllegalStateException("Audio track is empty.")
                            if (asess.isFileBacked) {
                                exportFileBackedAudio(
                                    context = context,
                                    processor = audioProcessor,
                                    session = asess,
                                    chosenName = chosenName,
                                    format = format,
                                    options = AudioExportOptions(sampleRate = asess.sampleRate.coerceAtLeast(8000)),
                                    onProgress = { hubExportProgress = it },
                                    onNotice = { AccessibilityHelper.announceForAccessibility(context, it) }
                                )
                            } else {
                                val sr = asess.sampleRate.coerceAtLeast(8000)
                                val fullDurMs = ((asess.pcm.size.toDouble() / sr) * 1000.0).toLong().coerceAtLeast(1L)
                                audioProcessor.exportSingleAudioFile(
                                    mainPcm = asess.pcm,
                                    bgTrackConfig = null,
                                    bgPcm = null,
                                    settings = AudioEditSettings(
                                        trimStartMs = 0L,
                                        trimEndMs = fullDurMs
                                    ),
                                    outputFileName = chosenName,
                                    format = format,
                                    exportOptions = AudioExportOptions(sampleRate = sr),
                                    onProgress = { hubExportProgress = it },
                                    onNotice = { AccessibilityHelper.announceForAccessibility(context, it) },
                                    rightPcm = asess.rightPcm
                                )
                            }
                        }
                        hubExportedFile = outFile
                        isHubExporting = false
                        mediaRepository.refreshExports()
                        if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.SUCCESS)
                        AccessibilityHelper.announceForAccessibility(context, "Export finished. Saved ${outFile.name}")
                    } catch (t: Throwable) {
                        if (t is CancellationException) throw t
                        isHubExporting = false
                        val failure = com.example.util.StudioErrorReport.report(
                            context,
                            "Export",
                            t,
                            detail = "Export stopped while writing the file. ${if (t is OutOfMemoryError) "The phone ran out of memory." else "Storage or encoding error."}"
                        )
                        AccessibilityHelper.announceForAccessibility(context, failure.spoken)
                        Toast.makeText(context, failure.spoken, Toast.LENGTH_LONG).show()
                    }
                }
            },
            onConfirmAudioExportExtended = { chosenName, format, exportOptions ->
                isHubExporting = true
                hubExportProgress = 0.05f
                LongOperationSpeech.started(view, context, "Exporting " + chosenName)
                scope.launch {
                    try {
                        var spokenExportStep = 0
                        val asess = activeAudioSession ?: throw IllegalStateException("No active audio project to export.")
                        if (!asess.hasAudio) throw IllegalStateException("Audio track is empty.")
                        val outFile = if (asess.isFileBacked) {
                            exportFileBackedAudio(
                                context = context,
                                processor = audioProcessor,
                                session = asess,
                                chosenName = chosenName,
                                format = format,
                                options = exportOptions,
                                onProgress = { p -> hubExportProgress = p; spokenExportStep = LongOperationSpeech.progress(view, context, "Exporting " + chosenName, p, spokenExportStep) },
                                onNotice = { AccessibilityHelper.announceForAccessibility(context, it) }
                            )
                        } else {
                            val sr = asess.sampleRate.coerceAtLeast(8000)
                            val fullDurMs = ((asess.pcm.size.toDouble() / sr) * 1000.0).toLong().coerceAtLeast(1L)
                            audioProcessor.exportSingleAudioFile(
                                mainPcm = asess.pcm,
                                bgTrackConfig = null,
                                bgPcm = null,
                                settings = AudioEditSettings(
                                    trimStartMs = 0L,
                                    trimEndMs = fullDurMs
                                ),
                                outputFileName = chosenName,
                                format = format,
                                exportOptions = exportOptions,
                                onProgress = { p ->
                                    hubExportProgress = p
                                    spokenExportStep = LongOperationSpeech.progress(
                                        view, context, "Exporting " + chosenName, p, spokenExportStep
                                    )
                                },
                                onNotice = { AccessibilityHelper.announceForAccessibility(context, it) },
                                rightPcm = asess.rightPcm
                            )
                        }
                        hubExportedFile = outFile
                        isHubExporting = false
                        mediaRepository.refreshExports()
                        if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.SUCCESS)
                        LongOperationSpeech.finished(view, context, "Export", "Saved ${outFile.name}")
                    } catch (t: Throwable) {
                        if (t is CancellationException) throw t
                        isHubExporting = false
                        val failure = com.example.util.StudioErrorReport.report(
                            context,
                            "Export",
                            t,
                            detail = "Export stopped while writing the file. ${if (t is OutOfMemoryError) "The phone ran out of memory." else "Storage or encoding error."}"
                        )
                        AccessibilityHelper.announceForAccessibility(context, failure.spoken)
                        Toast.makeText(context, failure.spoken, Toast.LENGTH_LONG).show()
                    }
                }
            },
            onPlayExported = { file ->
                try {
                    if (isVideo) {
                        videoPlayer.loadUri(Uri.fromFile(file)) { videoPlayer.play() }
                    } else {
                        audioPlayer.loadUri(Uri.fromFile(file))
                        audioPlayer.play()
                    }
                    showHubExportDialog = false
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
                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                        val share = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                            type = if (isVideo) "video/*" else "audio/*"
                            putExtra(android.content.Intent.EXTRA_STREAM, uri)
                            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(android.content.Intent.createChooser(share, "Share Exported File").apply {
                            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                        })
                    }
                } catch (t: Throwable) {
                    Toast.makeText(context, "Could not share file: ${t.localizedMessage ?: "File location restricted"}", Toast.LENGTH_LONG).show()
                }
            }
        )
    }

    showAudioToolSourcePrompt?.let { promptTool ->
        AudioToolSourcePromptDialog(
            selectedTool = promptTool,
            onPickAudioFile = {
                pendingAudioToolAfterLoad = promptTool
                showAudioToolSourcePrompt = null
                showCreateAudioPickerDialog = true
            },
            onStartBlankAudio = {
                showAudioToolSourcePrompt = null
                pendingAudioToolAfterLoad = null
                startBlankAudioProject(targetAudioTool = promptTool)
            },
            onDismiss = { showAudioToolSourcePrompt = null }
        )
    }

    showVideoToolSourcePrompt?.let { (promptTool, promptFeat) ->
        VideoToolSourcePromptDialog(
            selectedTool = promptTool,
            selectedFeatureTitle = promptFeat?.title,
            onPickVideoFile = {
                pendingVideoToolAfterLoad = promptTool
                pendingVideoFeatureAfterLoad = promptFeat
                showVideoToolSourcePrompt = null
                showCreateVideoPickerDialog = true
            },
            onStartDemoVideo = {
                showVideoToolSourcePrompt = null
                pendingVideoToolAfterLoad = null
                pendingVideoFeatureAfterLoad = null
                startDemoVideoProject(targetVideoTool = promptTool, targetVideoFeature = promptFeat)
            },
            onDismiss = { showVideoToolSourcePrompt = null }
        )
    }

    if (showCreateAudioPickerDialog) {
        AccessibleAudioPickerDialog(
            exportedAudios = exportedMedia,
            onSelectAudio = { uri, displayName ->
                showCreateAudioPickerDialog = false
                handleSelectedCreateAudioUri(uri, displayName)
            },
            onDismiss = {
                pendingAudioToolAfterLoad = null
                showCreateAudioPickerDialog = false
            }
        )
    }

    if (showCreateVideoPickerDialog) {
        AccessibleVideoPickerDialog(
            exportedVideos = exportedMedia,
            onSelectVideo = { uri, displayName ->
                showCreateVideoPickerDialog = false
                val nextVideoTool = pendingVideoToolAfterLoad
                val nextVideoFeat = pendingVideoFeatureAfterLoad
                pendingVideoToolAfterLoad = null
                pendingVideoFeatureAfterLoad = null
                val chosenTitle = createNameDraft.trim().ifBlank { displayName.ifBlank { "Video Project" } }
                val summary = StudioProjectSummary(
                    id = "video_${UUID.randomUUID()}",
                    title = chosenTitle,
                    mediaType = ProjectMediaType.VIDEO,
                    sourceUri = uri,
                    filePath = null,
                    durationMillis = 0L,
                    fileSizeBytes = 0L,
                    lastModifiedMillis = System.currentTimeMillis(),
                    statusBadge = "Active"
                )
                createNameDraft = ""
                openVideoProjectIntoHub(
                    project = summary,
                    targetVideoTool = nextVideoTool,
                    targetVideoFeature = nextVideoFeat
                )
            },
            onDismiss = {
                pendingVideoToolAfterLoad = null
                pendingVideoFeatureAfterLoad = null
                showCreateVideoPickerDialog = false
            }
        )
    }
}
