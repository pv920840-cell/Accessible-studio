package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.unit.sp
import com.example.accessibility.AccessibilityHelper
import com.example.accessibility.accessibleChipSemantics
import com.example.accessibility.accessibleToggleRow
import com.example.audio.AndroidRecordingCapabilityProbe
import com.example.audio.RecordingCapabilityProbe
import com.example.audio.RecordingConfigValidator
import com.example.data.RecordingAudioSource
import com.example.data.RecordingChannelMode
import com.example.data.StudioPreferences
import com.example.data.StudioSettingsState
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecordingSettingsCard(
    settings: StudioSettingsState,
    isHighContrast: Boolean,
    capabilityProbe: RecordingCapabilityProbe = AndroidRecordingCapabilityProbe,
    onUpdateSettings: (StudioSettingsState) -> Unit,
    onResetRecordingDefaults: () -> Unit
) {
    val view = LocalView.current
    val resolved = remember(settings, capabilityProbe) {
        RecordingConfigValidator.resolve(settings, capabilityProbe)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("card_recording_settings"),
        colors = CardDefaults.cardColors(
            containerColor = if (isHighContrast) Color(0xFF141414) else MaterialTheme.colorScheme.surfaceVariant
        ),
        border = BorderStroke(
            if (isHighContrast) 2.dp else 1.dp,
            if (isHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant
        ),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Microphone & Capture Configuration",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Black,
                modifier = Modifier.semantics { heading() }
            )

            // Active Hardware Resolution Status
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.surface
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Resolved Input: ${resolved.sampleRateHz} Hz • ${if (resolved.channelCount >= 2) "Stereo" else "Mono"} • ${resolved.audioSource.label}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.testTag("txt_recording_resolved_status")
                    )
                    if (resolved.fallbackNotes.isNotEmpty()) {
                        resolved.fallbackNotes.forEach { note ->
                            Text(
                                text = "• $note",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Sample Rate Chips
            Text("Sample Rate:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(16000, 22050, 44100, 48000).forEach { sr ->
                    val selected = settings.recordingSampleRateHz == sr
                    FilterChip(
                        selected = selected,
                        onClick = {
                            onUpdateSettings(settings.copy(recordingSampleRateHz = sr))
                            AccessibilityHelper.announceSelection(view, "Recording sample rate", "$sr Hertz")
                        },
                        label = { Text("${sr / 1000.0} kHz", fontWeight = FontWeight.Bold) },
                        modifier = Modifier
                            .testTag("chip_rec_rate_$sr")
                            .accessibleChipSemantics("Recording sample rate $sr Hertz", selected)
                    )
                }
            }

            // Channel Count
            Text("Input Channels:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(1 to "Mono (Recommended)", 2 to "Stereo").forEach { (ch, label) ->
                    val selected = settings.recordingChannelCount == ch
                    FilterChip(
                        selected = selected,
                        onClick = {
                            onUpdateSettings(
                                settings.copy(
                                    recordingChannelMode = if (ch == 2) RecordingChannelMode.STEREO else RecordingChannelMode.MONO
                                )
                            )
                            AccessibilityHelper.announceSelection(view, "Recording channels", label)
                        },
                        label = { Text(label, fontWeight = FontWeight.Bold) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chip_rec_ch_$ch")
                            .accessibleChipSemantics("Recording channel mode $label", selected)
                    )
                }
            }

            // Audio Source
            Text("Audio Input Source:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                RecordingAudioSource.entries.forEach { source ->
                    val selected = settings.recordingAudioSource == source
                    FilterChip(
                        selected = selected,
                        onClick = {
                            onUpdateSettings(settings.copy(recordingAudioSource = source))
                            AccessibilityHelper.announceSelection(view, "Microphone source", source.label)
                        },
                        label = { Text(source.label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                        modifier = Modifier
                            .testTag("chip_rec_source_${source.name.lowercase()}")
                            .accessibleChipSemantics("Microphone source ${source.label}", selected)
                    )
                }
            }

            // Auto-Gain & Input Gain Slider
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .accessibleToggleRow(
                        view = view,
                        label = "Recording Auto-Gain and Anti-Crackle",
                        checked = settings.recordingAutoGainEnabled
                    ) { enabled ->
                        onUpdateSettings(settings.copy(recordingAutoGainEnabled = enabled))
                    },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Auto-Gain & Anti-Crackle",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = settings.recordingAutoGainEnabled,
                    onCheckedChange = { enabled ->
                        onUpdateSettings(settings.copy(recordingAutoGainEnabled = enabled))
                    },
                    modifier = Modifier
                        .testTag("switch_rec_auto_gain")
                        .semantics {
                            stateDescription = if (settings.recordingAutoGainEnabled) "On" else "Off"
                            contentDescription = "Recording Auto-Gain and Anti-Crackle"
                        }
                )
            }

            AccessibleEffectSlider(
                title = "Microphone Input Gain",
                value = settings.recordingInputGain,
                onValueChange = { nextGain ->
                    onUpdateSettings(settings.copy(recordingInputGain = StudioPreferences.normalizeInputGain(nextGain)))
                },
                valueRange = 0.25f..2.0f,
                step = 0.05f,
                displayValue = "${(settings.recordingInputGain * 100).toInt()}%",
                spokenDescription = "Microphone input gain ${(settings.recordingInputGain * 100).toInt()} percent",
                testTag = "slider_rec_input_gain"
            )

            OutlinedButton(
                onClick = {
                    AccessibilityHelper.announceAction(view, "Reset recording settings to default")
                    onResetRecordingDefaults()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_reset_recording_defaults")
                    .semantics {
                        role = Role.Button
                        contentDescription = "Reset recording settings to recommended defaults"
                    },
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.RestartAlt, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Reset Recording Defaults", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun ScrubSpeedSelectionDialog(
    currentSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val view = LocalView.current
    val normalized = StudioPreferences.normalizeScrubSpeed(currentSpeed)
    val options = listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.5f, 2.0f, 3.5f, 5.0f, 8.0f)

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("dialog_settings_scrub_speed"),
        title = {
            Text(
                text = "Rewind / Forward Speed",
                fontWeight = FontWeight.Black,
                modifier = Modifier.semantics { heading() }
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Choose how fast audio plays when holding or toggling rewind and forward scrub.",
                    style = MaterialTheme.typography.bodySmall
                )
                options.forEach { spd ->
                    val label = StudioPreferences.formatScrubSpeedLabel(spd)
                    val selected = abs(normalized - spd) < 0.04f
                    val tag = "btn_dialog_scrub_speed_$label"
                    if (selected) {
                        Button(
                            onClick = {
                                AccessibilityHelper.announceSelection(view, "Rewind and forward speed", label)
                                onSelectSpeed(spd)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag(tag)
                                .semantics {
                                    role = Role.Button
                                    stateDescription = "Selected"
                                    contentDescription = "Rewind and forward speed $label, selected"
                                }
                        ) {
                            Text("$label (Selected)", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                AccessibilityHelper.announceSelection(view, "Rewind and forward speed", label)
                                onSelectSpeed(spd)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag(tag)
                                .semantics {
                                    role = Role.Button
                                    contentDescription = "Set rewind and forward speed to $label"
                                }
                        ) {
                            Text(label, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("btn_dialog_scrub_speed_close")
            ) {
                Text("Close", fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
fun PlaybackSpeedSelectionDialog(
    currentRate: Float,
    onSelectRate: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val view = LocalView.current
    val normalized = StudioPreferences.normalizePlaybackRate(currentRate)
    val options = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("dialog_settings_playback_speed"),
        title = {
            Text(
                text = "Playback Speed",
                fontWeight = FontWeight.Black,
                modifier = Modifier.semantics { heading() }
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Set your default audio monitoring speed without changing pitch or destroying your file.",
                    style = MaterialTheme.typography.bodySmall
                )
                options.forEach { rate ->
                    val label = StudioPreferences.formatPlaybackRateLabel(rate)
                    val selected = abs(normalized - rate) < 0.04f
                    val tag = "btn_dialog_playback_speed_$label"
                    if (selected) {
                        Button(
                            onClick = {
                                AccessibilityHelper.announceSelection(view, "Playback speed", label)
                                onSelectRate(rate)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag(tag)
                                .semantics {
                                    role = Role.Button
                                    stateDescription = "Selected"
                                    contentDescription = "Playback speed $label, selected"
                                }
                        ) {
                            Text("$label (Selected)", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                AccessibilityHelper.announceSelection(view, "Playback speed", label)
                                onSelectRate(rate)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag(tag)
                                .semantics {
                                    role = Role.Button
                                    contentDescription = "Set playback speed to $label"
                                }
                        ) {
                            Text(label, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("btn_dialog_playback_speed_close")
            ) {
                Text("Close", fontWeight = FontWeight.Bold)
            }
        }
    )
}
