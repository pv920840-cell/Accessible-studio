package com.example.ui.components

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.accessibility.AccessibilityHelper
import com.example.accessibility.accessibleChipSemantics
import com.example.accessibility.accessibleToggleRow
import com.example.audio.CuePoint
import com.example.audio.StudioAudioProcessor
import com.example.ui.theme.LocalHighContrast
import java.util.Locale
import java.util.UUID

data class AudioProjectTab(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val baseFileName: String? = null,
    val pcm: ShortArray,
    val sampleRate: Int = StudioAudioProcessor.SAMPLE_RATE,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 0L,
    val currentPositionMs: Long = 0L,
    val cuePoints: List<CuePoint> = emptyList(),
    val isBlankProject: Boolean = false,
    val sourceUri: Uri? = null
)

@Composable
fun OpenProjectsTabBar(
    projects: List<AudioProjectTab>,
    activeIndex: Int,
    onSelectProject: (Int) -> Unit,
    onCloseProject: (Int) -> Unit,
    onNewBlankProject: () -> Unit,
    onOpenMixDialog: () -> Unit,
    showNewBlankTab: Boolean = true
) {
    val isHighContrast = LocalHighContrast.current
    val view = LocalView.current

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("open_projects_tab_bar"),
        colors = CardDefaults.cardColors(
            containerColor = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                projects.forEachIndexed { idx, tab ->
                    val isActive = idx == activeIndex
                    FilterChip(
                        selected = isActive,
                        onClick = {
                            onSelectProject(idx)
                            AccessibilityHelper.announceSelection(view, "Project tab", tab.title)
                        },
                        label = {
                            Text(
                                text = tab.title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontSize = 12.sp,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        trailingIcon = if (projects.size > 1) {
                            {
                                IconButton(
                                    onClick = { onCloseProject(idx) },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .semantics { role = Role.Button }
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Close ${tab.title}", modifier = Modifier.size(16.dp))
                                }
                            }
                        } else null,
                        modifier = Modifier.testTag("tab_project_$idx")
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (showNewBlankTab) {
                    OutlinedButton(
                        onClick = onNewBlankProject,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_tab_new_blank"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New Blank Tab", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                OutlinedButton(
                    onClick = onOpenMixDialog,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_tab_mix_tracks"),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.MergeType, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Mix Tracks", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioMixAudioDialog(
    currentTrackTitle: String,
    clipboardPcm: ShortArray?,
    otherProjects: List<AudioProjectTab>,
    pickedMixTitle: String?,
    pickedMixPcm: ShortArray?,
    sampleRate: Int,
    currentCursorMs: Long,
    isPreviewPlaying: Boolean,
    onPreviewMix: (overlayPcm: ShortArray, startMs: Long, mainVol: Float, overlayVol: Float, applyLimiter: Boolean) -> Unit,
    onStopPreview: () -> Unit,
    onPickFileToMix: () -> Unit,
    onConfirmMix: (overlayPcm: ShortArray, sourceName: String, startMs: Long, mainVol: Float, overlayVol: Float, applyLimiter: Boolean) -> Unit,
    onDismiss: () -> Unit,
    onLiveVolumeChange: ((mainVol: Float, overlayVol: Float, applyLimiter: Boolean) -> Unit)? = null
) {
    val view = LocalView.current
    val isHighContrast = LocalHighContrast.current

    var selectedSourceKey by remember(clipboardPcm, otherProjects.size, pickedMixPcm) {
        mutableStateOf(
            when {
                pickedMixPcm != null && pickedMixPcm.isNotEmpty() -> "picked"
                clipboardPcm != null && clipboardPcm.isNotEmpty() -> "clipboard"
                otherProjects.isNotEmpty() -> "tab_0"
                else -> "none"
            }
        )
    }

    var startAtCursor by remember { mutableStateOf(false) }
    var syncOffsetMs by remember { mutableLongStateOf(0L) }
    var selectedStepMs by remember { mutableLongStateOf(250L) }
    var mainVolume by remember { mutableFloatStateOf(1.0f) }
    var overlayVolume by remember { mutableFloatStateOf(0.85f) }
    var applyPeakLimiter by remember { mutableStateOf(true) }

    val resolvedOverlay: Pair<String, ShortArray>? = remember(selectedSourceKey, clipboardPcm, otherProjects, pickedMixPcm, pickedMixTitle) {
        when {
            selectedSourceKey == "picked" && pickedMixPcm != null && pickedMixPcm.isNotEmpty() ->
                (pickedMixTitle?.ifBlank { "Picked File" } ?: "Picked File") to pickedMixPcm
            selectedSourceKey == "clipboard" && clipboardPcm != null && clipboardPcm.isNotEmpty() ->
                "Clipboard Audio" to clipboardPcm
            selectedSourceKey.startsWith("tab_") -> {
                val idx = selectedSourceKey.removePrefix("tab_").toIntOrNull()
                val tab = idx?.let { otherProjects.getOrNull(it) }
                if (tab != null && tab.pcm.isNotEmpty()) tab.title to tab.pcm else null
            }
            clipboardPcm != null && clipboardPcm.isNotEmpty() -> "Clipboard Audio" to clipboardPcm
            pickedMixPcm != null && pickedMixPcm.isNotEmpty() -> (pickedMixTitle ?: "Picked File") to pickedMixPcm
            otherProjects.isNotEmpty() -> otherProjects.first().let { it.title to it.pcm }
            else -> null
        }
    }

    val baseStartMs = if (startAtCursor) currentCursorMs else 0L
    val effectiveStartMs = baseStartMs + syncOffsetMs
    val formattedOffsetText = remember(syncOffsetMs) {
        val sign = when {
            syncOffsetMs > 0L -> "+"
            syncOffsetMs < 0L -> "-"
            else -> ""
        }
        val absMs = kotlin.math.abs(syncOffsetMs)
        val secStr = String.format(Locale.US, "%.2f", absMs / 1000.0)
        "$sign$secStr s ($sign$absMs ms)"
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 680.dp)
                .testTag("dialog_mix_audio"),
            shape = RoundedCornerShape(20.dp),
            color = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, if (isHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Mix Audio Tracks", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black, modifier = Modifier.semantics { heading() })
                        Text("Base track: $currentTrackTitle (${sampleRate} Hz)", style = MaterialTheme.typography.bodySmall)
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close Mix Audio dialog")
                    }
                }

                // Source Selection
                Text("Source to Mix:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (clipboardPcm != null && clipboardPcm.isNotEmpty()) {
                        FilterChip(
                            selected = selectedSourceKey == "clipboard",
                            onClick = { selectedSourceKey = "clipboard" },
                            label = { Text("Clipboard", fontWeight = FontWeight.Bold) },
                            modifier = Modifier.testTag("chip_mix_source_clipboard")
                        )
                    }
                    otherProjects.forEachIndexed { idx, tab ->
                        FilterChip(
                            selected = selectedSourceKey == "tab_$idx",
                            onClick = { selectedSourceKey = "tab_$idx" },
                            label = { Text(tab.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            modifier = Modifier.testTag("chip_mix_source_tab_$idx")
                        )
                    }
                    if (pickedMixPcm != null && pickedMixPcm.isNotEmpty()) {
                        FilterChip(
                            selected = selectedSourceKey == "picked",
                            onClick = { selectedSourceKey = "picked" },
                            label = { Text(pickedMixTitle ?: "Picked Audio", fontWeight = FontWeight.Bold) },
                            modifier = Modifier.testTag("chip_mix_source_picked")
                        )
                    }
                }

                OutlinedButton(
                    onClick = onPickFileToMix,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_pick_file_to_mix"),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Pick Another Audio File", fontWeight = FontWeight.Bold)
                }

                // Timing & Sync Alignment
                Text("Start Base & Timing Offset:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !startAtCursor,
                        onClick = { startAtCursor = false },
                        label = { Text("Start (0:00)", fontWeight = FontWeight.Bold) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chip_mix_pos_start")
                    )
                    FilterChip(
                        selected = startAtCursor,
                        onClick = { startAtCursor = true },
                        label = { Text("Cursor (${AccessibilityHelper.formatTimeVisual(currentCursorMs)})", fontWeight = FontWeight.Bold) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chip_mix_pos_cursor")
                    )
                }

                Text(
                    text = "Sync Offset: $formattedOffsetText • Effective Start: $effectiveStartMs ms",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("text_mix_sync_offset_value")
                )

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(50L, 250L, 500L, 1000L).forEach { step ->
                        val isStepSelected = selectedStepMs == step
                        FilterChip(
                            selected = isStepSelected,
                            onClick = {
                                selectedStepMs = step
                                AccessibilityHelper.announceSelection(view, "Mix offset step", "${step}ms")
                            },
                            label = { Text(if (step >= 1000L) "1s" else "${step}ms", fontWeight = FontWeight.Bold) },
                            modifier = Modifier
                                .testTag("chip_mix_step_$step")
                                .accessibleChipSemantics("Step ${step}ms", isStepSelected)
                        )
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { syncOffsetMs -= selectedStepMs },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_mix_time_decrease")
                    ) {
                        Text("-${selectedStepMs}ms", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { syncOffsetMs = 0L },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_mix_time_reset")
                    ) {
                        Text("Reset", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { syncOffsetMs += selectedStepMs },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_mix_time_increase")
                    ) {
                        Text("+${selectedStepMs}ms", fontWeight = FontWeight.Bold)
                    }
                }

                AccessibleEffectSlider(
                    title = "Main Track Volume",
                    value = mainVolume,
                    onValueChange = { next ->
                        mainVolume = next
                        onLiveVolumeChange?.invoke(next, overlayVolume, applyPeakLimiter)
                    },
                    valueRange = 0.0f..1.5f,
                    step = 0.05f,
                    displayValue = "${(mainVolume * 100).toInt()}%",
                    spokenDescription = "Main track volume ${(mainVolume * 100).toInt()} percent",
                    testTag = "slider_mix_main_vol"
                )
                AccessibleEffectSlider(
                    title = "Overlay Volume",
                    value = overlayVolume,
                    onValueChange = { next ->
                        overlayVolume = next
                        onLiveVolumeChange?.invoke(mainVolume, next, applyPeakLimiter)
                    },
                    valueRange = 0.0f..1.5f,
                    step = 0.05f,
                    displayValue = "${(overlayVolume * 100).toInt()}%",
                    spokenDescription = "Overlay volume ${(overlayVolume * 100).toInt()} percent",
                    testTag = "slider_mix_overlay_vol"
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .accessibleToggleRow(
                            view = view,
                            label = "Anti-Clip Peak Limiter",
                            checked = applyPeakLimiter,
                            description = "Stops the mixed audio from clipping"
                        ) { next ->
                            applyPeakLimiter = next
                            onLiveVolumeChange?.invoke(mainVolume, overlayVolume, next)
                        }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Anti-Clip Peak Limiter", fontWeight = FontWeight.SemiBold)
                    Switch(
                        checked = applyPeakLimiter,
                        onCheckedChange = null,
                        modifier = Modifier.testTag("switch_mix_peak_limiter")
                    )
                }

                HorizontalDivider()

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            if (isPreviewPlaying) {
                                onStopPreview()
                            } else {
                                resolvedOverlay?.second?.let { ov ->
                                    onPreviewMix(ov, effectiveStartMs, mainVolume, overlayVolume, applyPeakLimiter)
                                }
                            }
                        },
                        enabled = resolvedOverlay != null || isPreviewPlaying,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_mix_preview_sync"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(
                            imageVector = if (isPreviewPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(if (isPreviewPlaying) "Stop Preview" else "Preview Sync", fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = {
                            resolvedOverlay?.let { (name, pcm) ->
                                onConfirmMix(pcm, name, effectiveStartMs, mainVolume, overlayVolume, applyPeakLimiter)
                            }
                        },
                        enabled = resolvedOverlay != null,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_confirm_mix_audio"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Mix Audio Now", fontWeight = FontWeight.Black)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MixSyncOffsetControl(
    offsetMs: Long,
    onOffsetChange: (Long) -> Unit,
    baseStartMs: Long = 0L,
    title: String = "Added Audio Sync Timing",
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    var selectedStepMs by remember { mutableLongStateOf(250L) }
    val effectiveStartMs = (baseStartMs + offsetMs).coerceAtLeast(0L)
    val offsetSign = if (offsetMs > 0L) "+" else ""

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        Text(
            text = "Offset: ${offsetSign}${offsetMs}ms • Start: ${AccessibilityHelper.formatTimeVisual(effectiveStartMs)}",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.testTag("text_vo_sync_offset")
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(50L, 250L, 500L, 1000L).forEach { step ->
                val isSelected = selectedStepMs == step
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        selectedStepMs = step
                        AccessibilityHelper.announceSelection(view, "Sync offset step", "${step}ms")
                    },
                    label = { Text(if (step >= 1000L) "1s" else "${step}ms", fontWeight = FontWeight.Bold) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("chip_vo_sync_step_$step")
                        .accessibleChipSemantics("Sync offset step ${step}ms", isSelected)
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    val next = offsetMs - selectedStepMs
                    onOffsetChange(next)
                    AccessibilityHelper.announceAction(view, "Decreased offset to $next milliseconds")
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_vo_sync_decrease")
            ) {
                Text("-${selectedStepMs}ms", fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = {
                    onOffsetChange(0L)
                    AccessibilityHelper.announceAction(view, "Reset sync offset to zero")
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("btn_vo_sync_reset")
            ) {
                Text("Reset", fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = {
                    val next = offsetMs + selectedStepMs
                    onOffsetChange(next)
                    AccessibilityHelper.announceAction(view, "Increased offset to $next milliseconds")
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_vo_sync_increase")
            ) {
                Text("+${selectedStepMs}ms", fontWeight = FontWeight.Bold)
            }
        }
    }
}

