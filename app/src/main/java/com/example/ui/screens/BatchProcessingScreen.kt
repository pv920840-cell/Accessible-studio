package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.accessibility.AccessibilityHelper
import com.example.accessibility.VibrationType
import com.example.accessibility.accessibleChipSemantics
import com.example.accessibility.accessibleToggleRow
import com.example.audio.BatchAudioProcessor
import com.example.audio.BatchChainConfig
import com.example.audio.BatchItem
import com.example.audio.BatchItemStatus
import com.example.data.MediaRepository
import com.example.ui.components.FeatureGuideButton
import com.example.ui.components.FeatureGuideTopic
import com.example.ui.components.SingleFeatureGuideDialog
import com.example.ui.theme.LocalHighContrast
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BatchProcessingDialog(
    mediaRepository: MediaRepository,
    hapticsEnabled: Boolean,
    onDismiss: () -> Unit,
    onNavigateToExports: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val isHighContrast = LocalHighContrast.current
    val scope = rememberCoroutineScope()
    val batchProcessor = remember { BatchAudioProcessor(context) }

    BackHandler { onDismiss() }

    val queue = remember { mutableStateListOf<BatchItem>() }
    var config by remember { mutableStateOf(BatchChainConfig()) }
    var isProcessing by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("Add multiple audio files and configure batch chain") }
    var progress by remember { mutableFloatStateOf(0f) }
    var showGuide by remember { mutableStateOf(false) }

    val multiAudioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            uris.forEach { uri ->
                queue.add(batchProcessor.createItemFromUri(uri))
            }
            AccessibilityHelper.announceAction(view, message = "Added ${uris.size} audio files to batch queue")
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth(0.95f)
            .heightIn(max = 680.dp)
            .testTag("dialog_batch_processing"),
        shape = RoundedCornerShape(20.dp),
        color = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.background,
        border = if (isHighContrast) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        tonalElevation = 8.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.PlaylistAdd, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = "Batch Processing Studio",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.semantics { heading() }
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    enabled = !isProcessing,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("btn_close_batch_dialog")
                        .semantics {
                            role = Role.Button
                            contentDescription = "Close Batch Processing"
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
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FeatureGuideButton(
                    featureTitle = "Batch Processing Studio",
                    onClick = { showGuide = true },
                    testTag = "btn_feature_guide_batch"
                )

                Button(
                    onClick = {
                        AccessibilityHelper.announceAction(view, message = "Selecting audio files for batch processing")
                        multiAudioPicker.launch(arrayOf("audio/*"))
                    },
                    enabled = !isProcessing,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_batch_add_files")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Select audio files for batch processing"
                        }
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Select Audio Files (${queue.size} queued)", fontWeight = FontWeight.Bold)
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Batch Chain Settings", fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleSmall)

                        Row(
                            modifier = Modifier.fillMaxWidth().accessibleToggleRow(view, "Normalize Volume", config.normalize) {
                                config = config.copy(normalize = it)
                            },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Normalize Peak Volume")
                            Switch(checked = config.normalize, onCheckedChange = { config = config.copy(normalize = it) })
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth().accessibleToggleRow(view, "De-Click & Cleanup", config.deClick) {
                                config = config.copy(deClick = it)
                            },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("De-Click & DC Repair")
                            Switch(checked = config.deClick, onCheckedChange = { config = config.copy(deClick = it) })
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth().accessibleToggleRow(view, "Adaptive Noise Reduction", config.noiseReduction) {
                                config = config.copy(noiseReduction = it)
                            },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Spectral Noise Reduction")
                            Switch(checked = config.noiseReduction, onCheckedChange = { config = config.copy(noiseReduction = it) })
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth().accessibleToggleRow(view, "Trim Leading & Trailing Silence", config.trimSilence) {
                                config = config.copy(trimSilence = it)
                            },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Strip Start/End Silence")
                            Switch(checked = config.trimSilence, onCheckedChange = { config = config.copy(trimSilence = it) })
                        }

                        Text("Output Format:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("WAV", "MP3", "FLAC", "M4A").forEach { fmt ->
                                val selected = config.outputFormat == fmt
                                FilterChip(
                                    selected = selected,
                                    onClick = { config = config.copy(outputFormat = fmt) },
                                    label = { Text(fmt, fontWeight = FontWeight.Bold) },
                                    modifier = Modifier.accessibleChipSemantics("Output $fmt", selected)
                                )
                            }
                        }

                        OutlinedTextField(
                            value = config.filePrefix,
                            onValueChange = { config = config.copy(filePrefix = it) },
                            label = { Text("Output File Prefix") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                if (queue.isNotEmpty()) {
                    Text("Queue (${queue.size} files):", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                    queue.forEachIndexed { idx, item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val msg = when (item.status) {
                                    BatchItemStatus.PENDING -> "Pending"
                                    BatchItemStatus.PROCESSING -> "Processing..."
                                    BatchItemStatus.COMPLETED -> "Done: ${item.resultFile?.name ?: "Saved"}"
                                    BatchItemStatus.ERROR -> "Error: ${item.errorMessage ?: "Failed"}"
                                }
                                Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (item.status == BatchItemStatus.COMPLETED) {
                                Icon(Icons.Default.CheckCircle, contentDescription = "Completed", tint = MaterialTheme.colorScheme.primary)
                            } else if (!isProcessing) {
                                IconButton(
                                    onClick = { queue.removeAt(idx) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "Remove ${item.name}")
                                }
                            }
                        }
                    }
                }

                if (isProcessing || progress > 0f) {
                    val batchProgressLabel = statusText.ifEmpty { "Working" }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics {
                                liveRegion = LiveRegionMode.Polite
                                contentDescription = batchProgressLabel
                            }
                    ) {
                        LinearProgressIndicator(progress = { progress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                    }
                }
                Text(statusText, style = MaterialTheme.typography.bodySmall)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onNavigateToExports,
                    enabled = !isProcessing,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_batch_view_exports")
                ) {
                    Text("View Exports", fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = {
                        if (queue.isEmpty() || isProcessing) return@Button
                        isProcessing = true
                        progress = 0.05f
                        scope.launch {
                            val snapshot = queue.toList()
                            val results = batchProcessor.processBatch(snapshot, config) { idx, total, p, msg ->
                                statusText = "($idx/$total) $msg"
                                progress = ((idx - 1 + p) / total.coerceAtLeast(1)).coerceIn(0f, 1f)
                            }
                            queue.clear()
                            queue.addAll(results)
                            mediaRepository.refreshExports()
                            isProcessing = false
                            progress = 1f
                            val okCount = results.count { it.status == BatchItemStatus.COMPLETED }
                            statusText = "Finished: $okCount/${results.size} files saved offline"
                            if (hapticsEnabled) AccessibilityHelper.vibrate(context, VibrationType.SUCCESS)
                            AccessibilityHelper.announceAction(view, message = statusText)
                        }
                    },
                    enabled = queue.isNotEmpty() && !isProcessing,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_batch_run")
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Run Batch", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showGuide) {
        SingleFeatureGuideDialog(topic = FeatureGuideTopic.AUDIO_BATCH_PROCESSING, onDismiss = { showGuide = false })
    }
}
