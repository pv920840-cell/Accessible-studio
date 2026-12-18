package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.accessibility.AccessibilityHelper
import com.example.accessibility.accessibleChipSemantics
import com.example.audio.SpokenNarration

/**
 * Words he types, spoken by the phone's own engine and placed on the narration track.
 *
 * No download, no network, no account: the voice comes from whatever the phone has installed, and the app
 * says plainly when there is no engine or no voice for the language rather than failing quietly.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VideoVoiceTypingPanel(
    voices: List<SpokenNarration.VoiceChoice>,
    selectedVoice: String?,
    onSelectVoice: (String) -> Unit,
    rate: Float,
    onRateChange: (Float) -> Unit,
    pitch: Float,
    onPitchChange: (Float) -> Unit,
    text: String,
    onTextChange: (String) -> Unit,
    isWorking: Boolean,
    statusText: String,
    onSpeak: () -> Unit,
    onLoadVoices: () -> Unit,
    onPreviewVoice: (String) -> Unit = {},
    onOpenVoiceSettings: () -> Unit = {},
    hindiVoiceCount: Int = 0
) {
    val view = LocalView.current

    SectionToolCard(
        title = "Speak words into a narration",
        subtitle = "Type what should be said and the phone's own voice speaks it onto the narration track, with nothing downloaded",
        isHighContrast = false
    ) {
        OutlinedTextField(
            value = text,
            onValueChange = onTextChange,
            label = { Text("Words to speak") },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("field_voice_typing_text")
        )

        Row2(
            first = {
                Button(
                    onClick = onSpeak,
                    enabled = !isWorking && text.isNotBlank(),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("btn_voice_typing_speak")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = if (isWorking) "Speaking the words, please wait" else "Speak these words onto the narration track"
                        }
                ) {
                    Text(if (isWorking) "Speaking..." else "Speak into narration", fontWeight = FontWeight.Bold)
                }
            },
            second = {
                OutlinedButton(
                    onClick = onLoadVoices,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("btn_voice_typing_refresh")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Refresh the list of voices installed on this phone"
                        }
                ) {
                    Text("Refresh voices", fontWeight = FontWeight.Bold)
                }
            }
        )

        if (statusText.isNotBlank()) {
            Text(statusText, style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth())
        }

        if (voices.isEmpty()) {
            Text(
                "No voices listed yet. Refresh voices to see what this phone has.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            Text(
                "Voice, ${voices.size} installed on this phone:",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                "Each voice can be heard before it is chosen. Pick one, hear it, then speak your words with it.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.fillMaxWidth()
            )
            if (hindiVoiceCount == 0 && voices.isNotEmpty()) {
                Text(
                    "There is no Hindi voice on this phone. Open the phone's text to speech settings and install a Hindi voice, then press Refresh voices.",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("text_no_hindi_voice")
                )
                OutlinedButton(
                    onClick = onOpenVoiceSettings,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("btn_open_tts_settings")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Open the phone's text to speech settings to install a Hindi voice"
                        }
                ) {
                    Text("Open phone speech settings", fontWeight = FontWeight.Bold)
                }
            } else if (hindiVoiceCount > 0) {
                Text(
                    "$hindiVoiceCount Hindi " + (if (hindiVoiceCount == 1) "voice" else "voices") + " on this phone.",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                voices.forEach { voice ->
                    val selected = selectedVoice == voice.name
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selected,
                            onClick = {
                                onSelectVoice(voice.name)
                                AccessibilityHelper.announceSelection(view, "Voice", voice.label)
                            },
                            label = { Text(voice.label, fontWeight = FontWeight.Bold) },
                            modifier = Modifier
                                .weight(1f)
                                .accessibleChipSemantics("Voice ${voice.label}", selected)
                        )
                        OutlinedButton(
                            onClick = { onPreviewVoice(voice.name) },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("btn_hear_voice_${voice.name}")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Hear ${voice.label}"
                                }
                        ) {
                            Text("Hear")
                        }
                    }
                }
            }
        }

        AccessibleEffectSlider(
            title = "Speaking rate",
            value = rate.coerceIn(0.5f, 2.0f),
            onValueChange = { onRateChange(it.coerceIn(0.5f, 2.0f)) },
            valueRange = 0.5f..2.0f,
            step = 0.05f,
            displayValue = "${"%.2f".format(rate.coerceIn(0.5f, 2.0f))}x",
            spokenDescription = "Speaking rate ${"%.2f".format(rate.coerceIn(0.5f, 2.0f))} times normal",
            testTag = "slider_voice_typing_rate"
        )

        AccessibleEffectSlider(
            title = "Voice pitch",
            value = pitch.coerceIn(0.5f, 2.0f),
            onValueChange = { onPitchChange(it.coerceIn(0.5f, 2.0f)) },
            valueRange = 0.5f..2.0f,
            step = 0.05f,
            displayValue = "${"%.2f".format(pitch.coerceIn(0.5f, 2.0f))}x",
            spokenDescription = "Voice pitch ${"%.2f".format(pitch.coerceIn(0.5f, 2.0f))} times normal",
            testTag = "slider_voice_typing_pitch"
        )
    }
}

@Composable
private fun Row2(first: @Composable () -> Unit, second: @Composable () -> Unit) {
    androidx.compose.foundation.layout.Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        androidx.compose.foundation.layout.Box(modifier = Modifier.weight(1f)) { first() }
        androidx.compose.foundation.layout.Box(modifier = Modifier.weight(1f)) { second() }
    }
}
