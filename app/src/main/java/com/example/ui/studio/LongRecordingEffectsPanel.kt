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
 * Effects that work on a recording of any length.
 *
 * Each effect is set with two buttons, one to turn it down and one to turn it up, and a third to
 * apply it to the whole recording. Every button says what it did, because nothing here can be seen.
 * All of them run a chunk at a time over the work file, so an hour costs the same memory as a
 * minute.
 */
@Composable
fun LongRecordingEffectsPanel(
    gainDb: Float,
    onGainLess: () -> Unit,
    onGainMore: () -> Unit,
    onApplyGain: () -> Unit,
    hasRange: Boolean,
    onFadeIn: () -> Unit,
    onFadeOut: () -> Unit,
    onNormalize: () -> Unit,
    bassDb: Float,
    onBassLess: () -> Unit,
    onBassMore: () -> Unit,
    midDb: Float,
    onMidLess: () -> Unit,
    onMidMore: () -> Unit,
    trebleDb: Float,
    onTrebleLess: () -> Unit,
    onTrebleMore: () -> Unit,
    onApplyTone: () -> Unit,
    onCompress: () -> Unit,
    roomPercent: Int,
    onRoomLess: () -> Unit,
    onRoomMore: () -> Unit,
    onApplyReverb: () -> Unit
) {
    fun spokenDb(value: Float): String = when {
        value > 0f -> "plus " + value.toInt() + " decibels"
        value < 0f -> "minus " + (-value).toInt() + " decibels"
        else -> "no change"
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("card_long_effects"),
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
                text = "Effects on this long recording",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = "Set a value with the two buttons, then apply it. Each one works on the whole " +
                    "recording, however long it is.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("txt_long_effects_note")
            )

            Text(
                text = "Volume: " + spokenDb(gainDb),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag("txt_long_volume")
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onGainLess() },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_long_volume_less")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Volume, one decibel quieter"
                        }
                ) { Text("Quieter", fontWeight = FontWeight.Bold) }
                OutlinedButton(
                    onClick = { onGainMore() },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_long_volume_more")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Volume, one decibel louder"
                        }
                ) { Text("Louder", fontWeight = FontWeight.Bold) }
            }
            Button(
                onClick = { onApplyGain() },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_long_volume_apply")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Apply the volume to the whole recording"
                    }
            ) { Text("Apply the Volume to the Whole Recording", fontWeight = FontWeight.Bold) }

            if (hasRange) {
                OutlinedButton(
                    onClick = { onFadeIn() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_long_fade_in")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Fade in over the marked range"
                        }
                ) { Text("Fade In Over the Marked Range", fontWeight = FontWeight.Bold) }
                OutlinedButton(
                    onClick = { onFadeOut() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_long_fade_out")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Fade out over the marked range"
                        }
                ) { Text("Fade Out Over the Marked Range", fontWeight = FontWeight.Bold) }
            } else {
                Text(
                    text = "Mark a range above, and Fade In and Fade Out appear here.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("txt_long_effects_need_range")
                )
            }

            OutlinedButton(
                onClick = { onNormalize() },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_long_normalize")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Raise the loudest point to just under full volume"
                    }
            ) { Text("Normalize to Full Volume", fontWeight = FontWeight.Bold) }

            Text(
                text = "Tone. Bass: " + spokenDb(bassDb) + ". Middle: " + spokenDb(midDb) +
                    ". Treble: " + spokenDb(trebleDb) + ".",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag("txt_long_tone")
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onBassLess() },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_long_bass_less")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Bass, one decibel quieter"
                        }
                ) { Text("Bass Down", fontWeight = FontWeight.Bold) }
                OutlinedButton(
                    onClick = { onBassMore() },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_long_bass_more")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Bass, one decibel louder"
                        }
                ) { Text("Bass Up", fontWeight = FontWeight.Bold) }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onMidLess() },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_long_mid_less")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Middle, one decibel quieter"
                        }
                ) { Text("Middle Down", fontWeight = FontWeight.Bold) }
                OutlinedButton(
                    onClick = { onMidMore() },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_long_mid_more")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Middle, one decibel louder"
                        }
                ) { Text("Middle Up", fontWeight = FontWeight.Bold) }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onTrebleLess() },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_long_treble_less")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Treble, one decibel quieter"
                        }
                ) { Text("Treble Down", fontWeight = FontWeight.Bold) }
                OutlinedButton(
                    onClick = { onTrebleMore() },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_long_treble_more")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Treble, one decibel louder"
                        }
                ) { Text("Treble Up", fontWeight = FontWeight.Bold) }
            }
            Button(
                onClick = { onApplyTone() },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_long_tone_apply")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Apply the tone controls to the whole recording"
                    }
            ) { Text("Apply the Tone Controls", fontWeight = FontWeight.Bold) }

            OutlinedButton(
                onClick = { onCompress() },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_long_compress")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Even out the loud and quiet parts of the whole recording"
                    }
            ) { Text("Even Out the Loud and Quiet Parts", fontWeight = FontWeight.Bold) }

            Text(
                text = "Room: " + roomPercent + " percent.",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag("txt_long_room")
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onRoomLess() },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_long_room_less")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Less room, five percent quieter"
                        }
                ) { Text("Less Room", fontWeight = FontWeight.Bold) }
                OutlinedButton(
                    onClick = { onRoomMore() },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_long_room_more")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "More room, five percent louder"
                        }
                ) { Text("More Room", fontWeight = FontWeight.Bold) }
            }
            Button(
                onClick = { onApplyReverb() },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_long_room_apply")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Add room to the whole recording"
                    }
            ) { Text("Add the Room to the Whole Recording", fontWeight = FontWeight.Bold) }
        }
    }
}
