package com.example.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Help
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.accessibility.AccessibilityHelper
import com.example.accessibility.accessibleToggleRow
import com.example.audio.AndroidRecordingCapabilityProbe
import com.example.audio.RecordingCapabilityProbe
import com.example.data.StudioPreferences
import com.example.data.StudioSettingsState
import com.example.ui.theme.LocalHighContrast
import com.example.update.AppUpdateChecker
import com.example.update.UpdateCheckState
import com.example.video.CompressorQuality
import com.example.video.VideoFormatOption
import com.example.video.VideoResolutionPreset
import java.io.File

const val WHATSAPP_GROUP_INVITE_URL = "https://chat.whatsapp.com/LfeFkHZxHY42oliUY2NRBe?s=cl&p=a&iam=2"

fun createWhatsAppGroupInviteIntent(): Intent =
    Intent(Intent.ACTION_VIEW, Uri.parse(WHATSAPP_GROUP_INVITE_URL)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

@Composable
fun AccessibleExportDialog(
    defaultFileName: String,
    isVideo: Boolean,
    isExporting: Boolean,
    exportProgress: Float,
    exportedFile: File?,
    onDismiss: () -> Unit,
    onConfirmExport: (String, String) -> Unit,
    onPlayExported: (File) -> Unit,
    onShareExported: (File) -> Unit,
    initialFormat: String = "WAV",
    initialVideoFormat: VideoFormatOption = VideoFormatOption.MP4,
    initialVideoQualityPreset: VideoResolutionPreset = VideoResolutionPreset.ORIGINAL,
    initialCompressorQuality: CompressorQuality = CompressorQuality.HIGH,
    onConfirmVideoExport: ((fileName: String, format: VideoFormatOption, resolution: VideoResolutionPreset, quality: CompressorQuality) -> Unit)? = null,
    initialAudioExportOptions: com.example.audio.AudioExportOptions = com.example.audio.AudioExportOptions(),
    onConfirmAudioExportExtended: ((fileName: String, format: String, options: com.example.audio.AudioExportOptions) -> Unit)? = null
) {
    val isHighContrast = LocalHighContrast.current
    val view = LocalView.current
    var fileName by remember(defaultFileName) { mutableStateOf(defaultFileName) }
    var selectedFormat by remember(initialFormat) { mutableStateOf(if (isVideo) initialVideoFormat.name else initialFormat) }
    var selectedVideoFormat by remember(initialVideoFormat) { mutableStateOf(initialVideoFormat) }
    var selectedVideoResolution by remember(initialVideoQualityPreset) { mutableStateOf(initialVideoQualityPreset) }
    var selectedCompressorQuality by remember(initialCompressorQuality) { mutableStateOf(initialCompressorQuality) }
    var selectedSampleRate by remember(initialAudioExportOptions) { mutableStateOf(initialAudioExportOptions.sampleRate) }
    var selectedBitDepth by remember(initialAudioExportOptions) { mutableStateOf(initialAudioExportOptions.bitDepth) }
    var selectedStereo by remember(initialAudioExportOptions) { mutableStateOf(initialAudioExportOptions.stereoOutput) }
    var metaTitle by remember(initialAudioExportOptions) { mutableStateOf(initialAudioExportOptions.title) }
    var metaArtist by remember(initialAudioExportOptions) { mutableStateOf(initialAudioExportOptions.artist) }
    var metaAlbum by remember(initialAudioExportOptions) { mutableStateOf(initialAudioExportOptions.album) }
    var showAudioMetadata by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!isExporting) onDismiss() },
        modifier = Modifier
            .fillMaxWidth()
            .testTag("accessible_export_dialog")
            .border(
                if (isHighContrast) 2.dp else 1.dp,
                if (isHighContrast) Color.White else MaterialTheme.colorScheme.outlineVariant,
                RoundedCornerShape(20.dp)
            ),
        shape = RoundedCornerShape(20.dp),
        containerColor = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = if (exportedFile != null) "Export Succeeded!" else "Export to Single File",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Black,
                color = if (isHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (exportedFile != null) {
                    // Success View
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics {
                                liveRegion = LiveRegionMode.Assertive
                                contentDescription = "Export complete. File saved: ${exportedFile.name}. Tap Play to listen or Share to send."
                            }
                    ) {
                        Icon(
                            Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = if (isHighContrast) Color(0xFF00FF66) else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(36.dp)
                        )
                        Column {
                            Text(
                                text = exportedFile.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isHighContrast) Color.White else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Saved in Single Export File",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(Modifier.height(4.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                AccessibilityHelper.announceAction(view, "Playing exported file ${exportedFile.name}")
                                onPlayExported(exportedFile)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("btn_play_exported_result")
                                .semantics {
                                    role = Role.Button
                                    contentDescription = "Play exported file ${exportedFile.name}"
                                },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isHighContrast) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primary,
                                contentColor = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Play File")
                        }

                        OutlinedButton(
                            onClick = {
                                AccessibilityHelper.announceAction(view, "Sharing exported file ${exportedFile.name}")
                                onShareExported(exportedFile)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("btn_share_exported_result")
                                .semantics {
                                    role = Role.Button
                                    contentDescription = "Share exported file ${exportedFile.name}"
                                },
                            border = BorderStroke(if (isHighContrast) 2.dp else 1.dp, MaterialTheme.colorScheme.secondary)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share")
                        }
                    }
                } else if (isExporting) {
                    // Exporting in progress
                    val percent = (exportProgress * 100).toInt()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics {
                                liveRegion = LiveRegionMode.Polite
                                contentDescription = "Exporting file in progress: $percent percent complete."
                            },
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Merging and writing single file... $percent%",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isHighContrast) Color.White else MaterialTheme.colorScheme.onSurface
                        )
                        LinearProgressIndicator(
                            progress = { exportProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp),
                            color = if (isHighContrast) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primary,
                            trackColor = if (isHighContrast) Color(0xFF333333) else MaterialTheme.colorScheme.surfaceVariant
                        )
                    }
                } else {
                    // Pre-export configuration
                    Text(
                        text = if (isVideo) {
                            "Your edits, soundtrack, and video adjustments will be merged and exported into a single video file. Choose output format and quality below:"
                        } else {
                            "Your audio edits, effects, and trimming will be merged and exported. Choose output audio format below:"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (!isVideo) {
                        val audioFormatRows = listOf(
                            listOf("WAV" to "Lossless WAV", "MP3" to "MP3 Audio", "FLAC" to "Lossless FLAC"),
                            listOf("AAC" to "AAC Audio", "OPUS" to "Opus Audio", "M4A" to "M4A AAC")
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            audioFormatRows.forEach { rowFormats ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    rowFormats.forEach { (fmt, spokenName) ->
                                        val isSelected = selectedFormat.equals(fmt, ignoreCase = true)
                                        OutlinedButton(
                                            onClick = {
                                                selectedFormat = fmt
                                                AccessibilityHelper.announceSelection(view, "Audio format", spokenName)
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("btn_format_${fmt.lowercase()}")
                                                .semantics {
                                                    role = Role.Button
                                                    stateDescription = if (isSelected) "Selected" else "Not selected"
                                                    contentDescription = "Format $spokenName. ${if (isSelected) "Selected" else "Not selected"}"
                                                },
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                                            ),
                                            border = BorderStroke(
                                                if (isSelected) 2.dp else 1.dp,
                                                if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                            )
                                        ) {
                                            Text(
                                                text = fmt,
                                                fontWeight = if (isSelected) FontWeight.Black else FontWeight.Medium,
                                                maxLines = 1,
                                                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }

                            if (onConfirmAudioExportExtended != null) {
                                Text(
                                    text = "Sample Rate & Bit Depth",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isHighContrast) Color.White else MaterialTheme.colorScheme.onSurface
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(22050, 44100, 48000).forEach { sr ->
                                        val isSelected = selectedSampleRate == sr
                                        OutlinedButton(
                                            onClick = {
                                                selectedSampleRate = sr
                                                AccessibilityHelper.announceSelection(view, "Sample rate", "$sr Hertz")
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("btn_export_sr_$sr")
                                                .semantics {
                                                    role = Role.Button
                                                    stateDescription = if (isSelected) "Selected" else "Not selected"
                                                    contentDescription = "Sample rate $sr Hertz. ${if (isSelected) "Selected" else "Not selected"}"
                                                },
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                containerColor = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
                                            )
                                        ) {
                                            Text(
                                                text = "${sr / 1000}.${(sr % 1000) / 100}k",
                                                fontSize = 12.sp,
                                                fontWeight = if (isSelected) FontWeight.Black else FontWeight.Medium
                                            )
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(16 to "16-bit", 24 to "24-bit").forEach { (bits, label) ->
                                        val isSelected = selectedBitDepth == bits
                                        OutlinedButton(
                                            onClick = {
                                                selectedBitDepth = bits
                                                AccessibilityHelper.announceSelection(view, "Bit depth", label)
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("btn_export_bits_$bits")
                                                .semantics {
                                                    role = Role.Button
                                                    stateDescription = if (isSelected) "Selected" else "Not selected"
                                                    contentDescription = "Bit depth $label. ${if (isSelected) "Selected" else "Not selected"}"
                                                },
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                containerColor = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
                                            )
                                        ) {
                                            Text(label, fontSize = 12.sp, fontWeight = if (isSelected) FontWeight.Black else FontWeight.Medium)
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val nextStereo = !selectedStereo
                                            selectedStereo = nextStereo
                                            AccessibilityHelper.announceSelection(
                                                view,
                                                "Output channels",
                                                if (nextStereo) "Stereo" else "Mono"
                                            )
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("btn_export_channels")
                                            .semantics {
                                                role = Role.Button
                                                stateDescription = if (selectedStereo) "Stereo" else "Mono"
                                                contentDescription = "Output channels: ${if (selectedStereo) "Stereo" else "Mono"}. Tap to toggle."
                                            },
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = if (selectedStereo) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
                                        )
                                    ) {
                                        Text(if (selectedStereo) "Stereo" else "Mono", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                OutlinedButton(
                                    onClick = {
                                        val nextShow = !showAudioMetadata
                                        showAudioMetadata = nextShow
                                        AccessibilityHelper.announceStateChange(view, "Metadata tags", nextShow)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("btn_export_toggle_tags")
                                        .semantics {
                                            role = Role.Button
                                            contentDescription = if (showAudioMetadata) "Hide ID3 and RIFF Tags" else "Edit Title, Artist and Album Tags"
                                        }
                                ) {
                                    Text(if (showAudioMetadata) "Hide ID3 / RIFF Tags" else "Edit Title, Artist & Album Tags")
                                }
                                if (showAudioMetadata) {
                                    OutlinedTextField(
                                        value = metaTitle,
                                        onValueChange = { metaTitle = it },
                                        label = { Text("Track Title Tag") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().testTag("input_export_tag_title")
                                    )
                                    OutlinedTextField(
                                        value = metaArtist,
                                        onValueChange = { metaArtist = it },
                                        label = { Text("Artist Tag") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().testTag("input_export_tag_artist")
                                    )
                                    OutlinedTextField(
                                        value = metaAlbum,
                                        onValueChange = { metaAlbum = it },
                                        label = { Text("Album Tag") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().testTag("input_export_tag_album")
                                    )
                                }
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Output Video Format",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (isHighContrast) Color.White else MaterialTheme.colorScheme.onSurface
                            )
                            val videoFormatRows = VideoFormatOption.entries.chunked(3)
                            videoFormatRows.forEach { row ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    row.forEach { fmt ->
                                        val isSelected = selectedVideoFormat == fmt
                                        OutlinedButton(
                                            onClick = {
                                                selectedVideoFormat = fmt
                                                selectedFormat = fmt.name
                                                AccessibilityHelper.announceSelection(view, "Video format", fmt.label)
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("btn_video_format_${fmt.extension}")
                                                .semantics {
                                                    role = Role.Button
                                                    stateDescription = if (isSelected) "Selected" else "Not selected"
                                                    contentDescription = "Video format ${fmt.label}. ${if (isSelected) "Selected" else "Not selected"}"
                                                },
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                                            ),
                                            border = BorderStroke(
                                                if (isSelected) 2.dp else 1.dp,
                                                if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                            )
                                        ) {
                                            Text(
                                                text = fmt.extension.uppercase(),
                                                fontWeight = if (isSelected) FontWeight.Black else FontWeight.Medium,
                                                maxLines = 1,
                                                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                    if (row.size < 3) {
                                        repeat(3 - row.size) {
                                            Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }
                            }

                            Text(
                                text = "Video Quality Preset",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (isHighContrast) Color.White else MaterialTheme.colorScheme.onSurface
                            )
                            val qualityChoices = listOf(
                                Triple("Original", VideoResolutionPreset.ORIGINAL, CompressorQuality.HIGH),
                                Triple("High (1080p)", VideoResolutionPreset.RES_1080P, CompressorQuality.HIGH),
                                Triple("Medium (720p)", VideoResolutionPreset.RES_720P, CompressorQuality.MEDIUM),
                                Triple("Low (480p)", VideoResolutionPreset.RES_480P, CompressorQuality.LOW)
                            )
                            qualityChoices.chunked(2).forEach { qRow ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    qRow.forEach { (qLabel, resPreset, compQuality) ->
                                        val isSelected = selectedVideoResolution == resPreset && selectedCompressorQuality == compQuality
                                        val qTag = when (resPreset) {
                                            VideoResolutionPreset.ORIGINAL -> "original"
                                            VideoResolutionPreset.RES_1080P -> "1080p"
                                            VideoResolutionPreset.RES_720P -> "720p"
                                            VideoResolutionPreset.RES_480P -> "480p"
                                            else -> resPreset.name.lowercase()
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                selectedVideoResolution = resPreset
                                                selectedCompressorQuality = compQuality
                                                AccessibilityHelper.announceSelection(view, "Video quality", qLabel)
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("btn_video_quality_$qTag")
                                                .semantics {
                                                    role = Role.Button
                                                    stateDescription = if (isSelected) "Selected" else "Not selected"
                                                    contentDescription = "Video quality $qLabel. ${if (isSelected) "Selected" else "Not selected"}"
                                                },
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                containerColor = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
                                            ),
                                            border = BorderStroke(
                                                if (isSelected) 2.dp else 1.dp,
                                                if (isSelected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline
                                            )
                                        ) {
                                            Text(
                                                text = qLabel,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = if (isSelected) FontWeight.Black else FontWeight.Medium,
                                                maxLines = 1,
                                                color = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = fileName,
                        onValueChange = { fileName = it },
                        label = { Text("Output File Name") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_export_filename")
                            .semantics {
                                contentDescription = "Output File Name text input. Current name is $fileName"
                            },
                        singleLine = true
                    )
                }
            }
        },
        confirmButton = {
            if (exportedFile != null) {
                Button(
                    onClick = {
                        AccessibilityHelper.announceAction(view, "Closed export dialog")
                        onDismiss()
                    },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("btn_export_done")
                        .semantics {
                            role = Role.Button
                            contentDescription = "Close export summary"
                        }
                ) {
                    Text("Close")
                }
            } else if (!isExporting) {
                Button(
                    onClick = {
                        val base = fileName.trim().ifEmpty { defaultFileName }
                        AccessibilityHelper.announceAction(
                            view,
                            if (isVideo) "Starting export of ${selectedVideoFormat.extension.uppercase()} video file $base"
                            else "Starting export of $selectedFormat audio file $base"
                        )
                        if (isVideo && onConfirmVideoExport != null) {
                            onConfirmVideoExport(
                                base,
                                selectedVideoFormat,
                                selectedVideoResolution,
                                selectedCompressorQuality
                            )
                        } else if (!isVideo && onConfirmAudioExportExtended != null) {
                            onConfirmAudioExportExtended(
                                base,
                                selectedFormat,
                                com.example.audio.AudioExportOptions(
                                    sampleRate = selectedSampleRate,
                                    bitDepth = selectedBitDepth,
                                    stereoOutput = selectedStereo,
                                    title = metaTitle.trim(),
                                    artist = metaArtist.trim(),
                                    album = metaAlbum.trim()
                                )
                            )
                        } else {
                            onConfirmExport(base, if (isVideo) selectedVideoFormat.extension.uppercase() else selectedFormat)
                        }
                    },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("btn_confirm_export")
                        .semantics {
                            role = Role.Button
                            contentDescription = if (isVideo) {
                                "Save ${selectedVideoFormat.extension.uppercase()} File"
                            } else {
                                "Save $selectedFormat File"
                            }
                        },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                        contentColor = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isVideo) "Save ${selectedVideoFormat.extension.uppercase()} File" else "Save $selectedFormat File",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        },
        dismissButton = {
            if (!isExporting && exportedFile == null) {
                OutlinedButton(
                    onClick = {
                        AccessibilityHelper.announceAction(view, "Cancelled export")
                        onDismiss()
                    },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("btn_cancel_export")
                        .semantics {
                            role = Role.Button
                            contentDescription = "Cancel export"
                        }
                ) {
                    Text("Cancel")
                }
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccessibilitySettingsSheet(
    isHighContrast: Boolean,
    isHapticsEnabled: Boolean,
    defaultExportFormat: String,
    onSaveSettings: (highContrast: Boolean, hapticsEnabled: Boolean, exportFormat: String) -> Unit,
    onOpenUserGuide: () -> Unit = {},
    onOpenWhatsNew: () -> Unit = {},
    autoCheckUpdates: Boolean = true,
    updateCheckState: UpdateCheckState = UpdateCheckState.Idle,
    lastUpdateCheckMs: Long = 0L,
    updateProvider: String = StudioPreferences.UPDATE_PROVIDER_AUTO,
    githubOwner: String = "",
    githubRepo: String = "",
    onToggleAutoCheckUpdates: ((Boolean) -> Unit)? = null,
    onSaveGitHubSource: ((provider: String, owner: String, repo: String) -> Unit)? = null,
    onCheckForUpdates: (() -> Unit)? = null,
    onDownloadUpdate: ((String) -> Unit)? = null,
    onShareApkLink: (() -> Unit)? = null,
    currentSettings: StudioSettingsState? = null,
    recordingCapabilityProbe: RecordingCapabilityProbe = AndroidRecordingCapabilityProbe,
    onImmediateSettingsUpdate: ((StudioSettingsState) -> Unit)? = null,
    onSaveFullSettings: ((StudioSettingsState) -> Unit)? = null,
    hasFolderAccess: Boolean = false,
    onRequestFolderAccess: (() -> Unit)? = null,
    onOpenRecordingSettings: (() -> Unit)? = null,
    onOpenAbout: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val sheetContext = LocalContext.current
    val view = LocalView.current
    val initialState = remember(
        currentSettings,
        isHighContrast,
        isHapticsEnabled,
        defaultExportFormat,
        autoCheckUpdates,
        updateProvider,
        githubOwner,
        githubRepo
    ) {
        (currentSettings ?: StudioSettingsState()).copy(
            isHighContrast = isHighContrast,
            isHapticsEnabled = isHapticsEnabled,
            defaultExportFormat = defaultExportFormat,
            autoCheckUpdates = autoCheckUpdates,
            updateProvider = updateProvider,
            githubOwner = githubOwner,
            githubRepo = githubRepo
        )
    }
    var draftHighContrast by remember(isHighContrast) { mutableStateOf(isHighContrast) }
    var draftHapticsEnabled by remember(isHapticsEnabled) { mutableStateOf(isHapticsEnabled) }
    var draftExportFormat by remember(defaultExportFormat) { mutableStateOf(defaultExportFormat) }
    var draftAutoCheckUpdates by remember(autoCheckUpdates) { mutableStateOf(autoCheckUpdates) }
    var draftUpdateProvider by remember(updateProvider) { mutableStateOf(updateProvider) }
    var draftGithubOwner by remember(githubOwner) { mutableStateOf(githubOwner) }
    var draftGithubRepo by remember(githubRepo) { mutableStateOf(githubRepo) }
    var draftStudioSettings by remember(initialState) { mutableStateOf(initialState) }
    var showScrubSpeedDialog by remember { mutableStateOf(false) }
    var showPlaybackSpeedDialog by remember { mutableStateOf(false) }

    fun currentMergedSettings(): StudioSettingsState {
        return draftStudioSettings.copy(
            isHighContrast = draftHighContrast,
            isHapticsEnabled = draftHapticsEnabled,
            defaultExportFormat = draftExportFormat,
            autoCheckUpdates = draftAutoCheckUpdates,
            updateProvider = draftUpdateProvider,
            githubOwner = draftGithubOwner,
            githubRepo = draftGithubRepo
        )
    }

    fun applyImmediateChange(updated: StudioSettingsState) {
        draftStudioSettings = updated
        draftHighContrast = updated.isHighContrast
        draftHapticsEnabled = updated.isHapticsEnabled
        draftExportFormat = updated.defaultExportFormat
        onImmediateSettingsUpdate?.invoke(updated)
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (draftHighContrast) Color.Black else MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("accessibility_settings_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "STUDIO & ACCESSIBILITY SETTINGS",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Black,
                    color = if (draftHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = {
                        AccessibilityHelper.announceAction(view, "Closed Settings")
                        onDismiss()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("btn_close_settings_sheet")
                        .semantics {
                            role = Role.Button
                            contentDescription = "Close Settings"
                        }
                ) {
                    Icon(Icons.Default.Close, contentDescription = null)
                }
            }

            // Direct Quick Buttons inside Settings: Recording Settings | About
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        AccessibilityHelper.announceAction(view, "Opening Recording Settings")
                        onOpenRecordingSettings?.invoke()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_settings_recording_settings")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Recording Settings. Configure microphone source, sample rate, noise suppression, and audio buffer settings."
                        },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        if (draftHighContrast) 2.dp else 1.dp,
                        if (draftHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline
                    )
                ) {
                    Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Recording Settings", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = {
                        AccessibilityHelper.announceAction(view, "Opening About Accessible Studio")
                        onOpenAbout?.invoke()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_settings_about")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "About Accessible Studio. View app info, updates, WhatsApp community, User Guide, and What's New."
                        },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        if (draftHighContrast) 2.dp else 1.dp,
                        if (draftHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline
                    )
                ) {
                    Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("About", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }

            // Direct Speed Buttons inside Settings: Change Rewind/Forward Speed | Change Playback Speed
            val activeScrubLabel = StudioPreferences.formatScrubSpeedLabel(draftStudioSettings.audioScrubSpeed)
            val activePlaybackRateLabel = StudioPreferences.formatPlaybackRateLabel(draftStudioSettings.audioPlaybackRate)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        AccessibilityHelper.announceAction(view, "Opening Rewind and Forward Speed options")
                        showScrubSpeedDialog = true
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp)
                        .testTag("btn_settings_change_scrub_speed")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            stateDescription = activeScrubLabel
                            contentDescription = "Change Rewind and Forward Speed. Current speed is $activeScrubLabel. Double tap to change."
                        },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        if (draftHighContrast) 2.dp else 1.dp,
                        if (draftHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline
                    )
                ) {
                    Icon(Icons.Default.FastForward, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Column {
                        Text("Change Rewind/Forward Speed", fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 2)
                        Text(
                            text = "Speed: $activeScrubLabel",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp,
                            color = if (draftHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                        )
                    }
                }
                OutlinedButton(
                    onClick = {
                        AccessibilityHelper.announceAction(view, "Opening Playback Speed and Playback Rate options")
                        showPlaybackSpeedDialog = true
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp)
                        .testTag("btn_settings_change_playback_speed")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            stateDescription = activePlaybackRateLabel
                            contentDescription = "Change Playback Speed and Playback Rate. Current rate is $activePlaybackRateLabel. Double tap to change."
                        },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        if (draftHighContrast) 2.dp else 1.dp,
                        if (draftHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline
                    )
                ) {
                    Icon(Icons.Default.Speed, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Column {
                        Text("Change Playback Speed", fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 2)
                        Text(
                            text = "Rate: $activePlaybackRateLabel",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp,
                            color = if (draftHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // 1. Export Selection Format (WAV / MP3 / FLAC / M4A)
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("card_export_selection_format"),
                colors = CardDefaults.cardColors(
                    containerColor = if (draftHighContrast) Color(0xFF161616) else MaterialTheme.colorScheme.surfaceVariant
                ),
                border = BorderStroke(
                    if (draftHighContrast) 2.dp else 1.dp,
                    if (draftHighContrast) Color.White else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Download,
                            contentDescription = null,
                            tint = if (draftHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(26.dp)
                        )
                        Column {
                            Text(
                                text = "Export Selection Format",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (draftHighContrast) Color.White else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Default audio format used when saving or exporting ($draftExportFormat selected)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    val formatsRow1 = listOf("WAV", "MP3", "FLAC")
                    val formatsRow2 = listOf("AAC", "OPUS", "M4A")
                    listOf(formatsRow1, formatsRow2).forEach { rowFormats ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowFormats.forEach { fmt ->
                                val isSelected = draftExportFormat == fmt
                                OutlinedButton(
                                    onClick = {
                                        draftExportFormat = fmt
                                        AccessibilityHelper.announceSelection(view, "Default export format", fmt)
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("btn_settings_format_${fmt.lowercase()}")
                                        .semantics {
                                            role = Role.Button
                                            stateDescription = if (isSelected) "Selected" else "Not selected"
                                            contentDescription = "Export Selection Format $fmt. ${if (isSelected) "Selected" else "Tap to select"}"
                                        },
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                                    ),
                                    border = BorderStroke(
                                        if (isSelected) 2.dp else 1.dp,
                                        if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                    )
                                ) {
                                    Text(
                                        text = if (isSelected) "✓ $fmt" else fmt,
                                        fontWeight = if (isSelected) FontWeight.Black else FontWeight.Medium,
                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else if (draftHighContrast) Color.White else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. High Contrast Mode Toggle
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = if (draftHighContrast) Color(0xFF161616) else MaterialTheme.colorScheme.surfaceVariant
                ),
                border = BorderStroke(
                    if (draftHighContrast) 2.dp else 1.dp,
                    if (draftHighContrast) Color.White else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .accessibleToggleRow(
                            label = "High Contrast Mode",
                            checked = draftHighContrast,
                            onToggle = { enabled ->
                                applyImmediateChange(currentMergedSettings().copy(isHighContrast = enabled))
                                AccessibilityHelper.announceStateChange(view, "High Contrast Mode", enabled)
                            }
                        )
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Visibility,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                        Column {
                            Text(
                                text = "High Contrast Mode",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (draftHighContrast) Color.White else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Pure black OLED theme, neon borders, and max readability for TalkBack and low-vision",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = draftHighContrast,
                        onCheckedChange = { enabled ->
                            applyImmediateChange(currentMergedSettings().copy(isHighContrast = enabled))
                            AccessibilityHelper.announceStateChange(view, "High Contrast Mode", enabled)
                        },
                        modifier = Modifier
                            .testTag("switch_high_contrast")
                            .semantics {
                                stateDescription = if (draftHighContrast) "On" else "Off"
                                contentDescription = "High Contrast Mode switch"
                            },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.Black,
                            checkedTrackColor = MaterialTheme.colorScheme.secondary
                        )
                    )
                }
            }

            // 3. Haptic Feedback Toggle
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = if (draftHighContrast) Color(0xFF161616) else MaterialTheme.colorScheme.surfaceVariant
                ),
                border = BorderStroke(
                    if (draftHighContrast) 2.dp else 1.dp,
                    if (draftHighContrast) Color.White else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .accessibleToggleRow(
                            label = "Tactile Haptic Feedback",
                            checked = draftHapticsEnabled,
                            onToggle = { enabled ->
                                draftHapticsEnabled = enabled
                                AccessibilityHelper.announceStateChange(view, "Tactile Haptic Feedback", enabled)
                            }
                        )
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Vibration,
                            contentDescription = null,
                            tint = if (draftHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                        Column {
                            Text(
                                text = "Tactile Haptic Feedback",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (draftHighContrast) Color.White else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Vibrate on play/pause, marker cuts, step nudges, and export completion",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = draftHapticsEnabled,
                        onCheckedChange = { enabled ->
                            draftHapticsEnabled = enabled
                            AccessibilityHelper.announceStateChange(view, "Tactile Haptic Feedback", enabled)
                        },
                        modifier = Modifier
                            .testTag("switch_haptics")
                            .semantics {
                                stateDescription = if (draftHapticsEnabled) "On" else "Off"
                                contentDescription = "Tactile Haptic Feedback switch"
                            },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.Black,
                            checkedTrackColor = MaterialTheme.colorScheme.secondary
                        )
                    )
                }
            }

            // 4. Display & Visual Controls Section
            DisplayVisualControlsCard(
                isHighContrast = draftHighContrast,
                visualModeEnabled = draftStudioSettings.visualModeEnabled,
                showZoomControls = draftStudioSettings.showZoomControls,
                showWaveformDisplay = draftStudioSettings.showWaveformDisplay,
                onVisualModeChange = { enabled ->
                    applyImmediateChange(currentMergedSettings().copy(visualModeEnabled = enabled))
                },
                onZoomControlsChange = { enabled ->
                    applyImmediateChange(currentMergedSettings().copy(showZoomControls = enabled))
                },
                onWaveformDisplayChange = { enabled ->
                    applyImmediateChange(currentMergedSettings().copy(showWaveformDisplay = enabled))
                }
            )

            // 5. Recording Settings Section
            RecordingSettingsCard(
                settings = currentMergedSettings(),
                isHighContrast = draftHighContrast,
                capabilityProbe = recordingCapabilityProbe,
                onUpdateSettings = { updated ->
                    applyImmediateChange(updated)
                },
                onResetRecordingDefaults = {
                    applyImmediateChange(currentMergedSettings().withResetRecordingDefaults())
                }
            )

            // 6. Saved Projects & Workflow Storage Details
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("card_saved_projects_location"),
                colors = CardDefaults.cardColors(
                    containerColor = if (draftHighContrast) Color(0xFF141414) else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                ),
                border = BorderStroke(
                    if (draftHighContrast) 2.dp else 1.dp,
                    if (draftHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant
                ),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "SAVED PROJECTS & WORKFLOW LOCATION",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Black,
                        color = if (draftHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "• Where Saved Projects Appear in App:\n" +
                            "When you create a project or save from a workflow using Save, it appears on the Home Screen under \"Existing Projects\" with a Saved or Edited status badge. Tap any saved project there to reopen it in Project Hub with all trims, cuts, effects, and workflow state intact.",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (draftHighContrast) Color.White else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "• Internal Project Workflow Folder:\n" +
                            "Editable project files and workflow drafts are stored privately in app internal storage (filesDir/studio_projects/ and projects.json) so unfinished projects remain safe and editable separately from final exports.",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (draftHighContrast) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "• Final Rendered Exports Location:\n" +
                            "When you run Export, finished files appear in the Exports tab and are saved to Music/Audio Studio/ (for audio) or Movies/Accessible Studio/ (for video).",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (draftHighContrast) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (onRequestFolderAccess != null) {
                        OutlinedButton(
                            onClick = {
                                AccessibilityHelper.announceAction(view, "Opening storage folder access picker")
                                onRequestFolderAccess()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_settings_grant_folder_access")
                                .semantics {
                                    role = Role.Button
                                    stateDescription = if (hasFolderAccess) "Granted" else "Not granted"
                                    contentDescription = "Manage Folder Storage Access. Status: ${if (hasFolderAccess) "Granted" else "Tap to grant folder access"}"
                                },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = if (hasFolderAccess) "Folder Access Granted (Add Another Folder)" else "Grant Folder Storage Access",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Primary Save All Settings Button
            Button(
                onClick = {
                    val finalSettings = currentMergedSettings()
                    AccessibilityHelper.announceAction(view, "Saved all settings with export format $draftExportFormat")
                    onSaveFullSettings?.invoke(finalSettings)
                    onSaveSettings(draftHighContrast, draftHapticsEnabled, draftExportFormat)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("btn_save_settings")
                    .semantics {
                        role = Role.Button
                        contentDescription = "Save all settings. Export format $draftExportFormat, High contrast ${if (draftHighContrast) "On" else "Off"}, Haptics ${if (draftHapticsEnabled) "On" else "Off"}, Visual mode ${if (draftStudioSettings.visualModeEnabled) "On" else "Off"}"
                    },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (draftHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                    contentColor = if (draftHighContrast) Color.Black else MaterialTheme.colorScheme.onPrimary
                ),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Save All Settings ($draftExportFormat)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Black
                )
            }

            // ABOUT ACCESSIBLE STUDIO SECTION
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("card_about_accessible_studio"),
                colors = CardDefaults.cardColors(
                    containerColor = if (draftHighContrast) Color(0xFF121212) else MaterialTheme.colorScheme.surface
                ),
                border = BorderStroke(
                    if (draftHighContrast) 2.dp else 1.dp,
                    if (draftHighContrast) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "ABOUT ACCESSIBLE STUDIO",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Accessible Studio v${com.example.BuildConfig.VERSION_NAME} is made for everyone. It is simple, fast and easy to use. It works with TalkBack and touch. Everyone can create, edit and share easily.",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Storage & Format Features:",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Black,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = "• Preserves your exact opened file name when saving\n" +
                                        "• Default Export Selection Format (WAV, MP3, FLAC, M4A)\n" +
                                        "• Audio saved to: Music/Audio Studio/\n" +
                                        "• Video saved to: Movies/Accessible Studio/\n" +
                                        "• Anti-crackle Mic Recording & 7-Band Equalizer",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                    Text(
                        text = "⚡ 100% OFFLINE CAPABILITY: All audio processing, filters, DSP effects, trimming, video rendering, and single-file exports are performed 100% on-device without requiring internet access.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (draftHighContrast) Color.White else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Version ${com.example.BuildConfig.VERSION_NAME} • 100% Free & Open Accessible Studio • 100% Offline",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // App Updates Controls (Automatic Toggle + Manual Check Button)
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("card_about_updates"),
                        colors = CardDefaults.cardColors(
                            containerColor = if (draftHighContrast) Color(0xFF1A1A1A) else MaterialTheme.colorScheme.surfaceVariant
                        ),
                        border = BorderStroke(
                            if (draftHighContrast) 1.5.dp else 1.dp,
                            if (draftHighContrast) Color.White else MaterialTheme.colorScheme.outlineVariant
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .accessibleToggleRow(
                                        label = "Automatic Check for Updates",
                                        checked = draftAutoCheckUpdates,
                                        onToggle = { enabled ->
                                            draftAutoCheckUpdates = enabled
                                            AccessibilityHelper.announceStateChange(view, "Automatic Check for Updates", enabled)
                                            onToggleAutoCheckUpdates?.invoke(enabled)
                                        }
                                    ),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.SystemUpdate,
                                        contentDescription = null,
                                        tint = if (draftHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Column {
                                        Text(
                                            text = "Automatic Check for Updates",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (draftHighContrast) Color.White else MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Automatically check for newer Accessible Studio builds when opening the app or About section",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                Switch(
                                    checked = draftAutoCheckUpdates,
                                    onCheckedChange = { enabled ->
                                        draftAutoCheckUpdates = enabled
                                        AccessibilityHelper.announceStateChange(view, "Automatic Check for Updates", enabled)
                                        onToggleAutoCheckUpdates?.invoke(enabled)
                                    },
                                    modifier = Modifier
                                        .testTag("switch_auto_check_updates")
                                        .semantics {
                                            stateDescription = if (draftAutoCheckUpdates) "On" else "Off"
                                            contentDescription = "Automatic Check for Updates. Currently ${if (draftAutoCheckUpdates) "enabled" else "disabled"}. Double tap to toggle."
                                        },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.Black,
                                        checkedTrackColor = MaterialTheme.colorScheme.secondary
                                    )
                                )
                            }

                            val isChecking = updateCheckState is UpdateCheckState.Checking
                            Button(
                                onClick = {
                                    AccessibilityHelper.announceAction(view, "Checking for updates")
                                    onCheckForUpdates?.invoke()
                                },
                                enabled = !isChecking && onCheckForUpdates != null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("btn_about_check_updates")
                                    .semantics {
                                        role = Role.Button
                                        contentDescription = if (isChecking) {
                                            "Checking for updates, please wait."
                                        } else {
                                            "Check for Updates now. Current version ${com.example.BuildConfig.VERSION_NAME}."
                                        }
                                    },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (draftHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                                    contentColor = if (draftHighContrast) Color.Black else MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                if (isChecking) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = if (draftHighContrast) Color.Black else MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Checking for Updates...", fontWeight = FontWeight.Black)
                                } else {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Check for Updates", fontWeight = FontWeight.Black)
                                }
                            }

                            val statusMessage = when (updateCheckState) {
                                is UpdateCheckState.Checking -> "Checking Accessible Studio server for a newer build..."
                                is UpdateCheckState.UpToDate -> {
                                    val timeStr = AppUpdateChecker.formatCheckedTime(updateCheckState.checkedAtMs)
                                    if (timeStr.isNotEmpty()) {
                                        "You are up to date (v${updateCheckState.currentVersion}). Checked $timeStr."
                                    } else {
                                        "You are up to date (v${updateCheckState.currentVersion})."
                                    }
                                }
                                is UpdateCheckState.UpdateAvailable -> {
                                    "Update available: v${updateCheckState.latestVersion}. ${updateCheckState.releaseNotes}"
                                }
                                is UpdateCheckState.Error -> updateCheckState.message
                                is UpdateCheckState.Idle -> {
                                    val timeStr = AppUpdateChecker.formatCheckedTime(lastUpdateCheckMs)
                                    if (timeStr.isNotEmpty()) {
                                        "Last checked: $timeStr"
                                    } else if (draftAutoCheckUpdates) {
                                        "Automatic update checks are enabled. Tap Check for Updates anytime."
                                    } else {
                                        "Automatic update checks are off. Tap Check for Updates to check manually."
                                    }
                                }
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        color = when (updateCheckState) {
                                            is UpdateCheckState.UpdateAvailable -> MaterialTheme.colorScheme.primaryContainer
                                            is UpdateCheckState.Error -> MaterialTheme.colorScheme.errorContainer
                                            else -> if (draftHighContrast) Color.Black else MaterialTheme.colorScheme.surface
                                        },
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .padding(10.dp)
                                    .testTag("card_about_update_status")
                                    .semantics {
                                        liveRegion = LiveRegionMode.Polite
                                        contentDescription = statusMessage
                                    },
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = statusMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = if (updateCheckState is UpdateCheckState.UpdateAvailable) FontWeight.Bold else FontWeight.Medium,
                                    color = when (updateCheckState) {
                                        is UpdateCheckState.UpdateAvailable -> MaterialTheme.colorScheme.onPrimaryContainer
                                        is UpdateCheckState.Error -> MaterialTheme.colorScheme.onErrorContainer
                                        else -> if (draftHighContrast) Color.White else MaterialTheme.colorScheme.onSurface
                                    },
                                    modifier = Modifier.testTag("txt_about_update_status")
                                )

                                if (updateCheckState is UpdateCheckState.UpdateAvailable) {
                                    Button(
                                        onClick = {
                                            AccessibilityHelper.announceAction(view, "Downloading Accessible Studio version ${updateCheckState.latestVersion}")
                                            onDownloadUpdate?.invoke(updateCheckState.downloadUrl)
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("btn_about_download_update")
                                            .semantics {
                                                role = Role.Button
                                                contentDescription = "Download Accessible Studio version ${updateCheckState.latestVersion} APK update."
                                            },
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Download Update (v${updateCheckState.latestVersion})", fontWeight = FontWeight.Black)
                                    }
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    AccessibilityHelper.announceAction(view, "Sharing APK link and Accessible Studio details")
                                    if (onShareApkLink != null) {
                                        onShareApkLink()
                                    } else {
                                        val url = AppUpdateChecker.resolveShareableApkUrl(sheetContext, updateCheckState)
                                        val version = (updateCheckState as? UpdateCheckState.UpdateAvailable)?.latestVersion
                                            ?: com.example.BuildConfig.VERSION_NAME
                                        AppUpdateChecker.shareApkDirectLink(sheetContext, url, version)
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("btn_about_share_apk_link")
                                    .semantics {
                                        role = Role.Button
                                        contentDescription = "Share APK Direct Link along with a detailed article about what Accessible Studio does and its special features"
                                    },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Share APK & App Article", fontWeight = FontWeight.Bold)
                            }

                            // Update Source Selector (Hosted Server vs GitHub Releases)
                            if (onSaveGitHubSource != null) {
                                Text(
                                    text = "Update Publish Source",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    val isServerSelected = draftUpdateProvider != StudioPreferences.UPDATE_PROVIDER_GITHUB
                                    OutlinedButton(
                                        onClick = {
                                            draftUpdateProvider = StudioPreferences.UPDATE_PROVIDER_AUTO
                                            AccessibilityHelper.announceSelection(view, "Update source", "App Server")
                                            onSaveGitHubSource(
                                                StudioPreferences.UPDATE_PROVIDER_AUTO,
                                                draftGithubOwner,
                                                draftGithubRepo
                                            )
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("btn_update_source_server")
                                            .semantics {
                                                role = Role.Button
                                                stateDescription = if (isServerSelected) "Selected" else "Not selected"
                                                contentDescription = "Default App Server update source. ${if (isServerSelected) "Selected" else "Tap to select"}"
                                            },
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = if (isServerSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                                        ),
                                        border = BorderStroke(
                                            if (isServerSelected) 2.dp else 1.dp,
                                            if (isServerSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                        )
                                    ) {
                                        Text(
                                            text = if (isServerSelected) "✓ App Server" else "App Server",
                                            fontWeight = if (isServerSelected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    }

                                    val isGitHubSelected = draftUpdateProvider == StudioPreferences.UPDATE_PROVIDER_GITHUB
                                    OutlinedButton(
                                        onClick = {
                                            draftUpdateProvider = StudioPreferences.UPDATE_PROVIDER_GITHUB
                                            AccessibilityHelper.announceSelection(view, "Update source", "GitHub Releases")
                                            onSaveGitHubSource(
                                                StudioPreferences.UPDATE_PROVIDER_GITHUB,
                                                draftGithubOwner,
                                                draftGithubRepo
                                            )
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("btn_update_source_github")
                                            .semantics {
                                                role = Role.Button
                                                stateDescription = if (isGitHubSelected) "Selected" else "Not selected"
                                                contentDescription = "GitHub Releases update source. ${if (isGitHubSelected) "Selected" else "Tap to select"}"
                                            },
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = if (isGitHubSelected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
                                        ),
                                        border = BorderStroke(
                                            if (isGitHubSelected) 2.dp else 1.dp,
                                            if (isGitHubSelected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline
                                        )
                                    ) {
                                        Text(
                                            text = if (isGitHubSelected) "✓ GitHub" else "GitHub",
                                            fontWeight = if (isGitHubSelected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    }
                                }

                                if (draftUpdateProvider == StudioPreferences.UPDATE_PROVIDER_GITHUB) {
                                    OutlinedTextField(
                                        value = draftGithubOwner,
                                        onValueChange = { draftGithubOwner = it },
                                        label = { Text("GitHub Owner / Username") },
                                        placeholder = { Text("e.g. octocat") },
                                        singleLine = true,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("input_github_owner")
                                            .semantics {
                                                contentDescription = "GitHub repository owner or username. Current value: ${draftGithubOwner.ifBlank { "empty" }}"
                                            }
                                    )
                                    OutlinedTextField(
                                        value = draftGithubRepo,
                                        onValueChange = { draftGithubRepo = it },
                                        label = { Text("GitHub Repository Name") },
                                        placeholder = { Text("e.g. accessible-studio") },
                                        singleLine = true,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("input_github_repo")
                                            .semantics {
                                                contentDescription = "GitHub repository name. Current value: ${draftGithubRepo.ifBlank { "empty" }}"
                                            }
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            AccessibilityHelper.announceAction(view, "Saved GitHub source and checking updates")
                                            onSaveGitHubSource(
                                                StudioPreferences.UPDATE_PROVIDER_GITHUB,
                                                draftGithubOwner,
                                                draftGithubRepo
                                            )
                                            onCheckForUpdates?.invoke()
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("btn_save_github_source")
                                            .semantics {
                                                role = Role.Button
                                                contentDescription = "Save GitHub repository and check GitHub Releases for updates"
                                            },
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text("Save & Check GitHub Releases", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (draftHighContrast) Color(0xFF1A1A1A) else MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f)
                        ),
                        border = BorderStroke(
                            if (draftHighContrast) 1.5.dp else 1.dp,
                            if (draftHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("card_about_whatsapp_feedback")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Feedback & Community",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Black,
                                color = if (draftHighContrast) Color.White else MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Text(
                                text = "If you want to give feedback on Accessible Studio, join our WhatsApp group directly.",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (draftHighContrast) Color.White else MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Button(
                                onClick = {
                                    AccessibilityHelper.announceAction(view, "Opening WhatsApp group link")
                                    try {
                                        sheetContext.startActivity(createWhatsAppGroupInviteIntent())
                                    } catch (_: Throwable) {
                                        Toast.makeText(
                                            sheetContext,
                                            "Unable to open link. Please install WhatsApp or a web browser.",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("btn_about_join_whatsapp_group")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = "Join Our WhatsApp Group. Tap to give feedback and open the WhatsApp group invite link."
                                    },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (draftHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                                    contentColor = if (draftHighContrast) Color.Black else MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                Icon(Icons.Default.Group, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Join Our WhatsApp Group", fontWeight = FontWeight.Black)
                            }
                        }
                    }

                    Button(
                        onClick = {
                            AccessibilityHelper.announceAction(view, "Showing User Guide")
                            onOpenUserGuide()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("btn_about_user_guide")
                            .semantics {
                                role = Role.Button
                                contentDescription = "User Guide in English and Hindi. Tap to read complete app instructions."
                            },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Help, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("User Guide (English & हिंदी)", fontWeight = FontWeight.Black)
                    }
                    OutlinedButton(
                        onClick = {
                            AccessibilityHelper.announceAction(view, "Showing What's New")
                            onOpenWhatsNew()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("btn_about_whats_new")
                            .semantics {
                                role = Role.Button
                                contentDescription = "What's New. Tap to view recent updates and fixes in Version ${com.example.BuildConfig.VERSION_NAME}."
                            },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            if (draftHighContrast) 1.5.dp else 1.dp,
                            if (draftHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Icon(Icons.Default.NewReleases, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("What's New (नया क्या है)", fontWeight = FontWeight.Black)
                    }
                }
            }
        }
    }

    if (showScrubSpeedDialog) {
        AlertDialog(
            onDismissRequest = { showScrubSpeedDialog = false },
            modifier = Modifier.testTag("dialog_settings_scrub_speed"),
            containerColor = if (draftHighContrast) Color.Black else MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = "Change Rewind / Forward Speed",
                    fontWeight = FontWeight.Black,
                    color = if (draftHighContrast) Color.White else MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Choose speed multiplier used when tapping Rewind or Forward:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    StudioPreferences.SUPPORTED_SCRUB_SPEED_OPTIONS.forEach { spd ->
                        val isSelected = kotlin.math.abs(draftStudioSettings.audioScrubSpeed - spd) < 0.04f
                        val label = StudioPreferences.formatScrubSpeedLabel(spd)
                        OutlinedButton(
                            onClick = {
                                val normalized = StudioPreferences.normalizeScrubSpeed(spd)
                                StudioPreferences.saveAudioScrubSpeed(sheetContext, normalized)
                                applyImmediateChange(currentMergedSettings().copy(audioScrubSpeed = normalized))
                                AccessibilityHelper.announceSelection(view, "Rewind and forward speed", label)
                                showScrubSpeedDialog = false
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_dialog_scrub_speed_$label")
                                .semantics {
                                    role = Role.Button
                                    stateDescription = if (isSelected) "Selected" else "Not selected"
                                    contentDescription = "Rewind and forward speed $label. ${if (isSelected) "Selected" else "Tap to select"}"
                                },
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                            ),
                            border = BorderStroke(
                                if (isSelected) 2.dp else 1.dp,
                                if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                            )
                        ) {
                            Text(
                                text = if (isSelected) "✓ $label" else label,
                                fontWeight = if (isSelected) FontWeight.Black else FontWeight.SemiBold,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else if (draftHighContrast) Color.White else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { showScrubSpeedDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("btn_dialog_scrub_speed_close")
                ) {
                    Text("Done", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showPlaybackSpeedDialog) {
        AlertDialog(
            onDismissRequest = { showPlaybackSpeedDialog = false },
            modifier = Modifier.testTag("dialog_settings_playback_speed"),
            containerColor = if (draftHighContrast) Color.Black else MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = "Change Playback Speed (Playback Rate)",
                    fontWeight = FontWeight.Black,
                    color = if (draftHighContrast) Color.White else MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Choose default audio playback rate multiplier:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    StudioPreferences.SUPPORTED_PLAYBACK_RATE_OPTIONS.forEach { rate ->
                        val isSelected = kotlin.math.abs(draftStudioSettings.audioPlaybackRate - rate) < 0.04f
                        val label = StudioPreferences.formatPlaybackRateLabel(rate)
                        OutlinedButton(
                            onClick = {
                                val normalized = StudioPreferences.normalizePlaybackRate(rate)
                                StudioPreferences.saveAudioPlaybackRate(sheetContext, normalized)
                                applyImmediateChange(currentMergedSettings().copy(audioPlaybackRate = normalized))
                                AccessibilityHelper.announceSelection(view, "Playback speed", label)
                                showPlaybackSpeedDialog = false
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_dialog_playback_speed_$label")
                                .semantics {
                                    role = Role.Button
                                    stateDescription = if (isSelected) "Selected" else "Not selected"
                                    contentDescription = "Playback speed $label. ${if (isSelected) "Selected" else "Tap to select"}"
                                },
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                            ),
                            border = BorderStroke(
                                if (isSelected) 2.dp else 1.dp,
                                if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                            )
                        ) {
                            Text(
                                text = if (isSelected) "✓ $label" else label,
                                fontWeight = if (isSelected) FontWeight.Black else FontWeight.SemiBold,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else if (draftHighContrast) Color.White else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { showPlaybackSpeedDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("btn_dialog_playback_speed_close")
                ) {
                    Text("Done", fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}
