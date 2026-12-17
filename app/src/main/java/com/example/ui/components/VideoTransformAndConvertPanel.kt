package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Gif
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.accessibility.AccessibilityHelper
import com.example.accessibility.accessibleChipSemantics
import com.example.accessibility.accessibleToggleRow
import com.example.ui.theme.LocalHighContrast
import com.example.video.AspectRatioFitMode
import com.example.video.CompressorQuality
import com.example.video.VideoAspectRatio
import com.example.video.VideoFormatOption
import com.example.video.VideoMetadataDetails
import com.example.video.StabilizationLevel
import com.example.video.VideoResolutionPreset
import com.example.video.VideoRotation
import com.example.video.VideoStudioFeatureButton
import com.example.video.VideoToolSection
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VideoTransformPanel(
    selectedSpeed: Float,
    pitchCorrect: Boolean,
    onChangeSpeed: (Float) -> Unit,
    onTogglePitchCorrect: (Boolean) -> Unit,
    speedRampStart: Float = 1.0f,
    speedRampEnd: Float = 1.0f,
    onChangeSpeedRampStart: (Float) -> Unit = {},
    onChangeSpeedRampEnd: (Float) -> Unit = {},
    stabilization: StabilizationLevel = StabilizationLevel.OFF,
    onSelectStabilization: (StabilizationLevel) -> Unit = {},
    resolutionPreset: VideoResolutionPreset,
    customWidth: Int,
    customHeight: Int,
    lockAspectRatio: Boolean,
    onSelectResolution: (VideoResolutionPreset) -> Unit,
    onUpdateCustomResolution: (Int, Int, Boolean) -> Unit,
    aspectRatio: VideoAspectRatio,
    aspectFitMode: AspectRatioFitMode,
    onSelectAspectRatio: (VideoAspectRatio) -> Unit,
    onSelectAspectFitMode: (AspectRatioFitMode) -> Unit,
    rotation: VideoRotation,
    flipH: Boolean,
    flipV: Boolean,
    reverseVideo: Boolean,
    onSelectRotation: (VideoRotation) -> Unit,
    onToggleFlipH: (Boolean) -> Unit,
    onToggleFlipV: (Boolean) -> Unit,
    onToggleReverseVideo: (Boolean) -> Unit,
    initialFocusedFeature: VideoStudioFeatureButton? = null,
    showSectionFeatureButtons: Boolean = true
) {
    val view = LocalView.current
    val isHighContrast = LocalHighContrast.current
    var focusedFeature by remember(initialFocusedFeature) { mutableStateOf(initialFocusedFeature) }
    var guideTopic by remember { mutableStateOf<FeatureGuideTopic?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (showSectionFeatureButtons) {
            VideoFeatureButtonStrip(
                features = VideoStudioFeatureButton.forSection(VideoToolSection.TRANSFORM),
                selectedFeature = focusedFeature,
                onSelectFeature = { focusedFeature = it },
                isHighContrast = isHighContrast
            )
        }

        if (focusedFeature == null || focusedFeature == VideoStudioFeatureButton.SPEED_CHANGER) {
            SectionToolCard(
                title = "Speed Changer",
                subtitle = "Adjust video playback speed from 0.25x to 4.0x with optional Pitch Lock",
                isHighContrast = isHighContrast,
                onFeatureGuide = { guideTopic = FeatureGuideTopic.VIDEO_SPEED_CHANGER },
                featureGuideTag = "btn_feature_guide_speed"
            ) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
                        val selected = abs(selectedSpeed - spd) < 0.05f
                        FilterChip(
                            selected = selected,
                            onClick = {
                                onChangeSpeed(spd)
                                AccessibilityHelper.announceSelection(view, "Video speed", "${spd}x")
                            },
                            label = { Text("${spd}x", fontWeight = FontWeight.Bold) },
                            modifier = Modifier.accessibleChipSemantics("Speed ${spd}x", selected)
                        )
                    }
                }

                val safeSpeed = selectedSpeed.coerceIn(0.25f, 4.0f)
                AccessibleEffectSlider(
                    title = "Playback Speed",
                    value = safeSpeed,
                    onValueChange = { onChangeSpeed(it.coerceIn(0.25f, 4.0f)) },
                    valueRange = 0.25f..4.0f,
                    step = 0.05f,
                    displayValue = "${"%.2f".format(safeSpeed)}x",
                    spokenDescription = "Video speed ${"%.2f".format(safeSpeed)} times",
                    testTag = "slider_video_speed"
                )

                val rampStartSafe = speedRampStart.coerceIn(0.25f, 4.0f)
                val rampEndSafe = speedRampEnd.coerceIn(0.25f, 4.0f)
                val rampOn = abs(rampStartSafe - 1f) >= 0.03f || abs(rampEndSafe - 1f) >= 0.03f
                Text(
                    text = if (rampOn) {
                        "Speed ramp on: the clip starts at ${"%.2f".format(rampStartSafe)} times and ends at ${"%.2f".format(rampEndSafe)} times. The single speed above is not used while the ramp is on."
                    } else {
                        "Speed ramp off. The single speed above is used."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth()
                )
                AccessibleEffectSlider(
                    title = "Ramp start speed",
                    value = rampStartSafe,
                    onValueChange = { onChangeSpeedRampStart(it.coerceIn(0.25f, 4.0f)) },
                    valueRange = 0.25f..4.0f,
                    step = 0.05f,
                    displayValue = "${"%.2f".format(rampStartSafe)}x",
                    spokenDescription = "Ramp start speed ${"%.2f".format(rampStartSafe)} times, the speed the clip starts at",
                    testTag = "slider_speed_ramp_start"
                )
                AccessibleEffectSlider(
                    title = "Ramp end speed",
                    value = rampEndSafe,
                    onValueChange = { onChangeSpeedRampEnd(it.coerceIn(0.25f, 4.0f)) },
                    valueRange = 0.25f..4.0f,
                    step = 0.05f,
                    displayValue = "${"%.2f".format(rampEndSafe)}x",
                    spokenDescription = "Ramp end speed ${"%.2f".format(rampEndSafe)} times, the speed the clip ends at",
                    testTag = "slider_speed_ramp_end"
                )
                Text(
                    text = "Stabilisation smooths hand shake and crops the edges a little: ${stabilization.label.lowercase()} crops ${(stabilization.cropPercent * 100).toInt()} percent.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    StabilizationLevel.values().forEach { level ->
                        val selected = stabilization == level
                        FilterChip(
                            selected = selected,
                            onClick = {
                                onSelectStabilization(level)
                                AccessibilityHelper.announceSelection(view, "Stabilisation", level.label)
                            },
                            label = { Text(level.label, fontWeight = FontWeight.Bold) },
                            modifier = Modifier.accessibleChipSemantics("Stabilisation ${level.label}", selected)
                        )
                    }
                }
                OutlinedButton(
                    onClick = {
                        onChangeSpeedRampStart(1.0f)
                        onChangeSpeedRampEnd(1.0f)
                        AccessibilityHelper.announceAction(view, null, "Speed ramp off, back to the single speed")
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("btn_speed_ramp_off")
                ) {
                    Text("No ramp", fontWeight = FontWeight.Bold)
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .accessibleToggleRow(view, "Preserve Pitch", pitchCorrect) { onTogglePitchCorrect(it) },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Preserve Audio Pitch", fontWeight = FontWeight.Bold)
                    Switch(
                        checked = pitchCorrect,
                        onCheckedChange = onTogglePitchCorrect,
                        modifier = Modifier
                            .testTag("switch_video_pitch_lock")
                            .semantics {
                                contentDescription = "Preserve Audio Pitch"
                                stateDescription = if (pitchCorrect) "On" else "Off"
                            }
                    )
                }
            }
        }

        if (focusedFeature == null || focusedFeature == VideoStudioFeatureButton.RESIZE_RESOLUTION) {
            SectionToolCard(
                title = "Resize & Resolution",
                subtitle = "Scale video output for social platforms or compact sharing",
                isHighContrast = isHighContrast,
                onFeatureGuide = { guideTopic = FeatureGuideTopic.VIDEO_RESIZE_RESOLUTION },
                featureGuideTag = "btn_feature_guide_resize"
            ) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    VideoResolutionPreset.entries.forEach { preset ->
                        val selected = resolutionPreset == preset
                        FilterChip(
                            selected = selected,
                            onClick = {
                                onSelectResolution(preset)
                                AccessibilityHelper.announceSelection(view, "Resolution preset", preset.label)
                            },
                            label = { Text(preset.label) },
                            modifier = Modifier.accessibleChipSemantics(preset.label, selected)
                        )
                    }
                }
                if (resolutionPreset == VideoResolutionPreset.CUSTOM) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = customWidth.toString(),
                            onValueChange = { onUpdateCustomResolution(it.toIntOrNull() ?: customWidth, customHeight, lockAspectRatio) },
                            label = { Text("Width") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = customHeight.toString(),
                            onValueChange = { onUpdateCustomResolution(customWidth, it.toIntOrNull() ?: customHeight, lockAspectRatio) },
                            label = { Text("Height") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        if (focusedFeature == null || focusedFeature == VideoStudioFeatureButton.ASPECT_RATIO) {
            SectionToolCard(
                title = "Aspect Ratio & Framing",
                subtitle = "Format video frame for YouTube 16:9, Reels 9:16, or Square 1:1",
                isHighContrast = isHighContrast,
                onFeatureGuide = { guideTopic = FeatureGuideTopic.VIDEO_ASPECT_RATIO },
                featureGuideTag = "btn_feature_guide_aspect_ratio"
            ) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    VideoAspectRatio.entries.forEach { ratio ->
                        val selected = aspectRatio == ratio
                        FilterChip(
                            selected = selected,
                            onClick = {
                                onSelectAspectRatio(ratio)
                                AccessibilityHelper.announceSelection(view, "Aspect ratio", ratio.label)
                            },
                            label = { Text(ratio.label) },
                            modifier = Modifier.accessibleChipSemantics(ratio.label, selected)
                        )
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AspectRatioFitMode.entries.forEach { mode ->
                        val selected = aspectFitMode == mode
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectAspectFitMode(mode) },
                            label = { Text(mode.label) },
                            modifier = Modifier.accessibleChipSemantics(mode.label, selected)
                        )
                    }
                }
            }
        }

        if (focusedFeature == null || focusedFeature == VideoStudioFeatureButton.ROTATE_FLIP_REVERSE) {
            SectionToolCard(
                title = "Rotate, Flip & Reverse",
                subtitle = "Correct orientation or play video clip backwards",
                isHighContrast = isHighContrast,
                onFeatureGuide = { guideTopic = FeatureGuideTopic.VIDEO_ROTATE_FLIP_REVERSE },
                featureGuideTag = "btn_feature_guide_rotate_flip"
            ) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    VideoRotation.entries.forEach { rot ->
                        val selected = rotation == rot
                        FilterChip(
                            selected = selected,
                            onClick = {
                                onSelectRotation(rot)
                                AccessibilityHelper.announceSelection(view, "Rotation", rot.label)
                            },
                            label = { Text(rot.label) },
                            modifier = Modifier.accessibleChipSemantics("Rotate ${rot.label}", selected)
                        )
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = flipH,
                        onClick = { onToggleFlipH(!flipH) },
                        leadingIcon = { Icon(Icons.Default.Flip, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Flip Horizontal") },
                        modifier = Modifier.accessibleChipSemantics("Flip horizontal", flipH)
                    )
                    FilterChip(
                        selected = flipV,
                        onClick = { onToggleFlipV(!flipV) },
                        leadingIcon = { Icon(Icons.Default.RotateRight, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Flip Vertical") },
                        modifier = Modifier.accessibleChipSemantics("Flip vertical", flipV)
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .accessibleToggleRow(view, "Reverse Video", reverseVideo) { onToggleReverseVideo(it) },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Reverse Video Playback", fontWeight = FontWeight.Bold)
                    Switch(
                        checked = reverseVideo,
                        onCheckedChange = onToggleReverseVideo,
                        modifier = Modifier
                            .testTag("switch_video_reverse")
                            .semantics {
                                contentDescription = "Reverse Video Playback"
                                stateDescription = if (reverseVideo) "On" else "Off"
                            }
                    )
                }
            }
        }
    }

    guideTopic?.let { topic ->
        SingleFeatureGuideDialog(topic = topic, onDismiss = { guideTopic = null })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VideoConvertToolsPanel(
    currentPositionMs: Long,
    trimStartMs: Long,
    trimEndMs: Long,
    durationMs: Long,
    metadata: VideoMetadataDetails,
    compressorQuality: CompressorQuality,
    customBitrateMbps: Float,
    outputFormat: VideoFormatOption,
    onSelectCompressorQuality: (CompressorQuality) -> Unit,
    onUpdateCustomBitrateMbps: (Float) -> Unit,
    onSelectOutputFormat: (VideoFormatOption) -> Unit,
    onExtractFrameAtPlayhead: () -> Unit,
    onExportGif: (Long, Long) -> Unit,
    onScanSilenceAndRemove: (thresholdDb: Float, minSilenceMs: Long) -> Unit,
    onUpdateMetadataTags: (title: String, artist: String, album: String) -> Unit,
    onExecuteConvertOrCompress: () -> Unit,
    initialFocusedFeature: VideoStudioFeatureButton? = null,
    showSectionFeatureButtons: Boolean = true
) {
    val view = LocalView.current
    val isHighContrast = LocalHighContrast.current
    var focusedFeature by remember(initialFocusedFeature) { mutableStateOf(initialFocusedFeature) }
    var guideTopic by remember { mutableStateOf<FeatureGuideTopic?>(null) }

    var silenceThresholdDb by remember { mutableFloatStateOf(-40f) }
    var minSilenceMs by remember { mutableLongStateOf(600L) }
    var metaTitle by remember(metadata.title) { mutableStateOf(metadata.title) }
    var metaArtist by remember(metadata.artist) { mutableStateOf(metadata.artist) }
    var metaAlbum by remember(metadata.album) { mutableStateOf(metadata.album) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (showSectionFeatureButtons) {
            VideoFeatureButtonStrip(
                features = VideoStudioFeatureButton.forSection(VideoToolSection.TOOLS),
                selectedFeature = focusedFeature,
                onSelectFeature = { focusedFeature = it },
                isHighContrast = isHighContrast
            )
        }

        if (focusedFeature == null || focusedFeature == VideoStudioFeatureButton.SILENCE_REMOVER) {
            SectionToolCard(
                title = "Video Silence Remover",
                subtitle = "Detect silent pauses in video audio and remove dead air",
                isHighContrast = isHighContrast,
                onFeatureGuide = { guideTopic = FeatureGuideTopic.VIDEO_SILENCE_REMOVER },
                featureGuideTag = "btn_feature_guide_silence_remover"
            ) {
                AccessibleEffectSlider(
                    title = "Silence Threshold",
                    value = silenceThresholdDb,
                    onValueChange = { silenceThresholdDb = it },
                    valueRange = -60f..-20f,
                    step = 2f,
                    displayValue = "${silenceThresholdDb.toInt()} dB",
                    spokenDescription = "${silenceThresholdDb.toInt()} decibels silence threshold",
                    testTag = "slider_video_silence_threshold"
                )
                AccessibleEffectSlider(
                    title = "Min Silence Duration",
                    value = minSilenceMs.toFloat(),
                    onValueChange = { minSilenceMs = it.toLong() },
                    valueRange = 250f..2000f,
                    step = 50f,
                    displayValue = "$minSilenceMs ms",
                    spokenDescription = "$minSilenceMs milliseconds",
                    testTag = "slider_video_silence_min_ms"
                )
                Button(
                    onClick = {
                        AccessibilityHelper.announceAction(view, message = "Scanning and trimming silent gaps")
                        onScanSilenceAndRemove(silenceThresholdDb, minSilenceMs)
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_video_remove_silence")
                ) {
                    Text("Scan & Remove Silence Gaps", fontWeight = FontWeight.Bold)
                }
            }
        }

        if (focusedFeature == null || focusedFeature == VideoStudioFeatureButton.VIDEO_COMPRESSOR) {
            SectionToolCard(
                title = "Video Compressor",
                subtitle = "Reduce video size offline with target quality presets",
                isHighContrast = isHighContrast,
                onFeatureGuide = { guideTopic = FeatureGuideTopic.VIDEO_COMPRESSOR },
                featureGuideTag = "btn_feature_guide_compressor"
            ) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    CompressorQuality.entries.forEach { q ->
                        val selected = compressorQuality == q
                        FilterChip(
                            selected = selected,
                            onClick = {
                                onSelectCompressorQuality(q)
                                AccessibilityHelper.announceSelection(view, "Compressor quality", q.label)
                            },
                            label = { Text("${q.label} (${q.crfLabel})") },
                            modifier = Modifier.accessibleChipSemantics(q.label, selected)
                        )
                    }
                }
                if (compressorQuality == CompressorQuality.CUSTOM) {
                    val safeBitrate = customBitrateMbps.coerceIn(0.5f, 12.0f)
                    AccessibleEffectSlider(
                        title = "Custom Bitrate",
                        value = safeBitrate,
                        onValueChange = { onUpdateCustomBitrateMbps(it.coerceIn(0.5f, 12.0f)) },
                        valueRange = 0.5f..12.0f,
                        step = 0.5f,
                        displayValue = "${"%.1f".format(safeBitrate)} Mbps",
                        spokenDescription = "${"%.1f".format(safeBitrate)} megabits per second",
                        testTag = "slider_video_custom_bitrate"
                    )
                }
                Button(
                    onClick = {
                        AccessibilityHelper.announceAction(view, message = "Compressing video offline")
                        onExecuteConvertOrCompress()
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_video_compress_now")
                ) {
                    Icon(Icons.Default.Compress, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Export Compressed Video", fontWeight = FontWeight.Bold)
                }
            }
        }

        if (focusedFeature == null || focusedFeature == VideoStudioFeatureButton.FORMAT_CONVERTER) {
            SectionToolCard(
                title = "Format Converter",
                subtitle = "Convert container format offline to MP4, MKV, MOV, AVI, or WEBM",
                isHighContrast = isHighContrast,
                onFeatureGuide = { guideTopic = FeatureGuideTopic.VIDEO_FORMAT_CONVERTER },
                featureGuideTag = "btn_feature_guide_converter"
            ) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    VideoFormatOption.entries.forEach { fmt ->
                        val selected = outputFormat == fmt
                        FilterChip(
                            selected = selected,
                            onClick = {
                                onSelectOutputFormat(fmt)
                                AccessibilityHelper.announceSelection(view, "Output container", fmt.label)
                            },
                            label = { Text(fmt.label) },
                            modifier = Modifier.accessibleChipSemantics(fmt.label, selected)
                        )
                    }
                }
                Button(
                    onClick = onExecuteConvertOrCompress,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_video_convert_now")
                ) {
                    Text("Convert & Export (${outputFormat.extension.uppercase()})", fontWeight = FontWeight.Bold)
                }
            }
        }

        if (focusedFeature == null || focusedFeature == VideoStudioFeatureButton.GIF_FRAME_EXTRACTOR) {
            SectionToolCard(
                title = "GIF & Frame Extractor",
                subtitle = "Save a high-res photo frame at playhead or render a looping GIF",
                isHighContrast = isHighContrast,
                onFeatureGuide = { guideTopic = FeatureGuideTopic.VIDEO_GIF_FRAME_EXTRACTOR },
                featureGuideTag = "btn_feature_guide_gif"
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onExtractFrameAtPlayhead,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("btn_video_extract_frame")
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save Frame", fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = {
                            val safeDur = durationMs.coerceAtLeast(1000L)
                            val safeEnd = trimEndMs.coerceIn(500L, safeDur)
                            val safeStart = trimStartMs.coerceIn(0L, (safeEnd - 500L).coerceAtLeast(0L))
                            onExportGif(safeStart, safeEnd)
                        },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("btn_video_export_gif")
                    ) {
                        Icon(Icons.Default.Gif, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Create GIF", fontWeight = FontWeight.Bold)
                    }
                }
                Text(
                    "Playhead: ${AccessibilityHelper.formatTimeVisual(currentPositionMs)} • GIF Range: ${AccessibilityHelper.formatTimeVisual(trimStartMs)}–${AccessibilityHelper.formatTimeVisual(trimEndMs)}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        if (focusedFeature == null || focusedFeature == VideoStudioFeatureButton.METADATA_TAGS) {
            SectionToolCard(
                title = "Metadata & Tags Editor",
                subtitle = "Inspect stream details and embed Title, Artist & Album tags on export",
                isHighContrast = isHighContrast,
                onFeatureGuide = { guideTopic = FeatureGuideTopic.VIDEO_METADATA_TAGS },
                featureGuideTag = "btn_feature_guide_metadata"
            ) {
                Text(
                    text = "${metadata.width}x${metadata.height} • ${metadata.fps} fps • ${metadata.videoCodec} / ${metadata.audioCodec} • ${(metadata.fileSizeBytes / 1024L).coerceAtLeast(0L)} KB",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = metaTitle,
                    onValueChange = {
                        metaTitle = it
                        onUpdateMetadataTags(it, metaArtist, metaAlbum)
                    },
                    label = { Text("Title Tag") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = metaArtist,
                    onValueChange = {
                        metaArtist = it
                        onUpdateMetadataTags(metaTitle, it, metaAlbum)
                    },
                    label = { Text("Artist / Creator") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = metaAlbum,
                    onValueChange = {
                        metaAlbum = it
                        onUpdateMetadataTags(metaTitle, metaArtist, it)
                    },
                    label = { Text("Album / Series") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    guideTopic?.let { topic ->
        SingleFeatureGuideDialog(topic = topic, onDismiss = { guideTopic = null })
    }
}
