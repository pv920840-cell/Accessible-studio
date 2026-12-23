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
 * A backing track that plays while you record over it.
 *
 * Choose a piece of music, press play, and start recording: the music goes to the headphones and the
 * microphone records you over the top. Nothing is mixed here; the take and the music are separate
 * until you blend them with Voice Over or Mix.
 */
@Composable
fun BackingTrackPanel(
    trackTitle: String,
    isPlaying: Boolean,
    onChoose: () -> Unit,
    onPlay: () -> Unit,
    onStop: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("card_backing_track"),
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
                text = "Backing track",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = if (trackTitle.isBlank()) {
                    "Choose a piece of music, press play, then record over it. Use headphones."
                } else {
                    "Ready: " + trackTitle + ". Press play, then start recording."
                },
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("txt_backing_track")
            )
            OutlinedButton(
                onClick = { onChoose() },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_backing_choose")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Choose a backing track"
                    }
            ) { Text("Choose a Backing Track", fontWeight = FontWeight.Bold) }
            Button(
                onClick = { onPlay() },
                enabled = trackTitle.isNotBlank() && !isPlaying,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_backing_play")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Play the backing track"
                    }
            ) { Text("Play the Backing Track", fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = { onStop() },
                enabled = isPlaying,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_backing_stop")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Stop the backing track"
                    }
            ) { Text("Stop the Backing Track", fontWeight = FontWeight.Bold) }
        }
    }
}
