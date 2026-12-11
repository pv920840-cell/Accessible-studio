package com.example

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.audio.AudioPlayerManager
import com.example.audio.AudioRecorderManager
import com.example.audio.StudioAudioProcessor
import com.example.audio.WavAudioProcessor
import com.example.data.MediaRepository
import com.example.data.StudioProjectStorage
import com.example.ui.components.VideoDeletePartPanel
import com.example.ui.components.VideoMultiTrackTimelinePanel
import com.example.ui.components.VideoOverlaysVfxPanel
import com.example.ui.studio.AudioFeatureTool
import com.example.ui.studio.AudioWorkspaceToolsSection
import com.example.ui.studio.VideoFeatureTool
import com.example.ui.studio.VideoProjectSessionState
import com.example.ui.studio.applyAllQueuedVideoEdits
import com.example.ui.studio.buildQueuedVideoEditFromDraft
import com.example.ui.theme.AccessibleStudioTheme
import com.example.video.BlurRegionConfig
import com.example.video.ImageOverlayConfig
import com.example.video.TextAnimationStyle
import com.example.video.TextOverlayPosition
import com.example.video.VideoAudioMixer
import com.example.video.VideoAudioOption
import com.example.video.VideoCutSegment
import com.example.video.VideoFilter
import com.example.video.VideoPlayerManager
import com.example.video.VideoStudioFeatureButton
import com.example.video.VideoVfx
import com.example.video.defaultVideoTracksState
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
class BugFixRegressionTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun videoBlurSliders_shortVideoDuration_neverThrowsEmptyRangeCrash() {
        composeRule.setContent {
            AccessibleStudioTheme {
                var blur by remember {
                    mutableStateOf(
                        BlurRegionConfig(
                            enabled = true,
                            startMs = 1500L,
                            endMs = 1800L,
                            intensity = 0.6f,
                            isMosaic = true
                        )
                    )
                }
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    VideoOverlaysVfxPanel(
                        durationMs = 500L,
                        textOverlay = "",
                        textPosition = TextOverlayPosition.BOTTOM_SUBTITLE,
                        textAnimStyle = TextAnimationStyle.STATIC,
                        onChangeTextOverlay = {},
                        onSelectTextPosition = {},
                        onSelectTextAnimStyle = {},
                        blurConfig = blur,
                        onUpdateBlurConfig = { blur = it },
                        imageOverlay = ImageOverlayConfig(
                            uri = Uri.parse("content://media/external/images/1"),
                            endMs = 1500L
                        ),
                        onPickOverlayImage = {},
                        onUpdateImageOverlay = {},
                        subtitleCues = emptyList(),
                        onImportSubtitleFile = {},
                        onLoadInlineSrtText = {},
                        onClearSubtitles = {},
                        selectedFilter = VideoFilter.NORMAL,
                        selectedVfx = VideoVfx.NONE,
                        onSelectFilter = {},
                        onSelectVfx = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("slider_blur_start").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("slider_blur_end").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Increase Blur End Time").performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("Decrease Blur End Time").performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("Increase Blur Start Time").performScrollTo().performClick()
        composeRule.onNodeWithTag("slider_image_overlay_duration").performScrollTo().assertIsDisplayed()
        composeRule.waitForIdle()
    }

    @Test
    fun sectionLevelQueuedEdit_mergesOnlyTargetSection_andImageOverlayHasSpecificSummary() {
        val base = VideoProjectSessionState(
            projectId = "proj_merge",
            title = "Clip.mp4",
            durationMs = 30_000L,
            trimStartMs = 2000L,
            trimEndMs = 18_000L,
            audioOption = VideoAudioOption.MUTE,
            selectedSpeed = 1.5f
        )

        val overlayDraft = VideoProjectSessionState(
            projectId = "proj_merge",
            title = "Clip.mp4",
            durationMs = 30_000L,
            textOverlay = "Hello Studio",
            selectedFilter = VideoFilter.NOIR_BW,
            imageOverlay = ImageOverlayConfig(
                uri = Uri.parse("content://media/external/images/42"),
                endMs = 4500L
            )
        )

        val sectionQueued = buildQueuedVideoEditFromDraft(
            tool = VideoFeatureTool.OVERLAYS_VFX,
            initialFeature = null,
            draft = overlayDraft
        )
        val imageQueued = buildQueuedVideoEditFromDraft(
            tool = VideoFeatureTool.OVERLAYS_VFX,
            initialFeature = VideoStudioFeatureButton.IMAGE_OVERLAY,
            draft = overlayDraft
        )

        assertTrue(imageQueued.summary.contains("Image overlay", ignoreCase = true))

        val applied = base.copy(queuedEdits = listOf(sectionQueued)).applyAllQueuedVideoEdits()
        assertEquals("Hello Studio", applied.textOverlay)
        assertEquals(VideoFilter.NOIR_BW, applied.selectedFilter)
        assertEquals(2000L, applied.trimStartMs)
        assertEquals(18_000L, applied.trimEndMs)
        assertEquals(VideoAudioOption.MUTE, applied.audioOption)
        assertEquals(1.5f, applied.selectedSpeed, 0.01f)
    }

    @Test
    fun audioWorkspaceVoiceOver_exposesAccessibleRepeatLoopSwitch_andAppliesWithoutLoopWhenOff() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sr = 16000
        val voice = ShortArray(sr * 2) { i -> ((kotlin.math.sin(i * 0.05) * 8000)).toInt().toShort() }
        val music = ShortArray(sr / 2) { i -> ((kotlin.math.sin(i * 0.09) * 12000)).toInt().toShort() }
        val processor = WavAudioProcessor(context)
        val player = AudioPlayerManager(context)
        val recorder = AudioRecorderManager(context)
        val mediaRepo = MediaRepository(context)
        var capturedApplied: ShortArray? = null

        try {
            composeRule.setContent {
                AccessibleStudioTheme {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        AudioWorkspaceToolsSection(
                            tool = AudioFeatureTool.VOICE_OVER,
                            sessionTitle = "Voice.wav",
                            pcm = voice,
                            sampleRate = sr,
                            currentPosMs = 0L,
                            durationMs = 2000L,
                            trimStartMs = 0L,
                            trimEndMs = 2000L,
                            clipboardPcm = music,
                            cuePoints = emptyList(),
                            audioProcessor = processor,
                            playerManager = player,
                            recorderManager = recorder,
                            mediaRepository = mediaRepo,
                            defaultExportFormat = "WAV",
                            onUpdateCuePoints = {},
                            onApplyPcmTransform = { _, transform ->
                                capturedApplied = transform(voice)
                            },
                            onAuditionPreviewBuffer = { _, _ -> },
                            onSeekTo = {},
                            onOpenRecordPermissionRequest = {}
                        )
                    }
                }
            }
            composeRule.waitForIdle()

            val loopSwitch = composeRule.onNodeWithTag("switch_vo_loop_music").performScrollTo()
            loopSwitch.assertIsDisplayed().assertIsOn()
            val desc = loopSwitch.fetchSemanticsNode().config
                .getOrNull(SemanticsProperties.ContentDescription)
                ?.joinToString(" ")
                .orEmpty()
            assertTrue("Expected Repeat Loop contentDescription, got: $desc", desc.contains("Repeat Loop"))

            loopSwitch.performClick()
            composeRule.waitForIdle()
            loopSwitch.assertIsOff()

            composeRule.onNodeWithTag("btn_vo_apply").performScrollTo().performClick()
            composeRule.waitForIdle()
            assertEquals(voice.size, capturedApplied?.size ?: 0)
            assertFalse(capturedApplied == null)
        } finally {
            player.release()
        }
    }

    @Test
    fun videoDeletePartAndMultiTrack_outOfRangeSegments_clampCleanlyWithoutCrash() {
        composeRule.setContent {
            AccessibleStudioTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    VideoDeletePartPanel(
                        durationMs = 800L,
                        currentPositionMs = 400L,
                        cutSegments = listOf(VideoCutSegment(startMs = 2500L, endMs = 6000L)),
                        onUpdateCutSegments = {},
                        onPlaySelection = { _, _ -> }
                    )
                    VideoMultiTrackTimelinePanel(
                        currentPositionMs = 5000L,
                        durationMs = 700L,
                        isPlaying = false,
                        tracks = defaultVideoTracksState(),
                        rippleEditEnabled = true,
                        selectedSpeed = 1.0f,
                        pitchCorrect = true,
                        showExtraControls = true,
                        onUpdateTracks = {},
                        onToggleRippleEdit = {},
                        onRippleDeleteRange = { _, _ -> },
                        onSeekTo = {},
                        onTogglePlayPause = {},
                        onJumpNextSpeech = {},
                        onJumpNextSilence = {},
                        onChangeSpeed = {},
                        onTogglePitchCorrect = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("panel_video_delete_part").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("section_video_multi_track").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("btn_ripple_mark_start").performScrollTo().performClick()
        composeRule.onNodeWithTag("btn_video_ripple_delete").performScrollTo().performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun projectDraftRestore_clampsInvertedTrimRangeSpeedAndBitrate() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val draftToSave = VideoProjectSessionState(
            projectId = "proj_round2_clamp",
            title = "Draft.mp4",
            durationMs = 5000L,
            trimStartMs = 9500L,
            trimEndMs = 2000L,
            selectedSpeed = 8.0f,
            customBitrateMbps = 25.0f
        )
        StudioProjectStorage.saveVideoProjectDraft(context, draftToSave)

        val base = VideoProjectSessionState(
            projectId = "proj_round2_clamp",
            title = "Draft.mp4",
            durationMs = 5000L,
            trimStartMs = 0L,
            trimEndMs = 5000L
        )
        val restored = StudioProjectStorage.applyVideoProjectDraftIfPresent(context, base)

        assertTrue("Expected trimStartMs < trimEndMs, got ${restored.trimStartMs}..${restored.trimEndMs}", restored.trimStartMs < restored.trimEndMs)
        assertEquals(2000L, restored.trimEndMs)
        assertEquals(4.0f, restored.selectedSpeed, 0.01f)
        assertEquals(12.0f, restored.customBitrateMbps, 0.01f)
    }

    @Test
    fun videoAudioMixer_andStudioProcessor_handleExtremeSpeedZeroRatioAndEmptyInput() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val mixer = VideoAudioMixer(context)
        val pcm = ShortArray(44100) { i -> (kotlin.math.sin(i * 0.04) * 9000).toInt().toShort() }

        val slowClamped = mixer.changeSpeed(pcm, speed = 0.0f, keepPitch = true)
        assertTrue(slowClamped.size > pcm.size)

        val fast4x = mixer.changeSpeed(pcm, speed = 4.0f, keepPitch = true)
        assertTrue(fast4x.isNotEmpty() && fast4x.size < pcm.size / 2)

        val compSafe = StudioAudioProcessor.applyCompressor(pcm, thresholdDb = -18f, ratio = 0f)
        assertEquals(pcm.size, compSafe.size)

        val emptyEq = StudioAudioProcessor.apply7BandEq(ShortArray(0), 3f, 2f, 0f, 0f, 0f, 2f, 3f)
        assertEquals(0, emptyEq.size)
    }

    @Test
    fun audioWorkspaceDeleteMultiAndAutoSplitter_shortDurationInvertedRange_neverCrashes() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sr = 16000
        val shortPcm = ShortArray(160) { 1000 }
        val processor = WavAudioProcessor(context)
        val player = AudioPlayerManager(context)
        val recorder = AudioRecorderManager(context)
        val mediaRepo = MediaRepository(context)

        try {
            composeRule.setContent {
                AccessibleStudioTheme {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        AudioWorkspaceToolsSection(
                            tool = AudioFeatureTool.DELETE_PART_MULTI,
                            sessionTitle = "Tiny.wav",
                            pcm = shortPcm,
                            sampleRate = sr,
                            currentPosMs = 5L,
                            durationMs = 10L,
                            trimStartMs = 9L,
                            trimEndMs = 0L,
                            clipboardPcm = null,
                            cuePoints = emptyList(),
                            audioProcessor = processor,
                            playerManager = player,
                            recorderManager = recorder,
                            mediaRepository = mediaRepo,
                            defaultExportFormat = "WAV",
                            onUpdateCuePoints = {},
                            onApplyPcmTransform = { _, _ -> },
                            onAuditionPreviewBuffer = { _, _ -> },
                            onSeekTo = {},
                            onOpenRecordPermissionRequest = {}
                        )
                        AudioWorkspaceToolsSection(
                            tool = AudioFeatureTool.AUTO_SPLITTER,
                            sessionTitle = "Tiny.wav",
                            pcm = shortPcm,
                            sampleRate = sr,
                            currentPosMs = 5L,
                            durationMs = 10L,
                            trimStartMs = 9L,
                            trimEndMs = 0L,
                            clipboardPcm = null,
                            cuePoints = emptyList(),
                            audioProcessor = processor,
                            playerManager = player,
                            recorderManager = recorder,
                            mediaRepository = mediaRepo,
                            defaultExportFormat = "WAV",
                            onUpdateCuePoints = {},
                            onApplyPcmTransform = { _, _ -> },
                            onAuditionPreviewBuffer = { _, _ -> },
                            onSeekTo = {},
                            onOpenRecordPermissionRequest = {}
                        )
                    }
                }
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("card_workspace_delete_multi").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("card_workspace_auto_splitter").performScrollTo().assertIsDisplayed()
        } finally {
            player.release()
        }
    }

    @Test
    fun videoPlayerManager_invalidRangeAndScrubRace_doNotCrash() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val player = VideoPlayerManager(context)
        try {
            player.playRangeSequence(listOf(500L to 100L))
            player.scrubPreviewAt(250L)
            player.play(startMs = 0L, endLimitMs = 500L)
            player.pause()
        } finally {
            player.release()
        }
    }
}
