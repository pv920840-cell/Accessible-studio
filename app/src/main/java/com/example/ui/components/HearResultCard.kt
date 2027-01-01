package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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

/**
 * Hear the result: the one control a screen that changes the sound needs, and did not have.
 *
 * The transport bar comes with the cutting screens only, so a tool that changed the recording -
 * Quick Normalize, Studio Voice, Clean Audio in One Click, an effect, a trim to a length - could not
 * be heard without leaving the screen and hunting for a player. This is the same Play the transport
 * bar carries, and it is one honest toggle: it plays from where the recording is, a second press
 * stops it, and nothing starts on its own.
 */
@Composable
fun HearResultCard(
    isPlaying: Boolean,
    onPlayPause: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("card_hear_result"),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Hear the result",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = "Press Play to hear what you just did. Play again stops it. It stays on the " +
                    "recording until you undo it, and Save project or Export keeps it.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("txt_hear_result_note")
            )
            Button(
                onClick = {
                    onPlayPause()
                    AccessibilityHelper.announceAction(
                        view,
                        context,
                        if (isPlaying) "Stopped." else "Playing the recording."
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("btn_hear_result_play")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        stateDescription = if (isPlaying) "Playing" else "Stopped"
                        contentDescription = "Play the result, press again to stop"
                    }
            ) { Text("Play", fontWeight = FontWeight.Bold) }
        }
    }
}
