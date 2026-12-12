package com.example.ui.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Transform
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.TextButton
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.accessibility.AccessibilityHelper
import com.example.ui.theme.LocalHighContrast
import com.example.video.VideoStudioFeatureButton
import com.example.video.VideoToolSection

@Composable
fun AudioEditorScreen(
    activeAudioProject: StudioProjectSummary?,
    hasUnsavedChanges: Boolean,
    audioProjects: List<StudioProjectSummary>,
    onBack: () -> Unit,
    onCreateOrPickAudioProject: () -> Unit,
    onOpenExistingAudioProject: (StudioProjectSummary) -> Unit,
    onOpenAudioTool: (AudioFeatureTool) -> Unit,
    onOpenBatchProcessing: () -> Unit,
    onSaveProject: () -> Unit,
    onExportAudio: () -> Unit,
    modifier: Modifier = Modifier,
    queuedEditsCount: Int = 0,
    queuedEditsSummary: List<String> = emptyList(),
    onApplyAllQueuedEdits: () -> Unit = {},
    onRenameProject: (StudioProjectSummary, String) -> Unit = { _, _ -> },
    onChangeProjectType: (StudioProjectSummary, ProjectMediaType) -> Unit = { _, _ -> },
    onDeleteProject: (StudioProjectSummary) -> Unit = {},
    onShareProject: ((StudioProjectSummary) -> Unit)? = null
) {
    val isHighContrast = LocalHighContrast.current
    val context = LocalContext.current
    val view = LocalView.current
    var detailsTarget by remember { mutableStateOf<StudioProjectSummary?>(null) }
    var typeTarget by remember { mutableStateOf<StudioProjectSummary?>(null) }
    var renameTarget by remember { mutableStateOf<StudioProjectSummary?>(null) }
    var deleteTarget by remember { mutableStateOf<StudioProjectSummary?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(if (isHighContrast) Color.Black else MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                IconButton(
                    onClick = {
                        AccessibilityHelper.announceAction(view, message = "Returning to Home Screen")
                        onBack()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("btn_audio_editor_back")
                        .semantics {
                            role = Role.Button
                            contentDescription = "Go back to Home Screen"
                        }
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Audio Editor",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Black,
                        color = if (isHighContrast) Color.White else MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier
                            .testTag("audio_editor_title")
                            .semantics { heading() }
                    )
                    Text(
                        text = "Choose an audio feature or manage your audio project",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isHighContrast) Color(0xFFE2E8F0) else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("audio_editor_tools_list"),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                if (activeAudioProject != null) {
                    item(key = "active_audio_project_card") {
                        ActiveCategoryProjectCard(
                            title = activeAudioProject.title,
                            statusText = when {
                                hasUnsavedChanges -> "Edited"
                                activeAudioProject.statusBadge == "Saved" -> "Saved"
                                else -> "Ready"
                            },
                            isHighContrast = isHighContrast,
                            saveTag = "btn_audio_editor_save_project",
                            exportTag = "btn_audio_editor_export",
                            exportLabel = "Export Audio",
                            onSaveProject = onSaveProject,
                            onExport = onExportAudio
                        )
                    }
                }

                if (queuedEditsCount > 0) {
                    item(key = "queued_audio_edits_card") {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("card_audio_editor_queued_edits"),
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
                                        .testTag("btn_audio_editor_apply_all_edits")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Apply to All Edits. Renders all $queuedEditsCount queued edits into final audio."
                                        },
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("Apply to All Edits ($queuedEditsCount)", fontWeight = FontWeight.Black)
                                }
                            }
                        }
                    }
                }

                item(key = "btn_audio_pick_or_create") {
                    Button(
                        onClick = {
                            AccessibilityHelper.announceAction(view, message = "Create or pick audio project")
                            onCreateOrPickAudioProject()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("btn_audio_editor_pick_project")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Create or Open Audio Project. Pick an audio file or start a blank audio canvas."
                            },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                            contentColor = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (activeAudioProject == null) "Create or Pick Audio Project" else "Open or Create Another Audio Project",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Black
                        )
                    }
                }

                item(key = "audio_tool_trim") {
                    CategoryFeatureButton(
                        title = "Trim",
                        subtitle = AudioFeatureTool.TRIM_CUT.subtitle,
                        icon = Icons.Default.ContentCut,
                        isHighContrast = isHighContrast,
                        tag = "btn_audio_editor_trim",
                        onClick = { onOpenAudioTool(AudioFeatureTool.TRIM_CUT) }
                    )
                }

                item(key = "audio_tool_multi_trim") {
                    CategoryFeatureButton(
                        title = AudioFeatureTool.MULTI_TRIM.title,
                        subtitle = AudioFeatureTool.MULTI_TRIM.subtitle,
                        icon = Icons.Default.ContentCut,
                        isHighContrast = isHighContrast,
                        tag = "btn_audio_editor_multi_trim",
                        onClick = { onOpenAudioTool(AudioFeatureTool.MULTI_TRIM) }
                    )
                }

                item(key = "audio_tool_delete_part_multi") {
                    CategoryFeatureButton(
                        title = AudioFeatureTool.DELETE_PART_MULTI.title,
                        subtitle = AudioFeatureTool.DELETE_PART_MULTI.subtitle,
                        icon = Icons.Default.ContentCut,
                        isHighContrast = isHighContrast,
                        tag = "btn_audio_editor_delete_part_multi",
                        onClick = { onOpenAudioTool(AudioFeatureTool.DELETE_PART_MULTI) }
                    )
                }

                item(key = "audio_tool_splitter") {
                    CategoryFeatureButton(
                        title = AudioFeatureTool.SPLITTER.title,
                        subtitle = AudioFeatureTool.SPLITTER.subtitle,
                        icon = Icons.Default.Layers,
                        isHighContrast = isHighContrast,
                        tag = "btn_audio_editor_splitter",
                        onClick = { onOpenAudioTool(AudioFeatureTool.SPLITTER) }
                    )
                }

                item(key = "audio_tool_auto_splitter") {
                    CategoryFeatureButton(
                        title = AudioFeatureTool.AUTO_SPLITTER.title,
                        subtitle = AudioFeatureTool.AUTO_SPLITTER.subtitle,
                        icon = Icons.Default.AutoAwesome,
                        isHighContrast = isHighContrast,
                        tag = "btn_audio_editor_auto_splitter",
                        onClick = { onOpenAudioTool(AudioFeatureTool.AUTO_SPLITTER) }
                    )
                }

                item(key = "audio_tool_join_merge") {
                    CategoryFeatureButton(
                        title = AudioFeatureTool.JOIN_MERGE_AUDIO.title,
                        subtitle = AudioFeatureTool.JOIN_MERGE_AUDIO.subtitle,
                        icon = Icons.Default.PlaylistAdd,
                        isHighContrast = isHighContrast,
                        tag = "btn_audio_editor_join_merge",
                        onClick = { onOpenAudioTool(AudioFeatureTool.JOIN_MERGE_AUDIO) }
                    )
                }

                item(key = "audio_tool_silence_trimmer") {
                    CategoryFeatureButton(
                        title = AudioFeatureTool.SILENCE_TRIMMER.title,
                        subtitle = AudioFeatureTool.SILENCE_TRIMMER.subtitle,
                        icon = Icons.Default.Waves,
                        isHighContrast = isHighContrast,
                        tag = "btn_audio_editor_silence_trimmer",
                        onClick = { onOpenAudioTool(AudioFeatureTool.SILENCE_TRIMMER) }
                    )
                }

                item(key = "audio_tool_format_converter") {
                    CategoryFeatureButton(
                        title = AudioFeatureTool.FORMAT_CONVERTER.title,
                        subtitle = AudioFeatureTool.FORMAT_CONVERTER.subtitle,
                        icon = Icons.Default.Transform,
                        isHighContrast = isHighContrast,
                        tag = "btn_audio_editor_format_converter",
                        onClick = { onOpenAudioTool(AudioFeatureTool.FORMAT_CONVERTER) }
                    )
                }

                item(key = "audio_tool_mix") {
                    CategoryFeatureButton(
                        title = "Mix",
                        subtitle = AudioFeatureTool.MIX_TRACKS.subtitle,
                        icon = Icons.Default.Layers,
                        isHighContrast = isHighContrast,
                        tag = "btn_audio_editor_mix",
                        onClick = { onOpenAudioTool(AudioFeatureTool.MIX_TRACKS) }
                    )
                }

                item(key = "audio_tool_voice_over") {
                    CategoryFeatureButton(
                        title = "Voice Over & Auto-Ducking",
                        subtitle = AudioFeatureTool.VOICE_OVER.subtitle,
                        icon = Icons.Default.RecordVoiceOver,
                        isHighContrast = isHighContrast,
                        tag = "btn_audio_editor_voice_over",
                        onClick = { onOpenAudioTool(AudioFeatureTool.VOICE_OVER) }
                    )
                }

                item(key = "audio_tool_effects") {
                    CategoryFeatureButton(
                        title = "Effects",
                        subtitle = AudioFeatureTool.EFFECTS_CLEANING.subtitle,
                        icon = Icons.Default.GraphicEq,
                        isHighContrast = isHighContrast,
                        tag = "btn_audio_editor_effects",
                        onClick = { onOpenAudioTool(AudioFeatureTool.EFFECTS_CLEANING) }
                    )
                }

                item(key = "audio_tool_batch") {
                    CategoryFeatureButton(
                        title = "Batch Processing",
                        subtitle = "Normalize, trim & apply effects to multiple audio files at once",
                        icon = Icons.Default.PlaylistAdd,
                        isHighContrast = isHighContrast,
                        tag = "btn_audio_editor_batch",
                        onClick = onOpenBatchProcessing
                    )
                }

                item(key = "audio_tool_rebalance") {
                    CategoryFeatureButton(
                        title = "Music Rebalance & Stems",
                        subtitle = AudioFeatureTool.MUSIC_REBALANCE.subtitle,
                        icon = Icons.Default.Tune,
                        isHighContrast = isHighContrast,
                        tag = "btn_audio_editor_music_rebalance",
                        onClick = { onOpenAudioTool(AudioFeatureTool.MUSIC_REBALANCE) }
                    )
                }

                item(key = "audio_tool_record") {
                    CategoryFeatureButton(
                        title = "Voice Recorder",
                        subtitle = AudioFeatureTool.RECORD_VOICE.subtitle,
                        icon = Icons.Default.Mic,
                        isHighContrast = isHighContrast,
                        tag = "btn_audio_editor_record",
                        onClick = { onOpenAudioTool(AudioFeatureTool.RECORD_VOICE) }
                    )
                }

                item(key = "audio_tool_tone_generator") {
                    CategoryFeatureButton(
                        title = AudioFeatureTool.TONE_GENERATOR.title,
                        subtitle = AudioFeatureTool.TONE_GENERATOR.subtitle,
                        icon = Icons.Default.Waves,
                        isHighContrast = isHighContrast,
                        tag = "btn_audio_editor_tone_generator",
                        onClick = { onOpenAudioTool(AudioFeatureTool.TONE_GENERATOR) }
                    )
                }

                item(key = "audio_tool_insert_silence") {
                    CategoryFeatureButton(
                        title = AudioFeatureTool.INSERT_SILENCE.title,
                        subtitle = AudioFeatureTool.INSERT_SILENCE.subtitle,
                        icon = Icons.Default.Add,
                        isHighContrast = isHighContrast,
                        tag = "btn_audio_editor_insert_silence",
                        onClick = { onOpenAudioTool(AudioFeatureTool.INSERT_SILENCE) }
                    )
                }

                item(key = "audio_tool_cue_points") {
                    CategoryFeatureButton(
                        title = AudioFeatureTool.CUE_POINTS.title,
                        subtitle = AudioFeatureTool.CUE_POINTS.subtitle,
                        icon = Icons.Default.Bookmarks,
                        isHighContrast = isHighContrast,
                        tag = "btn_audio_editor_cue_points",
                        onClick = { onOpenAudioTool(AudioFeatureTool.CUE_POINTS) }
                    )
                }

                item(key = "audio_tool_audio_stats") {
                    CategoryFeatureButton(
                        title = AudioFeatureTool.AUDIO_STATS.title,
                        subtitle = AudioFeatureTool.AUDIO_STATS.subtitle,
                        icon = Icons.Default.Equalizer,
                        isHighContrast = isHighContrast,
                        tag = "btn_audio_editor_stats",
                        onClick = { onOpenAudioTool(AudioFeatureTool.AUDIO_STATS) }
                    )
                }

                if (audioProjects.isNotEmpty()) {
                    item(key = "saved_audio_projects_header") {
                        Text(
                            text = "Saved Audio Projects",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier
                                .padding(top = 6.dp, bottom = 2.dp)
                                .semantics { heading() }
                        )
                    }
                    items(audioProjects, key = { "audio_proj_${it.id}" }) { proj ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    AccessibilityHelper.announceAction(view, message = "Loading ${proj.title}")
                                    onOpenExistingAudioProject(proj)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 52.dp)
                                    .testTag("btn_audio_editor_saved_${proj.id}")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = "${proj.title}, saved audio project, status ${proj.statusBadge}"
                                    },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.Audiotrack, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = proj.title,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = proj.statusBadge,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            ProjectItemMenuButton(
                                project = proj,
                                onProjectDetails = { detailsTarget = proj },
                                onProjectType = { typeTarget = proj },
                                onRename = { renameTarget = proj },
                                onDelete = { deleteTarget = proj },
                                onShare = {
                                    if (onShareProject != null) {
                                        onShareProject(proj)
                                    } else {
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, "${proj.title} (${proj.mediaType.label} Project) — Accessible Studio")
                                        }
                                        context.startActivity(
                                            Intent.createChooser(shareIntent, "Share ${proj.title}").apply {
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                        )
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    ProjectItemActionDialogs(
        detailsTarget = detailsTarget,
        typeTarget = typeTarget,
        renameTarget = renameTarget,
        deleteTarget = deleteTarget,
        onDismissDetails = { detailsTarget = null },
        onDismissType = { typeTarget = null },
        onConfirmType = { proj, newType ->
            onChangeProjectType(proj, newType)
            typeTarget = null
        },
        onDismissRename = { renameTarget = null },
        onConfirmRename = { proj, newName ->
            onRenameProject(proj, newName)
            renameTarget = null
        },
        onDismissDelete = { deleteTarget = null },
        onConfirmDelete = { proj ->
            onDeleteProject(proj)
            deleteTarget = null
        }
    )
}

@Composable
fun VideoEditorScreen(
    activeVideoProject: StudioProjectSummary?,
    hasUnsavedChanges: Boolean,
    videoProjects: List<StudioProjectSummary>,
    onBack: () -> Unit,
    onCreateOrPickVideoProject: () -> Unit,
    onOpenExistingVideoProject: (StudioProjectSummary) -> Unit,
    onOpenVideoTool: (VideoFeatureTool) -> Unit,
    onSaveProject: () -> Unit,
    onExportVideo: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenVideoFeature: (VideoStudioFeatureButton) -> Unit = { onOpenVideoTool(it.toParentTool()) },
    onRenameProject: (StudioProjectSummary, String) -> Unit = { _, _ -> },
    onChangeProjectType: (StudioProjectSummary, ProjectMediaType) -> Unit = { _, _ -> },
    onDeleteProject: (StudioProjectSummary) -> Unit = {},
    onShareProject: ((StudioProjectSummary) -> Unit)? = null,
    queuedEditsCount: Int = 0,
    queuedEditsSummary: List<String> = emptyList(),
    onApplyAllQueuedEdits: () -> Unit = {}
) {
    val isHighContrast = LocalHighContrast.current
    val context = LocalContext.current
    val view = LocalView.current
    var detailsTarget by remember { mutableStateOf<StudioProjectSummary?>(null) }
    var typeTarget by remember { mutableStateOf<StudioProjectSummary?>(null) }
    var renameTarget by remember { mutableStateOf<StudioProjectSummary?>(null) }
    var deleteTarget by remember { mutableStateOf<StudioProjectSummary?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(if (isHighContrast) Color.Black else MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                IconButton(
                    onClick = {
                        AccessibilityHelper.announceAction(view, message = "Returning to Home Screen")
                        onBack()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("btn_video_editor_back")
                        .semantics {
                            role = Role.Button
                            contentDescription = "Go back to Home Screen"
                        }
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Video Editor",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Black,
                        color = if (isHighContrast) Color.White else MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier
                            .testTag("video_editor_title")
                            .semantics { heading() }
                    )
                    Text(
                        text = "Choose a video editing feature or manage your video project",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isHighContrast) Color(0xFFE2E8F0) else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("video_editor_tools_list"),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                if (activeVideoProject != null) {
                    item(key = "active_video_project_card") {
                        ActiveCategoryProjectCard(
                            title = activeVideoProject.title,
                            statusText = when {
                                hasUnsavedChanges -> "Edited"
                                activeVideoProject.statusBadge == "Saved" -> "Saved"
                                else -> "Ready"
                            },
                            isHighContrast = isHighContrast,
                            saveTag = "btn_video_editor_save_project",
                            exportTag = "btn_video_editor_export",
                            exportLabel = "Export Video",
                            onSaveProject = onSaveProject,
                            onExport = onExportVideo
                        )
                    }
                }

                if (queuedEditsCount > 0) {
                    item(key = "queued_video_edits_card") {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("card_video_editor_queued_edits"),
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
                                        .testTag("btn_video_editor_apply_all_edits")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Apply to All. Applies all $queuedEditsCount queued edits to active video."
                                        },
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("Apply to All Edits ($queuedEditsCount)", fontWeight = FontWeight.Black)
                                }
                            }
                        }
                    }
                }

                item(key = "btn_video_pick_or_create") {
                    Button(
                        onClick = {
                            AccessibilityHelper.announceAction(view, message = "Create or pick video project")
                            onCreateOrPickVideoProject()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("btn_video_editor_pick_project")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Create or Pick Video Project. Select a video clip or generate a sample demo clip."
                            },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                            contentColor = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (activeVideoProject == null) "Create or Pick Video Project" else "Switch or Create Another Video Project",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Black
                        )
                    }
                }

                item(key = "btn_video_timeline_hub_entry") {
                    OutlinedButton(
                        onClick = {
                            AccessibilityHelper.announceAction(view, message = "Opening Multi-Track Timeline Hub")
                            onOpenVideoFeature(VideoStudioFeatureButton.MULTI_TRACK_TIMELINE)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("btn_video_editor_open_timeline_hub")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Open Timeline Hub. Multi-Track Timeline with grouped editing tools and auto-queue workflow."
                            },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(
                            if (isHighContrast) 2.dp else 1.5.dp,
                            MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Icon(Icons.Default.Layers, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Open Timeline Hub (Multi-Track & Grouped Tools)",
                            fontWeight = FontWeight.Black
                        )
                    }
                }

                items(VideoStudioFeatureButton.entries, key = { it.name }) { feat ->
                    CategoryFeatureButton(
                        title = feat.title,
                        subtitle = feat.shortDescription,
                        icon = videoFeatureIcon(feat),
                        isHighContrast = isHighContrast,
                        tag = "btn_video_editor_feature_${feat.tag}",
                        spokenDescription = "${feat.title}. ${feat.shortDescription} Double tap to select.",
                        onClick = { onOpenVideoFeature(feat) }
                    )
                }

                if (videoProjects.isNotEmpty()) {
                    item(key = "saved_video_projects_header") {
                        Text(
                            text = "Saved Video Projects",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier
                                .padding(top = 6.dp, bottom = 2.dp)
                                .semantics { heading() }
                        )
                    }
                    items(videoProjects, key = { "video_proj_${it.id}" }) { proj ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    AccessibilityHelper.announceAction(view, message = "Loading ${proj.title}")
                                    onOpenExistingVideoProject(proj)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 52.dp)
                                    .testTag("btn_video_editor_saved_${proj.id}")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = "${proj.title}, saved video project, status ${proj.statusBadge}"
                                    },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.Movie, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = proj.title,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = proj.statusBadge,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            ProjectItemMenuButton(
                                project = proj,
                                onProjectDetails = { detailsTarget = proj },
                                onProjectType = { typeTarget = proj },
                                onRename = { renameTarget = proj },
                                onDelete = { deleteTarget = proj },
                                onShare = {
                                    if (onShareProject != null) {
                                        onShareProject(proj)
                                    } else {
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, "${proj.title} (${proj.mediaType.label} Project) — Accessible Studio")
                                        }
                                        context.startActivity(
                                            Intent.createChooser(shareIntent, "Share ${proj.title}").apply {
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                        )
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    ProjectItemActionDialogs(
        detailsTarget = detailsTarget,
        typeTarget = typeTarget,
        renameTarget = renameTarget,
        deleteTarget = deleteTarget,
        onDismissDetails = { detailsTarget = null },
        onDismissType = { typeTarget = null },
        onConfirmType = { proj, newType ->
            onChangeProjectType(proj, newType)
            typeTarget = null
        },
        onDismissRename = { renameTarget = null },
        onConfirmRename = { proj, newName ->
            onRenameProject(proj, newName)
            renameTarget = null
        },
        onDismissDelete = { deleteTarget = null },
        onConfirmDelete = { proj ->
            onDeleteProject(proj)
            deleteTarget = null
        }
    )
}

@Composable
fun AudioToolSourcePromptDialog(
    selectedTool: AudioFeatureTool,
    onPickAudioFile: () -> Unit,
    onStartBlankAudio: () -> Unit,
    onDismiss: () -> Unit
) {
    val view = LocalView.current
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("dialog_audio_source_prompt"),
        title = {
            Text(
                text = "Open Audio for ${selectedTool.title}",
                fontWeight = FontWeight.Black
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Pick an audio file from your phone or start a blank canvas to open ${selectedTool.title}.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Button(
                    onClick = {
                        AccessibilityHelper.announceAction(view, message = "Pick audio file")
                        onPickAudioFile()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_prompt_pick_audio_file")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Pick Audio File"
                        },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Pick Audio File", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = {
                        AccessibilityHelper.announceAction(view, message = "Starting blank audio canvas")
                        onStartBlankAudio()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_prompt_blank_audio")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Start Blank Audio Canvas"
                        },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Start Blank Audio Canvas", fontWeight = FontWeight.Bold)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                AccessibilityHelper.announceAction(view, message = "Cancelled")
                onDismiss()
            }) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun VideoToolSourcePromptDialog(
    selectedTool: VideoFeatureTool,
    onPickVideoFile: () -> Unit,
    onStartDemoVideo: () -> Unit,
    onDismiss: () -> Unit,
    selectedFeatureTitle: String? = null
) {
    val label = selectedFeatureTitle ?: selectedTool.title
    val view = LocalView.current
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("dialog_video_source_prompt"),
        title = {
            Text(
                text = "Select Video for $label",
                fontWeight = FontWeight.Black
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Pick a video file from your device or start with a sample demo video clip for $label.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Button(
                    onClick = {
                        AccessibilityHelper.announceAction(view, message = "Pick video file")
                        onPickVideoFile()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_prompt_pick_video_file")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Pick Video File"
                        },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Pick Video File", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = {
                        AccessibilityHelper.announceAction(view, message = "Starting sample demo video")
                        onStartDemoVideo()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_prompt_demo_video")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Start Sample Demo Video"
                        },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Start Sample Demo Video", fontWeight = FontWeight.Bold)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                AccessibilityHelper.announceAction(view, message = "Cancelled")
                onDismiss()
            }) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun ActiveCategoryProjectCard(
    title: String,
    statusText: String,
    isHighContrast: Boolean,
    saveTag: String,
    exportTag: String,
    exportLabel: String,
    onSaveProject: () -> Unit,
    onExport: () -> Unit
) {
    val view = LocalView.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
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
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Black,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        AccessibilityHelper.announceAction(view, message = "Saving project $title")
                        onSaveProject()
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag(saveTag)
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Save Project"
                        },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save Project", fontWeight = FontWeight.Black, maxLines = 2, textAlign = TextAlign.Center)
                }
                OutlinedButton(
                    onClick = {
                        AccessibilityHelper.announceAction(view, message = exportLabel)
                        onExport()
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag(exportTag)
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = exportLabel
                        },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(exportLabel, fontWeight = FontWeight.Bold, maxLines = 2, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
private fun CategoryFeatureButton(
    title: String,
    subtitle: String,
    icon: ImageVector,
    isHighContrast: Boolean,
    tag: String,
    spokenDescription: String = "$title. $subtitle. Tap to select.",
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
                contentDescription = spokenDescription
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
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun videoFeatureIcon(feat: VideoStudioFeatureButton): ImageVector = when (feat.section) {
    VideoToolSection.TIMELINE -> Icons.Default.ContentCut
    VideoToolSection.AUDIO_MUSIC -> Icons.Default.Mic
    VideoToolSection.OVERLAYS -> Icons.Default.AutoAwesome
    VideoToolSection.TRANSFORM -> Icons.Default.Speed
    VideoToolSection.TOOLS -> Icons.Default.Transform
}
