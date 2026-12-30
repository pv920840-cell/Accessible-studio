package com.example.ui.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import android.content.Intent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Help
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.accessibility.AccessibilityHelper
import com.example.ui.theme.LocalHighContrast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun StudioHomeScreen(
    projects: List<StudioProjectSummary>,
    onCreateNewProject: () -> Unit,
    onOpenExistingProject: (StudioProjectSummary) -> Unit,
    onOpenExports: () -> Unit,
    onOpenAbout: () -> Unit = {},
    onOpenRecordingSettings: () -> Unit = {},
    onOpenSettings: () -> Unit,
    onOpenWhatsNew: () -> Unit,
    onOpenHelp: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenAudioEditor: () -> Unit = {},
    onOpenVideoEditor: () -> Unit = {},
    hasActiveProject: Boolean = false,
    activeProjectTitle: String? = null,
    onSaveActiveProject: () -> Unit = {},
    onResumeActiveProject: () -> Unit = {},
    onRenameProject: (StudioProjectSummary, String) -> Unit = { _, _ -> },
    onChangeProjectType: (StudioProjectSummary, ProjectMediaType) -> Unit = { _, _ -> },
    onDeleteProject: (StudioProjectSummary) -> Unit = {},
    onDeleteProjects: (List<StudioProjectSummary>) -> Unit = {},
    onShareProject: ((StudioProjectSummary) -> Unit)? = null,
    onOpenBin: () -> Unit = {}
) {
    val isHighContrast = LocalHighContrast.current
    val context = LocalContext.current
    val view = LocalView.current
    var showExistingProjects by remember { mutableStateOf(true) }
    var detailsTarget by remember { mutableStateOf<StudioProjectSummary?>(null) }
    var typeTarget by remember { mutableStateOf<StudioProjectSummary?>(null) }
    var renameTarget by remember { mutableStateOf<StudioProjectSummary?>(null) }
    var deleteTarget by remember { mutableStateOf<StudioProjectSummary?>(null) }
    var selectMode by remember { mutableStateOf(false) }
    val selectedProjectIds = remember { mutableStateListOf<String>() }
    var bulkDeleteTargets by remember { mutableStateOf<List<StudioProjectSummary>?>(null) }

    LaunchedEffect(Unit) {
        AccessibilityHelper.announceForAccessibility(
            view,
            "Welcome to Accessible Studio developed by Venus Patel"
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(if (isHighContrast) Color.Black else MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .testTag("home_projects_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "home_hero") {
                // Hero Studio Banner + Prominent Create Project CTA
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_hero_card"),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(
                        if (isHighContrast) 2.dp else 1.dp,
                        if (isHighContrast) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                    ),
                    color = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.surface
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                if (isHighContrast) {
                                    Brush.linearGradient(listOf(Color.Black, Color(0xFF101010)))
                                } else {
                                    Brush.linearGradient(
                                        listOf(
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                                            MaterialTheme.colorScheme.surface
                                        )
                                    )
                                }
                            )
                            .padding(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "ACCESSIBLE STUDIO • 100% OFFLINE",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Black,
                                    letterSpacing = 1.sp,
                                    color = if (isHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Welcome to Accessible Studio developed by Venus Patel",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Black,
                                    color = if (isHighContrast) Color.White else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier
                                        .testTag("home_welcome_text")
                                        .semantics {
                                            heading()
                                            contentDescription = "Welcome to Accessible Studio developed by Venus Patel"
                                        }
                                )
                                Text(
                                    text = "Create & Edit Audio or Video",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isHighContrast) Color(0xFFDDEEFF) else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            // Prominent Create Project Primary CTA
                            Button(
                                onClick = {
                                    AccessibilityHelper.announceAction(view, message = "Create Project")
                                    onCreateNewProject()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_home_create_project")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = "Create Project. Start a new audio or video editing project."
                                    },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                                    contentColor = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Create Project",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }
                    }
                }
            }

            item(key = "home_categories") {
                // Accessible Category Buttons: Audio Editor | Video Editor
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HomeCategoryButton(
                        title = "Audio Editor",
                        subtitle = "Trim, Mix, Batch, Effects",
                        icon = Icons.Default.Audiotrack,
                        tag = "btn_home_audio_editor",
                        isHighContrast = isHighContrast,
                        spokenDescription = "Audio Editor. Open accessible buttons for Trim, Mix, Effects, Batch Processing, Stem Extractor, and Voice Recorder.",
                        onClick = onOpenAudioEditor,
                        modifier = Modifier.weight(1f)
                    )
                    HomeCategoryButton(
                        title = "Video Editor",
                        subtitle = "Trim, Overlays, MP4",
                        icon = Icons.Default.Movie,
                        tag = "btn_home_video_editor",
                        isHighContrast = isHighContrast,
                        spokenDescription = "Video Editor. Access video editing tools and projects.",
                        onClick = onOpenVideoEditor,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (hasActiveProject) {
                item(key = "home_active_project_actions") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                AccessibilityHelper.announceAction(view, message = "Saving project ${activeProjectTitle ?: ""}".trim())
                                onSaveActiveProject()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_home_save_project")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Save Project ${activeProjectTitle ?: ""}".trim()
                                },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Save Project", fontWeight = FontWeight.Black, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                AccessibilityHelper.announceAction(view, message = "Resuming ${activeProjectTitle ?: "active project"}")
                                onResumeActiveProject()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_home_resume_project")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Resume active project ${activeProjectTitle ?: ""}".trim()
                                },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = activeProjectTitle ?: "Resume Active Project",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            item(key = "home_secondary_nav") {
                // Secondary Navigation Row: Exports | Settings
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HomeSecondaryNavButton(
                        label = "Exports",
                        icon = Icons.Default.FolderOpen,
                        tag = "btn_home_exports",
                        isHighContrast = isHighContrast,
                        onClick = onOpenExports,
                        modifier = Modifier.weight(1f)
                    )
                    HomeSecondaryNavButton(
                        label = "Settings",
                        icon = Icons.Default.Settings,
                        tag = "btn_home_settings",
                        isHighContrast = isHighContrast,
                        onClick = onOpenSettings,
                        modifier = Modifier.weight(1f)
                    )
                    HomeSecondaryNavButton(
                        label = "Bin",
                        icon = Icons.Default.Delete,
                        tag = "btn_home_bin",
                        isHighContrast = isHighContrast,
                        onClick = onOpenBin,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item(key = "home_existing_projects_toggle") {
                // Button-Based Existing Projects Toggle Header (Not Plain Heading Alone)
                Surface(
                    onClick = {
                        val next = !showExistingProjects
                        showExistingProjects = next
                        AccessibilityHelper.announceAction(
                            view,
                            message = "Existing Projects ${if (next) "expanded" else "collapsed"}"
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_home_existing_projects")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            stateDescription = if (showExistingProjects) "Expanded" else "Collapsed"
                            contentDescription = "Existing Projects, ${projects.size} items. ${if (showExistingProjects) "Double tap to collapse" else "Double tap to expand"}"
                        },
                    shape = RoundedCornerShape(12.dp),
                    color = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(
                        1.dp,
                        if (isHighContrast) Color.White else MaterialTheme.colorScheme.outlineVariant
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Existing Projects (${projects.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Black,
                            color = if (isHighContrast) Color.White else MaterialTheme.colorScheme.onBackground
                        )
                        Icon(
                            imageVector = if (showExistingProjects) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null
                        )
                    }
                }
            }

            if (showExistingProjects) {
                if (projects.isNotEmpty()) {
                    item(key = "home_project_selection_controls") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (!selectMode) {
                                OutlinedButton(
                                    onClick = {
                                        selectMode = true
                                        selectedProjectIds.clear()
                                        AccessibilityHelper.announceAction(
                                            view,
                                            message = "Selection mode on. ${projects.size} projects. Each project is now a checkbox. " +
                                                "Choose the projects to delete, then press Delete selected."
                                        )
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_select_projects")
                                ) {
                                    Text("Select projects", fontWeight = FontWeight.Bold)
                                }
                            } else {
                                Text(
                                    text = "${selectedProjectIds.size} of ${projects.size} selected",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isHighContrast) Color.White else MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.semantics { contentDescription = "${selectedProjectIds.size} of ${projects.size} projects selected" }
                                )
                                OutlinedButton(
                                    onClick = {
                                        selectedProjectIds.clear()
                                        selectedProjectIds.addAll(projects.map { it.id })
                                        AccessibilityHelper.announceAction(
                                            view,
                                            message = "All ${projects.size} projects selected. Press Delete selected to delete them."
                                        )
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_select_all_projects")
                                ) {
                                    Text("Select all")
                                }
                                OutlinedButton(
                                    onClick = {
                                        selectedProjectIds.clear()
                                        AccessibilityHelper.announceAction(view, message = "Selection cleared. Nothing is selected.")
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_clear_project_selection")
                                ) {
                                    Text("Clear selection")
                                }
                                Button(
                                    onClick = {
                                        val chosen = projects.filter { it.id in selectedProjectIds }
                                        if (chosen.isNotEmpty()) {
                                            bulkDeleteTargets = chosen
                                        }
                                    },
                                    enabled = selectedProjectIds.isNotEmpty(),
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_delete_selected_projects")
                                ) {
                                    Text("Delete selected (${selectedProjectIds.size})", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = {
                                        selectMode = false
                                        selectedProjectIds.clear()
                                        AccessibilityHelper.announceAction(view, message = "Selection cancelled. The projects are unchanged.")
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_cancel_project_selection")
                                ) {
                                    Text("Cancel selection")
                                }
                            }
                        }
                    }
                }
                if (projects.isEmpty()) {
                    item(key = "home_empty_projects") {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("home_empty_projects_card"),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isHighContrast) Color(0xFF121212) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                            ),
                            border = BorderStroke(
                                1.dp,
                                if (isHighContrast) Color.White else MaterialTheme.colorScheme.outlineVariant
                            ),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Audiotrack,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(36.dp)
                                )
                                Text(
                                    text = "No Existing Projects Yet",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Tap Create Project or Audio Editor / Video Editor above to get started.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(projects, key = { it.id }) { project ->
                        ProjectSummaryCard(
                            project = project,
                            isHighContrast = isHighContrast,
                            selectMode = selectMode,
                            selected = selectedProjectIds.contains(project.id),
                            onToggleSelected = {
                                if (selectedProjectIds.contains(project.id)) {
                                    selectedProjectIds.remove(project.id)
                                } else {
                                    selectedProjectIds.add(project.id)
                                }
                                val nowSelected = selectedProjectIds.contains(project.id)
                                AccessibilityHelper.announceAction(
                                    view,
                                    message = "${project.title} " + (if (nowSelected) "selected" else "not selected") +
                                        ", ${selectedProjectIds.size} of ${projects.size} selected"
                                )
                            },
                            onClick = { onOpenExistingProject(project) },
                            onOpenDetails = { detailsTarget = project },
                            onOpenType = { typeTarget = project },
                            onOpenRename = { renameTarget = project },
                            onOpenDelete = { deleteTarget = project },
                            onShareProject = {
                                if (onShareProject != null) {
                                    onShareProject(project)
                                } else {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(
                                            Intent.EXTRA_TEXT,
                                            "${project.title} (${project.mediaType.label} Project) — Accessible Studio"
                                        )
                                    }
                                    context.startActivity(
                                        Intent.createChooser(shareIntent, "Share ${project.title}").apply {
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

    bulkDeleteTargets?.let { targets ->
        BulkDeleteProjectsDialog(
            projects = targets,
            onDismiss = { bulkDeleteTargets = null },
            onConfirm = {
                onDeleteProjects(targets)
                selectMode = false
                selectedProjectIds.clear()
                bulkDeleteTargets = null
            }
        )
    }
}

@Composable
private fun BulkDeleteProjectsDialog(
    projects: List<StudioProjectSummary>,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val view = LocalView.current
    val noun = if (projects.size == 1) "project" else "projects"
    val names = buildString {
        append(projects.take(5).joinToString(", ") { it.title })
        if (projects.size > 5) {
            append(" and ")
            append(projects.size - 5)
            append(" more")
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("dialog_bulk_delete_projects"),
        title = { Text("Delete ${projects.size} $noun?", fontWeight = FontWeight.Black) },
        text = {
            Text(
                text = "This deletes ${projects.size} saved $noun and the files behind them: $names. " +
                    "They wait in the Bin, where you can put them back. Delete them, or keep them?",
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    AccessibilityHelper.announceAction(view, message = "Deleted ${projects.size} $noun")
                    onConfirm()
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.heightIn(min = 48.dp).testTag("btn_confirm_bulk_delete_projects")
            ) {
                Text("Delete ${projects.size} $noun")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp).testTag("btn_keep_bulk_delete_projects")
            ) {
                Text("Keep them")
            }
        }
    )
}

@Composable
private fun HomeCategoryButton(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tag: String,
    isHighContrast: Boolean,
    spokenDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    Surface(
        onClick = {
            AccessibilityHelper.announceAction(view, message = title)
            onClick()
        },
        modifier = modifier
            .heightIn(min = 56.dp)
            .testTag(tag)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = spokenDescription
            },
        shape = RoundedCornerShape(14.dp),
        color = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
        border = BorderStroke(
            if (isHighContrast) 2.dp else 1.5.dp,
            if (isHighContrast) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(34.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (isHighContrast) Color.White else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (isHighContrast) Color(0xFFE2E8F0) else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun HomeSecondaryNavButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tag: String,
    isHighContrast: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    Surface(
        onClick = {
            AccessibilityHelper.announceAction(view, message = label)
            onClick()
        },
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag(tag)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = label
            },
        shape = RoundedCornerShape(12.dp),
        color = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        border = BorderStroke(
            if (isHighContrast) 1.5.dp else 1.dp,
            if (isHighContrast) Color.White else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ProjectSummaryCard(
    project: StudioProjectSummary,
    isHighContrast: Boolean,
    selectMode: Boolean = false,
    selected: Boolean = false,
    onToggleSelected: () -> Unit = {},
    onClick: () -> Unit,
    onOpenDetails: () -> Unit = {},
    onOpenType: () -> Unit = {},
    onOpenRename: () -> Unit = {},
    onOpenDelete: () -> Unit = {},
    onShareProject: () -> Unit = {}
) {
    val isVideo = project.mediaType == ProjectMediaType.VIDEO
    val formattedDate = SimpleDateFormat("MMM dd, HH:mm", Locale.US).format(Date(project.lastModifiedMillis))
    val formattedDur = if (project.durationMillis > 0L) {
        AccessibilityHelper.formatTimeVisual(project.durationMillis)
    } else {
        "Ready"
    }

    val view = LocalView.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            if (isHighContrast) 2.dp else 1.dp,
            if (isHighContrast) Color.White else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (selectMode) {
                Checkbox(
                    checked = selected,
                    onCheckedChange = null,
                    modifier = Modifier.clearAndSetSemantics { }
                )
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 52.dp)
                    .testTag("project_card_${project.id}")
                    .then(
                        if (selectMode) {
                            Modifier.toggleable(
                                value = selected,
                                role = Role.Checkbox,
                                onValueChange = { onToggleSelected() }
                            )
                        } else {
                            Modifier.clickable(role = Role.Button, onClickLabel = "Load project ${project.title}") {
                                AccessibilityHelper.announceAction(view, message = "Selected ${project.title}")
                                onClick()
                            }
                        }
                    )
                    .semantics(mergeDescendants = true) {
                        role = if (selectMode) Role.Checkbox else Role.Button
                        if (selectMode) {
                            stateDescription = if (selected) "Selected" else "Not selected"
                            contentDescription = "${project.title}, ${project.mediaType.label} project, $formattedDur. " +
                                (if (selected) "Selected. Double tap to remove it from the selection." else "Not selected. Double tap to add it to the selection.")
                        } else {
                            contentDescription = "${project.title}, ${project.mediaType.label} project, duration $formattedDur, status ${project.statusBadge}. Double tap to load."
                        }
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (isVideo) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(46.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isVideo) Icons.Default.Movie else Icons.Default.Audiotrack,
                            contentDescription = null,
                            tint = if (isVideo) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = project.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = if (isHighContrast) Color.White else MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = if (isVideo) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = project.mediaType.label.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Black,
                                fontSize = 10.sp,
                                color = if (isVideo) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            text = "$formattedDur • $formattedDate",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = project.statusBadge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            if (!selectMode) {
                ProjectItemMenuButton(
                    project = project,
                    onProjectDetails = onOpenDetails,
                    onProjectType = onOpenType,
                    onRename = onOpenRename,
                    onDelete = onOpenDelete,
                    onShare = onShareProject
                )
            }
        }
    }
}

@Composable
internal fun ProjectItemMenuButton(
    project: StudioProjectSummary,
    onProjectDetails: () -> Unit,
    onProjectType: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    var expanded by remember(project.id) { mutableStateOf(false) }

    Box(modifier = modifier) {
        IconButton(
            onClick = {
                expanded = true
                AccessibilityHelper.announceAction(view, message = "Opened project options menu for ${project.title}")
            },
            modifier = Modifier
                .size(48.dp)
                .testTag("btn_project_menu_${project.id}")
                .semantics {
                    role = Role.Button
                    contentDescription = "Project menu for ${project.title}. Opens Project Details, Project Type, Rename, Delete or Remove, and Share."
                }
        ) {
            Icon(
                imageVector = Icons.Default.MoreVert,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.testTag("dropdown_project_menu_${project.id}")
        ) {
            DropdownMenuItem(
                text = { Text("Project Details", fontWeight = FontWeight.SemiBold) },
                leadingIcon = { Icon(Icons.Default.Info, contentDescription = null) },
                onClick = {
                    expanded = false
                    AccessibilityHelper.announceAction(view, message = "Project Details for ${project.title}")
                    onProjectDetails()
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("menu_project_details_${project.id}")
                    .semantics {
                        role = Role.Button
                        contentDescription = "Project Details for ${project.title}"
                    }
            )
            DropdownMenuItem(
                text = { Text("Project Type", fontWeight = FontWeight.SemiBold) },
                leadingIcon = { Icon(Icons.Default.SwapHoriz, contentDescription = null) },
                onClick = {
                    expanded = false
                    AccessibilityHelper.announceAction(view, message = "Project Type for ${project.title}")
                    onProjectType()
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("menu_project_type_${project.id}")
                    .semantics {
                        role = Role.Button
                        contentDescription = "Project Type for ${project.title}, currently ${project.mediaType.label}"
                    }
            )
            DropdownMenuItem(
                text = { Text("Rename", fontWeight = FontWeight.SemiBold) },
                leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                onClick = {
                    expanded = false
                    AccessibilityHelper.announceAction(view, message = "Rename ${project.title}")
                    onRename()
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("menu_project_rename_${project.id}")
                    .semantics {
                        role = Role.Button
                        contentDescription = "Rename ${project.title}"
                    }
            )
            DropdownMenuItem(
                text = {
                    Text(
                        "Delete / Remove",
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.error
                    )
                },
                leadingIcon = {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                },
                onClick = {
                    expanded = false
                    AccessibilityHelper.announceAction(view, message = "Delete or remove ${project.title}")
                    onDelete()
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("menu_project_delete_${project.id}")
                    .semantics {
                        role = Role.Button
                        contentDescription = "Delete or remove ${project.title}"
                    }
            )
            DropdownMenuItem(
                text = { Text("Share", fontWeight = FontWeight.SemiBold) },
                leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                onClick = {
                    expanded = false
                    AccessibilityHelper.announceAction(view, message = "Sharing ${project.title}")
                    onShare()
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("menu_project_share_${project.id}")
                    .semantics {
                        role = Role.Button
                        contentDescription = "Share ${project.title}"
                    }
            )
        }
    }
}

@Composable
internal fun ProjectItemActionDialogs(
    detailsTarget: StudioProjectSummary?,
    typeTarget: StudioProjectSummary?,
    renameTarget: StudioProjectSummary?,
    deleteTarget: StudioProjectSummary?,
    onDismissDetails: () -> Unit,
    onDismissType: () -> Unit,
    onConfirmType: (StudioProjectSummary, ProjectMediaType) -> Unit,
    onDismissRename: () -> Unit,
    onConfirmRename: (StudioProjectSummary, String) -> Unit,
    onDismissDelete: () -> Unit,
    onConfirmDelete: (StudioProjectSummary) -> Unit
) {
    val view = LocalView.current

    detailsTarget?.let { project ->
        val modifiedText = SimpleDateFormat("MMM dd, yyyy HH:mm", Locale.US).format(Date(project.lastModifiedMillis))
        val durationText = if (project.durationMillis > 0L) AccessibilityHelper.formatTimeVisual(project.durationMillis) else "Ready"
        val sizeText = when {
            project.fileSizeBytes >= 1_048_576L -> String.format(Locale.US, "%.2f MB", project.fileSizeBytes / 1_048_576.0)
            project.fileSizeBytes > 0L -> String.format(Locale.US, "%.1f KB", project.fileSizeBytes / 1024.0)
            else -> "Session"
        }
        AlertDialog(
            onDismissRequest = onDismissDetails,
            modifier = Modifier.testTag("dialog_project_details"),
            title = { Text("Project Details", fontWeight = FontWeight.Black) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Name: ${project.title}", fontWeight = FontWeight.Bold)
                    Text("Type: ${project.mediaType.label} Project")
                    Text("Status: ${project.statusBadge}")
                    Text("Duration: $durationText")
                    Text("Size: $sizeText")
                    Text("Modified: $modifiedText")
                    if (!project.filePath.isNullOrBlank()) {
                        Text(
                            text = "Location: ${project.filePath}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        AccessibilityHelper.announceAction(view, message = "Closed Project Details")
                        onDismissDetails()
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("btn_close_project_details")
                ) {
                    Text("Close")
                }
            }
        )
    }

    typeTarget?.let { project ->
        var selectedType by remember(project.id) { mutableStateOf(project.mediaType) }
        AlertDialog(
            onDismissRequest = onDismissType,
            modifier = Modifier.testTag("dialog_project_type"),
            title = { Text("Project Type", fontWeight = FontWeight.Black) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Current type for ${project.title}: ${project.mediaType.label}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    ProjectMediaType.entries.forEach { option ->
                        val isSelected = selectedType == option
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable(role = Role.RadioButton) {
                                    selectedType = option
                                    AccessibilityHelper.announceAction(view, message = "${option.label} selected")
                                }
                                .semantics(mergeDescendants = true) {
                                    role = Role.RadioButton
                                    stateDescription = if (isSelected) "Selected" else "Not selected"
                                    contentDescription = "${option.label} Project Type"
                                }
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            RadioButton(selected = isSelected, onClick = null)
                            Column {
                                Text(option.label, fontWeight = FontWeight.Bold)
                                Text(
                                    text = if (option == ProjectMediaType.AUDIO) {
                                        "Open in Audio Studio & DSP workspace"
                                    } else {
                                        "Open in Video Studio workspace"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        AccessibilityHelper.announceAction(view, message = "Project type set to ${selectedType.label}")
                        onConfirmType(project, selectedType)
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("btn_confirm_project_type")
                ) {
                    Text("Update Type")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissType,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    renameTarget?.let { project ->
        var nameInput by remember(project.id) { mutableStateOf(project.title) }
        AlertDialog(
            onDismissRequest = onDismissRename,
            modifier = Modifier.testTag("dialog_project_rename"),
            title = { Text("Rename Project", fontWeight = FontWeight.Black) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Enter a new name for ${project.title}:", style = MaterialTheme.typography.bodyMedium)
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        singleLine = true,
                        label = { Text("Project Name") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_project_rename")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = nameInput.trim()
                        if (trimmed.isNotEmpty()) {
                            AccessibilityHelper.announceAction(view, message = "Renamed project to $trimmed")
                            onConfirmRename(project, trimmed)
                        }
                    },
                    enabled = nameInput.trim().isNotEmpty(),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("btn_confirm_project_rename")
                ) {
                    Text("Save Name")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissRename,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    deleteTarget?.let { project ->
        AlertDialog(
            onDismissRequest = onDismissDelete,
            modifier = Modifier.testTag("dialog_project_delete"),
            title = { Text("Delete / Remove Project?", fontWeight = FontWeight.Black) },
            text = {
                Text(
                    text = "Remove \"${project.title}\" from your saved projects? It waits in the Bin, so you can put it back.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        AccessibilityHelper.announceAction(view, message = "Removed ${project.title}")
                        onConfirmDelete(project)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("btn_confirm_project_delete")
                ) {
                    Text("Delete / Remove")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissDelete,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun CreateProjectScreen(
    selectedType: ProjectMediaType?,
    projectNameDraft: String,
    isLoadingMedia: Boolean,
    loadingMessage: String,
    loadingProgress: Float? = null,
    onSelectType: (ProjectMediaType) -> Unit,
    onProjectNameChange: (String) -> Unit,
    onBrowseAndSelectFile: () -> Unit,
    onStartQuickBlankOrDemo: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isHighContrast = LocalHighContrast.current
    val view = LocalView.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(if (isHighContrast) Color.Black else MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top Wizard Header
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
                        .testTag("btn_create_back")
                        .semantics {
                            role = Role.Button
                            contentDescription = "Go back to Home Screen"
                        }
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                }
                Column {
                    Text(
                        text = "STEP 1 OF 2 • NEW PROJECT",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Create New Project",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.semantics { heading() }
                    )
                }
            }

            // Step 1: Choose Audio or Video Editing
            Text(
                text = "What would you like to edit?",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MediaTypeChoiceCard(
                    title = "Audio Editing",
                    description = "Trim, mix, clean noise, EQ, record voice & export",
                    icon = Icons.Default.Audiotrack,
                    selected = selectedType == ProjectMediaType.AUDIO,
                    isHighContrast = isHighContrast,
                    tag = "card_create_type_audio",
                    onClick = { onSelectType(ProjectMediaType.AUDIO) },
                    modifier = Modifier.weight(1f)
                )
                MediaTypeChoiceCard(
                    title = "Video Editing",
                    description = "Trim clips, narration, overlays, speed & render MP4",
                    icon = Icons.Default.Movie,
                    selected = selectedType == ProjectMediaType.VIDEO,
                    isHighContrast = isHighContrast,
                    tag = "card_create_type_video",
                    onClick = { onSelectType(ProjectMediaType.VIDEO) },
                    modifier = Modifier.weight(1f)
                )
            }

            // Step 2: File Selection Interface
            if (selectedType != null) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_file_selection_panel"),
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
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = "STEP 2 OF 2 • SELECT ${selectedType.label.uppercase()} SOURCE",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.primary
                        )

                        OutlinedTextField(
                            value = projectNameDraft,
                            onValueChange = onProjectNameChange,
                            label = { Text("Project Name (Optional)") },
                            placeholder = { Text("My ${selectedType.label} Project") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_create_project_name")
                        )

                        if (isLoadingMedia) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("create_loading_indicator"),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = loadingMessage.ifBlank { "Preparing selected file..." },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                val known = loadingProgress
                                if (known != null) {
                                    LinearProgressIndicator(
                                        progress = { known.coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                } else {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                }
                            }
                        } else {
                            Button(
                                onClick = {
                                    AccessibilityHelper.announceAction(view, message = "Browse and select ${selectedType.label} file")
                                    onBrowseAndSelectFile()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 54.dp)
                                    .testTag("btn_create_browse_file")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = "Browse and Select ${selectedType.label} File from your device"
                                    },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Browse and Select File",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    val quickLabel = if (selectedType == ProjectMediaType.AUDIO) {
                                        "Starting blank audio canvas"
                                    } else {
                                        "Starting sample demo video clip"
                                    }
                                    AccessibilityHelper.announceAction(view, message = quickLabel)
                                    onStartQuickBlankOrDemo()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_create_quick_start")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = if (selectedType == ProjectMediaType.AUDIO) {
                                            "Start Blank Audio Canvas, Record or Paste"
                                        } else {
                                            "Start With Sample Demo Video Clip"
                                        }
                                    },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (selectedType == ProjectMediaType.AUDIO) {
                                        "Start Blank Audio Canvas (Record or Paste)"
                                    } else {
                                        "Start With Sample Demo Video Clip"
                                    },
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaTypeChoiceCard(
    title: String,
    description: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    isHighContrast: Boolean,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    Card(
        modifier = modifier
            .heightIn(min = 148.dp)
            .testTag(tag)
            .clickable(role = Role.Button, onClickLabel = title) {
                AccessibilityHelper.announceSelection(view, "Project type", title)
                onClick()
            }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                stateDescription = if (selected) "Selected" else "Not selected"
                contentDescription = "$title. $description. ${if (selected) "Selected" else "Double tap to select"}"
            },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = when {
                selected && isHighContrast -> MaterialTheme.colorScheme.primary
                selected -> MaterialTheme.colorScheme.primaryContainer
                isHighContrast -> Color.Black
                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            }
        ),
        border = BorderStroke(
            if (selected || isHighContrast) 2.dp else 1.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(28.dp),
                    tint = if (selected && isHighContrast) Color.Black else MaterialTheme.colorScheme.primary
                )
                if (selected) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                        tint = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.primary
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Black,
                color = if (selected && isHighContrast) Color.Black else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = if (selected && isHighContrast) Color.Black else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
