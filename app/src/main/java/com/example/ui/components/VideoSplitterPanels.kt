package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.accessibility.AccessibilityHelper
import com.example.accessibility.accessibleChipSemantics
import com.example.video.AutoSplitMode
import kotlin.math.roundToLong

private data class TimelineStepOption(val label: String, val stepMs: Long)

private val STANDARD_TIMELINE_STEPS = listOf(
    TimelineStepOption("1 ms", 1L),
    TimelineStepOption("10 ms", 10L),
    TimelineStepOption("100 ms", 100L),
    TimelineStepOption("1 s", 1000L),
    TimelineStepOption("5 s", 5000L),
    TimelineStepOption("10 s", 10_000L),
    TimelineStepOption("1 min", 60_000L)
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StandardStepSliderSelector(
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    testTagPrefix: String
) {
    val view = LocalView.current
    val safeIdx = selectedIndex.coerceIn(0, STANDARD_TIMELINE_STEPS.lastIndex)
    val current = STANDARD_TIMELINE_STEPS[safeIdx]
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Step size: ${current.label}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            STANDARD_TIMELINE_STEPS.forEachIndexed { idx, opt ->
                val isSelected = idx == safeIdx
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        onSelectIndex(idx)
                        AccessibilityHelper.announceSelection(view, "Step size", opt.label)
                    },
                    label = { Text(opt.label, fontWeight = FontWeight.Bold) },
                    modifier = Modifier
                        .testTag("chip_${testTagPrefix}_step_${idx}")
                        .accessibleChipSemantics("Step size ${opt.label}", isSelected)
                )
            }
        }
    }
}

@Composable
fun VideoSplitterPanel(
    durationMs: Long,
    currentPositionMs: Long,
    trimStartMs: Long,
    trimEndMs: Long,
    splitPointsMs: List<Long>,
    onUpdateSplitPoints: (List<Long>) -> Unit,
    onPlayFrom: (Long) -> Unit,
    currentPositionMsProvider: (() -> Long)? = null,
    onOpenFeatureGuide: (() -> Unit)? = null
) {
    val view = LocalView.current
    val safeDur = durationMs.coerceAtLeast(1000L)
    var pointMs by remember(safeDur) { mutableLongStateOf((safeDur / 2L).coerceIn(250L, safeDur)) }
    var stepIndex by remember { mutableStateOf(3) }
    var showLocalGuide by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("panel_video_splitter"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        FeatureGuideButton(
            featureTitle = "Video Splitter",
            onClick = {
                if (onOpenFeatureGuide != null) onOpenFeatureGuide() else showLocalGuide = true
            },
            testTag = "btn_feature_guide_splitter"
        )

        val currentStep = STANDARD_TIMELINE_STEPS.getOrElse(stepIndex) { STANDARD_TIMELINE_STEPS[3] }
        StandardStepSliderSelector(
            selectedIndex = stepIndex,
            onSelectIndex = { stepIndex = it },
            testTagPrefix = "splitter"
        )

        OutlinedButton(
            onClick = {
                val nowMs = (currentPositionMsProvider?.invoke() ?: currentPositionMs).coerceIn(0L, safeDur)
                pointMs = nowMs
                AccessibilityHelper.announceAction(view, message = "Moved split point to ${AccessibilityHelper.formatTimeVisual(nowMs)}")
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("btn_splitter_move_point_now")
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    contentDescription = "Move Point slider to now playing"
                }
        ) {
            Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Move Point slider to now playing", fontWeight = FontWeight.Bold)
        }

        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Point time:", fontWeight = FontWeight.Bold)
                Text(
                    text = AccessibilityHelper.formatTimeVisual(pointMs),
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.testTag("text_splitter_point_time")
                )
            }
        }

        AccessibleEffectSlider(
            title = "Split Point Position",
            value = pointMs.toFloat(),
            onValueChange = { pointMs = it.roundToLong().coerceIn(0L, safeDur) },
            valueRange = 0f..safeDur.toFloat(),
            step = 0f,
            displayValue = AccessibilityHelper.formatTimeVisual(pointMs),
            spokenDescription = "Split point at ${AccessibilityHelper.formatTimeSpoken(pointMs)}",
            testTag = "slider_splitter_point",
            showStepButtons = false
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    pointMs = (pointMs - currentStep.stepMs).coerceAtLeast(0L)
                    AccessibilityHelper.announceAction(view, message = "Split point ${AccessibilityHelper.formatTimeSpoken(pointMs)}")
                },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("btn_splitter_point_back")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Move split point back ${currentStep.label}"
                    }
            ) {
                Text("- ${currentStep.label}", fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = {
                    pointMs = (pointMs + currentStep.stepMs).coerceAtMost(safeDur)
                    AccessibilityHelper.announceAction(view, message = "Split point ${AccessibilityHelper.formatTimeSpoken(pointMs)}")
                },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("btn_splitter_point_forward")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Move split point forward ${currentStep.label}"
                    }
            ) {
                Text("+ ${currentStep.label}", fontWeight = FontWeight.Bold)
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    AccessibilityHelper.announceAction(view, message = "Playing from ${AccessibilityHelper.formatTimeVisual(pointMs)}")
                    onPlayFrom(pointMs)
                },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("btn_splitter_play_from")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Play from split point"
                    }
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Play", fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = {
                    val next = (splitPointsMs + pointMs).distinct().sorted()
                    onUpdateSplitPoints(next)
                    AccessibilityHelper.announceAction(view, message = "Added split point at ${AccessibilityHelper.formatTimeVisual(pointMs)}")
                },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("btn_splitter_add_point")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Add split point"
                    }
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add split point", fontWeight = FontWeight.Bold)
            }
        }

        if (splitPointsMs.isNotEmpty()) {
            Text("Point list (${splitPointsMs.size}):", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            splitPointsMs.sorted().forEachIndexed { idx, pt ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.CallSplit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text("Point ${idx + 1}: ${AccessibilityHelper.formatTimeVisual(pt)}", style = MaterialTheme.typography.bodySmall)
                    }
                    IconButton(
                        onClick = { onUpdateSplitPoints(splitPointsMs.filterNot { it == pt }) },
                        modifier = Modifier
                            .size(48.dp)
                            .semantics {
                                role = Role.Button
                                contentDescription = "Remove split point ${idx + 1}"
                            }
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null)
                    }
                }
            }
        }
    }

    if (showLocalGuide) {
        SingleFeatureGuideDialog(
            topic = FeatureGuideTopic.VIDEO_SPLITTER,
            onDismiss = { showLocalGuide = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VideoAutoSplitterPanel(
    durationMs: Long,
    currentPositionMs: Long,
    trimStartMs: Long,
    trimEndMs: Long,
    autoSplitMode: AutoSplitMode,
    autoSplitIntervalMs: Long,
    autoSplitFileCount: Int,
    autoSplitTargetSizeMb: Float,
    estimatedTotalBytes: Long,
    onUpdateBounds: (Long, Long) -> Unit,
    onUpdateAutoSplitConfig: (AutoSplitMode, Long, Int, Float) -> Unit,
    onPlaySelection: (Long, Long) -> Unit,
    currentPositionMsProvider: (() -> Long)? = null,
    onOpenFeatureGuide: (() -> Unit)? = null
) {
    val view = LocalView.current
    val safeDur = durationMs.coerceAtLeast(1000L)
    var showLocalGuide by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("panel_video_auto_splitter"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        FeatureGuideButton(
            featureTitle = "Video Auto splitter",
            onClick = {
                if (onOpenFeatureGuide != null) onOpenFeatureGuide() else showLocalGuide = true
            },
            testTag = "btn_feature_guide_auto_splitter"
        )

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AutoSplitMode.entries.forEach { mode ->
                val selected = autoSplitMode == mode
                FilterChip(
                    selected = selected,
                    onClick = {
                        onUpdateAutoSplitConfig(mode, autoSplitIntervalMs, autoSplitFileCount, autoSplitTargetSizeMb)
                        AccessibilityHelper.announceSelection(view, "Auto split mode", mode.label)
                    },
                    label = { Text(mode.label, fontWeight = FontWeight.SemiBold) },
                    modifier = Modifier.accessibleChipSemantics("Mode ${mode.label}", selected)
                )
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    val nowMs = (currentPositionMsProvider?.invoke() ?: currentPositionMs).coerceIn(0L, safeDur)
                    val nextEnd = trimEndMs.coerceAtLeast(nowMs + 250L).coerceAtMost(safeDur)
                    onUpdateBounds(nowMs, nextEnd)
                    AccessibilityHelper.announceAction(view, message = "Auto splitter start set to ${AccessibilityHelper.formatTimeVisual(nowMs)}")
                },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("btn_auto_splitter_move_start_now")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Move Start slider to now playing"
                    }
            ) {
                Text("Start to Now", fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = {
                    val nowMs = (currentPositionMsProvider?.invoke() ?: currentPositionMs).coerceIn(0L, safeDur)
                    val nextStart = trimStartMs.coerceAtMost((nowMs - 250L).coerceAtLeast(0L))
                    onUpdateBounds(nextStart, nowMs)
                    AccessibilityHelper.announceAction(view, message = "Auto splitter finish set to ${AccessibilityHelper.formatTimeVisual(nowMs)}")
                },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("btn_auto_splitter_move_finish_now")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Move Finish slider to now playing"
                    }
            ) {
                Text("Finish to Now", fontWeight = FontWeight.Bold)
            }
        }

        Surface(color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Start: ${AccessibilityHelper.formatTimeVisual(trimStartMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("readout_auto_splitter_start_time")
                )
                Text(
                    text = "Finish: ${AccessibilityHelper.formatTimeVisual(trimEndMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("readout_auto_splitter_finish_time")
                )
            }
        }

        when (autoSplitMode) {
            AutoSplitMode.BY_LENGTH -> {
                val intervalSec = (autoSplitIntervalMs / 1000L).coerceIn(5L, 600L)
                AccessibleEffectSlider(
                    title = "Split Every (seconds)",
                    value = intervalSec.toFloat(),
                    onValueChange = {
                        onUpdateAutoSplitConfig(autoSplitMode, it.roundToLong().coerceIn(5L, 600L) * 1000L, autoSplitFileCount, autoSplitTargetSizeMb)
                    },
                    valueRange = 5f..300f,
                    step = 5f,
                    displayValue = "${intervalSec}s",
                    spokenDescription = "Split every $intervalSec seconds",
                    testTag = "slider_auto_split_interval"
                )
            }
            AutoSplitMode.BY_FILE_COUNT -> {
                AccessibleEffectSlider(
                    title = "Number of Parts",
                    value = autoSplitFileCount.toFloat(),
                    onValueChange = {
                        onUpdateAutoSplitConfig(autoSplitMode, autoSplitIntervalMs, it.toInt().coerceIn(2, 20), autoSplitTargetSizeMb)
                    },
                    valueRange = 2f..20f,
                    step = 1f,
                    displayValue = "$autoSplitFileCount files",
                    spokenDescription = "$autoSplitFileCount equal files",
                    testTag = "slider_auto_split_count"
                )
            }
            AutoSplitMode.BY_FILE_SIZE -> {
                AccessibleEffectSlider(
                    title = "Max File Size (MB)",
                    value = autoSplitTargetSizeMb,
                    onValueChange = {
                        onUpdateAutoSplitConfig(autoSplitMode, autoSplitIntervalMs, autoSplitFileCount, it.coerceIn(1f, 500f))
                    },
                    valueRange = 2f..250f,
                    step = 2f,
                    displayValue = "${autoSplitTargetSizeMb.toInt()} MB",
                    spokenDescription = "${autoSplitTargetSizeMb.toInt()} megabytes per part",
                    testTag = "slider_auto_split_size"
                )
            }
        }

        val estMb = (estimatedTotalBytes / (1024f * 1024f)).coerceAtLeast(0.5f)
        Text(
            text = "Range: ${AccessibilityHelper.formatTimeVisual((trimEndMs - trimStartMs).coerceAtLeast(0L))} • Est. Total: ${"%.1f".format(estMb)} MB",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Button(
            onClick = {
                AccessibilityHelper.announceAction(view, message = "Previewing auto split bounds")
                onPlaySelection(trimStartMs, trimEndMs)
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("btn_auto_splitter_play")
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    contentDescription = "Play auto split range"
                }
        ) {
            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Play Range", fontWeight = FontWeight.Bold)
        }
    }

    if (showLocalGuide) {
        SingleFeatureGuideDialog(
            topic = FeatureGuideTopic.VIDEO_AUTO_SPLITTER,
            onDismiss = { showLocalGuide = false }
        )
    }
}
