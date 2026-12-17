package com.example.ui.components

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.BuildConfig
import com.example.accessibility.AccessibilityHelper
import com.example.accessibility.accessibleChipSemantics
import com.example.accessibility.accessibleToggleRow
import com.example.audio.AudioExportOptions
import com.example.data.StudioPreferences
import com.example.data.StudioSettingsState
import com.example.ui.studio.VideoProjectSessionState
import com.example.ui.theme.LocalHighContrast
import com.example.update.AppUpdateChecker
import com.example.update.UpdateCheckState
import com.example.video.CompressorQuality
import com.example.video.VideoExportQualityPreset
import com.example.video.VideoFormatOption
import com.example.video.VideoResolutionPreset
import java.io.File

fun createWhatsAppGroupInviteIntent(): Intent {
    return Intent(Intent.ACTION_VIEW, Uri.parse(AppUpdateChecker.WHATSAPP_INVITE_URL)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccessibleExportDialog(
    defaultFileName: String,
    isVideo: Boolean,
    isExporting: Boolean,
    exportProgress: Float,
    exportedFile: File?,
    initialFormat: String = "WAV",
    initialVideoFormat: VideoFormatOption = VideoFormatOption.MP4,
    initialVideoQualityPreset: VideoResolutionPreset = VideoResolutionPreset.ORIGINAL,
    initialCompressorQuality: CompressorQuality = CompressorQuality.HIGH,
    videoSessionSummary: VideoProjectSessionState? = null,
    onDismiss: () -> Unit,
    onConfirmExport: (chosenName: String, format: String) -> Unit,
    onConfirmAudioExportExtended: ((chosenName: String, format: String, options: AudioExportOptions) -> Unit)? = null,
    onConfirmVideoExport: ((chosenName: String, format: VideoFormatOption, resolution: VideoResolutionPreset, quality: CompressorQuality) -> Unit)? = null,
    onPlayExported: (File) -> Unit,
    onShareExported: (File) -> Unit,
    onExportOriginal: (() -> Unit)? = null
) {
    val view = LocalView.current
    val isHighContrast = LocalHighContrast.current
    var fileName by remember(defaultFileName) { mutableStateOf(defaultFileName) }
    var selectedAudioFormat by remember(initialFormat) {
        mutableStateOf(StudioPreferences.normalizeExportFormat(initialFormat))
    }
    var selectedSampleRate by remember { mutableIntStateOf(44100) }
    var selectedBitDepth by remember { mutableIntStateOf(16) }
    var stereoOutput by remember { mutableStateOf(false) }

    var selectedVideoFormat by remember(initialVideoFormat) { mutableStateOf(initialVideoFormat) }
    var selectedVideoPreset by remember(initialVideoQualityPreset) { mutableStateOf(initialVideoQualityPreset) }
    var selectedQuality by remember(initialCompressorQuality) { mutableStateOf(initialCompressorQuality) }

    // The body scrolls inside a capped box so the action button below it is always on screen.
    val exportWindowHeightDp = LocalConfiguration.current.screenHeightDp.dp
    val exportScrollMax = (exportWindowHeightDp * 0.66f).coerceAtLeast(220.dp)

    Dialog(
        onDismissRequest = { if (!isExporting) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .padding(vertical = 16.dp)
                .testTag("accessible_export_dialog"),
            shape = RoundedCornerShape(20.dp),
            color = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                if (isHighContrast) 2.dp else 1.dp,
                if (isHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant
            )
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = exportScrollMax)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isVideo) "Export Video" else "Export Audio",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.semantics { heading() }
                    )
                    IconButton(
                        onClick = { if (!isExporting) onDismiss() },
                        enabled = !isExporting,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("btn_close_export_dialog")
                            .semantics {
                                role = Role.Button
                                contentDescription = "Close export dialog"
                            }
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null)
                    }
                }

                if (exportedFile != null && !isExporting) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("card_export_success")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Export Complete", fontWeight = FontWeight.Black)
                                    Text(exportedFile.name, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { onPlayExported(exportedFile) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_play_exported")
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Play", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = { onShareExported(exportedFile) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_share_exported")
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Share", fontWeight = FontWeight.Bold)
                                }
                            }
                            if (onExportOriginal != null) {
                                OutlinedButton(
                                    onClick = { onExportOriginal() },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_export_original")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription =
                                                "Save the original file too, the one you opened, untouched"
                                        }
                                ) {
                                    Text(
                                        "Save the original file too",
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = fileName,
                    onValueChange = { fileName = it },
                    enabled = !isExporting,
                    label = { Text("Output File Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_export_filename")
                )

                if (isVideo) {
                    Text("Video Container Format:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            VideoFormatOption.MP4 to "mp4",
                            VideoFormatOption.MKV to "mkv",
                            VideoFormatOption.MOV to "mov"
                        ).forEach { (fmt, key) ->
                            val selected = selectedVideoFormat == fmt
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    selectedVideoFormat = fmt
                                    AccessibilityHelper.announceSelection(view, "Video format", fmt.label)
                                },
                                label = { Text(fmt.label, fontWeight = FontWeight.Bold) },
                                modifier = Modifier
                                    .testTag("btn_video_format_$key")
                                    .accessibleChipSemantics("Video format ${fmt.label}", selected)
                            )
                        }
                    }

                    Text("Video Quality Preset:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        VideoExportQualityPreset.entries.forEach { preset ->
                            val selected = selectedVideoPreset == preset.resolutionPreset
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    selectedVideoPreset = preset.resolutionPreset
                                    selectedQuality = preset.compressorQuality
                                    AccessibilityHelper.announceSelection(
                                        view,
                                        "Video quality",
                                        "${preset.title}, ${preset.description}"
                                    )
                                },
                                label = { Text(preset.title, fontWeight = FontWeight.Bold) },
                                modifier = Modifier
                                    .testTag("btn_video_quality_${preset.tagKey}")
                                    .accessibleChipSemantics("${preset.title}. ${preset.description}", selected)
                            )
                        }
                    }

                    if (videoSessionSummary != null) {
                        VideoExportPreFlightSummaryCard(
                            videoSession = videoSessionSummary,
                            selectedFormat = selectedVideoFormat,
                            selectedResolution = selectedVideoPreset,
                            selectedQuality = selectedQuality
                        )
                    }
                } else {
                    Text("Audio Format:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StudioPreferences.SUPPORTED_EXPORT_FORMATS.forEach { fmt ->
                            val selected = selectedAudioFormat.equals(fmt, ignoreCase = true)
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    selectedAudioFormat = fmt
                                    AccessibilityHelper.announceSelection(view, "Audio format", fmt)
                                },
                                label = { Text(fmt, fontWeight = FontWeight.Bold) },
                                modifier = Modifier
                                    .testTag("btn_format_${fmt.lowercase()}")
                                    .accessibleChipSemantics("Audio format $fmt", selected)
                            )
                        }
                    }

                    if (selectedAudioFormat == "OPUS") {
                        Text(
                            text = "Opus files are always 48000 hertz.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (onConfirmAudioExportExtended != null) {
                        Text("Sample Rate & Channels:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(44100, 48000, 22050).forEach { sr ->
                                val isSr = selectedSampleRate == sr
                                FilterChip(
                                    selected = isSr,
                                    onClick = {
                                        selectedSampleRate = sr
                                        AccessibilityHelper.announceSelection(view, "Sample rate", "${sr / 1000.0} kilohertz")
                                    },
                                    label = { Text("${sr / 1000.0} kHz", fontSize = 11.sp) },
                                    modifier = Modifier.accessibleChipSemantics("Sample rate ${sr / 1000.0} kilohertz", isSr)
                                )
                            }
                            if (selectedAudioFormat == "WAV") {
                                listOf(16, 24, 32).forEach { bd ->
                                    val isBd = selectedBitDepth == bd
                                    FilterChip(
                                        selected = isBd,
                                        onClick = {
                                            selectedBitDepth = bd
                                            AccessibilityHelper.announceSelection(
                                                view,
                                                "Bit depth",
                                                if (bd == 32) "32 bit float" else "$bd bit"
                                            )
                                        },
                                        label = { Text(if (bd == 32) "32-bit float" else "${bd}-bit", fontSize = 11.sp) },
                                        modifier = Modifier.accessibleChipSemantics("$bd bit resolution", isBd)
                                    )
                                }
                            }
                            FilterChip(
                                selected = stereoOutput,
                                onClick = {
                                    stereoOutput = !stereoOutput
                                    AccessibilityHelper.announceSelection(view, "Channel mode", if (stereoOutput) "Stereo" else "Mono")
                                },
                                label = { Text(if (stereoOutput) "Stereo" else "Mono", fontSize = 11.sp) },
                                modifier = Modifier.accessibleChipSemantics("Channel mode ${if (stereoOutput) "Stereo" else "Mono"}", stereoOutput)
                            )
                        }
                    }
                }

                if (isExporting) {
                    val exportLabel = "Exporting (${(exportProgress * 100).toInt().coerceIn(0, 100)}%)..."
                    Column(
                        modifier = Modifier.semantics {
                            liveRegion = LiveRegionMode.Polite
                            contentDescription = exportLabel
                        },
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = exportLabel,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        LinearProgressIndicator(
                            progress = { exportProgress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                }
                HorizontalDivider()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Button(
                        onClick = {
                            val cleanName = fileName.trim().ifBlank { defaultFileName }
                            if (isVideo) {
                                if (onConfirmVideoExport != null) {
                                    onConfirmVideoExport(cleanName, selectedVideoFormat, selectedVideoPreset, selectedQuality)
                                } else {
                                    onConfirmExport(cleanName, selectedVideoFormat.extension.uppercase())
                                }
                            } else {
                                if (onConfirmAudioExportExtended != null) {
                                    onConfirmAudioExportExtended(
                                        cleanName,
                                        selectedAudioFormat,
                                        AudioExportOptions(
                                            sampleRate = if (selectedAudioFormat == "OPUS") 48000 else selectedSampleRate,
                                            bitDepth = selectedBitDepth,
                                            stereoOutput = stereoOutput
                                        )
                                    )
                                } else {
                                    onConfirmExport(cleanName, selectedAudioFormat)
                                }
                            }
                        },
                        enabled = !isExporting,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("btn_confirm_export")
                            .semantics {
                                role = Role.Button
                                contentDescription = "Confirm and start export"
                            },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = if (isExporting) "Rendering..." else "Export Now",
                            fontWeight = FontWeight.Black
                        )

                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccessibilitySettingsSheet(
    isHighContrast: Boolean,
    isHapticsEnabled: Boolean,
    defaultExportFormat: String,
    autoCheckUpdates: Boolean = true,
    updateCheckState: UpdateCheckState = UpdateCheckState.Idle,
    lastUpdateCheckMs: Long = 0L,
    updateProvider: String = StudioPreferences.UPDATE_PROVIDER_AUTO,
    githubOwner: String = "",
    githubRepo: String = "",
    currentSettings: StudioSettingsState? = null,
    onImmediateSettingsUpdate: ((StudioSettingsState) -> Unit)? = null,
    onSaveFullSettings: ((StudioSettingsState) -> Unit)? = null,
    onToggleAutoCheckUpdates: (Boolean) -> Unit = {},
    onSaveGitHubSource: (provider: String, owner: String, repo: String) -> Unit = { _, _, _ -> },
    onCheckForUpdates: () -> Unit = {},
    onDownloadUpdate: (String) -> Unit = {},
    onShareApkLink: () -> Unit = {},
    onSaveSettings: (Boolean, Boolean, String) -> Unit,
    onOpenUserGuide: () -> Unit = {},
    onOpenWhatsNew: () -> Unit = {},
    hasFolderAccess: Boolean = false,
    onRequestFolderAccess: () -> Unit = {},
    onOpenRecordingSettings: () -> Unit = {},
    onOpenAbout: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val baseSettings = currentSettings ?: StudioSettingsState(
        isHighContrast = isHighContrast,
        isHapticsEnabled = isHapticsEnabled,
        defaultExportFormat = defaultExportFormat,
        autoCheckUpdates = autoCheckUpdates,
        updateProvider = updateProvider,
        githubOwner = githubOwner,
        githubRepo = githubRepo
    )

    var draftSettings by remember(baseSettings) { mutableStateOf(baseSettings) }
    var draftHighContrast by remember(isHighContrast) { mutableStateOf(isHighContrast) }
    var draftHaptics by remember(isHapticsEnabled) { mutableStateOf(isHapticsEnabled) }
    var draftExportFormat by remember(defaultExportFormat) {
        mutableStateOf(StudioPreferences.normalizeExportFormat(defaultExportFormat))
    }

    var selectedProvider by remember(updateProvider) {
        mutableStateOf(StudioPreferences.normalizeUpdateProvider(updateProvider))
    }
    var draftOwner by remember(githubOwner) { mutableStateOf(githubOwner) }
    var draftRepo by remember(githubRepo) { mutableStateOf(githubRepo) }

    var showScrubSpeedDialog by remember { mutableStateOf(false) }
    var showPlaybackSpeedDialog by remember { mutableStateOf(false) }

    // The body scrolls inside a capped box so Save All Settings below it is always on screen.
    val settingsWindowHeightDp = LocalConfiguration.current.screenHeightDp.dp
    val settingsScrollMax = (settingsWindowHeightDp * 0.66f).coerceAtLeast(220.dp)

    fun publishImmediate(updated: StudioSettingsState) {
        draftSettings = updated
        StudioPreferences.saveSettings(context, updated)
        onImmediateSettingsUpdate?.invoke(updated)
    }

    val savedExportFormat = StudioPreferences.normalizeExportFormat(baseSettings.defaultExportFormat)
    fun closeSettings() {
        if (draftExportFormat != savedExportFormat) {
            AccessibilityHelper.announceAction(
                view,
                "Settings closed without saving. Export format is still $savedExportFormat"
            )
        } else {
            AccessibilityHelper.announceAction(view, "Closed Settings")
        }
        onDismiss()
    }

    Dialog(
        onDismissRequest = { closeSettings() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .padding(vertical = 12.dp)
                .testTag("dialog_accessibility_settings"),
            shape = RoundedCornerShape(20.dp),
            color = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                if (isHighContrast) 2.dp else 1.dp,
                if (isHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant
            )
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = settingsScrollMax)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.semantics { heading() }
                    )
                    IconButton(
                        onClick = { closeSettings() },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("btn_settings_close")
                            .semantics {
                                role = Role.Button
                                contentDescription = "Close Settings"
                            }
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null)
                    }
                }

                // Dedicated Recordings & About Buttons (v1.5.4.09 clean Settings layout)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            AccessibilityHelper.announceAction(view, "Opening Recordings settings")
                            onOpenRecordingSettings()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                            .testTag("btn_settings_recording_settings")
                            .semantics {
                                role = Role.Button
                                contentDescription = "Recordings settings, configure microphone, sample rate, and input gain"
                            },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Recordings", fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = {
                            AccessibilityHelper.announceAction(view, "Opening About Accessible Studio")
                            onOpenAbout()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                            .testTag("btn_settings_about")
                            .semantics {
                                role = Role.Button
                                contentDescription = "About Accessible Studio, version, User Guide, and community links"
                            },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("About", fontWeight = FontWeight.Bold)
                    }
                }

                // Speed & Playback Preferences Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { showScrubSpeedDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                            .testTag("btn_settings_change_scrub_speed")
                            .semantics {
                                role = Role.Button
                                contentDescription = "Change Rewind and Forward Speed, currently ${StudioPreferences.formatScrubSpeedLabel(draftSettings.audioScrubSpeed)}"
                            },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Speed, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Rewind/Fwd (${StudioPreferences.formatScrubSpeedLabel(draftSettings.audioScrubSpeed)})",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedButton(
                        onClick = { showPlaybackSpeedDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                            .testTag("btn_settings_change_playback_speed")
                            .semantics {
                                role = Role.Button
                                contentDescription = "Change Playback Speed, currently ${StudioPreferences.formatPlaybackRateLabel(draftSettings.audioPlaybackRate)}"
                            },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Playback (${StudioPreferences.formatPlaybackRateLabel(draftSettings.audioPlaybackRate)})",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Display & Accessibility Toggles
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isHighContrast) Color(0xFF141414) else MaterialTheme.colorScheme.surfaceVariant
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Accessibility & Interface", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Black)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .accessibleToggleRow(
                                    view = view,
                                    label = "High Contrast Mode",
                                    checked = draftHighContrast
                                ) { draftHighContrast = it },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("High Contrast Mode", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            Switch(
                                checked = draftHighContrast,
                                onCheckedChange = { draftHighContrast = it },
                                modifier = Modifier.testTag("switch_high_contrast")
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .accessibleToggleRow(
                                    view = view,
                                    label = "Haptic Vibration Feedback",
                                    checked = draftHaptics
                                ) { draftHaptics = it },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Haptic Vibration Feedback", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            Switch(
                                checked = draftHaptics,
                                onCheckedChange = { draftHaptics = it },
                                modifier = Modifier.testTag("switch_haptics_enabled")
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .accessibleToggleRow(
                                    view = view,
                                    label = "Trim Extra Controls. When off it hides sixteen controls: the four Start and Finish nudge buttons, Preview Cursor, Preview Selection, the step size buttons, Visual mode, Loop, Step back and Step forward, Jump to beginning and Jump to end, Play Sel and Loop Sel. Nothing is deleted and all of them come back when it is on.",
                                    checked = draftSettings.showTrimExtraControls
                                ) { checked ->
                                    publishImmediate(draftSettings.copy(showTrimExtraControls = checked))
                                },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Trim Extra Controls", fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = "Off hides sixteen controls: the Start and Finish nudge buttons, Preview Cursor, Preview Selection, the step buttons, Visual mode, Loop, Step back and forward, Jump to beginning and end, Play Sel and Loop Sel. Nothing is deleted.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = draftSettings.showTrimExtraControls,
                                onCheckedChange = { checked ->
                                    publishImmediate(draftSettings.copy(showTrimExtraControls = checked))
                                },
                                modifier = Modifier.testTag("switch_trim_extra_controls")
                            )
                        }

                        Text("Default Audio Export Format:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            StudioPreferences.SUPPORTED_EXPORT_FORMATS.forEach { fmt ->
                                val selected = draftExportFormat == fmt
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        draftExportFormat = fmt
                                        AccessibilityHelper.announceSelection(view, "Default export format", fmt)
                                    },
                                    label = { Text(fmt, fontWeight = FontWeight.Bold) },
                                    modifier = Modifier
                                        .testTag("chip_default_format_${fmt.lowercase()}")
                                        .accessibleChipSemantics("Default export format $fmt", selected)
                                )
                            }
                        }
                    }
                }

                // Saved Projects & Exports Location Card
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("card_saved_projects_location"),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isHighContrast) Color(0xFF141414) else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Storage & Saved Locations",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Black
                        )
                        Text(
                            text = "• Saved drafts appear under Existing Projects on the Home screen and inside internal studio_projects storage.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "• Rendered audio & video appear in the Exports tab, Music/Audio Studio/, and Movies/Accessible Studio/.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        OutlinedButton(
                            onClick = onRequestFolderAccess,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_settings_grant_folder_access"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (hasFolderAccess) "Media Folder Access Granted (Change)" else "Grant Media Folder Access",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Updates & GitHub Release Source Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isHighContrast) Color(0xFF141414) else MaterialTheme.colorScheme.surfaceVariant
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "App Updates (v${BuildConfig.VERSION_NAME})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Black
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .accessibleToggleRow(
                                    view = view,
                                    label = "Automatic Check for Updates",
                                    checked = autoCheckUpdates
                                ) { onToggleAutoCheckUpdates(it) },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.SystemUpdate, contentDescription = null, modifier = Modifier.size(20.dp))
                                Text("Automatic Check for Updates", fontWeight = FontWeight.SemiBold)
                            }
                            Switch(
                                checked = autoCheckUpdates,
                                onCheckedChange = { onToggleAutoCheckUpdates(it) },
                                modifier = Modifier.testTag("switch_auto_check_updates")
                            )
                        }

                        val isChecking = updateCheckState is UpdateCheckState.Checking
                        Button(
                            onClick = onCheckForUpdates,
                            enabled = !isChecking,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_about_check_updates"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            if (isChecking) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text("Checking for Updates...", fontWeight = FontWeight.Bold)
                            } else {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Check for Updates", fontWeight = FontWeight.Bold)
                            }
                        }

                        val statusText = when (updateCheckState) {
                            is UpdateCheckState.Checking -> "Checking GitHub Releases..."
                            is UpdateCheckState.UpToDate -> "You are up to date (v${updateCheckState.currentVersion})."
                            is UpdateCheckState.UpdateAvailable -> "Update available: v${updateCheckState.latestVersion}. ${updateCheckState.releaseNotes}"
                            is UpdateCheckState.Error -> updateCheckState.message
                            is UpdateCheckState.Idle -> {
                                val t = AppUpdateChecker.formatCheckedTime(lastUpdateCheckMs)
                                if (t.isNotEmpty()) "Last checked: $t" else "Build v${BuildConfig.VERSION_NAME}"
                            }
                        }
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("txt_about_update_status")
                                .semantics {
                                    liveRegion = LiveRegionMode.Polite
                                    contentDescription = statusText
                                }
                        )

                        if (updateCheckState is UpdateCheckState.UpdateAvailable) {
                            Button(
                                onClick = { onDownloadUpdate(updateCheckState.downloadUrl) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_about_download_update"),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Download Update (v${updateCheckState.latestVersion})", fontWeight = FontWeight.Black)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    selectedProvider = if (selectedProvider == StudioPreferences.UPDATE_PROVIDER_GITHUB) {
                                        StudioPreferences.UPDATE_PROVIDER_AUTO
                                    } else {
                                        StudioPreferences.UPDATE_PROVIDER_GITHUB
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_update_source_github"),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = if (selectedProvider == StudioPreferences.UPDATE_PROVIDER_GITHUB) "GitHub Source (Active)" else "Use GitHub Source",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            OutlinedButton(
                                onClick = onShareApkLink,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_about_share_apk_link"),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Share APK Link", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        if (selectedProvider == StudioPreferences.UPDATE_PROVIDER_GITHUB) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = draftOwner,
                                    onValueChange = { draftOwner = it },
                                    label = { Text("GitHub Owner") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("input_github_owner")
                                )
                                OutlinedTextField(
                                    value = draftRepo,
                                    onValueChange = { draftRepo = it },
                                    label = { Text("GitHub Repo") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("input_github_repo")
                                )
                            }
                            Button(
                                onClick = {
                                    onSaveGitHubSource(selectedProvider, draftOwner, draftRepo)
                                    onCheckForUpdates()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_save_github_source"),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Save GitHub Update Source", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                HorizontalDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenUserGuide,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_settings_user_guide")
                    ) {
                        Text("User Guide", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onOpenWhatsNew,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_settings_whats_new")
                    ) {
                        Text("What's New", fontWeight = FontWeight.Bold)
                    }
                }

                }
                HorizontalDivider()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Button(
                        onClick = {
                            val updated = draftSettings.copy(
                                isHighContrast = draftHighContrast,
                                isHapticsEnabled = draftHaptics,
                                defaultExportFormat = draftExportFormat,
                                autoCheckUpdates = autoCheckUpdates,
                                updateProvider = selectedProvider,
                                githubOwner = draftOwner.trim(),
                                githubRepo = draftRepo.trim()
                            )
                            onSaveFullSettings?.invoke(updated)
                            onSaveSettings(draftHighContrast, draftHaptics, draftExportFormat)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("btn_save_all_settings")
                            .semantics {
                                role = Role.Button
                                contentDescription = "Save all settings"
                            },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                            contentColor = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Text("Save All Settings", fontWeight = FontWeight.Black)

                    }
                }
            }
        }
    }

    if (showScrubSpeedDialog) {
        ScrubSpeedSelectionDialog(
            currentSpeed = draftSettings.audioScrubSpeed,
            onSelectSpeed = { spd ->
                val updated = draftSettings.copy(audioScrubSpeed = StudioPreferences.normalizeScrubSpeed(spd))
                publishImmediate(updated)
                showScrubSpeedDialog = false
            },
            onDismiss = { showScrubSpeedDialog = false }
        )
    }

    if (showPlaybackSpeedDialog) {
        PlaybackSpeedSelectionDialog(
            currentRate = draftSettings.audioPlaybackRate,
            onSelectRate = { rate ->
                val updated = draftSettings.copy(audioPlaybackRate = StudioPreferences.normalizePlaybackRate(rate))
                publishImmediate(updated)
                showPlaybackSpeedDialog = false
            },
            onDismiss = { showPlaybackSpeedDialog = false }
        )
    }
}
