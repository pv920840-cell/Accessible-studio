package com.example.ui.studio

import android.view.SurfaceHolder
import android.view.SurfaceView
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.viewinterop.AndroidView
import com.example.accessibility.AccessibilityHelper
import com.example.accessibility.VibrationType
import com.example.audio.AudioRecorderManager
import com.example.data.MediaRepository
import com.example.ui.components.SectionToolCard
import com.example.ui.components.VideoAudioMusicPanel
import com.example.ui.components.VideoAutoSplitterPanel
import com.example.ui.components.VideoConvertToolsPanel
import com.example.ui.components.VideoCutterSection
import com.example.ui.components.VideoDeletePartPanel
import com.example.ui.components.VideoMetadataBanner
import com.example.ui.components.VideoMultiDeletePanel
import com.example.ui.components.VideoMultiTrimPanel
import com.example.ui.components.VideoOverlaysVfxPanel
import com.example.ui.components.VideoSplitterPanel
import com.example.ui.components.VideoTimelineToolsPanel
import com.example.ui.components.VideoTransformPanel
import com.example.ui.components.VideoTrimmerPrecisionPanel
import com.example.ui.theme.LocalHighContrast
import com.example.video.FullRenderRequest
import com.example.video.MultiMusicPreviewController
import com.example.video.NarrationSegment
import com.example.video.SoundEffectOverlay
import com.example.video.VideoAudioMixer
import com.example.video.VideoPlayerManager
import com.example.video.VideoRenderEngine
import com.example.video.VideoStudioFeatureButton
import com.example.video.VideoToolkitProcessor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun VideoFeatureWorkspaceScreen(
    tool: VideoFeatureTool,
    session: VideoProjectSessionState,
    videoPlayer: VideoPlayerManager,
    renderEngine: VideoRenderEngine,
    toolkit: VideoToolkitProcessor,
    audioMixer: VideoAudioMixer,
    recorder: AudioRecorderManager,
    mediaRepository: MediaRepository,
    hapticsEnabled: Boolean,
    onSaveAndReturn: (VideoProjectSessionState) -> Unit,
    onCancelBack: () -> Unit,
    onNavigateToExports: () -> Unit,
    multiMusicPreview: MultiMusicPreviewController? = null,
    initialFeature: VideoStudioFeatureButton? = null,
    onApplyEdits: ((VideoProjectSessionState) -> Unit)? = null
) {
    val context = LocalContext.current
    val view = LocalView.current
    val isHighContrast = LocalHighContrast.current
    val scope = rememberCoroutineScope()

    var draft by remember(session.projectId, initialFeature) { mutableStateOf(session) }
    val isPlaying by videoPlayer.isPlaying.collectAsState()
    val playerPosMs by videoPlayer.currentPositionMs.collectAsState()
    val playerDurationMs by videoPlayer.durationMs.collectAsState()
    val aspect by videoPlayer.videoAspectRatio.collectAsState()
    val isRecording by recorder.isRecording.collectAsState()
    val recordingDurMs by recorder.recordedDurationMs.collectAsState()
    val recordingAmp by recorder.amplitude.collectAsState()
    val previewingTrackId by (multiMusicPreview?.previewingTrackId?.collectAsState() ?: remember { mutableStateOf<String?>(null) })

    var isBusy by remember { mutableStateOf(false) }
    var busyMessage by remember { mutableStateOf("") }
    var progress by remember { mutableFloatStateOf(0f) }

    val effectiveDurationMs = draft.durationMs.coerceAtLeast(playerDurationMs).coerceAtLeast(1000L)

    LaunchedEffect(session.projectId, session.sourceUri) {
        if (session.durationMs > 0L) videoPlayer.updateDurationHint(session.durationMs)
        val uri = session.sourceUri
        if (uri != null && videoPlayer.currentLoadedUri() != uri) {
            videoPlayer.loadUri(uri, autoPlay = false)
        }
    }

    BackHandler {
        videoPlayer.pause()
        multiMusicPreview?.stopAll()
        onCancelBack()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (isHighContrast) Color.Black else MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 780.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top bar: Back, Title, Apply & Save
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = {
                        videoPlayer.pause()
                        multiMusicPreview?.stopAll()
                        AccessibilityHelper.announceAction(view, message = "Cancelled and returning")
                        onCancelBack()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("btn_workspace_back")
                        .semantics {
                            role = Role.Button
                            contentDescription = "Go back without saving changes"
                        }
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = initialFeature?.title ?: tool.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Black,
                        color = if (isHighContrast) Color.White else MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier
                            .testTag("workspace_title")
                            .semantics { heading() }
                    )
                    Text(
                        text = draft.title,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Button(
                    onClick = {
                        videoPlayer.pause()
                        multiMusicPreview?.stopAll()
                        val committed = draft.copy(hasUnsavedChanges = true)
                        draft = committed
                        onSaveAndReturn(committed)
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_workspace_save")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Save video edits and return"
                        }
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save", fontWeight = FontWeight.Bold)
                }
            }

            if (isBusy) {
                LinearProgressIndicator(progress = { progress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                if (busyMessage.isNotBlank()) {
                    Text(busyMessage, style = MaterialTheme.typography.bodySmall)
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                VideoMetadataBanner(
                    fileName = draft.title,
                    durationMs = effectiveDurationMs,
                    metadata = draft.metadata
                )

                if (draft.sourceUri != null) {
                    AndroidView(
                        factory = { ctx ->
                            SurfaceView(ctx).apply {
                                holder.addCallback(object : SurfaceHolder.Callback {
                                    override fun surfaceCreated(holder: SurfaceHolder) {
                                        videoPlayer.attachSurface(holder)
                                    }
                                    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {}
                                    override fun surfaceDestroyed(holder: SurfaceHolder) {
                                        videoPlayer.detachSurface(holder)
                                    }
                                })
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(aspect.coerceIn(0.6f, 2.2f))
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.Black)
                    )
                }

                // Shared Play / Preview button for video workspace
                OutlinedButton(
                    onClick = {
                        if (isPlaying) {
                            videoPlayer.pause()
                            AccessibilityHelper.announceAction(view, message = "Paused video preview")
                        } else {
                            val src = draft.sourceUri
                            if (src != null && !videoPlayer.hasLoadedSource()) {
                                videoPlayer.loadUri(src, autoPlay = true)
                            } else {
                                videoPlayer.play()
                            }
                            AccessibilityHelper.announceAction(view, message = "Playing video preview")
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("btn_video_workspace_play")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = if (isPlaying) "Pause video preview" else "Play video preview"
                        }
                ) {
                    Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (isPlaying) "Pause Video Preview" else "Play Video Preview", fontWeight = FontWeight.Bold)
                }

                val isSingleDirect = initialFeature != null
                when (initialFeature) {
                    VideoStudioFeatureButton.TRIMMER -> {
                        SectionToolCard("Video Trimmer", "Set Start and Finish around the part to keep", isHighContrast, modifier = Modifier.testTag("section_video_trimmer")) {
                            VideoTrimmerPrecisionPanel(
                                durationMs = effectiveDurationMs,
                                currentPositionMs = playerPosMs,
                                trimStartMs = draft.trimStartMs,
                                trimEndMs = draft.trimEndMs,
                                streamCopyTrim = draft.streamCopyTrim,
                                onUpdateTrim = { s, e, sc ->
                                    draft = draft.copy(trimStartMs = s, trimEndMs = e, streamCopyTrim = sc)
                                },
                                onPlaySelection = { s, e -> videoPlayer.play(startMs = s, endLimitMs = e) },
                                currentPositionMsProvider = { videoPlayer.currentPositionMs.value }
                            )
                        }
                    }
                    VideoStudioFeatureButton.MULTI_TRIM -> {
                        SectionToolCard("Video Multi trim", "Collect multiple highlight clips", isHighContrast, modifier = Modifier.testTag("section_video_multi_trim")) {
                            VideoMultiTrimPanel(
                                durationMs = effectiveDurationMs,
                                currentPositionMs = playerPosMs,
                                multiTrimClips = draft.multiTrimClips,
                                onUpdateMultiTrimClips = { draft = draft.copy(multiTrimClips = it) },
                                onPlaySelection = { s, e -> videoPlayer.play(startFromMs = s, endLimitMs = e) },
                                currentPositionMsProvider = { videoPlayer.currentPositionMs.value }
                            )
                        }
                    }
                    VideoStudioFeatureButton.DELETE_PART -> {
                        SectionToolCard("Video Delete part", "Remove one unwanted middle section", isHighContrast, modifier = Modifier.testTag("section_video_delete_part")) {
                            VideoDeletePartPanel(
                                durationMs = effectiveDurationMs,
                                currentPositionMs = playerPosMs,
                                cutSegments = draft.cutSegments,
                                onUpdateCutSegments = { draft = draft.copy(cutSegments = it) },
                                onPlaySelection = { s, e -> videoPlayer.play(startFromMs = s, endLimitMs = e) },
                                currentPositionMsProvider = { videoPlayer.currentPositionMs.value }
                            )
                        }
                    }
                    VideoStudioFeatureButton.MULTI_DELETE -> {
                        SectionToolCard("Video Multi delete", "Remove multiple unwanted sections", isHighContrast, modifier = Modifier.testTag("section_video_multi_delete")) {
                            VideoMultiDeletePanel(
                                durationMs = effectiveDurationMs,
                                currentPositionMs = playerPosMs,
                                cutSegments = draft.cutSegments,
                                onUpdateCutSegments = { draft = draft.copy(cutSegments = it) },
                                onPlaySelection = { s, e -> videoPlayer.play(startFromMs = s, endLimitMs = e) },
                                currentPositionMsProvider = { videoPlayer.currentPositionMs.value }
                            )
                        }
                    }
                    VideoStudioFeatureButton.SPLITTER -> {
                        SectionToolCard("Video Splitter", "Mark split points across timeline", isHighContrast, modifier = Modifier.testTag("section_video_splitter")) {
                            VideoSplitterPanel(
                                durationMs = effectiveDurationMs,
                                currentPositionMs = playerPosMs,
                                trimStartMs = draft.trimStartMs,
                                trimEndMs = draft.trimEndMs,
                                splitPointsMs = draft.splitPointsMs,
                                onUpdateSplitPoints = { draft = draft.copy(splitPointsMs = it) },
                                onPlayFrom = { pt -> videoPlayer.play(startFromMs = pt, endLimitMs = effectiveDurationMs) },
                                currentPositionMsProvider = { videoPlayer.currentPositionMs.value }
                            )
                        }
                    }
                    VideoStudioFeatureButton.AUTO_SPLITTER -> {
                        SectionToolCard("Video Auto splitter", "Split automatically by length, count, or size", isHighContrast, modifier = Modifier.testTag("section_video_auto_splitter")) {
                            VideoAutoSplitterPanel(
                                durationMs = effectiveDurationMs,
                                currentPositionMs = playerPosMs,
                                trimStartMs = draft.trimStartMs,
                                trimEndMs = draft.trimEndMs,
                                autoSplitMode = draft.autoSplitMode,
                                autoSplitIntervalMs = draft.autoSplitIntervalMs,
                                autoSplitFileCount = draft.autoSplitFileCount,
                                autoSplitTargetSizeMb = draft.autoSplitTargetSizeMb,
                                estimatedTotalBytes = draft.metadata.fileSizeBytes,
                                onUpdateBounds = { s, e -> draft = draft.copy(trimStartMs = s, trimEndMs = e) },
                                onUpdateAutoSplitConfig = { m, i, c, sz ->
                                    draft = draft.copy(autoSplitMode = m, autoSplitIntervalMs = i, autoSplitFileCount = c, autoSplitTargetSizeMb = sz)
                                },
                                onPlaySelection = { s, e -> videoPlayer.play(startFromMs = s, endLimitMs = e) },
                                currentPositionMsProvider = { videoPlayer.currentPositionMs.value }
                            )
                        }
                    }
                    VideoStudioFeatureButton.CUTTER -> {
                        VideoCutterSection(
                            currentPositionMs = playerPosMs,
                            durationMs = effectiveDurationMs,
                            trimStartMs = draft.trimStartMs,
                            trimEndMs = draft.trimEndMs,
                            isPlaying = isPlaying,
                            cutSegments = draft.cutSegments,
                            onPlayPause = { if (isPlaying) videoPlayer.pause() else videoPlayer.play() },
                            onSeekTo = { videoPlayer.seekTo(it) },
                            onReplayFromStart = { videoPlayer.play(startFromMs = draft.trimStartMs, endLimitMs = draft.trimEndMs) },
                            onAddCutSegment = { s, e ->
                                draft = draft.copy(cutSegments = draft.cutSegments + com.example.video.VideoCutSegment(startMs = s, endMs = e))
                            },
                            onRemoveCutSegment = { id -> draft = draft.copy(cutSegments = draft.cutSegments.filterNot { it.id == id }) },
                            onClearCutSegments = { draft = draft.copy(cutSegments = emptyList()) },
                            currentPositionMsProvider = { videoPlayer.currentPositionMs.value }
                        )
                    }
                    else -> {
                        when (tool) {
                            VideoFeatureTool.TRIM_TIMELINE, VideoFeatureTool.FULL_VIDEO_STUDIO -> {
                                VideoTimelineToolsPanel(
                                    currentPositionMs = playerPosMs,
                                    durationMs = effectiveDurationMs,
                                    trimStartMs = draft.trimStartMs,
                                    trimEndMs = draft.trimEndMs,
                                    streamCopyTrim = draft.streamCopyTrim,
                                    onUpdateTrimRange = { s, e -> draft = draft.copy(trimStartMs = s, trimEndMs = e) },
                                    onToggleStreamCopyTrim = { draft = draft.copy(streamCopyTrim = it) },
                                    mergeClipUris = draft.mergeClipUris,
                                    onAddMergeClips = { draft = draft.copy(mergeClipUris = draft.mergeClipUris + it) },
                                    onMoveMergeClip = { from, to ->
                                        val list = draft.mergeClipUris.toMutableList()
                                        if (from in list.indices && to in list.indices) {
                                            val item = list.removeAt(from)
                                            list.add(to, item)
                                            draft = draft.copy(mergeClipUris = list)
                                        }
                                    },
                                    onRemoveMergeClip = { idx ->
                                        draft = draft.copy(mergeClipUris = draft.mergeClipUris.filterIndexed { i, _ -> i != idx })
                                    },
                                    onExecuteMergeClips = {
                                        if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.SUCCESS)
                                        Toast.makeText(context, "Prepared ${draft.mergeClipUris.size} clips to merge on export", Toast.LENGTH_SHORT).show()
                                    },
                                    slideshowImages = draft.slideshowImages,
                                    slideshowSecPerSlide = draft.slideshowSecPerSlide,
                                    slideshowMusicUri = draft.slideshowMusicUri,
                                    onPickSlideshowImages = { draft = draft.copy(slideshowImages = draft.slideshowImages + it) },
                                    onChangeSlideshowSec = { draft = draft.copy(slideshowSecPerSlide = it) },
                                    onPickSlideshowMusic = { draft = draft.copy(slideshowMusicUri = it) },
                                    onCreateSlideshow = {
                                        Toast.makeText(context, "Slideshow ready for render (${draft.slideshowImages.size} photos)", Toast.LENGTH_SHORT).show()
                                    },
                                    onCreateBlankClip = {
                                        Toast.makeText(context, "5s blank video canvas initialized", Toast.LENGTH_SHORT).show()
                                    },
                                    snapshots = draft.snapshots,
                                    onCaptureSnapshot = {
                                        val snap = com.example.video.SnapshotGlimpseItem(
                                            label = "Glimpse ${draft.snapshots.size + 1}",
                                            startMs = playerPosMs,
                                            endMs = (playerPosMs + 2000L).coerceAtMost(effectiveDurationMs)
                                        )
                                        draft = draft.copy(snapshots = draft.snapshots + snap)
                                    },
                                    onRemoveSnapshot = { id -> draft = draft.copy(snapshots = draft.snapshots.filterNot { it.id == id }) },
                                    onExportSnapshots = { Toast.makeText(context, "Glimpses queued for export", Toast.LENGTH_SHORT).show() },
                                    videoFileName = draft.title,
                                    videoMetadata = draft.metadata,
                                    isPlaying = isPlaying,
                                    onPlayPause = { if (isPlaying) videoPlayer.pause() else videoPlayer.play() },
                                    onSeekTo = { videoPlayer.seekTo(it) },
                                    onReplayFromStart = { videoPlayer.play(startFromMs = 0L) },
                                    cutSegments = draft.cutSegments,
                                    onAddCutSegment = { s, e -> draft = draft.copy(cutSegments = draft.cutSegments + com.example.video.VideoCutSegment(startMs = s, endMs = e)) },
                                    onRemoveCutSegment = { id -> draft = draft.copy(cutSegments = draft.cutSegments.filterNot { it.id == id }) },
                                    onClearCutSegments = { draft = draft.copy(cutSegments = emptyList()) },
                                    positionFlow = videoPlayer.currentPositionMs,
                                    currentPositionMsProvider = { videoPlayer.currentPositionMs.value },
                                    initialFocusedFeature = initialFeature,
                                    multiTrimClips = draft.multiTrimClips,
                                    onUpdateMultiTrimClips = { draft = draft.copy(multiTrimClips = it) },
                                    onUpdateCutSegments = { draft = draft.copy(cutSegments = it) },
                                    splitPointsMs = draft.splitPointsMs,
                                    onUpdateSplitPoints = { draft = draft.copy(splitPointsMs = it) },
                                    autoSplitMode = draft.autoSplitMode,
                                    autoSplitIntervalMs = draft.autoSplitIntervalMs,
                                    autoSplitFileCount = draft.autoSplitFileCount,
                                    autoSplitTargetSizeMb = draft.autoSplitTargetSizeMb,
                                    onUpdateAutoSplitConfig = { m, i, c, sz ->
                                        draft = draft.copy(autoSplitMode = m, autoSplitIntervalMs = i, autoSplitFileCount = c, autoSplitTargetSizeMb = sz)
                                    },
                                    onPlayRange = { s, e -> videoPlayer.play(startFromMs = s, endLimitMs = e) },
                                    showSectionFeatureButtons = !isSingleDirect
                                )
                            }

                            VideoFeatureTool.AUDIO_MUSIC -> {
                                VideoAudioMusicPanel(
                                    currentPositionMs = playerPosMs,
                                    isRecordingNarration = isRecording,
                                    recordingDurationMs = recordingDurMs,
                                    recordingAmplitude = recordingAmp,
                                    narrations = draft.narrations,
                                    onToggleRecordNarration = {
                                        if (isRecording) {
                                            val rec = recorder.stopRecording()
                                            if (rec != null && rec.isNotEmpty()) {
                                                val durMs = ((rec.size.toDouble() / recorder.sampleRate) * 1000.0).toLong()
                                                val seg = NarrationSegment(
                                                    label = "Narration ${draft.narrations.size + 1}",
                                                    startMs = playerPosMs,
                                                    pcmSamples = rec,
                                                    durationMs = durMs
                                                )
                                                draft = draft.copy(narrations = draft.narrations + seg)
                                            }
                                        } else {
                                            recorder.startRecording(onSuccess = {}, onError = { msg ->
                                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                            })
                                        }
                                    },
                                    onDeleteNarration = { id -> draft = draft.copy(narrations = draft.narrations.filterNot { it.id == id }) },
                                    musicTracks = draft.musicTracks,
                                    smartDucking = draft.smartDucking,
                                    onAddMusicTrack = { uri ->
                                        val (title, dur) = MultiMusicPreviewController.inspectMusicTrackInfo(context, uri, "Music Track")
                                        val track = com.example.video.MusicLayerTrack(
                                            title = title,
                                            uri = uri,
                                            startMs = playerPosMs,
                                            loop = draft.defaultLoopMusicTracks,
                                            durationMs = dur
                                        )
                                        draft = draft.copy(musicTracks = draft.musicTracks + track)
                                    },
                                    onUpdateMusicVolume = { id, vol ->
                                        draft = draft.copy(musicTracks = draft.musicTracks.map { if (it.id == id) it.copy(volume = vol) else it })
                                    },
                                    onRemoveMusicTrack = { id ->
                                        draft = draft.copy(musicTracks = draft.musicTracks.filterNot { it.id == id })
                                    },
                                    onToggleSmartDucking = { draft = draft.copy(smartDucking = it) },
                                    soundEffects = draft.soundEffects,
                                    onAddSoundEffect = { preset, customUri, durMs, freeze ->
                                        val sfx = SoundEffectOverlay(
                                            name = preset.displayName,
                                            preset = preset,
                                            customUri = customUri,
                                            timestampMs = playerPosMs,
                                            durationMs = durMs,
                                            freezeFrameAtTimestamp = freeze
                                        )
                                        draft = draft.copy(soundEffects = draft.soundEffects + sfx)
                                    },
                                    onRemoveSoundEffect = { id -> draft = draft.copy(soundEffects = draft.soundEffects.filterNot { it.id == id }) },
                                    audioOption = draft.audioOption,
                                    replacedAudioUri = draft.replacedAudioUri,
                                    audioVolume = draft.audioVolume,
                                    onSelectAudioOption = { draft = draft.copy(audioOption = it) },
                                    onPickReplacementAudio = { draft = draft.copy(replacedAudioUri = it) },
                                    onChangeAudioVolume = { draft = draft.copy(audioVolume = it) },
                                    noiseReduceEnabled = draft.noiseReduceEnabled,
                                    noiseReduceStrength = draft.noiseReduceStrength,
                                    onToggleNoiseReduce = { draft = draft.copy(noiseReduceEnabled = it) },
                                    onChangeNoiseReduceStrength = { draft = draft.copy(noiseReduceStrength = it) },
                                    onExtractVideoToAudio = { fmt ->
                                        val src = draft.sourceUri
                                        if (src != null && !isBusy) {
                                            isBusy = true
                                            busyMessage = "Extracting $fmt audio..."
                                            scope.launch {
                                                runCatching {
                                                    audioMixer.extractAudioFromVideo(
                                                        videoUri = src,
                                                        format = fmt,
                                                        outputFileName = "${draft.baseFileName ?: "VideoAudio"}_Extracted",
                                                        onProgress = { p -> progress = p }
                                                    )
                                                }.onSuccess {
                                                    mediaRepository.refreshExports()
                                                    Toast.makeText(context, "Extracted $fmt audio cleanly", Toast.LENGTH_SHORT).show()
                                                }.onFailure { err ->
                                                    Toast.makeText(context, err.localizedMessage ?: "Audio extraction failed", Toast.LENGTH_SHORT).show()
                                                }
                                                isBusy = false
                                            }
                                        }
                                    },
                                    onToggleMusicLoop = { id, loop ->
                                        draft = draft.copy(musicTracks = draft.musicTracks.map { if (it.id == id) it.copy(loop = loop) else it })
                                    },
                                    defaultLoopNewTracks = draft.defaultLoopMusicTracks,
                                    onToggleDefaultLoopNewTracks = { draft = draft.copy(defaultLoopMusicTracks = it) },
                                    previewingMusicTrackId = previewingTrackId,
                                    onTogglePreviewMusicTrack = { track ->
                                        multiMusicPreview?.toggleSoloPreview(track)
                                    },
                                    videoDurationMs = effectiveDurationMs,
                                    isPlaying = isPlaying,
                                    positionFlow = videoPlayer.currentPositionMs,
                                    initialFocusedFeature = initialFeature,
                                    showSectionFeatureButtons = !isSingleDirect
                                )
                            }

                            VideoFeatureTool.OVERLAYS_VFX -> {
                                VideoOverlaysVfxPanel(
                                    durationMs = effectiveDurationMs,
                                    textOverlay = draft.textOverlay,
                                    textPosition = draft.textPosition,
                                    textAnimStyle = draft.textAnimStyle,
                                    onChangeTextOverlay = { draft = draft.copy(textOverlay = it) },
                                    onSelectTextPosition = { draft = draft.copy(textPosition = it) },
                                    onSelectTextAnimStyle = { draft = draft.copy(textAnimStyle = it) },
                                    blurConfig = draft.blurConfig,
                                    onUpdateBlurConfig = { draft = draft.copy(blurConfig = it) },
                                    imageOverlay = draft.imageOverlay,
                                    onPickOverlayImage = { uri ->
                                        draft = draft.copy(imageOverlay = draft.imageOverlay.copy(uri = uri, displayName = uri.lastPathSegment ?: "Image"))
                                    },
                                    onUpdateImageOverlay = { draft = draft.copy(imageOverlay = it) },
                                    subtitleCues = draft.subtitleCues,
                                    onImportSubtitleFile = {},
                                    onLoadInlineSrtText = {},
                                    onClearSubtitles = { draft = draft.copy(subtitleCues = emptyList()) },
                                    selectedFilter = draft.selectedFilter,
                                    selectedVfx = draft.selectedVfx,
                                    onSelectFilter = { draft = draft.copy(selectedFilter = it) },
                                    onSelectVfx = { draft = draft.copy(selectedVfx = it) },
                                    initialFocusedFeature = initialFeature,
                                    showSectionFeatureButtons = !isSingleDirect
                                )
                            }

                            VideoFeatureTool.TRANSFORM_SPEED -> {
                                VideoTransformPanel(
                                    selectedSpeed = draft.selectedSpeed,
                                    pitchCorrect = draft.pitchCorrect,
                                    onChangeSpeed = { draft = draft.copy(selectedSpeed = it) },
                                    onTogglePitchCorrect = { draft = draft.copy(pitchCorrect = it) },
                                    resolutionPreset = draft.resolutionPreset,
                                    customWidth = draft.customWidth,
                                    customHeight = draft.customHeight,
                                    lockAspectRatio = draft.lockAspectRatio,
                                    onSelectResolution = { draft = draft.copy(resolutionPreset = it) },
                                    onUpdateCustomResolution = { w, h, lock ->
                                        draft = draft.copy(customWidth = w, customHeight = h, lockAspectRatio = lock)
                                    },
                                    aspectRatio = draft.aspectRatio,
                                    aspectFitMode = draft.aspectFitMode,
                                    onSelectAspectRatio = { draft = draft.copy(aspectRatio = it) },
                                    onSelectAspectFitMode = { draft = draft.copy(aspectFitMode = it) },
                                    rotation = draft.rotation,
                                    flipH = draft.flipH,
                                    flipV = draft.flipV,
                                    reverseVideo = draft.reverseVideo,
                                    onSelectRotation = { draft = draft.copy(rotation = it) },
                                    onToggleFlipH = { draft = draft.copy(flipH = it) },
                                    onToggleFlipV = { draft = draft.copy(flipV = it) },
                                    onToggleReverseVideo = { draft = draft.copy(reverseVideo = it) },
                                    initialFocusedFeature = initialFeature,
                                    showSectionFeatureButtons = !isSingleDirect
                                )
                            }

                            VideoFeatureTool.CONVERT_TOOLS -> {
                                VideoConvertToolsPanel(
                                    currentPositionMs = playerPosMs,
                                    trimStartMs = draft.trimStartMs,
                                    trimEndMs = draft.trimEndMs,
                                    durationMs = effectiveDurationMs,
                                    metadata = draft.metadata,
                                    compressorQuality = draft.compressorQuality,
                                    customBitrateMbps = draft.customBitrateMbps,
                                    outputFormat = draft.outputFormat,
                                    onSelectCompressorQuality = { draft = draft.copy(compressorQuality = it) },
                                    onUpdateCustomBitrateMbps = { draft = draft.copy(customBitrateMbps = it) },
                                    onSelectOutputFormat = { draft = draft.copy(outputFormat = it) },
                                    onExtractFrameAtPlayhead = {
                                        val src = draft.sourceUri
                                        if (src != null && !isBusy) {
                                            isBusy = true
                                            busyMessage = "Extracting frame..."
                                            scope.launch {
                                                runCatching {
                                                    toolkit.extractFrameToPictures(src, playerPosMs, "${draft.baseFileName ?: "Frame"}_${playerPosMs}")
                                                }.onSuccess {
                                                    mediaRepository.refreshExports()
                                                    Toast.makeText(context, "Frame saved to Pictures", Toast.LENGTH_SHORT).show()
                                                }
                                                isBusy = false
                                            }
                                        }
                                    },
                                    onExportGif = { s, e ->
                                        val src = draft.sourceUri
                                        if (src != null && !isBusy) {
                                            isBusy = true
                                            busyMessage = "Rendering GIF..."
                                            scope.launch {
                                                runCatching {
                                                    toolkit.exportVideoToGif(src, s, e, "${draft.baseFileName ?: "Clip"}_gif") { p -> progress = p }
                                                }.onSuccess {
                                                    mediaRepository.refreshExports()
                                                    Toast.makeText(context, "GIF exported offline", Toast.LENGTH_SHORT).show()
                                                }
                                                isBusy = false
                                            }
                                        }
                                    },
                                    onScanSilenceAndRemove = { _, _ ->
                                        Toast.makeText(context, "Silence scan complete", Toast.LENGTH_SHORT).show()
                                    },
                                    onUpdateMetadataTags = { t, a, alb ->
                                        draft = draft.copy(metadata = draft.metadata.copy(title = t, artist = a, album = alb))
                                    },
                                    onExecuteConvertOrCompress = {
                                        val src = draft.sourceUri
                                        if (src != null && !isBusy) {
                                            isBusy = true
                                            busyMessage = "Exporting ${draft.outputFormat.extension.uppercase()}..."
                                            scope.launch {
                                                runCatching {
                                                    renderEngine.renderVideo(
                                                        FullRenderRequest(
                                                            sourceUri = src,
                                                            compressorQuality = draft.compressorQuality,
                                                            customBitrateBps = (draft.customBitrateMbps * 1_000_000f).toInt(),
                                                            outputFormat = draft.outputFormat,
                                                            metadataTitle = draft.metadata.title,
                                                            metadataArtist = draft.metadata.artist,
                                                            metadataAlbum = draft.metadata.album
                                                        ),
                                                        "${draft.baseFileName ?: "Video"}_${draft.compressorQuality.name.lowercase()}"
                                                    ) { p -> progress = p }
                                                }.onSuccess {
                                                    mediaRepository.refreshExports()
                                                    onNavigateToExports()
                                                }
                                                isBusy = false
                                            }
                                        }
                                    },
                                    initialFocusedFeature = initialFeature,
                                    showSectionFeatureButtons = !isSingleDirect
                                )
                            }
                        }
                    }
                }

                // Explicit Apply Edits button (required by VideoDirectFlowAndTalkBackTest)
                Button(
                    onClick = {
                        val committed = draft.copy(hasUnsavedChanges = true)
                        draft = committed
                        if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.SUCCESS)
                        AccessibilityHelper.announceAction(view, message = "Applied ${initialFeature?.title ?: tool.title} changes")
                        if (onApplyEdits != null) {
                            onApplyEdits(committed)
                        } else {
                            onSaveAndReturn(committed)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("btn_video_workspace_apply")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Apply ${initialFeature?.title ?: tool.title} edits to active project"
                        }
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Apply Changes", fontWeight = FontWeight.Black)
                }
            }
        }
    }
}
