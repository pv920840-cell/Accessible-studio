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
import com.example.ui.components.AccessibleEffectSlider
import kotlin.math.roundToInt

/**
 * Two repairs that a person who cannot see the spectrum still needs.
 *
 * Reduce the Room takes a few decibels of room off the gaps between words, and the slider takes more.
 * What Is Ringing looks for the one frequency standing above everything else, a hum or a whine, and
 * says it in words; then the same frequency can be cut without ever drawing a curve.
 */
@Composable
fun RoomAndRingPanel(
    ringSummary: String,
    canCutRing: Boolean,
    roomStrength: Float,
    onRoomStrengthChange: (Float) -> Unit,
    onResetRoomStrength: () -> Unit,
    onReduceRoom: () -> Unit,
    onFindRing: () -> Unit,
    onCutRing: () -> Unit,
    onVocode: () -> Unit,
    onVocodeWithHiss: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("card_room_and_ring"),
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
                text = "Room, ringing and voice",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = "Reduce the Room takes a few decibels of room off the gaps between words. " +
                    "The slider takes more. A heavily reverberant recording needs a proper recording " +
                    "rather than this. What Is Ringing finds a hum or a whine and tells you the frequency.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("txt_room_and_ring_note")
            )
            AccessibleEffectSlider(
                title = "How Much Room to Take Off",
                value = roomStrength * 100f,
                onValueChange = { onRoomStrengthChange((it / 100f).coerceIn(0f, 1f)) },
                valueRange = 0f..100f,
                step = 5f,
                displayValue = "${(roomStrength * 100f).roundToInt()} percent",
                spokenDescription = "Room to take off, ${(roomStrength * 100f).roundToInt()} percent. " +
                    "Higher takes more of the room off the gaps and more of the voice with it.",
                testTag = "slider_room_strength"
            )
            OutlinedButton(
                onClick = { onResetRoomStrength() },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_reset_room_strength")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Reset the room strength to the middle setting"
                    }
            ) { Text("Reset the Room Strength", fontWeight = FontWeight.Bold) }
            Button(
                onClick = { onReduceRoom() },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_reduce_room")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Reduce the room, taking room off the gaps between words"
                    }
            ) { Text("Reduce the Room", fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = { onFindRing() },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_find_ring")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Find the ringing tone and say its frequency"
                    }
            ) { Text("What Is Ringing?", fontWeight = FontWeight.Bold) }
            if (ringSummary.isNotEmpty()) {
                Text(
                    text = ringSummary,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("txt_ring_summary")
                )
            }
            Button(
                onClick = { onVocode() },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_vocode_tone")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Vocode the recording with a steady tone"
                    }
            ) { Text("Vocode This Recording", fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = { onVocodeWithHiss() },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_vocode_hiss")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Vocode the recording with a hiss"
                    }
            ) { Text("Vocode With a Hiss", fontWeight = FontWeight.Bold) }
            if (canCutRing) {
                Button(
                    onClick = { onCutRing() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_cut_ring")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Cut the ringing frequency that was found"
                        }
                ) { Text("Cut That Frequency", fontWeight = FontWeight.Bold) }
            }
        }
    }
}
