package com.example.ui.studio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.accessibility.AccessibilityHelper
import com.example.audio.EdgeTrim
import com.example.audio.SilenceSettings
import com.example.audio.SilenceSpan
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
    /** GoldWave's Trim Silence: which end to trim, the threshold, and how much silence to leave. */
    onTrimEdge: (thresholdDb: Float, keepMs: Long, edge: EdgeTrim) -> Unit = { _, _, _ -> },
    /** The threshold worked out from the recording's own noise floor, or null when it has not run. */
    autoThresholdDb: Float? = null,
    /** Asks for the threshold to be worked out from the recording. */
    onAutoThreshold: () -> Unit = {},
    /** The pauses the last scan found, each one listed with its own button. */
    pauses: List<SilenceSpan> = emptyList(),
    scanning: Boolean = false,
    scanProgress: Int = 0,
    onFindPauses: (SilenceSettings) -> Unit = {},
    onRemovePause: (SilenceSpan, SilenceSettings) -> Unit = { _, _ -> },
    onClearPauses: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    var thresholdDb by remember { mutableFloatStateOf(-35f) }
    var minSilenceMs by remember { mutableLongStateOf(300L) }
    var targetMs by remember { mutableLongStateOf(180L) }
    var reducePercent by remember { mutableIntStateOf(100) }
    var maxSilenceMs by remember { mutableLongStateOf(300L) }
    var crossfadeMs by remember { mutableLongStateOf(20L) }
    var keepEdgeMs by remember { mutableLongStateOf(80L) }
    var roomToneOn by remember { mutableStateOf(false) }
    var lastResult by remember { mutableStateOf("") }
    var autoOn by remember { mutableStateOf(false) }

    // When the recording has been measured, the threshold the automatic option worked out is used
    // from then on, and the spoken line already said what it decided and why.
    LaunchedEffect(autoThresholdDb) {
        val worked = autoThresholdDb ?: return@LaunchedEffect
        thresholdDb = worked
        autoOn = true
    }

    fun settings(): SilenceSettings = SilenceSettings(
        thresholdDb = thresholdDb,
        minSilenceMs = minSilenceMs,
        targetMs = targetMs,
        reducePercent = reducePercent,
        maxSilenceMs = maxSilenceMs,
        crossfadeMs = crossfadeMs,
        keepEdgeMs = keepEdgeMs,
        roomToneMs = if (roomToneOn) 150L else 0L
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
                    "minimum is left alone. Every longer pause is trimmed to the length you set, so a " +
                    "long silence comes back the same as a short one, and each join is faded so it " +
                    "cannot click. Your words are not touched.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("txt_remove_silence_note")
            )

            // The four commands, named the way GoldWave's Silence Reduction and Trim Silence are
            // named, each its own button. Every one of them is set by the sliders below: the
            // threshold is the same for all four, Remove All Silence takes its length from Trim Each
            // Pause To, and the three end commands leave the amount set on Silence to Leave at the
            // Ends. Nothing outside the recording is touched, and no silence is ever added where
            // there is less than the amount asked for.
            Text(
                text = "The four silence commands",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.semantics { heading() }
            )
            Button(
                onClick = {
                    AccessibilityHelper.announceAction(
                        view,
                        context,
                        "Remove all silence. Taking every pause out of the recording."
                    )
                    onRemoveSilence(settings().copy(reducePercent = 0, maxSilenceMs = 0L))
                },
                enabled = !busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_remove_all_silence")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Remove All Silence, taking every pause out of the whole recording"
                    }
            ) { Text("Remove All Silence", fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = {
                    AccessibilityHelper.announceAction(
                        view,
                        context,
                        "Remove silence beginning and end. Leaving " + keepEdgeMs + " milliseconds at the start and at the end."
                    )
                    onTrimEdge(thresholdDb, keepEdgeMs, EdgeTrim.BOTH)
                },
                enabled = !busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_remove_silence_beginning_end")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Remove Silence Beginning and End, leaving the silence set at the ends"
                    }
            ) { Text("Remove Silence Beginning and End", fontWeight = FontWeight.SemiBold) }
            OutlinedButton(
                onClick = {
                    AccessibilityHelper.announceAction(
                        view,
                        context,
                        "Remove silence beginning. Leaving " + keepEdgeMs + " milliseconds at the start."
                    )
                    onTrimEdge(thresholdDb, keepEdgeMs, EdgeTrim.BEGINNING)
                },
                enabled = !busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_remove_silence_beginning")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Remove Silence Beginning, leaving the silence set at the start"
                    }
            ) { Text("Remove Silence Beginning", fontWeight = FontWeight.SemiBold) }
            OutlinedButton(
                onClick = {
                    AccessibilityHelper.announceAction(
                        view,
                        context,
                        "Remove silence end. Leaving " + keepEdgeMs + " milliseconds at the end."
                    )
                    onTrimEdge(thresholdDb, keepEdgeMs, EdgeTrim.END)
                },
                enabled = !busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_remove_silence_end")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Remove Silence End, leaving the silence set at the end"
                    }
            ) { Text("Remove Silence End", fontWeight = FontWeight.SemiBold) }
            Text(
                text = "Remove All Silence takes every pause out completely. The three end commands " +
                    "only trim the start, the end, or both, and leave the silence you set on Silence to " +
                    "Leave at the Ends. Every one of them uses the Silence Threshold on this card.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("txt_remove_silence_commands_note")
            )
            OutlinedButton(
                onClick = {
                    autoOn = true
                    onAutoThreshold()
                },
                enabled = !busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_remove_silence_auto_threshold")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Set the Silence Threshold from the recording's own noise floor"
                    }
            ) { Text("Set the Threshold From the Recording", fontWeight = FontWeight.SemiBold) }
            if (autoOn && autoThresholdDb != null) {
                Text(
                    text = "The threshold is set from the recording: " + autoThresholdDb!!.roundToInt() +
                        " decibels, two above the quietest tenth of it.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("txt_remove_silence_auto_threshold")
                )
            }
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
                title = "Trim Each Pause To",
                value = targetMs.toFloat(),
                onValueChange = { targetMs = it.toLong() },
                valueRange = 40f..600f,
                step = 20f,
                displayValue = "$targetMs ms",
                spokenDescription = "Every pause of $minSilenceMs milliseconds or more is trimmed to " +
                    "$targetMs milliseconds.",
                testTag = "slider_remove_silence_target"
            )
            AccessibleEffectSlider(
                title = "How Much of It to Keep",
                value = reducePercent.toFloat(),
                onValueChange = { reducePercent = it.toInt() },
                valueRange = 0f..100f,
                step = 5f,
                displayValue = "$reducePercent percent",
                spokenDescription = if (reducePercent >= 100) {
                    "Keep $reducePercent percent. Every pause is trimmed to the length above. " +
                        "Below a hundred percent, that share of each pause is kept instead."
                } else {
                    "Keep $reducePercent percent of each pause instead of the fixed length. " +
                        "Zero takes it out completely."
                },
                testTag = "slider_remove_silence_keep_percent"
            )

            // Room tone at the joins: a short piece of the recording's own quiet stays at every join,
            // so a join never lands on a hard cut into dead air.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Switch(
                    checked = roomToneOn,
                    onCheckedChange = { on ->
                        roomToneOn = on
                        AccessibilityHelper.announceAction(
                            view,
                            context,
                            if (on) "Room tone at the joins on. A short piece of the recording's own quiet stays at every join."
                            else "Room tone at the joins off."
                        )
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("switch_remove_silence_room_tone")
                        .semantics(mergeDescendants = true) {
                            role = Role.Switch
                            stateDescription = if (roomToneOn) "On" else "Off"
                            contentDescription = "Keep room tone at the joins"
                        }
                )
                Text(
                    text = "Room tone at the joins",
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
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

            // The list of pauses. Every pause the scan finds is one item, spoken with where it
            // starts and where it ends, so one of them can be taken out on its own and the rest
            // left alone. Remove Silence Now still takes out every one of them.
            Button(
                onClick = { onFindPauses(settings()) },
                enabled = !busy && !scanning,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_remove_silence_find")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Find the silences and list each one with where it starts and ends"
                    }
            ) { Text("Find the Silences", fontWeight = FontWeight.Bold) }
            if (scanning) {
                Text(
                    text = "Looking for the pauses, " + scanProgress.coerceIn(0, 100) + " percent.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.testTag("txt_remove_silence_scanning")
                )
            }
            if (pauses.isNotEmpty()) {
                Text(
                    text = "Found " + pauses.size + (if (pauses.size == 1) " pause. " else " pauses. ") +
                        "Each one can be taken out on its own, or Remove Silence Now takes out all of them.",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.testTag("txt_remove_silence_count")
                )
                Box(modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(pauses.size) { index ->
                            val span = pauses[index]
                            val startWords = AccessibilityHelper.formatTimeSpoken(span.startMs)
                            val endWords = AccessibilityHelper.formatTimeSpoken(span.endMs)
                            val lengthWords = AccessibilityHelper.formatTimeSpoken(span.durationMs)
                            OutlinedButton(
                                onClick = { onRemovePause(span, settings()) },
                                enabled = !busy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_remove_silence_pause_" + index)
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = "Remove the silence that begins at " +
                                            startWords + " and ends at " + endWords + ", " + lengthWords + " long"
                                    }
                            ) {
                                Text(
                                    text = (index + 1).toString() + ". From " + startWords + " to " + endWords,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
                OutlinedButton(
                    onClick = { onClearPauses() },
                    enabled = !busy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_remove_silence_clear_list")
                ) { Text("Clear the List", fontWeight = FontWeight.Bold) }
            }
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
                        thresholdDb = -35f
                        minSilenceMs = 300L
                        targetMs = 180L
                        reducePercent = 100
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
