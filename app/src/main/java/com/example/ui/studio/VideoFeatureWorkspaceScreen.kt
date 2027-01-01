package com.example.ui.studio

import android.content.Intent
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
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
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.accessibility.AccessibilityHelper
import com.example.accessibility.accessibleToggleRow
import com.example.accessibility.VibrationType
import com.example.audio.AudioRecorderManager
import com.example.data.MediaRepository
import com.example.data.StudioProjectStorage
import com.example.ui.components.AccessibleExportDialog
import com.example.ui.components.FeatureGuideTopic
import com.example.ui.components.CaptionTranscriptPanel
import com.example.ui.components.SectionToolCard
import com.example.util.StudioErrorReport
import com.example.ui.components.SingleFeatureGuideDialog
import com.example.ui.components.AccessibleVideoPickerDialog
import com.example.ui.components.VideoAudioMusicPanel
import com.example.ui.components.VideoVoiceChainCard
import com.example.ui.components.VideoCleanAudioCard
import com.example.ui.components.VideoAutoSplitterPanel
import com.example.ui.components.VideoBookmarksChaptersPanel
import com.example.ui.components.VideoConvertToolsPanel
import com.example.ui.components.VideoCutterSection
import com.example.ui.components.VideoDeletePartPanel
import com.example.ui.components.VideoKeyframesTransitionsPanel
import com.example.ui.components.VideoMetadataBanner
import com.example.ui.components.VideoMultiDeletePanel
import com.example.ui.components.VideoMultiTrackTimelinePanel
import com.example.ui.components.VideoMultiTrimPanel
import com.example.audio.SystemCaptionRecognizer
import com.example.audio.CaptionEngine
import com.example.audio.SherpaHindiCaptions
import com.example.audio.SpokenNarration
import com.example.audio.WavAudioProcessor
import com.example.ui.components.VideoOverlaysVfxPanel
import com.example.ui.components.VideoCaptionPanel
import com.example.ui.components.VideoVoiceTypingPanel
import com.example.ui.components.VideoSplitterPanel
import com.example.ui.components.VideoTimelineToolsPanel
import com.example.ui.components.VideoTransformPanel
import com.example.ui.components.VideoTrimmerPrecisionPanel
import com.example.ui.theme.LocalHighContrast
import com.example.video.FullRenderRequest
import android.net.Uri
import com.example.video.MultiMusicPreviewController
import com.example.video.NarrationSegment
import com.example.video.SoundEffectOverlay
import com.example.video.CaptionStyle
import com.example.video.CaptionTranscript
import com.example.video.VideoExportReport
import com.example.video.CaptionLanguage
import com.example.video.videoOutputDimensions
import com.example.video.SubtitleCue
import com.example.video.VideoAudioMixer
import com.example.video.VideoCutMath
import com.example.video.VideoCutSegment
import com.example.video.VideoPlayerManager
import com.example.video.VideoRenderEngine
import com.example.video.VideoStudioFeatureButton
import com.example.video.VideoToolkitProcessor
import com.example.video.VideoTrackKind
import com.example.video.VideoTransitionType
import com.example.video.buildFullRenderRequestFromSession
import com.example.video.canStreamCopySession
import com.example.video.defaultTargetTrack
import com.example.video.isTrackLocked
import com.example.video.resolveTimelineAudioMix
import com.example.video.syncAudioOptionForUpdatedTracks
import com.example.video.syncTracksForAudioOption
import com.example.video.targetTrack
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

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
    onApplyEdits: ((VideoProjectSessionState) -> Unit)? = null,
    showTrimExtraControls: Boolean = true,
    onQueueVideoEdit: ((VideoProjectSessionState, QueuedVideoEdit) -> Unit)? = null,
    onRemoveQueuedEdit: ((String) -> Unit)? = null,
    onApplyAllQueuedEdits: ((VideoProjectSessionState) -> Unit)? = null,
    onRequestQualityExport: ((VideoProjectSessionState) -> Unit)? = null,
    onSaveDraft: ((VideoProjectSessionState) -> Unit)? = null,
    onResumeDraft: (() -> VideoProjectSessionState?)? = null,
    hasSavedDraft: Boolean = false,
    returnToTimelineHub: Boolean = false,
    onOpenTimelineShortcut: ((VideoProjectSessionState, VideoStudioFeatureButton) -> Unit)? = null,
    onReturnToTimelineHub: ((VideoProjectSessionState) -> Unit)? = null
) {
    val context = LocalContext.current
    val view = LocalView.current
    val isHighContrast = LocalHighContrast.current
    val scope = rememberCoroutineScope()

    var draft by remember(session.projectId, initialFeature) { mutableStateOf(session) }
    var autoSaveLabel by remember { mutableStateOf<String?>(null) }
    var showAddVideoClipPicker by remember { mutableStateOf(false) }
    var captionWorking by remember { mutableStateOf(false) }
    var captionStatus by remember { mutableStateOf("") }
    var useSystemCaptionEngine by remember { mutableStateOf(true) }
    var captionJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var systemCaptionEngineReady by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        systemCaptionEngineReady = withContext(Dispatchers.IO) {
            SystemCaptionRecognizer.isOnDeviceAvailable(context)
        }
    }
    var ttsVoices by remember { mutableStateOf<List<SpokenNarration.VoiceChoice>>(emptyList()) }
    var ttsVoice by remember { mutableStateOf<String?>(SpokenNarration.savedVoiceName(context)) }
    var ttsRate by remember { mutableStateOf(1.0f) }
    var ttsPitch by remember { mutableStateOf(1.0f) }
    var ttsText by remember { mutableStateOf("") }
    var ttsWorking by remember { mutableStateOf(false) }
    var ttsStatus by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        val pending = CaptionEngine.pendingFailure(context)
        if (pending != null) {
            captionStatus = "The last caption run stopped: $pending"
            AccessibilityHelper.announceAction(view, captionStatus)
            StudioErrorReport.report(
                context,
                "Automatic captions, previous run",
                null,
                detail = "The app stopped inside a caption run, so nothing could be caught. The marker " +
                    "file left behind says: " + pending
            )
            CaptionEngine.clearPendingFailure(context)
        }
    }
    val draftForAutoSave by rememberUpdatedState(draft)
    val saveDraftForAutoSave by rememberUpdatedState(onSaveDraft)
    if (showAddVideoClipPicker) {
        AccessibleVideoPickerDialog(
            exportedVideos = emptyList(),
            onSelectVideo = { uri, displayName ->
                showAddVideoClipPicker = false
                val durationOf = { u: android.net.Uri ->
                    runCatching {
                        val retriever = android.media.MediaMetadataRetriever()
                        retriever.setDataSource(context, u)
                        val ms = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)
                            ?.toLongOrNull() ?: 0L
                        retriever.release()
                        ms
                    }.getOrDefault(0L)
                }
                val seeded = if (draft.videoClips.isEmpty() && draft.sourceUri != null) {
                    listOf(
                        com.example.video.VideoTimelineClip(
                            uri = draft.sourceUri.toString(),
                            displayName = draft.title.ifBlank { "First video" },
                            sourceInMs = 0L,
                            sourceOutMs = durationOf(draft.sourceUri!!).coerceAtLeast(draft.durationMs)
                        )
                    )
                } else {
                    draft.videoClips
                }
                val added = com.example.video.VideoTimelineClip(
                    uri = uri.toString(),
                    displayName = displayName.ifBlank { "Video clip" },
                    sourceInMs = 0L,
                    sourceOutMs = durationOf(uri)
                )
                draft = draft.copy(videoClips = seeded + added, hasUnsavedChanges = true)
                Toast.makeText(
                    context,
                    "Clip ${seeded.size + 1} added, ${displayName.ifBlank { "video" }}",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onDismiss = { showAddVideoClipPicker = false }
        )
    }

    LaunchedEffect(draft.hasUnsavedChanges) {
        if (draft.hasUnsavedChanges && saveDraftForAutoSave != null) {
            delay(1500L)
            saveDraftForAutoSave?.invoke(draftForAutoSave)
            autoSaveLabel = "Saved automatically at " + java.text.SimpleDateFormat("h:mm a", java.util.Locale.US).format(java.util.Date())
        }
    }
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
    var guideTopic by remember { mutableStateOf<FeatureGuideTopic?>(null) }
    var cachedAudibleRanges by remember(draft.sourceUri) { mutableStateOf<List<Pair<Long, Long>>?>(null) }
    var showLocalQualityExportDialog by remember { mutableStateOf(false) }
    var isLocalExporting by remember { mutableStateOf(false) }
    var localExportProgress by remember { mutableFloatStateOf(0f) }
    var localExportedFile by remember { mutableStateOf<File?>(null) }
    var exportLoudnessTarget by remember { mutableStateOf<Float?>(null) }
    var loudnessStatus by remember { mutableStateOf("") }
    var videoAudioLevelStatus by remember { mutableStateOf("") }
    var isMeasuringVideoAudio by remember { mutableStateOf(false) }
    var draftSavedLocally by remember(draft.projectId, hasSavedDraft) {
        mutableStateOf(hasSavedDraft || StudioProjectStorage.hasVideoProjectDraft(context, draft.projectId))
    }

    val effectiveDurationMs = draft.durationMs.coerceAtLeast(playerDurationMs).coerceAtLeast(1000L)
    val resolvedMix = remember(
        draft.timelineTracks,
        draft.audioOption,
        draft.narrations,
        draft.musicTracks,
        draft.soundEffects
    ) {
        resolveTimelineAudioMix(draft)
    }
    var workspaceBaseSpeechBins by remember(draft.sourceUri) { mutableStateOf(BooleanArray(0)) }

    LaunchedEffect(session.projectId, session.sourceUri) {
        if (session.durationMs > 0L) videoPlayer.updateDurationHint(session.durationMs)
        val uri = session.sourceUri
        if (uri != null && videoPlayer.currentLoadedUri() != uri) {
            videoPlayer.loadUri(uri, autoPlay = false)
        }
    }

    // Opening a tool never starts the video. Playback only ever comes from a Play press.
    LaunchedEffect(session.projectId) {
        videoPlayer.pause()
    }

    LaunchedEffect(draft.selectedSpeed) {
        videoPlayer.setPlaybackSpeed(draft.selectedSpeed)
    }

    LaunchedEffect(resolvedMix.isOriginalAudioMuted) {
        videoPlayer.setMute(resolvedMix.isOriginalAudioMuted)
    }

    LaunchedEffect(draft.sourceUri, resolvedMix.effectiveMusicTracks, draft.smartDucking) {
        val uri = draft.sourceUri
        if (uri == null || resolvedMix.effectiveMusicTracks.isEmpty() || !draft.smartDucking) {
            workspaceBaseSpeechBins = BooleanArray(0)
            return@LaunchedEffect
        }
        workspaceBaseSpeechBins = try {
            audioMixer.scanSpeechActivityBinsStreaming(uri)
        } catch (_: Throwable) {
            BooleanArray(0)
        }
    }

    LaunchedEffect(
        multiMusicPreview,
        isPlaying,
        resolvedMix,
        draft.smartDucking,
        workspaceBaseSpeechBins,
        effectiveDurationMs
    ) {
        val controller = multiMusicPreview ?: return@LaunchedEffect
        fun syncWorkspaceMusic() {
            val posMs = videoPlayer.currentPositionMs.value
            controller.syncTimelinePlayback(
                isVideoPlaying = isPlaying,
                videoPositionMs = posMs,
                musicTracks = resolvedMix.effectiveMusicTracks,
                smartDucking = draft.smartDucking,
                duckDepth = draft.autoDuckDepth,
                narrations = resolvedMix.effectiveNarrations,
                audioOption = resolvedMix.effectiveAudioOption,
                baseAudioActiveAtPlayhead = MultiMusicPreviewController.isBinActive(workspaceBaseSpeechBins, posMs),
                videoDurationMs = effectiveDurationMs
            )
        }
        syncWorkspaceMusic()
        while (isPlaying && resolvedMix.effectiveMusicTracks.isNotEmpty()) {
            kotlinx.coroutines.delay(200L)
            syncWorkspaceMusic()
        }
    }

    fun requireTrackUnlocked(kind: VideoTrackKind, actionLabel: String): Boolean {
        if (draft.timelineTracks.isTrackLocked(kind)) {
            val msg = "${kind.label} is locked. Unlock ${kind.label} before $actionLabel."
            AccessibilityHelper.announceAction(view, message = msg)
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            return false
        }
        return true
    }

    fun performRippleDelete(rawStartMs: Long, rawEndMs: Long) {
        val videoLocked = draft.timelineTracks.any { it.kind == VideoTrackKind.VIDEO && it.isLocked }
        val audioLocked = draft.timelineTracks.any { it.kind == VideoTrackKind.ORIGINAL_AUDIO && it.isLocked }
        if (videoLocked || audioLocked) {
            val msg = "Track locked: unlock Video and Original Audio tracks before ripple deleting."
            AccessibilityHelper.announceAction(view, message = msg)
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            return
        }
        val s = rawStartMs.coerceIn(0L, effectiveDurationMs)
        val e = rawEndMs.coerceIn(s, effectiveDurationMs)
        val delta = e - s
        if (delta <= 0L) {
            val msg = "Mark a ripple range greater than 0 seconds first."
            AccessibilityHelper.announceAction(view, message = msg)
            return
        }
        val newCuts = (draft.cutSegments + VideoCutSegment(startMs = s, endMs = e)).sortedBy { it.startMs }
        val nextBookmarks = if (draft.rippleEditEnabled) {
            draft.bookmarks.mapNotNull { bm ->
                when {
                    bm.timestampMs < s -> bm
                    bm.timestampMs >= e -> bm.copy(timestampMs = (bm.timestampMs - delta).coerceAtLeast(0L))
                    else -> null
                }
            }
        } else draft.bookmarks
        val nextChapters = if (draft.rippleEditEnabled) {
            draft.chapterMarkers.mapNotNull { ch ->
                when {
                    ch.timestampMs < s -> ch
                    ch.timestampMs >= e -> ch.copy(timestampMs = (ch.timestampMs - delta).coerceAtLeast(0L))
                    else -> null
                }
            }
        } else draft.chapterMarkers
        val nextKeyframes = if (draft.rippleEditEnabled) {
            draft.keyframes.mapNotNull { kf ->
                when {
                    kf.timestampMs < s -> kf
                    kf.timestampMs >= e -> kf.copy(timestampMs = (kf.timestampMs - delta).coerceAtLeast(0L))
                    else -> null
                }
            }
        } else draft.keyframes
        val nextSplits = if (draft.rippleEditEnabled) {
            draft.splitPointsMs.mapNotNull { pt ->
                when {
                    pt < s -> pt
                    pt >= e -> (pt - delta).coerceAtLeast(0L)
                    else -> null
                }
            }
        } else draft.splitPointsMs

        draft = draft.copy(
            cutSegments = newCuts,
            bookmarks = nextBookmarks,
            chapterMarkers = nextChapters,
            keyframes = nextKeyframes,
            splitPointsMs = nextSplits,
            hasUnsavedChanges = true
        )
        videoPlayer.seekTo(s)
        val spoken = "Ripple deleted ${AccessibilityHelper.formatTimeSpoken(delta)} starting at ${AccessibilityHelper.formatTimeSpoken(s)}"
        AccessibilityHelper.announceAction(view, message = spoken)
        if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.SUCCESS)
    }

    fun cutTranscriptCaption(index: Int) {
        val cue = draft.subtitleCues.getOrNull(index)
        if (cue == null) {
            AccessibilityHelper.announceAction(view, "That caption is no longer in the list.")
            return
        }
        val start = cue.startMs.coerceIn(0L, effectiveDurationMs)
        val end = cue.endMs.coerceIn(start, effectiveDurationMs)
        if (end - start <= 0L) {
            AccessibilityHelper.announceAction(view, "Caption ${index + 1} has no time range to cut.")
            return
        }
        draft = draft.copy(
            cutSegments = (draft.cutSegments + VideoCutSegment(startMs = start, endMs = end)).sortedBy { it.startMs },
            subtitleCues = draft.subtitleCues.filterIndexed { i, _ -> i != index },
            hasUnsavedChanges = true
        )
        AccessibilityHelper.announceAction(
            view,
            "Cut caption ${index + 1} out of the video, ${AccessibilityHelper.formatTimeSpoken(start)} to " +
                "${AccessibilityHelper.formatTimeSpoken(end)}. Its words are gone from the transcript and the export will skip them."
        )
    }

    fun cutTranscriptWord(captionIndex: Int, wordIndex: Int) {
        val cue = draft.subtitleCues.getOrNull(captionIndex)
        val range = cue?.let { CaptionTranscript.wordRange(it, wordIndex) }
        val word = cue?.wordTimings?.getOrNull(wordIndex)
        if (cue == null || range == null || word == null) {
            AccessibilityHelper.announceAction(view, "That word has no measured times, so it cannot be cut on its own.")
            return
        }
        val start = range.first.coerceIn(0L, effectiveDurationMs)
        val end = range.second.coerceIn(start, effectiveDurationMs)
        if (end - start <= 0L) {
            AccessibilityHelper.announceAction(view, "That word's times are too short to cut.")
            return
        }
        val next = draft.subtitleCues.toMutableList()
        next[captionIndex] = CaptionTranscript.withoutWord(cue, wordIndex)
        draft = draft.copy(
            cutSegments = (draft.cutSegments + VideoCutSegment(startMs = start, endMs = end)).sortedBy { it.startMs },
            subtitleCues = next,
            hasUnsavedChanges = true
        )
        AccessibilityHelper.announceAction(
            view,
            "Cut the word ${word.text} at ${AccessibilityHelper.formatTimeSpoken(start)} out of the video. " +
                "The rest of caption ${captionIndex + 1} stays."
        )
    }

    fun jumpNextSpeechOrSilence(seekSpeech: Boolean) {
        scope.launch {
            val nowMs = videoPlayer.currentPositionMs.value
            val audible = cachedAudibleRanges ?: run {
                val src = draft.sourceUri
                val decoded = if (src != null) {
                    withContext(Dispatchers.IO) {
                        try {
                            audioMixer.detectAudibleSegmentsStreaming(src, -38f, 350L).first
                        } catch (_: OutOfMemoryError) {
                            emptyList()
                        } catch (_: Throwable) {
                            emptyList()
                        }
                    }
                } else {
                    emptyList()
                }
                cachedAudibleRanges = decoded
                decoded
            }
            val targetMs = if (seekSpeech) {
                audible.firstOrNull { it.first > nowMs + 150L }?.first
                    ?: audible.firstOrNull()?.first
                    ?: ((nowMs + 2500L).coerceAtMost(effectiveDurationMs))
            } else {
                val gaps = mutableListOf<Long>()
                var cursor = 0L
                audible.forEach { (aStart, aEnd) ->
                    if (aStart - cursor >= 250L) gaps += cursor
                    cursor = maxOf(cursor, aEnd)
                }
                if (effectiveDurationMs - cursor >= 250L) gaps += cursor
                gaps.firstOrNull { it > nowMs + 150L }
                    ?: gaps.firstOrNull()
                    ?: ((nowMs + 2000L).coerceAtMost(effectiveDurationMs))
            }
            videoPlayer.seekTo(targetMs)
            val kindLabel = if (seekSpeech) "speech" else "silence"
            AccessibilityHelper.announceAction(view, message = "Jumped to $kindLabel at ${AccessibilityHelper.formatTimeSpoken(targetMs)}")
        }
    }

    // Playback is refused while captions run: reading the sound and decoding pictures at the same
    // time doubles the load, and that is the crash he hit on an earlier build.
    val playForCaptionRun: () -> Unit = {
        if (captionWorking) {
            AccessibilityHelper.announceAction(
                view,
                "Captions are running, so playback stays paused until they finish."
            )
        } else {
            videoPlayer.play()
        }
    }

    var captionStyle by remember(context) { mutableStateOf(CaptionStyle.load(context)) }
    var captionLanguage by remember(context) { mutableStateOf(CaptionLanguage.load(context)) }
    var offlineLanguageSupport by remember { mutableStateOf<SystemCaptionRecognizer.OfflineLanguageSupport?>(null) }
    var offlineLanguageChecking by remember { mutableStateOf(false) }
    var sherpaHindiReady by remember(context) { mutableStateOf(SherpaHindiCaptions.isReady(context)) }
    var sherpaHindiDownload by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var sherpaHindiRemoving by remember { mutableStateOf(false) }
    var selectedLocaleSupport by remember { mutableStateOf<SystemCaptionRecognizer.LocaleSupport?>(null) }
    var selectedLocaleCheck by remember { mutableStateOf(false) }
    val captionLanguages = remember(offlineLanguageSupport?.advertisedLocales, selectedLocaleSupport?.advertisedLocales) {
        CaptionLanguage.catalog(offlineLanguageSupport?.advertisedLocales.orEmpty() + selectedLocaleSupport?.advertisedLocales.orEmpty())
    }
    LaunchedEffect(captionLanguage.tag) {
        val language = captionLanguage
        val tag = language.tag
        selectedLocaleSupport = null
        selectedLocaleCheck = tag != null
        if (tag != null) {
            try {
                selectedLocaleSupport = SystemCaptionRecognizer.probeLocale(context, tag, language.label)
            } finally {
                selectedLocaleCheck = false
            }
        }
    }
    val selectedCaptionStatus = when {
        captionLanguage.tag == null -> "Choose the language spoken in the video. This build does not guess the language."
        selectedLocaleCheck -> "Checking the phone for offline ${captionLanguage.label}."
        selectedLocaleSupport?.installed == true && useSystemCaptionEngine -> "The phone reports offline support. No pack download is needed if it accepts this video."
        captionLanguage.isHindi && sherpaHindiReady -> "The downloaded Hindi pack is available."
        captionLanguage.isHindi -> "Optional offline Hindi pack, about 141 MB. Select Download optional Hindi model if you want it."
        captionLanguage.isEnglish -> "English is phone only in this build. No English captions are made if the phone cannot read the clip."
        else -> "Not available on this device for offline captions."
    }
    var autoDuckStatus by remember { mutableStateOf("") }
    val autoDuckCard: @Composable () -> Unit = {
        SectionToolCard(
            title = "Auto-Duck",
            subtitle = "Lower the music under the voice, using the voice's own measured level",
            isHighContrast = false
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .accessibleToggleRow(
                        view = view,
                        label = "Auto-Duck in the export",
                        checked = draft.smartDucking,
                        summary = "Lowers the music whenever the voice speaks"
                    ) { next ->
                        draft = draft.copy(smartDucking = next, hasUnsavedChanges = true)
                        AccessibilityHelper.announceAction(
                            view,
                            if (next) "Auto-Duck on. The music drops under the voice in the export and the preview."
                            else "Auto-Duck off. The music stays at one level."
                        )
                    },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Auto-Duck in the export", fontWeight = FontWeight.Bold)
                    Text(
                        "The music drops while the voice speaks, and comes back in the pauses.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Switch(
                    checked = draft.smartDucking,
                    onCheckedChange = { next ->
                        draft = draft.copy(smartDucking = next, hasUnsavedChanges = true)
                        AccessibilityHelper.announceStateChange(view, "Auto-Duck in the export", next)
                    },
                    modifier = Modifier
                        .testTag("switch_auto_duck")
                        .semantics {
                            contentDescription = "Auto-Duck in the export"
                            stateDescription = if (draft.smartDucking) "On" else "Off"
                        }
                )
            }
            Text("How far the music drops:", fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                listOf(0.10f to "10 percent", 0.25f to "25 percent", 0.40f to "40 percent", 0.60f to "60 percent").forEach { (depth, label) ->
                    val chosen = kotlin.math.abs(draft.autoDuckDepth - depth) < 0.01f
                    OutlinedButton(
                        onClick = {
                            draft = draft.copy(autoDuckDepth = depth, hasUnsavedChanges = true)
                            AccessibilityHelper.announceSelection(view, "Music drops to", label)
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_auto_duck_${(depth * 100).toInt()}")
                    ) {
                        Text(label, fontWeight = if (chosen) FontWeight.Black else FontWeight.Bold)
                    }
                }
            }
            var duckPresetId by remember { mutableStateOf(com.example.audio.DuckPresets.videoPresetId(context)) }
            Text("Ducking presets:", fontWeight = FontWeight.Bold)
            Text(
                "Thirteen ready-made ducking settings, the same ones the Tech Assistant for Blind ducking tool lists. Each sets how far the music drops and how it fades, and the export uses the one you pick.",
                style = MaterialTheme.typography.bodySmall
            )
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                com.example.audio.DuckPresets.all.forEach { preset ->
                    val chosen = duckPresetId == preset.id
                    OutlinedButton(
                        onClick = {
                            duckPresetId = preset.id
                            com.example.audio.DuckPresets.saveVideoPreset(context, preset.id)
                            draft = draft.copy(
                                smartDucking = true,
                                autoDuckDepth = (preset.duckedPercent / 100f).coerceIn(0.02f, 1f),
                                hasUnsavedChanges = true
                            )
                            AccessibilityHelper.announceSelection(view, "Ducking preset", preset.displayName)
                            AccessibilityHelper.announceAction(
                                view,
                                preset.description + " Auto-Duck is on, the music sits at " + preset.musicPercent +
                                    " percent and drops to " + preset.duckedPercent + " percent while the voice speaks."
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_duck_preset_" + preset.id),
                        border = BorderStroke(
                            if (chosen) 2.dp else 1.dp,
                            if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                        )
                    ) {
                        Text(preset.displayName, fontWeight = if (chosen) FontWeight.Black else FontWeight.Bold)
                    }
                }
            }
            val chosenDuckPreset = com.example.audio.DuckPresets.byId(duckPresetId)
            if (chosenDuckPreset != null) {
                Text(
                    chosenDuckPreset.displayName + ": " + chosenDuckPreset.description + " Music at " +
                        chosenDuckPreset.musicPercent + " percent, dropped to " + chosenDuckPreset.duckedPercent +
                        " percent while the voice speaks.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            OutlinedButton(
                onClick = {
                    val src = draft.sourceUri
                    val bed = draft.musicTracks.firstOrNull()?.uri
                    if (src == null || bed == null) {
                        autoDuckStatus = "Add a video and at least one music track first."
                        AccessibilityHelper.announceAction(view, autoDuckStatus)
                    } else {
                        autoDuckStatus = "Checking how far the music would drop."
                        AccessibilityHelper.announceAction(view, autoDuckStatus)
                        val depth = draft.autoDuckDepth
                        scope.launch {
                            try {
                                val mixer = com.example.video.VideoAudioMixer(context)
                                val voice = withContext(Dispatchers.IO) { mixer.decodeUriToPcm(src) }
                                val music = withContext(Dispatchers.IO) { mixer.decodeUriToPcm(bed) }
                                autoDuckStatus = if (voice.isEmpty() || music.isEmpty()) {
                                    "This video or that music track has no sound to measure."
                                } else {
                                    val plan = withContext(Dispatchers.Default) {
                                        com.example.audio.AutoDuck.plan(
                                            music.size,
                                            voice,
                                            0L,
                                            depth,
                                            mixer.sampleRate,
                                            tuning = com.example.audio.DuckPresets.videoTuning(context)
                                        )
                                    }
                                    val drop = kotlin.math.abs(com.example.audio.AutoDuck.appliedDuckDb(plan))
                                    "The music drops about %.0f decibels under the voice, for %.1f of the first %.1f seconds of music."
                                        .format(drop, plan.speechSeconds, music.size / mixer.sampleRate.toDouble())
                                }
                            } catch (t: Throwable) {
                                if (t is CancellationException) throw t
                                autoDuckStatus = "The duck could not be measured: ${t.localizedMessage ?: "unknown reason"}"
                            }
                            AccessibilityHelper.announceAction(view, autoDuckStatus)
                        }
                    }
                },
                enabled = !captionWorking,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_check_auto_duck")
            ) { Text("Check the duck", fontWeight = FontWeight.Bold) }
            if (autoDuckStatus.isNotBlank()) {
                Text(autoDuckStatus, style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth())
            }
            Text(
                "The export and the preview use the same curve. Ducking never lowers the voice, whichever track it comes from.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    val transcriptCard: @Composable () -> Unit = {
        SectionToolCard(
            title = "Transcript & SRT",
            subtitle = "The caption words as a transcript. Cutting a caption cuts that part out of the video.",
            isHighContrast = false
        ) {
            if (draft.subtitleCues.isEmpty()) {
                Text(
                    "There are no captions yet. Make captions in Captions first, or import an SRT or VTT file below.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            CaptionTranscriptPanel(
                cues = draft.subtitleCues,
                isWorking = captionWorking,
                exportFileName = (draft.baseFileName ?: "captions").substringBeforeLast('.') + "_captions.srt",
                onCutCaption = { index -> cutTranscriptCaption(index) },
                onCutWord = { index, wordIndex -> cutTranscriptWord(index, wordIndex) },
                onUpdateCues = { next -> draft = draft.copy(subtitleCues = next, hasUnsavedChanges = true) }
            )
        }
    }

    val captionCard: @Composable () -> Unit = {
        val dimensions = videoOutputDimensions(
            draft.metadata.width, draft.metadata.height, draft.resolutionPreset, draft.customWidth,
            draft.customHeight, draft.rotation, draft.aspectRatio
        )
        val makeCaptions: (Boolean) -> Unit = { sherpaTrial ->
            val source = draft.sourceUri
            val chosenLanguage = captionLanguage
            val explicitLocale = chosenLanguage.tag != null
            if (source == null) {
                AccessibilityHelper.announceAction(view, "There is no video to caption yet")
            } else if (sherpaTrial && !sherpaHindiReady) {
                captionStatus = "Download the optional offline Hindi caption model first."
                AccessibilityHelper.announceAction(view, captionStatus)
            } else if (!sherpaTrial && !explicitLocale) {
                captionStatus = "Choose the spoken language before making captions."
                AccessibilityHelper.announceAction(view, captionStatus)
            } else if (!captionWorking && !offlineLanguageChecking && !selectedLocaleCheck && sherpaHindiDownload == null && !sherpaHindiRemoving) {
                captionWorking = true
                videoPlayer.pause()
                captionStatus = when {
                    sherpaTrial -> "Playback paused. Making Hindi captions with the optional offline model."
                    else -> "Playback paused. Checking the caption routes for ${chosenLanguage.label}."
                }
                AccessibilityHelper.announceAction(view, captionStatus)
                captionJob = scope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
                    var heartbeat: kotlinx.coroutines.Job? = null
                    var finished = false
                    try {
                        val job = kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]
                        withContext(Dispatchers.IO) {
                            val label = if (sherpaTrial) "Hindi, sherpa trial" else chosenLanguage.label
                            CaptionEngine.writeHeartbeat(context, "reading the sound out of the video, language $label")
                        }
                        heartbeat = launch(Dispatchers.IO) {
                            while (isActive) {
                                delay(2000L)
                                CaptionEngine.refreshHeartbeat(context)
                            }
                        }
                        val pcm = kotlinx.coroutines.withTimeoutOrNull(180_000L) {
                            WavAudioProcessor(context).decodeUriToPcm(source, CaptionEngine.SAMPLE_RATE)
                        } ?: error("Reading the sound from this video took too long. Captions were not made.")
                        if (pcm.isEmpty()) error("No sound could be read from this video.")

                        suspend fun phoneCaptions(language: CaptionLanguage): List<SubtitleCue>? {
                            if (!useSystemCaptionEngine || !systemCaptionEngineReady) return null
                            val tag = requireNotNull(language.tag)
                            withContext(Dispatchers.IO) {
                                CaptionEngine.writeHeartbeat(context, "phone speech engine, language $tag")
                            }
                            return when (val outcome = SystemCaptionRecognizer.transcribe(context, pcm, languageTag = tag)) {
                                is SystemCaptionRecognizer.Outcome.Success -> CaptionEngine.cuesFromSegments(
                                    outcome.segments.map { it.startMs to it.endMs to it.text }
                                )
                                is SystemCaptionRecognizer.Outcome.Unavailable -> {
                                    StudioErrorReport.report(context, "Captions, phone speech engine", null,
                                        detail = outcome.detail + " | chosen language " + tag)
                                    null
                                }
                            }
                        }

                        fun addCues(cues: List<SubtitleCue>): List<SubtitleCue> {
                            if (cues.isNotEmpty()) draft = draft.copy(subtitleCues = draft.subtitleCues + cues, hasUnsavedChanges = true)
                            return cues
                        }
                        val mainThread = android.os.Handler(android.os.Looper.getMainLooper())

                        suspend fun sherpaHindi(): List<SubtitleCue> {
                            captionStatus = "Listening with the downloaded offline Hindi pack."
                            AccessibilityHelper.announceAction(view, captionStatus)
                            return addCues(SherpaHindiCaptions.transcribe(context, pcm) { percentage ->
                                mainThread.post {
                                    if (job?.isActive != false && percentage < 100) captionStatus = "Offline Hindi captions, $percentage percent."
                                }
                            })
                        }

                        suspend fun route(language: CaptionLanguage): List<SubtitleCue> {
                            val local = phoneCaptions(language)
                            if (!local.isNullOrEmpty()) {
                                captionStatus = "Captions came from the phone's speech engine."
                                AccessibilityHelper.announceAction(view, captionStatus)
                                return addCues(local)
                            }
                            if (language.isHindi) {
                                if (sherpaHindiReady) return sherpaHindi()
                                error("The phone could not caption this Hindi audio. No captions were added. To try offline captions, press Download optional Hindi model, about 141 MB.")
                            }
                            error("The phone could not caption this ${language.label} audio. This language is phone only in this build. No captions were added and no other language was substituted.")
                        }

                        val made = if (sherpaTrial) sherpaHindi() else route(chosenLanguage)
                        finished = true
                        val uncertain = made.count { it.uncertainWords.isNotEmpty() }
                        captionStatus = buildString {
                            if (sherpaTrial) append("Offline Hindi trial: ")
                            append("${made.size} captions")
                            if (made.isNotEmpty()) {
                                append(", from ${AccessibilityHelper.formatTimeSpoken(made.first().startMs)}")
                                append(" to ${AccessibilityHelper.formatTimeSpoken(made.last().endMs)}")
                            }
                            append(".")
                            if (uncertain > 0) append(" $uncertain captions have words to review.")
                        }
                        AccessibilityHelper.announceAction(view, captionStatus)
                    } catch (t: Throwable) {
                        if (t is CancellationException) {
                            finished = true
                            captionStatus = "Captions stopped."
                            AccessibilityHelper.announceAction(view, captionStatus)
                            throw t
                        }
                        finished = true
                        captionStatus = t.localizedMessage ?: "Captions could not be made"
                        if (sherpaTrial) StudioErrorReport.report(context, "Hindi caption trial", t,
                            detail = "Sherpa-onnx IndicConformer, language hi-IN. No partial trial captions were added.")
                        AccessibilityHelper.announceAction(view, captionStatus)
                    } finally {
                        heartbeat?.cancel()
                        if (finished) withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) {
                            CaptionEngine.clearPendingFailure(context)
                        }
                        captionWorking = false
                        captionJob = null
                    }
                }
                captionJob?.start()
            }
        }
        VideoCaptionPanel(
            cues = draft.subtitleCues,
            captionStyle = captionStyle,
            captionLanguage = captionLanguage,
            captionLanguages = captionLanguages,
            selectedLanguageStatus = selectedCaptionStatus,
            onCaptionLanguageChange = { next ->
                captionLanguage = next
                next.save(context)
            },
            frameDimensions = dimensions,
            onCaptionStyleChange = { next ->
                captionStyle = next
                next.save(context)
            },
            isWorking = captionWorking,
            offlineLanguageSupportStatus = offlineLanguageSupport?.spoken.orEmpty(),
            offlineLanguageChecking = offlineLanguageChecking || selectedLocaleCheck,
            onCheckOfflineLanguages = {
                if (!offlineLanguageChecking && !captionWorking && sherpaHindiDownload == null && !sherpaHindiRemoving) {
                    offlineLanguageChecking = true
                    AccessibilityHelper.announceAction(view, "Checking offline Hindi and English caption support.")
                    scope.launch {
                        try {
                            val support = SystemCaptionRecognizer.probeOfflineLanguages(context)
                            offlineLanguageSupport = support
                            AccessibilityHelper.announceAction(view, support.spoken)
                        } finally {
                            offlineLanguageChecking = false
                        }
                    }
                }
            },
            onCopyOfflineLanguageSupport = offlineLanguageSupport?.let { support ->
                {
                    val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Offline caption language support", support.spoken + "\n" + support.detail))
                    AccessibilityHelper.announceAction(view, "Caption language support result copied.")
                }
            },
            statusText = captionStatus,
            currentPositionMs = playerPosMs,
            useSystemEngine = useSystemCaptionEngine,
            systemEngineReady = systemCaptionEngineReady,
            onStopCaptions = {
                captionJob?.cancel()
                captionStatus = "Stopping captions."
                AccessibilityHelper.announceAction(view, captionStatus)
            },
            onToggleUseSystemEngine = { enabled ->
                useSystemCaptionEngine = enabled
                AccessibilityHelper.announceAction(
                    view,
                    if (enabled) {
                        "The phone's speech engine is enabled. It will be tried first for the selected language."
                    } else {
                        "The phone's speech engine is off. Only the downloaded Hindi pack can be used."
                    }
                )
            },
            onUpdateCues = { next ->
                draft = draft.copy(subtitleCues = next, hasUnsavedChanges = true)
            },
            onPlayFrom = { ms ->
                videoPlayer.seekTo(ms)
                videoPlayer.play()
                AccessibilityHelper.announceAction(view, "Playing from ${AccessibilityHelper.formatTimeSpoken(ms)}")
            },
            onMakeCaptions = { makeCaptions(false) },
            onTrySherpa = { makeCaptions(true) },
            sherpaHindiReady = sherpaHindiReady,
            sherpaHindiDownloading = sherpaHindiDownload != null,
            sherpaHindiRemoving = sherpaHindiRemoving,
            onCancelSherpaDownload = { sherpaHindiDownload?.cancel() },
            onRemoveSherpaPack = {
                if (!captionWorking && sherpaHindiDownload == null && !sherpaHindiRemoving) {
                    sherpaHindiRemoving = true
                    scope.launch {
                        try {
                            SherpaHindiCaptions.removeDownloadedPack(context)
                            sherpaHindiReady = false
                            captionStatus = "The downloaded Hindi model was removed. Your projects and captions are unchanged."
                            AccessibilityHelper.announceAction(view, captionStatus)
                        } catch (failure: Exception) {
                            if (failure is CancellationException) throw failure
                            captionStatus = failure.localizedMessage ?: "Could not remove the Hindi model."
                            AccessibilityHelper.announceAction(view, captionStatus)
                        } finally {
                            sherpaHindiRemoving = false
                        }
                    }
                }
            },
            onDownloadSherpa = {
                if (!captionWorking && !offlineLanguageChecking && sherpaHindiDownload == null && !sherpaHindiRemoving) {
                    captionStatus = "Downloading the optional Hindi model, about 141 megabytes."
                    AccessibilityHelper.announceAction(view, captionStatus)
                    sherpaHindiDownload = scope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
                        try {
                            val job = kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]
                            val mainThread = android.os.Handler(android.os.Looper.getMainLooper())
                            SherpaHindiCaptions.download(context) { percent ->
                                mainThread.post {
                                    if (job?.isActive != false && percent < 100) {
                                        captionStatus = "Hindi model download, $percent percent."
                                        if (percent in setOf(25, 50, 75)) AccessibilityHelper.announceAction(view, captionStatus)
                                    }
                                }
                            }
                            sherpaHindiReady = true
                            captionStatus = "Offline Hindi model ready. Use Try offline Hindi captions."
                            AccessibilityHelper.announceAction(view, captionStatus)
                        } catch (failure: Throwable) {
                            if (failure is CancellationException) {
                                captionStatus = "Hindi model download cancelled."
                                AccessibilityHelper.announceAction(view, captionStatus)
                                throw failure
                            }
                            captionStatus = failure.localizedMessage ?: "The offline Hindi model could not be downloaded."
                            StudioErrorReport.report(context, "Download offline Hindi caption model", failure, detail = captionStatus)
                            AccessibilityHelper.announceAction(view, captionStatus)
                        } finally {
                            sherpaHindiDownload = null
                        }
                    }
                    sherpaHindiDownload?.start()
                }
            }
        )
    }

    val voiceCard: @Composable () -> Unit = {
        VideoVoiceTypingPanel(
            voices = ttsVoices,
            selectedVoice = ttsVoice,
            hindiVoiceCount = ttsVoices.count {
                it.locale.substringBefore('-').equals("hi", ignoreCase = true)
            },
            onPreviewVoice = { voiceName ->
                val label = ttsVoices.firstOrNull { it.name == voiceName }?.label ?: voiceName
                ttsStatus = "Hearing $label."
                AccessibilityHelper.announceAction(view, ttsStatus)
                scope.launch {
                    try {
                        val sample = if (ttsText.isNotBlank()) {
                            ttsText.take(120)
                        } else {
                            "This is the voice. This is how your words will sound."
                        }
                        SpokenNarration.previewVoice(context, voiceName, sample)
                    } catch (t: Throwable) {
                        if (t is CancellationException) throw t
                        ttsStatus = t.localizedMessage ?: "That voice could not be heard."
                        AccessibilityHelper.announceAction(view, ttsStatus)
                    }
                }
            },
            onOpenVoiceSettings = {
                val opened = SpokenNarration.openTtsSettings(context)
                ttsStatus = if (opened) {
                    "Opened the phone's text to speech settings. Install a Hindi voice there, then come back and press Refresh voices."
                } else {
                    "This phone did not open its text to speech settings. Look for Text to speech in the phone's Settings."
                }
                AccessibilityHelper.announceAction(view, ttsStatus)
            },
            onSelectVoice = {
                ttsVoice = it
                SpokenNarration.rememberVoice(context, it)
            },
            rate = ttsRate,
            onRateChange = { ttsRate = it },
            pitch = ttsPitch,
            onPitchChange = { ttsPitch = it },
            text = ttsText,
            onTextChange = { ttsText = it },
            isWorking = ttsWorking,
            statusText = ttsStatus,
            onLoadVoices = {
                if (!ttsWorking) {
                    ttsWorking = true
                    ttsStatus = "Looking for voices on this phone."
                    AccessibilityHelper.announceAction(view, ttsStatus)
                    scope.launch {
                        try {
                            val found = SpokenNarration.listVoices(context)
                            ttsVoices = found
                            ttsStatus = if (found.isEmpty()) {
                                "This phone has no text to speech voices installed. Open the phone's text to speech settings to add one."
                            } else {
                                if (ttsVoice == null) ttsVoice = found.first().name
                                "${found.size} voices on this phone. ${found.first().label} is selected."
                            }
                            AccessibilityHelper.announceAction(view, ttsStatus)
                        } catch (t: Throwable) {
                            if (t is CancellationException) throw t
                            ttsStatus = t.localizedMessage ?: "The phone's text to speech engine could not be opened."
                            AccessibilityHelper.announceAction(view, ttsStatus)
                        } finally {
                            ttsWorking = false
                        }
                    }
                }
            },
            onSpeak = {
                if (!ttsWorking) {
                    ttsWorking = true
                    ttsStatus = "Speaking the words and writing them to a file."
                    AccessibilityHelper.announceAction(view, ttsStatus)
                    scope.launch {
                        try {
                            val clip = withContext(Dispatchers.IO) {
                                SpokenNarration.speakToClip(context, ttsText, ttsVoice, ttsRate, ttsPitch)
                            }
                            val segment = NarrationSegment(
                                id = java.util.UUID.randomUUID().toString(),
                                label = "Spoken ${draft.narrations.size + 1}",
                                startMs = playerPosMs,
                                pcmSamples = clip.pcm,
                                durationMs = clip.durationMs,
                                filePath = clip.filePath
                            )
                            draft = draft.copy(narrations = draft.narrations + segment, hasUnsavedChanges = true)
                            ttsStatus = "Added a spoken narration clip, ${clip.durationMs / 1000L} seconds, at ${AccessibilityHelper.formatTimeSpoken(playerPosMs)}."
                            AccessibilityHelper.announceAction(view, ttsStatus)
                        } catch (t: Throwable) {
                            if (t is CancellationException) throw t
                            ttsStatus = t.localizedMessage ?: "The words could not be spoken."
                            AccessibilityHelper.announceAction(view, ttsStatus)
                        } finally {
                            ttsWorking = false
                        }
                    }
                }
            }
        )
    }

    @Composable
    fun RenderMultiTrackPanel() {
        val invokeTimelineShortcut: ((VideoStudioFeatureButton) -> Unit)? = if (onOpenTimelineShortcut != null) {
            { targetFeature ->
                videoPlayer.pause()
                multiMusicPreview?.stopAll()
                onOpenTimelineShortcut(draft, targetFeature)
            }
        } else {
            null
        }
        VideoMultiTrackTimelinePanel(
            captionsSlot = { captionCard() },
            currentPositionMs = playerPosMs,
            durationMs = effectiveDurationMs,
            isPlaying = isPlaying,
            tracks = draft.timelineTracks,
            rippleEditEnabled = draft.rippleEditEnabled,
            selectedSpeed = draft.selectedSpeed,
            pitchCorrect = draft.pitchCorrect,
            showExtraControls = showTrimExtraControls,
            onUpdateTracks = { nextTracks ->
                draft = draft.copy(
                    timelineTracks = nextTracks,
                    audioOption = syncAudioOptionForUpdatedTracks(draft.audioOption, nextTracks),
                    hasUnsavedChanges = true
                )
            },
            onToggleRippleEdit = { draft = draft.copy(rippleEditEnabled = it) },
            onRippleDeleteRange = { s, e -> performRippleDelete(s, e) },
            onSeekTo = { videoPlayer.seekTo(it) },
            onTogglePlayPause = {
                if (isPlaying) videoPlayer.pause() else playForCaptionRun()
            },
            onJumpNextSpeech = { jumpNextSpeechOrSilence(seekSpeech = true) },
            onJumpNextSilence = { jumpNextSpeechOrSilence(seekSpeech = false) },
            onChangeSpeed = {
                if (requireTrackUnlocked(VideoTrackKind.VIDEO, "changing speed")) {
                    draft = draft.copy(selectedSpeed = it, hasUnsavedChanges = true)
                }
            },
            autoSaveLabel = autoSaveLabel,
            videoClips = draft.videoClips,
            onUpdateVideoClips = { next -> draft = draft.copy(videoClips = next, hasUnsavedChanges = true) },
            onRequestAddVideoClip = { showAddVideoClipPicker = true },
            onUpdateNarrations = { next ->
                draft = draft.copy(narrations = next, hasUnsavedChanges = true)
            },
            onUpdateMusicTracks = { next ->
                draft = draft.copy(musicTracks = next, hasUnsavedChanges = true)
            },
            onUpdateSoundEffects = { next ->
                draft = draft.copy(soundEffects = next, hasUnsavedChanges = true)
            },
            onTogglePitchCorrect = {
                if (requireTrackUnlocked(VideoTrackKind.VIDEO, "changing pitch lock")) {
                    draft = draft.copy(pitchCorrect = it)
                }
            },
            onOpenGuide = { guideTopic = FeatureGuideTopic.VIDEO_MULTI_TRACK_TIMELINE },
            queuedEditsCount = draft.queuedEdits.size,
            queuedEditsSummary = draft.queuedEdits.mapIndexed { idx, q -> "${idx + 1}. ${q.toolTitle} [${q.targetTrack.label}]: ${q.summary}" },
            appliedEditsReadyToExport = draft.appliedEditsReadyToExport,
            onOpenToolShortcut = invokeTimelineShortcut,
            onApplyAllQueued = {
                val pendingSnapshot = draft
                val report = pendingSnapshot.applyAllQueuedVideoEditsWithReport()
                val applied = report.session
                draft = applied
                if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.SUCCESS)
                if (onApplyAllQueuedEdits != null) {
                    onApplyAllQueuedEdits(applied)
                } else {
                    onApplyEdits?.invoke(applied)
                }
                val skippedSuffix = if (report.skippedLockedTracks.isNotEmpty()) {
                    " Skipped locked track(s): ${report.skippedLockedTracks.joinToString { it.label }}."
                } else {
                    ""
                }
                val msg = "Applied ${report.appliedCount} queued edit${if (report.appliedCount == 1) "" else "s"}. Ready to export.$skippedSuffix"
                AccessibilityHelper.announceAction(view, message = msg)
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            },
            onExportWithQuality = {
                val committed = if (draft.queuedEdits.isNotEmpty()) {
                    draft.applyAllQueuedVideoEditsWithReport().session
                } else {
                    draft.copy(hasUnsavedChanges = true)
                }
                draft = committed
                AccessibilityHelper.announceAction(view, message = "Showing video export quality selection")
                if (onRequestQualityExport != null) {
                    onRequestQualityExport(committed)
                } else {
                    localExportedFile = null
                    localExportProgress = 0f
                    showLocalQualityExportDialog = true
                }
            },
            trimStartMs = draft.trimStartMs,
            trimEndMs = draft.trimEndMs,
            cutSegments = draft.cutSegments,
            narrations = draft.narrations,
            musicTracks = draft.musicTracks,
            soundEffects = draft.soundEffects,
            bookmarks = draft.bookmarks,
            chapterMarkers = draft.chapterMarkers
        )
    }

    @Composable
    fun RenderBookmarksChaptersPanel() {
        VideoBookmarksChaptersPanel(
            currentPositionMs = playerPosMs,
            durationMs = effectiveDurationMs,
            bookmarks = draft.bookmarks,
            chapterMarkers = draft.chapterMarkers,
            onUpdateBookmarks = { draft = draft.copy(bookmarks = it, hasUnsavedChanges = true) },
            onUpdateChapters = { draft = draft.copy(chapterMarkers = it, hasUnsavedChanges = true) },
            onSeekTo = { videoPlayer.seekTo(it) },
            onOpenGuide = { guideTopic = FeatureGuideTopic.VIDEO_BOOKMARKS_CHAPTERS },
            isPlaying = isPlaying,
            onTogglePlayPause = {
                if (isPlaying) {
                    videoPlayer.pause()
                    AccessibilityHelper.announceAction(
                        view,
                        context,
                        "Paused at ${AccessibilityHelper.formatTimeSpoken(playerPosMs)}"
                    )
                } else {
                    videoPlayer.play()
                    AccessibilityHelper.announceAction(
                        view,
                        context,
                        "Playing video from ${AccessibilityHelper.formatTimeSpoken(playerPosMs)}"
                    )
                }
            }
        )
    }

    @Composable
    fun RenderKeyframesTransitionsPanel() {
        VideoKeyframesTransitionsPanel(
            currentPositionMs = playerPosMs,
            durationMs = effectiveDurationMs,
            keyframes = draft.keyframes,
            transitionSpec = draft.transitionSpec,
            onUpdateKeyframes = { draft = draft.copy(keyframes = it, hasUnsavedChanges = true) },
            onUpdateTransitionSpec = { draft = draft.copy(transitionSpec = it, hasUnsavedChanges = true) },
            onSeekTo = { videoPlayer.seekTo(it) },
            onOpenGuide = { guideTopic = FeatureGuideTopic.VIDEO_KEYFRAMES_TRANSITIONS }
        )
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
                val videoBusyLabel = if (busyMessage.isNotBlank()) busyMessage else "Working"
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics {
                            liveRegion = LiveRegionMode.Polite
                            contentDescription = videoBusyLabel
                        }
                ) {
                    LinearProgressIndicator(progress = { progress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                    if (busyMessage.isNotBlank()) {
                        Text(busyMessage, style = MaterialTheme.typography.bodySmall)
                    }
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
                        .heightIn(min = 48.dp)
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
                val focusedTargetTrack = initialFeature?.targetTrack()
                if (focusedTargetTrack != null &&
                    initialFeature != VideoStudioFeatureButton.MULTI_TRACK_TIMELINE &&
                    draft.timelineTracks.isTrackLocked(focusedTargetTrack)
                ) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("card_locked_track_notice"),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${focusedTargetTrack.label} is Locked on your Timeline. Unlock it to modify.",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            OutlinedButton(
                                onClick = {
                                    draft = draft.copy(
                                        timelineTracks = draft.timelineTracks.map { t ->
                                            if (t.kind == focusedTargetTrack) t.copy(isLocked = false) else t
                                        },
                                        hasUnsavedChanges = true
                                    )
                                    AccessibilityHelper.announceAction(view, message = "Unlocked ${focusedTargetTrack.label}")
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_unlock_target_track")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = "Unlock ${focusedTargetTrack.label} for editing"
                                    }
                            ) {
                                Text("Unlock", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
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
                                    if (requireTrackUnlocked(VideoTrackKind.VIDEO, "updating trim range")) {
                                        draft = draft.copy(trimStartMs = s, trimEndMs = e, streamCopyTrim = sc)
                                    }
                                },
                                onPlaySelection = { s, e -> videoPlayer.play(startMs = s, endLimitMs = e) },
                                onSaveSelectionAsFile = {
                                    val source = draft.sourceUri
                                    val start = draft.trimStartMs.coerceAtLeast(0L)
                                    val end = draft.trimEndMs.coerceAtMost(effectiveDurationMs.coerceAtLeast(0L))
                                    if (source == null) {
                                        AccessibilityHelper.announceAction(
                                            view,
                                            "Open a video first, then save a selection from it."
                                        )
                                    } else if (end <= start) {
                                        AccessibilityHelper.announceAction(
                                            view,
                                            "Nothing to save. Set Start and Finish around the part you want."
                                        )
                                    } else {
                                        scope.launch {
                                            try {
                                                val stamp = java.text.SimpleDateFormat(
                                                    "yyyyMMdd_HHmmss",
                                                    java.util.Locale.US
                                                ).format(java.util.Date())
                                                val base = draft.title.ifBlank { "Video" }.replace(' ', '_')
                                                val outName = base + "_selection_" + stamp + ".mp4"
                                                val file = toolkit.exportStreamCopyRanges(
                                                    sourceUri = source,
                                                    keepRangesMs = listOf(
                                                        com.example.video.VideoCutSegment(
                                                            startMs = start,
                                                            endMs = end
                                                        )
                                                    ),
                                                    outputFileName = outName,
                                                    onProgress = { }
                                                )
                                                mediaRepository.refreshExports()
                                                AccessibilityHelper.announceAction(
                                                    view,
                                                    "Saved the selection as " + file.name + " in " +
                                                        (file.parentFile?.name ?: "the export folder") + "."
                                                )
                                            } catch (t: Throwable) {
                                                if (t is kotlinx.coroutines.CancellationException) throw t
                                                StudioErrorReport.report(
                                                    context,
                                                    "Video save selection as new file",
                                                    t,
                                                    detail = "Writing the trimmed range to a new video file."
                                                )
                                                AccessibilityHelper.announceAction(
                                                    view,
                                                    "The selection could not be saved. Copy Error copies the details."
                                                )
                                            }
                                        }
                                    }
                                },
                                currentPositionMsProvider = { videoPlayer.currentPositionMs.value },
                                onScrubPreview = { pos -> videoPlayer.scrubPreviewAt(pos, 110L) },
                                showTrimExtraControls = showTrimExtraControls
                            )
                        }
                    }
                    VideoStudioFeatureButton.MULTI_TRIM -> {
                        SectionToolCard("Video Multi trim", "Collect multiple highlight clips", isHighContrast, modifier = Modifier.testTag("section_video_multi_trim")) {
                            VideoMultiTrimPanel(
                                durationMs = effectiveDurationMs,
                                currentPositionMs = playerPosMs,
                                multiTrimClips = draft.multiTrimClips,
                                onUpdateMultiTrimClips = {
                                    if (requireTrackUnlocked(VideoTrackKind.VIDEO, "updating highlight clips")) {
                                        draft = draft.copy(multiTrimClips = it)
                                    }
                                },
                                onPlaySelection = { s, e -> videoPlayer.play(startMs = s, endLimitMs = e) },
                                currentPositionMsProvider = { videoPlayer.currentPositionMs.value },
                                onScrubPreview = { pos -> videoPlayer.scrubPreviewAt(pos, 110L) },
                                streamCopyTrim = draft.streamCopyTrim,
                                onToggleStreamCopyTrim = { draft = draft.copy(streamCopyTrim = it) },
                                showTrimExtraControls = showTrimExtraControls
                            )
                        }
                    }
                    VideoStudioFeatureButton.DELETE_PART -> {
                        SectionToolCard("Video Delete part", "Remove one unwanted middle section", isHighContrast, modifier = Modifier.testTag("section_video_delete_part")) {
                            VideoDeletePartPanel(
                                durationMs = effectiveDurationMs,
                                currentPositionMs = playerPosMs,
                                cutSegments = draft.cutSegments,
                                onUpdateCutSegments = {
                                    if (requireTrackUnlocked(VideoTrackKind.VIDEO, "editing cut sections")) {
                                        draft = draft.copy(cutSegments = it)
                                    }
                                },
                                onPlaySelection = { s, e -> videoPlayer.play(startMs = s, endLimitMs = e) },
                                currentPositionMsProvider = { videoPlayer.currentPositionMs.value },
                                onScrubPreview = { pos -> videoPlayer.scrubPreviewAt(pos, 110L) },
                                streamCopyTrim = draft.streamCopyTrim,
                                onToggleStreamCopyTrim = { draft = draft.copy(streamCopyTrim = it) },
                                showTrimExtraControls = showTrimExtraControls
                            )
                        }
                    }
                    VideoStudioFeatureButton.MULTI_DELETE -> {
                        SectionToolCard("Video Multi delete", "Remove multiple unwanted sections", isHighContrast, modifier = Modifier.testTag("section_video_multi_delete")) {
                            VideoMultiDeletePanel(
                                durationMs = effectiveDurationMs,
                                currentPositionMs = playerPosMs,
                                cutSegments = draft.cutSegments,
                                onUpdateCutSegments = {
                                    if (requireTrackUnlocked(VideoTrackKind.VIDEO, "editing deleted sections")) {
                                        draft = draft.copy(cutSegments = it)
                                    }
                                },
                                onPlaySelection = { s, e -> videoPlayer.play(startMs = s, endLimitMs = e) },
                                currentPositionMsProvider = { videoPlayer.currentPositionMs.value },
                                onScrubPreview = { pos -> videoPlayer.scrubPreviewAt(pos, 110L) },
                                streamCopyTrim = draft.streamCopyTrim,
                                onToggleStreamCopyTrim = { draft = draft.copy(streamCopyTrim = it) },
                                showTrimExtraControls = showTrimExtraControls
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
                                onUpdateSplitPoints = {
                                    if (requireTrackUnlocked(VideoTrackKind.VIDEO, "updating split points")) {
                                        draft = draft.copy(splitPointsMs = it)
                                    }
                                },
                                onPlayFrom = { pt -> videoPlayer.play(startMs = pt, endLimitMs = effectiveDurationMs) },
                                currentPositionMsProvider = { videoPlayer.currentPositionMs.value },
                                onScrubPreview = { pos -> videoPlayer.scrubPreviewAt(pos, 110L) },
                                showTrimExtraControls = showTrimExtraControls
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
                                onPlaySelection = { s, e ->
                                    val src = draft.sourceUri
                                    if (src != null && !videoPlayer.hasLoadedSource()) {
                                        videoPlayer.loadUri(src, autoPlay = false)
                                    }
                                    videoPlayer.play(startMs = s, endLimitMs = e)
                                },
                                currentPositionMsProvider = { videoPlayer.currentPositionMs.value },
                                onScrubPreview = { pos -> videoPlayer.scrubPreviewAt(pos, 110L) },
                                isPlayingPreview = isPlaying,
                                onStopPreview = { videoPlayer.pause() },
                                onPlayRangeSequence = { ranges ->
                                    val src = draft.sourceUri
                                    if (src != null && !videoPlayer.hasLoadedSource()) {
                                        videoPlayer.loadUri(src, autoPlay = false)
                                    }
                                    videoPlayer.playRangeSequence(ranges)
                                },
                                showTrimExtraControls = showTrimExtraControls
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
                            onReplayFromStart = { videoPlayer.play(startMs = draft.trimStartMs, endLimitMs = draft.trimEndMs) },
                            onAddCutSegment = { s, e ->
                                draft = draft.copy(cutSegments = draft.cutSegments + com.example.video.VideoCutSegment(startMs = s, endMs = e))
                            },
                            onRemoveCutSegment = { id -> draft = draft.copy(cutSegments = draft.cutSegments.filterNot { it.id == id }) },
                            onClearCutSegments = { draft = draft.copy(cutSegments = emptyList()) },
                            currentPositionMsProvider = { videoPlayer.currentPositionMs.value }
                        )
                    }
                    VideoStudioFeatureButton.CAPTIONS -> {
                        captionCard()
                    }
                    VideoStudioFeatureButton.TEXT_TO_SPEECH -> {
                        voiceCard()
                    }
                    VideoStudioFeatureButton.MULTI_TRACK_TIMELINE -> {
                        RenderMultiTrackPanel()
                    }
                    VideoStudioFeatureButton.BOOKMARKS_CHAPTERS -> {
                        RenderBookmarksChaptersPanel()
                    }
                    VideoStudioFeatureButton.KEYFRAMES_TRANSITIONS -> {
                        RenderKeyframesTransitionsPanel()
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
                                        val clipsToMerge = (listOfNotNull(draft.sourceUri) + draft.mergeClipUris).distinct()
                                        if (clipsToMerge.size < 2) {
                                            Toast.makeText(context, "Select at least 2 clips to merge", Toast.LENGTH_SHORT).show()
                                        } else if (!isBusy) {
                                            isBusy = true
                                            busyMessage = "Merging ${clipsToMerge.size} clips..."
                                            scope.launch {
                                                try {
                                                    val mergedFile = toolkit.mergeVideoClips(
                                                        clipUris = clipsToMerge,
                                                        outputFileName = "${draft.baseFileName ?: "Merged"}_${System.currentTimeMillis()}",
                                                        onProgress = { p -> progress = p }
                                                    )
                                                    val mergedUri = Uri.fromFile(mergedFile)
                                                    val meta = withContext(Dispatchers.IO) { toolkit.inspectDetailedMetadata(mergedUri) }
                                                    val dur = meta.durationMs.coerceAtLeast(1000L)
                                                    draft = draft.copy(
                                                        sourceUri = mergedUri,
                                                        durationMs = dur,
                                                        metadata = meta,
                                                        trimStartMs = 0L,
                                                        trimEndMs = dur,
                                                        hasUnsavedChanges = true
                                                    )
                                                    videoPlayer.loadUri(mergedUri, autoPlay = false)
                                                    mediaRepository.refreshExports()
                                                    if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.SUCCESS)
                                                    Toast.makeText(context, "Merged ${clipsToMerge.size} clips into ${mergedFile.name}", Toast.LENGTH_SHORT).show()
                                                } catch (t: Throwable) {
                                                    if (t is CancellationException) throw t
                                                    Toast.makeText(context, t.localizedMessage ?: "Merge failed", Toast.LENGTH_LONG).show()
                                                } finally {
                                                    isBusy = false
                                                    busyMessage = ""
                                                }
                                            }
                                        }
                                    },
                                    slideshowImages = draft.slideshowImages,
                                    slideshowSecPerSlide = draft.slideshowSecPerSlide,
                                    slideshowMusicUri = draft.slideshowMusicUri,
                                    onPickSlideshowImages = { draft = draft.copy(slideshowImages = draft.slideshowImages + it) },
                                    onChangeSlideshowSec = { draft = draft.copy(slideshowSecPerSlide = it) },
                                    onPickSlideshowMusic = { draft = draft.copy(slideshowMusicUri = it) },
                                    onCreateSlideshow = {
                                        if (draft.slideshowImages.isEmpty()) {
                                            Toast.makeText(context, "Pick at least one photo for slideshow", Toast.LENGTH_SHORT).show()
                                        } else if (!isBusy) {
                                            isBusy = true
                                            busyMessage = "Rendering slideshow MP4..."
                                            scope.launch {
                                                try {
                                                    val slideFile = toolkit.createSlideshowVideo(
                                                        imageUris = draft.slideshowImages,
                                                        secPerSlide = draft.slideshowSecPerSlide,
                                                        musicUri = draft.slideshowMusicUri,
                                                        outputBaseName = "${draft.baseFileName ?: "Slideshow"}_${System.currentTimeMillis()}",
                                                        onProgress = { p -> progress = p }
                                                    )
                                                    val slideUri = Uri.fromFile(slideFile)
                                                    val meta = withContext(Dispatchers.IO) { toolkit.inspectDetailedMetadata(slideUri) }
                                                    val dur = meta.durationMs.coerceAtLeast(1000L)
                                                    draft = draft.copy(
                                                        sourceUri = slideUri,
                                                        durationMs = dur,
                                                        metadata = meta,
                                                        trimStartMs = 0L,
                                                        trimEndMs = dur,
                                                        hasUnsavedChanges = true
                                                    )
                                                    videoPlayer.loadUri(slideUri, autoPlay = false)
                                                    mediaRepository.refreshExports()
                                                    Toast.makeText(context, "Slideshow saved: ${slideFile.name}", Toast.LENGTH_SHORT).show()
                                                } catch (t: Throwable) {
                                                    if (t is CancellationException) throw t
                                                    Toast.makeText(context, t.localizedMessage ?: "Slideshow render failed", Toast.LENGTH_LONG).show()
                                                } finally {
                                                    isBusy = false
                                                    busyMessage = ""
                                                }
                                            }
                                        }
                                    },
                                    onCreateBlankClip = {
                                        if (!isBusy) {
                                            isBusy = true
                                            busyMessage = "Creating 5s blank video clip..."
                                            scope.launch {
                                                try {
                                                    val blankFile = toolkit.generateBlankVideoClip(durationSec = 5)
                                                    val blankUri = Uri.fromFile(blankFile)
                                                    val meta = withContext(Dispatchers.IO) { toolkit.inspectDetailedMetadata(blankUri) }
                                                    val dur = meta.durationMs.coerceAtLeast(5000L)
                                                    draft = draft.copy(
                                                        sourceUri = blankUri,
                                                        durationMs = dur,
                                                        metadata = meta,
                                                        trimStartMs = 0L,
                                                        trimEndMs = dur,
                                                        hasUnsavedChanges = true
                                                    )
                                                    videoPlayer.loadUri(blankUri, autoPlay = false)
                                                    Toast.makeText(context, "5s blank video canvas ready", Toast.LENGTH_SHORT).show()
                                                } catch (t: Throwable) {
                                                    if (t is CancellationException) throw t
                                                    Toast.makeText(context, t.localizedMessage ?: "Could not generate blank clip", Toast.LENGTH_LONG).show()
                                                } finally {
                                                    isBusy = false
                                                    busyMessage = ""
                                                }
                                            }
                                        }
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
                                    onExportSnapshots = {
                                        val src = draft.sourceUri
                                        if (src == null || draft.snapshots.isEmpty()) {
                                            Toast.makeText(context, "Capture at least one glimpse first", Toast.LENGTH_SHORT).show()
                                        } else if (!isBusy) {
                                            isBusy = true
                                            busyMessage = "Exporting ${draft.snapshots.size} glimpses..."
                                            scope.launch {
                                                try {
                                                    val list = draft.snapshots.toList()
                                                    list.forEachIndexed { idx, snap ->
                                                        toolkit.exportStreamCopyRanges(
                                                            sourceUri = src,
                                                            keepRangesMs = listOf(VideoCutSegment(startMs = snap.startMs, endMs = snap.endMs)),
                                                            outputFileName = "${draft.baseFileName ?: "Glimpse"}_${idx + 1}",
                                                            formatOption = draft.outputFormat,
                                                            onProgress = { p -> progress = (idx + p) / list.size.toFloat() }
                                                        )
                                                    }
                                                    mediaRepository.refreshExports()
                                                    Toast.makeText(context, "Exported ${list.size} glimpses cleanly", Toast.LENGTH_SHORT).show()
                                                } catch (t: Throwable) {
                                                    if (t is CancellationException) throw t
                                                    Toast.makeText(context, t.localizedMessage ?: "Glimpse export failed", Toast.LENGTH_LONG).show()
                                                } finally {
                                                    isBusy = false
                                                    busyMessage = ""
                                                }
                                            }
                                        }
                                    },
                                    videoFileName = draft.title,
                                    videoMetadata = draft.metadata,
                                    isPlaying = isPlaying,
                                    onPlayPause = { if (isPlaying) videoPlayer.pause() else videoPlayer.play() },
                                    onSeekTo = { videoPlayer.seekTo(it) },
                                    onReplayFromStart = { videoPlayer.play(startMs = 0L) },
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
                                    onPlayRange = { s, e ->
                                        val src = draft.sourceUri
                                        if (src != null && !videoPlayer.hasLoadedSource()) {
                                            videoPlayer.loadUri(src, autoPlay = false)
                                        }
                                        videoPlayer.play(startMs = s, endLimitMs = e)
                                    },
                                    onPlayRangeSequence = { ranges ->
                                        val src = draft.sourceUri
                                        if (src != null && !videoPlayer.hasLoadedSource()) {
                                            videoPlayer.loadUri(src, autoPlay = false)
                                        }
                                        videoPlayer.playRangeSequence(ranges)
                                    },
                                    showSectionFeatureButtons = !isSingleDirect,
                                    onScrubPreview = { pos -> videoPlayer.scrubPreviewAt(pos, 110L) },
                                    multiTrackContent = { RenderMultiTrackPanel() },
                                    bookmarksChaptersContent = { RenderBookmarksChaptersPanel() }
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
                                        if (!requireTrackUnlocked(VideoTrackKind.NARRATION, "recording or modifying narration")) {
                                            if (isRecording) recorder.stopRecording()
                                            return@VideoAudioMusicPanel
                                        }
                                        if (isRecording) {
                                            val rec = recorder.stopRecording()
                                            if (rec != null && rec.isNotEmpty()) {
                                                val durMs = ((rec.size.toDouble() / recorder.sampleRate) * 1000.0).toLong()
                                                val newId = java.util.UUID.randomUUID().toString()
                                                val savedPath = runCatching {
                                                    val dir = java.io.File(context.filesDir, "narrations")
                                                    if (!dir.exists()) dir.mkdirs()
                                                    val target = java.io.File(dir, newId + ".wav")
                                                    com.example.audio.WavAudioProcessor(context).writeWavFile(
                                                        file = target,
                                                        pcm = rec,
                                                        sampleRate = recorder.sampleRate,
                                                        channels = 1,
                                                        bitDepth = 16
                                                    )
                                                    target.absolutePath
                                                }.getOrNull()
                                                val seg = NarrationSegment(
                                                    id = newId,
                                                    label = "Narration ${draft.narrations.size + 1}",
                                                    startMs = playerPosMs,
                                                    pcmSamples = rec,
                                                    durationMs = durMs,
                                                    filePath = savedPath
                                                )
                                                draft = draft.copy(narrations = draft.narrations + seg)
                                                if (savedPath == null) {
                                                    Toast.makeText(
                                                        context,
                                                        "This narration works now but will not be saved with the project.",
                                                        Toast.LENGTH_LONG
                                                    ).show()
                                                }
                                            }
                                        } else {
                                            recorder.startRecording(onSuccess = {}, onError = { msg ->
                                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                            })
                                        }
                                    },
                                    onDeleteNarration = { id ->
                                        if (requireTrackUnlocked(VideoTrackKind.NARRATION, "deleting narration")) {
                                            draft = draft.copy(narrations = draft.narrations.filterNot { it.id == id })
                                        }
                                    },
                                    musicTracks = draft.musicTracks,
                                    smartDucking = draft.smartDucking,
                                    onAddMusicTrack = { uri ->
                                        if (requireTrackUnlocked(VideoTrackKind.MUSIC, "adding background music")) {
                                            val (title, dur) = MultiMusicPreviewController.inspectMusicTrackInfo(context, uri, "Music Track")
                                            val track = com.example.video.MusicLayerTrack(
                                                title = title,
                                                uri = uri,
                                                startMs = playerPosMs.coerceIn(0L, effectiveDurationMs.coerceAtLeast(0L)),
                                                loop = draft.defaultLoopMusicTracks,
                                                durationMs = dur
                                            )
                                            draft = draft.copy(musicTracks = draft.musicTracks + track)
                                        }
                                    },
                                    onUpdateMusicVolume = { id, vol ->
                                        if (requireTrackUnlocked(VideoTrackKind.MUSIC, "changing music volume")) {
                                            draft = draft.copy(musicTracks = draft.musicTracks.map { if (it.id == id) it.copy(volume = vol) else it })
                                        }
                                    },
                                    onRemoveMusicTrack = { id ->
                                        if (requireTrackUnlocked(VideoTrackKind.MUSIC, "removing background music")) {
                                            draft = draft.copy(musicTracks = draft.musicTracks.filterNot { it.id == id })
                                        }
                                    },
                                    onToggleSmartDucking = {
                                        if (requireTrackUnlocked(VideoTrackKind.MUSIC, "changing auto-ducking")) {
                                            draft = draft.copy(smartDucking = it)
                                        }
                                    },
                                    soundEffects = draft.soundEffects,
                                    onAddSoundEffect = { preset, customUri, durMs, freeze ->
                                        if (requireTrackUnlocked(VideoTrackKind.SFX, "adding sound effects")) {
                                            val sfx = SoundEffectOverlay(
                                                name = preset.displayName,
                                                preset = preset,
                                                customUri = customUri,
                                                timestampMs = playerPosMs,
                                                durationMs = durMs,
                                                freezeFrameAtTimestamp = freeze
                                            )
                                            draft = draft.copy(soundEffects = draft.soundEffects + sfx)
                                        }
                                    },
                                    onRemoveSoundEffect = { id ->
                                        if (requireTrackUnlocked(VideoTrackKind.SFX, "removing sound effects")) {
                                            draft = draft.copy(soundEffects = draft.soundEffects.filterNot { it.id == id })
                                        }
                                    },
                                    audioOption = draft.audioOption,
                                    replacedAudioUri = draft.replacedAudioUri,
                                    audioVolume = draft.audioVolume,
                                    onSelectAudioOption = { opt ->
                                        if (requireTrackUnlocked(VideoTrackKind.ORIGINAL_AUDIO, "changing original audio mode")) {
                                            draft = draft.copy(
                                                audioOption = opt,
                                                timelineTracks = syncTracksForAudioOption(draft.timelineTracks, opt)
                                            )
                                        }
                                    },
                                    onPickReplacementAudio = {
                                        if (requireTrackUnlocked(VideoTrackKind.ORIGINAL_AUDIO, "replacing original audio")) {
                                            draft = draft.copy(replacedAudioUri = it)
                                        }
                                    },
                                    onChangeAudioVolume = {
                                        if (requireTrackUnlocked(VideoTrackKind.ORIGINAL_AUDIO, "changing original audio volume")) {
                                            draft = draft.copy(audioVolume = it)
                                        }
                                    },
                                    noiseReduceEnabled = draft.noiseReduceEnabled,
                                    noiseReduceStrength = draft.noiseReduceStrength,
                                    onToggleNoiseReduce = {
                                        if (requireTrackUnlocked(VideoTrackKind.ORIGINAL_AUDIO, "toggling noise reduction")) {
                                            draft = draft.copy(noiseReduceEnabled = it)
                                        }
                                    },
                                    onChangeNoiseReduceStrength = {
                                        if (requireTrackUnlocked(VideoTrackKind.ORIGINAL_AUDIO, "adjusting noise reduction")) {
                                            draft = draft.copy(noiseReduceStrength = it)
                                        }
                                    },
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
                                    onToggleDefaultLoopNewTracks = { loopOn ->
                                        draft = draft.copy(
                                            defaultLoopMusicTracks = loopOn,
                                            musicTracks = draft.musicTracks.map { it.copy(loop = loopOn) }
                                        )
                                    },
                                    loopReplacedAudio = draft.loopReplacedAudio,
                                    onToggleLoopReplacedAudio = { draft = draft.copy(loopReplacedAudio = it, hasUnsavedChanges = true) },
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

                            VideoFeatureTool.CAPTIONS -> {
                                captionCard()
                            }
                            VideoFeatureTool.TRANSCRIPT -> {
                                transcriptCard()
                            }
                            VideoFeatureTool.AUTO_DUCK -> {
                                autoDuckCard()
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
                                    videoOverlay = draft.videoOverlay,
                                    onPickOverlayVideo = { uri ->
                                        draft = draft.copy(videoOverlay = draft.videoOverlay.copy(uri = uri, displayName = uri.lastPathSegment ?: "Video"))
                                    },
                                    onUpdateVideoOverlay = { draft = draft.copy(videoOverlay = it) },
                                    subtitleCues = draft.subtitleCues,
                                    onImportSubtitleFile = { uri ->
                                        scope.launch {
                                            try {
                                                val rawText = withContext(Dispatchers.IO) {
                                                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                                                }
                                                val parsed = parseSrtOrVttSubtitles(rawText)
                                                if (parsed.isNotEmpty()) {
                                                    draft = draft.copy(subtitleCues = parsed, hasUnsavedChanges = true)
                                                    val msg = "Loaded ${parsed.size} subtitle cues"
                                                    AccessibilityHelper.announceAction(view, message = msg)
                                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                                } else {
                                                    Toast.makeText(context, "No valid SRT or VTT cues found in file", Toast.LENGTH_LONG).show()
                                                }
                                            } catch (t: Throwable) {
                                                if (t is CancellationException) throw t
                                                Toast.makeText(context, "Could not read subtitle file: ${t.localizedMessage ?: "Unsupported file"}", Toast.LENGTH_LONG).show()
                                            }
                                        }
                                    },
                                    onLoadInlineSrtText = { rawSrt ->
                                        val parsed = parseSrtOrVttSubtitles(rawSrt)
                                        if (parsed.isNotEmpty()) {
                                            draft = draft.copy(subtitleCues = parsed, hasUnsavedChanges = true)
                                            val msg = "Loaded ${parsed.size} subtitle cues"
                                            AccessibilityHelper.announceAction(view, message = msg)
                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                        } else {
                                            Toast.makeText(context, "No valid SRT or VTT timestamps found", Toast.LENGTH_LONG).show()
                                        }
                                    },
                                    onClearSubtitles = { draft = draft.copy(subtitleCues = emptyList()) },
                                    selectedFilter = draft.selectedFilter,
                                    brightness = draft.brightness,
                                    contrast = draft.contrast,
                                    saturation = draft.saturation,
                                    onBrightnessChange = {
                                        if (requireTrackUnlocked(VideoTrackKind.VIDEO, "changing brightness")) {
                                            draft = draft.copy(brightness = it, hasUnsavedChanges = true)
                                        }
                                    },
                                    onContrastChange = {
                                        if (requireTrackUnlocked(VideoTrackKind.VIDEO, "changing contrast")) {
                                            draft = draft.copy(contrast = it, hasUnsavedChanges = true)
                                        }
                                    },
                                    onSaturationChange = {
                                        if (requireTrackUnlocked(VideoTrackKind.VIDEO, "changing saturation")) {
                                            draft = draft.copy(saturation = it, hasUnsavedChanges = true)
                                        }
                                    },
                                    selectedVfx = draft.selectedVfx,
                                    onSelectFilter = {
                                        if (requireTrackUnlocked(VideoTrackKind.VIDEO, "applying color filters")) {
                                            draft = draft.copy(selectedFilter = it)
                                        }
                                    },
                                    onSelectVfx = {
                                        if (requireTrackUnlocked(VideoTrackKind.VIDEO, "applying visual effects")) {
                                            draft = draft.copy(selectedVfx = it)
                                        }
                                    },
                                    initialFocusedFeature = initialFeature,
                                    showSectionFeatureButtons = !isSingleDirect,
                                    keyframesTransitionsContent = { RenderKeyframesTransitionsPanel() }
                                )
                            }

                            VideoFeatureTool.TRANSFORM_SPEED -> {
                                VideoTransformPanel(
                                    selectedSpeed = draft.selectedSpeed,
                                    pitchCorrect = draft.pitchCorrect,
                                    onChangeSpeed = {
                                        if (requireTrackUnlocked(VideoTrackKind.VIDEO, "changing video speed")) {
                                            draft = draft.copy(selectedSpeed = it)
                                        }
                                    },
                                    onTogglePitchCorrect = {
                                        if (requireTrackUnlocked(VideoTrackKind.VIDEO, "toggling pitch lock")) {
                                            draft = draft.copy(pitchCorrect = it)
                                        }
                                    },
                                    speedRampStart = draft.speedRampStart,
                                    speedRampEnd = draft.speedRampEnd,
                                    onChangeSpeedRampStart = { draft = draft.copy(speedRampStart = it) },
                                    onChangeSpeedRampEnd = { draft = draft.copy(speedRampEnd = it) },
                                    stabilization = draft.stabilization,
                                    onSelectStabilization = { draft = draft.copy(stabilization = it) },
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

                            VideoFeatureTool.STUDIO_VOICE -> {
                                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                    VideoVoiceChainCard(
                                        applied = draft.voiceChainEnabled,
                                        settings = draft.voiceSettings,
                                        onApply = {
                                            if (requireTrackUnlocked(VideoTrackKind.ORIGINAL_AUDIO, "applying the voice chain")) {
                                                draft = draft.copy(voiceChainEnabled = true)
                                            }
                                        },
                                        onRemove = {
                                            if (requireTrackUnlocked(VideoTrackKind.ORIGINAL_AUDIO, "removing the voice chain")) {
                                                draft = draft.copy(voiceChainEnabled = false)
                                            }
                                        },
                                        onChange = { next ->
                                            draft = draft.copy(voiceSettings = next)
                                        }
                                    )
                                    Text(
                                        text = "The chain runs when the video is exported, on the finished mix. " +
                                            "Export is where the file is written, and the loudness target there " +
                                            "wins when it is set.",
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.testTag("txt_video_studio_voice_export_note")
                                    )
                                }
                            }

                            VideoFeatureTool.CLEAN_AUDIO -> {
                                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                    VideoCleanAudioCard(
                                        applied = draft.cleanAudioApplied,
                                        onApply = {
                                            if (requireTrackUnlocked(VideoTrackKind.ORIGINAL_AUDIO, "applying Clean Audio in One Click")) {
                                                draft = draft.copy(cleanAudioApplied = true)
                                            }
                                        },
                                        onRemove = {
                                            if (requireTrackUnlocked(VideoTrackKind.ORIGINAL_AUDIO, "removing Clean Audio in One Click")) {
                                                draft = draft.copy(cleanAudioApplied = false)
                                            }
                                        }
                                    )
                                }
                            }

                            VideoFeatureTool.AUDIO_TOOLS -> {
                                VideoAudioProcessorsPanel(
                                    settings = draft.audioTools,
                                    onChange = { next ->
                                        if (requireTrackUnlocked(VideoTrackKind.ORIGINAL_AUDIO, "changing the video audio processors")) {
                                            draft = draft.copy(audioTools = next)
                                        }
                                    },
                                    levelStatus = videoAudioLevelStatus,
                                    isMeasuring = isMeasuringVideoAudio,
                                    onMeasureLevels = {
                                        val src = draft.sourceUri
                                        if (src == null) {
                                            videoAudioLevelStatus = "Choose a video first, then measure its levels."
                                            AccessibilityHelper.announceAction(view, videoAudioLevelStatus)
                                        } else if (isMeasuringVideoAudio) {
                                            AccessibilityHelper.announceAction(view, "The levels are already being measured.")
                                        } else {
                                            isMeasuringVideoAudio = true
                                            videoAudioLevelStatus = "Measuring the video's sound before and after the processors."
                                            AccessibilityHelper.announceAction(view, videoAudioLevelStatus)
                                            scope.launch {
                                                try {
                                                    val decoded = withContext(Dispatchers.IO) {
                                                        com.example.video.VideoAudioMixer(context).decodeUriToPcm(src)
                                                    }
                                                    if (decoded.isEmpty()) {
                                                        videoAudioLevelStatus = "This video has no sound to measure."
                                                    } else {
                                                        val rate = com.example.audio.StudioAudioProcessor.SAMPLE_RATE
                                                        // Ten minutes is the most that is measured, so a long
                                                        // recording does not hold the screen.
                                                        val cap = rate * 600
                                                        val whole = decoded.size <= cap
                                                        val slice = if (whole) decoded else decoded.copyOfRange(0, cap)
                                                        val settingsNow = draft.audioTools
                                                        val stylePreset = com.example.audio.AudioEffectPresetsCatalog.groups
                                                            .flatMap { it.presets }
                                                            .firstOrNull { it.id == settingsNow.voiceStyleId }
                                                        val report = withContext(Dispatchers.Default) {
                                                            var styleTransform: ((ShortArray) -> ShortArray)? = null
                                                            if (stylePreset != null) {
                                                                val wav = com.example.audio.WavAudioProcessor(context)
                                                                styleTransform = { pcm -> stylePreset.applyTransform(pcm, wav, 0L, 0L) }
                                                            }
                                                            com.example.audio.VideoAudioTools.measure(
                                                                slice,
                                                                rate,
                                                                settingsNow,
                                                                styleTransform
                                                            )
                                                        }
                                                        val scopeText = if (whole) "the whole video" else "the first ten minutes"
                                                        val styleName = stylePreset?.name
                                                        val summary = com.example.audio.VideoAudioTools.describe(settingsNow, styleName)
                                                        videoAudioLevelStatus = if (!settingsNow.anyApplied) {
                                                            "Measured %s: peak %.1f dB, %.1f LUFS. No processor is on, so the sound stays as it is.".format(
                                                                scopeText, report.beforePeakDb, report.beforeLufs
                                                            )
                                                        } else {
                                                            "Measured %s. Before: peak %.1f dB, %.1f LUFS. After: peak %.1f dB, %.1f LUFS. The processors will %s".format(
                                                                scopeText,
                                                                report.beforePeakDb, report.beforeLufs,
                                                                report.afterPeakDb, report.afterLufs,
                                                                summary
                                                            )
                                                        }
                                                    }
                                                } catch (t: Throwable) {
                                                    if (t is CancellationException) throw t
                                                    videoAudioLevelStatus = "The levels could not be measured: ${t.localizedMessage ?: "unknown reason"}"
                                                } finally {
                                                    isMeasuringVideoAudio = false
                                                }
                                                AccessibilityHelper.announceAction(view, videoAudioLevelStatus)
                                            }
                                        }
                                    }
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
                                                try {
                                                    toolkit.extractFrameToPictures(src, playerPosMs, "${draft.baseFileName ?: "Frame"}_${playerPosMs}")
                                                    mediaRepository.refreshExports()
                                                    Toast.makeText(context, "Frame saved to Pictures", Toast.LENGTH_SHORT).show()
                                                } catch (t: Throwable) {
                                                    if (t is CancellationException) throw t
                                                    Toast.makeText(context, t.localizedMessage ?: "Frame extract failed", Toast.LENGTH_LONG).show()
                                                } finally {
                                                    isBusy = false
                                                    busyMessage = ""
                                                }
                                            }
                                        }
                                    },
                                    onExportGif = { s, e ->
                                        val src = draft.sourceUri
                                        if (src != null && !isBusy) {
                                            isBusy = true
                                            busyMessage = "Rendering GIF..."
                                            scope.launch {
                                                try {
                                                    toolkit.exportVideoToGif(src, s, e, "${draft.baseFileName ?: "Clip"}_gif") { p -> progress = p }
                                                    mediaRepository.refreshExports()
                                                    Toast.makeText(context, "GIF exported offline", Toast.LENGTH_SHORT).show()
                                                } catch (t: Throwable) {
                                                    if (t is CancellationException) throw t
                                                    Toast.makeText(context, t.localizedMessage ?: "GIF export failed", Toast.LENGTH_LONG).show()
                                                } finally {
                                                    isBusy = false
                                                    busyMessage = ""
                                                }
                                            }
                                        }
                                    },
                                    onScanSilenceAndRemove = { threshDb, minSilenceMs ->
                                        val src = draft.sourceUri
                                        if (src != null && !isBusy) {
                                            isBusy = true
                                            busyMessage = "Scanning audio for silent parts..."
                                            scope.launch {
                                                try {
                                                    val silentCuts = withContext(Dispatchers.IO) {
                                                        val (audible, scannedMs) = audioMixer.detectAudibleSegmentsStreaming(
                                                            uri = src,
                                                            thresholdDb = threshDb,
                                                            minSilenceMs = minSilenceMs
                                                        )
                                                        val totalMs = scannedMs.coerceAtLeast(effectiveDurationMs)
                                                        if (audible.isEmpty()) return@withContext emptyList<VideoCutSegment>()
                                                        val cuts = mutableListOf<VideoCutSegment>()
                                                        var cursor = 0L
                                                        audible.forEach { (aStart, aEnd) ->
                                                            if (aStart - cursor >= minSilenceMs) {
                                                                cuts += VideoCutSegment(startMs = cursor, endMs = aStart)
                                                            }
                                                            cursor = maxOf(cursor, aEnd)
                                                        }
                                                        if (totalMs - cursor >= minSilenceMs) {
                                                            cuts += VideoCutSegment(startMs = cursor, endMs = totalMs)
                                                        }
                                                        cuts
                                                    }
                                                    if (silentCuts.isNotEmpty()) {
                                                        draft = draft.copy(cutSegments = silentCuts, hasUnsavedChanges = true)
                                                        val msg = "Marked ${silentCuts.size} silent gap(s) for removal"
                                                        AccessibilityHelper.announceAction(view, message = msg)
                                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                                    } else {
                                                        val msg = "No long silent gaps found above threshold"
                                                        AccessibilityHelper.announceAction(view, message = msg)
                                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                                    }
                                                } catch (_: OutOfMemoryError) {
                                                    val msg = "Video audio too large for memory scan. Try a shorter clip, or use Remove Silence on the audio in the audio editor."
                                                    AccessibilityHelper.announceAction(view, message = msg)
                                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                                } catch (t: Throwable) {
                                                    if (t is CancellationException) throw t
                                                    val msg = t.localizedMessage ?: "Silence scan failed"
                                                    AccessibilityHelper.announceAction(view, message = msg)
                                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                                } finally {
                                                    isBusy = false
                                                    busyMessage = ""
                                                }
                                            }
                                        }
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
                                                try {
                                                    renderEngine.renderVideo(
                                                        FullRenderRequest(
                                                            sourceUri = src,
                                                            compressorQuality = draft.compressorQuality,
                                                            customBitrateBps = (draft.customBitrateMbps.coerceIn(0.5f, 12.0f) * 1_000_000f).toInt(),
                                                            outputFormat = draft.outputFormat,
                                                            metadataTitle = draft.metadata.title,
                                                            metadataArtist = draft.metadata.artist,
                                                            metadataAlbum = draft.metadata.album
                                                        ),
                                                        "${draft.baseFileName ?: "Video"}_${draft.compressorQuality.name.lowercase()}"
                                                    ) { p -> progress = p }
                                                    mediaRepository.refreshExports()
                                                    onNavigateToExports()
                                                } catch (t: Throwable) {
                                                    if (t is CancellationException) throw t
                                                    val said = t.localizedMessage ?: "Video convert failed"
                                                    Toast.makeText(context, said, Toast.LENGTH_LONG).show()
                                                    AccessibilityHelper.announceAction(view, said)
                                                } finally {
                                                    isBusy = false
                                                    busyMessage = ""
                                                }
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

                // 1. Apply to Queue Edits (returns cleanly to Multi-Track Timeline Hub when opened from Hub)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val targetTrack = initialFeature?.targetTrack() ?: tool.defaultTargetTrack()
                            if (initialFeature != VideoStudioFeatureButton.MULTI_TRACK_TIMELINE &&
                                !requireTrackUnlocked(targetTrack, "queuing edits on it")
                            ) {
                                return@OutlinedButton
                            }
                            val queuedItem = buildQueuedVideoEditFromDraft(
                                tool = initialFeature?.toParentTool() ?: tool,
                                initialFeature = initialFeature,
                                draft = draft
                            )
                            val updatedDraft = draft.copy(
                                queuedEdits = draft.queuedEdits + queuedItem,
                                hasUnsavedChanges = true,
                                appliedEditsReadyToExport = false
                            )
                            draft = updatedDraft
                            onQueueVideoEdit?.invoke(updatedDraft, queuedItem)
                            if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.CLICK)
                            val count = updatedDraft.queuedEdits.size
                            val pendingText = "$count pending edit${if (count == 1) "" else "s"}"
                            val msg = if (returnToTimelineHub) {
                                "Added ${queuedItem.toolTitle} (${queuedItem.targetTrack.label}) to Queue Edits ($pendingText). Returning to Multi-Track Timeline."
                            } else {
                                "Added ${queuedItem.toolTitle} to Queue Edits. $pendingText."
                            }
                            AccessibilityHelper.announceAction(view, message = msg)
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            if (returnToTimelineHub) {
                                videoPlayer.pause()
                                multiMusicPreview?.stopAll()
                                onReturnToTimelineHub?.invoke(updatedDraft)
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                            .testTag("btn_video_apply_to_queue")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = if (returnToTimelineHub) {
                                    "Apply to Queue Edits for ${initialFeature?.title ?: tool.title} and return to Multi-Track Timeline (${draft.queuedEdits.size} pending)"
                                } else {
                                    "Apply to Queue Edits for ${initialFeature?.title ?: tool.title} without exporting immediately"
                                }
                            }
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (returnToTimelineHub) {
                                "Apply to Queue Edits (${draft.queuedEdits.size}) • Back to Timeline"
                            } else {
                                "Apply to Queue Edits (${draft.queuedEdits.size})"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // 2. Queued Edits Review & Apply to All Card
                if (draft.queuedEdits.isNotEmpty()) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("card_video_queued_edits"),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isHighContrast) Color(0xFF141414) else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Queued Edits (${draft.queuedEdits.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Black,
                                modifier = Modifier.semantics { heading() }
                            )
                            draft.queuedEdits.forEachIndexed { idx, qEdit ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${idx + 1}. ${qEdit.toolTitle} [${qEdit.targetTrack.label}]: ${qEdit.summary}",
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = {
                                            draft = draft.copy(
                                                queuedEdits = draft.queuedEdits.filterNot { it.id == qEdit.id }
                                            )
                                            onRemoveQueuedEdit?.invoke(qEdit.id)
                                            AccessibilityHelper.announceAction(view, message = "Removed queued edit ${qEdit.toolTitle}")
                                        },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("btn_video_remove_queued_$idx")
                                            .semantics {
                                                role = Role.Button
                                                contentDescription = "Remove queued edit ${idx + 1}: ${qEdit.toolTitle}"
                                            }
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = null)
                                    }
                                }
                            }
                            Button(
                                onClick = {
                                    val pendingSnapshot = draft
                                    val report = pendingSnapshot.applyAllQueuedVideoEditsWithReport()
                                    val applied = report.session
                                    draft = applied
                                    if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.SUCCESS)
                                    if (onApplyAllQueuedEdits != null) {
                                        onApplyAllQueuedEdits(applied)
                                    } else {
                                        onApplyEdits?.invoke(applied)
                                        val skippedSuffix = if (report.skippedLockedTracks.isNotEmpty()) {
                                            " Skipped locked track(s): ${report.skippedLockedTracks.joinToString { it.label }}."
                                        } else {
                                            ""
                                        }
                                        val msg = "Applied ${report.appliedCount} queued edit${if (report.appliedCount == 1) "" else "s"}. Ready for quality selection and export.$skippedSuffix"
                                        AccessibilityHelper.announceAction(view, message = msg)
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp)
                                    .testTag("btn_video_apply_all_queued")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = "Apply to All. Commits all ${draft.queuedEdits.size} queued edits to active video timeline."
                                    },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Apply to All (${draft.queuedEdits.size})", fontWeight = FontWeight.Black)
                            }
                        }
                    }
                }

                // Explicit Apply Edits button (required by VideoDirectFlowAndTalkBackTest)
                Button(
                    onClick = {
                        val committed = draft.copy(hasUnsavedChanges = true, appliedEditsReadyToExport = true)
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
                        .heightIn(min = 50.dp)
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

                // 3. Export with Quality Selection button (especially highlighted after Apply to All)
                OutlinedButton(
                    onClick = {
                        val committed = if (draft.queuedEdits.isNotEmpty()) {
                            draft.applyAllQueuedVideoEdits()
                        } else {
                            draft.copy(hasUnsavedChanges = true)
                        }
                        draft = committed
                        AccessibilityHelper.announceAction(view, message = "Showing video export quality selection")
                        if (onRequestQualityExport != null) {
                            onRequestQualityExport(committed)
                        } else {
                            localExportedFile = null
                            localExportProgress = 0f
                            showLocalQualityExportDialog = true
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("btn_video_workspace_export")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Export Video with Quality Selection"
                        },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (draft.appliedEditsReadyToExport) "Export Ready — Choose Quality & Save" else "Export (Choose Quality)",
                        fontWeight = FontWeight.Black
                    )
                }

                // 4. Draft Save / Resume Project Draft controls (under Extra Controls)
                if (showTrimExtraControls) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (onSaveDraft != null) {
                                    onSaveDraft(draft)
                                } else {
                                    StudioProjectStorage.saveVideoProjectDraft(context, draft)
                                }
                                draftSavedLocally = true
                                val msg = "Saved project draft with timeline, bookmarks, and keyframes"
                                AccessibilityHelper.announceAction(view, message = msg)
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_video_save_draft")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Save current video edits as resumable draft"
                                }
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Save Draft", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                val resumed = onResumeDraft?.invoke()
                                    ?: StudioProjectStorage.applyVideoProjectDraftIfPresent(context, draft)
                                draft = resumed
                                videoPlayer.setPlaybackSpeed(resumed.selectedSpeed)
                                val msg = "Resumed saved draft for ${resumed.title}"
                                AccessibilityHelper.announceAction(view, message = msg)
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            },
                            enabled = draftSavedLocally,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_video_resume_draft")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = if (draftSavedLocally) "Resume saved video draft" else "No saved video draft available yet"
                                }
                        ) {
                            Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Resume Draft", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    if (showLocalQualityExportDialog) {
        AccessibleExportDialog(
            defaultFileName = draft.baseFileName ?: "AccessibleVideoExport",
            isVideo = true,
            isExporting = isLocalExporting,
            exportProgress = localExportProgress,
            exportedFile = localExportedFile,
            initialVideoFormat = draft.outputFormat,
            initialVideoQualityPreset = draft.resolutionPreset,
            initialCompressorQuality = draft.compressorQuality,
            videoSessionSummary = draft,
            initialLoudnessTarget = exportLoudnessTarget,
            loudnessStatus = loudnessStatus,
            onMeasureLoudness = {
                val src = draft.sourceUri
                if (src == null) {
                    loudnessStatus = "Choose a video first, then measure its loudness."
                    AccessibilityHelper.announceAction(view, loudnessStatus)
                } else {
                    loudnessStatus = "Measuring the video's loudness."
                    AccessibilityHelper.announceAction(view, loudnessStatus)
                    scope.launch {
                        try {
                            val pcm = withContext(Dispatchers.IO) {
                                com.example.video.VideoAudioMixer(context).decodeUriToPcm(src)
                            }
                            loudnessStatus = if (pcm.isEmpty()) {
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
                            loudnessStatus = "The loudness could not be measured: ${t.localizedMessage ?: "unknown reason"}"
                        }
                        AccessibilityHelper.announceAction(view, loudnessStatus)
                    }
                }
            },
            onDismiss = {
                if (!isLocalExporting) showLocalQualityExportDialog = false
            },
            onConfirmExport = { _, _ -> },
            onConfirmVideoExport = { chosenName, vidFmt, vidRes, vidQual, loudnessTarget ->
                val src = draft.sourceUri
                if (src == null) {
                    Toast.makeText(context, "Select or generate a video clip before rendering.", Toast.LENGTH_SHORT).show()
                    return@AccessibleExportDialog
                }
                val updated = draft.copy(
                    outputFormat = vidFmt,
                    resolutionPreset = vidRes,
                    compressorQuality = vidQual
                )
                draft = updated
                exportLoudnessTarget = loudnessTarget
                isLocalExporting = true
                localExportProgress = 0.05f
                scope.launch {
                    try {
                        val keepRanges = VideoCutMath.computeMultiTrimKeepRanges(
                            multiTrimClips = updated.multiTrimClips,
                            cutSegments = updated.cutSegments,
                            fallbackStartMs = updated.trimStartMs,
                            fallbackEndMs = updated.trimEndMs
                        )
                        val keepSegments = keepRanges.map { VideoCutSegment(startMs = it.first, endMs = it.second) }
                        val outFile = if (loudnessTarget == null && canStreamCopySession(updated)) {
                            toolkit.exportStreamCopyRanges(
                                sourceUri = src,
                                keepRangesMs = keepSegments,
                                outputFileName = chosenName,
                                formatOption = updated.outputFormat,
                                onProgress = { localExportProgress = it }
                            )
                        } else {
                            val req = buildFullRenderRequestFromSession(
                                updated, keepSegments, CaptionStyle.load(context), loudnessTarget
                            )
                            renderEngine.renderVideo(req, chosenName) { localExportProgress = it }
                        }
                        localExportedFile = outFile
                        isLocalExporting = false
                        mediaRepository.refreshExports()
                        AccessibilityHelper.announceAction(view, message = VideoExportReport.describe(context, outFile))
                    } catch (t: Throwable) {
                        if (t is CancellationException) throw t
                        isLocalExporting = false
                        val errMsg = if (t is OutOfMemoryError) {
                            "Export failed: Out of memory. Try 720p or Balanced quality preset."
                        } else {
                            t.localizedMessage ?: "Export error"
                        }
                        AccessibilityHelper.announceAction(view, message = errMsg)
                        Toast.makeText(context, errMsg, Toast.LENGTH_LONG).show()
                    }
                }
            },
            onPlayExported = { file ->
                videoPlayer.loadUri(Uri.fromFile(file)) { videoPlayer.play() }
                showLocalQualityExportDialog = false
            },
            onShareExported = { file ->
                try {
                    val shareUri = FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        file
                    )
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = draft.outputFormat.mimeType
                        putExtra(Intent.EXTRA_STREAM, shareUri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Share Video"))
                } catch (_: Throwable) {
                    Toast.makeText(context, "Unable to share exported video on this device.", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    guideTopic?.let { topic ->
        SingleFeatureGuideDialog(
            topic = topic,
            onDismiss = { guideTopic = null }
        )
    }
}

internal fun parseSrtOrVttSubtitles(raw: String): List<SubtitleCue> {
    if (raw.isBlank()) return emptyList()
    val timeRegex = Regex("""(?:(\d+):)?(\d{1,2}):(\d{2})[,.](\d{1,3})\s*-->\s*(?:(\d+):)?(\d{1,2}):(\d{2})[,.](\d{1,3})""")
    fun toMs(hStr: String?, mStr: String, sStr: String, msStr: String): Long {
        val h = hStr?.toLongOrNull() ?: 0L
        val m = mStr.toLongOrNull() ?: 0L
        val s = sStr.toLongOrNull() ?: 0L
        val ms = msStr.padEnd(3, '0').take(3).toLongOrNull() ?: 0L
        return ((h * 3600L) + (m * 60L) + s) * 1000L + ms
    }

    val normalized = raw.replace("\r\n", "\n").replace('\r', '\n')
    val blocks = normalized.split(Regex("\n\\s*\n"))
    val cues = mutableListOf<SubtitleCue>()
    for (block in blocks) {
        val lines = block.lines().map { it.trimEnd() }.filter { it.isNotBlank() }
        if (lines.isEmpty()) continue
        val arrowIdx = lines.indexOfFirst { timeRegex.containsMatchIn(it) }
        if (arrowIdx < 0) continue
        val match = timeRegex.find(lines[arrowIdx]) ?: continue
        val startMs = toMs(
            match.groupValues[1].ifBlank { null },
            match.groupValues[2],
            match.groupValues[3],
            match.groupValues[4]
        )
        val endMs = toMs(
            match.groupValues[5].ifBlank { null },
            match.groupValues[6],
            match.groupValues[7],
            match.groupValues[8]
        )
        val text = lines.drop(arrowIdx + 1).joinToString("\n").trim()
        if (text.isNotBlank() && endMs > startMs) {
            cues += SubtitleCue(startMs = startMs, endMs = endMs, text = text)
        }
    }
    return cues
}
