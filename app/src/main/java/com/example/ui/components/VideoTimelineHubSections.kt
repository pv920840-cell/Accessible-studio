package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.example.video.VideoStudioFeatureButton
import com.example.video.VideoTimelineTrackState

private data class TimelineHubToolAction(
    val label: String,
    val subtitle: String,
    val tag: String,
    val spokenDescription: String,
    val icon: ImageVector,
    val onClick: () -> Unit
)

@Composable
fun VideoTimelineHubToolSections(
    tracks: List<VideoTimelineTrackState>,
    rippleEditEnabled: Boolean,
    queuedEditsCount: Int,
    queuedEditsSummary: List<String>,
    appliedEditsReadyToExport: Boolean,
    isHighContrast: Boolean,
    onOpenToolShortcut: (VideoStudioFeatureButton) -> Unit,
    onToggleRippleEdit: (Boolean) -> Unit,
    onJumpNextSpeech: () -> Unit,
    onJumpNextSilence: () -> Unit,
    onCycleTrackLockOrMute: () -> Unit,
    onApplyAllQueued: () -> Unit,
    onExportWithQuality: () -> Unit
) {
    val view = LocalView.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("timeline_hub_grouped_tools"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Timeline Hub Tools",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Black,
            modifier = Modifier
                .testTag("txt_timeline_hub_tools_heading")
                .semantics { heading() }
        )

        // Section 1: Cut, Trim & Split
        CollapsibleTimelineHubGroup(
            title = "Cut, Trim & Split",
            subtitle = "Open any cutting tool; Apply to Queue Edits returns straight here",
            sectionTag = "section_timeline_hub_cut_trim",
            toggleTag = "btn_toggle_timeline_group_cut_trim",
            isHighContrast = isHighContrast,
            actions = listOf(
                TimelineHubToolAction(
                    label = "Video Trimmer",
                    subtitle = "Set Start & End",
                    tag = "btn_hub_shortcut_trimmer",
                    spokenDescription = "Open Video Trimmer. After Apply to Queue Edits you return to Multi-Track Timeline.",
                    icon = Icons.Default.ContentCut,
                    onClick = { onOpenToolShortcut(VideoStudioFeatureButton.TRIMMER) }
                ),
                TimelineHubToolAction(
                    label = "Multi Trim",
                    subtitle = "Highlight Ranges",
                    tag = "btn_hub_shortcut_multi_trim",
                    spokenDescription = "Open Multi Trim highlight selector.",
                    icon = Icons.Default.ContentCut,
                    onClick = { onOpenToolShortcut(VideoStudioFeatureButton.MULTI_TRIM) }
                ),
                TimelineHubToolAction(
                    label = "Delete Part",
                    subtitle = "Cut Middle",
                    tag = "btn_hub_shortcut_delete_part",
                    spokenDescription = "Open Delete Part middle cut tool.",
                    icon = Icons.Default.DeleteSweep,
                    onClick = { onOpenToolShortcut(VideoStudioFeatureButton.DELETE_PART) }
                ),
                TimelineHubToolAction(
                    label = "Multi Delete",
                    subtitle = "Cut Multiple",
                    tag = "btn_hub_shortcut_multi_delete",
                    spokenDescription = "Open Multi Delete tool.",
                    icon = Icons.Default.DeleteSweep,
                    onClick = { onOpenToolShortcut(VideoStudioFeatureButton.MULTI_DELETE) }
                ),
                TimelineHubToolAction(
                    label = "Splitter",
                    subtitle = "Manual Split Points",
                    tag = "btn_hub_shortcut_splitter",
                    spokenDescription = "Open Splitter to mark split points.",
                    icon = Icons.Default.ViewAgenda,
                    onClick = { onOpenToolShortcut(VideoStudioFeatureButton.SPLITTER) }
                ),
                TimelineHubToolAction(
                    label = "Auto Splitter",
                    subtitle = "Length, Count or MB",
                    tag = "btn_hub_shortcut_auto_splitter",
                    spokenDescription = "Open Auto Splitter.",
                    icon = Icons.Default.AutoAwesome,
                    onClick = { onOpenToolShortcut(VideoStudioFeatureButton.AUTO_SPLITTER) }
                ),
                TimelineHubToolAction(
                    label = "Silence Remover",
                    subtitle = "Remove Silence",
                    tag = "btn_hub_shortcut_silence_trimmer",
                    spokenDescription = "Open the Silence Remover and the Remove Silence scanner.",
                    icon = Icons.Default.VolumeOff,
                    onClick = { onOpenToolShortcut(VideoStudioFeatureButton.SILENCE_REMOVER) }
                ),
                TimelineHubToolAction(
                    label = "Non-Destructive Cutter",
                    subtitle = "Cut without re-encoding",
                    tag = "btn_hub_shortcut_cutter",
                    spokenDescription = "Open Non-Destructive Cutter. After Apply to Queue Edits you return to Multi-Track Timeline.",
                    icon = Icons.Default.ContentCut,
                    onClick = { onOpenToolShortcut(VideoStudioFeatureButton.CUTTER) }
                ),
                TimelineHubToolAction(
                    label = "Snapshot & Glimpse",
                    subtitle = "Still frame or short clip",
                    tag = "btn_hub_shortcut_snapshot",
                    spokenDescription = "Open Snapshot and Glimpse to save a still frame or a short clip.",
                    icon = Icons.Default.AutoAwesome,
                    onClick = { onOpenToolShortcut(VideoStudioFeatureButton.SNAPSHOT_GLIMPSE) }
                ),
                TimelineHubToolAction(
                    label = "Video Merger",
                    subtitle = "Join clips into one",
                    tag = "btn_hub_shortcut_merger",
                    spokenDescription = "Open Video Merger to join clips into one file.",
                    icon = Icons.Default.Animation,
                    onClick = { onOpenToolShortcut(VideoStudioFeatureButton.MERGER) }
                ),
                TimelineHubToolAction(
                    label = "Slideshow & Blank Clip",
                    subtitle = "Build a clip from pictures",
                    tag = "btn_hub_shortcut_slideshow",
                    spokenDescription = "Open Slideshow and Blank Clip to build a clip from pictures or from nothing.",
                    icon = Icons.Default.ViewAgenda,
                    onClick = { onOpenToolShortcut(VideoStudioFeatureButton.SLIDESHOW_BLANK) }
                )
            )
        )

        // Section 2: Audio, Music & Voice
        CollapsibleTimelineHubGroup(
            title = "Audio, Music & Voice",
            subtitle = "Repeat loop music, voiceover with auto-ducking, mix levels & noise cleanup",
            sectionTag = "section_timeline_hub_audio_music",
            toggleTag = "btn_toggle_timeline_group_audio_music",
            isHighContrast = isHighContrast,
            actions = listOf(
                TimelineHubToolAction(
                    label = "Background Music / Repeat Loop",
                    subtitle = "Loop to Video End",
                    tag = "btn_hub_shortcut_music_loop",
                    spokenDescription = "Open Background Music and Repeat Loop with Auto Ducking.",
                    icon = Icons.Default.Repeat,
                    onClick = { onOpenToolShortcut(VideoStudioFeatureButton.MULTI_MUSIC) }
                ),
                TimelineHubToolAction(
                    label = "Voiceover & Auto-Ducking",
                    subtitle = "Mic Narration",
                    tag = "btn_hub_shortcut_voiceover_ducking",
                    spokenDescription = "Open Voiceover Narration Recorder and Auto-Ducking.",
                    icon = Icons.Default.RecordVoiceOver,
                    onClick = { onOpenToolShortcut(VideoStudioFeatureButton.NARRATION) }
                ),
                TimelineHubToolAction(
                    label = "Text to Speech",
                    subtitle = "Type words, pick a voice",
                    tag = "btn_hub_shortcut_text_to_speech",
                    spokenDescription = "Open Text to Speech. Type the words, choose any voice on this phone, hear it, then add it to its own track.",
                    icon = Icons.Default.RecordVoiceOver,
                    onClick = { onOpenToolShortcut(VideoStudioFeatureButton.TEXT_TO_SPEECH) }
                ),
                TimelineHubToolAction(
                    label = "Automatic Captions",
                    subtitle = "Words from the sound",
                    tag = "btn_hub_shortcut_captions",
                    spokenDescription = "Open Automatic Captions. Write captions from the video's own sound and review every one.",
                    icon = Icons.Default.Subtitles,
                    onClick = { onOpenToolShortcut(VideoStudioFeatureButton.CAPTIONS) }
                ),
                TimelineHubToolAction(
                    label = "Mix & Audio Levels",
                    subtitle = "Volume, Mute, Replace",
                    tag = "btn_hub_shortcut_audio_levels",
                    spokenDescription = "Open Mix, Audio Levels, Mute and Replace Audio controls.",
                    icon = Icons.Default.AudioFile,
                    onClick = { onOpenToolShortcut(VideoStudioFeatureButton.AUDIO_MANAGER) }
                ),
                TimelineHubToolAction(
                    label = "Noise & Pitch Controls",
                    subtitle = "Spectral Clean & Speed Pitch",
                    tag = "btn_hub_shortcut_noise_pitch",
                    spokenDescription = "Open Noise Reducer and Audio Clarity controls.",
                    icon = Icons.Default.Tune,
                    onClick = { onOpenToolShortcut(VideoStudioFeatureButton.NOISE_REDUCER) }
                ),
                TimelineHubToolAction(
                    label = "Sound Effects",
                    subtitle = "Stingers & Freeze",
                    tag = "btn_hub_shortcut_sound_effects",
                    spokenDescription = "Open Sound Effects overlay tool.",
                    icon = Icons.Default.LibraryMusic,
                    onClick = { onOpenToolShortcut(VideoStudioFeatureButton.SOUND_EFFECTS) }
                ),
                TimelineHubToolAction(
                    label = "Video to Audio",
                    subtitle = "Take the sound out",
                    tag = "btn_hub_shortcut_video_to_audio",
                    spokenDescription = "Open Video to Audio to save the video's sound as an audio file.",
                    icon = Icons.Default.AudioFile,
                    onClick = { onOpenToolShortcut(VideoStudioFeatureButton.VIDEO_TO_AUDIO) }
                )
            )
        )

        // Section 3: Navigation, Tracks & Markers
        val lockedCount = tracks.count { it.isLocked }
        val mutedCount = tracks.count { it.isMuted }
        CollapsibleTimelineHubGroup(
            title = "Navigation, Tracks & Markers",
            subtitle = "Ripple edit, speech or silence jumps, track locks, bookmarks & chapters",
            sectionTag = "section_timeline_hub_nav_tracks",
            toggleTag = "btn_toggle_timeline_group_nav_tracks",
            isHighContrast = isHighContrast,
            actions = listOf(
                TimelineHubToolAction(
                    label = if (rippleEditEnabled) "Ripple Edit: On" else "Ripple Edit: Off",
                    subtitle = "Toggle Ripple Mode",
                    tag = "btn_hub_shortcut_ripple_edit",
                    spokenDescription = "Ripple Edit mode currently ${if (rippleEditEnabled) "On" else "Off"}. Double tap to toggle.",
                    icon = Icons.Default.ContentCut,
                    onClick = {
                        val next = !rippleEditEnabled
                        onToggleRippleEdit(next)
                        AccessibilityHelper.announceStateChange(view, "Ripple Edit Mode", next)
                    }
                ),
                TimelineHubToolAction(
                    label = "Speech / Silence Jump",
                    subtitle = "Jump to Next Speech",
                    tag = "btn_hub_shortcut_speech_jump",
                    spokenDescription = "Jump playhead to next speech segment.",
                    icon = Icons.Default.GraphicEq,
                    onClick = onJumpNextSpeech
                ),
                TimelineHubToolAction(
                    label = "Jump to Next Silence",
                    subtitle = "Find Silent Pause",
                    tag = "btn_hub_shortcut_silence_jump",
                    spokenDescription = "Jump playhead to next silent pause.",
                    icon = Icons.Default.VolumeOff,
                    onClick = onJumpNextSilence
                ),
                TimelineHubToolAction(
                    label = "Track Lock / Mute",
                    subtitle = "$lockedCount locked, $mutedCount muted",
                    tag = "btn_hub_shortcut_track_lock_mute",
                    spokenDescription = "Track Lock and Mute status: $lockedCount locked, $mutedCount muted. Double tap to cycle original audio mute.",
                    icon = Icons.Default.Lock,
                    onClick = onCycleTrackLockOrMute
                ),
                TimelineHubToolAction(
                    label = "Bookmarks & Chapters",
                    subtitle = "Timestamps & Scenes",
                    tag = "btn_hub_shortcut_bookmarks_chapters",
                    spokenDescription = "Open Bookmarks and Chapters tool.",
                    icon = Icons.Default.Bookmarks,
                    onClick = { onOpenToolShortcut(VideoStudioFeatureButton.BOOKMARKS_CHAPTERS) }
                )
            )
        )

        // Section 4: Visual, Effects & Output
        CollapsibleTimelineHubGroup(
            title = "Visual, Effects & Output",
            subtitle = "Filters, VFX, keyframes, speed, queue review, Apply to All & Quality Export",
            sectionTag = "section_timeline_hub_visual_output",
            toggleTag = "btn_toggle_timeline_group_visual_output",
            isHighContrast = isHighContrast,
            actions = listOf(
                TimelineHubToolAction(
                    label = "Color Filters",
                    subtitle = "Cinematography Grades",
                    tag = "btn_hub_shortcut_color_filters",
                    spokenDescription = "Open Color Filters tool.",
                    icon = Icons.Default.ColorLens,
                    onClick = { onOpenToolShortcut(VideoStudioFeatureButton.COLOR_FILTERS) }
                ),
                TimelineHubToolAction(
                    label = "VFX Effects",
                    subtitle = "Vignette, VHS, Scan",
                    tag = "btn_hub_shortcut_vfx_effects",
                    spokenDescription = "Open VFX Effects tool.",
                    icon = Icons.Default.AutoAwesome,
                    onClick = { onOpenToolShortcut(VideoStudioFeatureButton.VFX_EFFECTS) }
                ),
                TimelineHubToolAction(
                    label = "Picture in Picture",
                    subtitle = "Second video, in a corner",
                    tag = "btn_hub_shortcut_picture_in_picture",
                    spokenDescription = "Open Picture in Picture, where a second video plays small over the main picture.",
                    icon = Icons.Default.Animation,
                    onClick = { onOpenToolShortcut(VideoStudioFeatureButton.IMAGE_OVERLAY) }
                ),
                TimelineHubToolAction(
                    label = "Speed Ramp",
                    subtitle = "One speed to another",
                    tag = "btn_hub_shortcut_speed_ramp",
                    spokenDescription = "Open the Speed Changer, where the ramp start and end speeds live.",
                    icon = Icons.Default.Speed,
                    onClick = { onOpenToolShortcut(VideoStudioFeatureButton.SPEED_CHANGER) }
                ),
                TimelineHubToolAction(
                    label = "Stabilisation",
                    subtitle = "Smooth hand shake",
                    tag = "btn_hub_shortcut_stabilisation",
                    spokenDescription = "Open the Transform panel, where Stabilisation has Off, Low, Medium and High.",
                    icon = Icons.Default.Tune,
                    onClick = { onOpenToolShortcut(VideoStudioFeatureButton.SPEED_CHANGER) }
                ),
                TimelineHubToolAction(
                    label = "Keyframes & Transitions",
                    subtitle = "Motion & Crossfade",
                    tag = "btn_hub_shortcut_keyframes_transitions",
                    spokenDescription = "Open Keyframes and Transitions tool.",
                    icon = Icons.Default.Animation,
                    onClick = { onOpenToolShortcut(VideoStudioFeatureButton.KEYFRAMES_TRANSITIONS) }
                ),
                TimelineHubToolAction(
                    label = "Speed Changer",
                    subtitle = "0.25x–4.0x & Pitch",
                    tag = "btn_hub_shortcut_speed_changer",
                    spokenDescription = "Open Variable Speed Changer tool.",
                    icon = Icons.Default.Speed,
                    onClick = { onOpenToolShortcut(VideoStudioFeatureButton.SPEED_CHANGER) }
                )
            )
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("card_timeline_hub_queue_status"),
                colors = CardDefaults.cardColors(
                    containerColor = if (isHighContrast) Color(0xFF161616) else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val statusLabel = when {
                        queuedEditsCount > 0 -> "Queue Status: $queuedEditsCount pending edit${if (queuedEditsCount == 1) "" else "s"}"
                        appliedEditsReadyToExport -> "Queue Status: 0 pending — applied & ready to export"
                        else -> "Queue Status: 0 pending"
                    }
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier
                            .testTag("txt_timeline_hub_queue_status")
                            .semantics {
                                contentDescription = statusLabel
                            }
                    )
                    if (queuedEditsSummary.isNotEmpty()) {
                        queuedEditsSummary.forEach { summaryLine ->
                            Text(
                                text = "• $summaryLine",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                AccessibilityHelper.announceAction(
                                    view,
                                    message = if (queuedEditsCount > 0) {
                                        "Applying all $queuedEditsCount queued edits"
                                    } else {
                                        "No pending edits in queue"
                                    }
                                )
                                onApplyAllQueued()
                            },
                            enabled = queuedEditsCount > 0,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_timeline_hub_apply_all")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    stateDescription = if (queuedEditsCount > 0) "$queuedEditsCount pending" else "Empty"
                                    contentDescription = "Apply to All queued edits ($queuedEditsCount pending)"
                                },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Apply to All ($queuedEditsCount)",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Black
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                AccessibilityHelper.announceAction(view, message = "Opening Export quality selection")
                                onExportWithQuality()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_timeline_hub_export")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Export Video and Choose Quality"
                                },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (appliedEditsReadyToExport && !isHighContrast) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                } else {
                                    Color.Transparent
                                }
                            )
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Export (Quality)",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }
                }
            }
        }

        // Overlays and text: one step from the timeline, so nothing needs the project screen
        CollapsibleTimelineHubGroup(
            title = "Overlays and Text",
            subtitle = "Text, blur and burned in subtitles, without leaving the timeline",
            sectionTag = "section_timeline_hub_overlays_text",
            toggleTag = "btn_toggle_timeline_group_overlays_text",
            isHighContrast = isHighContrast,
            actions = listOf(
                TimelineHubToolAction(
                    label = "Text Overlay Studio",
                    subtitle = "Words over the picture",
                    tag = "btn_hub_shortcut_text_overlay",
                    spokenDescription = "Open Text Overlay Studio to put words over the picture.",
                    icon = Icons.Default.Tune,
                    onClick = { onOpenToolShortcut(VideoStudioFeatureButton.TEXT_OVERLAY) }
                ),
                TimelineHubToolAction(
                    label = "Blur & Mosaic",
                    subtitle = "Hide a face or a detail",
                    tag = "btn_hub_shortcut_blur_mosaic",
                    spokenDescription = "Open Blur and Mosaic to hide part of the picture.",
                    icon = Icons.Default.ColorLens,
                    onClick = { onOpenToolShortcut(VideoStudioFeatureButton.BLUR_MOSAIC) }
                ),
                TimelineHubToolAction(
                    label = "Burn Subtitles",
                    subtitle = "Words into the file",
                    tag = "btn_hub_shortcut_burn_subtitles",
                    spokenDescription = "Open Burn Subtitles to write the caption words into the video file.",
                    icon = Icons.Default.ViewAgenda,
                    onClick = { onOpenToolShortcut(VideoStudioFeatureButton.SUBTITLES) }
                )
            )
        )

        // Transform: size, shape and orientation
        CollapsibleTimelineHubGroup(
            title = "Transform",
            subtitle = "Resize, aspect ratio, and rotate, flip or reverse a clip",
            sectionTag = "section_timeline_hub_transform",
            toggleTag = "btn_toggle_timeline_group_transform",
            isHighContrast = isHighContrast,
            actions = listOf(
                TimelineHubToolAction(
                    label = "Resize & Resolution",
                    subtitle = "Pick the output size",
                    tag = "btn_hub_shortcut_resize",
                    spokenDescription = "Open Resize and Resolution to choose the size of the exported video.",
                    icon = Icons.Default.Tune,
                    onClick = { onOpenToolShortcut(VideoStudioFeatureButton.RESIZE_RESOLUTION) }
                ),
                TimelineHubToolAction(
                    label = "Aspect Ratio",
                    subtitle = "Fit or fill the frame",
                    tag = "btn_hub_shortcut_aspect_ratio",
                    spokenDescription = "Open Aspect Ratio to fit or fill the frame.",
                    icon = Icons.Default.ViewAgenda,
                    onClick = { onOpenToolShortcut(VideoStudioFeatureButton.ASPECT_RATIO) }
                ),
                TimelineHubToolAction(
                    label = "Rotate, Flip & Reverse",
                    subtitle = "Turn a clip around",
                    tag = "btn_hub_shortcut_rotate_flip",
                    spokenDescription = "Open Rotate, Flip and Reverse.",
                    icon = Icons.Default.Animation,
                    onClick = { onOpenToolShortcut(VideoStudioFeatureButton.ROTATE_FLIP_REVERSE) }
                )
            )
        )

        // Convert and Export: output jobs, kept together
        CollapsibleTimelineHubGroup(
            title = "Convert and Export",
            subtitle = "Compress, convert, pull frames out, and read or write the file's tags",
            sectionTag = "section_timeline_hub_convert_export",
            toggleTag = "btn_toggle_timeline_group_convert_export",
            isHighContrast = isHighContrast,
            actions = listOf(
                TimelineHubToolAction(
                    label = "Video Compressor",
                    subtitle = "Smaller file",
                    tag = "btn_hub_shortcut_video_compressor",
                    spokenDescription = "Open Video Compressor to make a smaller file.",
                    icon = Icons.Default.Download,
                    onClick = { onOpenToolShortcut(VideoStudioFeatureButton.VIDEO_COMPRESSOR) }
                ),
                TimelineHubToolAction(
                    label = "Format Converter",
                    subtitle = "MP4 and others",
                    tag = "btn_hub_shortcut_format_converter",
                    spokenDescription = "Open Format Converter to change the file format.",
                    icon = Icons.Default.Download,
                    onClick = { onOpenToolShortcut(VideoStudioFeatureButton.FORMAT_CONVERTER) }
                ),
                TimelineHubToolAction(
                    label = "GIF & Frame Extractor",
                    subtitle = "GIF or still frames",
                    tag = "btn_hub_shortcut_gif_frames",
                    spokenDescription = "Open GIF and Frame Extractor.",
                    icon = Icons.Default.Download,
                    onClick = { onOpenToolShortcut(VideoStudioFeatureButton.GIF_FRAME_EXTRACTOR) }
                ),
                TimelineHubToolAction(
                    label = "Metadata & Tags",
                    subtitle = "Title, artist, album",
                    tag = "btn_hub_shortcut_metadata",
                    spokenDescription = "Open Metadata and Tags to read or change the title, artist and album.",
                    icon = Icons.Default.Tune,
                    onClick = { onOpenToolShortcut(VideoStudioFeatureButton.METADATA_TAGS) }
                )
            )
        )
    }
}

@Composable
private fun CollapsibleTimelineHubGroup(
    title: String,
    subtitle: String,
    sectionTag: String,
    toggleTag: String,
    isHighContrast: Boolean,
    actions: List<TimelineHubToolAction>,
    footerContent: (@Composable () -> Unit)? = null
) {
    val view = LocalView.current
    var expanded by remember { mutableStateOf(true) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(sectionTag),
        colors = CardDefaults.cardColors(
            containerColor = if (isHighContrast) Color(0xFF0E0E0E) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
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
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color.Transparent,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag(toggleTag)
                    .clickable(role = Role.Button) {
                        expanded = !expanded
                        AccessibilityHelper.announceAction(
                            view,
                            message = "$title section ${if (expanded) "expanded" else "collapsed"}"
                        )
                    }
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        stateDescription = if (expanded) "Expanded" else "Collapsed"
                        contentDescription = "$title tools section. $subtitle. Double tap to ${if (expanded) "collapse" else "expand"}."
                    }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.semantics { heading() }
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            if (expanded) {
                val pairs = actions.chunked(2)
                pairs.forEach { rowActions ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowActions.forEach { action ->
                            TimelineHubToolButton(
                                action = action,
                                isHighContrast = isHighContrast,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (rowActions.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
                footerContent?.invoke()
            }
        }
    }
}

@Composable
private fun TimelineHubToolButton(
    action: TimelineHubToolAction,
    isHighContrast: Boolean,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    OutlinedButton(
        onClick = { action.onClick() },
        modifier = modifier
            .heightIn(min = 54.dp)
            .testTag(action.tag)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = "${action.label}. ${action.spokenDescription}"
            },
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            if (isHighContrast) 2.dp else 1.dp,
            if (isHighContrast) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        ),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = action.icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    text = action.label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2
                )
                Text(
                    text = action.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2
                )
            }
        }
    }
}
