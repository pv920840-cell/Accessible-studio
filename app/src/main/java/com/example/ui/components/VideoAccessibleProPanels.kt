package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.accessibility.AccessibilityHelper
import com.example.accessibility.accessibleChipSemantics
import com.example.accessibility.accessibleToggleRow
import com.example.ui.studio.VideoProjectSessionState
import com.example.ui.theme.LocalHighContrast
import com.example.video.CompressorQuality
import com.example.video.MusicLayerTrack
import com.example.video.NarrationSegment
import com.example.video.SoundEffectOverlay
import com.example.video.VideoChapterMarker
import com.example.video.VideoCutSegment
import com.example.video.VideoExportQualityPreset
import com.example.video.VideoFormatOption
import com.example.video.VideoKeyframe
import com.example.video.VideoKeyframeProperty
import com.example.video.VideoResolutionPreset
import com.example.video.VideoStudioFeatureButton
import com.example.video.VideoTimelineTrackState
import com.example.video.VideoTimestampBookmark
import com.example.video.VideoTrackKind
import com.example.video.VideoTransitionSpec
import com.example.video.VideoTransitionType
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VideoMultiTrackTimelinePanel(
    captionsSlot: (@Composable () -> Unit)? = null,
    currentPositionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    tracks: List<VideoTimelineTrackState>,
    rippleEditEnabled: Boolean,
    selectedSpeed: Float,
    pitchCorrect: Boolean,
    showExtraControls: Boolean,
    onUpdateTracks: (List<VideoTimelineTrackState>) -> Unit,
    onToggleRippleEdit: (Boolean) -> Unit,
    onRippleDeleteRange: (startMs: Long, endMs: Long) -> Unit,
    onSeekTo: (Long) -> Unit,
    onTogglePlayPause: () -> Unit,
    onJumpNextSpeech: () -> Unit,
    onJumpNextSilence: () -> Unit,
    onChangeSpeed: (Float) -> Unit,
    onTogglePitchCorrect: (Boolean) -> Unit,
    autoSaveLabel: String? = null,
    videoClips: List<com.example.video.VideoTimelineClip> = emptyList(),
    onUpdateVideoClips: ((List<com.example.video.VideoTimelineClip>) -> Unit)? = null,
    onRequestAddVideoClip: (() -> Unit)? = null,
    onUpdateNarrations: ((List<NarrationSegment>) -> Unit)? = null,
    onUpdateMusicTracks: ((List<MusicLayerTrack>) -> Unit)? = null,
    onUpdateSoundEffects: ((List<SoundEffectOverlay>) -> Unit)? = null,
    onOpenGuide: (() -> Unit)? = null,
    queuedEditsCount: Int = 0,
    queuedEditsSummary: List<String> = emptyList(),
    appliedEditsReadyToExport: Boolean = false,
    onOpenToolShortcut: ((VideoStudioFeatureButton) -> Unit)? = null,
    onApplyAllQueued: (() -> Unit)? = null,
    onExportWithQuality: (() -> Unit)? = null,
    trimStartMs: Long = 0L,
    trimEndMs: Long = durationMs,
    cutSegments: List<VideoCutSegment> = emptyList(),
    narrations: List<NarrationSegment> = emptyList(),
    musicTracks: List<MusicLayerTrack> = emptyList(),
    soundEffects: List<SoundEffectOverlay> = emptyList(),
    bookmarks: List<VideoTimestampBookmark> = emptyList(),
    chapterMarkers: List<VideoChapterMarker> = emptyList()
) {
    val view = LocalView.current
    val isHighContrast = LocalHighContrast.current
    val safeDur = durationMs.coerceAtLeast(1000L)
    val clampedPos = currentPositionMs.coerceIn(0L, safeDur)
    var stepMs by remember { mutableLongStateOf(1000L) }
    var snapEnabled by remember { mutableStateOf(true) }
    var rippleStartMs by remember(safeDur) { mutableLongStateOf(0L) }
    var rippleEndMs by remember(safeDur) { mutableLongStateOf(minOf(safeDur, 2000L).coerceAtLeast(250L)) }
    rippleEndMs = rippleEndMs.coerceIn(250L.coerceAtMost(safeDur), safeDur)
    rippleStartMs = rippleStartMs.coerceIn(0L, (rippleEndMs - 250L).coerceAtLeast(0L))
    val stepShort = formatTimelineStepShort(stepMs)
    val stepSpoken = formatTimelineStepSpoken(stepMs)

    SectionToolCard(
        title = "Multi-Track Timeline",
        subtitle = "Parallel tracks with Track Lock, Ripple Delete, Speech/Silence Jump & Speed",
        isHighContrast = isHighContrast,
        modifier = Modifier.testTag("section_video_multi_track"),
        onFeatureGuide = onOpenGuide,
        featureGuideTag = "btn_feature_guide_multi_track"
    ) {
        Text(
            text = "Playhead: ${AccessibilityHelper.formatTimePrecise(clampedPos)} / ${AccessibilityHelper.formatTimePrecise(safeDur)}",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Black,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .testTag("txt_multitrack_playhead")
                .semantics {
                    contentDescription = "Playhead at ${AccessibilityHelper.formatTimeSpoken(clampedPos)} of ${AccessibilityHelper.formatTimeSpoken(safeDur)}"
                }
        )

        // Playhead & Marker Navigation Buttons
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(
                onClick = {
                    val next = (clampedPos - stepMs).coerceAtLeast(0L)
                    onSeekTo(next)
                    AccessibilityHelper.announceAction(view, message = "Playhead at ${AccessibilityHelper.formatTimeSpoken(next)}")
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_multitrack_step_back")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Step timeline backward $stepSpoken"
                    }
            ) {
                Icon(Icons.Default.FastRewind, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("-$stepShort", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = {
                    AccessibilityHelper.announceAction(view, message = if (isPlaying) "Paused timeline" else "Playing timeline")
                    onTogglePlayPause()
                },
                modifier = Modifier
                    .weight(1.2f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_multitrack_play_pause")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        stateDescription = if (isPlaying) "Playing" else "Paused"
                        contentDescription = if (isPlaying) "Pause multi-track timeline" else "Play multi-track timeline"
                    }
            ) {
                Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (isPlaying) "Pause" else "Play", fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = {
                    val next = (clampedPos + stepMs).coerceAtMost(safeDur)
                    onSeekTo(next)
                    AccessibilityHelper.announceAction(view, message = "Playhead at ${AccessibilityHelper.formatTimeSpoken(next)}")
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_multitrack_step_forward")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Step timeline forward $stepSpoken"
                    }
            ) {
                Text("+$stepShort", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(4.dp))
                Icon(Icons.Default.FastForward, contentDescription = null, modifier = Modifier.size(16.dp))
            }
        }

        if (showExtraControls) {
            PrecisionStepSelector(
                stepMs = stepMs,
                onSelectStepMs = { stepMs = it },
                testTagPrefix = "multitrack",
                showStepButtons = true
            )
        }

        // Speech & Silence Jump Controls
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    AccessibilityHelper.announceAction(view, message = "Jumping to next speech segment")
                    onJumpNextSpeech()
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_jump_next_speech")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Jump playhead to next speech segment"
                    }
            ) {
                Icon(Icons.Default.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Next Speech", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = {
                    AccessibilityHelper.announceAction(view, message = "Jumping to next silence boundary")
                    onJumpNextSilence()
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_jump_next_silence")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Jump playhead to next silent pause"
                    }
            ) {
                Icon(Icons.Default.VolumeOff, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Next Silence", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        // Sighted & Low-Vision Multi-Track Visual Strip + Quick Jump Buttons
        val activeTrimStart = trimStartMs.coerceIn(0L, safeDur)
        val activeTrimEnd = trimEndMs.coerceIn(activeTrimStart, safeDur)
        val laneSummary = buildString {
            append("Timeline lanes overview. Keep range ${AccessibilityHelper.formatTimeSpoken(activeTrimStart)} to ${AccessibilityHelper.formatTimeSpoken(activeTrimEnd)}. ")
            append("${cutSegments.size} deleted cuts, ${narrations.size} voice clips, ${musicTracks.size} music tracks, ${soundEffects.size} sound effects, ${bookmarks.size + chapterMarkers.size} markers.")
        }
        val laneVideoColor = if (isHighContrast) Color(0xFF00E5FF) else MaterialTheme.colorScheme.primary
        val laneAudioColor = if (isHighContrast) Color(0xFF69F0AE) else MaterialTheme.colorScheme.secondary
        val laneVoiceColor = if (isHighContrast) Color(0xFFFFD54F) else MaterialTheme.colorScheme.tertiary
        val laneMusicColor = Color(0xFF9C27B0)
        val laneSfxColor = Color(0xFFFF7043)
        val cutColor = if (isHighContrast) Color(0xFFFF5252) else MaterialTheme.colorScheme.error
        val trackBgColor = if (isHighContrast) Color(0xFF1C1C1C) else MaterialTheme.colorScheme.surfaceVariant
        val playheadColor = if (isHighContrast) Color.Yellow else MaterialTheme.colorScheme.onSurface

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("card_multitrack_visual_strip"),
            colors = CardDefaults.cardColors(
                containerColor = if (isHighContrast) Color(0xFF0A0A0A) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            ),
            border = BorderStroke(
                if (isHighContrast) 1.5.dp else 1.dp,
                if (isHighContrast) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
            ),
            shape = RoundedCornerShape(12.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics(mergeDescendants = true) {
                            contentDescription = laneSummary
                        },
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Track Strip",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Black
                        )
                        Text(
                            text = "Keep ${AccessibilityHelper.formatTimeVisual(activeTrimStart)}–${AccessibilityHelper.formatTimeVisual(activeTrimEnd)} • ${cutSegments.size} cut",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(86.dp)
                    ) {
                        val w = size.width.coerceAtLeast(1f)
                        val h = size.height.coerceAtLeast(1f)
                        val laneGap = 4f
                        val laneCount = 5
                        val laneH = ((h - laneGap * (laneCount - 1)) / laneCount).coerceAtLeast(4f)
                        val durF = safeDur.toFloat()

                        fun xForMs(ms: Long): Float = ((ms.coerceIn(0L, safeDur).toFloat() / durF) * w)

                        // Draw 5 track lane backgrounds
                        val trackStates = listOf(
                            VideoTrackKind.VIDEO,
                            VideoTrackKind.ORIGINAL_AUDIO,
                            VideoTrackKind.NARRATION,
                            VideoTrackKind.MUSIC,
                            VideoTrackKind.SFX
                        ).map { kind -> tracks.firstOrNull { it.kind == kind } }

                        for (idx in 0 until laneCount) {
                            val topY = idx * (laneH + laneGap)
                            drawRect(
                                color = trackBgColor,
                                topLeft = Offset(0f, topY),
                                size = Size(w, laneH)
                            )
                        }

                        // Lane 0: Video Track (active keep range + cut blocks)
                        val vidTop = 0f
                        val trimStartX = xForMs(activeTrimStart)
                        val trimEndX = xForMs(activeTrimEnd)
                        val vidAlpha = if (trackStates[0]?.isMuted == true) 0.3f else 0.78f
                        drawRect(
                            color = laneVideoColor.copy(alpha = vidAlpha),
                            topLeft = Offset(trimStartX, vidTop),
                            size = Size((trimEndX - trimStartX).coerceAtLeast(2f), laneH)
                        )
                        // Lane 1: Original Audio Track
                        val audTop = laneH + laneGap
                        val audAlpha = if (trackStates[1]?.isMuted == true) 0.22f else 0.75f
                        drawRect(
                            color = laneAudioColor.copy(alpha = audAlpha),
                            topLeft = Offset(trimStartX, audTop),
                            size = Size((trimEndX - trimStartX).coerceAtLeast(2f), laneH)
                        )
                        // Overlay cut segments on Video & Original Audio
                        cutSegments.forEach { seg ->
                            val cx0 = xForMs(seg.startMs)
                            val cx1 = xForMs(seg.endMs)
                            val cw = (cx1 - cx0).coerceAtLeast(3f)
                            drawRect(color = cutColor, topLeft = Offset(cx0, vidTop), size = Size(cw, laneH))
                            drawRect(color = cutColor, topLeft = Offset(cx0, audTop), size = Size(cw, laneH))
                        }

                        // Lane 2: Narration Voice Track
                        val narTop = 2f * (laneH + laneGap)
                        val narAlpha = if (trackStates[2]?.isMuted == true) 0.25f else 0.88f
                        narrations.forEach { seg ->
                            val nx0 = xForMs(seg.startMs)
                            val nx1 = xForMs(seg.startMs + seg.durationMs.coerceAtLeast(400L))
                            drawRect(
                                color = laneVoiceColor.copy(alpha = narAlpha),
                                topLeft = Offset(nx0, narTop),
                                size = Size((nx1 - nx0).coerceAtLeast(4f), laneH)
                            )
                        }

                        // Lane 3: Background Music Track
                        val musTop = 3f * (laneH + laneGap)
                        val musAlpha = if (trackStates[3]?.isMuted == true) 0.25f else 0.82f
                        musicTracks.forEach { track ->
                            val mx0 = xForMs(track.startMs)
                            val mx1 = if (track.loop || track.durationMs <= 0L) w else xForMs(track.startMs + track.durationMs)
                            drawRect(
                                color = laneMusicColor.copy(alpha = musAlpha),
                                topLeft = Offset(mx0, musTop),
                                size = Size((mx1 - mx0).coerceAtLeast(4f), laneH)
                            )
                        }

                        // Lane 4: Sound Effects Track
                        val sfxTop = 4f * (laneH + laneGap)
                        val sfxAlpha = if (trackStates[4]?.isMuted == true) 0.25f else 0.9f
                        soundEffects.forEach { sfx ->
                            val sx0 = xForMs(sfx.timestampMs)
                            val sx1 = xForMs(sfx.timestampMs + sfx.durationMs.coerceAtLeast(350L))
                            drawRect(
                                color = laneSfxColor.copy(alpha = sfxAlpha),
                                topLeft = Offset(sx0, sfxTop),
                                size = Size((sx1 - sx0).coerceAtLeast(5f), laneH)
                            )
                        }

                        // Bookmark & Chapter ticks
                        bookmarks.forEach { bm ->
                            val bx = xForMs(bm.timestampMs)
                            drawLine(
                                color = Color(0xFFFFB300),
                                start = Offset(bx, 0f),
                                end = Offset(bx, h),
                                strokeWidth = 2.5f
                            )
                        }
                        chapterMarkers.forEach { ch ->
                            val cx = xForMs(ch.timestampMs)
                            drawLine(
                                color = Color(0xFF00BCD4),
                                start = Offset(cx, 0f),
                                end = Offset(cx, h),
                                strokeWidth = 3f
                            )
                        }

                        // High-contrast vertical Playhead cursor
                        val px = xForMs(clampedPos)
                        drawLine(
                            color = playheadColor,
                            start = Offset(px, 0f),
                            end = Offset(px, h),
                            strokeWidth = 4f
                        )
                    }
                }

                // Button-driven timeline quick-jump row (no drag-only gestures required)
                val markerTimes = (bookmarks.map { it.timestampMs } + chapterMarkers.map { it.timestampMs }).distinct().sorted()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onSeekTo(0L)
                            AccessibilityHelper.announceAction(view, message = "Playhead jumped to start, 0 seconds")
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_multitrack_jump_start")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Jump timeline to start 0:00"
                            }
                    ) {
                        Text("0:00", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    if (markerTimes.isNotEmpty()) {
                        OutlinedButton(
                            onClick = {
                                val nextMarker = markerTimes.firstOrNull { it > clampedPos + 150L } ?: markerTimes.first()
                                onSeekTo(nextMarker)
                                AccessibilityHelper.announceAction(
                                    view,
                                    message = "Jumped to marker at ${AccessibilityHelper.formatTimeSpoken(nextMarker)}"
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(1.3f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_multitrack_jump_cue")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Jump to next bookmark or chapter marker"
                                }
                        ) {
                            Text("Next Marker", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            onSeekTo(safeDur)
                            AccessibilityHelper.announceAction(
                                view,
                                message = "Playhead jumped to end at ${AccessibilityHelper.formatTimeSpoken(safeDur)}"
                            )
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_multitrack_jump_end")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Jump timeline to end ${AccessibilityHelper.formatTimeSpoken(safeDur)}"
                            }
                    ) {
                        Text("End", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            VideoTimelineLoopControls(
                durationMs = safeDur,
                currentPositionMs = clampedPos,
                isPlaying = isPlaying,
                onSeekTo = onSeekTo,
                testTagPrefix = "multitrack_loop"
            )

            if (onRequestAddVideoClip != null || videoClips.isNotEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Video clips",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Black
                    )
                    if (onRequestAddVideoClip != null) {
                        OutlinedButton(
                            onClick = { onRequestAddVideoClip.invoke() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_multitrack_add_video_clip")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Add another video clip to the timeline"
                                }
                        ) { Text("Add video clip", fontWeight = FontWeight.Bold) }
                    }
                    videoClips.forEachIndexed { index, clip ->
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "Clip ${index + 1}: ${clip.displayName.ifBlank { "Video" }}, ${AccessibilityHelper.formatTimePrecise(clip.durationMs)} long",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.testTag("txt_multitrack_video_clip_$index")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        onUpdateVideoClips?.invoke(
                                            videoClips.toMutableList().also { list -> list.add(index + 1, clip.copy(id = java.util.UUID.randomUUID().toString())) }
                                        )
                                        AccessibilityHelper.announceAction(view, "Copy of clip ${index + 1} added after it")
                                    },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_multitrack_video_clip_duplicate_$index")
                                        .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Duplicate clip ${index + 1}" }
                                ) { Text("Duplicate", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                OutlinedButton(
                                    onClick = {
                                        if (index == 0) {
                                            AccessibilityHelper.announceAction(view, "Clip ${index + 1} is already first")
                                        } else {
                                            onUpdateVideoClips?.invoke(
                                                videoClips.toMutableList().also { list -> val moved = list.removeAt(index); list.add(index - 1, moved) }
                                            )
                                            AccessibilityHelper.announceAction(view, "Clip ${index + 1} moved earlier, now clip $index")
                                        }
                                    },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_multitrack_video_clip_up_$index")
                                        .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Move clip ${index + 1} earlier" }
                                ) { Text("Earlier", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                OutlinedButton(
                                    onClick = {
                                        if (index == videoClips.lastIndex) {
                                            AccessibilityHelper.announceAction(view, "Clip ${index + 1} is already last")
                                        } else {
                                            onUpdateVideoClips?.invoke(
                                                videoClips.toMutableList().also { list -> val moved = list.removeAt(index); list.add(index + 1, moved) }
                                            )
                                            AccessibilityHelper.announceAction(view, "Clip ${index + 1} moved later, now clip ${index + 2}")
                                        }
                                    },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_multitrack_video_clip_down_$index")
                                        .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Move clip ${index + 1} later" }
                                ) { Text("Later", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                OutlinedButton(
                                    onClick = {
                                        onUpdateVideoClips?.invoke(videoClips.filterNot { it.id == clip.id })
                                        AccessibilityHelper.announceAction(view, "Clip ${index + 1} removed")
                                    },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_multitrack_video_clip_delete_$index")
                                        .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Delete clip ${index + 1}" }
                                ) { Text("Delete", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                            }
                        }
                    }
                }
            }

            VideoTimelineClipRows(
                durationMs = safeDur,
                currentPositionMs = clampedPos,
                stepMs = stepMs,
                narrations = narrations,
                musicTracks = musicTracks,
                soundEffects = soundEffects,
                markerTimesMs = (bookmarks.map { it.timestampMs } + chapterMarkers.map { it.timestampMs }).distinct().sorted(),
                onUpdateNarrations = onUpdateNarrations,
                onUpdateMusicTracks = onUpdateMusicTracks,
                onUpdateSoundEffects = onUpdateSoundEffects,
                snapEnabled = snapEnabled,
                onSnapEnabledChange = { snapEnabled = it },
                autoSaveLabel = autoSaveLabel,
                testTagPrefix = "multitrack_clips"
            )
        }

        // Parallel Tracks List with Lock/Unlock and Mute/Solo
        Text("Parallel Tracks", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Black)
        tracks.forEach { track ->
            val keyName = track.kind.name.lowercase()
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("card_track_$keyName"),
                colors = CardDefaults.cardColors(
                    containerColor = if (isHighContrast) Color(0xFF151515) else MaterialTheme.colorScheme.surface
                ),
                border = BorderStroke(1.dp, if (track.isLocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(track.kind.label, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                        val stateText = buildList {
                            add(if (track.isLocked) "Locked" else "Unlocked")
                            add(if (track.isMuted) "Muted" else "Audible")
                            if (track.isSolo) add("Solo")
                        }.joinToString(" • ")
                        Text(stateText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(
                        onClick = {
                            val nextLocked = !track.isLocked
                            onUpdateTracks(tracks.map { if (it.kind == track.kind) it.copy(isLocked = nextLocked) else it })
                            AccessibilityHelper.announceStateChange(view, "${track.kind.label} lock", nextLocked)
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("btn_track_lock_$keyName")
                            .semantics {
                                role = Role.Button
                                stateDescription = if (track.isLocked) "Locked" else "Unlocked"
                                contentDescription = if (track.isLocked) "Unlock ${track.kind.label}" else "Lock ${track.kind.label}"
                            }
                    ) {
                        Icon(if (track.isLocked) Icons.Default.Lock else Icons.Default.LockOpen, contentDescription = null)
                    }
                    IconButton(
                        onClick = {
                            val nextMuted = !track.isMuted
                            onUpdateTracks(tracks.map { if (it.kind == track.kind) it.copy(isMuted = nextMuted) else it })
                            AccessibilityHelper.announceStateChange(view, "${track.kind.label} mute", nextMuted)
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("btn_track_mute_$keyName")
                            .semantics {
                                role = Role.Button
                                stateDescription = if (track.isMuted) "Muted" else "Unmuted"
                                contentDescription = if (track.isMuted) "Unmute ${track.kind.label}" else "Mute ${track.kind.label}"
                            }
                    ) {
                        Icon(if (track.isMuted) Icons.Default.VolumeOff else Icons.Default.VolumeUp, contentDescription = null)
                    }
                    if (showExtraControls) {
                        FilterChip(
                            selected = track.isSolo,
                            onClick = {
                                val nextSolo = !track.isSolo
                                onUpdateTracks(tracks.map { if (it.kind == track.kind) it.copy(isSolo = nextSolo) else it })
                                AccessibilityHelper.announceStateChange(view, "${track.kind.label} solo", nextSolo)
                            },
                            label = { Text("Solo", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_track_solo_$keyName")
                                .accessibleChipSemantics("Solo ${track.kind.label}", track.isSolo)
                        )
                    }
                }
            }
        }

        // Ripple Edit Mode & Ripple Delete Action
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .accessibleToggleRow(view, "Ripple Edit and Ripple Delete Mode", rippleEditEnabled) { onToggleRippleEdit(it) },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Ripple Edit Mode", fontWeight = FontWeight.Bold)
                Text("Close gaps and shift downstream markers on delete", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(
                checked = rippleEditEnabled,
                onCheckedChange = {
                    onToggleRippleEdit(it)
                    AccessibilityHelper.announceStateChange(view, "Ripple Edit Mode", it)
                },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("switch_video_ripple_edit")
                    .semantics {
                        contentDescription = "Ripple Edit and Ripple Delete Mode"
                        stateDescription = if (rippleEditEnabled) "On" else "Off"
                    }
            )
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    rippleStartMs = clampedPos
                    if (rippleEndMs <= rippleStartMs) rippleEndMs = (rippleStartMs + 1000L).coerceAtMost(safeDur)
                    AccessibilityHelper.announceAction(view, message = "Ripple delete start at ${AccessibilityHelper.formatTimeSpoken(rippleStartMs)}")
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_ripple_mark_start")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Set ripple cut start to current playhead"
                    }
            ) { Text("Mark Start", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = {
                    rippleEndMs = clampedPos.coerceAtLeast((rippleStartMs + 250L).coerceAtMost(safeDur))
                    AccessibilityHelper.announceAction(view, message = "Ripple delete finish at ${AccessibilityHelper.formatTimeSpoken(rippleEndMs)}")
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_ripple_mark_end")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Set ripple cut finish to current playhead"
                    }
            ) { Text("Mark End", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        }

        Button(
            onClick = { onRippleDeleteRange(rippleStartMs, rippleEndMs) },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("btn_video_ripple_delete")
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    contentDescription = "Ripple delete segment ${AccessibilityHelper.formatTimeSpoken(rippleStartMs)} to ${AccessibilityHelper.formatTimeSpoken(rippleEndMs)}"
                }
        ) {
            Icon(Icons.Default.ContentCut, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                "Ripple Delete (${AccessibilityHelper.formatTimeVisual(rippleStartMs)}–${AccessibilityHelper.formatTimeVisual(rippleEndMs)})",
                fontWeight = FontWeight.Bold
            )
        }

        // Variable Playback Speed Controls
        Text("Variable Playback Speed", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Black)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
                val selected = abs(selectedSpeed - spd) < 0.05f
                FilterChip(
                    selected = selected,
                    onClick = {
                        onChangeSpeed(spd)
                        AccessibilityHelper.announceSelection(view, "Timeline speed", "${spd}x")
                    },
                    label = { Text("${spd}x", fontWeight = FontWeight.Bold) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("chip_multitrack_speed_${spd.toString().replace('.', '_')}")
                        .accessibleChipSemantics("Playback speed ${spd}x", selected)
                )
            }
        }
        AccessibleEffectSlider(
            title = "Timeline Playback Speed",
            value = selectedSpeed,
            onValueChange = onChangeSpeed,
            valueRange = 0.25f..4.0f,
            step = 0.05f,
            displayValue = "${"%.2f".format(selectedSpeed)}x",
            spokenDescription = "Playback speed ${"%.2f".format(selectedSpeed)} times",
            testTag = "slider_multitrack_speed"
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .accessibleToggleRow(view, "Preserve Pitch on Speed Change", pitchCorrect) { onTogglePitchCorrect(it) },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Lock Voice Pitch", fontWeight = FontWeight.Bold)
            Switch(
                checked = pitchCorrect,
                onCheckedChange = {
                    onTogglePitchCorrect(it)
                    AccessibilityHelper.announceStateChange(view, "Lock Voice Pitch", it)
                },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("switch_multitrack_pitch_lock")
                    .semantics {
                        contentDescription = "Lock Voice Pitch during variable playback speed"
                        stateDescription = if (pitchCorrect) "On" else "Off"
                    }
            )
        }

        if (captionsSlot != null) {
            captionsSlot.invoke()
        }

        if (onOpenToolShortcut != null) {
            VideoTimelineHubToolSections(
                tracks = tracks,
                rippleEditEnabled = rippleEditEnabled,
                queuedEditsCount = queuedEditsCount,
                queuedEditsSummary = queuedEditsSummary,
                appliedEditsReadyToExport = appliedEditsReadyToExport,
                isHighContrast = isHighContrast,
                onOpenToolShortcut = onOpenToolShortcut,
                onToggleRippleEdit = onToggleRippleEdit,
                onJumpNextSpeech = onJumpNextSpeech,
                onJumpNextSilence = onJumpNextSilence,
                onCycleTrackLockOrMute = {
                    val orig = tracks.firstOrNull { it.kind == VideoTrackKind.ORIGINAL_AUDIO }
                    if (orig != null) {
                        val nextMuted = !orig.isMuted
                        onUpdateTracks(tracks.map { if (it.kind == VideoTrackKind.ORIGINAL_AUDIO) it.copy(isMuted = nextMuted) else it })
                        AccessibilityHelper.announceStateChange(view, "Original Audio Track Mute", nextMuted)
                    } else {
                        AccessibilityHelper.announceAction(view, message = "${tracks.count { it.isLocked }} locked tracks, ${tracks.count { it.isMuted }} muted tracks")
                    }
                },
                onApplyAllQueued = { onApplyAllQueued?.invoke() },
                onExportWithQuality = { onExportWithQuality?.invoke() }
            )
        }
    }
}

@Composable
fun VideoBookmarksChaptersPanel(
    currentPositionMs: Long,
    durationMs: Long,
    bookmarks: List<VideoTimestampBookmark>,
    chapterMarkers: List<VideoChapterMarker>,
    onUpdateBookmarks: (List<VideoTimestampBookmark>) -> Unit,
    onUpdateChapters: (List<VideoChapterMarker>) -> Unit,
    onSeekTo: (Long) -> Unit,
    onOpenGuide: (() -> Unit)? = null,
    isPlaying: Boolean = false,
    onTogglePlayPause: (() -> Unit)? = null
) {
    val view = LocalView.current
    val isHighContrast = LocalHighContrast.current
    var noteDraft by remember { mutableStateOf("") }
    var chapterDraft by remember { mutableStateOf("") }
    val clampedPos = currentPositionMs.coerceIn(0L, durationMs.coerceAtLeast(1000L))

    SectionToolCard(
        title = "Bookmarks & Scene Chapters",
        subtitle = "Save timestamped notes and named scene chapters with prev/next jump buttons",
        isHighContrast = isHighContrast,
        modifier = Modifier.testTag("section_video_bookmarks_chapters"),
        onFeatureGuide = onOpenGuide,
        featureGuideTag = "btn_feature_guide_bookmarks_chapters"
    ) {
        if (onTogglePlayPause != null) {
            Button(
                onClick = { onTogglePlayPause() },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isPlaying) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                    contentColor = if (isPlaying) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_video_bookmarks_play_pause")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        stateDescription = if (isPlaying) "Playing" else "Paused"
                        contentDescription = if (isPlaying) {
                            "Pause playback at ${AccessibilityHelper.formatTimeSpoken(clampedPos)} to mark bookmark"
                        } else {
                            "Play from ${AccessibilityHelper.formatTimeSpoken(clampedPos)} to find bookmark position"
                        }
                    }
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (isPlaying) "Pause" else "Play",
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Text("Timestamp Bookmarks & Notes (${bookmarks.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Black)
        OutlinedTextField(
            value = noteDraft,
            onValueChange = { noteDraft = it },
            label = { Text("Bookmark Note") },
            placeholder = { Text("e.g. Retake intro or audio pop") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("input_bookmark_note")
                .semantics { contentDescription = "Bookmark note text" }
        )
        Button(
            onClick = {
                val note = noteDraft.trim().ifBlank { "Note at ${AccessibilityHelper.formatTimeVisual(clampedPos)}" }
                val updated = (bookmarks + VideoTimestampBookmark(timestampMs = clampedPos, note = note)).sortedBy { it.timestampMs }
                onUpdateBookmarks(updated)
                noteDraft = ""
                AccessibilityHelper.announceAction(view, message = "Saved bookmark at ${AccessibilityHelper.formatTimeSpoken(clampedPos)}")
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("btn_add_timestamp_bookmark")
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    contentDescription = "Add timestamp bookmark at ${AccessibilityHelper.formatTimeSpoken(clampedPos)}"
                }
        ) {
            Icon(Icons.Default.Bookmark, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Add Bookmark @ ${AccessibilityHelper.formatTimeVisual(clampedPos)}", fontWeight = FontWeight.Bold)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    val target = bookmarks.filter { it.timestampMs < clampedPos - 100L }.maxByOrNull { it.timestampMs }
                        ?: bookmarks.lastOrNull()
                    if (target != null) {
                        onSeekTo(target.timestampMs)
                        AccessibilityHelper.announceAction(view, message = "Bookmark ${target.note} at ${AccessibilityHelper.formatTimeSpoken(target.timestampMs)}")
                    }
                },
                enabled = bookmarks.isNotEmpty(),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_prev_bookmark")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Jump to previous bookmark"
                    }
            ) { Text("Prev Bookmark", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = {
                    val target = bookmarks.filter { it.timestampMs > clampedPos + 100L }.minByOrNull { it.timestampMs }
                        ?: bookmarks.firstOrNull()
                    if (target != null) {
                        onSeekTo(target.timestampMs)
                        AccessibilityHelper.announceAction(view, message = "Bookmark ${target.note} at ${AccessibilityHelper.formatTimeSpoken(target.timestampMs)}")
                    }
                },
                enabled = bookmarks.isNotEmpty(),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_next_bookmark")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Jump to next bookmark"
                    }
            ) { Text("Next Bookmark", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        }
        bookmarks.forEachIndexed { idx, bm ->
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = {
                        onSeekTo(bm.timestampMs)
                        AccessibilityHelper.announceAction(view, message = "Jumped to ${bm.note}")
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_jump_bookmark_$idx")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Jump to bookmark ${idx + 1}: ${bm.note} at ${AccessibilityHelper.formatTimeSpoken(bm.timestampMs)}"
                        }
                ) {
                    Text("${AccessibilityHelper.formatTimeVisual(bm.timestampMs)} — ${bm.note}", maxLines = 2)
                }
                IconButton(
                    onClick = { onUpdateBookmarks(bookmarks.filterNot { it.id == bm.id }) },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("btn_delete_bookmark_$idx")
                        .semantics {
                            role = Role.Button
                            contentDescription = "Delete bookmark ${idx + 1}: ${bm.note}"
                        }
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null)
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        Text("Scene & Chapter Markers (${chapterMarkers.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Black)
        OutlinedTextField(
            value = chapterDraft,
            onValueChange = { chapterDraft = it },
            label = { Text("Scene / Chapter Title") },
            placeholder = { Text("e.g. Chapter 1: Introduction") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("input_chapter_label")
                .semantics { contentDescription = "Scene chapter title" }
        )
        Button(
            onClick = {
                val title = chapterDraft.trim().ifBlank { "Chapter ${chapterMarkers.size + 1}" }
                val updated = (chapterMarkers + VideoChapterMarker(timestampMs = clampedPos, label = title)).sortedBy { it.timestampMs }
                onUpdateChapters(updated)
                chapterDraft = ""
                AccessibilityHelper.announceAction(view, message = "Added chapter $title at ${AccessibilityHelper.formatTimeSpoken(clampedPos)}")
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("btn_add_chapter_marker")
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    contentDescription = "Add scene chapter marker at ${AccessibilityHelper.formatTimeSpoken(clampedPos)}"
                }
        ) {
            Icon(Icons.Default.Flag, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Add Chapter Marker", fontWeight = FontWeight.Bold)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    val target = chapterMarkers.filter { it.timestampMs < clampedPos - 100L }.maxByOrNull { it.timestampMs }
                        ?: chapterMarkers.lastOrNull()
                    if (target != null) {
                        onSeekTo(target.timestampMs)
                        AccessibilityHelper.announceAction(view, message = "Chapter ${target.label}")
                    }
                },
                enabled = chapterMarkers.isNotEmpty(),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_prev_chapter")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Jump to previous scene chapter"
                    }
            ) { Text("Prev Chapter", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = {
                    val target = chapterMarkers.filter { it.timestampMs > clampedPos + 100L }.minByOrNull { it.timestampMs }
                        ?: chapterMarkers.firstOrNull()
                    if (target != null) {
                        onSeekTo(target.timestampMs)
                        AccessibilityHelper.announceAction(view, message = "Chapter ${target.label}")
                    }
                },
                enabled = chapterMarkers.isNotEmpty(),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_next_chapter")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Jump to next scene chapter"
                    }
            ) { Text("Next Chapter", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        }
        chapterMarkers.forEachIndexed { idx, ch ->
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = {
                        onSeekTo(ch.timestampMs)
                        AccessibilityHelper.announceAction(view, message = "Jumped to chapter ${ch.label}")
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_jump_chapter_$idx")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Jump to chapter ${ch.label} at ${AccessibilityHelper.formatTimeSpoken(ch.timestampMs)}"
                        }
                ) {
                    Text("${AccessibilityHelper.formatTimeVisual(ch.timestampMs)} — ${ch.label}", maxLines = 2)
                }
                IconButton(
                    onClick = { onUpdateChapters(chapterMarkers.filterNot { it.id == ch.id }) },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("btn_delete_chapter_$idx")
                        .semantics {
                            role = Role.Button
                            contentDescription = "Delete chapter ${ch.label}"
                        }
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VideoKeyframesTransitionsPanel(
    currentPositionMs: Long,
    durationMs: Long,
    keyframes: List<VideoKeyframe>,
    transitionSpec: VideoTransitionSpec,
    onUpdateKeyframes: (List<VideoKeyframe>) -> Unit,
    onUpdateTransitionSpec: (VideoTransitionSpec) -> Unit,
    onSeekTo: (Long) -> Unit,
    onOpenGuide: (() -> Unit)? = null
) {
    val view = LocalView.current
    val isHighContrast = LocalHighContrast.current
    val safeDur = durationMs.coerceAtLeast(1000L)
    val clampedPos = currentPositionMs.coerceIn(0L, safeDur)
    var selectedProperty by remember { mutableStateOf(VideoKeyframeProperty.OPACITY) }
    var draftValue by remember(selectedProperty) { mutableFloatStateOf(selectedProperty.defaultValue) }

    SectionToolCard(
        title = "Keyframes, Transitions & Crossfade",
        subtitle = "Animate opacity and zoom keyframes, clip transitions & audio crossfade",
        isHighContrast = isHighContrast,
        modifier = Modifier.testTag("section_video_keyframes_transitions"),
        onFeatureGuide = onOpenGuide,
        featureGuideTag = "btn_feature_guide_keyframes_transitions"
    ) {
        Text("Keyframe Animation (${keyframes.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Black)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            VideoKeyframeProperty.entries.forEach { prop ->
                val selected = selectedProperty == prop
                FilterChip(
                    selected = selected,
                    onClick = {
                        selectedProperty = prop
                        AccessibilityHelper.announceSelection(view, "Keyframe property", prop.label)
                    },
                    label = { Text(prop.label, fontWeight = FontWeight.Bold) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("chip_kf_prop_${prop.name.lowercase()}")
                        .accessibleChipSemantics("Keyframe property ${prop.label}", selected)
                )
            }
        }
        AccessibleEffectSlider(
            title = "${selectedProperty.label} Value",
            value = draftValue,
            onValueChange = { draftValue = it },
            valueRange = selectedProperty.minValue..selectedProperty.maxValue,
            step = 0.05f,
            displayValue = if (selectedProperty == VideoKeyframeProperty.OPACITY) "${(draftValue * 100).toInt()}%" else "${"%.2f".format(draftValue)}x",
            spokenDescription = "${selectedProperty.label} ${"%.2f".format(draftValue)}",
            testTag = "slider_keyframe_value"
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    val kf = VideoKeyframe(timestampMs = clampedPos, property = selectedProperty, value = draftValue)
                    val updated = (keyframes.filterNot { it.timestampMs == clampedPos && it.property == selectedProperty } + kf)
                        .sortedBy { it.timestampMs }
                    onUpdateKeyframes(updated)
                    AccessibilityHelper.announceAction(view, message = "Added ${selectedProperty.label} keyframe at ${AccessibilityHelper.formatTimeSpoken(clampedPos)}")
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_add_keyframe")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Add ${selectedProperty.label} keyframe at ${AccessibilityHelper.formatTimeSpoken(clampedPos)}"
                    }
            ) {
                Icon(Icons.Default.Animation, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add Keyframe", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = {
                    val presetKfs = listOf(
                        VideoKeyframe(timestampMs = 0L, property = VideoKeyframeProperty.OPACITY, value = 0.2f),
                        VideoKeyframe(timestampMs = minOf(1000L, safeDur / 3L), property = VideoKeyframeProperty.OPACITY, value = 1.0f),
                        VideoKeyframe(timestampMs = (safeDur - 1000L).coerceAtLeast(safeDur / 2L), property = VideoKeyframeProperty.OPACITY, value = 1.0f),
                        VideoKeyframe(timestampMs = safeDur, property = VideoKeyframeProperty.OPACITY, value = 0.2f)
                    )
                    onUpdateKeyframes(presetKfs)
                    AccessibilityHelper.announceAction(view, message = "Applied fade in and fade out keyframe preset")
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_keyframe_fade_preset")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Apply smooth opacity fade-in and fade-out keyframe preset"
                    }
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Fade Preset", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
        keyframes.forEachIndexed { idx, kf ->
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = { onSeekTo(kf.timestampMs) },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_jump_keyframe_$idx")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Jump to ${kf.property.label} keyframe value ${"%.2f".format(kf.value)} at ${AccessibilityHelper.formatTimeSpoken(kf.timestampMs)}"
                        }
                ) {
                    Text("${AccessibilityHelper.formatTimeVisual(kf.timestampMs)} • ${kf.property.label}: ${"%.2f".format(kf.value)}", maxLines = 2)
                }
                IconButton(
                    onClick = { onUpdateKeyframes(keyframes.filterNot { it.id == kf.id }) },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("btn_delete_keyframe_$idx")
                        .semantics {
                            role = Role.Button
                            contentDescription = "Remove keyframe ${idx + 1}"
                        }
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null)
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        Text("Transitions & Audio Crossfade", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Black)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            VideoTransitionType.entries.forEach { tType ->
                val selected = transitionSpec.type == tType
                FilterChip(
                    selected = selected,
                    onClick = {
                        onUpdateTransitionSpec(transitionSpec.copy(type = tType))
                        AccessibilityHelper.announceSelection(view, "Clip transition", tType.label)
                    },
                    label = { Text(tType.label, fontWeight = FontWeight.Bold) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("chip_transition_${tType.name.lowercase()}")
                        .accessibleChipSemantics("Transition ${tType.label}", selected)
                )
            }
        }
        AccessibleEffectSlider(
            title = "Transition Duration",
            value = transitionSpec.durationMs.toFloat(),
            onValueChange = { onUpdateTransitionSpec(transitionSpec.copy(durationMs = it.toLong().coerceIn(200L, 2000L))) },
            valueRange = 200f..2000f,
            step = 100f,
            displayValue = "${transitionSpec.durationMs} ms",
            spokenDescription = "${transitionSpec.durationMs} milliseconds transition duration",
            testTag = "slider_transition_duration_ms"
        )
        AccessibleEffectSlider(
            title = "Audio Crossfade Duration",
            value = transitionSpec.audioCrossfadeMs.toFloat(),
            onValueChange = { onUpdateTransitionSpec(transitionSpec.copy(audioCrossfadeMs = it.toLong().coerceIn(0L, 2000L))) },
            valueRange = 0f..2000f,
            step = 100f,
            displayValue = "${transitionSpec.audioCrossfadeMs} ms",
            spokenDescription = "${transitionSpec.audioCrossfadeMs} milliseconds audio crossfade",
            testTag = "slider_audio_crossfade_ms"
        )
    }
}

@Composable
fun VideoExportPreFlightSummaryCard(
    videoSession: VideoProjectSessionState?,
    selectedFormat: VideoFormatOption,
    selectedResolution: VideoResolutionPreset,
    selectedQuality: CompressorQuality,
    modifier: Modifier = Modifier
) {
    val preset = remember(selectedResolution, selectedQuality) {
        VideoExportQualityPreset.entries.firstOrNull {
            it.resolutionPreset == selectedResolution && it.compressorQuality == selectedQuality
        } ?: VideoExportQualityPreset.entries.firstOrNull {
            it.resolutionPreset == selectedResolution
        }
    }
    val durationMs = videoSession?.durationMs ?: 0L
    val lockedCount = videoSession?.timelineTracks?.count { it.isLocked } ?: 0
    val cutsCount = videoSession?.cutSegments?.size ?: 0
    val kfCount = videoSession?.keyframes?.size ?: 0
    val chapterCount = videoSession?.chapterMarkers?.size ?: 0
    val speedLabel = videoSession?.let { "${"%.2f".format(it.selectedSpeed)}x" } ?: "1.00x"
    val estMb = ((durationMs / 1000.0) * (selectedQuality.bitrateBps / 8_000_000.0)).coerceAtLeast(0.2)

    val summaryLines = listOf(
        "Quality: ${preset?.title ?: "${selectedResolution.label} (${selectedQuality.label})"}",
        "Format: ${selectedFormat.label} • Est. Size: ${"%.1f".format(estMb)} MB",
        "Duration: ${AccessibilityHelper.formatTimeVisual(durationMs)} • Speed: $speedLabel",
        "Active Edits: $cutsCount cut(s), $kfCount keyframe(s), $chapterCount chapter(s), $lockedCount locked track(s)"
    )

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("card_export_preflight_summary")
            .semantics(mergeDescendants = true) {
                contentDescription = "Export Pre-Flight Summary. ${summaryLines.joinToString(". ")}"
            },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text("Export Pre-Flight Summary", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Black)
            summaryLines.forEach { line ->
                Text(line, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
