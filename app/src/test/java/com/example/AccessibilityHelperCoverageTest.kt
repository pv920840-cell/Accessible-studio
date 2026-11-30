package com.example

import android.content.Context
import android.view.View
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.accessibility.AccessibilityHelper
import com.example.accessibility.VibrationType
import com.example.accessibility.accessibleActionCard
import com.example.accessibility.accessibleButtonSemantics
import com.example.accessibility.accessibleChipSemantics
import com.example.accessibility.accessibleSwitchSemantics
import com.example.accessibility.accessibleToggleRow
import com.example.data.MediaRepository
import com.example.ui.components.VideoConvertAndMetaPanel
import com.example.ui.components.VideoOverlaysVfxPanel
import com.example.ui.components.VideoSplitterPanel
import com.example.ui.components.VideoTransformPanel
import com.example.ui.studio.StudioRootCoordinator
import com.example.ui.theme.AccessibleStudioTheme
import com.example.video.AspectRatioFitMode
import com.example.video.BlurRegionConfig
import com.example.video.CompressorQuality
import com.example.video.ImageOverlayConfig
import com.example.video.TextAnimationStyle
import com.example.video.TextOverlayPosition
import com.example.video.VideoAspectRatio
import com.example.video.VideoFilter
import com.example.video.VideoFormatOption
import com.example.video.VideoMetadataDetails
import com.example.video.VideoResolutionPreset
import com.example.video.VideoRotation
import com.example.video.VideoVfx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AccessibilityHelperCoverageTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun hasButtonRoleAndDescription(expectedSubstring: String = ""): SemanticsMatcher =
        SemanticsMatcher("Has Role.Button and non-empty ContentDescription") { node ->
            val role = node.config.getOrNull(SemanticsProperties.Role)
            val desc = node.config.getOrElse(SemanticsProperties.ContentDescription) { emptyList() }
                .joinToString(" ")
                .trim()
            val matchesExpected = expectedSubstring.isEmpty() || desc.contains(expectedSubstring, ignoreCase = true)
            role == Role.Button && desc.isNotEmpty() && matchesExpected
        }

    private fun hasSwitchRoleAndState(expectedState: String): SemanticsMatcher =
        SemanticsMatcher("Has Role.Switch and stateDescription=$expectedState") { node ->
            val role = node.config.getOrNull(SemanticsProperties.Role)
            val state = node.config.getOrNull(SemanticsProperties.StateDescription)
            val desc = node.config.getOrElse(SemanticsProperties.ContentDescription) { emptyList() }
                .joinToString(" ")
                .trim()
            role == Role.Switch && state == expectedState && desc.isNotEmpty()
        }

    private fun hasStateDescription(expectedState: String): SemanticsMatcher =
        SemanticsMatcher("Has stateDescription=$expectedState") { node ->
            node.config.getOrNull(SemanticsProperties.StateDescription) == expectedState
        }

    @Test
    fun accessibilityHelper_announcementAndFormattingMethods_executeSafelyAndFormatAccurately() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val view = View(context)

        AccessibilityHelper.announceZoomIn(view, "4x zoom")
        AccessibilityHelper.announceZoomIn(context, "2x zoom")
        AccessibilityHelper.announceZoomOut(view, "1x zoom")
        AccessibilityHelper.announceZoomOut(context)
        AccessibilityHelper.announceAction(view, context, "Trim applied")
        AccessibilityHelper.announceAction(null, context, "Fallback context announcement")
        AccessibilityHelper.announceAction(view, context, "")
        AccessibilityHelper.announceClick(view, "Play preview", context)
        AccessibilityHelper.announceStateChange(view, "Smart Ducking", true, context)
        AccessibilityHelper.announceStateChange(view, "Smart Ducking", false, context)
        AccessibilityHelper.announceSelection(view, "Preset", "Podcast Clarity", context)
        AccessibilityHelper.announceSelection(view, "Warm Film", context)
        AccessibilityHelper.announceValue(view, "Gain", "+3 dB", context)
        AccessibilityHelper.triggerFeedback(
            view = view,
            context = context,
            message = "Saved",
            hapticsEnabled = false,
            vibrationType = VibrationType.CLICK
        )

        assertEquals("1 minute 4 point 5 seconds", AccessibilityHelper.formatTimeSpoken(64_500L))
        assertEquals("01:23.4", AccessibilityHelper.formatTimeVisual(83_400L))
        assertEquals("01:23.450", AccessibilityHelper.formatTimePrecise(83_450L))
        assertEquals("1:01:02.005", AccessibilityHelper.formatTimePrecise(3_662_005L))
        assertEquals("00:05", AccessibilityHelper.formatTimeMMSS(5_000L))
        assertEquals("0 B", AccessibilityHelper.formatFileSize(0L))
    }

    @Test
    fun accessibleModifierExtensions_applyButtonSwitchToggleChipAndCardSemantics() {
        var cardClicks = 0
        composeRule.setContent {
            val view = LocalView.current
            var toggleChecked by remember { mutableStateOf(false) }
            var chipSelected by remember { mutableStateOf(false) }

            AccessibleStudioTheme {
                Column {
                    Surface(
                        modifier = Modifier
                            .testTag("test_button_sem")
                            .accessibleButtonSemantics(
                                description = "Apply fade",
                                state = "Ready"
                            )
                    ) {
                        Text("Apply")
                    }

                    Surface(
                        modifier = Modifier
                            .testTag("test_switch_sem")
                            .accessibleSwitchSemantics(
                                label = "High Contrast",
                                checked = true,
                                summary = "Boosts visual contrast"
                            )
                    ) {
                        Text("Contrast")
                    }

                    Row(
                        modifier = Modifier
                            .testTag("test_toggle_row")
                            .accessibleToggleRow(
                                view = view,
                                label = "Loop Audio",
                                checked = toggleChecked,
                                summary = "Repeat continuously"
                            ) { toggleChecked = it }
                    ) {
                        Text("Loop Audio")
                        Switch(checked = toggleChecked, onCheckedChange = null)
                    }

                    FilterChip(
                        selected = chipSelected,
                        onClick = { chipSelected = !chipSelected },
                        label = { Text("MP3") },
                        modifier = Modifier
                            .testTag("test_chip_sem")
                            .accessibleChipSemantics("MP3 format", chipSelected)
                    )

                    Surface(
                        modifier = Modifier
                            .testTag("test_action_card")
                            .accessibleActionCard(
                                view = view,
                                description = "Trim and Cut card",
                                announcement = "Trim and Cut"
                            ) { cardClicks++ }
                    ) {
                        Text("Trim")
                    }
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("test_button_sem")
            .assert(hasButtonRoleAndDescription("Apply fade"))
            .assert(hasStateDescription("Ready"))

        composeRule.onNodeWithTag("test_switch_sem")
            .assert(hasSwitchRoleAndState("On"))

        composeRule.onNodeWithTag("test_toggle_row")
            .assert(hasSwitchRoleAndState("Off"))
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("test_toggle_row")
            .assert(hasSwitchRoleAndState("On"))

        composeRule.onNodeWithTag("test_chip_sem")
            .assert(hasStateDescription("Not selected"))
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("test_chip_sem")
            .assertIsSelected()
            .assert(hasStateDescription("Selected"))

        composeRule.onNodeWithTag("test_action_card")
            .assert(hasButtonRoleAndDescription("Trim and Cut"))
            .performClick()
        composeRule.waitForIdle()
        assertEquals(1, cardClicks)
    }

    @Test
    fun videoOverlaysTransformAndSplitterPanels_haveTalkBackRolesAndZeroOpenWord() {
        composeRule.setContent {
            var selectedFilter by remember { mutableStateOf(VideoFilter.NORMAL) }
            var selectedVfx by remember { mutableStateOf(VideoVfx.NONE) }
            var blurConfig by remember { mutableStateOf(BlurRegionConfig(enabled = false)) }
            var pitchCorrect by remember { mutableStateOf(true) }
            var splitPoints by remember { mutableStateOf(listOf(3000L)) }

            AccessibleStudioTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    VideoOverlaysVfxPanel(
                        durationMs = 15_000L,
                        textOverlay = "",
                        textPosition = TextOverlayPosition.BOTTOM_SUBTITLE,
                        textAnimStyle = TextAnimationStyle.STATIC,
                        onChangeTextOverlay = {},
                        onSelectTextPosition = {},
                        onSelectTextAnimStyle = {},
                        blurConfig = blurConfig,
                        onUpdateBlurConfig = { blurConfig = it },
                        imageOverlay = ImageOverlayConfig(),
                        onPickOverlayImage = {},
                        onUpdateImageOverlay = {},
                        subtitleCues = emptyList(),
                        onImportSubtitleFile = {},
                        onLoadInlineSrtText = {},
                        onClearSubtitles = {},
                        selectedFilter = selectedFilter,
                        selectedVfx = selectedVfx,
                        onSelectFilter = { selectedFilter = it },
                        onSelectVfx = { selectedVfx = it },
                        showSectionFeatureButtons = false
                    )

                    VideoTransformPanel(
                        speed = 1.0f,
                        pitchCorrect = pitchCorrect,
                        onChangeSpeed = {},
                        onTogglePitchCorrect = { pitchCorrect = it },
                        resolutionPreset = VideoResolutionPreset.RES_720P,
                        customWidth = 1280,
                        customHeight = 720,
                        lockAspectRatio = true,
                        onSelectResolution = {},
                        onChangeCustomDimensions = { _, _ -> },
                        onToggleLockAspect = {},
                        aspectRatio = VideoAspectRatio.LANDSCAPE_16_9,
                        aspectFitMode = AspectRatioFitMode.LETTERBOX,
                        onSelectAspectRatio = {},
                        onSelectAspectFitMode = {},
                        rotation = VideoRotation.DEG_0,
                        flipHorizontal = false,
                        flipVertical = false,
                        onSelectRotation = {},
                        onToggleFlipH = {},
                        onToggleFlipV = {},
                        reverseVideo = false,
                        onToggleReverseVideo = {},
                        showSectionFeatureButtons = false
                    )

                    VideoConvertAndMetaPanel(
                        metadata = VideoMetadataDetails(durationMs = 15_000L),
                        compressorQuality = CompressorQuality.MEDIUM,
                        customBitrateMbps = 4f,
                        onSelectCompressor = {},
                        onChangeCustomBitrateMbps = {},
                        onCompressAndExport = {},
                        outputFormat = VideoFormatOption.MP4,
                        onSelectOutputFormat = {},
                        onConvertFormatNow = {},
                        onRemoveSilenceNow = {},
                        onExportGifNow = {},
                        onExtractFrameAtPlayhead = {},
                        onBatchExtractFrames = {},
                        onSaveMetadataTags = { _, _, _, _ -> },
                        showSectionFeatureButtons = false
                    )

                    VideoSplitterPanel(
                        durationMs = 15_000L,
                        currentPositionMs = 6_000L,
                        trimStartMs = 0L,
                        trimEndMs = 15_000L,
                        splitPointsMs = splitPoints,
                        onUpdateSplitPoints = { splitPoints = it },
                        onPlayFrom = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Confirm zero "Open" text appears anywhere in Video panels
        assertTrue(composeRule.onAllNodesWithText("Open", substring = true, ignoreCase = true).fetchSemanticsNodes().isEmpty())

        // Color filter & VFX buttons expose Role.Button, StateDescription, and ContentDescription
        composeRule.onNodeWithTag("btn_video_filter_cinematic")
            .performScrollTo()
            .assert(hasButtonRoleAndDescription("Cinematic"))
            .assert(hasStateDescription("Not selected"))
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("btn_video_filter_cinematic")
            .assert(hasStateDescription("Selected"))

        composeRule.onNodeWithTag("btn_video_vfx_vignette")
            .performScrollTo()
            .assert(hasButtonRoleAndDescription("Vignette"))
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("btn_video_vfx_vignette")
            .assert(hasStateDescription("Selected"))

        // Switches & action buttons expose TalkBack semantics
        composeRule.onNodeWithTag("switch_speed_pitch_correct").performScrollTo().assertIsOn()
        composeRule.onNodeWithTag("btn_silence_remover").performScrollTo().assert(hasButtonRoleAndDescription())
        composeRule.onNodeWithTag("btn_compress_video").performScrollTo().assert(hasButtonRoleAndDescription())
        composeRule.onNodeWithTag("btn_convert_video_format").performScrollTo().assert(hasButtonRoleAndDescription())
        composeRule.onNodeWithTag("btn_video_to_gif").performScrollTo().assert(hasButtonRoleAndDescription())
        composeRule.onNodeWithTag("btn_extract_single_frame").performScrollTo().assert(hasButtonRoleAndDescription())
        composeRule.onNodeWithTag("btn_extract_batch_frames").performScrollTo().assert(hasButtonRoleAndDescription())
        composeRule.onNodeWithTag("btn_save_video_metadata").performScrollTo().assert(hasButtonRoleAndDescription())

        composeRule.onNodeWithTag("btn_splitter_add_point")
            .performScrollTo()
            .assert(hasButtonRoleAndDescription("Add split point"))
            .performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun homeAndTopBarControls_exposeTalkBackDescriptionsAndRoles() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = MediaRepository(context)

        composeRule.setContent {
            AccessibleStudioTheme(isHighContrast = false) {
                StudioRootCoordinator(
                    mediaRepository = repo,
                    isHighContrast = false,
                    hapticsEnabled = false,
                    defaultExportFormat = "WAV",
                    followCursor = true,
                    onToggleHighContrast = {},
                    onOpenAbout = {},
                    onOpenSettings = {},
                    onOpenHelp = {},
                    onOpenWhatsNew = {},
                    onOpenBatchProcessing = {}
                )
            }
        }
        composeRule.waitForIdle()

        val topContrastNode = composeRule.onNodeWithTag("btn_top_contrast_toggle")
        val topContrastSemantics = topContrastNode.fetchSemanticsNode()
        val topDesc = topContrastSemantics.config.getOrElse(SemanticsProperties.ContentDescription) { emptyList() }
            .joinToString(" ")
            .trim()
        assertFalse("Control btn_top_contrast_toggle must have non-empty ContentDescription", topDesc.isEmpty())
        topContrastNode.assert(hasButtonRoleAndDescription())

        listOf(
            "btn_home_create_project",
            "btn_home_audio_editor",
            "btn_home_video_editor",
            "btn_home_existing_projects"
        ).forEach { tag ->
            val node = composeRule.onNodeWithTag(tag).performScrollTo()
            val semantics = node.fetchSemanticsNode()
            val desc = semantics.config.getOrElse(SemanticsProperties.ContentDescription) { emptyList() }
                .joinToString(" ")
                .trim()
            assertFalse("Control $tag must have non-empty ContentDescription", desc.isEmpty())
            node.assert(hasButtonRoleAndDescription())
        }
    }
}
