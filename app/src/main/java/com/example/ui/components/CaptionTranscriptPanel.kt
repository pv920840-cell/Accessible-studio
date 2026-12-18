package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.accessibility.AccessibilityHelper
import com.example.ui.studio.parseSrtOrVttSubtitles
import com.example.video.CaptionTranscript
import com.example.video.SubtitleCue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The caption text as an editable transcript.
 *
 * Every row states which kind of cut it will do before he presses anything: a caption with measured
 * word times can lose one word, and every other caption loses its whole time range. Import and export
 * are named files, not a waveform or a timeline.
 */
@Composable
fun CaptionTranscriptPanel(
    cues: List<SubtitleCue>,
    isWorking: Boolean,
    exportFileName: String,
    onCutCaption: (Int) -> Unit,
    onCutWord: (Int, Int) -> Unit,
    onUpdateCues: (List<SubtitleCue>) -> Unit
) {
    val view = LocalView.current
    val context = LocalContext.current
    var wordsOpenFor by remember { mutableIntStateOf(-1) }
    var editingIndex by remember { mutableIntStateOf(-1) }
    var editingText by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf("") }

    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val raw = runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
        }.getOrElse { "" }
        val parsed = parseSrtOrVttSubtitles(raw)
        if (parsed.isEmpty()) {
            notice = "That file had no readable timed captions. Nothing changed."
        } else {
            onUpdateCues(parsed)
            notice = "Imported ${parsed.size} captions from the file. The old caption list was replaced."
        }
        AccessibilityHelper.announceAction(view, notice)
    }

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/x-subrip")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = CaptionTranscript.toSrt(cues)
        val written = runCatching {
            context.contentResolver.openOutputStream(uri)?.use { out -> out.write(text.toByteArray()) } != null
        }.getOrDefault(false)
        notice = if (written) {
            "Captions exported as ${cues.size} subtitles in an SRT file."
        } else {
            "The captions could not be written to that file. Nothing changed."
        }
        AccessibilityHelper.announceAction(view, notice)
    }

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Transcript editing", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
        Text(
            CaptionTranscript.summary(cues),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            "Cutting a caption also cuts that part out of the video when you export. A word cut uses the " +
                "word's own measured times. Nothing here is a guess.",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = {
                    importer.launch(arrayOf("text/*", "application/x-subrip", "application/octet-stream"))
                },
                enabled = !isWorking,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_import_transcript_srt")
            ) { Text("Import SRT or VTT", fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = { exporter.launch(exportFileName) },
                enabled = !isWorking && cues.isNotEmpty(),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_export_transcript_srt")
            ) { Text("Export captions as SRT", fontWeight = FontWeight.Bold) }
        }
        if (notice.isNotBlank()) {
            Text(notice, style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth())
        }

        cues.forEachIndexed { index, cue ->
            val range = CaptionTranscript.captionRange(cue)
            val span = "${AccessibilityHelper.formatTimeSpoken(range.first)} to ${AccessibilityHelper.formatTimeSpoken(range.second)}"
            val hasWords = cue.wordTimings.isNotEmpty()
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                Text(
                    "Caption ${index + 1}, $span. ${cue.text}",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    if (hasWords) {
                        "This caption has ${cue.wordTimings.size} measured words. Cutting it removes $span; one word can be cut on its own."
                    } else {
                        "No measured word times here. Cutting this caption removes $span from the video."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { onCutCaption(index) },
                        enabled = !isWorking,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_transcript_cut_$index")
                    ) { Text(if (hasWords) "Cut whole caption" else "Cut caption", fontWeight = FontWeight.Bold) }
                    OutlinedButton(
                        onClick = {
                            editingIndex = if (editingIndex == index) -1 else index
                            editingText = cue.text
                            AccessibilityHelper.announceAction(view, "Editing caption ${index + 1}, ${cue.text}")
                        },
                        enabled = !isWorking,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_transcript_edit_$index")
                    ) { Text("Edit words", fontWeight = FontWeight.Bold) }
                }
                if (hasWords) {
                    OutlinedButton(
                        onClick = { wordsOpenFor = if (wordsOpenFor == index) -1 else index },
                        enabled = !isWorking,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_transcript_words_$index")
                    ) {
                        Text(
                            if (wordsOpenFor == index) "Hide the words of caption ${index + 1}"
                            else "Choose one word of caption ${index + 1} to cut",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                if (hasWords && wordsOpenFor == index) {
                    cue.wordTimings.forEachIndexed { wordIndex, word ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth().padding(start = 8.dp)
                        ) {
                            Text(
                                "Word ${wordIndex + 1}, ${word.text}, at ${AccessibilityHelper.formatTimeSpoken(word.startMs)}",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = { onCutWord(index, wordIndex) },
                                enabled = !isWorking,
                                modifier = Modifier.heightIn(min = 48.dp).testTag("btn_transcript_cut_word_${index}_$wordIndex")
                            ) { Text("Cut word", fontWeight = FontWeight.Bold) }
                        }
                    }
                }
                if (editingIndex == index) {
                    OutlinedTextField(
                        value = editingText,
                        onValueChange = { editingText = it },
                        label = { Text("Words of caption ${index + 1}") },
                        modifier = Modifier.fillMaxWidth().testTag("input_transcript_text_$index")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                val cleaned = editingText.trim()
                                if (cleaned.isBlank()) {
                                    AccessibilityHelper.announceAction(view, "A caption needs words. Nothing changed.")
                                } else {
                                    val next = cues.toMutableList()
                                    next[index] = cue.copy(text = cleaned)
                                    onUpdateCues(next)
                                    editingIndex = -1
                                    AccessibilityHelper.announceAction(view, "Caption ${index + 1} now reads $cleaned")
                                }
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_transcript_save_$index")
                        ) { Text("Save words", fontWeight = FontWeight.Bold) }
                        OutlinedButton(
                            onClick = { editingIndex = -1 },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_transcript_cancel_$index")
                        ) { Text("Cancel", fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
    }
}
