package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.accessibility.AccessibilityHelper
import com.example.video.MusicLayerTrack
import com.example.video.NarrationSegment
import com.example.video.SoundEffectOverlay
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToLong

/** One row on the timeline: a narration, a music track or a sound effect, all treated as a clip. */
private data class TimelineClipRow(
    val id: String,
    val kind: String,
    val label: String,
    val startMs: Long,
    val durationMs: Long
)

/**
 * The clip rows of the multi-track timeline: one row per narration, music track and sound effect, each
 * with a Select switch and its own Duplicate, Delete, Move back and Move forward, plus a toolbar that
 * acts on everything selected. No dragging: every move is a button or a step, and a move that snaps
 * says what it snapped to.
 */
@Composable
fun VideoTimelineClipRows(
    durationMs: Long,
    currentPositionMs: Long,
    stepMs: Long,
    narrations: List<NarrationSegment>,
    musicTracks: List<MusicLayerTrack>,
    soundEffects: List<SoundEffectOverlay>,
    markerTimesMs: List<Long>,
    onUpdateNarrations: ((List<NarrationSegment>) -> Unit)?,
    onUpdateMusicTracks: ((List<MusicLayerTrack>) -> Unit)?,
    onUpdateSoundEffects: ((List<SoundEffectOverlay>) -> Unit)?,
    snapEnabled: Boolean,
    onSnapEnabledChange: (Boolean) -> Unit,
    autoSaveLabel: String? = null,
    testTagPrefix: String = "timeline_clips"
) {
    val view = LocalView.current
    val safeDur = durationMs.coerceAtLeast(1000L)
    val safeStep = stepMs.coerceAtLeast(1L)
    var selectedIds by remember { mutableStateOf(setOf<String>()) }

    val rows = buildList {
        narrations.forEach { add(TimelineClipRow(it.id, "Narration", it.label, it.startMs, it.durationMs)) }
        musicTracks.forEach { add(TimelineClipRow(it.id, "Music", it.title, it.startMs, it.durationMs)) }
        soundEffects.forEach { add(TimelineClipRow(it.id, "Sound effect", it.name, it.timestampMs, it.durationMs)) }
    }

    fun clipEnd(row: TimelineClipRow): Long = (row.startMs + row.durationMs).coerceAtMost(safeDur)

    fun clipVolume(row: TimelineClipRow): Float? = when (row.kind) {
        "Narration" -> narrations.firstOrNull { it.id == row.id }?.volume
        "Music" -> musicTracks.firstOrNull { it.id == row.id }?.volume
        "Sound effect" -> soundEffects.firstOrNull { it.id == row.id }?.volume
        else -> null
    }

    fun clipFades(row: TimelineClipRow): Pair<Long, Long>? = when (row.kind) {
        "Music" -> musicTracks.firstOrNull { it.id == row.id }?.let { it.fadeInMs to it.fadeOutMs }
        "Sound effect" -> soundEffects.firstOrNull { it.id == row.id }?.let { it.fadeInMs to it.fadeOutMs }
        else -> null
    }

    fun setClipFades(row: TimelineClipRow, fadeInMs: Long, fadeOutMs: Long) {
        when (row.kind) {
            "Music" -> onUpdateMusicTracks?.invoke(
                musicTracks.map { if (it.id == row.id) it.copy(fadeInMs = fadeInMs, fadeOutMs = fadeOutMs) else it }
            )
            "Sound effect" -> onUpdateSoundEffects?.invoke(
                soundEffects.map { if (it.id == row.id) it.copy(fadeInMs = fadeInMs, fadeOutMs = fadeOutMs) else it }
            )
            else -> Unit
        }
    }

    fun setClipVolume(row: TimelineClipRow, volume: Float) {
        val safeVolume = volume.coerceIn(0f, 1f)
        when (row.kind) {
            "Narration" -> onUpdateNarrations?.invoke(
                narrations.map { if (it.id == row.id) it.copy(volume = safeVolume) else it }
            )
            "Music" -> onUpdateMusicTracks?.invoke(
                musicTracks.map { if (it.id == row.id) it.copy(volume = safeVolume) else it }
            )
            "Sound effect" -> onUpdateSoundEffects?.invoke(
                soundEffects.map { if (it.id == row.id) it.copy(volume = safeVolume) else it }
            )
            else -> Unit
        }
    }

    fun allEdges(): List<Long> =
        (rows.flatMap { listOf(it.startMs, clipEnd(it)) } + markerTimesMs + listOf(0L, safeDur, currentPositionMs.coerceIn(0L, safeDur)))
            .filter { it in 0L..safeDur }
            .distinct()

    fun snapTarget(proposedMs: Long): Long {
        if (!snapEnabled) return proposedMs
        val nearest = allEdges().minByOrNull { abs(it - proposedMs) } ?: return proposedMs
        return if (abs(nearest - proposedMs) <= safeStep) nearest else proposedMs
    }

    fun describeSnap(landedMs: Long, proposedMs: Long): String {
        if (landedMs == proposedMs) return ""
        val edge = allEdges().firstOrNull { it == landedMs } ?: return ""
        val what = when (edge) {
            0L -> "the start of the timeline"
            safeDur -> "the end of the timeline"
            currentPositionMs.coerceIn(0L, safeDur) -> "the playhead"
            else -> if (markerTimesMs.contains(edge)) "a marker" else "a clip edge"
        }
        return " Snapped to $what."
    }

    fun applyMove(row: TimelineClipRow, newStartMs: Long) {
        when (row.kind) {
            "Narration" -> onUpdateNarrations?.invoke(
                narrations.map { if (it.id == row.id) it.copy(startMs = newStartMs) else it }
            )
            "Music" -> onUpdateMusicTracks?.invoke(
                musicTracks.map { if (it.id == row.id) it.copy(startMs = newStartMs) else it }
            )
            else -> onUpdateSoundEffects?.invoke(
                soundEffects.map { if (it.id == row.id) it.copy(timestampMs = newStartMs) else it }
            )
        }
    }

    fun moveClip(row: TimelineClipRow, deltaMs: Long) {
        val proposed = (row.startMs + deltaMs).coerceIn(0L, (safeDur - row.durationMs).coerceAtLeast(0L))
        val landed = snapTarget(proposed).coerceIn(0L, (safeDur - row.durationMs).coerceAtLeast(0L))
        applyMove(row, landed)
        val extra = describeSnap(landed, proposed)
        AccessibilityHelper.announceAction(
            view,
            message = "${row.label} now starts at ${AccessibilityHelper.formatTimePrecise(landed)}.$extra"
        )
    }

    fun duplicateRow(row: TimelineClipRow, announce: Boolean = true) {
        val newStart = (row.startMs + row.durationMs).coerceIn(0L, (safeDur - row.durationMs).coerceAtLeast(0L))
        when (row.kind) {
            "Narration" -> {
                val source = narrations.firstOrNull { it.id == row.id } ?: return
                val copy = source.copy(id = UUID.randomUUID().toString(), startMs = newStart)
                onUpdateNarrations?.invoke(narrations + copy)
            }
            "Music" -> {
                val source = musicTracks.firstOrNull { it.id == row.id } ?: return
                val copy = source.copy(id = UUID.randomUUID().toString(), startMs = newStart)
                onUpdateMusicTracks?.invoke(musicTracks + copy)
            }
            else -> {
                val source = soundEffects.firstOrNull { it.id == row.id } ?: return
                val copy = source.copy(id = UUID.randomUUID().toString(), timestampMs = newStart)
                onUpdateSoundEffects?.invoke(soundEffects + copy)
            }
        }
        if (announce) {
            AccessibilityHelper.announceAction(
                view,
                message = "Copy of ${row.label} added at ${AccessibilityHelper.formatTimePrecise(newStart)}"
            )
        }
    }

    fun deleteRow(row: TimelineClipRow, announce: Boolean = true) {
        when (row.kind) {
            "Narration" -> onUpdateNarrations?.invoke(narrations.filterNot { it.id == row.id })
            "Music" -> onUpdateMusicTracks?.invoke(musicTracks.filterNot { it.id == row.id })
            else -> onUpdateSoundEffects?.invoke(soundEffects.filterNot { it.id == row.id })
        }
        selectedIds = selectedIds - row.id
        if (announce) AccessibilityHelper.announceAction(view, message = "${row.label} removed from the timeline")
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Clips on the timeline",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Text("Snap", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
            Switch(
                checked = snapEnabled,
                onCheckedChange = {
                    onSnapEnabledChange(it)
                    AccessibilityHelper.announceAction(
                        view,
                        message = if (it) "Snap on. Moves land on clip edges, markers and the playhead." else "Snap off. Moves land where the step puts them."
                    )
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("switch_${testTagPrefix}_snap")
                    .semantics(mergeDescendants = true) {
                        role = Role.Switch
                        contentDescription = if (snapEnabled) "Snap to clip edges, on" else "Snap to clip edges, off"
                    }
            )
        }

        if (rows.isEmpty()) {
            Text(
                text = "No clips yet. Narration, music and sound effects you add appear here.",
                style = MaterialTheme.typography.bodySmall
            )
        }

        rows.forEach { row ->
            val isSelected = selectedIds.contains(row.id)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("row_${testTagPrefix}_${row.id}")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "${row.kind}: ${row.label}, starts ${AccessibilityHelper.formatTimePrecise(row.startMs)}, ${AccessibilityHelper.formatTimePrecise(row.durationMs)} long",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Text("Select", style = MaterialTheme.typography.bodySmall)
                    Switch(
                        checked = isSelected,
                        onCheckedChange = { on ->
                            selectedIds = if (on) selectedIds + row.id else selectedIds - row.id
                            AccessibilityHelper.announceAction(
                                view,
                                message = if (on) "${row.label} selected, ${selectedIds.size} clips selected" else "${row.label} unselected, ${selectedIds.size} clips selected"
                            )
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("switch_${testTagPrefix}_select_${row.id}")
                            .semantics(mergeDescendants = true) {
                                role = Role.Switch
                                contentDescription = "Select ${row.label}, ${if (isSelected) "on" else "off"}"
                            }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = { duplicateRow(row) },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_${testTagPrefix}_duplicate_${row.id}")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Duplicate this clip, ${row.label}"
                            }
                    ) { Text("Duplicate", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    OutlinedButton(
                        onClick = { moveClip(row, -safeStep) },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_${testTagPrefix}_back_${row.id}")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Move ${row.label} back ${formatTimelineStepSpoken(safeStep)}"
                            }
                    ) { Text("Back ${formatTimelineStepShort(safeStep)}", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    OutlinedButton(
                        onClick = { moveClip(row, safeStep) },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_${testTagPrefix}_forward_${row.id}")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Move ${row.label} forward ${formatTimelineStepSpoken(safeStep)}"
                            }
                    ) { Text("On ${formatTimelineStepShort(safeStep)}", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    OutlinedButton(
                        onClick = { deleteRow(row) },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_${testTagPrefix}_delete_${row.id}")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Delete ${row.label} from the timeline"
                            }
                    ) { Text("Delete", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                }
                val volume = clipVolume(row)
                if (volume != null) {
                    AccessibleEffectSlider(
                        title = "Volume",
                        value = volume * 100f,
                        onValueChange = { raw ->
                            val pct = raw.roundToLong().coerceIn(0L, 100L)
                            setClipVolume(row, pct / 100f)
                        },
                        valueRange = 0f..100f,
                        step = 1f,
                        displayValue = "${(volume * 100f).roundToLong()} percent",
                        spokenDescription = "Volume of ${row.label}, ${(volume * 100f).roundToLong()} percent. Swipe to change it.",
                        testTag = "slider_${testTagPrefix}_volume_${row.id}",
                        showStepButtons = false
                    )
                }
                val fades = clipFades(row)
                if (fades != null) {
                    AccessibleEffectSlider(
                        title = "Fade in",
                        value = fades.first.toFloat(),
                        onValueChange = { raw ->
                            val ms = raw.roundToLong().coerceIn(0L, 10_000L)
                            setClipFades(row, ms, fades.second)
                        },
                        valueRange = 0f..10_000f,
                        step = 250f,
                        displayValue = if (fades.first <= 0L) "no fade" else "%.1f seconds".format(fades.first / 1000.0),
                        spokenDescription = "Fade in of ${row.label}, ${if (fades.first <= 0L) "no fade" else "%.1f seconds".format(fades.first / 1000.0)}. Swipe to change it.",
                        testTag = "slider_${testTagPrefix}_fadein_${row.id}",
                        showStepButtons = false
                    )
                    AccessibleEffectSlider(
                        title = "Fade out",
                        value = fades.second.toFloat(),
                        onValueChange = { raw ->
                            val ms = raw.roundToLong().coerceIn(0L, 10_000L)
                            setClipFades(row, fades.first, ms)
                        },
                        valueRange = 0f..10_000f,
                        step = 250f,
                        displayValue = if (fades.second <= 0L) "no fade" else "%.1f seconds".format(fades.second / 1000.0),
                        spokenDescription = "Fade out of ${row.label}, ${if (fades.second <= 0L) "no fade" else "%.1f seconds".format(fades.second / 1000.0)}. Swipe to change it.",
                        testTag = "slider_${testTagPrefix}_fadeout_${row.id}",
                        showStepButtons = false
                    )
                }
            }
        }

        if (autoSaveLabel != null) {
            Text(
                text = autoSaveLabel,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.testTag("txt_${testTagPrefix}_autosave")
            )
        }

        val selectedRows = rows.filter { selectedIds.contains(it.id) }
        if (selectedRows.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("toolbar_${testTagPrefix}_selection"),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "${selectedRows.size} clips selected",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Black
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val count = selectedRows.size
                            selectedRows.forEach { duplicateRow(it, announce = false) }
                            AccessibilityHelper.announceAction(
                                view,
                                message = if (count == 1) "1 clip duplicated" else "$count clips duplicated"
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_${testTagPrefix}_toolbar_duplicate")
                            .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Duplicate the selected clips" }
                    ) { Text("Duplicate", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                    OutlinedButton(
                        onClick = {
                            val count = selectedRows.size
                            selectedRows.forEach { moveClip(it, safeStep) }
                            AccessibilityHelper.announceAction(
                                view,
                                message = if (count == 1) "1 clip moved forward" else "$count clips moved forward"
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_${testTagPrefix}_toolbar_move")
                            .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Move the selected clips forward by the step" }
                    ) { Text("Move", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                    OutlinedButton(
                        onClick = {
                            val count = selectedRows.size
                            selectedRows.forEach { deleteRow(it, announce = false) }
                            selectedIds = emptySet()
                            AccessibilityHelper.announceAction(
                                view,
                                message = if (count == 1) "1 clip deleted" else "$count clips deleted"
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_${testTagPrefix}_toolbar_delete")
                            .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Delete the selected clips" }
                    ) { Text("Delete", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                }
                OutlinedButton(
                    onClick = { selectedIds = emptySet() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .padding(top = 2.dp)
                        .testTag("btn_${testTagPrefix}_toolbar_clear")
                        .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Clear the selection" }
                ) { Text("Clear selection", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

/**
 * A and B and the loop between them. Set A and Set B take the playhead; Loop A to B seeks back to A when
 * playback reaches B, so the loop needs no dragging and says both times when it is switched on.
 */
@Composable
fun VideoTimelineLoopControls(
    durationMs: Long,
    currentPositionMs: Long,
    isPlaying: Boolean,
    onSeekTo: (Long) -> Unit,
    testTagPrefix: String = "timeline_loop"
) {
    val view = LocalView.current
    val safeDur = durationMs.coerceAtLeast(1000L)
    var aMs by remember(safeDur) { mutableLongStateOf(0L) }
    var bMs by remember(safeDur) { mutableLongStateOf(safeDur) }
    var loopOn by remember { mutableStateOf(false) }

    androidx.compose.runtime.LaunchedEffect(isPlaying, currentPositionMs, loopOn, aMs, bMs) {
        if (loopOn && isPlaying && bMs > aMs && currentPositionMs >= bMs) {
            onSeekTo(aMs)
            AccessibilityHelper.announceAction(
                view,
                message = "Looped back to ${AccessibilityHelper.formatTimePrecise(aMs)}"
            )
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = {
                    aMs = currentPositionMs.coerceIn(0L, safeDur)
                    if (bMs <= aMs) bMs = (aMs + 1000L).coerceAtMost(safeDur)
                    AccessibilityHelper.announceAction(
                        view,
                        message = "A set at ${AccessibilityHelper.formatTimePrecise(aMs)}"
                    )
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_${testTagPrefix}_set_a")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Set A at the playhead. A is ${AccessibilityHelper.formatTimePrecise(aMs)}"
                    }
            ) { Text("Set A", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = {
                    bMs = currentPositionMs.coerceIn(0L, safeDur)
                    if (bMs <= aMs) aMs = (bMs - 1000L).coerceAtLeast(0L)
                    AccessibilityHelper.announceAction(
                        view,
                        message = "B set at ${AccessibilityHelper.formatTimePrecise(bMs)}"
                    )
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_${testTagPrefix}_set_b")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Set B at the playhead. B is ${AccessibilityHelper.formatTimePrecise(bMs)}"
                    }
            ) { Text("Set B", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Loop A to B, ${AccessibilityHelper.formatTimePrecise(aMs)} to ${AccessibilityHelper.formatTimePrecise(bMs)}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = loopOn,
                onCheckedChange = { on ->
                    loopOn = on
                    AccessibilityHelper.announceAction(
                        view,
                        message = if (on) {
                            "Loop on, from ${AccessibilityHelper.formatTimePrecise(aMs)} to ${AccessibilityHelper.formatTimePrecise(bMs)}"
                        } else {
                            "Loop off"
                        }
                    )
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("switch_${testTagPrefix}_enabled")
                    .semantics(mergeDescendants = true) {
                        role = Role.Switch
                        contentDescription = if (loopOn) "Loop A to B, on" else "Loop A to B, off"
                    }
            )
        }
    }
}
