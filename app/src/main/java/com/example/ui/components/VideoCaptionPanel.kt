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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.semantics.role
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.RadioButton
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.accessibility.AccessibilityHelper
import com.example.accessibility.accessibleToggleRow
import com.example.video.SubtitleCue
import com.example.video.CaptionLayout
import com.example.video.CaptionLanguage
import com.example.video.CaptionPlacement
import com.example.video.CaptionStyle
import com.example.video.CaptionTypeSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Automatic captions and their review.
 *
 * A caption he cannot see is only useful if he can check it, so every cue is a row he can hear, read back,
 * edit, move, stretch, shorten or delete. Uncertainty is shown separately from the rendered text.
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
    captionStyle: CaptionStyle = CaptionStyle(),
    captionLanguage: CaptionLanguage = CaptionLanguage.AUTOMATIC,
    onCaptionLanguageChange: (CaptionLanguage) -> Unit = {},
    offlineLanguageSupportStatus: String = "",
    offlineLanguageChecking: Boolean = false,
    onCheckOfflineLanguages: () -> Unit = {},
    onCopyOfflineLanguageSupport: (() -> Unit)? = null,
    frameDimensions: Pair<Int, Int> = 1280 to 720,
    onCaptionStyleChange: (CaptionStyle) -> Unit = {},
    useSystemEngine: Boolean = true,
    systemEngineReady: Boolean = false,
    onToggleUseSystemEngine: (Boolean) -> Unit = {},
    onStopCaptions: () -> Unit = {}
) {
    val view = LocalView.current
    var editingIndex by remember { mutableStateOf(-1) }
    var editingText by remember { mutableStateOf("") }

    val reviewLines by produceState(emptyMap<String, String>(), cues, frameDimensions, captionStyle) {
        value = withContext(Dispatchers.Default) {
            cues.map { it.text }.distinct().associateWith { cueText ->
                CaptionLayout.create(cueText, frameDimensions.first, frameDimensions.second, captionStyle).reviewText()
            }
        }
    }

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
                        "No phone speech engine was found. The app's own model is available for English, but not Hindi."
                    } else if (useSystemEngine) {
                        "On. Hindi captions use the phone's offline Hindi engine if it is installed."
                    } else {
                        "Off. English can use the app's own model. Hindi needs the phone's engine."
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

        CaptionChoices("Spoken language", CaptionLanguage.entries, captionLanguage, { it.label }, enabled = !isWorking && !offlineLanguageChecking) {
            onCaptionLanguageChange(it)
            AccessibilityHelper.announceSelection(view, "Spoken language", it.label)
        }
        if (captionLanguage == CaptionLanguage.AUTOMATIC) {
            Text("Automatic detects the language from the video's sound. For Hindi, it then checks the phone's offline Hindi engine. Choose Hindi to skip detection.",
                style = MaterialTheme.typography.bodySmall)
        } else if (captionLanguage == CaptionLanguage.HINDI) {
            Text("Hindi uses the phone's speech engine only. If offline Hindi is not confirmed, the app does not substitute English captions.",
                style = MaterialTheme.typography.bodySmall)
        }
        OutlinedButton(onClick = onCheckOfflineLanguages, enabled = !isWorking && !offlineLanguageChecking,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_check_offline_caption_languages")) {
            Text(if (offlineLanguageChecking) "Checking offline Hindi and English" else "Check offline Hindi and English")
        }
        if (offlineLanguageSupportStatus.isNotBlank()) {
            Text(offlineLanguageSupportStatus, style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth())
        }
        if (onCopyOfflineLanguageSupport != null) {
            OutlinedButton(onClick = onCopyOfflineLanguageSupport,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_copy_offline_caption_languages")) {
                Text("Copy caption language support result")
            }
        }
        CaptionChoices("Caption placement", CaptionPlacement.entries, captionStyle.placement, { it.label }) {
            onCaptionStyleChange(captionStyle.copy(placement = it))
            AccessibilityHelper.announceSelection(view, "Caption placement", it.label)
        }
        CaptionChoices("Caption text size", CaptionTypeSize.entries, captionStyle.typeSize, { it.label }) {
            onCaptionStyleChange(captionStyle.copy(typeSize = it))
            AccessibilityHelper.announceSelection(view, "Caption text size", it.label)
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
                enabled = !isWorking && !offlineLanguageChecking,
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
                        "${((cue.endMs - cue.startMs) / 1000L).coerceAtLeast(1L)} seconds long",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    reviewLines[cue.text] ?: cue.text,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth().clearAndSetSemantics { text = AnnotatedString(cue.text) }
                )
                if (cue.uncertainWords.isNotEmpty()) Text(
                    "Words to review: ${cue.uncertainWords.joinToString(", ")}",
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

@Composable
private fun <T> CaptionChoices(
    label: String,
    options: Iterable<T>,
    selected: T,
    optionLabel: (T) -> String,
    enabled: Boolean = true,
    onSelect: (T) -> Unit
) {
    Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    Column(Modifier.fillMaxWidth().selectableGroup()) {
        options.forEach { option ->
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .selectable(selected = option == selected, enabled = enabled, role = Role.RadioButton, onClick = { onSelect(option) })
                    .semantics { contentDescription = "$label, ${optionLabel(option)}" },
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = option == selected, onClick = null)
                Text(optionLabel(option), Modifier.padding(start = 8.dp))
            }
        }
    }
}
