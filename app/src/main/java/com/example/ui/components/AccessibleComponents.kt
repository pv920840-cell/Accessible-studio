package com.example.ui.components
import android.content.Context

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LastPage
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.FirstPage
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.scrollBy
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import com.example.accessibility.AccessibilityHelper
import com.example.accessibility.VibrationType
import com.example.accessibility.accessibleChipSemantics
import com.example.audio.ScrubDirection
import com.example.data.StudioPreferences
import com.example.ui.theme.LocalHighContrast
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale
import kotlin.math.abs

data class WaveformViewportSnapshot(
    val startMs: Long,
    val spanMs: Long?,
    val verticalZoom: Float
)

data class WaveformViewportWindow(
    val startMs: Long,
    val endMs: Long,
    val spanMs: Long,
    val zoomFactor: Float
)

object WaveformViewportMath {

    fun resolveWindow(
        durationMs: Long,
        viewStartMs: Long,
        viewSpanMs: Long?,
        currentMs: Long,
        followCursor: Boolean
    ): WaveformViewportWindow {
        val safeDur = durationMs.coerceAtLeast(1L)
        val span = (viewSpanMs ?: safeDur).coerceIn(1L, safeDur)
        val maxStart = (safeDur - span).coerceAtLeast(0L)
        val clampedBaseStart = viewStartMs.coerceIn(0L, maxStart)
        val resolvedStart = if (followCursor && viewSpanMs != null &&
            (currentMs < clampedBaseStart || currentMs > clampedBaseStart + span)
        ) {
            (currentMs - span / 2L).coerceIn(0L, maxStart)
        } else {
            clampedBaseStart
        }
        val resolvedEnd = (resolvedStart + span).coerceAtMost(safeDur)
        val zoomFactor = (safeDur.toFloat() / span.toFloat()).coerceAtLeast(1.0f)
        return WaveformViewportWindow(
            startMs = resolvedStart,
            endMs = resolvedEnd,
            spanMs = span,
            zoomFactor = zoomFactor
        )
    }

    fun formatWindowLabel(spanMs: Long, durationMs: Long): String {
        val safeDur = durationMs.coerceAtLeast(1L)
        val clamped = spanMs.coerceIn(1L, safeDur)
        return when {
            clamped >= safeDur -> "All"
            clamped >= 60_000L -> String.format(Locale.US, "%.1fm", clamped / 60_000.0)
            clamped >= 1_000L -> String.format(Locale.US, "%.1fs", clamped / 1_000.0)
            else -> "${clamped}ms"
        }
    }

    fun recommendedStepMs(windowSpanMs: Long, durationMs: Long): Long {
        val span = windowSpanMs.coerceIn(1L, durationMs.coerceAtLeast(1L))
        return when {
            span >= 60_000L -> 2_000L
            span >= 20_000L -> 1_000L
            span >= 8_000L -> 500L
            span >= 3_000L -> 250L
            span >= 1_000L -> 100L
            span >= 500L -> 50L
            span >= 150L -> 25L
            span >= 40L -> 10L
            else -> 5L
        }
    }

    fun formatZoomFeedback(
        zoomFactor: Float,
        windowSpanMs: Long,
        durationMs: Long,
        cursorMs: Long
    ): String {
        val label = formatWindowLabel(windowSpanMs, durationMs)
        val step = recommendedStepMs(windowSpanMs, durationMs)
        val cursorVisual = AccessibilityHelper.formatTimeVisual(cursorMs)
        return "Zoom ${String.format(Locale.US, "%.1f", zoomFactor)}x ($label), step ${step}ms, cursor $cursorVisual"
    }
}

@Composable
fun AccessibleAudioWaveform(
    currentMs: Long,
    durationMs: Long,
    trimStartMs: Long,
    trimEndMs: Long,
    samples: ShortArray?,
    visualMode: AudioVisualMode = AudioVisualMode.WAVEFORM,
    windowStartMsOverride: Long = 0L,
    windowSpanMsOverride: Long? = null,
    verticalZoom: Float = 1.0f,
    followCursor: Boolean = true,
    visualModeEnabled: Boolean = true,
    showWaveformDisplay: Boolean = true,
    showZoomControls: Boolean = true,
    onVerticalZoomChange: (Float) -> Unit = {},
    onZoomInAction: (() -> Unit)? = null,
    onZoomOutAction: (() -> Unit)? = null,
    onZoomFitAction: (() -> Unit)? = null,
    onToggleVisualMode: (() -> Unit)? = null,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = false,
    positionFlow: StateFlow<Long>? = null,
    showTrimExtraControls: Boolean = true
) {
    val context = LocalContext.current
    val view = LocalView.current
    val isHighContrast = LocalHighContrast.current
    val livePosMs = if (positionFlow != null) positionFlow.collectAsState().value else currentMs
    val safeDur = durationMs.coerceAtLeast(100L)
    val viewport = WaveformViewportMath.resolveWindow(
        durationMs = safeDur,
        viewStartMs = windowStartMsOverride,
        viewSpanMs = windowSpanMsOverride,
        currentMs = livePosMs,
        followCursor = followCursor
    )
    val stepMs = WaveformViewportMath.recommendedStepMs(viewport.spanMs, safeDur)
    val zoomLabel = WaveformViewportMath.formatWindowLabel(viewport.spanMs, safeDur)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("card_accessible_waveform"),
        colors = CardDefaults.cardColors(
            containerColor = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        ),
        border = BorderStroke(
            if (isHighContrast) 2.dp else 1.dp,
            if (isHighContrast) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Timeline • View: $zoomLabel (${String.format(Locale.US, "%.1fx", viewport.zoomFactor)}) • Step: ${stepMs}ms",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isHighContrast) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                if (visualModeEnabled && onToggleVisualMode != null && showTrimExtraControls) {
                    IconButton(
                        onClick = onToggleVisualMode,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("btn_toggle_visual_mode")
                            .semantics {
                                role = Role.Button
                                contentDescription = "Switch visual mode, currently ${visualMode.displayName}"
                            }
                    ) {
                        Icon(Icons.Default.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            if (visualModeEnabled && showWaveformDisplay) {
                val primaryColor = if (isHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                val selectionFill = primaryColor.copy(alpha = 0.18f)
                val cursorColor = MaterialTheme.colorScheme.error
                val barPeaks = remember(samples, viewport.startMs, viewport.endMs, safeDur, durationMs) {
                    if (samples != null && samples.isNotEmpty() && durationMs > 0L) {
                        val bars = 72
                        val srRatio = samples.size.toDouble() / safeDur.toDouble()
                        val startIdx = (viewport.startMs * srRatio).toInt().coerceIn(0, samples.lastIndex)
                        val endIdx = (viewport.endMs * srRatio).toInt().coerceIn(startIdx + 1, samples.size)
                        val bucketSize = ((endIdx - startIdx) / bars).coerceAtLeast(1)
                        val sampleStep = (bucketSize / 4).coerceAtLeast(1)
                        FloatArray(bars) { b ->
                            val s0 = (startIdx + b * bucketSize).coerceAtMost(samples.lastIndex)
                            val s1 = (s0 + bucketSize).coerceAtMost(samples.size)
                            var peak = 0f
                            var i = s0
                            while (i < s1) {
                                val a = abs(samples[i].toInt()) / 32768f
                                if (a > peak) peak = a
                                i += sampleStep
                            }
                            peak
                        }
                    } else {
                        null
                    }
                }
                val selectionSpoken = if (trimEndMs > trimStartMs) {
                    "Selection ${AccessibilityHelper.formatTimePrecise(trimStartMs)} to ${AccessibilityHelper.formatTimePrecise(trimEndMs)}. "
                } else {
                    ""
                }
                val waveformState = selectionSpoken +
                    "Showing ${AccessibilityHelper.formatTimePrecise(viewport.startMs)} to " +
                    "${AccessibilityHelper.formatTimePrecise(viewport.endMs)} of " +
                    "${AccessibilityHelper.formatTimePrecise(safeDur)}."
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(84.dp)
                        .background(
                            color = if (isHighContrast) Color(0xFF0A0A0A) else MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(10.dp)
                        )
                        .pointerInput(viewport.startMs, viewport.spanMs, safeDur) {
                            detectTapGestures { offset ->
                                val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                val seekTarget = (viewport.startMs + (frac * viewport.spanMs).toLong()).coerceIn(0L, safeDur)
                                onSeek(seekTarget)
                            }
                        }
                        .semantics {
                            contentDescription = "Waveform"
                            stateDescription = waveformState
                            customActions = listOf(
                                CustomAccessibilityAction("Move cursor back $stepMs milliseconds") {
                                    onSeek((livePosMs - stepMs).coerceIn(0L, safeDur))
                                    true
                                },
                                CustomAccessibilityAction("Move cursor forward $stepMs milliseconds") {
                                    onSeek((livePosMs + stepMs).coerceIn(0L, safeDur))
                                    true
                                }
                            )
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        val midY = h / 2f

                        val selStartFrac = ((trimStartMs - viewport.startMs).toFloat() / viewport.spanMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                        val selEndFrac = ((trimEndMs - viewport.startMs).toFloat() / viewport.spanMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                        if (selEndFrac > selStartFrac) {
                            drawRect(
                                color = selectionFill,
                                topLeft = Offset(selStartFrac * w, 0f),
                                size = androidx.compose.ui.geometry.Size((selEndFrac - selStartFrac) * w, h)
                            )
                        }

                        if (barPeaks != null) {
                            val bars = barPeaks.size
                            val stepX = w / bars.toFloat()
                            for (b in 0 until bars) {
                                val peak = barPeaks[b]
                                val barHalf = (peak * verticalZoom * midY * 0.9f).coerceIn(2f, midY)
                                val x = b * stepX + stepX * 0.5f
                                drawLine(
                                    color = primaryColor,
                                    start = Offset(x, midY - barHalf),
                                    end = Offset(x, midY + barHalf),
                                    strokeWidth = (stepX * 0.55f).coerceIn(2f, 6f)
                                )
                            }
                        } else {
                            drawLine(
                                color = primaryColor.copy(alpha = 0.4f),
                                start = Offset(0f, midY),
                                end = Offset(w, midY),
                                strokeWidth = 2f
                            )
                        }

                        val curFrac = ((livePosMs - viewport.startMs).toFloat() / viewport.spanMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                        val cx = curFrac * w
                        drawLine(
                            color = cursorColor,
                            start = Offset(cx, 0f),
                            end = Offset(cx, h),
                            strokeWidth = 3f
                        )
                    }
                }
            }

            if (showZoomControls) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val nextSpan = (viewport.spanMs / 2L).coerceAtLeast(10L)
                            val nextZoom = (safeDur.toFloat() / nextSpan.toFloat()).coerceAtLeast(1.0f)
                            val detail = WaveformViewportMath.formatZoomFeedback(nextZoom, nextSpan, safeDur, livePosMs)
                            onZoomInAction?.invoke()
                            AccessibilityHelper.announceZoomIn(view, detail)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_zoom_in")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Zoom In timeline without playing audio"
                            },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.ZoomIn, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Zoom In", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = {
                            val nextSpan = (viewport.spanMs * 2L).coerceAtMost(safeDur)
                            val nextZoom = (safeDur.toFloat() / nextSpan.coerceAtLeast(1L).toFloat()).coerceAtLeast(1.0f)
                            val detail = WaveformViewportMath.formatZoomFeedback(nextZoom, nextSpan, safeDur, livePosMs)
                            onZoomOutAction?.invoke()
                            AccessibilityHelper.announceZoomOut(view, detail)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_zoom_out")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Zoom Out timeline without playing audio"
                            },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.ZoomOut, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Zoom Out", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = {
                            onZoomFitAction?.invoke()
                            AccessibilityHelper.announceAction(view, context, "Zoom reset to show all audio")
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_zoom_full")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Zoom Full, fit entire track"
                            },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.ZoomOutMap, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Fit All", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/**
 * A Start or Finish control for the trim row: a tap sets the marker at the cursor, a long press sends it
 * to the beginning or the end of the file. The long press is also a named accessibility action, so a
 * screen reader user reaches it from the actions menu, and both call the same code path.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun RowScope.TrimMarkerButton(
    label: String,
    description: String,
    longPressAction: String,
    enabled: Boolean,
    testTag: String,
    isHighContrast: Boolean,
    onClick: () -> Unit,
    onLongPress: () -> Unit
) {
    val containerColor = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.primaryContainer
    val contentColor = if (isHighContrast) Color.White else MaterialTheme.colorScheme.onPrimaryContainer
    Box(
        modifier = Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (enabled) containerColor else containerColor.copy(alpha = 0.4f))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
            .combinedClickable(enabled = enabled, onClick = onClick, onLongClick = onLongPress)
            .testTag(testTag)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = description
                customActions = listOf(
                    CustomAccessibilityAction(longPressAction) {
                        onLongPress()
                        true
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (enabled) contentColor else contentColor.copy(alpha = 0.6f),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 2
        )
    }
}

/** The steps the Play slider moves by, and the one the user picked. */
object EasyPlayStepPreference {
    private const val PREFS = "accessible_studio_easy_play_step"
    private const val KEY = "play_step"

    /** Every option, with the label spoken for it and the milliseconds it means for this duration. */
    fun options(durationMs: Long): List<Triple<String, String, Long>> {
        val safeDuration = durationMs.coerceAtLeast(1L)
        val list = mutableListOf<Triple<String, String, Long>>()
        list.add(Triple("p1", "1 percent", (safeDuration / 100L).coerceAtLeast(1L)))
        list.add(Triple("p5", "5 percent", (safeDuration / 20L).coerceAtLeast(1L)))
        list.add(Triple("p10", "10 percent", (safeDuration / 10L).coerceAtLeast(1L)))
        list.add(Triple("1s", "1 second", 1000L))
        list.add(Triple("10s", "10 seconds", 10_000L))
        list.add(Triple("1m", "1 minute", 60_000L))
        list.add(Triple("5m", "5 minutes", 300_000L))
        return list.filter { it.third in 1L..safeDuration }
    }

    fun load(context: Context, durationMs: Long): Triple<String, String, Long> {
        val options = options(durationMs)
        val stored = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        return options.firstOrNull { it.first == stored } ?: options.firstOrNull { it.first == "p5" } ?: options.first()
    }

    fun save(context: Context, key: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, key).apply()
    }
}

@Composable
private fun EasyPlayStepDialog(
    options: List<Triple<String, String, Long>>,
    currentKey: String,
    onPick: (Triple<String, String, Long>) -> Unit,
    onDismiss: () -> Unit
) {
    val view = LocalView.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose play step", fontWeight = FontWeight.Black, modifier = Modifier.semantics { heading() }) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                options.forEach { option ->
                    val selected = option.first == currentKey
                    if (selected) {
                        Button(
                            onClick = { onPick(option); onDismiss() },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) { Text(option.second + ", selected", fontWeight = FontWeight.Bold) }
                    } else {
                        OutlinedButton(
                            onClick = { onPick(option); onDismiss() },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) { Text(option.second, fontWeight = FontWeight.SemiBold) }
                    }
                }
            }
        },
        confirmButton = {
            OutlinedButton(
                onClick = { AccessibilityHelper.announceAction(view, "Closed the play step chooser"); onDismiss() },
                modifier = Modifier.heightIn(min = 48.dp)
            ) { Text("Close", fontWeight = FontWeight.Bold) }
        }
    )
}

@Composable
fun AccessibleTrimSection(
    currentMs: Long,
    durationMs: Long,
    trimStartMs: Long,
    trimEndMs: Long,
    currentPositionMsProvider: (() -> Long)? = null,
    stepMs: Long = 1000L,
    onPreviewCursor: () -> Unit = {},
    onSetTrimStart: (Long) -> Unit,
    onSetTrimEnd: (Long) -> Unit,
    onFineTuneStart: (Long) -> Unit,
    onFineTuneEnd: (Long) -> Unit,
    onPreviewTrim: () -> Unit,
    markerStepMs: Long? = null,
    onMarkerStepChange: ((Long) -> Unit)? = null,
    onMarkerCommittedPreview: ((startMs: Long, endMs: Long, isStart: Boolean, stepMs: Long) -> Unit)? = null,
    showTrimExtraControls: Boolean = true,
    onSeekCursor: ((Long) -> Unit)? = null,
    onPlayFromCursor: (() -> Unit)? = null,
    onApplyTrim: (() -> Unit)? = null,
    isPlaying: Boolean = false,
    onTogglePlayPause: (() -> Unit)? = null,
    onSaveSelectionAsFile: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val isHighContrast = LocalHighContrast.current
    val trimContext = LocalContext.current
    var trimMode by remember { mutableStateOf(TrimModePreference.load(trimContext)) }
    var easyStepMs by remember { mutableLongStateOf(1000L) }
    val resolvedCurrentMs = { currentPositionMsProvider?.invoke() ?: currentMs }
    val stepLabel = if (stepMs >= 1000L) "${stepMs / 1000L}s" else "${stepMs}ms"
    val selDur = (trimEndMs - trimStartMs).coerceAtLeast(0L)
    var internalMarkerStepMs by remember { mutableLongStateOf(1000L) }
    val activeMarkerStepMs = markerStepMs ?: internalMarkerStepMs
    val updateMarkerStep: (Long) -> Unit = { next ->
        if (onMarkerStepChange != null) onMarkerStepChange(next) else internalMarkerStepMs = next
    }
    val markerShort = formatTimelineStepShort(activeMarkerStepMs)
    val markerSpoken = formatTimelineStepSpoken(activeMarkerStepMs)
    val safeMaxMs = durationMs.coerceAtLeast(0L)
    val effectiveMaxMs = maxOf(safeMaxMs, trimEndMs.coerceAtLeast(0L))
    val hasAudioLoaded = effectiveMaxMs > 0L
    val minGapMs = if (hasAudioLoaded) 1L else 0L
    val markerBtnPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("card_accessible_trim_section"),
        colors = CardDefaults.cardColors(
            containerColor = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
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
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TrimModeButton(
                    label = "Easy",
                    description = "Easy trim",
                    selected = trimMode == TrimMode.EASY,
                    testTag = "btn_trim_mode_easy",
                    onClick = {
                        trimMode = TrimMode.EASY
                        TrimModePreference.save(trimContext, TrimMode.EASY)
                        AccessibilityHelper.announceAction(
                            view,
                            message = "Easy trim. For more controls, choose Advanced."
                        )
                    }
                )
                TrimModeButton(
                    label = "Advanced",
                    description = "Advanced trim",
                    selected = trimMode == TrimMode.ADVANCED,
                    testTag = "btn_trim_mode_advanced",
                    onClick = {
                        trimMode = TrimMode.ADVANCED
                        TrimModePreference.save(trimContext, TrimMode.ADVANCED)
                        AccessibilityHelper.announceAction(
                            view,
                            message = "Advanced trim. Every control is back, including the step slider, typed times and the point lists."
                        )
                    }
                )
            }

            if (trimMode == TrimMode.EASY) {
                val easyPositionMs = resolvedCurrentMs().coerceIn(0L, safeMaxMs)
                val playStepOptions = remember(safeMaxMs) { EasyPlayStepPreference.options(safeMaxMs) }
                var easyPlayStep by remember(safeMaxMs) { mutableStateOf(EasyPlayStepPreference.load(trimContext, safeMaxMs)) }
                var showPlayStepChooser by remember { mutableStateOf(false) }
                val easyPlayStepMs = easyPlayStep.third
                val markerSteps = remember { PRECISION_TIMELINE_STEPS_MS.filter { it in 1L..3_600_000L }.distinct().sorted() }
                val markerStepIndex = markerSteps.indices.minByOrNull { kotlin.math.abs(markerSteps[it] - easyStepMs) } ?: 0

                Text(
                    text = "Easy trim \u2022 Start ${AccessibilityHelper.formatTimePrecise(trimStartMs)} \u2014 End ${AccessibilityHelper.formatTimePrecise(trimEndMs)} (${AccessibilityHelper.formatTimePrecise(selDur)})",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("txt_easy_trim_summary")
                )

                AccessibleEffectSlider(
                    title = "Play",
                    value = easyPositionMs.toFloat(),
                    onValueChange = { next -> onSeekCursor?.invoke(next.toLong().coerceIn(0L, safeMaxMs)) },
                    valueRange = 0f..safeMaxMs.coerceAtLeast(1L).toFloat(),
                    step = 0f,
                    displayValue = "${AccessibilityHelper.formatTimePrecise(easyPositionMs)} of ${AccessibilityHelper.formatTimePrecise(safeMaxMs)}",
                    spokenDescription = "Play. Swipe up or down to move by ${easyPlayStep.second}. Tap to play or pause. Long press to choose the play step.",
                    testTag = "slider_easy_play",
                    showStepButtons = false,
                    stepMs = easyPlayStepMs,
                    onStepAnnounce = { next ->
                        AccessibilityHelper.announceAction(
                            view,
                            message = "Playhead at ${AccessibilityHelper.formatTimePrecise(next.toLong())} of ${AccessibilityHelper.formatTimePrecise(safeMaxMs)}"
                        )
                    },
                    stepValueText = { AccessibilityHelper.formatTimePrecise(it.toLong()) },
                    onTapActivate = { onTogglePlayPause?.invoke() },
                    onLongPressLabel = "Choose play step",
                    onLongPressActivate = { showPlayStepChooser = true }
                )

                if (showPlayStepChooser) {
                    EasyPlayStepDialog(
                        options = playStepOptions,
                        currentKey = easyPlayStep.first,
                        onPick = { picked ->
                            easyPlayStep = picked
                            EasyPlayStepPreference.save(trimContext, picked.first)
                            AccessibilityHelper.announceAction(view, message = "Play step is now ${picked.second}.")
                        },
                        onDismiss = { showPlayStepChooser = false }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        AccessibleEffectSlider(
                            title = "Start",
                            value = trimStartMs.toFloat(),
                            onValueChange = { next ->
                                val limit = (trimEndMs - minGapMs).coerceAtLeast(0L)
                                val pos = next.toLong().coerceIn(0L, limit)
                                onSetTrimStart(pos)
                                AccessibilityHelper.announceAction(
                                    view,
                                    message = "Start marker at ${AccessibilityHelper.formatTimePrecise(pos)}."
                                )
                                onMarkerCommittedPreview?.invoke(pos, trimEndMs, true, easyStepMs)
                            },
                            valueRange = 0f..safeMaxMs.coerceAtLeast(1L).toFloat(),
                            step = 0f,
                            displayValue = AccessibilityHelper.formatTimePrecise(trimStartMs),
                            spokenDescription = "Start marker at ${AccessibilityHelper.formatTimePrecise(trimStartMs)}. Swipe to move it by the step.",
                            testTag = "slider_easy_start",
                            showStepButtons = false,
                            stepMs = easyStepMs
                        )
                    }
                    Box(modifier = Modifier.weight(0.7f)) {
                        AccessibleEffectSlider(
                            title = "Step",
                            value = markerStepIndex.toFloat(),
                            onValueChange = { next ->
                                val idx = next.toInt().coerceIn(0, markerSteps.lastIndex)
                                val picked = markerSteps[idx]
                                if (picked != easyStepMs) {
                                    easyStepMs = picked
                                    AccessibilityHelper.announceAction(
                                        view,
                                        message = "Step is now ${formatTimelineStepSpoken(picked)}."
                                    )
                                }
                            },
                            valueRange = 0f..markerSteps.lastIndex.toFloat().coerceAtLeast(1f),
                            step = 1f,
                            displayValue = formatTimelineStepShort(easyStepMs),
                            spokenDescription = "Step, ${formatTimelineStepSpoken(easyStepMs)}. Swipe to change how far a swipe on Start or Finish moves.",
                            testTag = "slider_easy_step",
                            showStepButtons = false
                        )
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        AccessibleEffectSlider(
                            title = "Finish",
                            value = trimEndMs.toFloat(),
                            onValueChange = { next ->
                                val limit = (trimStartMs + minGapMs).coerceAtMost(safeMaxMs)
                                val pos = next.toLong().coerceIn(limit, safeMaxMs)
                                onSetTrimEnd(pos)
                                AccessibilityHelper.announceAction(
                                    view,
                                    message = "Finish marker at ${AccessibilityHelper.formatTimePrecise(pos)}."
                                )
                                onMarkerCommittedPreview?.invoke(trimStartMs, pos, false, easyStepMs)
                            },
                            valueRange = 0f..safeMaxMs.coerceAtLeast(1L).toFloat(),
                            step = 0f,
                            displayValue = AccessibilityHelper.formatTimePrecise(trimEndMs),
                            spokenDescription = "Finish marker at ${AccessibilityHelper.formatTimePrecise(trimEndMs)}. Swipe to move it by the step.",
                            testTag = "slider_easy_finish",
                            showStepButtons = false,
                            stepMs = easyStepMs
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TrimMarkerButton(
                        label = "Start to now",
                        description = "Move Start to now playing. Long press sends it to the beginning. Currently ${AccessibilityHelper.formatTimePrecise(trimStartMs)}.",
                        longPressAction = "Send Start to the beginning",
                        enabled = hasAudioLoaded,
                        testTag = "btn_easy_start_to_now",
                        isHighContrast = isHighContrast,
                        onClick = {
                            val limit = (trimEndMs - minGapMs).coerceAtLeast(0L)
                            val pos = resolvedCurrentMs().coerceIn(0L, limit)
                            onSetTrimStart(pos)
                            AccessibilityHelper.announceAction(
                                view,
                                message = "Start moved to now playing, ${AccessibilityHelper.formatTimePrecise(pos)}."
                            )
                            onMarkerCommittedPreview?.invoke(pos, trimEndMs, true, easyStepMs)
                        },
                        onLongPress = {
                            if (trimStartMs <= 0L && trimEndMs >= safeMaxMs) {
                                AccessibilityHelper.announceAction(view, message = "Start and Finish already cover the whole file.")
                            } else if (trimStartMs <= 0L) {
                                AccessibilityHelper.announceAction(
                                    view,
                                    message = "Start is already at the beginning, ${AccessibilityHelper.formatTimePrecise(0L)}."
                                )
                            } else {
                                onSetTrimStart(0L)
                                AccessibilityHelper.announceAction(
                                    view,
                                    message = "Start sent to the beginning, ${AccessibilityHelper.formatTimePrecise(0L)}."
                                )
                                onMarkerCommittedPreview?.invoke(0L, trimEndMs, true, easyStepMs)
                            }
                        }
                    )
                    TrimMarkerButton(
                        label = "Finish to now",
                        description = "Move Finish to now playing. Long press sends it to the end. Currently ${AccessibilityHelper.formatTimePrecise(trimEndMs)}.",
                        longPressAction = "Send Finish to the end",
                        enabled = hasAudioLoaded,
                        testTag = "btn_easy_finish_to_now",
                        isHighContrast = isHighContrast,
                        onClick = {
                            val limit = (trimStartMs + minGapMs).coerceAtMost(safeMaxMs)
                            val pos = resolvedCurrentMs().coerceIn(limit, safeMaxMs)
                            onSetTrimEnd(pos)
                            AccessibilityHelper.announceAction(
                                view,
                                message = "Finish moved to now playing, ${AccessibilityHelper.formatTimePrecise(pos)}."
                            )
                            onMarkerCommittedPreview?.invoke(trimStartMs, pos, false, easyStepMs)
                        },
                        onLongPress = {
                            if (trimStartMs <= 0L && trimEndMs >= safeMaxMs) {
                                AccessibilityHelper.announceAction(view, message = "Start and Finish already cover the whole file.")
                            } else if (trimEndMs >= safeMaxMs) {
                                AccessibilityHelper.announceAction(
                                    view,
                                    message = "Finish is already at the end, ${AccessibilityHelper.formatTimePrecise(safeMaxMs)}."
                                )
                            } else {
                                onSetTrimEnd(safeMaxMs)
                                AccessibilityHelper.announceAction(
                                    view,
                                    message = "Finish sent to the end, ${AccessibilityHelper.formatTimePrecise(safeMaxMs)}."
                                )
                                onMarkerCommittedPreview?.invoke(trimStartMs, safeMaxMs, false, easyStepMs)
                            }
                        }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { onPlayFromCursor?.invoke() },
                        enabled = hasAudioLoaded,
                        contentPadding = markerBtnPadding,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_easy_play_from_here")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Play from here"
                            }
                    ) {
                        Text("Play from here", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                    }
                    OutlinedButton(
                        onClick = {
                            val now = resolvedCurrentMs().coerceIn(0L, safeMaxMs)
                            onSeekCursor?.invoke(now)
                            AccessibilityHelper.announceAction(
                                view,
                                message = "Moved to now playing, ${AccessibilityHelper.formatTimePrecise(now)}."
                            )
                        },
                        enabled = hasAudioLoaded,
                        contentPadding = markerBtnPadding,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_easy_move_to_now_playing")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Move to now playing"
                            }
                    ) {
                        Text("Move to now playing", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val next = (easyStepMs / 2L).coerceAtLeast(10L)
                            easyStepMs = next
                            AccessibilityHelper.announceAction(
                                view,
                                message = "Finer. Now moving ${formatTimelineStepSpoken(next)} at a time."
                            )
                        },
                        enabled = hasAudioLoaded && easyStepMs > 10L,
                        contentPadding = markerBtnPadding,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_easy_finer")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Finer, move in smaller steps"
                            }
                    ) {
                        Text("Finer", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = {
                            val next = (easyStepMs * 2L).coerceAtMost(5000L)
                            easyStepMs = next
                            AccessibilityHelper.announceAction(
                                view,
                                message = "Coarser. Now moving ${formatTimelineStepSpoken(next)} at a time."
                            )
                        },
                        enabled = hasAudioLoaded && easyStepMs < 5000L,
                        contentPadding = markerBtnPadding,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_easy_coarser")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Coarser, move in bigger steps"
                            }
                    ) {
                        Text("Coarser", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                Button(
                    onClick = { onApplyTrim?.invoke() },
                    enabled = hasAudioLoaded && selDur > 0L,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_easy_trim")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Trim, keep the selection and remove the rest"
                        },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Trim", fontWeight = FontWeight.Black)
                }
            }

            if (trimMode == TrimMode.ADVANCED) {
            Text(
                text = "Selection Markers • Start ${AccessibilityHelper.formatTimePrecise(trimStartMs)} — End ${AccessibilityHelper.formatTimePrecise(trimEndMs)} (${AccessibilityHelper.formatTimePrecise(selDur)})",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag("txt_trim_selection_summary")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TrimMarkerButton(
                    label = "Start",
                    description = "Start marker. Tap sets it at the cursor, long press sends it to the beginning. Currently ${AccessibilityHelper.formatTimePrecise(trimStartMs)}.",
                    longPressAction = "Send Start to the beginning",
                    enabled = hasAudioLoaded,
                    testTag = "btn_set_trim_start",
                    isHighContrast = isHighContrast,
                    onClick = {
                        val wanted = resolvedCurrentMs()
                        val limit = (trimEndMs - minGapMs).coerceAtLeast(0L)
                        val pos = wanted.coerceIn(0L, limit)
                        onSetTrimStart(pos)
                        if (wanted > limit) {
                            AccessibilityHelper.announceAction(
                                view,
                                message = "Start to Finish is too short. Start set to ${AccessibilityHelper.formatTimePrecise(pos)}."
                            )
                        } else {
                            AccessibilityHelper.announceAction(
                                view,
                                message = "Start marker set to ${AccessibilityHelper.formatTimePrecise(pos)}."
                            )
                        }
                        onMarkerCommittedPreview?.invoke(pos, trimEndMs, true, activeMarkerStepMs)
                    },
                    onLongPress = {
                        if (trimStartMs <= 0L && trimEndMs >= safeMaxMs) {
                            AccessibilityHelper.announceAction(
                                view,
                                message = "Start and Finish already cover the whole file."
                            )
                        } else if (trimStartMs <= 0L) {
                            AccessibilityHelper.announceAction(
                                view,
                                message = "Start is already at the beginning, ${AccessibilityHelper.formatTimePrecise(0L)}."
                            )
                        } else {
                            onSetTrimStart(0L)
                            AccessibilityHelper.announceAction(
                                view,
                                message = "Start sent to the beginning, ${AccessibilityHelper.formatTimePrecise(0L)}."
                            )
                            onMarkerCommittedPreview?.invoke(0L, trimEndMs, true, activeMarkerStepMs)
                        }
                    }
                )

                Box(modifier = Modifier.weight(1.2f)) {
                    PrecisionStepSelector(
                        stepMs = activeMarkerStepMs,
                        onSelectStepMs = updateMarkerStep,
                        testTagPrefix = "audio_trim_marker",
                        steps = PRECISION_TIMELINE_STEPS_MS,
                        showStepButtons = showTrimExtraControls
                    )
                }

                TrimMarkerButton(
                    label = "Finish",
                    description = "Finish marker. Tap sets it at the cursor, long press sends it to the end. Currently ${AccessibilityHelper.formatTimePrecise(trimEndMs)}.",
                    longPressAction = "Send Finish to the end",
                    enabled = hasAudioLoaded,
                    testTag = "btn_set_trim_end",
                    isHighContrast = isHighContrast,
                    onClick = {
                        val wanted = resolvedCurrentMs()
                        val limit = (trimStartMs + minGapMs).coerceAtMost(safeMaxMs)
                        val pos = wanted.coerceIn(limit, safeMaxMs)
                        onSetTrimEnd(pos)
                        if (wanted < limit) {
                            AccessibilityHelper.announceAction(
                                view,
                                message = "Start to Finish is too short. Finish set to ${AccessibilityHelper.formatTimePrecise(pos)}."
                            )
                        } else {
                            AccessibilityHelper.announceAction(
                                view,
                                message = "End marker set to ${AccessibilityHelper.formatTimePrecise(pos)}."
                            )
                        }
                        onMarkerCommittedPreview?.invoke(trimStartMs, pos, false, activeMarkerStepMs)
                    },
                    onLongPress = {
                        if (trimStartMs <= 0L && trimEndMs >= safeMaxMs) {
                            AccessibilityHelper.announceAction(
                                view,
                                message = "Start and Finish already cover the whole file."
                            )
                        } else if (trimEndMs >= safeMaxMs) {
                            AccessibilityHelper.announceAction(
                                view,
                                message = "Finish is already at the end, ${AccessibilityHelper.formatTimePrecise(safeMaxMs)}."
                            )
                        } else {
                            onSetTrimEnd(safeMaxMs)
                            AccessibilityHelper.announceAction(
                                view,
                                message = "Finish sent to the end, ${AccessibilityHelper.formatTimePrecise(safeMaxMs)}."
                            )
                            onMarkerCommittedPreview?.invoke(trimStartMs, safeMaxMs, false, activeMarkerStepMs)
                        }
                    }
                )
            }

            if (showTrimExtraControls) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val maxStart = (trimEndMs - minGapMs).coerceAtLeast(0L)
                        val nextS = (trimStartMs - activeMarkerStepMs).coerceIn(0L, maxStart)
                        if (activeMarkerStepMs <= 0L) {
                            AccessibilityHelper.announceAction(
                                view,
                                "Step size is 0 milliseconds. Choose a larger step to move start marker."
                            )
                        } else if (nextS != trimStartMs) {
                            onFineTuneStart(-activeMarkerStepMs)
                            onMarkerCommittedPreview?.invoke(nextS, trimEndMs, true, activeMarkerStepMs)
                            AccessibilityHelper.announceAction(
                                view,
                                "Start marker moved earlier by $markerSpoken to ${AccessibilityHelper.formatTimePrecise(nextS)}"
                            )
                        } else {
                            AccessibilityHelper.announceAction(
                                view,
                                "Start marker is already at beginning, ${AccessibilityHelper.formatTimePrecise(trimStartMs)}"
                            )
                        }
                    },
                    enabled = hasAudioLoaded,
                    contentPadding = markerBtnPadding,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_start_minus_1s")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Move Start Marker Earlier"
                        }
                ) {
                    Text(
                        text = "Start -$markerShort",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        modifier = Modifier.clearAndSetSemantics {}
                    )
                }
                OutlinedButton(
                    onClick = {
                        val maxStart = (trimEndMs - minGapMs).coerceAtLeast(0L)
                        val nextS = (trimStartMs + activeMarkerStepMs).coerceIn(0L, maxStart)
                        if (activeMarkerStepMs <= 0L) {
                            AccessibilityHelper.announceAction(
                                view,
                                "Step size is 0 milliseconds. Choose a larger step to move start marker."
                            )
                        } else if (nextS != trimStartMs) {
                            onFineTuneStart(activeMarkerStepMs)
                            onMarkerCommittedPreview?.invoke(nextS, trimEndMs, true, activeMarkerStepMs)
                            AccessibilityHelper.announceAction(
                                view,
                                "Start marker moved later by $markerSpoken to ${AccessibilityHelper.formatTimePrecise(nextS)}"
                            )
                        } else {
                            AccessibilityHelper.announceAction(
                                view,
                                "Start marker is already at finish limit, ${AccessibilityHelper.formatTimePrecise(trimStartMs)}"
                            )
                        }
                    },
                    enabled = hasAudioLoaded,
                    contentPadding = markerBtnPadding,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_start_plus_1s")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Move Start Marker Later"
                        }
                ) {
                    Text(
                        text = "Start +$markerShort",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        modifier = Modifier.clearAndSetSemantics {}
                    )
                }
                OutlinedButton(
                    onClick = {
                        val minEnd = (trimStartMs + minGapMs).coerceAtMost(effectiveMaxMs)
                        val nextE = (trimEndMs - activeMarkerStepMs).coerceIn(minEnd, effectiveMaxMs)
                        if (activeMarkerStepMs <= 0L) {
                            AccessibilityHelper.announceAction(
                                view,
                                "Step size is 0 milliseconds. Choose a larger step to move finish marker."
                            )
                        } else if (nextE != trimEndMs) {
                            onFineTuneEnd(-activeMarkerStepMs)
                            onMarkerCommittedPreview?.invoke(trimStartMs, nextE, false, activeMarkerStepMs)
                            AccessibilityHelper.announceAction(
                                view,
                                "Finish marker moved earlier by $markerSpoken to ${AccessibilityHelper.formatTimePrecise(nextE)}"
                            )
                        } else {
                            AccessibilityHelper.announceAction(
                                view,
                                "Finish marker is already at start limit, ${AccessibilityHelper.formatTimePrecise(trimEndMs)}"
                            )
                        }
                    },
                    enabled = hasAudioLoaded,
                    contentPadding = markerBtnPadding,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_end_minus_1s")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Move Finish Marker Earlier"
                        }
                ) {
                    Text(
                        text = "End -$markerShort",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        modifier = Modifier.clearAndSetSemantics {}
                    )
                }
                OutlinedButton(
                    onClick = {
                        val minEnd = (trimStartMs + minGapMs).coerceAtMost(effectiveMaxMs)
                        val nextE = (trimEndMs + activeMarkerStepMs).coerceIn(minEnd, effectiveMaxMs)
                        if (activeMarkerStepMs <= 0L) {
                            AccessibilityHelper.announceAction(
                                view,
                                "Step size is 0 milliseconds. Choose a larger step to move finish marker."
                            )
                        } else if (nextE != trimEndMs) {
                            onFineTuneEnd(activeMarkerStepMs)
                            onMarkerCommittedPreview?.invoke(trimStartMs, nextE, false, activeMarkerStepMs)
                            AccessibilityHelper.announceAction(
                                view,
                                "Finish marker moved later by $markerSpoken to ${AccessibilityHelper.formatTimePrecise(nextE)}"
                            )
                        } else {
                            AccessibilityHelper.announceAction(
                                view,
                                "Finish marker is already at end, ${AccessibilityHelper.formatTimePrecise(trimEndMs)}"
                            )
                        }
                    },
                    enabled = hasAudioLoaded,
                    contentPadding = markerBtnPadding,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_end_plus_1s")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Move Finish Marker Later"
                        }
                ) {
                    Text(
                        text = "End +$markerShort",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        modifier = Modifier.clearAndSetSemantics {}
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = onPreviewCursor,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_preview_cursor")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Preview audio around cursor, step scale $stepLabel"
                        },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.CenterFocusStrong, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Preview Cursor", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = onPreviewTrim,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_preview_trim")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Preview trimmed selection from ${AccessibilityHelper.formatTimeSpoken(trimStartMs)} to ${AccessibilityHelper.formatTimeSpoken(trimEndMs)}"
                        },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Preview Selection", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            }
            }

            if (onSaveSelectionAsFile != null) {
                OutlinedButton(
                    onClick = {
                        AccessibilityHelper.announceAction(
                            view,
                            message = "Saving the selection as a new file."
                        )
                        onSaveSelectionAsFile.invoke()
                    },
                    enabled = hasAudioLoaded && selDur > 0L,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_save_selection_as_file")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Save selection as new file. Writes Start to Finish as its own audio file, then says the file name and the folder it went to."
                        },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Save selection as new file", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun RowScope.TrimModeButton(
    label: String,
    description: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val modifier = Modifier
        .weight(1f)
        .heightIn(min = 48.dp)
        .testTag(testTag)
        .semantics(mergeDescendants = true) {
            role = Role.Button
            contentDescription = if (selected) "$description, selected" else description
            this.selected = selected
        }
    if (selected) {
        Button(onClick = onClick, modifier = modifier, shape = RoundedCornerShape(10.dp)) {
            Text(label, fontSize = 13.sp, fontWeight = FontWeight.Black)
        }
    } else {
        OutlinedButton(onClick = onClick, modifier = modifier, shape = RoundedCornerShape(10.dp)) {
            Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun AccessiblePreviewPlaybackSlider(
    currentPositionMs: Long,
    durationMs: Long,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "slider_preview_playback",
    isPlaying: Boolean = false,
    onTogglePlayPause: (() -> Unit)? = null,
    onScrubPreviewPulse: ((Long) -> Unit)? = null,
    zoomStepMs: Long = 500L,
    playActionLabel: String = "Play preview",
    pauseActionLabel: String = "Pause preview"
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    val clampedPos = currentPositionMs.coerceIn(0L, safeDuration)
    val latestPos by rememberUpdatedState(clampedPos)
    val latestDuration by rememberUpdatedState(safeDuration)
    val latestStep by rememberUpdatedState(zoomStepMs.coerceAtLeast(25L))
    val latestSeek by rememberUpdatedState(onSeekTo)
    val latestPulse by rememberUpdatedState(onScrubPreviewPulse)
    val latestTogglePlay by rememberUpdatedState(onTogglePlayPause)

    var lastTapUpMs by remember { mutableLongStateOf(0L) }
    var dragAccumY by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("${testTag}_container")
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { dragAccumY = 0f },
                    onVerticalDrag = { _, dragAmount ->
                        dragAccumY += dragAmount
                        if (abs(dragAccumY) >= 18f) {
                            val step = maxOf(latestStep, (latestDuration / 60L).coerceAtLeast(500L))
                            val delta = if (dragAccumY < 0f) step else -step
                            val nextPos = (latestPos + delta).coerceIn(0L, latestDuration)
                            dragAccumY = 0f
                            latestSeek(nextPos)
                            latestPulse?.invoke(nextPos)
                        }
                    }
                )
            },
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (isPlaying) {
                        Modifier.clearAndSetSemantics {
                            contentDescription = "Preview playback, total duration ${AccessibilityHelper.formatTimeSpoken(safeDuration)}"
                        }
                    } else {
                        Modifier
                    }
                ),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Preview Playback",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "${AccessibilityHelper.formatTimeMMSS(clampedPos)} / ${AccessibilityHelper.formatTimeMMSS(safeDuration)}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag("${testTag}_readout")
            )
        }

        val sliderDesc = if (isPlaying) {
            "Playing audio. Use the $pauseActionLabel action to pause."
        } else {
            "Playback position ${AccessibilityHelper.formatTimeSpoken(clampedPos)} of ${AccessibilityHelper.formatTimeSpoken(safeDuration)}. Swipe up or down to scrub, or use the $playActionLabel action."
        }

        Slider(
            value = clampedPos.toFloat(),
            onValueChange = { raw ->
                val target = raw.toLong().coerceIn(0L, safeDuration)
                onSeekTo(target)
                onScrubPreviewPulse?.invoke(target)
            },
            valueRange = 0f..safeDuration.toFloat(),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag)
                .pointerInput(Unit) {
                    val slop = viewConfiguration.touchSlop
                    val doubleTapTimeout = viewConfiguration.doubleTapTimeoutMillis
                    awaitPointerEventScope {
                        var downPos = Offset.Zero
                        var movedBeyondSlop = false
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull() ?: continue
                            if (change.pressed && !change.previousPressed) {
                                downPos = change.position
                                movedBeyondSlop = false
                            } else if (change.pressed && change.previousPressed) {
                                if ((change.position - downPos).getDistance() > slop) {
                                    movedBeyondSlop = true
                                    lastTapUpMs = 0L
                                }
                            } else if (!change.pressed && change.previousPressed) {
                                if (!movedBeyondSlop) {
                                    val upTime = change.uptimeMillis
                                    if (lastTapUpMs > 0L && (upTime - lastTapUpMs) in 1L..doubleTapTimeout) {
                                        lastTapUpMs = 0L
                                        latestTogglePlay?.invoke()
                                    } else {
                                        lastTapUpMs = upTime
                                    }
                                } else {
                                    lastTapUpMs = 0L
                                }
                            }
                        }
                    }
                }
                .semantics {
                    contentDescription = sliderDesc
                    customActions = listOf(
                        CustomAccessibilityAction(if (isPlaying) pauseActionLabel else playActionLabel) {
                            latestTogglePlay?.invoke()
                            true
                        }
                    )
                }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccessibleTransportControls(
    isPlaying: Boolean,
    onPlayPause: () -> Unit,
    onStop: () -> Unit = {},
    onRewind5s: () -> Unit = {},
    onForward5s: () -> Unit = {},
    isLooping: Boolean = false,
    onToggleLoop: () -> Unit = {},
    onNudge: (Long) -> Unit = {},
    activeScrubDirection: ScrubDirection = ScrubDirection.NONE,
    scrubSpeed: Float = 3.5f,
    onChangeScrubSpeed: ((Float) -> Unit)? = null,
    onToggleScrubRewind: (() -> Unit)? = null,
    onToggleScrubForward: (() -> Unit)? = null,
    onJumpStart: () -> Unit = {},
    onJumpEnd: () -> Unit = {},
    onPlaySelection: () -> Unit = {},
    onPlayContinuous: () -> Unit = {},
    onPlayLoop: () -> Unit = {},
    zoomStepMs: Long = 250L,
    onStepSeek: (Long) -> Unit = {},
    onPreviewCursor: () -> Unit = {},
    showTrimExtraControls: Boolean = true,
    currentPositionMs: Long? = null,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val normalizedSpeed = StudioPreferences.normalizeScrubSpeed(scrubSpeed)
    val speedLabel = StudioPreferences.formatScrubSpeedLabel(normalizedSpeed)
    val stepLabel = if (zoomStepMs >= 1000L) "${zoomStepMs / 1000L}s" else "${zoomStepMs}ms"
    val chipSpeeds = listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.5f, 3.5f, 8.0f)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (onChangeScrubSpeed != null) {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("row_scrub_speed_selector"),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                chipSpeeds.forEach { spd ->
                    val label = StudioPreferences.formatScrubSpeedLabel(spd)
                    val selected = abs(normalizedSpeed - spd) < 0.04f
                    FilterChip(
                        selected = selected,
                        onClick = {
                            onChangeScrubSpeed(spd)
                            AccessibilityHelper.announceSelection(view, "Scrub speed", label)
                        },
                        label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                        modifier = Modifier
                            .testTag("chip_scrub_speed_$label")
                            .accessibleChipSemantics("Rewind and forward speed $label", selected)
                    )
                }
            }
        }

        // Primary Transport Row (Rewind with integrated scrub | Play/Pause | Forward with integrated scrub)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val isRewinding = activeScrubDirection == ScrubDirection.REWIND
            OutlinedButton(
                onClick = {
                    if (onToggleScrubRewind != null) {
                        onToggleScrubRewind.invoke()
                    } else if (onRewind5s != {}) {
                        onRewind5s()
                    } else {
                        onNudge(-5000L)
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_rewind_5s")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        stateDescription = if (isRewinding) "Rewinding" else "Ready"
                        contentDescription = if (isRewinding) {
                            "Stop audible rewind at $speedLabel speed"
                        } else {
                            "Rewind with audible scrub at $speedLabel speed"
                        }
                    },
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.FastRewind, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    text = if (isRewinding) "Rewinding..." else "Rewind",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Button(
                onClick = onPlayPause,
                modifier = Modifier
                    .weight(1.25f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_play_pause")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = if (isPlaying) "Pause audio" else "Play audio"
                    },
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(if (isPlaying) "Pause" else "Play", fontSize = 13.sp, fontWeight = FontWeight.Black)
            }

            val isForwarding = activeScrubDirection == ScrubDirection.FORWARD
            OutlinedButton(
                onClick = {
                    if (onToggleScrubForward != null) {
                        onToggleScrubForward.invoke()
                    } else if (onForward5s != {}) {
                        onForward5s()
                    } else {
                        onNudge(5000L)
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_forward_5s")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        stateDescription = if (isForwarding) "Forwarding" else "Ready"
                        contentDescription = if (isForwarding) {
                            "Stop audible fast forward at $speedLabel speed"
                        } else {
                            "Fast forward with audible scrub at $speedLabel speed"
                        }
                    },
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(
                    text = if (isForwarding) "Forwarding..." else "Forward",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.width(4.dp))
                Icon(Icons.Default.FastForward, contentDescription = null, modifier = Modifier.size(16.dp))
            }
        }

        // Stop + Loop Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedButton(
                onClick = onStop,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_stop_playback")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Stop playback and return to start"
                    },
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Stop", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }

            if (showTrimExtraControls) {
                OutlinedButton(
                    onClick = onToggleLoop,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_toggle_loop")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            stateDescription = if (isLooping) "On" else "Off"
                            contentDescription = "Repeat track loop"
                        },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.Repeat, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (isLooping) "Loop On" else "Loop", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Precision Zoom-Aligned Step + Preview Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (showTrimExtraControls) {
                OutlinedButton(
                    onClick = {
                        onStepSeek(-zoomStepMs)
                        val base = currentPositionMs
                        AccessibilityHelper.announceAction(
                            view,
                            if (base != null) {
                                "Now at ${AccessibilityHelper.formatTimePrecise((base - zoomStepMs).coerceAtLeast(0L))}"
                            } else {
                                "Stepped back $stepLabel"
                            }
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_workspace_step_back")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Step backward $stepLabel"
                        },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("-$stepLabel", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            FilledTonalButton(
                onClick = onPreviewCursor,
                modifier = Modifier
                    .weight(1.2f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_workspace_preview")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Preview audio around cursor"
                    },
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Preview", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }

            if (showTrimExtraControls) {
                OutlinedButton(
                    onClick = {
                        onStepSeek(zoomStepMs)
                        val base = currentPositionMs
                        AccessibilityHelper.announceAction(
                            view,
                            if (base != null) {
                                "Now at ${AccessibilityHelper.formatTimePrecise(base + zoomStepMs)}"
                            } else {
                                "Stepped forward $stepLabel"
                            }
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_workspace_step_forward")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Step forward $stepLabel"
                        },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("+$stepLabel", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.Default.SkipNext, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            }
        }

        // Selection Play, Loop Selection & Jump Start / End Row
        if (showTrimExtraControls) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = onJumpStart,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_workspace_jump_start")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Jump to beginning of track"
                        },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.FirstPage, contentDescription = null, modifier = Modifier.size(16.dp))
                }

                OutlinedButton(
                    onClick = onPlaySelection,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_workspace_play_selection")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Play selected range once"
                        },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Play Sel", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = onPlayLoop,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_workspace_loop_selection")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Loop selected range"
                        },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Loop Sel", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = onJumpEnd,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_workspace_jump_end")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Jump to end of track"
                        },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.LastPage, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
fun AccessibleTimeReadout(
    currentMs: Long,
    durationMs: Long,
    label: String = "Playhead",
    isPlaying: Boolean = false,
    positionFlow: StateFlow<Long>? = null,
    modifier: Modifier = Modifier
) {
    val isHighContrast = LocalHighContrast.current
    val livePosMs = if (positionFlow != null) positionFlow.collectAsState().value else currentMs
    val safeDur = durationMs.coerceAtLeast(0L)
    val clampedPos = livePosMs.coerceIn(0L, safeDur.coerceAtLeast(livePosMs))

    val cardSemantics = if (isPlaying) {
        Modifier.clearAndSetSemantics {
            contentDescription = "$label playing, total duration ${AccessibilityHelper.formatTimeSpoken(safeDur)}"
        }
    } else {
        Modifier.semantics(mergeDescendants = true) {
            contentDescription = "$label ${AccessibilityHelper.formatTimeSpoken(clampedPos)} of ${AccessibilityHelper.formatTimeSpoken(safeDur)}"
        }
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("time_readout_card")
            .then(cardSemantics),
        colors = CardDefaults.cardColors(
            containerColor = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ),
        border = BorderStroke(
            1.dp,
            if (isHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant
        ),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "${AccessibilityHelper.formatTimeVisual(clampedPos)} / ${AccessibilityHelper.formatTimeVisual(safeDur)}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Black,
                color = if (isHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AccessibleEffectSlider(
    title: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    step: Float = 1f,
    displayValue: String,
    spokenDescription: String,
    testTag: String,
    modifier: Modifier = Modifier,
    showStepButtons: Boolean = false,
    onDoubleTapPlay: (() -> Unit)? = null,
    stepMs: Long? = null,
    onStepAnnounce: ((Float) -> Unit)? = null,
    stepValueText: ((Float) -> String)? = null,
    onTapActivate: (() -> Unit)? = null,
    onLongPressLabel: String? = null,
    onLongPressActivate: (() -> Unit)? = null
) {
    val view = LocalView.current
    val context = LocalContext.current
    val latestDoubleTapPlay by rememberUpdatedState(onDoubleTapPlay)
    val clampedValue = value.coerceIn(valueRange.start, valueRange.endInclusive)
    val stepsCount = remember(valueRange, step) {
        if (step <= 0f) 0
        else (((valueRange.endInclusive - valueRange.start) / step).toInt() - 1).coerceAtLeast(0)
    }
    val effectiveStep = remember(valueRange, step) {
        if (step > 0f) step else ((valueRange.endInclusive - valueRange.start) / 20f).coerceAtLeast(0.01f)
    }
    val snapValue: (Float) -> Float = { raw ->
        if (step > 0f) {
            val steps = kotlin.math.round((raw - valueRange.start) / step)
            (valueRange.start + steps * step).coerceIn(valueRange.start, valueRange.endInclusive)
        } else {
            raw.coerceIn(valueRange.start, valueRange.endInclusive)
        }
    }

    val sliderDoubleTapModifier = if (onDoubleTapPlay != null) {
        Modifier.pointerInput(Unit) {
            val slop = viewConfiguration.touchSlop
            awaitEachGesture {
                val firstDown = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val firstDownTime = firstDown.uptimeMillis
                val firstDownPos = firstDown.position
                var movedTooFar = false
                var firstUpPos = firstDownPos
                var firstUpTime = firstDownTime
                while (true) {
                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                    val ch = ev.changes.firstOrNull { it.id == firstDown.id } ?: break
                    if ((ch.position - firstDownPos).getDistance() > slop) {
                        movedTooFar = true
                    }
                    if (!ch.pressed) {
                        firstUpPos = ch.position
                        firstUpTime = ch.uptimeMillis
                        break
                    }
                }
                if (!movedTooFar && (firstUpTime - firstDownTime) < 320L) {
                    val secondEvent = withTimeoutOrNull(300L) {
                        while (true) {
                            val ev = awaitPointerEvent(PointerEventPass.Initial)
                            val pressed = ev.changes.firstOrNull { it.pressed }
                            if (pressed != null) return@withTimeoutOrNull pressed
                        }
                        @Suppress("UNREACHABLE_CODE")
                        null
                    }
                    if (secondEvent != null && (secondEvent.position - firstUpPos).getDistance() <= slop * 2.5f) {
                        latestDoubleTapPlay?.invoke()
                    }
                }
            }
        }
    } else Modifier

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (onDoubleTapPlay != null) {
                        Modifier.combinedClickable(
                            onClickLabel = "Play from $title",
                            onDoubleClick = {
                                AccessibilityHelper.announceAction(view, context, "Playing from $title")
                                latestDoubleTapPlay?.invoke()
                            },
                            onClick = {
                                AccessibilityHelper.announceAction(view, context, "$spokenDescription. Double-tap to play from here.")
                            }
                        )
                    } else Modifier
                ),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (onDoubleTapPlay != null) "$title (Double-tap: Play)" else title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = displayValue,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        val timeStepMs = stepMs
        val sliderTestTag = testTag
        Slider(
            value = clampedValue,
            onValueChange = { raw -> onValueChange(snapValue(raw)) },
            valueRange = valueRange,
            steps = if (stepsCount in 1..50) stepsCount else 0,
            modifier = Modifier
                .fillMaxWidth()
                .then(sliderDoubleTapModifier)
                .clearAndSetSemantics {
                    this.testTag = sliderTestTag
                    contentDescription = if (onDoubleTapPlay != null) {
                        "$spokenDescription. Double-tap or use action to play from this position."
                    } else {
                        spokenDescription
                    }
                    stateDescription = displayValue
                    val stepCount = if (timeStepMs != null && timeStepMs > 0L) {
                        TimeSliderStepMath.stepCount(
                            (valueRange.endInclusive - valueRange.start).toLong(),
                            timeStepMs
                        )
                    } else {
                        0
                    }
                    progressBarRangeInfo = ProgressBarRangeInfo(
                        clampedValue,
                        valueRange,
                        if (stepCount > 0) stepCount - 1 else 0
                    )
                    if (stepCount > 0 && timeStepMs != null) {
                        setProgress { target ->
                            val next = TimeSliderStepMath.snapToGrid(
                                target, valueRange.start, valueRange.endInclusive, timeStepMs
                            )
                            if (next != clampedValue) {
                                onValueChange(next)
                                onStepAnnounce?.invoke(next)
                            }
                            true
                        }
                        scrollBy { _, y ->
                            if (y != 0f) {
                                val next = TimeSliderStepMath.moveBy(
                                    clampedValue,
                                    valueRange.start,
                                    valueRange.endInclusive,
                                    timeStepMs,
                                    if (y > 0f) 1 else -1
                                )
                                if (next != clampedValue) {
                                    onValueChange(next)
                                    onStepAnnounce?.invoke(next)
                                }
                            }
                            true
                        }
                    } else {
                        // Every slider answers a screen reader's up and down, not only the time ones.
                        // Before this an ordinary effect slider had no adjust action at all, so the
                        // only way to change it was the Increase and Decrease buttons beside it.
                        setProgress { target ->
                            val next = snapValue(target)
                            if (next != clampedValue) {
                                onValueChange(next)
                                onStepAnnounce?.invoke(next)
                            }
                            true
                        }
                        scrollBy { _, y ->
                            if (y != 0f) {
                                val next = snapValue(clampedValue + if (y > 0f) effectiveStep else -effectiveStep)
                                if (next != clampedValue) {
                                    onValueChange(next)
                                    onStepAnnounce?.invoke(next)
                                }
                            }
                            true
                        }
                    }
                    if (onTapActivate != null) {
                        onClick(label = "Activate") {
                            onTapActivate.invoke()
                            true
                        }
                    }
                    if (onLongPressActivate != null && onLongPressLabel != null) {
                        onLongClick(label = onLongPressLabel) {
                            onLongPressActivate.invoke()
                            true
                        }
                    }
                    if (onDoubleTapPlay != null) {
                        customActions = listOf(
                            CustomAccessibilityAction("Play from this position") {
                                latestDoubleTapPlay?.invoke()
                                true
                            }
                        )
                    }
                }
        )
        if (showStepButtons) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val next = snapValue(clampedValue - effectiveStep)
                        onValueChange(next)
                        val spokenValue = stepValueText?.invoke(next) ?: formatStepNumber(next)
                        AccessibilityHelper.announceAction(view, context, "Decreased $title to $spokenValue")
                    },
                    enabled = clampedValue > valueRange.start,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("${testTag}_decrease")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Decrease $title"
                        }
                ) {
                    Text("-", fontWeight = FontWeight.Black)
                }
                OutlinedButton(
                    onClick = {
                        val next = snapValue(clampedValue + effectiveStep)
                        onValueChange(next)
                        val spokenValue = stepValueText?.invoke(next) ?: formatStepNumber(next)
                        AccessibilityHelper.announceAction(view, context, "Increased $title to $spokenValue")
                    },
                    enabled = clampedValue < valueRange.endInclusive,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("${testTag}_increase")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Increase $title"
                        }
                ) {
                    Text("+", fontWeight = FontWeight.Black)
                }
            }
        }
    }
}

/** A plain number for a step announcement when the caller has no formatter of its own. */
internal fun formatStepNumber(value: Float): String {
    val rounded = kotlin.math.round(value * 100f) / 100f
    return if (rounded == rounded.toLong().toFloat()) rounded.toLong().toString() else rounded.toString()
}
