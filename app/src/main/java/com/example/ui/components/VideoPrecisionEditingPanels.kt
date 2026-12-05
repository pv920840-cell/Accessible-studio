package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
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
import androidx.compose.ui.graphics.Color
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
import com.example.ui.theme.LocalHighContrast
import com.example.video.VideoCutSegment

private val PRECISION_STEPS_MS = listOf(100L, 250L, 500L, 1000L, 2000L, 5000L, 10_000L)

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
    onOpenFeatureGuide: (() -> Unit)? = null
) {
    val view = LocalView.current
    val safeDur = durationMs.coerceAtLeast(1000L)
    var stepMs by remember { mutableLongStateOf(1000L) }
    var guideTopic by remember { mutableStateOf<FeatureGuideTopic?>(null) }
    val clipDurationMs = (trimEndMs - trimStartMs).coerceAtLeast(0L)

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

        // Readouts
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "Start time: ${AccessibilityHelper.formatTimeMMSS(trimStartMs)} (${AccessibilityHelper.formatTimeVisual(trimStartMs)})",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag("readout_trimmer_start_time")
            )
            Text(
                text = "Finish time: ${AccessibilityHelper.formatTimeMMSS(trimEndMs)} (${AccessibilityHelper.formatTimeVisual(trimEndMs)})",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag("readout_trimmer_finish_time")
            )
            Text(
                text = "Clip duration: ${AccessibilityHelper.formatTimeMMSS(clipDurationMs)}",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("readout_trimmer_clip_duration")
            )
        }

        // Move Start / Finish to Now Playing
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    val now = (currentPositionMsProvider?.invoke() ?: currentPositionMs).coerceIn(0L, (trimEndMs - 250L).coerceAtLeast(0L))
                    onUpdateTrim(now, trimEndMs, streamCopyTrim)
                    AccessibilityHelper.announceAction(view, "Start moved to ${AccessibilityHelper.formatTimeSpoken(now)}")
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_trimmer_move_start_now")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Move start marker to now playing position"
                    }
            ) {
                Text("Start to Now", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }

            OutlinedButton(
                onClick = {
                    val now = (currentPositionMsProvider?.invoke() ?: currentPositionMs).coerceIn((trimStartMs + 250L).coerceAtMost(safeDur), safeDur)
                    onUpdateTrim(trimStartMs, now, streamCopyTrim)
                    AccessibilityHelper.announceAction(view, "Finish moved to ${AccessibilityHelper.formatTimeSpoken(now)}")
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_trimmer_move_finish_now")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Move finish marker to now playing position"
                    }
            ) {
                Text("Finish to Now", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        // Step selector & nudge buttons
        AccessibleEffectSlider(
            title = "Marker Nudge Step",
            value = stepMs.toFloat(),
            onValueChange = { raw ->
                stepMs = PRECISION_STEPS_MS.minByOrNull { kotlin.math.abs(it - raw.toLong()) } ?: 1000L
            },
            valueRange = 100f..10000f,
            step = 100f,
            displayValue = if (stepMs >= 1000L) "${stepMs / 1000L}s" else "${stepMs}ms",
            spokenDescription = "Marker nudge step ${stepMs} milliseconds",
            testTag = "slider_trimmer_step"
        )

        val stepLabel = if (stepMs >= 1000L) "${stepMs / 1000L} seconds" else "${stepMs} milliseconds"
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(
                onClick = {
                    val nextStart = (trimStartMs - stepMs).coerceAtLeast(0L)
                    onUpdateTrim(nextStart, trimEndMs, streamCopyTrim)
                    AccessibilityHelper.announceAction(view, message = "Trim start ${AccessibilityHelper.formatTimeSpoken(nextStart)}")
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_trimmer_start_minus")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Move trim start backward $stepLabel"
                    }
            ) { Text("S-", fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = {
                    val nextStart = (trimStartMs + stepMs).coerceAtMost((trimEndMs - 250L).coerceAtLeast(0L))
                    onUpdateTrim(nextStart, trimEndMs, streamCopyTrim)
                    AccessibilityHelper.announceAction(view, message = "Trim start ${AccessibilityHelper.formatTimeSpoken(nextStart)}")
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_trimmer_start_plus")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Move trim start forward $stepLabel"
                    }
            ) { Text("S+", fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = {
                    val nextEnd = (trimEndMs - stepMs).coerceAtLeast((trimStartMs + 250L).coerceAtMost(safeDur))
                    onUpdateTrim(trimStartMs, nextEnd, streamCopyTrim)
                    AccessibilityHelper.announceAction(view, message = "Trim end ${AccessibilityHelper.formatTimeSpoken(nextEnd)}")
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_trimmer_end_minus")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Move trim finish backward $stepLabel"
                    }
            ) { Text("F-", fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = {
                    val nextEnd = (trimEndMs + stepMs).coerceAtMost(safeDur)
                    onUpdateTrim(trimStartMs, nextEnd, streamCopyTrim)
                    AccessibilityHelper.announceAction(view, message = "Trim end ${AccessibilityHelper.formatTimeSpoken(nextEnd)}")
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_trimmer_end_plus")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Move trim finish forward $stepLabel"
                    }
            ) { Text("F+", fontWeight = FontWeight.Bold) }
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
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Fast Stream-Copy Trim (Lossless)", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
            Switch(
                checked = streamCopyTrim,
                onCheckedChange = { onUpdateTrim(trimStartMs, trimEndMs, it) },
                modifier = Modifier.testTag("switch_trimmer_stream_copy")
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
    onOpenFeatureGuide: (() -> Unit)? = null
) {
    val safeDur = durationMs.coerceAtLeast(1000L)
    var draftStartMs by remember(safeDur) { mutableLongStateOf(0L) }
    var draftEndMs by remember(safeDur) { mutableLongStateOf(minOf(safeDur, 5000L)) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("panel_video_multi_trim"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Draft Start: ${AccessibilityHelper.formatTimeMMSS(draftStartMs)}",
            fontWeight = FontWeight.Bold,
            modifier = Modifier.testTag("readout_multi_trim_start_time")
        )
        Text(
            text = "Draft Finish: ${AccessibilityHelper.formatTimeMMSS(draftEndMs)}",
            fontWeight = FontWeight.Bold,
            modifier = Modifier.testTag("readout_multi_trim_finish_time")
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    val now = (currentPositionMsProvider?.invoke() ?: currentPositionMs).coerceIn(0L, safeDur)
                    draftStartMs = now
                    if (draftEndMs <= draftStartMs) draftEndMs = (draftStartMs + 500L).coerceAtMost(safeDur)
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_multi_trim_move_start_now")
            ) {
                Text("Start to Now", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = {
                    val now = (currentPositionMsProvider?.invoke() ?: currentPositionMs).coerceIn(0L, safeDur)
                    draftEndMs = now.coerceAtLeast((draftStartMs + 250L).coerceAtMost(safeDur))
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_multi_trim_move_finish_now")
            ) {
                Text("Finish to Now", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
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
                    text = "Keep ${idx + 1}: ${AccessibilityHelper.formatTimeVisual(clip.startMs)} - ${AccessibilityHelper.formatTimeVisual(clip.endMs)}",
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
    onOpenFeatureGuide: (() -> Unit)? = null
) {
    val safeDur = durationMs.coerceAtLeast(1000L)
    val active = cutSegments.firstOrNull() ?: VideoCutSegment(startMs = 0L, endMs = minOf(safeDur, 3000L))
    var draftStartMs by remember(active.id, active.startMs) { mutableLongStateOf(active.startMs) }
    var draftEndMs by remember(active.id, active.endMs) { mutableLongStateOf(active.endMs) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("panel_video_delete_part"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Delete Start: ${AccessibilityHelper.formatTimeMMSS(draftStartMs)}",
            fontWeight = FontWeight.Bold,
            modifier = Modifier.testTag("readout_delete_part_start_time")
        )
        Text(
            text = "Delete Finish: ${AccessibilityHelper.formatTimeMMSS(draftEndMs)}",
            fontWeight = FontWeight.Bold,
            modifier = Modifier.testTag("readout_delete_part_finish_time")
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    val now = (currentPositionMsProvider?.invoke() ?: currentPositionMs).coerceIn(0L, safeDur)
                    draftStartMs = now
                    val end = draftEndMs.coerceAtLeast((now + 250L).coerceAtMost(safeDur))
                    draftEndMs = end
                    onUpdateCutSegments(listOf(active.copy(startMs = draftStartMs, endMs = draftEndMs)))
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_delete_part_move_start_now")
            ) {
                Text("Start to Now", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = {
                    val now = (currentPositionMsProvider?.invoke() ?: currentPositionMs).coerceIn(0L, safeDur)
                    draftEndMs = now.coerceAtLeast((draftStartMs + 250L).coerceAtMost(safeDur))
                    onUpdateCutSegments(listOf(active.copy(startMs = draftStartMs, endMs = draftEndMs)))
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_delete_part_move_finish_now")
            ) {
                Text("Finish to Now", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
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
    onOpenFeatureGuide: (() -> Unit)? = null
) {
    val safeDur = durationMs.coerceAtLeast(1000L)
    var draftStartMs by remember(safeDur) { mutableLongStateOf(0L) }
    var draftEndMs by remember(safeDur) { mutableLongStateOf(minOf(safeDur, 3000L)) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("panel_video_multi_delete"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Draft Start: ${AccessibilityHelper.formatTimeMMSS(draftStartMs)}",
            fontWeight = FontWeight.Bold,
            modifier = Modifier.testTag("readout_multi_delete_start_time")
        )
        Text(
            text = "Draft Finish: ${AccessibilityHelper.formatTimeMMSS(draftEndMs)}",
            fontWeight = FontWeight.Bold,
            modifier = Modifier.testTag("readout_multi_delete_finish_time")
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    val now = (currentPositionMsProvider?.invoke() ?: currentPositionMs).coerceIn(0L, safeDur)
                    draftStartMs = now
                    if (draftEndMs <= draftStartMs) draftEndMs = (draftStartMs + 500L).coerceAtMost(safeDur)
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_multi_delete_move_start_now")
            ) {
                Text("Start to Now", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = {
                    val now = (currentPositionMsProvider?.invoke() ?: currentPositionMs).coerceIn(0L, safeDur)
                    draftEndMs = now.coerceAtLeast((draftStartMs + 250L).coerceAtMost(safeDur))
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_multi_delete_move_finish_now")
            ) {
                Text("Finish to Now", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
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
                    text = "Remove ${idx + 1}: ${AccessibilityHelper.formatTimeVisual(seg.startMs)} - ${AccessibilityHelper.formatTimeVisual(seg.endMs)}",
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
    }
}
