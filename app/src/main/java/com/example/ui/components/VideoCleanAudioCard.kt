package com.example.ui.components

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.accessibility.AccessibilityHelper

/**
 * Clean Audio in One Click, on the audio inside a video.
 *
 * The same five steps the audio editor runs, on the finished mix of the video, when the video is
 * exported: the peaks set to minus 0.3 dBFS, the noise taken out with a profile learned from the
 * opening, everything below ninety five hertz rolled off, a compressor at minus 15 decibels and 2.7
 * to 1, then the peaks set again and held at minus 0.3 decibels.
 *
 * There is no switch anywhere: Apply stores it for this project and that is what the export uses,
 * Remove takes it off again. Nothing is audible until the video is exported, because that is when
 * the sound is built. Nothing here changes the length, so the picture and the sound stay together,
 * and the loudness target in Export still wins when it is set, because it runs after this.
 */
@Composable
fun VideoCleanAudioCard(
    applied: Boolean,
    onApply: () -> Unit,
    onRemove: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("card_video_clean_audio"),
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
                text = "One press on the video's own sound when it is exported: the peaks set to minus 0.3 dBFS, " +
                    "the noise taken out with a profile learned from the opening, everything below ninety five " +
                    "hertz rolled off, a compressor at minus 15 decibels and 2.7 to 1, then the peaks set to " +
                    "minus 0.3 dBFS again and held there. The lift stops at twenty decibels. Nothing here cuts " +
                    "or moves the picture, and the loudness target in Export still wins when it is set.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("txt_video_clean_audio_note")
            )
            Text(
                text = if (applied) "Applied. This runs when the video is exported." else "Not applied.",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.testTag("txt_video_clean_audio_state")
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        onApply()
                        AccessibilityHelper.announceAction(
                            view,
                            context,
                            "Clean Audio in One Click applied. The video's sound is cleaned when it is exported."
                        )
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_video_clean_audio_apply")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Apply Clean Audio in One Click to the video's sound"
                        }
                ) { Text("Apply", fontWeight = FontWeight.Bold) }
                if (applied) {
                    OutlinedButton(
                        onClick = {
                            onRemove()
                            AccessibilityHelper.announceAction(
                                view,
                                context,
                                "Clean Audio in One Click removed. The video's sound is left as it is."
                            )
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_video_clean_audio_remove")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Remove Clean Audio in One Click from the video's sound"
                            }
                    ) { Text("Remove", fontWeight = FontWeight.SemiBold) }
                }
            }
        }
    }
}
