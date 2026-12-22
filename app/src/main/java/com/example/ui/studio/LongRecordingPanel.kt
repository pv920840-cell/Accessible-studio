package com.example.ui.studio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * The card that appears when a recording is long.
 *
 * A long recording is not held in memory, so the ordinary editing tools cannot work on it yet.
 * This card offers the edits that are just as good on a file: mark a stretch, keep it, delete it,
 * silence it, put a pause in, split in two, and save. Every one of them copies the recording a
 * piece at a time, so an hour costs the same memory as a minute.
 *
 * Nothing here needs a waveform, so the whole card works with the screen reader alone.
 */
@Composable
fun LongRecordingPanel(
    hasRange: Boolean,
    rangeText: String,
    onMarkStart: () -> Unit,
    onMarkEnd: () -> Unit,
    onClearMark: () -> Unit,
    onTrim: () -> Unit,
    onDeleteRange: () -> Unit,
    onMuteRange: () -> Unit,
    onInsertSilence: () -> Unit,
    onSplitAtPlayhead: () -> Unit,
    onSave: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("card_long_recording"),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Long recording",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = "This recording is long, so it is not held in memory. These edits work on it " +
                    "at any length. The other effects are coming for long recordings.",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("txt_long_recording_note")
            )
            Text(
                text = rangeText,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("txt_long_recording_range")
            )
            OutlinedButton(
                onClick = { onMarkStart() },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_long_mark_start")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Mark the start of the range at the playhead"
                    }
            ) { Text("Mark the Start at the Playhead", fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = { onMarkEnd() },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_long_mark_end")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Mark the end of the range at the playhead"
                    }
            ) { Text("Mark the End at the Playhead", fontWeight = FontWeight.Bold) }
            if (hasRange) {
                Button(
                    onClick = { onTrim() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_long_trim")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Keep only the marked range and throw the rest away"
                        }
                ) { Text("Keep Only the Marked Range", fontWeight = FontWeight.Bold) }
                OutlinedButton(
                    onClick = { onDeleteRange() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_long_delete")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Delete the marked range and join the two sides"
                        }
                ) { Text("Delete the Marked Range", fontWeight = FontWeight.Bold) }
                OutlinedButton(
                    onClick = { onMuteRange() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_long_mute")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Silence the marked range and keep its length"
                        }
                ) { Text("Silence the Marked Range", fontWeight = FontWeight.Bold) }
                OutlinedButton(
                    onClick = { onClearMark() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_long_clear_mark")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Clear the marked range"
                        }
                ) { Text("Clear the Marked Range", fontWeight = FontWeight.Bold) }
            } else {
                Text(
                    text = "Mark a start and an end at the playhead, and keep, delete and silence appear.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("txt_long_recording_need_range")
                )
            }
            OutlinedButton(
                onClick = { onInsertSilence() },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_long_insert_silence")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Insert one second of silence at the playhead"
                    }
            ) { Text("Insert 1 Second of Silence at the Playhead", fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = { onSplitAtPlayhead() },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_long_split")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Split at the playhead into two saved files"
                    }
            ) { Text("Split at the Playhead Into Two Files", fontWeight = FontWeight.Bold) }
            Button(
                onClick = { onSave() },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_long_save")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Save the recording as a WAV file"
                    }
            ) { Text("Save as WAV", fontWeight = FontWeight.Bold) }
        }
    }
}
