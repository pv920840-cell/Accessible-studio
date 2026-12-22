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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.unit.sp
import com.example.accessibility.AccessibilityHelper
import com.example.accessibility.EffectProgress
import com.example.audio.PodcastCleaner
import com.example.audio.PodcastStrength

/**
 * Podcast Clean, on its own card in Audio Repair.
 *
 * It is the same cleaner that lives inside Adaptive Noise Reduction, with the same three strengths
 * and the same words, so nothing about how it sounds has changed: it learns the fan from the
 * quietest parts of the recording, turns the noise down, and never fades a voice in and out.
 */
@Composable
fun PodcastCleanPanel(
    sampleRate: Int,
    onApply: (announcement: String, transform: (ShortArray, Int) -> ShortArray) -> Unit,
    onTogglePreview: (key: String, label: String, transform: (ShortArray) -> ShortArray) -> Unit,
    activePreviewKey: String?
) {
    val context = LocalContext.current
    val view = LocalView.current
    var strength by remember { mutableStateOf(PodcastStrength.MEDIUM) }
    var running by remember { mutableStateOf(false) }

    fun say(message: String) = AccessibilityHelper.announceAction(view, context, message)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("card_fx_podcast_clean"),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Podcast Clean",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = "Podcast Clean learns the fan from the quietest parts and turns the noise down, " +
                    "and it never fades a voice in and out.",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("txt_fx_podcast_clean_note")
            )
            Text(
                text = "Strength",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            for (option in PodcastStrength.values()) {
                val chosen = option == strength
                if (chosen) {
                    Button(
                        enabled = !running,
                        onClick = {
                            strength = option
                            say(option.label + ". " + option.summary)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_fx_podcast_clean_" + option.name.lowercase())
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = option.label + ", chosen. " + option.summary
                            }
                    ) {
                        Text(option.label + ", chosen", fontWeight = FontWeight.Bold)
                    }
                } else {
                    OutlinedButton(
                        enabled = !running,
                        onClick = {
                            strength = option
                            say(option.label + ". " + option.summary)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_fx_podcast_clean_" + option.name.lowercase())
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = option.label + ". " + option.summary
                            }
                    ) {
                        Text(option.label, fontWeight = FontWeight.Bold)
                    }
                }
            }
            PreviewEffectButton(
                activePreviewKey == "podcast_clean",
                "Podcast Clean",
                "btn_fx_preview_podcast_clean"
            ) {
                onTogglePreview("podcast_clean", "Podcast Clean") { src ->
                    PodcastCleaner.processOffline(src, sampleRate, strength) ?: src
                }
            }
            Button(
                enabled = !running,
                onClick = {
                    if (!running) {
                        running = true
                        onApply("Applied Podcast Clean") { src, sr ->
                            try {
                                val cleaned = PodcastCleaner.processOffline(src, sr, strength)
                                if (cleaned == null) {
                                    say("Podcast Clean could not run on this selection, so nothing was changed.")
                                    src
                                } else {
                                    EffectProgress.report(100)
                                    cleaned
                                }
                            } finally {
                                running = false
                            }
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_fx_apply_podcast_clean")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Apply Podcast Clean at " + strength.label + " strength"
                    }
            ) {
                Text(
                    if (running) "Working" else "Apply Podcast Clean",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }
        }
    }
}
