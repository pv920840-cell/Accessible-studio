package com.example.ui.components

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.example.accessibility.AccessibilityHelper
import com.example.accessibility.accessibleActionCard
import com.example.accessibility.accessibleChipSemantics
import com.example.data.ExportedMedia
import com.example.storage.StorageExportManager
import com.example.ui.theme.LocalHighContrast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

enum class VideoPickerBrowseTab(val label: String) {
    ALL_FILES("All files"),
    FOLDERS("Folders")
}

enum class VideoPickerSortOrder(val label: String) {
    NEWEST_FIRST("Newest first"),
    OLDEST_FIRST("Oldest first"),
    NAME_ASC("Name A–Z"),
    LARGEST_FIRST("Largest first")
}

data class AccessibleVideoItem(
    val id: String,
    val title: String,
    val uri: Uri,
    val folderName: String,
    val durationMs: Long = 0L,
    val sizeBytes: Long = 0L,
    val modifiedMs: Long = 0L
)

/**
 * Accessible zero-permission Video Picker Screen ("Choose video").
 * Never includes a "Navigate up" button; provides All files, Folders, Sort,
 * Search by name, and Open file manager (SAF / Android Photo Picker).
 */
@Composable
fun AccessibleVideoPickerDialog(
    exportedVideos: List<ExportedMedia>,
    onSelectVideo: (uri: Uri, title: String) -> Unit,
    onDismiss: () -> Unit,
    preloadedVideos: List<AccessibleVideoItem>? = null
) {
    val context = LocalContext.current
    val view = LocalView.current
    val isHighContrast = LocalHighContrast.current

    var activeTab by remember { mutableStateOf(VideoPickerBrowseTab.ALL_FILES) }
    var sortOrder by remember { mutableStateOf(VideoPickerSortOrder.NEWEST_FIRST) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedFolder by remember { mutableStateOf<String?>(null) }
    var discoveredVideos by remember { mutableStateOf(preloadedVideos ?: emptyList()) }
    var isScanning by remember { mutableStateOf(preloadedVideos == null) }

    var treeGrantRevision by remember { mutableStateOf(0) }

    // The same permission story as the audio picker: READ_MEDIA_VIDEO from Android 13 on, and
    // READ_EXTERNAL_STORAGE before that, or the MediaStore query only answers with this app's own
    // files.
    val videoPermission = if (Build.VERSION.SDK_INT >= 33) {
        android.Manifest.permission.READ_MEDIA_VIDEO
    } else {
        android.Manifest.permission.READ_EXTERNAL_STORAGE
    }
    var videoPermissionGranted by remember {
        mutableStateOf(
            androidx.core.content.ContextCompat.checkSelfPermission(context, videoPermission) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
        )
    }
    var videoPermissionAsked by androidx.compose.runtime.saveable.rememberSaveable {
        mutableStateOf(false)
    }
    var videoPermissionRevision by remember { mutableStateOf(0) }

    val videoPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        videoPermissionGranted = granted
        if (granted) {
            videoPermissionRevision++
            AccessibilityHelper.announceAction(
                view,
                "Permission granted. Showing every video on the phone."
            )
        } else {
            AccessibilityHelper.announceAction(
                view,
                "Permission was not given, so this list shows only videos Accessible Studio made. " +
                    "Open file manager still reaches every video on the phone."
            )
        }
    }

    LaunchedEffect(Unit) {
        if (!videoPermissionGranted && !videoPermissionAsked) {
            videoPermissionAsked = true
            AccessibilityHelper.announceAction(
                view,
                "Accessible Studio needs permission to see the videos on this phone. " +
                    "Without it, this list shows only files this app made."
            )
            try {
                videoPermissionLauncher.launch(videoPermission)
            } catch (_: Throwable) {
            }
        }
    }

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Throwable) {}
            val resolvedName = resolveDisplayNameFromUri(context, uri) ?: "Selected Video"
            onSelectVideo(uri, resolvedName)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Throwable) {}
            val resolvedName = resolveDisplayNameFromUri(context, uri) ?: "Selected Video"
            onSelectVideo(uri, resolvedName)
        }
    }

    val openTreeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            StorageExportManager.persistTreeUriPermission(context, treeUri)
            com.example.data.StudioPreferences.setStorageAccessPromptDone(context, true)
            treeGrantRevision++
            AccessibilityHelper.announceAction(view, "Folder access granted. Refreshing videos.")
        }
    }

    LaunchedEffect(preloadedVideos, exportedVideos, treeGrantRevision, videoPermissionRevision) {
        // A granted permission has to be read from the phone again, even when the screen handed
        // over a list it scanned before the permission existed.
        if (preloadedVideos != null && videoPermissionRevision == 0) {
            discoveredVideos = preloadedVideos
            isScanning = false
        } else {
            isScanning = true
            discoveredVideos = withContext(Dispatchers.IO) {
                loadAccessibleVideos(context, exportedVideos)
            }
            isScanning = false
        }
    }

    val filteredVideos = remember(discoveredVideos, searchQuery, sortOrder, activeTab, selectedFolder) {
        val q = searchQuery.trim().lowercase()
        val base = discoveredVideos.filter { item ->
            val matchesQuery = q.isEmpty() ||
                item.title.lowercase().contains(q) ||
                item.folderName.lowercase().contains(q)
            val matchesFolder = if (activeTab == VideoPickerBrowseTab.FOLDERS && selectedFolder != null) {
                item.folderName == selectedFolder
            } else {
                true
            }
            matchesQuery && matchesFolder
        }
        when (sortOrder) {
            VideoPickerSortOrder.NEWEST_FIRST -> base.sortedByDescending { it.modifiedMs }
            VideoPickerSortOrder.OLDEST_FIRST -> base.sortedBy { it.modifiedMs }
            VideoPickerSortOrder.NAME_ASC -> base.sortedBy { it.title.lowercase() }
            VideoPickerSortOrder.LARGEST_FIRST -> base.sortedByDescending { it.sizeBytes }
        }
    }

    val folderGroups = remember(discoveredVideos, searchQuery) {
        val q = searchQuery.trim().lowercase()
        discoveredVideos
            .filter { q.isEmpty() || it.title.lowercase().contains(q) || it.folderName.lowercase().contains(q) }
            .groupBy { it.folderName.ifBlank { "Videos" } }
            .entries
            .sortedBy { it.key.lowercase() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BackHandler {
            if (activeTab == VideoPickerBrowseTab.FOLDERS && selectedFolder != null) {
                selectedFolder = null
            } else {
                onDismiss()
            }
        }
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp)
                .testTag("dialog_accessible_video_picker"),
            shape = RoundedCornerShape(20.dp),
            color = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.background,
            border = if (isHighContrast) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Header: "Choose video" + Close (strictly NO "Navigate up" button)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Choose video",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Black,
                        color = if (isHighContrast) Color.White else MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.testTag("txt_video_picker_title")
                    )
                    IconButton(
                        onClick = {
                            AccessibilityHelper.announceAction(view, "Closed Choose video")
                            onDismiss()
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("btn_video_picker_close")
                            .semantics {
                                role = Role.Button
                                contentDescription = "Close Choose video"
                            }
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null)
                    }
                }

                // Search by name
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search by name") },
                    label = { Text("Search by name") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    searchQuery = ""
                                    AccessibilityHelper.announceAction(view, "Cleared video search")
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .semantics {
                                        role = Role.Button
                                        contentDescription = "Clear search"
                                    }
                            ) {
                                Icon(Icons.Default.Close, contentDescription = null)
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_video_picker_search")
                )

                // The permission was declined: say plainly what the list can and cannot show.
                if (videoPermissionAsked && !videoPermissionGranted) {
                    Text(
                        text = "Without permission this list shows only the videos Accessible " +
                            "Studio made. Open file manager still reaches every video on the phone.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("txt_video_picker_permission_note")
                    )
                }

                // All files / Folders tabs + Sort dropdown
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val allFilesSelected = activeTab == VideoPickerBrowseTab.ALL_FILES
                    FilterChip(
                        selected = allFilesSelected,
                        onClick = {
                            activeTab = VideoPickerBrowseTab.ALL_FILES
                            selectedFolder = null
                            AccessibilityHelper.announceSelection(view, "Browse tab", "All files")
                        },
                        label = { Text("All files", fontWeight = FontWeight.Bold) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("tab_video_picker_all_files")
                            .accessibleChipSemantics("All files tab", allFilesSelected)
                    )
                    val foldersSelected = activeTab == VideoPickerBrowseTab.FOLDERS
                    FilterChip(
                        selected = foldersSelected,
                        onClick = {
                            activeTab = VideoPickerBrowseTab.FOLDERS
                            AccessibilityHelper.announceSelection(view, "Browse tab", "Folders")
                        },
                        label = { Text("Folders", fontWeight = FontWeight.Bold) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("tab_video_picker_folders")
                            .accessibleChipSemantics("Folders tab", foldersSelected)
                    )

                    Spacer(Modifier.weight(1f))

                    Box {
                        OutlinedButton(
                            onClick = {
                                sortMenuExpanded = true
                                AccessibilityHelper.announceAction(view, "Sort menu expanded")
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_video_picker_sort")
                                .semantics {
                                    role = Role.Button
                                    contentDescription = "Sort videos. Current order: ${sortOrder.label}"
                                }
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Sort: ${sortOrder.label}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        DropdownMenu(
                            expanded = sortMenuExpanded,
                            onDismissRequest = { sortMenuExpanded = false }
                        ) {
                            VideoPickerSortOrder.entries.forEach { order ->
                                DropdownMenuItem(
                                    text = { Text(order.label) },
                                    onClick = {
                                        sortOrder = order
                                        sortMenuExpanded = false
                                        AccessibilityHelper.announceSelection(view, "Sort order", order.label)
                                    },
                                    modifier = Modifier
                                        .testTag("menu_video_sort_${order.name.lowercase()}")
                                        .semantics {
                                            role = Role.Button
                                            contentDescription = "Sort by ${order.label}"
                                        }
                                )
                            }
                        }
                    }
                }

                // Device file manager + Folder access (zero-permission system picker)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            AccessibilityHelper.announceAction(view, "Browsing device video files")
                            try {
                                openDocumentLauncher.launch(arrayOf("video/*"))
                            } catch (_: Throwable) {
                                photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("btn_video_picker_open_file_manager")
                            .semantics {
                                role = Role.Button
                                contentDescription = "Browse device files to choose a video"
                            }
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Browse device files", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = {
                            AccessibilityHelper.announceAction(view, "Browsing video gallery")
                            photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("btn_video_picker_gallery")
                            .semantics {
                                role = Role.Button
                                contentDescription = "Choose video from Gallery"
                            }
                    ) {
                        Text("Gallery", fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = {
                            AccessibilityHelper.announceAction(view, "Select a folder to grant video storage access")
                            try {
                                openTreeLauncher.launch(null)
                            } catch (_: Throwable) {}
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("btn_video_picker_grant_folder")
                            .semantics {
                                role = Role.Button
                                contentDescription = "Grant folder access so videos in that folder show automatically"
                            }
                    ) {
                        Icon(Icons.Default.Folder, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Folder Access", fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }

                HorizontalDivider()

                if (isScanning) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator()
                            Text("Loading accessible videos...")
                        }
                    }
                } else if (activeTab == VideoPickerBrowseTab.FOLDERS && selectedFolder == null) {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .testTag("list_video_picker_folders"),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (folderGroups.isEmpty()) {
                            item {
                                Text(
                                    text = "No folders found yet. Tap Browse device files to choose any video on your device.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        } else {
                            itemsIndexed(folderGroups, key = { _, g -> g.key }) { idx, group ->
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("card_video_folder_$idx")
                                        .accessibleActionCard(
                                            description = "Folder ${group.key}, ${group.value.size} videos",
                                            onClick = {
                                                selectedFolder = group.key
                                                AccessibilityHelper.announceSelection(view, "Folder", group.key)
                                            }
                                        ),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 56.dp)
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(Icons.Default.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(group.key, fontWeight = FontWeight.Bold)
                                            Text(
                                                text = "${group.value.size} video(s)",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    if (activeTab == VideoPickerBrowseTab.FOLDERS && selectedFolder != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Folder: $selectedFolder",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            OutlinedButton(
                                onClick = {
                                    selectedFolder = null
                                    AccessibilityHelper.announceAction(view, "Showing all folders")
                                },
                                modifier = Modifier
                                    .height(48.dp)
                                    .semantics {
                                        role = Role.Button
                                        contentDescription = "Show all folders"
                                    }
                            ) {
                                Text("All folders")
                            }
                        }
                    }

                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .testTag("list_video_picker_files"),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (filteredVideos.isEmpty()) {
                            item {
                                Text(
                                    text = "No matching videos shown here. Use Browse device files to browse all device videos.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        } else {
                            itemsIndexed(filteredVideos, key = { _, item -> item.id }) { idx, item ->
                                val durPart = if (item.durationMs > 0L) {
                                    " • ${AccessibilityHelper.formatTimeVisual(item.durationMs)}"
                                } else ""
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("card_video_picker_item_$idx")
                                        .accessibleActionCard(
                                            description = "Video file ${item.title}, folder ${item.folderName}$durPart",
                                            onClick = {
                                                AccessibilityHelper.announceSelection(view, "Selected video", item.title)
                                                onSelectVideo(item.uri, item.title)
                                            }
                                        ),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 56.dp)
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(Icons.Default.Movie, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = item.title,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${item.folderName}$durPart",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun resolveDisplayNameFromUri(context: Context, uri: Uri): String? {
    try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val name = c.getString(idx)
                    if (!name.isNullOrBlank()) return name
                }
            }
        }
    } catch (_: Throwable) {}
    return uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':')
}

private fun loadAccessibleVideos(
    context: Context,
    exportedVideos: List<ExportedMedia>
): List<AccessibleVideoItem> {
    val items = LinkedHashMap<String, AccessibleVideoItem>()

    // 1. Studio exported & tracked videos
    exportedVideos.filter { it.isVideo }.forEach { media ->
        val file = File(media.filePath)
        val uri = media.contentUri ?: Uri.fromFile(file)
        val folder = file.parentFile?.name ?: "Accessible Studio"
        items[file.absolutePath] = AccessibleVideoItem(
            id = file.absolutePath,
            title = media.title,
            uri = uri,
            folderName = folder,
            durationMs = media.durationMillis,
            sizeBytes = media.fileSizeBytes,
            modifiedMs = media.createdAtMillis
        )
    }

    // 2. App & accessible storage directories (no storage permissions needed)
    val dirs = listOfNotNull(
        StorageExportManager.getVideoExportDirectory(context),
        try { File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "Accessible Video Studio") } catch (_: Throwable) { null },
        try { context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) } catch (_: Throwable) { null },
        File(context.filesDir, "Exports/Video")
    ).distinctBy { it.absolutePath }

    val videoExts = setOf("mp4", "mkv", "mov", "avi", "webm", "3gp", "m4v")
    for (dir in dirs) {
        try {
            if (!dir.exists() || !dir.isDirectory) continue
            dir.listFiles()?.forEach { f ->
                val ext = f.extension.lowercase()
                if (f.isFile && f.length() > 0L && ext in videoExts && !items.containsKey(f.absolutePath)) {
                    val uri = try {
                        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
                    } catch (_: Throwable) {
                        Uri.fromFile(f)
                    }
                    items[f.absolutePath] = AccessibleVideoItem(
                        id = f.absolutePath,
                        title = f.name,
                        uri = uri,
                        folderName = dir.name,
                        durationMs = 0L,
                        sizeBytes = f.length(),
                        modifiedMs = f.lastModified()
                    )
                }
            }
        } catch (_: Throwable) {}
    }

    // 2b. Persisted SAF Folders granted by the user
    StorageExportManager.collectMediaFromPersistedFolders(context, videoExts).forEach { saf ->
        val key = saf.uri.toString()
        if (!items.containsKey(key)) {
            items[key] = AccessibleVideoItem(
                id = key,
                title = saf.displayName,
                uri = saf.uri,
                folderName = saf.folderName,
                durationMs = 0L,
                sizeBytes = saf.sizeBytes,
                modifiedMs = saf.modifiedMs
            )
        }
    }

    // 3. Zero-permission MediaStore query (returns app-owned / accessible MediaStore video entries cleanly)
    try {
        val projection = buildList {
            add(MediaStore.Video.Media._ID)
            add(MediaStore.Video.Media.DISPLAY_NAME)
            add(MediaStore.Video.Media.DURATION)
            add(MediaStore.Video.Media.SIZE)
            add(MediaStore.Video.Media.DATE_MODIFIED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Video.Media.RELATIVE_PATH)
            }
        }.toTypedArray()

        context.contentResolver.query(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            projection,
            null,
            null,
            "${MediaStore.Video.Media.DATE_MODIFIED} DESC"
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndex(MediaStore.Video.Media._ID)
            val nameIdx = cursor.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
            val durIdx = cursor.getColumnIndex(MediaStore.Video.Media.DURATION)
            val sizeIdx = cursor.getColumnIndex(MediaStore.Video.Media.SIZE)
            val modIdx = cursor.getColumnIndex(MediaStore.Video.Media.DATE_MODIFIED)
            val relIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                cursor.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
            } else -1

            while (cursor.moveToNext()) {
                val id = if (idIdx >= 0) cursor.getLong(idIdx) else continue
                val title = if (nameIdx >= 0) cursor.getString(nameIdx) ?: "Video $id" else "Video $id"
                val contentUri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                val folder = if (relIdx >= 0) {
                    cursor.getString(relIdx)?.trimEnd('/')?.substringAfterLast('/')?.ifBlank { "Movies" } ?: "Movies"
                } else {
                    "Movies"
                }
                val dur = if (durIdx >= 0) cursor.getLong(durIdx) else 0L
                val size = if (sizeIdx >= 0) cursor.getLong(sizeIdx) else 0L
                val mod = if (modIdx >= 0) cursor.getLong(modIdx) * 1000L else 0L
                val key = contentUri.toString()
                if (items.values.none { it.title == title && kotlin.math.abs(it.sizeBytes - size) < 1024L }) {
                    items[key] = AccessibleVideoItem(
                        id = key,
                        title = title,
                        uri = contentUri,
                        folderName = folder,
                        durationMs = dur,
                        sizeBytes = size,
                        modifiedMs = mod
                    )
                }
            }
        }
    } catch (_: Throwable) {}

    return items.values.toList()
}
