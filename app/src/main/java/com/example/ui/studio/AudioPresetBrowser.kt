package com.example.ui.studio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.accessibility.AccessibilityHelper
import com.example.audio.AudioEffectPresetItem
import com.example.audio.EffectPresetGroup

/**
 * The preset browser. Two flat levels and no more: the list of groups, then the presets inside the
 * chosen group. Every row is one focusable button with its own spoken label, the close button is
 * the first thing in the dialog, and the way back out of a group is a button that says where it
 * goes. Nothing here depends on sight and there is no grid and no carousel.
 */
@Composable
fun AudioPresetBrowserDialog(
    groups: List<EffectPresetGroup>,
    onDismiss: () -> Unit,
    onApply: (AudioEffectPresetItem) -> Unit
) {
    val view = LocalView.current
    var openGroup by remember { mutableStateOf<EffectPresetGroup?>(null) }
    val group = openGroup
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .heightIn(max = 640.dp)
                .padding(8.dp)
                .testTag("card_fx_presets_browser"),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = if (group == null) "Presets" else group.effectName,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { heading() }
                )
                if (group == null) {
                    Button(
                        onClick = {
                            onDismiss()
                            AccessibilityHelper.announceAction(view, "Presets closed")
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_fx_presets_close")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Close Presets, back to the effects panel"
                            }
                    ) { Text("Close Presets", fontWeight = FontWeight.Bold) }
                    Text(
                        text = groups.size.toString() +
                            " groups. Choose a group to hear its presets, or close to go back.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.fillMaxWidth()
                    )
                    groups.forEachIndexed { index, entry ->
                        OutlinedButton(
                            onClick = {
                                openGroup = entry
                                AccessibilityHelper.announceAction(
                                    view,
                                    entry.effectName + ", " + entry.presets.size + " presets"
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_fx_preset_group_" + index)
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Group " + (index + 1) + ", " + entry.effectName +
                                        ", " + entry.presets.size + " presets"
                                }
                        ) { Text(entry.effectName, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                    }
                } else {
                    OutlinedButton(
                        onClick = {
                            openGroup = null
                            AccessibilityHelper.announceAction(view, "Back at the preset groups")
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_fx_preset_back")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Back to Groups, leaves this group and returns to the group list"
                            }
                    ) { Text("Back to Groups", fontWeight = FontWeight.Bold) }
                    Text(
                        text = group.presets.size.toString() + " presets in " + group.effectName +
                            ". Choosing one applies it to the selection.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.fillMaxWidth()
                    )
                    group.presets.forEachIndexed { index, preset ->
                        OutlinedButton(
                            onClick = {
                                onApply(preset)
                                onDismiss()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_fx_preset_" + preset.id)
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = preset.name + ". " + preset.parameterSummary + ". " +
                                        preset.accessibilityDescription + " Applies straight away."
                                }
                        ) { Text(preset.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                    }
                    Button(
                        onClick = {
                            onDismiss()
                            AccessibilityHelper.announceAction(view, "Presets closed")
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_fx_presets_close_in_group")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Close Presets, back to the effects panel"
                            }
                    ) { Text("Close Presets", fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}
