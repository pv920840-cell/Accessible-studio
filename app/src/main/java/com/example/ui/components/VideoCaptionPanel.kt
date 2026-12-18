package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.accessibility.AccessibilityHelper
import com.example.accessibility.accessibleToggleRow
import com.example.video.SubtitleCue

/**
 * Automatic captions and their review.
 *
 * A caption he cannot see is only useful if he can check it, so every cue is a row he can hear, read back,
 * edit, move, stretch, shorten or delete, and words the model was unsure of arrive in square brackets so a
 * word by word swipe lands on exactly those.
 */
@Composable
fun VideoCaptionPanel(
    cues: List<SubtitleCue>,
    modelReady: Boolean,
    isWorking: Boolean,
    statusText: String,
    onMakeCaptions: () -> Unit,
    onPrepareModel: () -> Unit,
    onUpdateCues: (List<SubtitleCue>) -> Unit,
    onPlayFrom: (Long) -> Unit,
    currentPositionMs: Long,
    useSystemEngine: Boolean = true,
    systemEngineReady: Boolean = false,
    onToggleUseSystemEngine: (Boolean) -> Unit = {},
    onStopCaptions: () -> Unit = {}
) {
    val view = LocalView.current
    var editingIndex by remember { mutableStateOf(-1) }
    var editingText by remember { mutableStateOf("") }

    SectionToolCard(
        title = "Automatic captions",
        subtitle = "Makes captions from the video's own sound, on the phone, then lets you check every one of them",
        isHighContrast = false
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .accessibleToggleRow(view, "Use the phone's own speech engine", useSystemEngine) {
                    onToggleUseSystemEngine(it)
                },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Use the phone's own speech engine", fontWeight = FontWeight.Bold)
                Text(
                    text = if (!systemEngineReady) {
                        "This phone has no on-device speech engine, so the app's own model is used."
                    } else if (useSystemEngine) {
                        "On. Captions ask the phone first, then fall back to the app's own model."
                    } else {
                        "Off. Captions use the app's own model."
                    },
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Switch(
                checked = useSystemEngine,
                onCheckedChange = { onToggleUseSystemEngine(it) },
                modifier = Modifier
                    .testTag("switch_use_system_caption_engine")
                    .semantics {
                        contentDescription = "Use the phone's own speech engine"
                        stateDescription = if (useSystemEngine) "On" else "Off"
                    }
            )
        }

        if (isWorking) {
            OutlinedButton(
                onClick = onStopCaptions,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("btn_stop_captions")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Stop captions. The app stays responsive while captions run."
                    }
            ) {
                Text("Stop captions", fontWeight = FontWeight.Bold)
            }
        }

        if (!modelReady) {
            Button(
                onClick = onPrepareModel,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("btn_download_caption_model")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Prepare the speech model, one time, from inside the app"
                    }
            ) {
                Text("Prepare captions, one time", fontWeight = FontWeight.Bold)
            }
        } else {
            Button(
                onClick = onMakeCaptions,
                enabled = !isWorking,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("btn_make_captions")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = if (isWorking) "Making captions, please wait" else "Make captions from the video's sound"
                    }
            ) {
                Text(if (isWorking) "Working..." else "Make captions", fontWeight = FontWeight.Bold)
            }
        }

        if (statusText.isNotBlank()) {
            Text(statusText, style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth())
        }

        if (cues.isEmpty()) {
            Text(
                "No captions yet.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            Text(
                "${cues.size} captions, from ${AccessibilityHelper.formatTimeSpoken(cues.first().startMs)} to ${AccessibilityHelper.formatTimeSpoken(cues.last().endMs)}.",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.fillMaxWidth()
            )
        }

        cues.forEachIndexed { index, cue ->
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text(
                    "Caption ${index + 1}, at ${AccessibilityHelper.formatTimeSpoken(cue.startMs)}, " +
                        "${((cue.endMs - cue.startMs) / 1000L).coerceAtLeast(1L)} seconds long: ${cue.text}" +
                        (if (cue.uncertainWords.isNotEmpty()) {
                            ". One word was unsure: ${cue.uncertainWords.joinToString(", ")}"
                        } else {
                            ""
                        }),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    SmallCaptionButton("Play", "Play the video from caption ${index + 1}", "btn_caption_play_$index") {
                        onPlayFrom(cue.startMs)
                    }
                    SmallCaptionButton("Speak", "Read caption ${index + 1} aloud", "btn_caption_speak_$index") {
                        AccessibilityHelper.announceAction(view, cue.text)
                    }
                    SmallCaptionButton("Edit", "Edit the words of caption ${index + 1}", "btn_caption_edit_$index") {
                        editingIndex = if (editingIndex == index) -1 else index
                        editingText = cue.text
                        AccessibilityHelper.announceAction(view, "Editing caption ${index + 1}, ${cue.text}")
                    }
                    SmallCaptionButton("Delete", "Delete caption ${index + 1}", "btn_caption_delete_$index") {
                        onUpdateCues(cues.filterIndexed { i, _ -> i != index })
                        AccessibilityHelper.announceAction(view, "Caption ${index + 1} deleted")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    SmallCaptionButton("Earlier", "Move caption ${index + 1} earlier", "btn_caption_earlier_$index") {
                        val moved = cues.toMutableList()
                        val start = (cue.startMs - 250L).coerceAtLeast(0L)
                        moved[index] = cue.copy(startMs = start, endMs = maxOf(start + 300L, cue.endMs - 250L))
                        onUpdateCues(moved)
                        AccessibilityHelper.announceAction(view, "Caption ${index + 1} moved to ${AccessibilityHelper.formatTimeSpoken(start)}")
                    }
                    SmallCaptionButton("Later", "Move caption ${index + 1} later", "btn_caption_later_$index") {
                        val moved = cues.toMutableList()
                        val start = cue.startMs + 250L
                        moved[index] = cue.copy(startMs = start, endMs = cue.endMs + 250L)
                        onUpdateCues(moved)
                        AccessibilityHelper.announceAction(view, "Caption ${index + 1} moved to ${AccessibilityHelper.formatTimeSpoken(start)}")
                    }
                    SmallCaptionButton("Longer", "Make caption ${index + 1} longer", "btn_caption_longer_$index") {
                        val moved = cues.toMutableList()
                        moved[index] = cue.copy(endMs = cue.endMs + 500L)
                        onUpdateCues(moved)
                        AccessibilityHelper.announceAction(view, "Caption ${index + 1} is now ${((cue.endMs + 500L - cue.startMs) / 1000L)} seconds long")
                    }
                    SmallCaptionButton("Shorter", "Make caption ${index + 1} shorter", "btn_caption_shorter_$index") {
                        val moved = cues.toMutableList()
                        moved[index] = cue.copy(endMs = maxOf(cue.startMs + 300L, cue.endMs - 500L))
                        onUpdateCues(moved)
                        AccessibilityHelper.announceAction(view, "Caption ${index + 1} is now ${((maxOf(cue.startMs + 300L, cue.endMs - 500L) - cue.startMs) / 1000L)} seconds long")
                    }
                    SmallCaptionButton("Retime", "Move caption ${index + 1} to now playing", "btn_caption_retime_$index") {
                        val moved = cues.toMutableList()
                        val length = (cue.endMs - cue.startMs).coerceAtLeast(300L)
                        moved[index] = cue.copy(startMs = currentPositionMs, endMs = currentPositionMs + length)
                        onUpdateCues(moved)
                        AccessibilityHelper.announceAction(view, "Caption ${index + 1} moved to ${AccessibilityHelper.formatTimeSpoken(currentPositionMs)}")
                    }
                }
                if (editingIndex == index) {
                    OutlinedTextField(
                        value = editingText,
                        onValueChange = { editingText = it },
                        label = { Text("Caption ${index + 1} words") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("field_caption_text_$index")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val moved = cues.toMutableList()
                                moved[index] = cue.copy(text = editingText)
                                onUpdateCues(moved)
                                editingIndex = -1
                                AccessibilityHelper.announceAction(view, "Caption ${index + 1} saved as $editingText")
                            },
                            modifier = Modifier.testTag("btn_caption_save_$index")
                        ) { Text("Save words", fontWeight = FontWeight.Bold) }
                        OutlinedButton(
                            onClick = {
                                editingIndex = -1
                                AccessibilityHelper.announceAction(view, "Edit cancelled, caption ${index + 1} unchanged")
                            },
                            modifier = Modifier.testTag("btn_caption_cancel_$index")
                        ) { Text("Cancel") }
                    }
                }
            }
        }

        if (cues.isNotEmpty()) {
            OutlinedButton(
                onClick = {
                    val newCue = SubtitleCue(
                        startMs = currentPositionMs,
                        endMs = currentPositionMs + 2000L,
                        text = "New caption"
                    )
                    onUpdateCues((cues + newCue).sortedBy { it.startMs })
                    AccessibilityHelper.announceAction(view, "Caption added at ${AccessibilityHelper.formatTimeSpoken(currentPositionMs)}, edit it to write the words")
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("btn_caption_add_at_playhead")
            ) { Text("Add a caption here", fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun SmallCaptionButton(
    label: String,
    description: String,
    tag: String,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier
            .height(44.dp)
            .testTag(tag)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = description
            }
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
    }
}
