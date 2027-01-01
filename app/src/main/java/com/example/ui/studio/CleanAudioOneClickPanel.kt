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
 * The five steps of the tutorial in one press.
 *
 * The card says what the press will do before it is pressed, so nobody has to try it to find out.
 * It sits beside Make It Broadcast Ready and does not replace it: this one is the five steps and
 * stops, while Broadcast Ready also repairs, finds the fan's tones, shapes the tone, de-esses and
 * sets the loudness.
 */
@Composable
fun CleanAudioOneClickPanel(onRun: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("card_clean_audio_one_click"),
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
                text = "Clean audio in one click",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = "One press sets the peaks to minus 0.3 dBFS, takes the noise out with a profile " +
                    "learned from the first thirty seconds, rolls off everything below ninety five hertz, " +
                    "compresses at minus 15 decibels and 2.7 to 1, then sets the peaks to minus 0.3 dBFS " +
                    "again and holds them there. The lift stops at twenty decibels, so a near silent take " +
                    "is not hauled up. It then says what it did. It works on a recording of any length.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("txt_clean_audio_one_click_note")
            )
            Button(
                onClick = { onRun() },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("btn_clean_audio_one_click")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Clean audio in one click"
                    }
            ) { Text("Clean Audio in One Click", fontWeight = FontWeight.Bold) }
        }
    }
}
