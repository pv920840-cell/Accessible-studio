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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.audio.SilenceSettings
import com.example.ui.components.AccessibleEffectSlider
import kotlin.math.roundToInt

/**
 * Remove Silence: takes the dead air out of a recording and joins what is left.
 *
 * Every control is a slider or a button with a spoken value, so the whole tool works by ear. The
 * words are never touched; only what sits below the threshold is shortened.
 */
@Composable
fun RemoveSilencePanel(
    busy: Boolean = false,
    onRemoveSilence: (SilenceSettings) -> Unit,
    onTrimEdges: (thresholdDb: Float, keepMs: Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var thresholdDb by remember { mutableFloatStateOf(-40f) }
    var minSilenceMs by remember { mutableLongStateOf(450L) }
    var reducePercent by remember { mutableIntStateOf(10) }
    var maxSilenceMs by remember { mutableLongStateOf(300L) }
    var crossfadeMs by remember { mutableLongStateOf(20L) }
    var keepEdgeMs by remember { mutableLongStateOf(80L) }
    var lastResult by remember { mutableStateOf("") }

    fun settings(): SilenceSettings = SilenceSettings(
        thresholdDb = thresholdDb,
        minSilenceMs = minSilenceMs,
        reducePercent = reducePercent,
        maxSilenceMs = maxSilenceMs,
        crossfadeMs = crossfadeMs,
        keepEdgeMs = keepEdgeMs
    )

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("card_remove_silence"),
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
                text = "Remove Silence",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = "Takes the dead air out and joins what is left. A pause shorter than the " +
                    "minimum is left alone. A longer one keeps the share you set, never more than " +
                    "the maximum, and each join is faded so it cannot click. Your words are not touched.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("txt_remove_silence_note")
            )
            AccessibleEffectSlider(
                title = "Silence Threshold",
                value = thresholdDb,
                onValueChange = { thresholdDb = it },
                valueRange = -60f..-20f,
                step = 1f,
                displayValue = "${thresholdDb.roundToInt()} dB",
                spokenDescription = "Silence threshold ${thresholdDb.roundToInt()} decibels. " +
                    "Anything quieter than this counts as silence.",
                testTag = "slider_remove_silence_threshold"
            )
            AccessibleEffectSlider(
                title = "How Long a Pause Must Be",
                value = minSilenceMs.toFloat(),
                onValueChange = { minSilenceMs = it.toLong() },
                valueRange = 100f..2000f,
                step = 50f,
                displayValue = "$minSilenceMs ms",
                spokenDescription = "A pause must last $minSilenceMs milliseconds before it is shortened.",
                testTag = "slider_remove_silence_minimum"
            )
            AccessibleEffectSlider(
                title = "How Much of It to Keep",
                value = reducePercent.toFloat(),
                onValueChange = { reducePercent = it.toInt() },
                valueRange = 0f..100f,
                step = 5f,
                displayValue = "$reducePercent percent",
                spokenDescription = "Keep $reducePercent percent of each pause. " +
                    "Zero takes it out completely.",
                testTag = "slider_remove_silence_keep_percent"
            )
            AccessibleEffectSlider(
                title = "Longest Pause to Keep",
                value = maxSilenceMs.toFloat(),
                onValueChange = { maxSilenceMs = it.toLong() },
                valueRange = 0f..1000f,
                step = 20f,
                displayValue = "$maxSilenceMs ms",
                spokenDescription = "No pause is left longer than $maxSilenceMs milliseconds.",
                testTag = "slider_remove_silence_maximum"
            )
            AccessibleEffectSlider(
                title = "Fade at Each Join",
                value = crossfadeMs.toFloat(),
                onValueChange = { crossfadeMs = it.toLong() },
                valueRange = 0f..200f,
                step = 10f,
                displayValue = "$crossfadeMs ms",
                spokenDescription = "Join fade $crossfadeMs milliseconds.",
                testTag = "slider_remove_silence_crossfade"
            )
            AccessibleEffectSlider(
                title = "Silence to Leave at the Ends",
                value = keepEdgeMs.toFloat(),
                onValueChange = { keepEdgeMs = it.toLong() },
                valueRange = 0f..1000f,
                step = 20f,
                displayValue = "$keepEdgeMs ms",
                spokenDescription = "Leave $keepEdgeMs milliseconds of silence at the start and the end.",
                testTag = "slider_remove_silence_edges"
            )
            Button(
                onClick = { onRemoveSilence(settings()) },
                enabled = !busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_remove_silence_apply")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Remove silence now, taking the dead air out and joining what is left"
                    }
            ) { Text("Remove Silence Now", fontWeight = FontWeight.Bold) }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = { onTrimEdges(thresholdDb, keepEdgeMs) },
                    enabled = !busy,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_remove_silence_edges")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Trim the silence at the start and the end only"
                        }
                ) { Text("Ends Only", fontWeight = FontWeight.Bold) }
                OutlinedButton(
                    onClick = {
                        thresholdDb = -40f
                        minSilenceMs = 450L
                        reducePercent = 10
                        maxSilenceMs = 300L
                        crossfadeMs = 20L
                        keepEdgeMs = 80L
                        lastResult = "Settings are back to the usual ones."
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_remove_silence_reset")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Reset the Remove Silence settings"
                        }
                ) { Text("Reset", fontWeight = FontWeight.Bold) }
            }
            if (lastResult.isNotEmpty()) {
                Text(
                    text = lastResult,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.testTag("txt_remove_silence_result")
                )
            }
        }
    }
}
