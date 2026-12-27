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
 * One press from an ordinary recording to a finished one.
 *
 * The card says what the press will do before it is pressed, so nobody has to try it to find out.
 */
@Composable
fun BroadcastReadyPanel(onRun: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("card_broadcast_ready"),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Broadcast ready",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = "One press repairs clicks and clips, takes the noise out, sets the level to minus 16 LUFS " +
                    "and stops the peaks going over minus 1 decibel. It then says what it did. " +
                    "It works on a recording of any length. A two or three hour recording takes several " +
                    "minutes and says how far along it is while it runs.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("txt_broadcast_ready_note")
            )
            Button(
                onClick = { onRun() },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("btn_broadcast_ready")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Make it broadcast ready, one press"
                    }
            ) { Text("Make It Broadcast Ready", fontWeight = FontWeight.Bold) }
        }
    }
}
