package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.example.accessibility.AccessibilityHelper
import com.example.ui.theme.LocalHighContrast
import kotlin.math.abs
import kotlin.math.roundToInt

val PRECISION_TIMELINE_STEPS_MS = listOf(
    0L,
    1L,
    5L,
    10L,
    25L,
    50L,
    100L,
    250L,
    500L,
    1_000L,
    5_000L,
    10_000L,
    15_000L,
    30_000L,
    60_000L,
    300_000L,
    600_000L,
    900_000L,
    1_800_000L,
    3_600_000L
)

fun formatTimelineStepShort(stepMs: Long): String = when {
    stepMs == 0L -> "0ms"
    stepMs >= 60_000L -> "${stepMs / 60_000L}m"
    stepMs >= 1000L -> "${stepMs / 1000L}s"
    else -> "${stepMs}ms"
}

fun formatTimelineStepSpoken(stepMs: Long): String = when {
    stepMs == 0L -> "0 milliseconds"
    stepMs >= 60_000L -> {
        val mins = stepMs / 60_000L
        "$mins minute${if (mins != 1L) "s" else ""}"
    }
    stepMs >= 1000L -> {
        val secs = stepMs / 1000L
        "$secs second${if (secs != 1L) "s" else ""}"
    }
    else -> "$stepMs millisecond${if (stepMs != 1L) "s" else ""}"
}

/**
 * Throttles continuous slider drag callbacks so scrubbing provides subtle audio/video frame
 * feedback without saturating MediaPlayer / AudioTrack or disturbing TalkBack focus.
 */
@Composable
fun rememberThrottledScrubCallback(
    onScrubAt: ((Long) -> Unit)?,
    minIntervalMs: Long = 135L
): (Long) -> Unit {
    val latestCallback by rememberUpdatedState(onScrubAt)
    var lastInvokeMs by remember { mutableLongStateOf(0L) }
    return remember(minIntervalMs) {
        { targetMs: Long ->
            val cb = latestCallback
            if (cb != null) {
                val now = System.currentTimeMillis()
                if (now - lastInvokeMs >= minIntervalMs) {
                    lastInvokeMs = now
                    cb(targetMs)
                }
            }
        }
    }
}

@Composable
fun PrecisionStepSelector(
    stepMs: Long,
    onSelectStepMs: (Long) -> Unit,
    testTagPrefix: String,
    steps: List<Long> = PRECISION_TIMELINE_STEPS_MS,
    modifier: Modifier = Modifier,
    showStepButtons: Boolean = true
) {
    val view = LocalView.current
    val safeSteps = remember(steps) {
        val filtered = steps.filter { it in 0L..3_600_000L }.distinct().sorted()
        filtered.ifEmpty { PRECISION_TIMELINE_STEPS_MS }
    }
    val currentIndex = remember(stepMs, safeSteps) {
        safeSteps.indices.minByOrNull { abs(safeSteps[it] - stepMs) } ?: (safeSteps.lastIndex)
    }
    val currentStepMs = safeSteps[currentIndex]
    val shortLabel = formatTimelineStepShort(currentStepMs)
    val spokenLabel = formatTimelineStepSpoken(currentStepMs)
    val minShort = formatTimelineStepShort(safeSteps.first())
    val maxShort = formatTimelineStepShort(safeSteps.last())
    val minSpoken = formatTimelineStepSpoken(safeSteps.first())
    val maxSpoken = formatTimelineStepSpoken(safeSteps.last())

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Step Granularity ($minShort → $maxShort)",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = shortLabel,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("txt_${testTagPrefix}_step_value")
            )
        }

        Slider(
            value = currentIndex.toFloat(),
            onValueChange = { raw ->
                val idx = raw.roundToInt().coerceIn(0, safeSteps.lastIndex)
                val nextMs = safeSteps[idx]
                if (nextMs != currentStepMs) {
                    onSelectStepMs(nextMs)
                }
            },
            valueRange = 0f..safeSteps.lastIndex.toFloat().coerceAtLeast(1f),
            steps = (safeSteps.size - 2).coerceAtLeast(0),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("slider_${testTagPrefix}_step")
                .semantics {
                    contentDescription = "Step size slider from $minSpoken to $maxSpoken, current $spokenLabel"
                    stateDescription = spokenLabel
                }
        )

        if (showStepButtons) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val prevIdx = (currentIndex - 1).coerceAtLeast(0)
                        val nextMs = safeSteps[prevIdx]
                        onSelectStepMs(nextMs)
                        AccessibilityHelper.announceSelection(view, "Step size", formatTimelineStepSpoken(nextMs))
                    },
                    enabled = currentIndex > 0,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_${testTagPrefix}_step_decrease")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Finer step size down toward $minSpoken. Current $spokenLabel"
                        }
                ) {
                    Text("Finer (-)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = {
                        val nextIdx = (currentIndex + 1).coerceAtMost(safeSteps.lastIndex)
                        val nextMs = safeSteps[nextIdx]
                        onSelectStepMs(nextMs)
                        AccessibilityHelper.announceSelection(view, "Step size", formatTimelineStepSpoken(nextMs))
                    },
                    enabled = currentIndex < safeSteps.lastIndex,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_${testTagPrefix}_step_increase")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Coarser step size up toward $maxSpoken. Current $spokenLabel"
                        }
                ) {
                    Text("Coarser (+)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/**
 * Accessible precision timestamp readout supporting:
 * - Touch double-tap directly on the readout to open the MM:SS:mmm keypad dialog
 * - TalkBack custom action + adjacent 48dp Edit Time button for screen-reader reliability
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PrecisionTimeReadoutButton(
    label: String,
    timeMs: Long,
    minMs: Long,
    maxMs: Long,
    onApplyTimeMs: (Long) -> Unit,
    testTag: String,
    durationPreviewLabel: ((Long) -> String)? = null,
    modifier: Modifier = Modifier
) {
    val isHighContrast = LocalHighContrast.current
    val view = LocalView.current
    var showKeypadDialog by remember { mutableStateOf(false) }
    val preciseText = AccessibilityHelper.formatTimePrecise(timeMs)
    val spoken = AccessibilityHelper.formatTimeSpoken(timeMs)

    Surface(
        color = if (isHighContrast) Color(0xFF141414) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (isHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .combinedClickable(
                        onClickLabel = "Enter exact time for $label",
                        onDoubleClick = {
                            AccessibilityHelper.announceAction(view, "Opening exact time input for $label")
                            showKeypadDialog = true
                        },
                        onClick = {
                            AccessibilityHelper.announceAction(view, "Opening exact time input for $label")
                            showKeypadDialog = true
                        }
                    )
                    .testTag(testTag)
                    .semantics(mergeDescendants = true) {
                        contentDescription = "$label: $preciseText ($spoken). Tap or double-tap to enter exact time."
                        customActions = listOf(
                            CustomAccessibilityAction("Edit exact time for $label") {
                                showKeypadDialog = true
                                true
                            }
                        )
                    },
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "$label: $preciseText",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isHighContrast) Color.White else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Tap or double-tap to enter MM:SS:mmm",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            IconButton(
                onClick = {
                    AccessibilityHelper.announceAction(view, "Opening exact time input for $label")
                    showKeypadDialog = true
                },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("${testTag}_edit")
                    .semantics {
                        role = Role.Button
                        contentDescription = "Edit exact time for $label"
                    }
            ) {
                Icon(Icons.Default.Edit, contentDescription = null)
            }
        }
    }

    if (showKeypadDialog) {
        DirectTimeInputDialog(
            title = "Set Exact $label",
            initialMs = timeMs,
            minMs = minMs,
            maxMs = maxMs,
            durationPreviewLabel = durationPreviewLabel,
            onDismiss = { showKeypadDialog = false },
            onConfirm = { newMs ->
                showKeypadDialog = false
                onApplyTimeMs(newMs)
                AccessibilityHelper.announceAction(
                    view,
                    "$label set to ${AccessibilityHelper.formatTimePrecise(newMs)}"
                )
            }
        )
    }
}

@Composable
fun DirectTimeInputDialog(
    title: String,
    initialMs: Long,
    minMs: Long,
    maxMs: Long,
    durationPreviewLabel: ((Long) -> String)? = null,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    val safeMin = minMs.coerceAtLeast(0L)
    val safeMax = maxMs.coerceAtLeast(safeMin)
    val clampedInit = initialMs.coerceIn(safeMin, safeMax)
    val showHours = safeMax >= 3_600_000L || clampedInit >= 3_600_000L

    val initTotalSecs = clampedInit / 1000L
    val initHours = initTotalSecs / 3600L
    val initMinutes = if (showHours) (initTotalSecs % 3600L) / 60L else initTotalSecs / 60L
    val initSeconds = initTotalSecs % 60L
    val initMillis = clampedInit % 1000L

    var hoursText by remember { mutableStateOf(initHours.toString()) }
    var minutesText by remember { mutableStateOf(initMinutes.toString().padStart(2, '0')) }
    var secondsText by remember { mutableStateOf(initSeconds.toString().padStart(2, '0')) }
    var millisText by remember { mutableStateOf(initMillis.toString().padStart(3, '0')) }

    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        try { focusRequester.requestFocus() } catch (_: Throwable) {}
    }

    val hVal = if (showHours) (hoursText.filter { it.isDigit() }.toLongOrNull() ?: 0L) else 0L
    val mVal = minutesText.filter { it.isDigit() }.toLongOrNull() ?: 0L
    val sVal = secondsText.filter { it.isDigit() }.toLongOrNull() ?: 0L
    val msVal = millisText.filter { it.isDigit() }.toLongOrNull() ?: 0L

    val validationError: String? = when {
        showHours && hoursText.isNotBlank() && hoursText.toLongOrNull() == null -> "Enter valid hours"
        minutesText.isNotBlank() && minutesText.toLongOrNull() == null -> "Enter valid minutes"
        secondsText.isNotBlank() && secondsText.toLongOrNull() == null -> "Enter valid seconds"
        millisText.isNotBlank() && millisText.toLongOrNull() == null -> "Enter valid milliseconds"
        sVal > 59L -> "Seconds must be between 0 and 59"
        msVal > 999L -> "Milliseconds must be between 0 and 999"
        showHours && mVal > 59L -> "Minutes must be between 0 and 59"
        else -> {
            val totalCandidate = ((hVal * 3600L) + (mVal * 60L) + sVal) * 1000L + msVal
            when {
                totalCandidate < safeMin -> "Minimum allowed is ${AccessibilityHelper.formatTimePrecise(safeMin)}"
                totalCandidate > safeMax -> "Maximum allowed is ${AccessibilityHelper.formatTimePrecise(safeMax)}"
                else -> null
            }
        }
    }

    val candidateMs = (((hVal * 3600L) + (mVal * 60L) + sVal) * 1000L + msVal).coerceIn(safeMin, safeMax)

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = true),
        title = {
            Text(
                text = title,
                fontWeight = FontWeight.Black,
                modifier = Modifier
                    .testTag("dialog_direct_time_input_title")
                    .semantics { heading() }
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dialog_direct_time_input"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Allowed range: ${AccessibilityHelper.formatTimePrecise(safeMin)} to ${AccessibilityHelper.formatTimePrecise(safeMax)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (showHours) {
                        OutlinedTextField(
                            value = hoursText,
                            onValueChange = { hoursText = it.filter { ch -> ch.isDigit() }.take(2) },
                            label = { Text("Hr") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("input_time_hours")
                        )
                    }
                    OutlinedTextField(
                        value = minutesText,
                        onValueChange = { minutesText = it.filter { ch -> ch.isDigit() }.take(3) },
                        label = { Text("Min") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(focusRequester)
                            .testTag("input_time_minutes")
                    )
                    OutlinedTextField(
                        value = secondsText,
                        onValueChange = { secondsText = it.filter { ch -> ch.isDigit() }.take(2) },
                        label = { Text("Sec") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_time_seconds")
                    )
                    OutlinedTextField(
                        value = millisText,
                        onValueChange = { millisText = it.filter { ch -> ch.isDigit() }.take(3) },
                        label = { Text("ms") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1.2f)
                            .testTag("input_time_millis")
                    )
                }

                val entryStatus = validationError
                    ?: "Time ${AccessibilityHelper.formatTimePrecise(candidateMs)}"
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics {
                            liveRegion = LiveRegionMode.Polite
                            contentDescription = entryStatus
                        }
                ) {
                    if (validationError != null) {
                        Text(
                            text = validationError,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.testTag("txt_time_input_error")
                        )
                    } else {
                        Text(
                            text = "Time: ${AccessibilityHelper.formatTimePrecise(candidateMs)}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("txt_time_input_preview")
                        )
                        durationPreviewLabel?.invoke(candidateMs)?.let { clipSummary ->
                            Text(
                                text = clipSummary,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.testTag("txt_time_input_clip_duration")
                            )
                        }
                    }
                }
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("btn_time_input_cancel")
                    .semantics {
                        role = Role.Button
                        contentDescription = "Cancel time entry"
                    }
            ) {
                Text("Cancel", fontWeight = FontWeight.Bold)
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(candidateMs) },
                enabled = validationError == null,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("btn_time_input_apply")
                    .semantics {
                        role = Role.Button
                        contentDescription = if (validationError == null) {
                            "Apply exact time"
                        } else {
                            "Apply exact time, unavailable. $validationError"
                        }
                    }
            ) {
                Text("Apply", fontWeight = FontWeight.Bold)
            }
        }
    )
}
