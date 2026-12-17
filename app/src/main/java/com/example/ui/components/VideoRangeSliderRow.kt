package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.accessibility.AccessibilityHelper
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * The one range panel every video tool uses for Start and Finish.
 *
 * In this order: the Play slider, then Start, Step and Finish in one row, then the two move-marker
 * buttons with a long press to the beginning and to the end, then the typed Start and Finish times.
 * Every change auditions two seconds from the marker it moved, clamped to the selection and to the
 * file, and a typed time that is refused says why.
 */
@Composable
fun VideoRangeSliderRow(
    durationMs: Long,
    currentPositionMs: Long,
    startMs: Long,
    endMs: Long,
    stepMs: Long,
    onStepMsChange: (Long) -> Unit,
    onStartChange: (Long) -> Unit,
    onEndChange: (Long) -> Unit,
    onPlaySelection: (Long, Long) -> Unit,
    currentPositionMsProvider: (() -> Long)? = null,
    onScrubPreview: ((Long) -> Unit)? = null,
    testTagPrefix: String = "video_range",
    playTitle: String = "Play",
    startTitle: String = "Start",
    finishTitle: String = "Finish",
    startMarkerName: String = "Start",
    finishMarkerName: String = "Finish",
    summaryText: String? = null,
    isHighContrast: Boolean = false
) {
    val view = LocalView.current
    val safeDur = durationMs.coerceAtLeast(1000L)
    val minGapMs = minOf(50L, safeDur / 4L).coerceAtLeast(1L)
    var playMs by remember(safeDur) {
        mutableLongStateOf(currentPositionMs.coerceIn(0L, safeDur))
    }
    val markerSteps = remember {
        PRECISION_TIMELINE_STEPS_MS.filter { it in 1L..3_600_000L }.distinct().sorted()
    }
    val stepIndex = remember(stepMs, markerSteps) {
        markerSteps.indices.minByOrNull { abs(markerSteps[it] - stepMs) } ?: 0
    }

    fun auditionFromStart(markerMs: Long) {
        val from = markerMs.coerceIn(0L, safeDur)
        val to = (from + 2000L).coerceAtMost(endMs.coerceIn(0L, safeDur)).coerceAtLeast(from)
        if (to > from) onPlaySelection(from, to)
    }

    fun auditionFromFinish(markerMs: Long) {
        val to = markerMs.coerceIn(0L, safeDur)
        val from = (to - 2000L).coerceAtLeast(startMs.coerceIn(0L, safeDur)).coerceAtMost(to)
        if (to > from) onPlaySelection(from, to)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AccessibleEffectSlider(
            title = playTitle,
            value = playMs.toFloat(),
            onValueChange = { raw ->
                val next = raw.roundToLong().coerceIn(0L, safeDur)
                playMs = next
                onScrubPreview?.invoke(next)
            },
            valueRange = 0f..safeDur.toFloat(),
            step = 0f,
            displayValue = AccessibilityHelper.formatTimePrecise(playMs),
            spokenDescription = "$playTitle at ${AccessibilityHelper.formatTimeSpoken(playMs)}. Swipe to move it by the step, tap to play or pause.",
            testTag = "slider_${testTagPrefix}_play",
            stepMs = stepMs,
            onStepAnnounce = { v ->
                AccessibilityHelper.announceAction(
                    view,
                    message = "Playing position ${AccessibilityHelper.formatTimePrecise(v.roundToLong())}"
                )
            },
            showStepButtons = false,
            onDoubleTapPlay = { onPlaySelection(startMs, endMs) }
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.weight(1f)) {
                AccessibleEffectSlider(
                    title = startTitle,
                    value = startMs.toFloat(),
                    onValueChange = { raw ->
                        val next = raw.roundToLong().coerceIn(0L, (endMs - minGapMs).coerceAtLeast(0L))
                        onStartChange(next)
                        onScrubPreview?.invoke(next)
                        auditionFromStart(next)
                    },
                    valueRange = 0f..safeDur.toFloat(),
                    step = 0f,
                    displayValue = AccessibilityHelper.formatTimePrecise(startMs),
                    spokenDescription = "$startMarkerName at ${AccessibilityHelper.formatTimePrecise(startMs)}. Swipe to move it by the step.",
                    testTag = "slider_${testTagPrefix}_start",
                    showStepButtons = false,
                    stepMs = stepMs
                )
            }
            Box(modifier = Modifier.weight(0.7f)) {
                AccessibleEffectSlider(
                    title = "Step",
                    value = stepIndex.toFloat(),
                    onValueChange = { next ->
                        val idx = next.toInt().coerceIn(0, markerSteps.lastIndex)
                        val picked = markerSteps[idx]
                        if (picked != stepMs) {
                            onStepMsChange(picked)
                            AccessibilityHelper.announceAction(
                                view,
                                message = "Step is now ${formatTimelineStepSpoken(picked)}."
                            )
                        }
                    },
                    valueRange = 0f..markerSteps.lastIndex.toFloat().coerceAtLeast(1f),
                    step = 1f,
                    displayValue = formatTimelineStepShort(stepMs),
                    spokenDescription = "Step, ${formatTimelineStepSpoken(stepMs)}. Swipe to change how far a swipe on $startMarkerName or $finishMarkerName moves.",
                    testTag = "slider_${testTagPrefix}_step",
                    showStepButtons = false
                )
            }
            Box(modifier = Modifier.weight(1f)) {
                AccessibleEffectSlider(
                    title = finishTitle,
                    value = endMs.toFloat(),
                    onValueChange = { raw ->
                        val next = raw.roundToLong().coerceIn((startMs + minGapMs).coerceAtMost(safeDur), safeDur)
                        onEndChange(next)
                        onScrubPreview?.invoke(next)
                        auditionFromFinish(next)
                    },
                    valueRange = 0f..safeDur.toFloat(),
                    step = 0f,
                    displayValue = AccessibilityHelper.formatTimePrecise(endMs),
                    spokenDescription = "$finishMarkerName at ${AccessibilityHelper.formatTimePrecise(endMs)}. Swipe to move it by the step.",
                    testTag = "slider_${testTagPrefix}_finish",
                    showStepButtons = false,
                    stepMs = stepMs
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TrimMarkerButton(
                label = "$startMarkerName to now",
                description = "Move $startMarkerName to now playing. Long press sends it to the beginning. Currently ${AccessibilityHelper.formatTimePrecise(startMs)}.",
                longPressAction = "Send $startMarkerName to the beginning",
                enabled = true,
                testTag = "btn_${testTagPrefix}_move_start_now",
                isHighContrast = isHighContrast,
                onClick = {
                    val now = (currentPositionMsProvider?.invoke() ?: currentPositionMs).coerceIn(0L, safeDur)
                    val clamped = now.coerceAtMost((endMs - minGapMs).coerceAtLeast(0L))
                    onStartChange(clamped)
                    onScrubPreview?.invoke(clamped)
                    AccessibilityHelper.announceAction(
                        view,
                        message = "$startMarkerName moved to ${AccessibilityHelper.formatTimePrecise(clamped)}"
                    )
                    auditionFromStart(clamped)
                },
                onLongPress = {
                    if (startMs <= 0L) {
                        AccessibilityHelper.announceAction(
                            view,
                            message = "$startMarkerName is already at the beginning, ${AccessibilityHelper.formatTimePrecise(0L)}."
                        )
                    } else {
                        onStartChange(0L)
                        onScrubPreview?.invoke(0L)
                        AccessibilityHelper.announceAction(
                            view,
                            message = "$startMarkerName sent to the beginning, ${AccessibilityHelper.formatTimePrecise(0L)}."
                        )
                        auditionFromStart(0L)
                    }
                }
            )
            TrimMarkerButton(
                label = "$finishMarkerName to now",
                description = "Move $finishMarkerName to now playing. Long press sends it to the end. Currently ${AccessibilityHelper.formatTimePrecise(endMs)}.",
                longPressAction = "Send $finishMarkerName to the end",
                enabled = true,
                testTag = "btn_${testTagPrefix}_move_finish_now",
                isHighContrast = isHighContrast,
                onClick = {
                    val now = (currentPositionMsProvider?.invoke() ?: currentPositionMs).coerceIn(0L, safeDur)
                    val clamped = now.coerceAtLeast((startMs + minGapMs).coerceAtMost(safeDur))
                    onEndChange(clamped)
                    onScrubPreview?.invoke(clamped)
                    AccessibilityHelper.announceAction(
                        view,
                        message = "$finishMarkerName moved to ${AccessibilityHelper.formatTimePrecise(clamped)}"
                    )
                    auditionFromFinish(clamped)
                },
                onLongPress = {
                    if (endMs >= safeDur) {
                        AccessibilityHelper.announceAction(
                            view,
                            message = "$finishMarkerName is already at the end, ${AccessibilityHelper.formatTimePrecise(safeDur)}."
                        )
                    } else {
                        onEndChange(safeDur)
                        onScrubPreview?.invoke(safeDur)
                        AccessibilityHelper.announceAction(
                            view,
                            message = "$finishMarkerName sent to the end, ${AccessibilityHelper.formatTimePrecise(safeDur)}."
                        )
                        auditionFromFinish(safeDur)
                    }
                }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.weight(1f)) {
                PrecisionTimeReadoutButton(
                    label = "$startMarkerName time",
                    timeMs = startMs,
                    minMs = 0L,
                    maxMs = (endMs - minGapMs).coerceAtLeast(0L),
                    durationPreviewLabel = { cand ->
                        "Selection: ${AccessibilityHelper.formatTimePrecise((endMs - cand).coerceAtLeast(0L))}"
                    },
                    onApplyTimeMs = { nextStart ->
                        val clamped = nextStart.coerceIn(0L, (endMs - minGapMs).coerceAtLeast(0L))
                        onStartChange(clamped)
                        onScrubPreview?.invoke(clamped)
                        if (clamped != nextStart) {
                            AccessibilityHelper.announceAction(
                                view,
                                message = "$startMarkerName refused: ${AccessibilityHelper.formatTimePrecise(nextStart)} is not before $finishMarkerName. Kept ${AccessibilityHelper.formatTimePrecise(clamped)}."
                            )
                        } else {
                            auditionFromStart(clamped)
                        }
                    },
                    testTag = "readout_${testTagPrefix}_start_time"
                )
            }
            Box(modifier = Modifier.weight(1f)) {
                PrecisionTimeReadoutButton(
                    label = "$finishMarkerName time",
                    timeMs = endMs,
                    minMs = (startMs + minGapMs).coerceAtMost(safeDur),
                    maxMs = safeDur,
                    durationPreviewLabel = { cand ->
                        "Selection: ${AccessibilityHelper.formatTimePrecise((cand - startMs).coerceAtLeast(0L))}"
                    },
                    onApplyTimeMs = { nextEnd ->
                        val clamped = nextEnd.coerceIn((startMs + minGapMs).coerceAtMost(safeDur), safeDur)
                        onEndChange(clamped)
                        onScrubPreview?.invoke(clamped)
                        if (clamped != nextEnd) {
                            AccessibilityHelper.announceAction(
                                view,
                                message = "$finishMarkerName refused: ${AccessibilityHelper.formatTimePrecise(nextEnd)} is not after $startMarkerName. Kept ${AccessibilityHelper.formatTimePrecise(clamped)}."
                            )
                        } else {
                            auditionFromFinish(clamped)
                        }
                    },
                    testTag = "readout_${testTagPrefix}_finish_time"
                )
            }
        }

        if (summaryText != null) {
            Text(
                text = summaryText,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag("readout_${testTagPrefix}_summary")
            )
        }
    }
}
