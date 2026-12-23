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
 * Two repairs that a person who cannot see the spectrum still needs.
 *
 * Reduce the Room shortens the tail after each word, which is what a bare room leaves behind.
 * What Is Ringing looks for the one frequency standing above everything else, a hum or a whine, and
 * says it in words; then the same frequency can be cut without ever drawing a curve.
 */
@Composable
fun RoomAndRingPanel(
    ringSummary: String,
    canCutRing: Boolean,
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
                text = "Reduce the Room takes the echo off the end of each word. What Is Ringing " +
                    "finds a hum or a whine and tells you the frequency.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("txt_room_and_ring_note")
            )
            Button(
                onClick = { onReduceRoom() },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_reduce_room")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Reduce the room, taking the echo off the end of each word"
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
