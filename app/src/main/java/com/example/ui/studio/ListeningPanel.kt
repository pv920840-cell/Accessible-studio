package com.example.ui.studio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
import com.example.audio.AudioPlayerManager
import com.example.audio.CuePoint
import com.example.audio.ListeningMap
import com.example.audio.ListeningMapBuilder
import com.example.data.StudioPreferences
import com.example.ui.components.AccessibleEffectSlider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Listening: the aids that only move the playhead, and never change the file.
 *
 * Skip dead air jumps the playhead over the quiet stretches while the recording plays. Replay the
 * last ten seconds goes back ten seconds. Jump back to the last pause goes to the start of the quiet
 * before the words. Compare two places plays point A or point B, so two takes inside one file can be
 * heard against each other. Each cue marker can be renamed and heard with three seconds around it,
 * and the listening position is written down for the file, so coming back lands where it left off.
 *
 * The quiet places are worked out once, in the background, from the recording itself. Nothing here
 * cuts, silences or saves anything.
 */
@Composable
fun ListeningPanel(
    pcm: ShortArray,
    sampleRate: Int,
    title: String,
    fileKey: String,
    cuePoints: List<CuePoint>,
    onUpdateCuePoints: (List<CuePoint>) -> Unit,
    playerManager: AudioPlayerManager,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val rate = remember(sampleRate) { sampleRate.coerceIn(8000, 96000) }
    val durationMs = remember(pcm, rate) {
        if (pcm.isEmpty()) 0L else ((pcm.size.toDouble() / rate) * 1000.0).toLong().coerceAtLeast(1L)
    }

    var quietMap by remember(pcm, rate) { mutableStateOf<ListeningMap?>(null) }
    var mapBusy by remember(pcm, rate) { mutableStateOf(false) }
    var skipDeadAir by remember { mutableStateOf(StudioPreferences.loadSkipDeadAir(context)) }
    var shortestPauseMs by remember { mutableLongStateOf(StudioPreferences.loadSkipDeadAirPauseMs(context)) }
    var pointAMs by remember { mutableLongStateOf(-1L) }
    var pointBMs by remember { mutableLongStateOf(-1L) }
    var renamingCue by remember { mutableStateOf<CuePoint?>(null) }
    var savedPositionMs by remember(fileKey) { mutableLongStateOf(StudioPreferences.loadListeningPositionMs(context, fileKey)) }

    val isPlaying by playerManager.isPlaying.collectAsState()
    val positionMs by playerManager.currentPositionMs.collectAsState()

    // The quiet places are worked out away from the main thread, once per recording.
    LaunchedEffect(pcm, rate) {
        if (pcm.isEmpty()) {
            quietMap = null
            return@LaunchedEffect
        }
        mapBusy = true
        val built = withContext(Dispatchers.Default) {
            ListeningMapBuilder.of(pcm, rate, thresholdDb = -40f, minQuietMs = 300L)
        }
        quietMap = built
        mapBusy = false
    }

    // Skip dead air: when the playhead sits in a quiet stretch while playing, move it to the end.
    LaunchedEffect(isPlaying, skipDeadAir, quietMap, shortestPauseMs) {
        val map = quietMap ?: return@LaunchedEffect
        while (true) {
            delay(120L)
            if (!skipDeadAir) continue
            val nowMs = playerManager.currentPositionMs.value
            if (!playerManager.isPlaying.value) continue
            val span = map.spanAt(map.samplesOf(nowMs)) ?: continue
            if (map.msOf(span.lengthSamples) < shortestPauseMs) continue
            val endMs = map.msOf(span.endSample)
            if (endMs <= nowMs + 40L) continue
            playerManager.seekTo(endMs)
        }
    }

    // The position is written down as it moves, so the file opens where it was left.
    LaunchedEffect(fileKey, positionMs) {
        if (fileKey.isBlank()) return@LaunchedEffect
        StudioPreferences.saveListeningPositionMs(context, fileKey, positionMs)
        savedPositionMs = positionMs
    }

    fun speak(message: String) {
        AccessibilityHelper.announceAction(view, context, message)
    }

    fun goTo(ms: Long, spokenWhere: String) {
        val target = ms.coerceIn(0L, (durationMs - 1L).coerceAtLeast(0L))
        playerManager.seekTo(target)
        speak("$spokenWhere, ${AccessibilityHelper.formatTimeSpoken(target)}.")
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("card_workspace_listening"),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Listening",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = if (pcm.isEmpty()) {
                    "Open a recording first. Everything here only moves the playhead; nothing in the file changes."
                } else {
                    "Everything here only moves the playhead. Nothing in the file is cut or changed. " +
                        if (mapBusy) "Finding the quiet places now." else "The quiet places are ready."
                },
                style = MaterialTheme.typography.bodySmall
            )

            // 1. Skip dead air
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Switch(
                    checked = skipDeadAir,
                    onCheckedChange = { on ->
                        skipDeadAir = on
                        StudioPreferences.saveSkipDeadAir(context, on)
                        speak(if (on) "Skip dead air on. Quiet stretches are jumped over while it plays." else "Skip dead air off.")
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("switch_listening_skip_dead_air")
                        .semantics(mergeDescendants = true) {
                            role = Role.Switch
                            stateDescription = if (skipDeadAir) "On" else "Off"
                            contentDescription = "Skip dead air while playing"
                        }
                )
                Text(
                    text = "Skip dead air while playing",
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            AccessibleEffectSlider(
                title = "Shortest pause to skip",
                value = shortestPauseMs.toFloat(),
                onValueChange = {
                    shortestPauseMs = it.toLong()
                    StudioPreferences.saveSkipDeadAirPauseMs(context, shortestPauseMs)
                },
                valueRange = 200f..3000f,
                step = 100f,
                displayValue = AccessibilityHelper.formatTimeSpoken(shortestPauseMs),
                spokenDescription = "Shortest pause to skip, ${AccessibilityHelper.formatTimeSpoken(shortestPauseMs)}",
                testTag = "slider_listening_shortest_pause"
            )

            // 2. Replay the last ten seconds
            Button(
                onClick = {
                    val target = (positionMs - 10000L).coerceAtLeast(0L)
                    playerManager.seekTo(target)
                    speak("Back ten seconds, to ${AccessibilityHelper.formatTimeSpoken(target)}.")
                },
                enabled = pcm.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("btn_listening_replay_ten")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Replay the last ten seconds"
                    }
            ) {
                Text("Replay the last ten seconds", fontWeight = FontWeight.Bold)
            }

            // 3. Jump back to the last pause
            OutlinedButton(
                onClick = {
                    val map = quietMap
                    if (map == null) {
                        speak("The quiet places are still being found.")
                    } else {
                        val start = map.previousQuietStart(map.samplesOf(positionMs))
                        if (start == null) {
                            speak("There is no pause before this point.")
                        } else {
                            goTo(map.msOf(start), "Back to the last pause")
                        }
                    }
                },
                enabled = pcm.isNotEmpty() && !mapBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("btn_listening_last_pause")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Jump back to the last pause"
                    }
            ) {
                Text("Jump back to the last pause", fontWeight = FontWeight.Bold)
            }

            // 4. Compare two places inside this file
            Text(
                text = "Compare two places",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = when {
                    pointAMs >= 0L && pointBMs >= 0L ->
                        "A at ${AccessibilityHelper.formatTimeSpoken(pointAMs)}, B at ${AccessibilityHelper.formatTimeSpoken(pointBMs)}."
                    pointAMs >= 0L -> "A at ${AccessibilityHelper.formatTimeSpoken(pointAMs)}. Set B where you want to compare."
                    pointBMs >= 0L -> "B at ${AccessibilityHelper.formatTimeSpoken(pointBMs)}. Set A where you want to compare."
                    else -> "Play to a place and set A, play to another and set B, then hear either one."
                },
                style = MaterialTheme.typography.bodySmall
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        pointAMs = positionMs
                        speak("Point A set at ${AccessibilityHelper.formatTimeSpoken(positionMs)}.")
                    },
                    enabled = pcm.isNotEmpty(),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .testTag("btn_listening_set_a")
                ) { Text("Set A here", fontWeight = FontWeight.SemiBold) }
                OutlinedButton(
                    onClick = {
                        pointBMs = positionMs
                        speak("Point B set at ${AccessibilityHelper.formatTimeSpoken(positionMs)}.")
                    },
                    enabled = pcm.isNotEmpty(),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .testTag("btn_listening_set_b")
                ) { Text("Set B here", fontWeight = FontWeight.SemiBold) }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        val at = pointAMs
                        if (at < 0L) {
                            speak("Point A is not set yet.")
                        } else {
                            playerManager.play(startFromMs = at, endLimitMs = (at + 4000L).coerceAtMost(durationMs))
                            speak("Hearing A from ${AccessibilityHelper.formatTimeSpoken(at)}.")
                        }
                    },
                    enabled = pcm.isNotEmpty() && pointAMs >= 0L,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .testTag("btn_listening_hear_a")
                ) { Text("Hear A", fontWeight = FontWeight.Bold) }
                Button(
                    onClick = {
                        val at = pointBMs
                        if (at < 0L) {
                            speak("Point B is not set yet.")
                        } else {
                            playerManager.play(startFromMs = at, endLimitMs = (at + 4000L).coerceAtMost(durationMs))
                            speak("Hearing B from ${AccessibilityHelper.formatTimeSpoken(at)}.")
                        }
                    },
                    enabled = pcm.isNotEmpty() && pointBMs >= 0L,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .testTag("btn_listening_hear_b")
                ) { Text("Hear B", fontWeight = FontWeight.Bold) }
            }

            // 5. Cue markers: rename, and hear three seconds around each one
            Text(
                text = "Cue markers",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.semantics { heading() }
            )
            if (cuePoints.isEmpty()) {
                Text(
                    text = "No cue markers yet. Drop one from Cue Points and Bookmarks, or with Mark this moment while recording.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            cuePoints.forEachIndexed { index, cue ->
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "${cue.name}, at ${AccessibilityHelper.formatTimeSpoken(cue.positionMs)}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val start = (cue.positionMs - 3000L).coerceAtLeast(0L)
                                playerManager.seekTo(start)
                                playerManager.play(
                                    startFromMs = start,
                                    endLimitMs = (cue.positionMs + 3000L).coerceAtMost(durationMs)
                                )
                                speak("Three seconds around ${cue.name}.")
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_listening_hear_cue_$index")
                        ) { Text("Hear 3 seconds", fontWeight = FontWeight.SemiBold) }
                        OutlinedButton(
                            onClick = { renamingCue = cue },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_listening_rename_cue_$index")
                        ) { Text("Rename", fontWeight = FontWeight.SemiBold) }
                    }
                }
            }

            // 6. Where the listening left off
            if (savedPositionMs > 0L && savedPositionMs < durationMs - 1000L) {
                OutlinedButton(
                    onClick = { goTo(savedPositionMs, "Back where you left off") },
                    enabled = pcm.isNotEmpty(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("btn_listening_resume_position")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Resume listening at ${AccessibilityHelper.formatTimeSpoken(savedPositionMs)}"
                        }
                ) {
                    Text(
                        "Resume at ${AccessibilityHelper.formatTimeSpoken(savedPositionMs)}",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    renamingCue?.let { cue ->
        ListeningCueRenameDialog(
            original = cue,
            onSave = { newName ->
                val clean = newName.trim().ifBlank { cue.name }
                onUpdateCuePoints(cuePoints.map { existing -> if (existing.id == cue.id) existing.copy(name = clean) else existing })
                renamingCue = null
                speak("Marker renamed to $clean.")
            },
            onDismiss = { renamingCue = null }
        )
    }
}

/** Renames one cue marker. The name is what TalkBack says, so it can be anything he will recognise. */
@Composable
private fun ListeningCueRenameDialog(
    original: CuePoint,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val view = LocalView.current
    var text by remember { mutableStateOf(original.name) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename marker", fontWeight = FontWeight.Black) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "It sits at ${AccessibilityHelper.formatTimeSpoken(original.positionMs)}.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Marker name") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("field_listening_cue_name")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(text) },
                modifier = Modifier.semantics {
                    role = Role.Button
                    contentDescription = "Save the marker name"
                }
            ) { Text("Save") }
        },
        dismissButton = {
            OutlinedButton(
                onClick = {
                    AccessibilityHelper.announceAction(view, "Marker name unchanged")
                    onDismiss()
                },
                modifier = Modifier.semantics {
                    role = Role.Button
                    contentDescription = "Close without renaming"
                }
            ) { Text("Cancel") }
        }
    )
}
