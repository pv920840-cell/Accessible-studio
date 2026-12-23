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
 * Takes of the same passage, so the best stretch of each can be used.
 *
 * Keep the recording you are on as a take, record or open the next pass, keep that too, then mark a
 * range and use whichever take sounds best for it. One take, one button, and the marked range is
 * replaced with it.
 */
@Composable
fun TakesPanel(
    takeLabels: List<String>,
    onKeep: () -> Unit,
    onUse: (Int) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("card_takes"),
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
                text = "Takes",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = "Keep the recording you are on as a take, make the next pass, keep that too, " +
                    "then mark a range and use the take you like best for it.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("txt_takes_note")
            )
            Button(
                onClick = { onKeep() },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_keep_take")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Keep this recording as a take"
                    }
            ) { Text("Keep This Recording as a Take", fontWeight = FontWeight.Bold) }
            if (takeLabels.isEmpty()) {
                Text(
                    text = "No takes kept yet.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("txt_takes_empty")
                )
            } else {
                takeLabels.forEachIndexed { index, label ->
                    OutlinedButton(
                        onClick = { onUse(index) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_use_take_" + index)
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Use " + label + " for the marked range"
                            }
                    ) { Text("Use " + label + " for the Marked Range", fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}
