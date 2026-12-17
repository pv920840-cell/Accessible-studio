package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import kotlin.math.roundToLong
import com.example.accessibility.AccessibilityHelper
import com.example.accessibility.accessibleChipSemantics
import com.example.accessibility.accessibleToggleRow
import com.example.ui.theme.LocalHighContrast
import com.example.video.BlurRegionConfig
import com.example.video.ImageOverlayConfig
import com.example.video.PipCorner
import com.example.video.VideoOverlayConfig
import com.example.video.SubtitleCue
import com.example.video.TextAnimationStyle
import com.example.video.TextOverlayPosition
import com.example.video.VideoFilter
import com.example.video.VideoStudioFeatureButton
import com.example.video.VideoToolSection
import com.example.video.VideoVfx

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VideoOverlaysVfxPanel(
    durationMs: Long,
    textOverlay: String,
    textPosition: TextOverlayPosition,
    textAnimStyle: TextAnimationStyle,
    onChangeTextOverlay: (String) -> Unit,
    onSelectTextPosition: (TextOverlayPosition) -> Unit,
    onSelectTextAnimStyle: (TextAnimationStyle) -> Unit,
    blurConfig: BlurRegionConfig,
    onUpdateBlurConfig: (BlurRegionConfig) -> Unit,
    imageOverlay: ImageOverlayConfig,
    onPickOverlayImage: (Uri) -> Unit,
    onUpdateImageOverlay: (ImageOverlayConfig) -> Unit,
    videoOverlay: VideoOverlayConfig = VideoOverlayConfig(),
    onPickOverlayVideo: (Uri) -> Unit = {},
    onUpdateVideoOverlay: (VideoOverlayConfig) -> Unit = {},
    subtitleCues: List<SubtitleCue>,
    onImportSubtitleFile: (Uri) -> Unit,
    onLoadInlineSrtText: (String) -> Unit,
    onClearSubtitles: () -> Unit,
    selectedFilter: VideoFilter,
    selectedVfx: VideoVfx,
    onSelectFilter: (VideoFilter) -> Unit,
    brightness: Float = 0f,
    contrast: Float = 1f,
    saturation: Float = 1f,
    onBrightnessChange: (Float) -> Unit = {},
    onContrastChange: (Float) -> Unit = {},
    onSaturationChange: (Float) -> Unit = {},
    onSelectVfx: (VideoVfx) -> Unit,
    initialFocusedFeature: VideoStudioFeatureButton? = null,
    showSectionFeatureButtons: Boolean = true,
    keyframesTransitionsContent: (@Composable () -> Unit)? = null
) {
    val view = LocalView.current
    val isHighContrast = LocalHighContrast.current
    var focusedFeature by remember(initialFocusedFeature) { mutableStateOf(initialFocusedFeature) }
    var guideTopic by remember { mutableStateOf<FeatureGuideTopic?>(null) }
    var showInlineSrtBox by remember { mutableStateOf(false) }
    var inlineSrtDraft by remember {
        mutableStateOf(
            "1\n00:00:00,500 --> 00:00:03,000\nWelcome to Accessible Studio\n\n2\n00:00:03,200 --> 00:00:06,000\nOn-device captions enabled"
        )
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onPickOverlayImage(uri)
    }

    val videoOverlayPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onPickOverlayVideo(uri)
    }
    val subtitleFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportSubtitleFile(uri)
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {

        if (showSectionFeatureButtons) {
            VideoFeatureButtonStrip(
                features = VideoStudioFeatureButton.forSection(VideoToolSection.OVERLAYS),
                selectedFeature = focusedFeature,
                onSelectFeature = { focusedFeature = it },
                isHighContrast = isHighContrast
            )
        }

        // 1. Text Overlay Studio (Static, Scrolling News Ticker, Typing Animation)
        if (focusedFeature == null || focusedFeature == VideoStudioFeatureButton.TEXT_OVERLAY) {
        SectionToolCard(
            title = "Text Overlay Studio",
            subtitle = "Burn custom text, scrolling news tickers, or typing animations onto video",
            isHighContrast = isHighContrast,
            onFeatureGuide = { guideTopic = FeatureGuideTopic.VIDEO_TEXT_OVERLAY },
            featureGuideTag = "btn_feature_guide_text_overlay"
        ) {
            OutlinedTextField(
                value = textOverlay,
                onValueChange = onChangeTextOverlay,
                label = { Text("Overlay Text / News Ticker") },
                placeholder = { Text("e.g. Breaking News • Accessible Studio") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("input_video_text_overlay")
            )

            Text("Animation Style:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                TextAnimationStyle.values().forEach { style ->
                    val selected = textAnimStyle == style
                    FilterChip(
                        selected = selected,
                        onClick = {
                            onSelectTextAnimStyle(style)
                            AccessibilityHelper.announceSelection(view, "Animation style", style.label)
                        },
                        label = { Text(style.label) },
                        modifier = Modifier.accessibleChipSemantics("Animation style ${style.label}", selected)
                    )
                }
            }

            Text("Vertical Position:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextOverlayPosition.values().forEach { pos ->
                    val selected = textPosition == pos
                    FilterChip(
                        selected = selected,
                        onClick = {
                            onSelectTextPosition(pos)
                            AccessibilityHelper.announceSelection(view, "Text position", pos.label)
                        },
                        label = { Text(pos.label) },
                        modifier = Modifier.accessibleChipSemantics("Vertical position ${pos.label}", selected)
                    )
                }
            }
        }
        }

        // 2. Video Blur Editor
        if (focusedFeature == null || focusedFeature == VideoStudioFeatureButton.BLUR_MOSAIC) {
        SectionToolCard(
            title = "Video Blur & Mosaic Editor",
            subtitle = "Apply customizable blur or pixel mosaic over a selected timeline duration",
            isHighContrast = isHighContrast,
            onFeatureGuide = { guideTopic = FeatureGuideTopic.VIDEO_BLUR_MOSAIC },
            featureGuideTag = "btn_feature_guide_blur_mosaic"
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .accessibleToggleRow(view, "Enable Video Blur Effect", blurConfig.enabled) {
                        onUpdateBlurConfig(blurConfig.copy(enabled = it))
                    },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.BlurOn, contentDescription = null)
                    Text("Enable Video Blur Effect", fontWeight = FontWeight.Bold)
                }
                Switch(
                    checked = blurConfig.enabled,
                    onCheckedChange = { next ->
                        onUpdateBlurConfig(blurConfig.copy(enabled = next))
                        AccessibilityHelper.announceStateChange(view, "Enable Video Blur Effect", next)
                    },
                    modifier = Modifier
                        .testTag("switch_video_blur")
                        .semantics {
                            contentDescription = "Enable Video Blur Effect"
                            stateDescription = if (blurConfig.enabled) "On" else "Off"
                        }
                )
            }

            if (blurConfig.enabled) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .accessibleToggleRow(view, "Pixelated Mosaic Style", blurConfig.isMosaic) {
                            onUpdateBlurConfig(blurConfig.copy(isMosaic = it))
                        },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (blurConfig.isMosaic) "Style: Pixelated Mosaic" else "Style: Soft Gaussian Blur", fontWeight = FontWeight.Bold)
                    Switch(
                        checked = blurConfig.isMosaic,
                        onCheckedChange = { next ->
                            onUpdateBlurConfig(blurConfig.copy(isMosaic = next))
                            AccessibilityHelper.announceStateChange(view, "Pixelated Mosaic Style", next)
                        },
                        modifier = Modifier
                            .testTag("switch_blur_mosaic_mode")
                            .semantics {
                                contentDescription = "Pixelated Mosaic Style"
                                stateDescription = if (blurConfig.isMosaic) "On" else "Off"
                            }
                    )
                }

                val maxBlurMs = durationMs.coerceAtLeast(2000L)
                val maxSec = maxBlurMs / 1000f
                val safeEndMs = blurConfig.endMs.coerceIn(500L, maxBlurMs)
                val safeStartMs = blurConfig.startMs.coerceIn(0L, (safeEndMs - 200L).coerceAtLeast(0L))
                AccessibleEffectSlider(
                    title = "Blur Start Time",
                    value = (safeStartMs / 1000f).coerceIn(0f, maxSec),
                    onValueChange = { s ->
                        val maxStart = (safeEndMs - 200L).coerceIn(0L, maxBlurMs)
                        val sMs = (s * 1000L).toLong().coerceIn(0L, maxStart)
                        onUpdateBlurConfig(blurConfig.copy(startMs = sMs, endMs = safeEndMs))
                    },
                    valueRange = 0f..maxSec,
                    step = 0.5f,
                    displayValue = "${String.format("%.1f", safeStartMs / 1000f)}s",
                    spokenDescription = "Blur start at ${safeStartMs / 1000} seconds",
                    testTag = "slider_blur_start"
                )
                AccessibleEffectSlider(
                    title = "Blur End Time",
                    value = (safeEndMs / 1000f).coerceIn(0.5f, maxSec),
                    onValueChange = { e ->
                        val minEnd = (safeStartMs + 200L).coerceAtMost(maxBlurMs)
                        val eMs = (e * 1000L).toLong().coerceIn(minEnd, maxBlurMs)
                        onUpdateBlurConfig(blurConfig.copy(startMs = safeStartMs, endMs = eMs))
                    },
                    valueRange = 0.5f..maxSec,
                    step = 0.5f,
                    displayValue = "${String.format("%.1f", safeEndMs / 1000f)}s",
                    spokenDescription = "Blur end at ${safeEndMs / 1000} seconds",
                    testTag = "slider_blur_end"
                )
                AccessibleEffectSlider(
                    title = "Blur Intensity",
                    value = blurConfig.intensity,
                    onValueChange = { onUpdateBlurConfig(blurConfig.copy(intensity = it)) },
                    valueRange = 0.2f..1.0f,
                    step = 0.1f,
                    displayValue = "${(blurConfig.intensity * 100).toInt()}%",
                    spokenDescription = "${(blurConfig.intensity * 100).toInt()} percent blur",
                    testTag = "slider_blur_intensity"
                )
            }
        }
        }

        // 3. Image Overlay Adder with Aspect Ratio Mismatch Alert
        if (focusedFeature == null || focusedFeature == VideoStudioFeatureButton.IMAGE_OVERLAY) {
        SectionToolCard(
            title = "Image Overlay Adder",
            subtitle = "Superimpose an image over video for custom duration with aspect mismatch checks",
            isHighContrast = isHighContrast,
            onFeatureGuide = { guideTopic = FeatureGuideTopic.VIDEO_IMAGE_OVERLAY },
            featureGuideTag = "btn_feature_guide_image_overlay"
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        AccessibilityHelper.announceAction(view, null, "Selecting overlay image")
                        imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("btn_pick_image_overlay")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = if (imageOverlay.uri != null) "Change overlay image" else "Pick overlay image"
                        }
                ) {
                    Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (imageOverlay.uri != null) "Change Image" else "Pick Overlay Image", fontWeight = FontWeight.Bold)
                }
                if (imageOverlay.uri != null) {
                    OutlinedButton(
                        onClick = {
                            onUpdateImageOverlay(ImageOverlayConfig())
                            AccessibilityHelper.announceAction(view, null, "Removed image overlay")
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("btn_clear_image_overlay")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Remove image overlay"
                            }
                    ) {
                        Icon(Icons.Default.Clear, contentDescription = null)
                    }
                }
            }

            if (imageOverlay.mismatchWarning != null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth().testTag("card_aspect_mismatch_alert")
                ) {
                    Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
                        Text(imageOverlay.mismatchWarning, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onErrorContainer)
                    }
                }
            }

            if (imageOverlay.uri != null) {
                AccessibleEffectSlider(
                    title = "Overlay Size",
                    value = imageOverlay.scalePercent,
                    onValueChange = { onUpdateImageOverlay(imageOverlay.copy(scalePercent = it)) },
                    valueRange = 0.15f..0.85f,
                    step = 0.05f,
                    displayValue = "${(imageOverlay.scalePercent * 100).toInt()}%",
                    spokenDescription = "${(imageOverlay.scalePercent * 100).toInt()} percent overlay width",
                    testTag = "slider_image_overlay_scale"
                )
                val maxOverlayMs = durationMs.coerceAtLeast(2000L)
                val maxSec = maxOverlayMs / 1000f
                val safeOverlayEndMs = imageOverlay.endMs.coerceIn(500L, maxOverlayMs)
                AccessibleEffectSlider(
                    title = "Display Until",
                    value = (safeOverlayEndMs / 1000f).coerceIn(0.5f, maxSec),
                    onValueChange = { e ->
                        val eMs = (e * 1000L).toLong().coerceIn(500L, maxOverlayMs)
                        onUpdateImageOverlay(imageOverlay.copy(endMs = eMs))
                    },
                    valueRange = 0.5f..maxSec,
                    step = 0.5f,
                    displayValue = "${String.format("%.1f", safeOverlayEndMs / 1000f)}s",
                    spokenDescription = "Show image overlay until ${safeOverlayEndMs / 1000} seconds",
                    testTag = "slider_image_overlay_duration"
                )
            }
        }
        }

        // Picture in picture: a second video over the main picture
        if (focusedFeature == null || focusedFeature == VideoStudioFeatureButton.IMAGE_OVERLAY) {
            SectionToolCard(
                title = "Picture in Picture",
                subtitle = "Play a second video small over the main picture, in the corner you choose, for the stretch you set",
                isHighContrast = isHighContrast
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            AccessibilityHelper.announceAction(view, null, "Selecting overlay video")
                            videoOverlayPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("btn_pick_video_overlay")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = if (videoOverlay.uri != null) "Change overlay video" else "Pick overlay video"
                            }
                    ) {
                        Text(if (videoOverlay.uri != null) "Change Video" else "Pick Overlay Video", fontWeight = FontWeight.Bold)
                    }
                    if (videoOverlay.uri != null) {
                        OutlinedButton(
                            onClick = {
                                onUpdateVideoOverlay(VideoOverlayConfig())
                                AccessibilityHelper.announceAction(view, null, "Removed picture in picture")
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("btn_remove_video_overlay")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Remove picture in picture overlay"
                                }
                        ) {
                            Text("Remove", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                if (videoOverlay.uri != null) {
                    Text("Corner:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        PipCorner.values().forEach { corner ->
                            val selected = videoOverlay.corner == corner
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    onUpdateVideoOverlay(videoOverlay.copy(corner = corner))
                                    AccessibilityHelper.announceSelection(view, "Picture in picture corner", corner.label)
                                },
                                label = { Text(corner.label, fontWeight = FontWeight.Bold) },
                                modifier = Modifier.accessibleChipSemantics("Corner ${corner.label}", selected)
                            )
                        }
                    }

                    AccessibleEffectSlider(
                        title = "Overlay size",
                        value = videoOverlay.scalePercent.coerceIn(0.15f, 0.6f),
                        onValueChange = { onUpdateVideoOverlay(videoOverlay.copy(scalePercent = it.coerceIn(0.15f, 0.6f))) },
                        valueRange = 0.15f..0.6f,
                        step = 0.01f,
                        displayValue = "${(videoOverlay.scalePercent.coerceIn(0.15f, 0.6f) * 100).toInt()}%",
                        spokenDescription = "Overlay size ${(videoOverlay.scalePercent.coerceIn(0.15f, 0.6f) * 100).toInt()} percent of the picture width",
                        testTag = "slider_pip_size"
                    )

                    AccessibleEffectSlider(
                        title = "Overlay starts at",
                        value = videoOverlay.startMs.toFloat().coerceIn(0f, durationMs.toFloat().coerceAtLeast(1000f)),
                        onValueChange = { onUpdateVideoOverlay(videoOverlay.copy(startMs = it.toLong().coerceAtLeast(0L))) },
                        valueRange = 0f..durationMs.toFloat().coerceAtLeast(1000f),
                        step = 100f,
                        displayValue = AccessibilityHelper.formatTimeVisual(videoOverlay.startMs),
                        spokenDescription = "Overlay starts at ${AccessibilityHelper.formatTimeSpoken(videoOverlay.startMs)}",
                        testTag = "slider_pip_start"
                    )

                    AccessibleEffectSlider(
                        title = "Overlay ends at",
                        value = videoOverlay.endMs.toFloat().coerceIn(0f, durationMs.toFloat().coerceAtLeast(1000f)),
                        onValueChange = { onUpdateVideoOverlay(videoOverlay.copy(endMs = it.toLong().coerceAtLeast(0L))) },
                        valueRange = 0f..durationMs.toFloat().coerceAtLeast(1000f),
                        step = 100f,
                        displayValue = AccessibilityHelper.formatTimeVisual(videoOverlay.endMs),
                        spokenDescription = "Overlay ends at ${AccessibilityHelper.formatTimeSpoken(videoOverlay.endMs)}",
                        testTag = "slider_pip_end"
                    )
                }
            }
        }

        // 4. Burn Subtitles (.srt / .vtt)
        if (focusedFeature == null || focusedFeature == VideoStudioFeatureButton.SUBTITLES) {
        SectionToolCard(
            title = "Burn Subtitles (.SRT / .VTT)",
            subtitle = "Permanently burn timed caption cues onto the exported video track",
            isHighContrast = isHighContrast,
            onFeatureGuide = { guideTopic = FeatureGuideTopic.VIDEO_SUBTITLES },
            featureGuideTag = "btn_feature_guide_subtitles"
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        AccessibilityHelper.announceAction(view, null, "Importing subtitle file")
                        subtitleFilePicker.launch(arrayOf("text/*", "application/x-subrip", "*/*"))
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("btn_import_srt_vtt")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Import SRT or VTT subtitle file"
                        }
                ) {
                    Icon(Icons.Default.Subtitles, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Import .SRT / .VTT", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = {
                        val next = !showInlineSrtBox
                        showInlineSrtBox = next
                        AccessibilityHelper.announceAction(view, null, if (next) "Showing caption editor" else "Hidden caption editor")
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("btn_toggle_inline_srt")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = if (showInlineSrtBox) "Hide caption editor" else "Edit captions inline"
                        }
                ) {
                    Text(if (showInlineSrtBox) "Hide Editor" else "Edit Captions", fontWeight = FontWeight.Bold)
                }
            }

            if (showInlineSrtBox) {
                OutlinedTextField(
                    value = inlineSrtDraft,
                    onValueChange = { inlineSrtDraft = it },
                    label = { Text("SRT / VTT Caption Cues") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth().testTag("input_inline_srt")
                )
                Button(
                    onClick = {
                        onLoadInlineSrtText(inlineSrtDraft)
                        showInlineSrtBox = false
                        AccessibilityHelper.announceAction(view, null, "Loaded caption cues")
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("btn_apply_inline_srt")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Load caption cues"
                        }
                ) {
                    Text("Load Caption Cues", fontWeight = FontWeight.Bold)
                }
            }

            if (subtitleCues.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${subtitleCues.size} timed subtitle cues loaded for burn-in", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    OutlinedButton(
                        onClick = {
                            onClearSubtitles()
                            AccessibilityHelper.announceAction(view, null, "Cleared subtitles")
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Clear loaded subtitles"
                            }
                    ) {
                        Text("Clear")
                    }
                }
            }
        }
        }

        // 5. Color Grading Filters (Separate Effect Buttons)
        if (focusedFeature == null || focusedFeature == VideoStudioFeatureButton.COLOR_FILTERS) {
        SectionToolCard(
            title = "Color Filters",
            subtitle = "Choose an individual color grading filter button",
            isHighContrast = isHighContrast,
            modifier = Modifier.testTag("section_video_color_filters"),
            onFeatureGuide = { guideTopic = FeatureGuideTopic.VIDEO_COLOR_FILTERS },
            featureGuideTag = "btn_feature_guide_color_filters"
        ) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                VideoFilter.values().forEach { filter ->
                    val isSelected = selectedFilter == filter
                    if (isSelected) {
                        Button(
                            onClick = {
                                onSelectFilter(filter)
                                AccessibilityHelper.announceSelection(view, "Color filter", filter.displayName)
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_video_filter_${filter.name.lowercase()}")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    stateDescription = "Selected"
                                    contentDescription = "${filter.displayName} filter button, selected"
                                }
                        ) {
                            Text(filter.displayName, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                onSelectFilter(filter)
                                AccessibilityHelper.announceSelection(view, "Color filter", filter.displayName)
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_video_filter_${filter.name.lowercase()}")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    stateDescription = "Not selected"
                                    contentDescription = "Apply ${filter.displayName} color filter"
                                }
                        ) {
                            Text(filter.displayName, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            AccessibleEffectSlider(
                title = "Brightness",
                value = brightness.coerceIn(-100f, 100f),
                onValueChange = { onBrightnessChange(it.coerceIn(-100f, 100f)) },
                valueRange = -100f..100f,
                step = 1f,
                displayValue = "${brightness.roundToLong()}",
                spokenDescription = "Brightness ${brightness.roundToLong()}. Swipe to change it, from minus one hundred to one hundred.",
                testTag = "slider_video_brightness"
            )
            OutlinedButton(
                onClick = {
                    onBrightnessChange(0f)
                    AccessibilityHelper.announceAction(view, "Brightness back to normal, 0")
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_video_brightness_normal")
                    .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Brightness back to normal" }
            ) { Text("Back to normal", fontWeight = FontWeight.Bold) }

            AccessibleEffectSlider(
                title = "Contrast",
                value = (contrast * 100f).coerceIn(10f, 300f),
                onValueChange = { onContrastChange((it / 100f).coerceIn(0.1f, 3f)) },
                valueRange = 10f..300f,
                step = 1f,
                displayValue = "${(contrast * 100f).roundToLong()} percent",
                spokenDescription = "Contrast ${(contrast * 100f).roundToLong()} percent. Swipe to change it.",
                testTag = "slider_video_contrast"
            )
            OutlinedButton(
                onClick = {
                    onContrastChange(1f)
                    AccessibilityHelper.announceAction(view, "Contrast back to normal, 100 percent")
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_video_contrast_normal")
                    .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Contrast back to normal" }
            ) { Text("Back to normal", fontWeight = FontWeight.Bold) }

            AccessibleEffectSlider(
                title = "Saturation",
                value = (saturation * 100f).coerceIn(0f, 300f),
                onValueChange = { onSaturationChange((it / 100f).coerceIn(0f, 3f)) },
                valueRange = 0f..300f,
                step = 1f,
                displayValue = "${(saturation * 100f).roundToLong()} percent",
                spokenDescription = "Saturation ${(saturation * 100f).roundToLong()} percent. Swipe to change it, zero is black and white.",
                testTag = "slider_video_saturation"
            )
            OutlinedButton(
                onClick = {
                    onSaturationChange(1f)
                    AccessibilityHelper.announceAction(view, "Saturation back to normal, 100 percent")
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_video_saturation_normal")
                    .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Saturation back to normal" }
            ) { Text("Back to normal", fontWeight = FontWeight.Bold) }
        }
        }

        // 6. VFX Effects Overlays (Separate Effect Buttons)
        if (focusedFeature == null || focusedFeature == VideoStudioFeatureButton.VFX_EFFECTS) {
        SectionToolCard(
            title = "VFX Effects",
            subtitle = "Choose an individual VFX visual effect button",
            isHighContrast = isHighContrast,
            modifier = Modifier.testTag("section_video_vfx_effects"),
            onFeatureGuide = { guideTopic = FeatureGuideTopic.VIDEO_VFX_EFFECTS },
            featureGuideTag = "btn_feature_guide_vfx_effects"
        ) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                VideoVfx.values().forEach { vfx ->
                    val isSelected = selectedVfx == vfx
                    if (isSelected) {
                        Button(
                            onClick = {
                                onSelectVfx(vfx)
                                AccessibilityHelper.announceSelection(view, "VFX effect", vfx.displayName)
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_video_vfx_${vfx.name.lowercase()}")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    stateDescription = "Selected"
                                    contentDescription = "${vfx.displayName} VFX button, selected"
                                }
                        ) {
                            Text(vfx.displayName, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                onSelectVfx(vfx)
                                AccessibilityHelper.announceSelection(view, "VFX effect", vfx.displayName)
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_video_vfx_${vfx.name.lowercase()}")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    stateDescription = "Not selected"
                                    contentDescription = "Apply ${vfx.displayName} VFX effect"
                                }
                        ) {
                            Text(vfx.displayName, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
        }
        if ((focusedFeature == null || focusedFeature == VideoStudioFeatureButton.KEYFRAMES_TRANSITIONS) && keyframesTransitionsContent != null) {
            keyframesTransitionsContent()
        }
    }

    guideTopic?.let { topic ->
        SingleFeatureGuideDialog(
            topic = topic,
            onDismiss = { guideTopic = null }
        )
    }
}
