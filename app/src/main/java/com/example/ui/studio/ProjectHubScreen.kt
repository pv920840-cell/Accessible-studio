package com.example.ui.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Transform
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.draw.clip
import androidx.compose.ui.viewinterop.AndroidView
import com.example.accessibility.AccessibilityHelper
import com.example.ui.theme.LocalHighContrast
import com.example.video.VideoPlayerManager
import com.example.video.VideoStudioFeatureButton
import kotlinx.coroutines.flow.StateFlow

@Composable
fun ProjectHubScreen(
    project: StudioProjectSummary,
    durationMs: Long,
    currentPositionMs: Long,
    isPlaying: Boolean,
    hasUnsavedChanges: Boolean,
    onTogglePreviewPlay: () -> Unit,
    onOpenAudioTool: (AudioFeatureTool) -> Unit,
    onOpenVideoTool: (VideoFeatureTool) -> Unit,
    onExportProject: () -> Unit,
    onBackToHome: () -> Unit,
    onSaveProject: () -> Unit = {},
    modifier: Modifier = Modifier,
    positionFlow: StateFlow<Long>? = null,
    onOpenVideoFeature: (VideoStudioFeatureButton) -> Unit = {},
    onOpenBatchProcessing: () -> Unit = {},
    queuedEditsCount: Int = 0,
    queuedEditsSummary: List<String> = emptyList(),
    onApplyAllQueuedEdits: () -> Unit = {},
    videoAppliedReadyToExport: Boolean = false,
    videoPlayer: VideoPlayerManager? = null,
    onOpenBin: () -> Unit = {}
) {
    val isHighContrast = LocalHighContrast.current
    val view = LocalView.current
    val isVideo = project.mediaType == ProjectMediaType.VIDEO

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(if (isHighContrast) Color.Black else MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("project_hub_header_card"),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.surface
                ),
                border = BorderStroke(
                    if (isHighContrast) 2.dp else 1.dp,
                    if (isHighContrast) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                AccessibilityHelper.announceAction(view, message = "Saving project ${project.title}")
                                onSaveProject()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_hub_save")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Save Project"
                                },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                                contentColor = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Save Project",
                                fontWeight = FontWeight.Black,
                                fontSize = 13.sp,
                                maxLines = 2,
                                softWrap = true,
                                textAlign = TextAlign.Center
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                AccessibilityHelper.announceAction(view, message = "Returning to Home Screen")
                                onBackToHome()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_hub_back_home")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Go back to Home Screen"
                                },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            border = BorderStroke(
                                if (isHighContrast) 2.dp else 1.dp,
                                if (isHighContrast) Color.White else MaterialTheme.colorScheme.outline
                            )
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Go Back to Home Screen",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                maxLines = 2,
                                softWrap = true,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = if (isVideo) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = if (isVideo) "VIDEO PROJECT" else "AUDIO PROJECT",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Black,
                                        fontSize = 10.sp,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Surface(
                                    color = if (hasUnsavedChanges) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier.testTag("hub_status_badge")
                                ) {
                                    val statusText = when {
                                        hasUnsavedChanges -> "Edited"
                                        project.statusBadge == "Saved" -> "Saved"
                                        else -> "Ready"
                                    }
                                    Text(
                                        text = statusText,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = project.title,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Black,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .testTag("hub_project_title")
                                    .semantics { heading() }
                            )
                            ProjectHubTimeText(
                                currentPositionMs = currentPositionMs,
                                durationMs = durationMs,
                                isPlaying = isPlaying,
                                positionFlow = positionFlow
                            )
                        }

                        Button(
                            onClick = {
                                AccessibilityHelper.announceAction(
                                    view,
                                    message = if (isPlaying) "Preview paused" else "Playing project preview"
                                )
                                onTogglePreviewPlay()
                            },
                            shape = CircleShape,
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("btn_hub_preview_toggle")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = if (isPlaying) "Pause preview" else "Play project preview"
                                }
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = null
                            )
                        }
                    }
                }
            }

            if (isVideo && videoPlayer != null) {
                val aspectRatio = videoPlayer.videoAspectRatio.collectAsState().value
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.Black)
                        .border(
                            if (isHighContrast) 2.dp else 1.dp,
                            if (isHighContrast) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            RoundedCornerShape(14.dp)
                        )
                        .testTag("hub_video_preview")
                        .semantics {
                            contentDescription = "Video project preview screen for ${project.title}"
                        },
                    contentAlignment = Alignment.Center
                ) {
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
                            .fillMaxSize()
                            .aspectRatio(aspectRatio.coerceIn(0.5f, 2.5f))
                    )
                }
            }

            if (queuedEditsCount > 0) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("card_hub_queued_edits"),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isHighContrast) Color(0xFF1A1A1A) else MaterialTheme.colorScheme.secondaryContainer
                    ),
                    border = BorderStroke(
                        if (isHighContrast) 2.dp else 1.dp,
                        MaterialTheme.colorScheme.secondary
                    ),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Queued Edits ($queuedEditsCount)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Black
                        )
                        queuedEditsSummary.forEach { step ->
                            Text(
                                text = "• $step",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Button(
                            onClick = {
                                AccessibilityHelper.announceAction(view, message = "Applying all $queuedEditsCount queued edits")
                                onApplyAllQueuedEdits()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_hub_apply_all_edits")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = if (isVideo) {
                                        "Apply to All. Applies all $queuedEditsCount queued edits to active video timeline."
                                    } else {
                                        "Apply to All Edits. Renders all $queuedEditsCount queued edits into final audio."
                                    }
                                },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Apply to All Edits ($queuedEditsCount)", fontWeight = FontWeight.Black)
                        }
                    }
                }
            }

            LazyVerticalGrid(
                columns = if (isVideo) GridCells.Adaptive(minSize = 160.dp) else GridCells.Fixed(1),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("hub_features_grid"),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        text = if (isVideo) "Video Editing Tools" else "Audio Editor Tools",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier
                            .padding(vertical = 2.dp)
                            .semantics { heading() }
                    )
                }

                if (isVideo) {
                    item(key = "vid_tool_auto_duck") {
                        OutlinedButton(
                            onClick = {
                                AccessibilityHelper.announceAction(view, message = "Auto-Duck")
                                onOpenVideoTool(VideoFeatureTool.AUTO_DUCK)
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                if (isHighContrast) 2.dp else 1.dp,
                                if (isHighContrast) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 68.dp)
                                .testTag("hub_video_tool_auto_duck")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Auto-Duck. Lower the music under the voice, using the voice's own measured level, and hear how far it will drop."
                                }
                        ) {
                            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = VideoFeatureTool.AUTO_DUCK.title,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = VideoFeatureTool.AUTO_DUCK.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    item(key = "vid_tool_transcript_srt") {
                        OutlinedButton(
                            onClick = {
                                AccessibilityHelper.announceAction(view, message = "Transcript and SRT")
                                onOpenVideoTool(VideoFeatureTool.TRANSCRIPT)
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                if (isHighContrast) 2.dp else 1.dp,
                                if (isHighContrast) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 68.dp)
                                .testTag("hub_video_tool_transcript")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Transcript and SRT. Edit the caption words, cut what you delete out of the video, import or export an SRT file."
                                }
                        ) {
                            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = VideoFeatureTool.TRANSCRIPT.title,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = VideoFeatureTool.TRANSCRIPT.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    items(VideoStudioFeatureButton.entries, key = { "vid_feat_${it.name}" }) { feat ->
                        OutlinedButton(
                            onClick = {
                                AccessibilityHelper.announceAction(view, message = feat.title)
                                onOpenVideoFeature(feat)
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                if (isHighContrast) 2.dp else 1.dp,
                                if (isHighContrast) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 68.dp)
                                .testTag("hub_video_feature_${feat.tag}")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "${feat.title}. ${feat.shortDescription}"
                                }
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = feat.title,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = feat.shortDescription,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                } else {
                    items(
                        listOf(
                            AudioFeatureTool.TRIM_CUT,
                            AudioFeatureTool.MULTI_TRIM,
                            AudioFeatureTool.DELETE_PART_MULTI,
                            AudioFeatureTool.SPLITTER,
                            AudioFeatureTool.AUTO_SPLITTER,
                            AudioFeatureTool.JOIN_MERGE_AUDIO,
                            AudioFeatureTool.SILENCE_TRIMMER,
                            AudioFeatureTool.STUDIO_VOICE,
                            AudioFeatureTool.FORMAT_CONVERTER,
                            AudioFeatureTool.MIX_TRACKS,
                            AudioFeatureTool.AUDIO_TIMELINE,
                            AudioFeatureTool.VOICE_OVER,
                            AudioFeatureTool.EFFECTS_CLEANING
                        ),
                        key = { it.name }
                    ) { tool ->
                        AudioLinearFeatureButtonCard(
                            title = tool.title,
                            subtitle = tool.subtitle,
                            icon = audioToolIcon(tool),
                            tag = tool.tag,
                            isHighContrast = isHighContrast,
                            onClick = { onOpenAudioTool(tool) }
                        )
                    }
                    item(key = "audio_batch_processing") {
                        AudioLinearFeatureButtonCard(
                            title = "Batch Processing",
                            subtitle = "Apply normalization, trim & effects to multiple files at once",
                            icon = Icons.Default.PlaylistAdd,
                            tag = "hub_feature_audio_batch",
                            isHighContrast = isHighContrast,
                            onClick = onOpenBatchProcessing
                        )
                    }
                    items(
                        listOf(
                            AudioFeatureTool.MUSIC_REBALANCE,
                            AudioFeatureTool.RECORD_VOICE,
                            AudioFeatureTool.TONE_GENERATOR,
                            AudioFeatureTool.INSERT_SILENCE,
                            AudioFeatureTool.CUE_POINTS,
                            AudioFeatureTool.CHAPTERS,
                            AudioFeatureTool.AB_COMPARE,
                            AudioFeatureTool.LISTENING,
                            AudioFeatureTool.AUDIO_STATS
                        ),
                        key = { it.name }
                    ) { tool ->
                        AudioLinearFeatureButtonCard(
                            title = tool.title,
                            subtitle = tool.subtitle,
                            icon = audioToolIcon(tool),
                            tag = tool.tag,
                            isHighContrast = isHighContrast,
                            onClick = { onOpenAudioTool(tool) }
                        )
                    }
                    item(key = "hub_bin") {
                        AudioLinearFeatureButtonCard(
                            title = "Bin",
                            subtitle = "Projects and exports you deleted wait here, so a wrong delete can be put back",
                            icon = Icons.Default.Delete,
                            tag = "hub_feature_bin",
                            isHighContrast = isHighContrast,
                            onClick = onOpenBin
                        )
                    }
                }
            }

            Button(
                onClick = {
                    AccessibilityHelper.announceAction(
                        view,
                        message = if (isVideo) "Export video project" else "Export audio project"
                    )
                    onExportProject()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .testTag("btn_hub_export")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = if (isVideo) "Export edited video as MP4" else "Export edited audio file"
                    },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                    contentColor = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = when {
                        isVideo && videoAppliedReadyToExport -> "Export Video (Choose Quality)"
                        isVideo -> "Export Video Project"
                        else -> "Export Audio Project"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Black
                )
            }
        }
    }
}

@Composable
private fun ProjectHubTimeText(
    currentPositionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    positionFlow: StateFlow<Long>?
) {
    val livePosMs = if (positionFlow != null) positionFlow.collectAsState().value else currentPositionMs
    val timeSemantics = if (isPlaying) {
        Modifier.clearAndSetSemantics {
            contentDescription = "Playing preview, total ${AccessibilityHelper.formatTimeSpoken(durationMs)}"
        }
    } else {
        Modifier
    }
    Text(
        text = "${AccessibilityHelper.formatTimeVisual(livePosMs)} / ${AccessibilityHelper.formatTimeVisual(durationMs)}",
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = timeSemantics
    )
}

@Composable
private fun FeatureHubCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    tag: String,
    isHighContrast: Boolean,
    accentPrimary: Boolean,
    onClick: () -> Unit
) {
    val view = LocalView.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 124.dp)
            .testTag(tag)
            .clickable(role = Role.Button, onClickLabel = title) {
                AccessibilityHelper.announceAction(view, message = title)
                onClick()
            }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = "$title. $subtitle. Double tap to select."
            },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            if (isHighContrast) 2.dp else 1.dp,
            if (isHighContrast) Color.White else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = if (accentPrimary) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (accentPrimary) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Black,
                color = if (isHighContrast) Color.White else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AudioLinearFeatureButtonCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    tag: String,
    isHighContrast: Boolean,
    onClick: () -> Unit
) {
    val view = LocalView.current
    Surface(
        onClick = {
            AccessibilityHelper.announceAction(view, message = title)
            onClick()
        },
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .testTag(tag)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = "$title. $subtitle. Double tap to select."
            },
        shape = RoundedCornerShape(16.dp),
        color = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            if (isHighContrast) 2.dp else 1.dp,
            if (isHighContrast) Color.White else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Black,
                    color = if (isHighContrast) Color.White else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun audioToolIcon(tool: AudioFeatureTool): ImageVector = when (tool) {
    AudioFeatureTool.TRIM_CUT -> Icons.Default.ContentCut
    AudioFeatureTool.MULTI_TRIM -> Icons.Default.ContentCut
    AudioFeatureTool.DELETE_PART_MULTI -> Icons.Default.ContentCut
    AudioFeatureTool.SPLITTER -> Icons.Default.Layers
    AudioFeatureTool.AUTO_SPLITTER -> Icons.Default.AutoAwesome
    AudioFeatureTool.JOIN_MERGE_AUDIO -> Icons.Default.PlaylistAdd
    AudioFeatureTool.SILENCE_TRIMMER -> Icons.Default.Waves
    AudioFeatureTool.STUDIO_VOICE -> Icons.Default.RecordVoiceOver
    AudioFeatureTool.FORMAT_CONVERTER -> Icons.Default.Transform
    AudioFeatureTool.MIX_TRACKS -> Icons.Default.Layers
    AudioFeatureTool.AUDIO_TIMELINE -> Icons.Default.Layers
    AudioFeatureTool.VOICE_OVER -> Icons.Default.RecordVoiceOver
    AudioFeatureTool.EFFECTS_CLEANING -> Icons.Default.GraphicEq
    AudioFeatureTool.MUSIC_REBALANCE -> Icons.Default.Tune
    AudioFeatureTool.RECORD_VOICE -> Icons.Default.Mic
    AudioFeatureTool.TONE_GENERATOR -> Icons.Default.Waves
    AudioFeatureTool.INSERT_SILENCE -> Icons.Default.Add
    AudioFeatureTool.CUE_POINTS -> Icons.Default.Bookmarks
    AudioFeatureTool.CHAPTERS -> Icons.Default.Bookmarks
    AudioFeatureTool.AB_COMPARE -> Icons.Default.CompareArrows
    AudioFeatureTool.LISTENING -> Icons.Default.Hearing
    AudioFeatureTool.AUDIO_STATS -> Icons.Default.Equalizer
    AudioFeatureTool.BACKING_TRACK -> Icons.Default.Mic
    AudioFeatureTool.TAKES -> Icons.Default.PlaylistAdd
    AudioFeatureTool.FULL_DAW_STUDIO -> Icons.Default.Audiotrack
}

private fun videoToolIcon(tool: VideoFeatureTool): ImageVector = when (tool) {
    VideoFeatureTool.TRIM_TIMELINE -> Icons.Default.ContentCut
    VideoFeatureTool.AUDIO_MUSIC -> Icons.Default.Mic
    VideoFeatureTool.OVERLAYS_VFX -> Icons.Default.AutoAwesome
    VideoFeatureTool.CAPTIONS -> Icons.Default.Subtitles
    VideoFeatureTool.TRANSCRIPT -> Icons.Default.Edit
    VideoFeatureTool.AUTO_DUCK -> Icons.Default.GraphicEq
    VideoFeatureTool.TRANSFORM_SPEED -> Icons.Default.Speed
    VideoFeatureTool.CONVERT_TOOLS -> Icons.Default.Transform
    VideoFeatureTool.STUDIO_VOICE -> Icons.Default.RecordVoiceOver
    VideoFeatureTool.AUDIO_TOOLS -> Icons.Default.Tune
    VideoFeatureTool.CLEAN_AUDIO -> Icons.Default.Tune
    VideoFeatureTool.FULL_VIDEO_STUDIO -> Icons.Default.Movie
}
