package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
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
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.accessibility.AccessibilityHelper
import com.example.accessibility.accessibleToggleRow
import com.example.video.VideoCutSegment
import kotlin.math.roundToLong

@Composable
fun VideoTrimmerPrecisionPanel(
    durationMs: Long,
    currentPositionMs: Long,
    trimStartMs: Long,
    trimEndMs: Long,
    streamCopyTrim: Boolean,
    onUpdateTrim: (Long, Long, Boolean) -> Unit,
    onPlaySelection: (Long, Long) -> Unit,
    currentPositionMsProvider: (() -> Long)? = null,
    onScrubPreview: ((Long) -> Unit)? = null,
    onOpenFeatureGuide: (() -> Unit)? = null,
    showTrimExtraControls: Boolean = true
) {
    val view = LocalView.current
    val safeDur = durationMs.coerceAtLeast(1000L)
    val minGapMs = minOf(50L, safeDur / 4L).coerceAtLeast(1L)
    var stepMs by remember { mutableLongStateOf(1000L) }
    var guideTopic by remember { mutableStateOf<FeatureGuideTopic?>(null) }
    val throttledScrub = rememberThrottledScrubCallback(onScrubPreview)
    val clipDurationMs = (trimEndMs - trimStartMs).coerceAtLeast(0L)
    val stepLabel = formatTimelineStepSpoken(stepMs)
    val stepShort = formatTimelineStepShort(stepMs)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("panel_video_trimmer_precision"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Start & Finish Markers", fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleSmall)
            IconButton(
                onClick = {
                    AccessibilityHelper.announceAction(view, "Opening Video Trimmer Guide")
                    if (onOpenFeatureGuide != null) onOpenFeatureGuide() else guideTopic = FeatureGuideTopic.VIDEO_TRIMMER
                },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("btn_feature_guide_trimmer")
                    .semantics {
                        role = Role.Button
                        contentDescription = "Video Trimmer Feature Guide"
                    }
            ) {
                Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = null)
            }
        }

        // Readouts with double-tap MM:SS:mmm direct entry
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PrecisionTimeReadoutButton(
                label = "Start time",
                timeMs = trimStartMs,
                minMs = 0L,
                maxMs = (trimEndMs - minGapMs).coerceAtLeast(0L),
                durationPreviewLabel = { cand ->
                    "Clip duration: ${AccessibilityHelper.formatTimePrecise((trimEndMs - cand).coerceAtLeast(0L))}"
                },
                onApplyTimeMs = { nextStart ->
                    onUpdateTrim(nextStart, trimEndMs, streamCopyTrim)
                    throttledScrub(nextStart)
                },
                testTag = "readout_trimmer_start_time"
            )
            PrecisionTimeReadoutButton(
                label = "Finish time",
                timeMs = trimEndMs,
                minMs = (trimStartMs + minGapMs).coerceAtMost(safeDur),
                maxMs = safeDur,
                durationPreviewLabel = { cand ->
                    "Clip duration: ${AccessibilityHelper.formatTimePrecise((cand - trimStartMs).coerceAtLeast(0L))}"
                },
                onApplyTimeMs = { nextEnd ->
                    onUpdateTrim(trimStartMs, nextEnd, streamCopyTrim)
                    throttledScrub(nextEnd)
                },
                testTag = "readout_trimmer_finish_time"
            )
            Text(
                text = "Clip duration: ${AccessibilityHelper.formatTimePrecise(clipDurationMs)}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag("readout_trimmer_clip_duration")
            )
        }

        // Move Start / Finish to Now Playing
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    val now = (currentPositionMsProvider?.invoke() ?: currentPositionMs).coerceIn(0L, (trimEndMs - minGapMs).coerceAtLeast(0L))
                    onUpdateTrim(now, trimEndMs, streamCopyTrim)
                    AccessibilityHelper.announceAction(view, "Start moved to ${AccessibilityHelper.formatTimeSpoken(now)}")
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_trimmer_move_start_now")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Move Start slider to now playing position"
                    }
            ) {
                Text("Start to Now", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }

            OutlinedButton(
                onClick = {
                    val now = (currentPositionMsProvider?.invoke() ?: currentPositionMs).coerceIn((trimStartMs + minGapMs).coerceAtMost(safeDur), safeDur)
                    onUpdateTrim(trimStartMs, now, streamCopyTrim)
                    AccessibilityHelper.announceAction(view, "Finish moved to ${AccessibilityHelper.formatTimeSpoken(now)}")
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_trimmer_move_finish_now")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Move Finish slider to now playing position"
                    }
            ) {
                Text("Finish to Now", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        // Start & Finish precision sliders with double-tap audition & throttled scrub preview
        AccessibleEffectSlider(
            title = "Start Position",
            value = trimStartMs.toFloat(),
            onValueChange = { raw ->
                val nextStart = raw.roundToLong().coerceIn(0L, (trimEndMs - minGapMs).coerceAtLeast(0L))
                onUpdateTrim(nextStart, trimEndMs, streamCopyTrim)
                throttledScrub(nextStart)
            },
            valueRange = 0f..safeDur.toFloat(),
            step = 0f,
            displayValue = AccessibilityHelper.formatTimePrecise(trimStartMs),
            spokenDescription = "Trim start at ${AccessibilityHelper.formatTimeSpoken(trimStartMs)}",
            testTag = "slider_trimmer_start",
            stepMs = stepMs,
            onStepAnnounce = { v ->
                AccessibilityHelper.announceAction(
                    view,
                    message = "Trim start ${AccessibilityHelper.formatTimePrecise(v.roundToLong())}"
                )
            },
            showStepButtons = false,
            onDoubleTapPlay = { onPlaySelection(trimStartMs, trimEndMs) }
        )

        AccessibleEffectSlider(
            title = "Finish Position",
            value = trimEndMs.toFloat(),
            onValueChange = { raw ->
                val nextEnd = raw.roundToLong().coerceIn((trimStartMs + minGapMs).coerceAtMost(safeDur), safeDur)
                onUpdateTrim(trimStartMs, nextEnd, streamCopyTrim)
                throttledScrub(nextEnd)
            },
            valueRange = 0f..safeDur.toFloat(),
            step = 0f,
            displayValue = AccessibilityHelper.formatTimePrecise(trimEndMs),
            spokenDescription = "Trim finish at ${AccessibilityHelper.formatTimeSpoken(trimEndMs)}",
            testTag = "slider_trimmer_finish",
            stepMs = stepMs,
            onStepAnnounce = { v ->
                AccessibilityHelper.announceAction(
                    view,
                    message = "Trim finish ${AccessibilityHelper.formatTimePrecise(v.roundToLong())}"
                )
            },
            showStepButtons = false,
            onDoubleTapPlay = { onPlaySelection((trimEndMs - 2000L).coerceAtLeast(trimStartMs), trimEndMs) }
        )

        // 1ms–10s Step selector & nudge buttons
        PrecisionStepSelector(
            stepMs = stepMs,
            onSelectStepMs = { stepMs = it },
            testTagPrefix = "trimmer",
            showStepButtons = showTrimExtraControls
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(
                onClick = {
                    val nextStart = (trimStartMs - stepMs).coerceAtLeast(0L)
                    onUpdateTrim(nextStart, trimEndMs, streamCopyTrim)
                    throttledScrub(nextStart)
                    AccessibilityHelper.announceAction(view, message = "Trim start ${AccessibilityHelper.formatTimePrecise(nextStart)}")
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_trimmer_start_minus")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Move trim start backward $stepLabel"
                    }
            ) { Text("S- $stepShort", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = {
                    val nextStart = (trimStartMs + stepMs).coerceAtMost((trimEndMs - minGapMs).coerceAtLeast(0L))
                    onUpdateTrim(nextStart, trimEndMs, streamCopyTrim)
                    throttledScrub(nextStart)
                    AccessibilityHelper.announceAction(view, message = "Trim start ${AccessibilityHelper.formatTimePrecise(nextStart)}")
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_trimmer_start_plus")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Move trim start forward $stepLabel"
                    }
            ) { Text("S+ $stepShort", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = {
                    val nextEnd = (trimEndMs - stepMs).coerceAtLeast((trimStartMs + minGapMs).coerceAtMost(safeDur))
                    onUpdateTrim(trimStartMs, nextEnd, streamCopyTrim)
                    throttledScrub(nextEnd)
                    AccessibilityHelper.announceAction(view, message = "Trim finish ${AccessibilityHelper.formatTimePrecise(nextEnd)}")
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_trimmer_end_minus")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Move trim finish backward $stepLabel"
                    }
            ) { Text("F- $stepShort", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = {
                    val nextEnd = (trimEndMs + stepMs).coerceAtMost(safeDur)
                    onUpdateTrim(trimStartMs, nextEnd, streamCopyTrim)
                    throttledScrub(nextEnd)
                    AccessibilityHelper.announceAction(view, message = "Trim finish ${AccessibilityHelper.formatTimePrecise(nextEnd)}")
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_trimmer_end_plus")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Move trim finish forward $stepLabel"
                    }
            ) { Text("F+ $stepShort", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
        }

        Button(
            onClick = { onPlaySelection(trimStartMs, trimEndMs) },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("btn_trimmer_play")
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    contentDescription = "Preview trimmed video selection"
                }
        ) {
            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Preview Selection", fontWeight = FontWeight.Bold)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .accessibleToggleRow(view, "Fast Stream-Copy Trim (Lossless)", streamCopyTrim) {
                    onUpdateTrim(trimStartMs, trimEndMs, it)
                },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Fast Stream-Copy Trim (Lossless)", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
            Switch(
                checked = streamCopyTrim,
                onCheckedChange = { onUpdateTrim(trimStartMs, trimEndMs, it) },
                modifier = Modifier
                    .testTag("switch_trimmer_stream_copy")
                    .semantics {
                        contentDescription = "Fast Stream-Copy Trim Lossless"
                        stateDescription = if (streamCopyTrim) "On" else "Off"
                    }
            )
        }
    }

    guideTopic?.let { topic ->
        SingleFeatureGuideDialog(topic = topic, onDismiss = { guideTopic = null })
    }
}

@Composable
fun VideoMultiTrimPanel(
    durationMs: Long,
    currentPositionMs: Long,
    multiTrimClips: List<VideoCutSegment>,
    onUpdateMultiTrimClips: (List<VideoCutSegment>) -> Unit,
    onPlaySelection: (Long, Long) -> Unit,
    currentPositionMsProvider: (() -> Long)? = null,
    onScrubPreview: ((Long) -> Unit)? = null,
    onOpenFeatureGuide: (() -> Unit)? = null,
    streamCopyTrim: Boolean = false,
    onToggleStreamCopyTrim: ((Boolean) -> Unit)? = null,
    showTrimExtraControls: Boolean = true
) {
    val view = LocalView.current
    val safeDur = durationMs.coerceAtLeast(1000L)
    val minGapMs = minOf(50L, safeDur / 4L).coerceAtLeast(1L)
    var draftStartMs by remember(safeDur) { mutableLongStateOf(0L) }
    var draftEndMs by remember(safeDur) { mutableLongStateOf(minOf(safeDur, 5000L).coerceAtLeast(minGapMs)) }
    draftEndMs = draftEndMs.coerceIn(minGapMs, safeDur)
    draftStartMs = draftStartMs.coerceIn(0L, (draftEndMs - minGapMs).coerceAtLeast(0L))
    var stepMs by remember { mutableLongStateOf(1000L) }
    val throttledScrub = rememberThrottledScrubCallback(onScrubPreview)
    val stepShort = formatTimelineStepShort(stepMs)
    val stepLabel = formatTimelineStepSpoken(stepMs)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("panel_video_multi_trim"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PrecisionTimeReadoutButton(
            label = "Draft Start",
            timeMs = draftStartMs,
            minMs = 0L,
            maxMs = (draftEndMs - minGapMs).coerceAtLeast(0L),
            durationPreviewLabel = { cand ->
                "Clip duration: ${AccessibilityHelper.formatTimePrecise((draftEndMs - cand).coerceAtLeast(0L))}"
            },
            onApplyTimeMs = { nextStart ->
                draftStartMs = nextStart
                throttledScrub(nextStart)
            },
            testTag = "readout_multi_trim_start_time"
        )
        PrecisionTimeReadoutButton(
            label = "Draft Finish",
            timeMs = draftEndMs,
            minMs = (draftStartMs + minGapMs).coerceAtMost(safeDur),
            maxMs = safeDur,
            durationPreviewLabel = { cand ->
                "Clip duration: ${AccessibilityHelper.formatTimePrecise((cand - draftStartMs).coerceAtLeast(0L))}"
            },
            onApplyTimeMs = { nextEnd ->
                draftEndMs = nextEnd
                throttledScrub(nextEnd)
            },
            testTag = "readout_multi_trim_finish_time"
        )
        Text(
            text = "Clip duration: ${AccessibilityHelper.formatTimePrecise((draftEndMs - draftStartMs).coerceAtLeast(0L))}",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.testTag("readout_multi_trim_clip_duration")
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    val now = (currentPositionMsProvider?.invoke() ?: currentPositionMs).coerceIn(0L, safeDur)
                    draftStartMs = now
                    if (draftEndMs <= draftStartMs) draftEndMs = (draftStartMs + minGapMs).coerceAtMost(safeDur)
                    AccessibilityHelper.announceAction(view, "Draft start moved to ${AccessibilityHelper.formatTimeSpoken(draftStartMs)}")
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_multi_trim_move_start_now")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Move Start slider to now playing position"
                    }
            ) {
                Text("Start to Now", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = {
                    val now = (currentPositionMsProvider?.invoke() ?: currentPositionMs).coerceIn(0L, safeDur)
                    draftEndMs = now.coerceAtLeast((draftStartMs + minGapMs).coerceAtMost(safeDur))
                    AccessibilityHelper.announceAction(view, "Draft finish moved to ${AccessibilityHelper.formatTimeSpoken(draftEndMs)}")
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_multi_trim_move_finish_now")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Move Finish slider to now playing position"
                    }
            ) {
                Text("Finish to Now", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        AccessibleEffectSlider(
            title = "Clip Start",
            value = draftStartMs.toFloat(),
            onValueChange = { raw ->
                val nextStart = raw.roundToLong().coerceIn(0L, (draftEndMs - minGapMs).coerceAtLeast(0L))
                draftStartMs = nextStart
                throttledScrub(nextStart)
            },
            valueRange = 0f..safeDur.toFloat(),
            step = 0f,
            displayValue = AccessibilityHelper.formatTimePrecise(draftStartMs),
            spokenDescription = "Draft clip start ${AccessibilityHelper.formatTimeSpoken(draftStartMs)}",
            testTag = "slider_multi_trim_start",
            stepMs = stepMs,
            onStepAnnounce = { v ->
                AccessibilityHelper.announceAction(
                    view,
                    message = "Clip start ${AccessibilityHelper.formatTimePrecise(v.roundToLong())}"
                )
            },
            showStepButtons = false,
            onDoubleTapPlay = { onPlaySelection(draftStartMs, draftEndMs) }
        )
        AccessibleEffectSlider(
            title = "Clip Finish",
            value = draftEndMs.toFloat(),
            onValueChange = { raw ->
                val nextEnd = raw.roundToLong().coerceIn((draftStartMs + minGapMs).coerceAtMost(safeDur), safeDur)
                draftEndMs = nextEnd
                throttledScrub(nextEnd)
            },
            valueRange = 0f..safeDur.toFloat(),
            step = 0f,
            displayValue = AccessibilityHelper.formatTimePrecise(draftEndMs),
            spokenDescription = "Draft clip finish ${AccessibilityHelper.formatTimeSpoken(draftEndMs)}",
            testTag = "slider_multi_trim_finish",
            stepMs = stepMs,
            onStepAnnounce = { v ->
                AccessibilityHelper.announceAction(
                    view,
                    message = "Clip finish ${AccessibilityHelper.formatTimePrecise(v.roundToLong())}"
                )
            },
            showStepButtons = false,
            onDoubleTapPlay = { onPlaySelection((draftEndMs - 2000L).coerceAtLeast(draftStartMs), draftEndMs) }
        )

        PrecisionStepSelector(
            stepMs = stepMs,
            onSelectStepMs = { stepMs = it },
            testTagPrefix = "multi_trim",
            showStepButtons = showTrimExtraControls
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(
                onClick = {
                    val next = (draftStartMs - stepMs).coerceAtLeast(0L)
                    draftStartMs = next
                    throttledScrub(next)
                    AccessibilityHelper.announceAction(view, message = "Clip start set to ${AccessibilityHelper.formatTimePrecise(draftStartMs)}")
                },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_multi_trim_start_minus")
                    .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Move start backward $stepLabel" }
            ) { Text("S- $stepShort", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = {
                    val next = (draftStartMs + stepMs).coerceAtMost((draftEndMs - minGapMs).coerceAtLeast(0L))
                    draftStartMs = next
                    throttledScrub(next)
                    AccessibilityHelper.announceAction(view, message = "Clip start set to ${AccessibilityHelper.formatTimePrecise(draftStartMs)}")
                },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_multi_trim_start_plus")
                    .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Move start forward $stepLabel" }
            ) { Text("S+ $stepShort", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = {
                    val next = (draftEndMs - stepMs).coerceAtLeast((draftStartMs + minGapMs).coerceAtMost(safeDur))
                    draftEndMs = next
                    throttledScrub(next)
                    AccessibilityHelper.announceAction(view, message = "Clip end set to ${AccessibilityHelper.formatTimePrecise(draftEndMs)}")
                },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_multi_trim_end_minus")
                    .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Move finish backward $stepLabel" }
            ) { Text("F- $stepShort", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = {
                    val next = (draftEndMs + stepMs).coerceAtMost(safeDur)
                    draftEndMs = next
                    throttledScrub(next)
                    AccessibilityHelper.announceAction(view, message = "Clip end set to ${AccessibilityHelper.formatTimePrecise(draftEndMs)}")
                },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_multi_trim_end_plus")
                    .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Move finish forward $stepLabel" }
            ) { Text("F+ $stepShort", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { onPlaySelection(draftStartMs, draftEndMs) },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
            ) {
                Text("Preview Clip", fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = {
                    if (draftEndMs > draftStartMs) {
                        val next = multiTrimClips + VideoCutSegment(startMs = draftStartMs, endMs = draftEndMs)
                        onUpdateMultiTrimClips(next)
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_multi_trim_add_clip")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add Clip (${multiTrimClips.size})", fontWeight = FontWeight.Bold)
            }
        }

        multiTrimClips.forEachIndexed { idx, clip ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Keep ${idx + 1}: ${AccessibilityHelper.formatTimePrecise(clip.startMs)} - ${AccessibilityHelper.formatTimePrecise(clip.endMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = { onUpdateMultiTrimClips(multiTrimClips.filter { it.id != clip.id }) },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete kept clip ${idx + 1}")
                }
            }
        }
        if (onToggleStreamCopyTrim != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .accessibleToggleRow(view, "Fast Stream-Copy vs Exact Re-Encode", streamCopyTrim) {
                        onToggleStreamCopyTrim(it)
                    },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Fast Stream-Copy vs Exact Re-Encode", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                Switch(
                    checked = streamCopyTrim,
                    onCheckedChange = onToggleStreamCopyTrim,
                    modifier = Modifier
                        .testTag("switch_multi_trim_stream_copy")
                        .semantics {
                            contentDescription = "Fast Stream-Copy vs Exact Re-Encode for Multi Trim"
                            stateDescription = if (streamCopyTrim) "On" else "Off"
                        }
                )
            }
        }
    }
}

@Composable
fun VideoDeletePartPanel(
    durationMs: Long,
    currentPositionMs: Long,
    cutSegments: List<VideoCutSegment>,
    onUpdateCutSegments: (List<VideoCutSegment>) -> Unit,
    onPlaySelection: (Long, Long) -> Unit,
    currentPositionMsProvider: (() -> Long)? = null,
    onScrubPreview: ((Long) -> Unit)? = null,
    onOpenFeatureGuide: (() -> Unit)? = null,
    streamCopyTrim: Boolean = false,
    onToggleStreamCopyTrim: ((Boolean) -> Unit)? = null,
    showTrimExtraControls: Boolean = true
) {
    val view = LocalView.current
    val safeDur = durationMs.coerceAtLeast(1000L)
    val minGapMs = minOf(50L, safeDur / 4L).coerceAtLeast(1L)
    val active = cutSegments.firstOrNull() ?: VideoCutSegment(startMs = 0L, endMs = minOf(safeDur, 3000L))
    var draftStartMs by remember(active.id, active.startMs, safeDur) {
        val clampedEnd = active.endMs.coerceIn(minGapMs, safeDur)
        mutableLongStateOf(active.startMs.coerceIn(0L, (clampedEnd - minGapMs).coerceAtLeast(0L)))
    }
    var draftEndMs by remember(active.id, active.endMs, safeDur) {
        mutableLongStateOf(active.endMs.coerceIn(minGapMs, safeDur))
    }
    draftEndMs = draftEndMs.coerceIn(minGapMs, safeDur)
    draftStartMs = draftStartMs.coerceIn(0L, (draftEndMs - minGapMs).coerceAtLeast(0L))
    var stepMs by remember { mutableLongStateOf(1000L) }
    val throttledScrub = rememberThrottledScrubCallback(onScrubPreview)
    val stepShort = formatTimelineStepShort(stepMs)
    val stepLabel = formatTimelineStepSpoken(stepMs)

    fun commitRange(s: Long, e: Long) {
        draftStartMs = s
        draftEndMs = e
        onUpdateCutSegments(listOf(active.copy(startMs = s, endMs = e)))
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("panel_video_delete_part"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PrecisionTimeReadoutButton(
            label = "Delete Start",
            timeMs = draftStartMs,
            minMs = 0L,
            maxMs = (draftEndMs - minGapMs).coerceAtLeast(0L),
            durationPreviewLabel = { cand ->
                "Removal length: ${AccessibilityHelper.formatTimePrecise((draftEndMs - cand).coerceAtLeast(0L))}"
            },
            onApplyTimeMs = { nextStart ->
                commitRange(nextStart, draftEndMs)
                throttledScrub(nextStart)
            },
            testTag = "readout_delete_part_start_time"
        )
        PrecisionTimeReadoutButton(
            label = "Delete Finish",
            timeMs = draftEndMs,
            minMs = (draftStartMs + minGapMs).coerceAtMost(safeDur),
            maxMs = safeDur,
            durationPreviewLabel = { cand ->
                "Removal length: ${AccessibilityHelper.formatTimePrecise((cand - draftStartMs).coerceAtLeast(0L))}"
            },
            onApplyTimeMs = { nextEnd ->
                commitRange(draftStartMs, nextEnd)
                throttledScrub(nextEnd)
            },
            testTag = "readout_delete_part_finish_time"
        )
        Text(
            text = "Removal length: ${AccessibilityHelper.formatTimePrecise((draftEndMs - draftStartMs).coerceAtLeast(0L))} • Remaining: ${AccessibilityHelper.formatTimePrecise((safeDur - (draftEndMs - draftStartMs)).coerceAtLeast(0L))}",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.testTag("readout_delete_part_duration")
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    val now = (currentPositionMsProvider?.invoke() ?: currentPositionMs).coerceIn(0L, safeDur)
                    val end = draftEndMs.coerceAtLeast((now + minGapMs).coerceAtMost(safeDur))
                    commitRange(now, end)
                    AccessibilityHelper.announceAction(view, "Delete start moved to ${AccessibilityHelper.formatTimeSpoken(now)}")
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_delete_part_move_start_now")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Move Start slider to now playing position"
                    }
            ) {
                Text("Start to Now", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = {
                    val now = (currentPositionMsProvider?.invoke() ?: currentPositionMs).coerceIn(0L, safeDur)
                    val end = now.coerceAtLeast((draftStartMs + minGapMs).coerceAtMost(safeDur))
                    commitRange(draftStartMs, end)
                    AccessibilityHelper.announceAction(view, "Delete finish moved to ${AccessibilityHelper.formatTimeSpoken(end)}")
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_delete_part_move_finish_now")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Move Finish slider to now playing position"
                    }
            ) {
                Text("Finish to Now", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        AccessibleEffectSlider(
            title = "Delete Start Position",
            value = draftStartMs.toFloat(),
            onValueChange = { raw ->
                val nextStart = raw.roundToLong().coerceIn(0L, (draftEndMs - minGapMs).coerceAtLeast(0L))
                commitRange(nextStart, draftEndMs)
                throttledScrub(nextStart)
            },
            valueRange = 0f..safeDur.toFloat(),
            step = 0f,
            displayValue = AccessibilityHelper.formatTimePrecise(draftStartMs),
            spokenDescription = "Delete start at ${AccessibilityHelper.formatTimeSpoken(draftStartMs)}",
            testTag = "slider_delete_part_start",
            stepMs = stepMs,
            onStepAnnounce = { v ->
                AccessibilityHelper.announceAction(
                    view,
                    message = "Delete start ${AccessibilityHelper.formatTimePrecise(v.roundToLong())}"
                )
            },
            showStepButtons = false,
            onDoubleTapPlay = { onPlaySelection(draftStartMs, draftEndMs) }
        )
        AccessibleEffectSlider(
            title = "Delete Finish Position",
            value = draftEndMs.toFloat(),
            onValueChange = { raw ->
                val nextEnd = raw.roundToLong().coerceIn((draftStartMs + minGapMs).coerceAtMost(safeDur), safeDur)
                commitRange(draftStartMs, nextEnd)
                throttledScrub(nextEnd)
            },
            valueRange = 0f..safeDur.toFloat(),
            step = 0f,
            displayValue = AccessibilityHelper.formatTimePrecise(draftEndMs),
            spokenDescription = "Delete finish at ${AccessibilityHelper.formatTimeSpoken(draftEndMs)}",
            testTag = "slider_delete_part_finish",
            stepMs = stepMs,
            onStepAnnounce = { v ->
                AccessibilityHelper.announceAction(
                    view,
                    message = "Delete finish ${AccessibilityHelper.formatTimePrecise(v.roundToLong())}"
                )
            },
            showStepButtons = false,
            onDoubleTapPlay = { onPlaySelection((draftEndMs - 2000L).coerceAtLeast(draftStartMs), draftEndMs) }
        )

        PrecisionStepSelector(
            stepMs = stepMs,
            onSelectStepMs = { stepMs = it },
            testTagPrefix = "delete_part",
            showStepButtons = showTrimExtraControls
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(
                onClick = {
                    val next = (draftStartMs - stepMs).coerceAtLeast(0L)
                    commitRange(next, draftEndMs)
                    throttledScrub(next)
                },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_delete_part_start_minus")
                    .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Move delete start backward $stepLabel" }
            ) { Text("S- $stepShort", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = {
                    val next = (draftStartMs + stepMs).coerceAtMost((draftEndMs - minGapMs).coerceAtLeast(0L))
                    commitRange(next, draftEndMs)
                    throttledScrub(next)
                },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_delete_part_start_plus")
                    .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Move delete start forward $stepLabel" }
            ) { Text("S+ $stepShort", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = {
                    val next = (draftEndMs - stepMs).coerceAtLeast((draftStartMs + minGapMs).coerceAtMost(safeDur))
                    commitRange(draftStartMs, next)
                    throttledScrub(next)
                },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_delete_part_end_minus")
                    .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Move delete finish backward $stepLabel" }
            ) { Text("F- $stepShort", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = {
                    val next = (draftEndMs + stepMs).coerceAtMost(safeDur)
                    commitRange(draftStartMs, next)
                    throttledScrub(next)
                },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_delete_part_end_plus")
                    .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Move delete finish forward $stepLabel" }
            ) { Text("F+ $stepShort", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    if (draftEndMs > draftStartMs) {
                        onUpdateCutSegments(listOf(VideoCutSegment(startMs = draftStartMs, endMs = draftEndMs)))
                    }
                },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
            ) {
                Text("Apply Remove Range", fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = { onPlaySelection(draftStartMs, draftEndMs) },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
            ) {
                Text("Preview Part", fontWeight = FontWeight.Bold)
            }
        }
        if (onToggleStreamCopyTrim != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .accessibleToggleRow(view, "Fast Stream-Copy vs Exact Re-Encode", streamCopyTrim) {
                        onToggleStreamCopyTrim(it)
                    },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Fast Stream-Copy vs Exact Re-Encode", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                Switch(
                    checked = streamCopyTrim,
                    onCheckedChange = onToggleStreamCopyTrim,
                    modifier = Modifier
                        .testTag("switch_delete_part_stream_copy")
                        .semantics {
                            contentDescription = "Fast Stream-Copy vs Exact Re-Encode for Delete Part"
                            stateDescription = if (streamCopyTrim) "On" else "Off"
                        }
                )
            }
        }
    }
}

@Composable
fun VideoMultiDeletePanel(
    durationMs: Long,
    currentPositionMs: Long,
    cutSegments: List<VideoCutSegment>,
    onUpdateCutSegments: (List<VideoCutSegment>) -> Unit,
    onPlaySelection: (Long, Long) -> Unit,
    currentPositionMsProvider: (() -> Long)? = null,
    onScrubPreview: ((Long) -> Unit)? = null,
    onOpenFeatureGuide: (() -> Unit)? = null,
    streamCopyTrim: Boolean = false,
    onToggleStreamCopyTrim: ((Boolean) -> Unit)? = null,
    showTrimExtraControls: Boolean = true
) {
    val view = LocalView.current
    val safeDur = durationMs.coerceAtLeast(1000L)
    val minGapMs = minOf(50L, safeDur / 4L).coerceAtLeast(1L)
    var draftStartMs by remember(safeDur) { mutableLongStateOf(0L) }
    var draftEndMs by remember(safeDur) { mutableLongStateOf(minOf(safeDur, 3000L).coerceAtLeast(minGapMs)) }
    draftEndMs = draftEndMs.coerceIn(minGapMs, safeDur)
    draftStartMs = draftStartMs.coerceIn(0L, (draftEndMs - minGapMs).coerceAtLeast(0L))
    var stepMs by remember { mutableLongStateOf(1000L) }
    val throttledScrub = rememberThrottledScrubCallback(onScrubPreview)
    val stepShort = formatTimelineStepShort(stepMs)
    val stepLabel = formatTimelineStepSpoken(stepMs)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("panel_video_multi_delete"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PrecisionTimeReadoutButton(
            label = "Draft Start",
            timeMs = draftStartMs,
            minMs = 0L,
            maxMs = (draftEndMs - minGapMs).coerceAtLeast(0L),
            durationPreviewLabel = { cand ->
                "Part duration: ${AccessibilityHelper.formatTimePrecise((draftEndMs - cand).coerceAtLeast(0L))}"
            },
            onApplyTimeMs = { nextStart ->
                draftStartMs = nextStart
                throttledScrub(nextStart)
            },
            testTag = "readout_multi_delete_start_time"
        )
        PrecisionTimeReadoutButton(
            label = "Draft Finish",
            timeMs = draftEndMs,
            minMs = (draftStartMs + minGapMs).coerceAtMost(safeDur),
            maxMs = safeDur,
            durationPreviewLabel = { cand ->
                "Part duration: ${AccessibilityHelper.formatTimePrecise((cand - draftStartMs).coerceAtLeast(0L))}"
            },
            onApplyTimeMs = { nextEnd ->
                draftEndMs = nextEnd
                throttledScrub(nextEnd)
            },
            testTag = "readout_multi_delete_finish_time"
        )
        Text(
            text = "Part duration: ${AccessibilityHelper.formatTimePrecise((draftEndMs - draftStartMs).coerceAtLeast(0L))}",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.testTag("readout_multi_delete_part_duration")
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    val now = (currentPositionMsProvider?.invoke() ?: currentPositionMs).coerceIn(0L, safeDur)
                    draftStartMs = now
                    if (draftEndMs <= draftStartMs) draftEndMs = (draftStartMs + minGapMs).coerceAtMost(safeDur)
                    AccessibilityHelper.announceAction(view, "Draft start moved to ${AccessibilityHelper.formatTimeSpoken(draftStartMs)}")
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_multi_delete_move_start_now")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Move Start slider to now playing position"
                    }
            ) {
                Text("Start to Now", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = {
                    val now = (currentPositionMsProvider?.invoke() ?: currentPositionMs).coerceIn(0L, safeDur)
                    draftEndMs = now.coerceAtLeast((draftStartMs + minGapMs).coerceAtMost(safeDur))
                    AccessibilityHelper.announceAction(view, "Draft finish moved to ${AccessibilityHelper.formatTimeSpoken(draftEndMs)}")
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_multi_delete_move_finish_now")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Move Finish slider to now playing position"
                    }
            ) {
                Text("Finish to Now", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        AccessibleEffectSlider(
            title = "Delete Start Position",
            value = draftStartMs.toFloat(),
            onValueChange = { raw ->
                val nextStart = raw.roundToLong().coerceIn(0L, (draftEndMs - minGapMs).coerceAtLeast(0L))
                draftStartMs = nextStart
                throttledScrub(nextStart)
            },
            valueRange = 0f..safeDur.toFloat(),
            step = 0f,
            displayValue = AccessibilityHelper.formatTimePrecise(draftStartMs),
            spokenDescription = "Delete start at ${AccessibilityHelper.formatTimeSpoken(draftStartMs)}",
            testTag = "slider_multi_delete_start",
            stepMs = stepMs,
            onStepAnnounce = { v ->
                AccessibilityHelper.announceAction(
                    view,
                    message = "Multi delete start ${AccessibilityHelper.formatTimePrecise(v.roundToLong())}"
                )
            },
            showStepButtons = false,
            onDoubleTapPlay = { onPlaySelection(draftStartMs, draftEndMs) }
        )
        AccessibleEffectSlider(
            title = "Delete Finish Position",
            value = draftEndMs.toFloat(),
            onValueChange = { raw ->
                val nextEnd = raw.roundToLong().coerceIn((draftStartMs + minGapMs).coerceAtMost(safeDur), safeDur)
                draftEndMs = nextEnd
                throttledScrub(nextEnd)
            },
            valueRange = 0f..safeDur.toFloat(),
            step = 0f,
            displayValue = AccessibilityHelper.formatTimePrecise(draftEndMs),
            spokenDescription = "Delete finish at ${AccessibilityHelper.formatTimeSpoken(draftEndMs)}",
            testTag = "slider_multi_delete_finish",
            stepMs = stepMs,
            onStepAnnounce = { v ->
                AccessibilityHelper.announceAction(
                    view,
                    message = "Multi delete finish ${AccessibilityHelper.formatTimePrecise(v.roundToLong())}"
                )
            },
            showStepButtons = false,
            onDoubleTapPlay = { onPlaySelection((draftEndMs - 2000L).coerceAtLeast(draftStartMs), draftEndMs) }
        )

        PrecisionStepSelector(
            stepMs = stepMs,
            onSelectStepMs = { stepMs = it },
            testTagPrefix = "multi_delete",
            showStepButtons = showTrimExtraControls
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(
                onClick = {
                    val next = (draftStartMs - stepMs).coerceAtLeast(0L)
                    draftStartMs = next
                    throttledScrub(next)
                    AccessibilityHelper.announceAction(view, message = "Part start set to ${AccessibilityHelper.formatTimePrecise(draftStartMs)}")
                },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_multi_delete_start_minus")
                    .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Move start backward $stepLabel" }
            ) { Text("S- $stepShort", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = {
                    val next = (draftStartMs + stepMs).coerceAtMost((draftEndMs - minGapMs).coerceAtLeast(0L))
                    draftStartMs = next
                    throttledScrub(next)
                    AccessibilityHelper.announceAction(view, message = "Part start set to ${AccessibilityHelper.formatTimePrecise(draftStartMs)}")
                },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_multi_delete_start_plus")
                    .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Move start forward $stepLabel" }
            ) { Text("S+ $stepShort", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = {
                    val next = (draftEndMs - stepMs).coerceAtLeast((draftStartMs + minGapMs).coerceAtMost(safeDur))
                    draftEndMs = next
                    throttledScrub(next)
                    AccessibilityHelper.announceAction(view, message = "Part end set to ${AccessibilityHelper.formatTimePrecise(draftEndMs)}")
                },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_multi_delete_end_minus")
                    .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Move finish backward $stepLabel" }
            ) { Text("F- $stepShort", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = {
                    val next = (draftEndMs + stepMs).coerceAtMost(safeDur)
                    draftEndMs = next
                    throttledScrub(next)
                    AccessibilityHelper.announceAction(view, message = "Part end set to ${AccessibilityHelper.formatTimePrecise(draftEndMs)}")
                },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_multi_delete_end_plus")
                    .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Move finish forward $stepLabel" }
            ) { Text("F+ $stepShort", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { onPlaySelection(draftStartMs, draftEndMs) },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
            ) {
                Text("Preview Part", fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = {
                    if (draftEndMs > draftStartMs) {
                        onUpdateCutSegments(cutSegments + VideoCutSegment(startMs = draftStartMs, endMs = draftEndMs))
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_multi_delete_add_part")
            ) {
                Text("Add Part (${cutSegments.size})", fontWeight = FontWeight.Bold)
            }
        }

        cutSegments.forEachIndexed { idx, seg ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Remove ${idx + 1}: ${AccessibilityHelper.formatTimePrecise(seg.startMs)} - ${AccessibilityHelper.formatTimePrecise(seg.endMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = { onUpdateCutSegments(cutSegments.filter { it.id != seg.id }) },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Default.Delete, contentDescription = "Remove segment ${idx + 1}")
                }
            }
        }
        if (onToggleStreamCopyTrim != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .accessibleToggleRow(view, "Fast Stream-Copy vs Exact Re-Encode", streamCopyTrim) {
                        onToggleStreamCopyTrim(it)
                    },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Fast Stream-Copy vs Exact Re-Encode", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                Switch(
                    checked = streamCopyTrim,
                    onCheckedChange = onToggleStreamCopyTrim,
                    modifier = Modifier
                        .testTag("switch_multi_delete_stream_copy")
                        .semantics {
                            contentDescription = "Fast Stream-Copy vs Exact Re-Encode for Multi Delete"
                            stateDescription = if (streamCopyTrim) "On" else "Off"
                        }
                )
            }
        }
    }
}
