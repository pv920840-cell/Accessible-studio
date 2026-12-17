package com.example.ui.components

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
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.unit.sp
import com.example.accessibility.AccessibilityHelper
import com.example.accessibility.accessibleChipSemantics
import com.example.video.AutoSplitMode
import kotlin.math.roundToLong

// Step selector now delegates cleanly to PrecisionStepSelector (1 s down to 1 ms Step Slider).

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
    onScrubPreview: ((Long) -> Unit)? = null,
    onOpenFeatureGuide: (() -> Unit)? = null,
    showTrimExtraControls: Boolean = true
) {
    val view = LocalView.current
    val safeDur = durationMs.coerceAtLeast(1000L)
    var pointMs by remember(safeDur) { mutableLongStateOf((safeDur / 2L).coerceIn(250L, safeDur)) }
    var stepMs by remember { mutableLongStateOf(1000L) }
    var showLocalGuide by remember { mutableStateOf(false) }
    val throttledScrub = rememberThrottledScrubCallback(onScrubPreview)
    val stepShort = formatTimelineStepShort(stepMs)
    val stepSpoken = formatTimelineStepSpoken(stepMs)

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

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.weight(1f)) {
                AccessibleEffectSlider(
                    title = "Point",
                    value = pointMs.toFloat(),
                    onValueChange = { raw ->
                        val nextPt = raw.roundToLong().coerceIn(0L, safeDur)
                        pointMs = nextPt
                        throttledScrub(nextPt)
                    },
                    valueRange = 0f..safeDur.toFloat(),
                    step = 0f,
                    displayValue = AccessibilityHelper.formatTimePrecise(pointMs),
                    spokenDescription = "Point at ${AccessibilityHelper.formatTimeSpoken(pointMs)}. Swipe to move it by the step.",
                    testTag = "slider_splitter_point",
                    stepMs = stepMs,
                    onStepAnnounce = { v ->
                        val landed = v.roundToLong()
                        AccessibilityHelper.announceAction(
                            view,
                            message = "Split point ${AccessibilityHelper.formatTimePrecise(landed)}"
                        )
                    },
                    showStepButtons = false,
                    onDoubleTapPlay = { onPlayFrom(pointMs) }
                )
            }
            Box(modifier = Modifier.weight(0.7f)) {
                PrecisionStepSelector(
                    stepMs = stepMs,
                    onSelectStepMs = { stepMs = it },
                    testTagPrefix = "splitter",
                    showStepButtons = showTrimExtraControls
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TrimMarkerButton(
                label = "Point to now",
                description = "Move Point to now playing. Long press sends it to the beginning. Currently ${AccessibilityHelper.formatTimePrecise(pointMs)}.",
                longPressAction = "Send Point to the beginning",
                enabled = true,
                testTag = "btn_splitter_move_point_now",
                isHighContrast = false,
                onClick = {
                    val nowMs = (currentPositionMsProvider?.invoke() ?: currentPositionMs).coerceIn(0L, safeDur)
                    pointMs = nowMs
                    throttledScrub(nowMs)
                    AccessibilityHelper.announceAction(
                        view,
                        message = "Moved Point slider to ${AccessibilityHelper.formatTimePrecise(nowMs)}"
                    )
                },
                onLongPress = {
                    if (pointMs <= 0L) {
                        AccessibilityHelper.announceAction(
                            view,
                            message = "Point is already at the beginning, ${AccessibilityHelper.formatTimePrecise(0L)}."
                        )
                    } else {
                        pointMs = 0L
                        throttledScrub(0L)
                        AccessibilityHelper.announceAction(
                            view,
                            message = "Point sent to the beginning, ${AccessibilityHelper.formatTimePrecise(0L)}."
                        )
                    }
                }
            )
        }

        PrecisionTimeReadoutButton(
            label = "Point time",
            timeMs = pointMs,
            minMs = 0L,
            maxMs = safeDur,
            durationPreviewLabel = { cand ->
                "Left part: ${AccessibilityHelper.formatTimePrecise(cand)} • Right part: ${AccessibilityHelper.formatTimePrecise((safeDur - cand).coerceAtLeast(0L))}"
            },
            onApplyTimeMs = { nextPt ->
                pointMs = nextPt
                throttledScrub(nextPt)
            },
            testTag = "text_splitter_point_time"
        )


        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    val nextPt = (pointMs - stepMs).coerceAtLeast(0L)
                    pointMs = nextPt
                    throttledScrub(nextPt)
                    AccessibilityHelper.announceAction(view, message = "Split point ${AccessibilityHelper.formatTimePrecise(nextPt)}")
                },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("btn_splitter_point_back")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Move split point back $stepSpoken"
                    }
            ) {
                Text("- $stepShort", fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = {
                    val nextPt = (pointMs + stepMs).coerceAtMost(safeDur)
                    pointMs = nextPt
                    throttledScrub(nextPt)
                    AccessibilityHelper.announceAction(view, message = "Split point ${AccessibilityHelper.formatTimePrecise(nextPt)}")
                },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("btn_splitter_point_forward")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Move split point forward $stepSpoken"
                    }
            ) {
                Text("+ $stepShort", fontWeight = FontWeight.Bold)
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    AccessibilityHelper.announceAction(view, message = "Playing from ${AccessibilityHelper.formatTimePrecise(pointMs)}")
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
                    AccessibilityHelper.announceAction(view, message = "Added split point at ${AccessibilityHelper.formatTimePrecise(pointMs)}")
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
                        Text("Point ${idx + 1}: ${AccessibilityHelper.formatTimePrecise(pt)}", style = MaterialTheme.typography.bodySmall)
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
    onScrubPreview: ((Long) -> Unit)? = null,
    onOpenFeatureGuide: (() -> Unit)? = null,
    isPlayingPreview: Boolean = false,
    onStopPreview: (() -> Unit)? = null,
    onPlayRangeSequence: ((List<Pair<Long, Long>>) -> Unit)? = null,
    showTrimExtraControls: Boolean = true
) {
    val view = LocalView.current
    val safeDur = durationMs.coerceAtLeast(1000L)
    val minGapMs = minOf(50L, safeDur / 4L).coerceAtLeast(1L)
    var stepMs by remember { mutableLongStateOf(1000L) }
    var showLocalGuide by remember { mutableStateOf(false) }
    val throttledScrub = rememberThrottledScrubCallback(onScrubPreview)
    val stepShort = formatTimelineStepShort(stepMs)
    val stepLabel = formatTimelineStepSpoken(stepMs)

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
                    modifier = Modifier.heightIn(min = 48.dp).accessibleChipSemantics("Mode ${mode.label}", selected)
                )
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    val nowMs = (currentPositionMsProvider?.invoke() ?: currentPositionMs).coerceIn(0L, safeDur)
                    val nextEnd = trimEndMs.coerceAtLeast(nowMs + minGapMs).coerceAtMost(safeDur)
                    onUpdateBounds(nowMs, nextEnd)
                    AccessibilityHelper.announceAction(view, message = "Auto splitter start set to ${AccessibilityHelper.formatTimePrecise(nowMs)}")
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
                    val nextStart = trimStartMs.coerceAtMost((nowMs - minGapMs).coerceAtLeast(0L))
                    onUpdateBounds(nextStart, nowMs)
                    AccessibilityHelper.announceAction(view, message = "Auto splitter finish set to ${AccessibilityHelper.formatTimePrecise(nowMs)}")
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

        PrecisionTimeReadoutButton(
            label = "Start",
            timeMs = trimStartMs,
            minMs = 0L,
            maxMs = (trimEndMs - minGapMs).coerceAtLeast(0L),
            durationPreviewLabel = { cand ->
                "Range duration: ${AccessibilityHelper.formatTimePrecise((trimEndMs - cand).coerceAtLeast(0L))}"
            },
            onApplyTimeMs = { nextStart ->
                onUpdateBounds(nextStart, trimEndMs)
                throttledScrub(nextStart)
            },
            testTag = "readout_auto_splitter_start_time"
        )
        PrecisionTimeReadoutButton(
            label = "Finish",
            timeMs = trimEndMs,
            minMs = (trimStartMs + minGapMs).coerceAtMost(safeDur),
            maxMs = safeDur,
            durationPreviewLabel = { cand ->
                "Range duration: ${AccessibilityHelper.formatTimePrecise((cand - trimStartMs).coerceAtLeast(0L))}"
            },
            onApplyTimeMs = { nextEnd ->
                onUpdateBounds(trimStartMs, nextEnd)
                throttledScrub(nextEnd)
            },
            testTag = "readout_auto_splitter_finish_time"
        )

        AccessibleEffectSlider(
            title = "Start Boundary",
            value = trimStartMs.toFloat(),
            onValueChange = { raw ->
                val nextStart = raw.roundToLong().coerceIn(0L, (trimEndMs - minGapMs).coerceAtLeast(0L))
                onUpdateBounds(nextStart, trimEndMs)
                throttledScrub(nextStart)
            },
            valueRange = 0f..safeDur.toFloat(),
            step = 0f,
            displayValue = AccessibilityHelper.formatTimePrecise(trimStartMs),
            spokenDescription = "Auto split start ${AccessibilityHelper.formatTimeSpoken(trimStartMs)}",
            testTag = "slider_auto_splitter_start",
            stepMs = stepMs,
            onStepAnnounce = { v ->
                AccessibilityHelper.announceAction(
                    view,
                    message = "Auto splitter start set to ${AccessibilityHelper.formatTimePrecise(v.roundToLong())}"
                )
            },
            showStepButtons = false,
            onDoubleTapPlay = { onPlaySelection(trimStartMs, trimEndMs) }
        )
        AccessibleEffectSlider(
            title = "Finish Boundary",
            value = trimEndMs.toFloat(),
            onValueChange = { raw ->
                val nextEnd = raw.roundToLong().coerceIn((trimStartMs + minGapMs).coerceAtMost(safeDur), safeDur)
                onUpdateBounds(trimStartMs, nextEnd)
                throttledScrub(nextEnd)
            },
            valueRange = 0f..safeDur.toFloat(),
            step = 0f,
            displayValue = AccessibilityHelper.formatTimePrecise(trimEndMs),
            spokenDescription = "Auto split finish ${AccessibilityHelper.formatTimeSpoken(trimEndMs)}",
            testTag = "slider_auto_splitter_finish",
            stepMs = stepMs,
            onStepAnnounce = { v ->
                AccessibilityHelper.announceAction(
                    view,
                    message = "Auto splitter finish set to ${AccessibilityHelper.formatTimePrecise(v.roundToLong())}"
                )
            },
            showStepButtons = false,
            onDoubleTapPlay = { onPlaySelection((trimEndMs - 2000L).coerceAtLeast(trimStartMs), trimEndMs) }
        )

        PrecisionStepSelector(
            stepMs = stepMs,
            onSelectStepMs = { stepMs = it },
            testTagPrefix = "auto_splitter",
            showStepButtons = showTrimExtraControls
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(
                onClick = {
                    val next = (trimStartMs - stepMs).coerceAtLeast(0L)
                    onUpdateBounds(next, trimEndMs)
                    throttledScrub(next)
                },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_auto_splitter_start_minus")
                    .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Move start backward $stepLabel" }
            ) { Text("S- $stepShort", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = {
                    val next = (trimStartMs + stepMs).coerceAtMost((trimEndMs - minGapMs).coerceAtLeast(0L))
                    onUpdateBounds(next, trimEndMs)
                    throttledScrub(next)
                },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_auto_splitter_start_plus")
                    .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Move start forward $stepLabel" }
            ) { Text("S+ $stepShort", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = {
                    val next = (trimEndMs - stepMs).coerceAtLeast((trimStartMs + minGapMs).coerceAtMost(safeDur))
                    onUpdateBounds(trimStartMs, next)
                    throttledScrub(next)
                },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_auto_splitter_end_minus")
                    .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Move finish backward $stepLabel" }
            ) { Text("F- $stepShort", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = {
                    val next = (trimEndMs + stepMs).coerceAtMost(safeDur)
                    onUpdateBounds(trimStartMs, next)
                    throttledScrub(next)
                },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_auto_splitter_end_plus")
                    .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Move finish forward $stepLabel" }
            ) { Text("F+ $stepShort", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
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

        val derivedRanges = remember(
            autoSplitMode,
            trimStartMs,
            trimEndMs,
            autoSplitIntervalMs,
            autoSplitFileCount,
            autoSplitTargetSizeMb,
            safeDur,
            estimatedTotalBytes
        ) {
            val endBound = trimEndMs.coerceAtLeast((trimStartMs + minGapMs).coerceAtMost(safeDur))
            when (autoSplitMode) {
                AutoSplitMode.BY_LENGTH -> com.example.video.VideoCutMath.autoSplitRangesByLength(trimStartMs, endBound, autoSplitIntervalMs)
                AutoSplitMode.BY_FILE_COUNT -> com.example.video.VideoCutMath.autoSplitRangesByCount(trimStartMs, endBound, autoSplitFileCount)
                AutoSplitMode.BY_FILE_SIZE -> com.example.video.VideoCutMath.autoSplitRangesByTargetSize(
                    trimStartMs = trimStartMs,
                    trimEndMs = endBound,
                    targetSizeMb = autoSplitTargetSizeMb,
                    totalDurationMs = safeDur,
                    estimatedTotalBytes = estimatedTotalBytes
                )
            }.ifEmpty { listOf(trimStartMs to endBound) }
        }
        val estMb = (estimatedTotalBytes / (1024f * 1024f)).coerceAtLeast(0.5f)
        Text(
            text = "Parts: ${derivedRanges.size} • Range: ${AccessibilityHelper.formatTimePrecise((trimEndMs - trimStartMs).coerceAtLeast(0L))} • Est. Total: ${"%.1f".format(estMb)} MB",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("txt_auto_splitter_summary")
        )

        Button(
            onClick = {
                if (isPlayingPreview && onStopPreview != null) {
                    AccessibilityHelper.announceAction(view, message = "Stopped auto split preview")
                    onStopPreview()
                } else {
                    AccessibilityHelper.announceAction(view, message = "Previewing ${derivedRanges.size} auto split parts")
                    val seqCb = onPlayRangeSequence
                    if (seqCb != null) {
                        seqCb(derivedRanges)
                    } else {
                        val first = derivedRanges.firstOrNull()
                        if (first != null) {
                            onPlaySelection(first.first, first.second)
                        } else {
                            onPlaySelection(trimStartMs, trimEndMs)
                        }
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("btn_auto_splitter_play")
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    contentDescription = if (isPlayingPreview) "Stop auto split preview" else "Play auto split range (${derivedRanges.size} parts)"
                }
        ) {
            Icon(
                if (isPlayingPreview) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                if (isPlayingPreview) "Stop Preview" else "Play Range (${derivedRanges.size} parts)",
                fontWeight = FontWeight.Bold
            )
        }
    }

    if (showLocalGuide) {
        SingleFeatureGuideDialog(
            topic = FeatureGuideTopic.VIDEO_AUTO_SPLITTER,
            onDismiss = { showLocalGuide = false }
        )
    }
}
