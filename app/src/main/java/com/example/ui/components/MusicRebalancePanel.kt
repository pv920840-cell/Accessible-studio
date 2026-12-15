package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.accessibility.AccessibilityHelper
import com.example.audio.AiStemModelState
import com.example.audio.RoformerModelManager
import com.example.audio.StemSeparationMode
import com.example.ui.theme.LocalHighContrast
import kotlin.math.roundToInt

/**
 * iZotope RX-inspired Music Rebalance & Stem Separation UI panel.
 * Supports independent Vocals / Bass / Percussion / Instruments rebalance gains,
 * 2-6 Stem Selection dropdown, optional downloadable Mel-Band RoFormer AI model
 * for offline neural Lead/Backing Vocals & Instrumental separation, auditioning,
 * applying rebalance to project audio, and exporting separated stem files.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicRebalancePanel(
    hasAudioLoaded: Boolean,
    isProcessing: Boolean,
    progress: Float = 0f,
    selectedStemMode: StemSeparationMode = StemSeparationMode.FOUR_STEMS,
    onSelectStemMode: (StemSeparationMode) -> Unit = {},
    separatedStemNames: List<String> = emptyList(),
    onPreviewRebalance: (vocalsGain: Float, bassGain: Float, percussionGain: Float, otherGain: Float) -> Unit,
    onApplyRebalance: (vocalsGain: Float, bassGain: Float, percussionGain: Float, otherGain: Float) -> Unit,
    onSeparateStems: (StemSeparationMode) -> Unit,
    onAuditionStem: (stemName: String) -> Unit = {},
    onExportStems: (StemSeparationMode) -> Unit = {},
    onOpenGuide: () -> Unit = {},
    aiModelState: AiStemModelState = AiStemModelState.NotDownloaded(),
    useAiStemModel: Boolean = false,
    onToggleUseAiStemModel: (Boolean) -> Unit = {},
    onDownloadAiModel: () -> Unit = {},
    onCancelAiModelDownload: () -> Unit = {},
    onDeleteAiModel: () -> Unit = {},
    onImportLocalAiModel: (() -> Unit)? = null,
    aiStatusNotice: String? = null,
    modifier: Modifier = Modifier
) {
    val isHighContrast = LocalHighContrast.current
    val view = LocalView.current
    var vocalsGain by remember { mutableFloatStateOf(1.0f) }
    var bassGain by remember { mutableFloatStateOf(1.0f) }
    var percussionGain by remember { mutableFloatStateOf(1.0f) }
    var otherGain by remember { mutableFloatStateOf(1.0f) }
    var dropdownExpanded by remember { mutableStateOf(false) }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("card_music_rebalance"),
        colors = CardDefaults.cardColors(
            containerColor = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            if (isHighContrast) 2.dp else 1.dp,
            if (isHighContrast) Color.White else MaterialTheme.colorScheme.outlineVariant
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.GraphicEq,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = "Music Rebalance & Stem Separation",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Adjust vocals, bass, percussion & instruments or split into 2–6 stems",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                FeatureGuideButton(
                    featureTitle = "Music Rebalance & Stems",
                    onClick = onOpenGuide,
                    testTag = "btn_music_rebalance_guide"
                )
            }

            if (isProcessing) {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                )
                val pct = (progress * 100f).roundToInt().coerceIn(0, 100)
                Text(
                    text = if (!aiStatusNotice.isNullOrBlank()) "$aiStatusNotice ($pct%)" else "Processing audio ($pct%)...",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.testTag("txt_music_rebalance_progress")
                )
            }

            // Small MDX-Net models: their own card, their own model, their own switch. Turning one
            // on puts the stem mode on 2 stems, because that is what the small models produce.
            MdxStemModelCard(
                onEngineEnabled = { onSelectStemMode(StemSeparationMode.TWO_STEMS) }
            )

            // Optional Hugging Face AI Stem Model Downloader Card
            AiStemModelDownloadCard(
                aiModelState = aiModelState,
                useAiStemModel = useAiStemModel,
                isProcessing = isProcessing,
                isHighContrast = isHighContrast,
                aiStatusNotice = if (!isProcessing) aiStatusNotice else null,
                onToggleUseAiStemModel = onToggleUseAiStemModel,
                onDownloadAiModel = onDownloadAiModel,
                onCancelAiModelDownload = onCancelAiModelDownload,
                onDeleteAiModel = onDeleteAiModel,
                onImportLocalAiModel = onImportLocalAiModel
            )

            // Rebalance Sliders (0% .. 200%)
            AccessibleEffectSlider(
                title = "Vocals",
                value = vocalsGain,
                onValueChange = { vocalsGain = it },
                valueRange = 0f..2.0f,
                step = 0.05f,
                displayValue = "${(vocalsGain * 100).roundToInt()}%",
                spokenDescription = "${(vocalsGain * 100).roundToInt()} percent",
                testTag = "slider_rebalance_vocals"
            )
            AccessibleEffectSlider(
                title = "Bass",
                value = bassGain,
                onValueChange = { bassGain = it },
                valueRange = 0f..2.0f,
                step = 0.05f,
                displayValue = "${(bassGain * 100).roundToInt()}%",
                spokenDescription = "${(bassGain * 100).roundToInt()} percent",
                testTag = "slider_rebalance_bass"
            )
            AccessibleEffectSlider(
                title = "Percussion / Drums",
                value = percussionGain,
                onValueChange = { percussionGain = it },
                valueRange = 0f..2.0f,
                step = 0.05f,
                displayValue = "${(percussionGain * 100).roundToInt()}%",
                spokenDescription = "${(percussionGain * 100).roundToInt()} percent",
                testTag = "slider_rebalance_percussion"
            )
            AccessibleEffectSlider(
                title = "Instruments / Other",
                value = otherGain,
                onValueChange = { otherGain = it },
                valueRange = 0f..2.0f,
                step = 0.05f,
                displayValue = "${(otherGain * 100).roundToInt()}%",
                spokenDescription = "${(otherGain * 100).roundToInt()} percent",
                testTag = "slider_rebalance_other"
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        AccessibilityHelper.announceAction(view, message = "Previewing music rebalance mix")
                        onPreviewRebalance(vocalsGain, bassGain, percussionGain, otherGain)
                    },
                    enabled = hasAudioLoaded && !isProcessing,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_preview_music_rebalance")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Preview Mix"
                        }
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Preview Mix")
                }
                Button(
                    onClick = {
                        AccessibilityHelper.announceAction(view, message = "Applying music rebalance")
                        onApplyRebalance(vocalsGain, bassGain, percussionGain, otherGain)
                    },
                    enabled = hasAudioLoaded && !isProcessing,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_apply_music_rebalance")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Apply Rebalance"
                        }
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Apply Rebalance")
                }
            }

            // Stem Selection Dropdown
            Text(
                text = "Stem Separation Mode",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )

            ExposedDropdownMenuBox(
                expanded = dropdownExpanded,
                onExpandedChange = { dropdownExpanded = !dropdownExpanded },
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = selectedStemMode.dropdownLabel,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Select Stems to Separate") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdownExpanded) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        .testTag("dropdown_stem_selection")
                        .semantics {
                            contentDescription = "Stem separation dropdown. Selected: ${selectedStemMode.dropdownLabel}"
                        }
                )
                ExposedDropdownMenu(
                    expanded = dropdownExpanded,
                    onDismissRequest = { dropdownExpanded = false }
                ) {
                    StemSeparationMode.entries.forEach { mode ->
                        DropdownMenuItem(
                            text = { Text(mode.dropdownLabel) },
                            onClick = {
                                onSelectStemMode(mode)
                                dropdownExpanded = false
                                AccessibilityHelper.announceSelection(view, "Stem separation mode", mode.dropdownLabel)
                            },
                            modifier = Modifier.testTag("dropdown_stem_option_${mode.stemCount}")
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        val engineLabel = if (useAiStemModel && aiModelState is AiStemModelState.Ready) "with AI Model" else ""
                        AccessibilityHelper.announceAction(
                            view,
                            message = "Separating ${selectedStemMode.stemCount} stems $engineLabel".trim()
                        )
                        onSeparateStems(selectedStemMode)
                    },
                    enabled = hasAudioLoaded && !isProcessing,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_separate_stems")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Separate ${selectedStemMode.stemCount} Stems"
                        }
                ) {
                    Icon(Icons.Default.CallSplit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Separate ${selectedStemMode.stemCount} Stems")
                }

                if (separatedStemNames.isNotEmpty()) {
                    OutlinedButton(
                        onClick = {
                            AccessibilityHelper.announceAction(view, message = "Saving separated stem files")
                            onExportStems(selectedStemMode)
                        },
                        enabled = !isProcessing,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_export_separated_stems")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Save Stem Files"
                            }
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Save Stem Files")
                    }
                }
            }

            if (separatedStemNames.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Separated Stems (${separatedStemNames.size})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    separatedStemNames.forEachIndexed { idx, stemName ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("card_separated_stem_$idx"),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stemName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                OutlinedButton(
                                    onClick = {
                                        AccessibilityHelper.announceAction(view, message = "Playing stem $stemName")
                                        onAuditionStem(stemName)
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_audition_stem_$idx")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Play $stemName stem"
                                        }
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Play Stem")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AiStemModelDownloadCard(
    aiModelState: AiStemModelState,
    useAiStemModel: Boolean,
    isProcessing: Boolean,
    isHighContrast: Boolean,
    aiStatusNotice: String?,
    onToggleUseAiStemModel: (Boolean) -> Unit,
    onDownloadAiModel: () -> Unit,
    onCancelAiModelDownload: () -> Unit,
    onDeleteAiModel: () -> Unit,
    onImportLocalAiModel: (() -> Unit)?
) {
    val view = LocalView.current

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("card_ai_stem_model"),
        colors = CardDefaults.cardColors(
            containerColor = if (isHighContrast) {
                Color(0xFF101010)
            } else {
                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
            }
        ),
        border = BorderStroke(
            1.dp,
            if (isHighContrast) Color.White else MaterialTheme.colorScheme.outlineVariant
        ),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "AI Stem Model (Mel-Band RoFormer)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        text = "High-accuracy Lead Vocals, Backing Vocals & Instrumental separation offline after one-time download.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!aiStatusNotice.isNullOrBlank()) {
                Text(
                    text = aiStatusNotice,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.testTag("txt_ai_model_notice")
                )
            }

            when (aiModelState) {
                is AiStemModelState.NotDownloaded -> {
                    val estLabel = RoformerModelManager.formatBytes(aiModelState.estimatedSizeBytes)
                    Text(
                        text = "Status: Not downloaded (~$estLabel). Currently using built-in fast DSP separator.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("txt_ai_model_status")
                    )
                    FilledTonalButton(
                        onClick = {
                            AccessibilityHelper.announceAction(view, message = "Starting AI stem model download")
                            onDownloadAiModel()
                        },
                        enabled = !isProcessing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_download_ai_model")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Download AI Stem Model, about $estLabel"
                            }
                    ) {
                        Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Download AI Model (~$estLabel)")
                    }
                    if (onImportLocalAiModel != null) {
                        OutlinedButton(
                            onClick = {
                                AccessibilityHelper.announceAction(view, message = "Choose local .onnx and .onnx.data model files")
                                onImportLocalAiModel()
                            },
                            enabled = !isProcessing,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_import_local_ai_model")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Import local ONNX model files from phone storage"
                                }
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Import Local Model (.onnx + .data)")
                        }
                    }
                }

                is AiStemModelState.Checking -> {
                    Text(
                        text = "Status: Checking Hugging Face model repository...",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("txt_ai_model_status")
                    )
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                    )
                    OutlinedButton(
                        onClick = {
                            AccessibilityHelper.announceAction(view, message = "Cancelling AI model download")
                            onCancelAiModelDownload()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_cancel_ai_model_download")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Cancel Download"
                            }
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Cancel Download")
                    }
                }

                is AiStemModelState.Downloading -> {
                    val pct = (aiModelState.progress * 100f).roundToInt().coerceIn(0, 100)
                    val dlStr = RoformerModelManager.formatBytes(aiModelState.downloadedBytes)
                    val totStr = if (aiModelState.totalBytes > 0L) {
                        RoformerModelManager.formatBytes(aiModelState.totalBytes)
                    } else {
                        "..."
                    }
                    Text(
                        text = "Downloading ${aiModelState.currentFileName} (${aiModelState.currentFileIndex}/${aiModelState.totalFiles}) — $dlStr / $totStr ($pct%)",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.testTag("txt_ai_model_status")
                    )
                    LinearProgressIndicator(
                        progress = { aiModelState.progress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .testTag("progress_ai_model_download")
                    )
                    OutlinedButton(
                        onClick = {
                            AccessibilityHelper.announceAction(view, message = "Cancelled AI model download")
                            onCancelAiModelDownload()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_cancel_ai_model_download")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Cancel AI Model Download"
                            }
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Cancel Download")
                    }
                }

                is AiStemModelState.Ready -> {
                    val sizeLabel = RoformerModelManager.formatBytes(aiModelState.totalSizeBytes)
                    Text(
                        text = "Status: Downloaded & Ready offline ($sizeLabel, ${RoformerModelManager.PINNED_MODEL_LABEL})",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("txt_ai_model_status")
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .toggleable(
                                value = useAiStemModel,
                                enabled = !isProcessing,
                                role = Role.Switch,
                                onValueChange = { enabled ->
                                    AccessibilityHelper.announceSelection(
                                        view,
                                        "Use AI Stem Model",
                                        if (enabled) "Enabled" else "Disabled"
                                    )
                                    onToggleUseAiStemModel(enabled)
                                }
                            )
                            .padding(vertical = 4.dp)
                            .testTag("row_toggle_ai_stem_model")
                            .semantics(mergeDescendants = true) {
                                role = Role.Switch
                                stateDescription = if (useAiStemModel) "On" else "Off"
                                contentDescription = "Use Downloaded AI Model for Stem Separation and Rebalance"
                            },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Use Downloaded AI Model",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = useAiStemModel,
                            onCheckedChange = null,
                            enabled = !isProcessing,
                            modifier = Modifier.testTag("switch_use_ai_stem_model")
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            AccessibilityHelper.announceAction(view, message = "Deleted AI stem model from device")
                            onDeleteAiModel()
                        },
                        enabled = !isProcessing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_delete_ai_model")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Delete downloaded AI model to free $sizeLabel"
                            }
                    ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Delete Model ($sizeLabel)")
                    }
                }

                is AiStemModelState.Error -> {
                    Text(
                        text = "Error: ${aiModelState.message}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("txt_ai_model_status")
                    )
                    FilledTonalButton(
                        onClick = {
                            AccessibilityHelper.announceAction(view, message = "Retrying AI stem model download")
                            onDownloadAiModel()
                        },
                        enabled = !isProcessing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_download_ai_model")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Retry AI Stem Model Download"
                            }
                    ) {
                        Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Retry Download")
                    }
                    if (onImportLocalAiModel != null) {
                        OutlinedButton(
                            onClick = {
                                AccessibilityHelper.announceAction(view, message = "Choose local .onnx and .onnx.data model files")
                                onImportLocalAiModel()
                            },
                            enabled = !isProcessing,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_import_local_ai_model")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Import local ONNX model files from phone storage"
                                }
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Import Local Model (.onnx + .data)")
                        }
                    }
                }
            }
        }
    }
}

