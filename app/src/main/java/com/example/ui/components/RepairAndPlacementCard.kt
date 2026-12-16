package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.accessibility.AccessibilityHelper
import com.example.audio.CuePoint
import com.example.audio.StudioAudioProcessor

/**
 * Repair and place.
 *
 * Everything here works from the playhead or from the marked Start-End selection, so nothing needs
 * a drag, a zoom or a look at the waveform: every action is a button, and every action says what it
 * did and where. It sits on the Cue Points screen because that is where the playhead and the
 * markers already live.
 *
 * Repair here replaces the click with a straight line between the samples either side of it, which
 * is what a de-clicker does. Repair the selection fills the marked part with the room tone taken
 * from just before it, which is the audio equivalent of cutting the sound out and leaving the room.
 */
@Composable
fun RepairAndPlacementCard(
    pcm: ShortArray,
    sampleRate: Int,
    currentPosMs: Long,
    trimStartMs: Long,
    trimEndMs: Long,
    cuePoints: List<CuePoint>,
    onSeekTo: (Long) -> Unit,
    onApplyPcmTransform: (announcement: String, transform: (ShortArray) -> ShortArray) -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val hasSelection =
        StudioAudioProcessor.isSubRangeSelection(pcm.size, trimStartMs, trimEndMs, sampleRate)
    val here = AccessibilityHelper.formatTimeSpoken(currentPosMs)
    val selectionText = if (hasSelection) {
        AccessibilityHelper.formatTimeSpoken(trimStartMs) + " to " +
            AccessibilityHelper.formatTimeSpoken(trimEndMs)
    } else {
        ""
    }

    Card(modifier = Modifier.fillMaxWidth().testTag("card_repair_and_place")) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "Repair and place",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                "These work at the playhead, at " + here + ". " + if (hasSelection) {
                    "A selection is marked, " + selectionText + "."
                } else {
                    "Nothing is marked, so repair works on the playhead alone."
                },
                style = MaterialTheme.typography.bodySmall
            )

            Button(
                onClick = {
                    val found = StudioAudioProcessor.findNextClick(pcm, sampleRate, currentPosMs)
                    if (found >= 0L) {
                        onSeekTo(found)
                        AccessibilityHelper.announceAction(
                            view,
                            context,
                            "Click found at " + AccessibilityHelper.formatTimeSpoken(found) +
                                ". The playhead is there. Press Repair here to fix it."
                        )
                    } else {
                        AccessibilityHelper.announceAction(
                            view,
                            context,
                            "No click in the next four seconds. Move the playhead forward and " +
                                "press Find next click again."
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_find_next_click")
                    .semantics {
                        role = Role.Button
                        contentDescription =
                            "Find next click. Moves the playhead to the next click after the playhead."
                    }
            ) { Text("Find next click", fontWeight = FontWeight.Bold) }

            Button(
                onClick = {
                    if (hasSelection) {
                        val label = "Replaced the selection, " + selectionText +
                            ", with the room tone around it."
                        onApplyPcmTransform(label) { source ->
                            StudioAudioProcessor.repairRange(
                                source,
                                sampleRate,
                                trimStartMs,
                                trimEndMs
                            )
                        }
                    } else {
                        val label = "Repaired twelve milliseconds at " + here + "."
                        onApplyPcmTransform(label) { source ->
                            StudioAudioProcessor.repairSpot(source, sampleRate, currentPosMs)
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_repair_here")
                    .semantics {
                        role = Role.Button
                        contentDescription = if (hasSelection) {
                            "Repair the selection, replacing " + selectionText + " with room tone"
                        } else {
                            "Repair here. Fixes twelve milliseconds at the playhead"
                        }
                    }
            ) {
                Text(
                    if (hasSelection) "Repair the selection" else "Repair here",
                    fontWeight = FontWeight.Bold
                )
            }

            Button(
                onClick = {
                    val label = "Whoosh ends at " + here + "."
                    onApplyPcmTransform(label) { source ->
                        StudioAudioProcessor.whooshBefore(source, sampleRate, currentPosMs)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_whoosh_at_playhead")
                    .semantics {
                        role = Role.Button
                        contentDescription =
                            "Whoosh before the playhead. A rising sweep that ends exactly at the playhead"
                    }
            ) { Text("Whoosh before the playhead", fontWeight = FontWeight.Bold) }

            Button(
                onClick = {
                    val label = "Echo throw on the selection, " + selectionText + "."
                    onApplyPcmTransform(label) { source ->
                        StudioAudioProcessor.echoThrow(
                            source,
                            sampleRate,
                            trimStartMs,
                            trimEndMs
                        )
                    }
                },
                enabled = hasSelection,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_echo_throw_selection")
                    .semantics {
                        role = Role.Button
                        contentDescription = if (hasSelection) {
                            "Echo throw on the selection, " + selectionText
                        } else {
                            "Echo throw needs a marked selection"
                        }
                    }
            ) {
                Text(
                    if (hasSelection) "Echo throw on the selection" else "Echo throw needs a selection",
                    fontWeight = FontWeight.Bold
                )
            }

            if (cuePoints.isNotEmpty()) {
                Text(
                    "Whoosh before a cue point",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleSmall
                )
                cuePoints.forEach { cue ->
                    val cueTime = AccessibilityHelper.formatTimeSpoken(cue.positionMs)
                    OutlinedButton(
                        onClick = {
                            val label = "Whoosh ends at " + cue.name + ", " + cueTime + "."
                            onApplyPcmTransform(label) { source ->
                                StudioAudioProcessor.whooshBefore(
                                    source,
                                    sampleRate,
                                    cue.positionMs
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_whoosh_before_cue")
                            .semantics {
                                role = Role.Button
                                contentDescription =
                                    "Whoosh ending at " + cue.name + ", " + cueTime
                            }
                    ) { Text("Whoosh before " + cue.name + " (" + cueTime + ")") }
                }
            }
        }
    }
}
