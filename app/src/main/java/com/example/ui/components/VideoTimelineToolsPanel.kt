package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.accessibility.AccessibilityHelper
import com.example.ui.theme.LocalHighContrast
import com.example.video.AutoSplitMode
import com.example.video.SnapshotGlimpseItem
import com.example.video.VideoCutSegment
import com.example.video.VideoMetadataDetails
import com.example.video.VideoStudioFeatureButton
import com.example.video.VideoToolSection
import kotlinx.coroutines.flow.StateFlow

@Composable
fun VideoTimelineToolsPanel(
    currentPositionMs: Long,
    durationMs: Long,
    trimStartMs: Long,
    trimEndMs: Long,
    streamCopyTrim: Boolean,
    onUpdateTrimRange: (Long, Long) -> Unit,
    onToggleStreamCopyTrim: (Boolean) -> Unit,
    onExportTrimmed: (() -> Unit)? = null,
    onCutMiddleSegment: ((Long, Long) -> Unit)? = null,
    mergeClipUris: List<Uri>,
    onAddMergeClips: (List<Uri>) -> Unit,
    onMoveMergeClip: (Int, Int) -> Unit,
    onRemoveMergeClip: (Int) -> Unit,
    onExecuteMergeClips: () -> Unit,
    slideshowImages: List<Uri>,
    slideshowSecPerSlide: Int,
    slideshowMusicUri: Uri?,
    onPickSlideshowImages: (List<Uri>) -> Unit,
    onChangeSlideshowSec: (Int) -> Unit,
    onPickSlideshowMusic: (Uri?) -> Unit,
    onCreateSlideshow: () -> Unit,
    onCreateBlankClip: () -> Unit,
    snapshots: List<SnapshotGlimpseItem>,
    onCaptureSnapshot: () -> Unit,
    onRemoveSnapshot: (String) -> Unit,
    onExportSnapshots: (prependToVideo: Boolean) -> Unit,
    videoFileName: String = "",
    videoMetadata: VideoMetadataDetails = VideoMetadataDetails(),
    isPlaying: Boolean = false,
    onPlayPause: () -> Unit = {},
    onSeekTo: (Long) -> Unit = {},
    onReplayFromStart: () -> Unit = {},
    cutSegments: List<VideoCutSegment> = emptyList(),
    onAddCutSegment: (Long, Long) -> Unit = { _, _ -> },
    onRemoveCutSegment: (String) -> Unit = {},
    onClearCutSegments: () -> Unit = {},
    showHeaderMetadataAndScrubber: Boolean = true,
    showTrimmerExportButton: Boolean = true,
    positionFlow: StateFlow<Long>? = null,
    currentPositionMsProvider: (() -> Long)? = null,
    initialFocusedFeature: VideoStudioFeatureButton? = null,
    onFocusedFeatureChange: ((VideoStudioFeatureButton?) -> Unit)? = null,
    multiTrimClips: List<VideoCutSegment> = emptyList(),
    onUpdateMultiTrimClips: (List<VideoCutSegment>) -> Unit = {},
    onUpdateCutSegments: (List<VideoCutSegment>) -> Unit = {},
    splitPointsMs: List<Long> = emptyList(),
    onUpdateSplitPoints: (List<Long>) -> Unit = {},
    autoSplitMode: AutoSplitMode = AutoSplitMode.BY_LENGTH,
    autoSplitIntervalMs: Long = 30_000L,
    autoSplitFileCount: Int = 2,
    autoSplitTargetSizeMb: Float = 25f,
    onUpdateAutoSplitConfig: (AutoSplitMode, Long, Int, Float) -> Unit = { _, _, _, _ -> },
    onPlayRange: (Long, Long) -> Unit = { s, _ -> onSeekTo(s) },
    onPlayRangeSequence: ((List<Pair<Long, Long>>) -> Unit)? = null,
    onOpenFeatureGuide: (() -> Unit)? = null,
    showSectionFeatureButtons: Boolean = true,
    onScrubPreview: ((Long) -> Unit)? = null,
    multiTrackContent: (@Composable () -> Unit)? = null,
    bookmarksChaptersContent: (@Composable () -> Unit)? = null
) {
    val view = LocalView.current
    val isHighContrast = LocalHighContrast.current
    var focusedFeature by remember(initialFocusedFeature) { mutableStateOf(initialFocusedFeature) }
    var localGuideTopic by remember { mutableStateOf<FeatureGuideTopic?>(null) }
    val livePosMs = if (positionFlow != null) {
        positionFlow.collectAsState().value
    } else {
        currentPositionMs
    }
    val resolvedPosProvider: () -> Long = {
        currentPositionMsProvider?.invoke() ?: livePosMs
    }
    val selectFeature: (VideoStudioFeatureButton?) -> Unit = { next ->
        focusedFeature = next
        onFocusedFeatureChange?.invoke(next)
    }

    var trimStartSecText by remember(trimStartMs) { mutableStateOf((trimStartMs / 1000).toString()) }
    var trimEndSecText by remember(trimEndMs) { mutableStateOf((trimEndMs / 1000).toString()) }

    val multiVideoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(10)
    ) { uris ->
        if (uris.isNotEmpty()) onAddMergeClips(uris)
    }

    val multiPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(20)
    ) { uris ->
        if (uris.isNotEmpty()) onPickSlideshowImages(uris)
    }

    val slideshowMusicPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) onPickSlideshowMusic(uri)
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {

        if (showHeaderMetadataAndScrubber) {
            VideoTimelineScrubber(
                currentPositionMs = currentPositionMs,
                durationMs = durationMs,
                trimStartMs = trimStartMs,
                trimEndMs = trimEndMs,
                cutSegments = cutSegments,
                onSeekTo = onSeekTo,
                isPlaying = isPlaying,
                positionFlow = positionFlow
            )
        }

        if (showSectionFeatureButtons) {
            // Top Timeline Feature Buttons
            VideoFeatureButtonStrip(
                features = VideoStudioFeatureButton.forSection(VideoToolSection.TIMELINE),
                selectedFeature = focusedFeature,
                onSelectFeature = { next ->
                    selectFeature(if (next == focusedFeature) null else next)
                },
                isHighContrast = isHighContrast,
                showAllButton = false,
                titlePrefix = ""
            )
        }
    }

    val activeFeature = focusedFeature
    val renderActiveTimelineFeature: @Composable (VideoStudioFeatureButton) -> Unit = { feat ->
        when (feat) {
            VideoStudioFeatureButton.TRIMMER -> {
                                SectionToolCard(
                                    title = "Video Trimmer",
                                    subtitle = "Set Start and Finish around the part to keep",
                                    isHighContrast = isHighContrast,
                                    modifier = Modifier.testTag("section_video_trimmer")
                                ) {
                                    VideoTrimmerPrecisionPanel(
                                        durationMs = durationMs,
                                        currentPositionMs = livePosMs,
                                        trimStartMs = trimStartMs,
                                        trimEndMs = trimEndMs,
                                        streamCopyTrim = streamCopyTrim,
                                        onUpdateTrim = { s, e, sc ->
                                            onUpdateTrimRange(s, e)
                                            if (sc != streamCopyTrim) onToggleStreamCopyTrim(sc)
                                        },
                                        onPlaySelection = onPlayRange,
                                        currentPositionMsProvider = resolvedPosProvider,
                                        onScrubPreview = onScrubPreview,
                                        onOpenFeatureGuide = {
                                            localGuideTopic = FeatureGuideTopic.VIDEO_TRIMMER
                                        }
                                    )

                                    if (showTrimmerExportButton && onExportTrimmed != null) {
                                        Button(
                                            onClick = {
                                                AccessibilityHelper.announceAction(view, null, "Exporting trimmed clip")
                                                onExportTrimmed()
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("btn_trim_export_now")
                                                .semantics(mergeDescendants = true) {
                                                    role = Role.Button
                                                    contentDescription = "Export trimmed clip"
                                                }
                                        ) {
                                            Icon(Icons.Default.ContentCut, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text("Export Trimmed Clip (${AccessibilityHelper.formatTimeVisual(trimStartMs)} - ${AccessibilityHelper.formatTimeVisual(trimEndMs)})", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            VideoStudioFeatureButton.MULTI_TRIM -> {
                                SectionToolCard(
                                    title = "Video Multi trim",
                                    subtitle = "Set Start and Finish for each clip and press Add clip",
                                    isHighContrast = isHighContrast,
                                    modifier = Modifier.testTag("section_video_multi_trim")
                                ) {
                                    VideoMultiTrimPanel(
                                        durationMs = durationMs,
                                        currentPositionMs = livePosMs,
                                        multiTrimClips = multiTrimClips,
                                        onUpdateMultiTrimClips = onUpdateMultiTrimClips,
                                        onPlaySelection = onPlayRange,
                                        currentPositionMsProvider = resolvedPosProvider,
                                        onScrubPreview = onScrubPreview,
                                        onOpenFeatureGuide = {
                                            localGuideTopic = FeatureGuideTopic.VIDEO_MULTI_TRIM
                                        },
                                        streamCopyTrim = streamCopyTrim,
                                        onToggleStreamCopyTrim = onToggleStreamCopyTrim
                                    )
                                }
                            }

                            VideoStudioFeatureButton.DELETE_PART -> {
                                SectionToolCard(
                                    title = "Video Delete part",
                                    subtitle = "Set Start and Finish around the part to remove",
                                    isHighContrast = isHighContrast,
                                    modifier = Modifier.testTag("section_video_delete_part")
                                ) {
                                    VideoDeletePartPanel(
                                        durationMs = durationMs,
                                        currentPositionMs = livePosMs,
                                        cutSegments = cutSegments,
                                        onUpdateCutSegments = onUpdateCutSegments,
                                        onPlaySelection = onPlayRange,
                                        currentPositionMsProvider = resolvedPosProvider,
                                        onScrubPreview = onScrubPreview,
                                        onOpenFeatureGuide = {
                                            localGuideTopic = FeatureGuideTopic.VIDEO_DELETE_PART
                                        },
                                        streamCopyTrim = streamCopyTrim,
                                        onToggleStreamCopyTrim = onToggleStreamCopyTrim
                                    )
                                }
                            }

                            VideoStudioFeatureButton.MULTI_DELETE -> {
                                SectionToolCard(
                                    title = "Video Multi delete",
                                    subtitle = "Set Start and Finish around each part to remove and press Add part",
                                    isHighContrast = isHighContrast,
                                    modifier = Modifier.testTag("section_video_multi_delete")
                                ) {
                                    VideoMultiDeletePanel(
                                        durationMs = durationMs,
                                        currentPositionMs = livePosMs,
                                        cutSegments = cutSegments,
                                        onUpdateCutSegments = onUpdateCutSegments,
                                        onPlaySelection = onPlayRange,
                                        currentPositionMsProvider = resolvedPosProvider,
                                        onScrubPreview = onScrubPreview,
                                        onOpenFeatureGuide = {
                                            localGuideTopic = FeatureGuideTopic.VIDEO_MULTI_DELETE
                                        },
                                        streamCopyTrim = streamCopyTrim,
                                        onToggleStreamCopyTrim = onToggleStreamCopyTrim
                                    )
                                }
                            }

                            VideoStudioFeatureButton.SPLITTER -> {
                                SectionToolCard(
                                    title = "Video Splitter",
                                    subtitle = "Move Point to split positions and press Add split point",
                                    isHighContrast = isHighContrast,
                                    modifier = Modifier.testTag("section_video_splitter")
                                ) {
                                    VideoSplitterPanel(
                                        durationMs = durationMs,
                                        currentPositionMs = livePosMs,
                                        trimStartMs = trimStartMs,
                                        trimEndMs = trimEndMs,
                                        splitPointsMs = splitPointsMs,
                                        onUpdateSplitPoints = onUpdateSplitPoints,
                                        onPlayFrom = { pt -> onPlayRange(pt, trimEndMs.coerceAtLeast(pt + 1000L)) },
                                        currentPositionMsProvider = resolvedPosProvider,
                                        onScrubPreview = onScrubPreview,
                                        onOpenFeatureGuide = {
                                            localGuideTopic = FeatureGuideTopic.VIDEO_SPLITTER
                                        }
                                    )
                                }
                            }

                            VideoStudioFeatureButton.AUTO_SPLITTER -> {
                                SectionToolCard(
                                    title = "Video Auto splitter",
                                    subtitle = "Split into equal length, count, or size parts",
                                    isHighContrast = isHighContrast,
                                    modifier = Modifier.testTag("section_video_auto_splitter")
                                ) {
                                    VideoAutoSplitterPanel(
                                        durationMs = durationMs,
                                        currentPositionMs = livePosMs,
                                        trimStartMs = trimStartMs,
                                        trimEndMs = trimEndMs,
                                        autoSplitMode = autoSplitMode,
                                        autoSplitIntervalMs = autoSplitIntervalMs,
                                        autoSplitFileCount = autoSplitFileCount,
                                        autoSplitTargetSizeMb = autoSplitTargetSizeMb,
                                        estimatedTotalBytes = videoMetadata.fileSizeBytes,
                                        onUpdateBounds = onUpdateTrimRange,
                                        onUpdateAutoSplitConfig = onUpdateAutoSplitConfig,
                                        onPlaySelection = onPlayRange,
                                        currentPositionMsProvider = resolvedPosProvider,
                                        onScrubPreview = onScrubPreview,
                                        onOpenFeatureGuide = {
                                            localGuideTopic = FeatureGuideTopic.VIDEO_AUTO_SPLITTER
                                        },
                                        isPlayingPreview = isPlaying,
                                        onStopPreview = onPlayPause,
                                        onPlayRangeSequence = onPlayRangeSequence
                                    )
                                }
                            }

                            VideoStudioFeatureButton.CUTTER -> {
                                VideoCutterSection(
                                    currentPositionMs = livePosMs,
                                    durationMs = durationMs,
                                    trimStartMs = trimStartMs,
                                    trimEndMs = trimEndMs,
                                    isPlaying = isPlaying,
                                    cutSegments = cutSegments,
                                    onPlayPause = onPlayPause,
                                    onSeekTo = onSeekTo,
                                    onReplayFromStart = onReplayFromStart,
                                    onAddCutSegment = onAddCutSegment,
                                    onRemoveCutSegment = onRemoveCutSegment,
                                    onClearCutSegments = onClearCutSegments,
                                    currentPositionMsProvider = resolvedPosProvider,
                                    onOpenFeatureGuide = {
                                        localGuideTopic = FeatureGuideTopic.VIDEO_CUTTER
                                    }
                                )
                            }

                            VideoStudioFeatureButton.SNAPSHOT_GLIMPSE -> {
                                SectionToolCard(
                                    title = "Snapshot & Glimpse Creator",
                                    subtitle = "Capture clip highlights at playhead, extract separately or prepend",
                                    isHighContrast = isHighContrast,
                                    onFeatureGuide = { localGuideTopic = FeatureGuideTopic.VIDEO_SNAPSHOT_GLIMPSE },
                                    featureGuideTag = "btn_feature_guide_snapshot"
                                ) {
                                    Button(
                                        onClick = {
                                            AccessibilityHelper.announceAction(view, null, "Captured 2 second glimpse")
                                            onCaptureSnapshot()
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("btn_capture_glimpse")
                                            .semantics(mergeDescendants = true) {
                                                role = Role.Button
                                                contentDescription = "Capture 2 second glimpse at playhead"
                                            }
                                    ) {
                                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = if (currentPositionMsProvider != null || isPlaying) {
                                                "Capture 2s Glimpse at Playhead"
                                            } else {
                                                "Capture 2s Glimpse at ${AccessibilityHelper.formatTimeVisual(livePosMs)}"
                                            },
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    if (snapshots.isNotEmpty()) {
                                        snapshots.forEach { snap ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text("${snap.label} (${AccessibilityHelper.formatTimeVisual(snap.startMs)} - ${AccessibilityHelper.formatTimeVisual(snap.endMs)})", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                                IconButton(
                                                    onClick = {
                                                        AccessibilityHelper.announceAction(view, null, "Removed ${snap.label}")
                                                        onRemoveSnapshot(snap.id)
                                                    },
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .semantics {
                                                            role = Role.Button
                                                            contentDescription = "Remove ${snap.label}"
                                                        }
                                                ) {
                                                    Icon(Icons.Default.Delete, contentDescription = null)
                                                }
                                            }
                                        }
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(
                                                onClick = {
                                                    AccessibilityHelper.announceAction(view, null, "Extracting glimpses")
                                                    onExportSnapshots(false)
                                                },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp)
                                                    .testTag("btn_extract_glimpses")
                                                    .semantics(mergeDescendants = true) {
                                                        role = Role.Button
                                                        contentDescription = "Extract glimpses only"
                                                    }
                                            ) {
                                                Text("Extract Only", fontWeight = FontWeight.Bold)
                                            }
                                            Button(
                                                onClick = {
                                                    AccessibilityHelper.announceAction(view, null, "Prepending highlight to video")
                                                    onExportSnapshots(true)
                                                },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp)
                                                    .testTag("btn_prepend_glimpses")
                                                    .semantics(mergeDescendants = true) {
                                                        role = Role.Button
                                                        contentDescription = "Prepend highlight to video"
                                                    }
                                            ) {
                                                Text("Prepend Highlight", fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }

                            VideoStudioFeatureButton.MERGER -> {
                                SectionToolCard(
                                    title = "Video Merger",
                                    subtitle = "Pick multiple videos, reorder sequence, then merge into one clip",
                                    isHighContrast = isHighContrast,
                                    onFeatureGuide = { localGuideTopic = FeatureGuideTopic.VIDEO_MERGER },
                                    featureGuideTag = "btn_feature_guide_merger"
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            AccessibilityHelper.announceAction(view, null, "Selecting video clips to merge")
                                            multiVideoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("btn_pick_merge_videos")
                                            .semantics(mergeDescendants = true) {
                                                role = Role.Button
                                                contentDescription = "Add video clips to merge, ${mergeClipUris.size} clips added"
                                            }
                                    ) {
                                        Icon(Icons.Default.VideoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Add Video Clips to Merge (${mergeClipUris.size})", fontWeight = FontWeight.Bold)
                                    }

                                    mergeClipUris.forEachIndexed { idx, uri ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("Clip ${idx + 1}: ${uri.lastPathSegment ?: "Video"}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                            Row {
                                                IconButton(
                                                    onClick = {
                                                        if (idx > 0) {
                                                            onMoveMergeClip(idx, idx - 1)
                                                            AccessibilityHelper.announceAction(view, null, "Moved clip ${idx + 1} up")
                                                        }
                                                    },
                                                    enabled = idx > 0,
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .semantics {
                                                            role = Role.Button
                                                            contentDescription = "Move clip ${idx + 1} up"
                                                        }
                                                ) {
                                                    Icon(Icons.Default.ArrowUpward, contentDescription = null)
                                                }
                                                IconButton(
                                                    onClick = {
                                                        if (idx < mergeClipUris.lastIndex) {
                                                            onMoveMergeClip(idx, idx + 1)
                                                            AccessibilityHelper.announceAction(view, null, "Moved clip ${idx + 1} down")
                                                        }
                                                    },
                                                    enabled = idx < mergeClipUris.lastIndex,
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .semantics {
                                                            role = Role.Button
                                                            contentDescription = "Move clip ${idx + 1} down"
                                                        }
                                                ) {
                                                    Icon(Icons.Default.ArrowDownward, contentDescription = null)
                                                }
                                                IconButton(
                                                    onClick = {
                                                        onRemoveMergeClip(idx)
                                                        AccessibilityHelper.announceAction(view, null, "Removed clip ${idx + 1}")
                                                    },
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .semantics {
                                                            role = Role.Button
                                                            contentDescription = "Remove clip ${idx + 1}"
                                                        }
                                                ) {
                                                    Icon(Icons.Default.Delete, contentDescription = null)
                                                }
                                            }
                                        }
                                    }

                                    if (mergeClipUris.size >= 2) {
                                        Button(
                                            onClick = {
                                                AccessibilityHelper.announceAction(view, null, "Merging ${mergeClipUris.size} clips into one video")
                                                onExecuteMergeClips()
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("btn_execute_video_merge")
                                                .semantics(mergeDescendants = true) {
                                                    role = Role.Button
                                                    contentDescription = "Merge ${mergeClipUris.size} clips into one video"
                                                }
                                        ) {
                                            Icon(Icons.Default.MergeType, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text("Merge ${mergeClipUris.size} Clips Into One Video", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            VideoStudioFeatureButton.SLIDESHOW_BLANK -> {
                                SectionToolCard(
                                    title = "Slideshow & Blank Clip Creator",
                                    subtitle = "Assemble multiple images with custom duration and background music",
                                    isHighContrast = isHighContrast,
                                    onFeatureGuide = { localGuideTopic = FeatureGuideTopic.VIDEO_SLIDESHOW_BLANK },
                                    featureGuideTag = "btn_feature_guide_slideshow"
                                ) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = {
                                                AccessibilityHelper.announceAction(view, null, "Selecting photos for slideshow")
                                                multiPhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("btn_slideshow_pick_images")
                                                .semantics(mergeDescendants = true) {
                                                    role = Role.Button
                                                    contentDescription = "Select photos for slideshow, ${slideshowImages.size} selected"
                                                }
                                        ) {
                                            Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Photos (${slideshowImages.size})", fontWeight = FontWeight.Bold)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                AccessibilityHelper.announceAction(view, null, "Selecting slideshow background music")
                                                slideshowMusicPicker.launch("audio/*")
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("btn_slideshow_pick_music")
                                                .semantics(mergeDescendants = true) {
                                                    role = Role.Button
                                                    contentDescription = if (slideshowMusicUri != null) "Music added, tap to change" else "Add slideshow music"
                                                }
                                        ) {
                                            Text(if (slideshowMusicUri != null) "Music Added" else "+ Add Music", fontWeight = FontWeight.Bold)
                                        }
                                    }

                                    AccessibleEffectSlider(
                                        title = "Seconds Per Photo",
                                        value = slideshowSecPerSlide.toFloat(),
                                        onValueChange = { onChangeSlideshowSec(it.toInt().coerceIn(1, 10)) },
                                        valueRange = 1f..10f,
                                        step = 1f,
                                        displayValue = "${slideshowSecPerSlide}s",
                                        spokenDescription = "$slideshowSecPerSlide seconds per photo",
                                        testTag = "slider_slideshow_duration"
                                    )

                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = {
                                                AccessibilityHelper.announceAction(view, null, "Building slideshow video")
                                                onCreateSlideshow()
                                            },
                                            enabled = slideshowImages.isNotEmpty(),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("btn_build_slideshow")
                                                .semantics(mergeDescendants = true) {
                                                    role = Role.Button
                                                    contentDescription = "Build slideshow video from ${slideshowImages.size} photos"
                                                }
                                        ) {
                                            Icon(Icons.Default.Slideshow, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Build Slideshow", fontWeight = FontWeight.Bold)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                AccessibilityHelper.announceAction(view, null, "Generating 5 second blank clip")
                                                onCreateBlankClip()
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("btn_generate_blank_clip")
                                                .semantics(mergeDescendants = true) {
                                                    role = Role.Button
                                                    contentDescription = "Generate 5 second blank clip"
                                                }
                                        ) {
                                            Text("Blank Clip (5s)", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            VideoStudioFeatureButton.MULTI_TRACK_TIMELINE -> multiTrackContent?.invoke()
                            VideoStudioFeatureButton.BOOKMARKS_CHAPTERS -> bookmarksChaptersContent?.invoke()
                            else -> Unit
                        }
    }

    if (activeFeature != null) {
        if (!showSectionFeatureButtons) {
            renderActiveTimelineFeature(activeFeature)
        } else {
            Dialog(
                onDismissRequest = { selectFeature(null) },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                BackHandler { selectFeature(null) }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth(0.95f)
                        .heightIn(max = 660.dp)
                        .testTag("dialog_video_timeline_feature"),
                    shape = RoundedCornerShape(20.dp),
                    color = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.background,
                    border = if (isHighContrast) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                    tonalElevation = 8.dp
                ) {
                    val dialogView = LocalView.current
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = activeFeature.title,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Black,
                                    color = if (isHighContrast) Color.White else MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.testTag("txt_timeline_dialog_title")
                                )
                                Text(
                                    text = "Timeline Tool",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = {
                                    AccessibilityHelper.announceAction(dialogView, null, "Showing ${activeFeature.title} Feature Guide")
                                    localGuideTopic = FeatureGuideCatalog.forVideoFeature(activeFeature)
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("btn_timeline_feature_guide")
                                    .semantics {
                                        role = Role.Button
                                        contentDescription = "${activeFeature.title} Feature Guide"
                                    }
                            ) {
                                Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = null)
                            }
                            IconButton(
                                onClick = {
                                    AccessibilityHelper.announceAction(dialogView, null, "Closed ${activeFeature.title}")
                                    selectFeature(null)
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("btn_close_timeline_feature_dialog")
                                    .semantics {
                                        role = Role.Button
                                        contentDescription = "Close ${activeFeature.title}"
                                    }
                            ) {
                                Icon(Icons.Default.Close, contentDescription = null)
                            }
                        }

                        HorizontalDivider()

                        Column(
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .verticalScroll(rememberScrollState())
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            renderActiveTimelineFeature(activeFeature)
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.End
                        ) {
                            Button(
                                onClick = {
                                    AccessibilityHelper.announceAction(dialogView, null, "Done with ${activeFeature.title}")
                                    selectFeature(null)
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_done_timeline_feature_dialog")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = "Done with ${activeFeature.title}"
                                    }
                            ) {
                                Text("Done", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }

    localGuideTopic?.let { topic ->
        SingleFeatureGuideDialog(
            topic = topic,
            onDismiss = { localGuideTopic = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VideoFeatureButtonStrip(
    features: List<VideoStudioFeatureButton>,
    selectedFeature: VideoStudioFeatureButton?,
    onSelectFeature: (VideoStudioFeatureButton?) -> Unit,
    isHighContrast: Boolean,
    showAllButton: Boolean = true,
    titlePrefix: String = ""
) {
    val view = LocalView.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("card_video_feature_buttons"),
        colors = CardDefaults.cardColors(
            containerColor = if (isHighContrast) Color(0xFF0A0A0A) else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Feature Buttons",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (showAllButton) {
                    if (selectedFeature == null) {
                        Button(
                            onClick = {
                                onSelectFeature(null)
                                AccessibilityHelper.announceSelection(view, "Video features", "All features")
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_video_feature_all")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    stateDescription = "Selected"
                                    contentDescription = "Show all video features in this section"
                                }
                        ) {
                            Text("All Features", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                onSelectFeature(null)
                                AccessibilityHelper.announceSelection(view, "Video features", "All features")
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_video_feature_all")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    stateDescription = "Not selected"
                                    contentDescription = "Show all video features in this section"
                                }
                        ) {
                            Text("All Features", fontWeight = FontWeight.Bold)
                        }
                    }
                }
                features.forEach { feat ->
                    val isSelected = selectedFeature == feat
                    val buttonText = if (titlePrefix.isNotEmpty()) "$titlePrefix${feat.title}" else feat.title
                    if (isSelected) {
                        Button(
                            onClick = {
                                onSelectFeature(null)
                                AccessibilityHelper.announceAction(view, null, "Showing all features")
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_video_feature_${feat.tag}")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    stateDescription = "Selected"
                                    contentDescription = "${feat.title} button, selected"
                                }
                        ) {
                            Text(buttonText, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                onSelectFeature(feat)
                                AccessibilityHelper.announceAction(view, null, "Showing ${feat.title}")
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_video_feature_${feat.tag}")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    stateDescription = "Not selected"
                                    contentDescription = "${feat.title} tool"
                                }
                        ) {
                            Text(buttonText, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SectionToolCard(
    title: String,
    subtitle: String,
    isHighContrast: Boolean,
    modifier: Modifier = Modifier,
    onFeatureGuide: (() -> Unit)? = null,
    featureGuideTag: String = "btn_feature_guide",
    content: @Composable () -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (isHighContrast) Color(0xFF101010) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        ),
        border = BorderStroke(
            if (isHighContrast) 2.dp else 1.dp,
            if (isHighContrast) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (onFeatureGuide != null) {
                    Spacer(Modifier.width(8.dp))
                    FeatureGuideButton(
                        featureTitle = title,
                        onClick = onFeatureGuide,
                        testTag = featureGuideTag
                    )
                }
            }
            content()
        }
    }
}
