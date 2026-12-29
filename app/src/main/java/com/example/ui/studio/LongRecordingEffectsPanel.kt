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
import com.example.ui.components.AccessibleEffectSlider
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
 * Each effect is set with a real slider, the same one the rest of the app uses, so TalkBack reads
 * its name and value and the up and down swipe changes it. A button applies it to the whole
 * recording. Every change says what it did, because nothing here can be seen.
 * All of them run a chunk at a time over the work file, so an hour costs the same memory as a
 * minute.
 */
@Composable
fun LongRecordingEffectsPanel(
    gainDb: Float,
    onGainSet: (Float) -> Unit,
    onApplyGain: () -> Unit,
    hasRange: Boolean,
    onFadeIn: () -> Unit,
    onFadeOut: () -> Unit,
    onNormalize: () -> Unit,
    bassDb: Float,
    onBassSet: (Float) -> Unit,
    midDb: Float,
    onMidSet: (Float) -> Unit,
    trebleDb: Float,
    onTrebleSet: (Float) -> Unit,
    onApplyTone: () -> Unit,
    onCompress: () -> Unit,
    roomPercent: Int,
    onRoomSet: (Int) -> Unit,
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
                text = "Set a value with the slider, then apply it. Each one works on the whole " +
                    "recording, however long it is.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("txt_long_effects_note")
            )

            Text(
                text = "Volume: " + spokenDb(gainDb),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag("txt_long_volume")
            )
            AccessibleEffectSlider(
                title = "Volume",
                value = gainDb,
                onValueChange = { onGainSet(it) },
                valueRange = -12f..12f,
                step = 1f,
                displayValue = spokenDb(gainDb),
                spokenDescription = "Volume for the whole recording",
                testTag = "slider_long_volume"
            )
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
            AccessibleEffectSlider(
                title = "Bass",
                value = bassDb,
                onValueChange = { onBassSet(it) },
                valueRange = -12f..12f,
                step = 1f,
                displayValue = spokenDb(bassDb),
                spokenDescription = "Bass for the whole recording",
                testTag = "slider_long_bass"
            )
            AccessibleEffectSlider(
                title = "Middle",
                value = midDb,
                onValueChange = { onMidSet(it) },
                valueRange = -12f..12f,
                step = 1f,
                displayValue = spokenDb(midDb),
                spokenDescription = "Middle for the whole recording",
                testTag = "slider_long_middle"
            )
            AccessibleEffectSlider(
                title = "Treble",
                value = trebleDb,
                onValueChange = { onTrebleSet(it) },
                valueRange = -12f..12f,
                step = 1f,
                displayValue = spokenDb(trebleDb),
                spokenDescription = "Treble for the whole recording",
                testTag = "slider_long_treble"
            )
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
            AccessibleEffectSlider(
                title = "Room",
                value = roomPercent.toFloat(),
                onValueChange = { onRoomSet(it.toInt()) },
                valueRange = 0f..60f,
                step = 5f,
                displayValue = "Room, " + roomPercent + " percent",
                spokenDescription = "Room added to the whole recording",
                testTag = "slider_long_room"
            )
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
