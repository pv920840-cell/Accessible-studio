package com.example

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.audio.AudioRecorderManager
import com.example.audio.WavAudioProcessor
import com.example.data.MediaRepository
import com.example.ui.studio.ActiveFeatureWorkspace
import com.example.ui.studio.VideoFeatureTool
import com.example.ui.studio.VideoFeatureWorkspaceScreen
import com.example.ui.studio.VideoProjectSessionState
import com.example.ui.theme.AccessibleStudioTheme
import com.example.ui.components.StudioUserGuideContent
import com.example.video.VideoAudioMixer
import com.example.video.VideoPlayerManager
import com.example.video.VideoRenderEngine
import com.example.video.VideoStudioFeatureButton
import com.example.video.VideoToolkitProcessor
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.math.PI
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TimelineHubWorkflowTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun collectInteractiveNodes(node: SemanticsNode, out: MutableList<SemanticsNode>) {
        val role = node.config.getOrNull(SemanticsProperties.Role)
        val hasClick = node.config.contains(SemanticsActions.OnClick)
        if (hasClick || role == Role.Button || role == Role.Switch || role == Role.Checkbox) {
            out += node
        }
        node.children.forEach { child -> collectInteractiveNodes(child, out) }
    }

    private fun accessibleLabel(node: SemanticsNode): String {
        val desc = node.config.getOrNull(SemanticsProperties.ContentDescription)
            ?.joinToString(" ")?.trim().orEmpty()
        if (desc.isNotEmpty()) return desc
        return node.config.getOrNull(SemanticsProperties.Text)
            ?.joinToString(" ") { it.text }?.trim().orEmpty()
    }

    @Test
    fun timelineHub_rendersGroupedSectionsCoreControlsAndZeroUnlabelledInteractiveNodes() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val videoPlayer = VideoPlayerManager(context)
        val renderEngine = VideoRenderEngine(context)
        val toolkit = VideoToolkitProcessor(context)
        val audioMixer = VideoAudioMixer(context)
        val recorder = AudioRecorderManager(context)
        val repo = MediaRepository(context)
        var openedShortcut: VideoStudioFeatureButton? = null

        try {
            composeRule.setContent {
                AccessibleStudioTheme {
                    VideoFeatureWorkspaceScreen(
                        tool = VideoFeatureTool.TRIM_TIMELINE,
                        session = VideoProjectSessionState(
                            projectId = "hub_test_1",
                            title = "Timeline Hub Test",
                            durationMs = 30_000L,
                            trimStartMs = 0L,
                            trimEndMs = 30_000L
                        ),
                        videoPlayer = videoPlayer,
                        renderEngine = renderEngine,
                        toolkit = toolkit,
                        audioMixer = audioMixer,
                        recorder = recorder,
                        mediaRepository = repo,
                        hapticsEnabled = false,
                        onSaveAndReturn = {},
                        onCancelBack = {},
                        onNavigateToExports = {},
                        initialFeature = VideoStudioFeatureButton.MULTI_TRACK_TIMELINE,
                        onOpenTimelineShortcut = { _, feat -> openedShortcut = feat }
                    )
                }
            }
            composeRule.waitForIdle()

            // Visual 5-track lane strip + Quick-Jump buttons and core timeline controls remain intact
            composeRule.onNodeWithTag("card_multitrack_visual_strip").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("btn_multitrack_jump_start").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("btn_multitrack_jump_end").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("btn_multitrack_play_pause").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("btn_jump_next_speech").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("btn_jump_next_silence").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("switch_video_ripple_edit").performScrollTo().assertIsDisplayed()

            // Four cleanly grouped Timeline Hub sections + key shortcuts
            composeRule.onNodeWithTag("section_timeline_hub_cut_trim").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("btn_hub_shortcut_trimmer").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("btn_hub_shortcut_silence_trimmer").performScrollTo().assertIsDisplayed()

            composeRule.onNodeWithTag("section_timeline_hub_audio_music").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("btn_hub_shortcut_music_loop").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("btn_hub_shortcut_voiceover_ducking").performScrollTo().assertIsDisplayed()

            composeRule.onNodeWithTag("section_timeline_hub_nav_tracks").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("btn_hub_shortcut_bookmarks_chapters").performScrollTo().assertIsDisplayed()

            composeRule.onNodeWithTag("section_timeline_hub_visual_output").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("btn_hub_shortcut_color_filters").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("txt_timeline_hub_queue_status").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("btn_timeline_hub_apply_all").performScrollTo().assertIsNotEnabled()
            composeRule.onNodeWithTag("btn_timeline_hub_export").performScrollTo().assertIsEnabled()

            // Zero unlabelled interactive controls anywhere on the Timeline Hub
            val interactive = mutableListOf<SemanticsNode>()
            collectInteractiveNodes(composeRule.onRoot().fetchSemanticsNode(), interactive)
            interactive.forEach { node ->
                assertTrue(
                    "Timeline Hub interactive control must have a non-empty TalkBack label",
                    accessibleLabel(node).isNotBlank()
                )
            }

            // Clicking a shortcut opens that feature
            composeRule.onNodeWithTag("btn_hub_shortcut_music_loop").performScrollTo().performClick()
            composeRule.waitForIdle()
            assertEquals(VideoStudioFeatureButton.MULTI_MUSIC, openedShortcut)
        } finally {
            videoPlayer.release()
        }
    }

    @Test
    fun timelineHub_shortcutQueueAutoReturnsToTimelineAndApplyToAllExports() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val videoPlayer = VideoPlayerManager(context)
        val renderEngine = VideoRenderEngine(context)
        val toolkit = VideoToolkitProcessor(context)
        val audioMixer = VideoAudioMixer(context)
        val recorder = AudioRecorderManager(context)
        val repo = MediaRepository(context)
        var requestedExportSession: VideoProjectSessionState? = null

        try {
            composeRule.setContent {
                AccessibleStudioTheme {
                    var sessionState by remember {
                        mutableStateOf(
                            VideoProjectSessionState(
                                projectId = "hub_flow_2",
                                title = "Hub Flow Video",
                                durationMs = 24_000L,
                                trimStartMs = 0L,
                                trimEndMs = 24_000L
                            )
                        )
                    }
                    var workspace by remember {
                        mutableStateOf(
                            ActiveFeatureWorkspace.VideoTool(
                                tool = VideoFeatureTool.TRIM_TIMELINE,
                                initialFeature = VideoStudioFeatureButton.MULTI_TRACK_TIMELINE,
                                returnToTimelineHub = false
                            )
                        )
                    }

                    VideoFeatureWorkspaceScreen(
                        tool = workspace.tool,
                        session = sessionState,
                        videoPlayer = videoPlayer,
                        renderEngine = renderEngine,
                        toolkit = toolkit,
                        audioMixer = audioMixer,
                        recorder = recorder,
                        mediaRepository = repo,
                        hapticsEnabled = false,
                        onSaveAndReturn = {},
                        onCancelBack = {
                            if (workspace.returnToTimelineHub) {
                                workspace = ActiveFeatureWorkspace.VideoTool(
                                    tool = VideoFeatureTool.TRIM_TIMELINE,
                                    initialFeature = VideoStudioFeatureButton.MULTI_TRACK_TIMELINE,
                                    returnToTimelineHub = false
                                )
                            }
                        },
                        onNavigateToExports = {},
                        initialFeature = workspace.initialFeature,
                        returnToTimelineHub = workspace.returnToTimelineHub,
                        onQueueVideoEdit = { updated, _ -> sessionState = updated },
                        onApplyAllQueuedEdits = { applied -> sessionState = applied },
                        onRequestQualityExport = { exportSession -> requestedExportSession = exportSession },
                        onOpenTimelineShortcut = { current, target ->
                            sessionState = current
                            workspace = ActiveFeatureWorkspace.VideoTool(
                                tool = when (target.section) {
                                    com.example.video.VideoToolSection.TIMELINE -> VideoFeatureTool.TRIM_TIMELINE
                                    com.example.video.VideoToolSection.AUDIO_MUSIC -> VideoFeatureTool.AUDIO_MUSIC
                                    com.example.video.VideoToolSection.OVERLAYS -> VideoFeatureTool.OVERLAYS_VFX
                                    com.example.video.VideoToolSection.TRANSFORM -> VideoFeatureTool.TRANSFORM_SPEED
                                    com.example.video.VideoToolSection.TOOLS -> VideoFeatureTool.CONVERT_TOOLS
                                },
                                initialFeature = target,
                                returnToTimelineHub = true
                            )
                        },
                        onReturnToTimelineHub = { updated ->
                            sessionState = updated
                            workspace = ActiveFeatureWorkspace.VideoTool(
                                tool = VideoFeatureTool.TRIM_TIMELINE,
                                initialFeature = VideoStudioFeatureButton.MULTI_TRACK_TIMELINE,
                                returnToTimelineHub = false
                            )
                        }
                    )
                }
            }
            composeRule.waitForIdle()

            // 1. Open Color Filters from Timeline Hub
            composeRule.onNodeWithTag("btn_hub_shortcut_color_filters").performScrollTo().performClick()
            composeRule.waitForIdle()

            // 2. Tap "Apply to Queue Edits" -> automatically returns to Multi-Track Timeline Hub with 1 pending
            composeRule.onNodeWithTag("btn_video_apply_to_queue").performScrollTo().performClick()
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("section_video_multi_track").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("btn_timeline_hub_apply_all").performScrollTo().assertIsEnabled()

            // 3. Open Trimmer from Timeline Hub and queue another edit -> returns with 2 pending
            composeRule.onNodeWithTag("btn_hub_shortcut_trimmer").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("btn_video_apply_to_queue").performScrollTo().performClick()
            composeRule.waitForIdle()

            // 4. Tap "Apply to All" right on Timeline Hub -> queue clears & Export launches cleanly
            composeRule.onNodeWithTag("btn_timeline_hub_apply_all").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("btn_timeline_hub_apply_all").performScrollTo().assertIsNotEnabled()

            composeRule.onNodeWithTag("btn_timeline_hub_export").performScrollTo().performClick()
            composeRule.waitForIdle()
            assertNotNull(requestedExportSession)
            assertEquals(0, requestedExportSession!!.queuedEdits.size)
            assertTrue(requestedExportSession!!.appliedEditsReadyToExport)
        } finally {
            videoPlayer.release()
        }
    }

    @Test
    fun streamingSilenceDetector_detectsSpeechAndPauseWithoutFullPcmBuffer() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val mixer = VideoAudioMixer(context)
        val wavProcessor = WavAudioProcessor(context)
        val sr = 44100

        // Build 3.0s audio: 0.0-1.0s loud tone, 1.0-2.0s near-silence, 2.0-3.0s loud tone
        val pcm = ShortArray(sr * 3) { i ->
            val t = i.toDouble() / sr
            if (t in 1.0..2.0) {
                0
            } else {
                (sin(2.0 * PI * 440.0 * t) * 14000.0).toInt().toShort()
            }
        }
        val wavFile = File(context.cacheDir, "streaming_scan_test.wav")
        wavProcessor.writeWavFile(wavFile, pcm, sr, 1)
        try {
            val (audible, durMs) = mixer.detectAudibleSegmentsStreaming(
                uri = Uri.fromFile(wavFile),
                thresholdDb = -35f,
                minSilenceMs = 500L
            )
            assertTrue("Expected ~3000ms scanned duration, was $durMs", durMs in 2900L..3100L)
            assertEquals("Expected 2 speech segments around 1s silent gap", 2, audible.size)
            assertTrue("First speech starts near 0ms", audible[0].first <= 100L)
            assertTrue("Second speech resumes around 2000ms", audible[1].first in 1850L..2150L)
        } finally {
            wavFile.delete()
        }
    }

    @Test
    fun userGuideAndWhatsNew_dynamicallyTrackAppVersionAndCoverTimelineHub() {
        val whatsNewEn = StudioUserGuideContent.WHATS_NEW_ENGLISH
        val whatsNewHi = StudioUserGuideContent.WHATS_NEW_HINDI
        assertTrue(whatsNewEn.contains(BuildConfig.VERSION_NAME))
        assertTrue(whatsNewEn.contains(BuildConfig.VERSION_CODE.toString()))
        assertTrue(whatsNewHi.contains(BuildConfig.VERSION_NAME))
        assertFalse(whatsNewEn.contains("Version 5.4.0"))
        assertFalse(whatsNewHi.contains("Version 5.4.0"))

        val guideEn = StudioUserGuideContent.HELP_ENGLISH_GUIDE
        val guideHi = StudioUserGuideContent.HELP_HINDI_GUIDE
        assertTrue(guideEn.contains("Multi-Track Timeline"))
        assertTrue(guideEn.contains("Apply to Queue Edits"))
        assertTrue(guideEn.contains("Repeat Loop"))
        assertTrue(guideEn.contains("Strip Pauses"))
        assertTrue(guideEn.contains("20 Pro"))
        assertTrue(guideEn.contains("Cue Points"))
        assertTrue(guideHi.contains("Multi-Track Timeline"))
        assertTrue(guideHi.contains("Apply to Queue Edits"))
        assertTrue(guideHi.contains("Repeat Loop"))
    }
}
