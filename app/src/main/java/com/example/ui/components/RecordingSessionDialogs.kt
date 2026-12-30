package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.example.audio.RecordingMicOption

/** Says a level in words a screen reader reads properly: minus 6 dB, not -6.0 dB. */
fun spokenDbfs(dbfs: Float): String {
    val rounded = dbfs.toInt()
    return if (rounded < 0) "minus ${-rounded} dB" else "$rounded dB"
}

/**
 * The microphones the phone can record from. One row each, and the chosen one says so, so he can
 * hear which microphone is in use before a take starts.
 */
@Composable
fun RecordingMicChoiceDialog(
    options: List<RecordingMicOption>,
    selectedKey: String,
    onSelect: (RecordingMicOption) -> Unit,
    onDismiss: () -> Unit
) {
    val view = LocalView.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Microphone", fontWeight = FontWeight.Black) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Pick the microphone a take records from. The choice is remembered for the next take.",
                    style = MaterialTheme.typography.bodySmall
                )
                options.forEach { option ->
                    val isChosen = option.key == selectedKey
                    val stateLine = when {
                        isChosen && option.available -> "Chosen"
                        isChosen -> "Chosen, not connected right now"
                        option.available -> "Available"
                        else -> "Not connected"
                    }
                    OutlinedButton(
                        onClick = {
                            AccessibilityHelper.announceAction(view, "${option.label} chosen")
                            onSelect(option)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("btn_recording_mic_${option.key}")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "${option.label}, $stateLine"
                            }
                    ) {
                        Text(
                            text = "${option.label}: $stateLine",
                            fontWeight = if (isChosen) FontWeight.Black else FontWeight.SemiBold
                        )
                    }
                }
                Text(
                    text = "A Bluetooth headset microphone needs Bluetooth permission. The app asks for it when you pick that microphone, and says why.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    AccessibilityHelper.announceAction(view, "Closed Microphone")
                    onDismiss()
                },
                modifier = Modifier.semantics {
                    role = Role.Button
                    contentDescription = "Close Microphone"
                }
            ) { Text("Close") }
        }
    )
}

/** Sets the level a take may reach before it warns him once. */
@Composable
fun RecordingPeakCeilingDialog(
    ceilingDbfs: Float,
    onSave: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val view = LocalView.current
    var value by remember { mutableFloatStateOf(ceilingDbfs.coerceIn(-40f, 0f)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Peak ceiling", fontWeight = FontWeight.Black) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "When a take gets louder than this, it says so once. Nothing is changed in the recording.",
                    style = MaterialTheme.typography.bodySmall
                )
                AccessibleEffectSlider(
                    title = "Peak ceiling",
                    value = value,
                    onValueChange = { value = it },
                    valueRange = -40f..0f,
                    step = 1f,
                    displayValue = spokenDbfs(value),
                    spokenDescription = "Peak ceiling, ${spokenDbfs(value)}",
                    testTag = "slider_recording_peak_ceiling"
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(value)
                    AccessibilityHelper.announceAction(view, "Peak ceiling set to ${spokenDbfs(value)}")
                    onDismiss()
                },
                modifier = Modifier.semantics {
                    role = Role.Button
                    contentDescription = "Save peak ceiling"
                }
            ) { Text("Save") }
        },
        dismissButton = {
            OutlinedButton(
                onClick = {
                    AccessibilityHelper.announceAction(view, "Peak ceiling unchanged")
                    onDismiss()
                },
                modifier = Modifier.semantics {
                    role = Role.Button
                    contentDescription = "Close without changing the peak ceiling"
                }
            ) { Text("Cancel") }
        }
    )
}
