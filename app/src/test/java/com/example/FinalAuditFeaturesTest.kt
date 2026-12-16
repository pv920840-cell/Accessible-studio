package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.audio.AudioPlayerManager
import com.example.audio.AudioRecorderManager
import com.example.audio.StudioAudioProcessor
import com.example.audio.WavAudioProcessor
import com.example.data.MediaRepository
import com.example.data.StudioPreferences
import com.example.ui.components.WaveformViewportMath
import com.example.ui.studio.AudioFeatureTool
import com.example.ui.studio.AudioFeatureWorkspaceScreen
import com.example.ui.studio.AudioProjectSessionState
import com.example.ui.studio.StudioRootCoordinator
import com.example.ui.theme.AccessibleStudioTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.PI
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FinalAuditFeaturesTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun applyToSelectionRange_subRangeIsolationAndFullTrackRender() {
        val sr = 44100
        val totalSamples = sr * 3
        val input = ShortArray(totalSamples) { i ->
            (sin(2.0 * PI * 440.0 * i / sr) * 4000.0).toInt().toShort()
        }

        // Sub-range [1000ms, 2000ms]: apply +6 dB gain
        val subResult = StudioAudioProcessor.applyToSelectionRange(
            samples = input,
            startMs = 1000L,
            endMs = 2000L,
            sampleRate = sr,
            fadeMs = 8
        ) { region ->
            StudioAudioProcessor.applyGainDb(region, 6f, sampleRate = sr)
        }

        assertEquals(input.size, subResult.size)

        // Outside [0..950ms] and [2050..3000ms] must remain bit-exact untouched
        val earlyMarginEnd = (0.95 * sr).toInt()
        for (i in 0 until earlyMarginEnd) {
            assertEquals("Pre-selection sample $i modified", input[i], subResult[i])
        }
        val lateMarginStart = (2.05 * sr).toInt()
        for (i in lateMarginStart until totalSamples) {
            assertEquals("Post-selection sample $i modified", input[i], subResult[i])
        }

        // Inside [1050ms..1950ms] must be modified (boosted ~2x)
        val innerStart = (1.05 * sr).toInt()
        val innerEnd = (1.95 * sr).toInt()
        var modifiedCount = 0
        for (i in innerStart until innerEnd) {
            if (subResult[i] != input[i]) modifiedCount++
        }
        assertTrue("Expected boosted samples inside target range", modifiedCount > (innerEnd - innerStart) / 2)

        // Full-track [0ms, 3000ms] processes the entire track cleanly
        val fullResult = StudioAudioProcessor.applyToSelectionRange(
            samples = input,
            startMs = 0L,
            endMs = 3000L,
            sampleRate = sr,
            fadeMs = 8
        ) { region ->
            StudioAudioProcessor.applyGainDb(region, 6f, sampleRate = sr)
        }
        assertEquals(input.size, fullResult.size)
        val earlyStart = (0.25 * sr).toInt()
        val lateStart = (2.75 * sr).toInt()
        val earlyPeakOut = (earlyStart until (earlyStart + 200)).maxOf { kotlin.math.abs(fullResult[it].toInt()) }
        val earlyPeakIn = (earlyStart until (earlyStart + 200)).maxOf { kotlin.math.abs(input[it].toInt()) }
        val latePeakOut = (lateStart until (lateStart + 200)).maxOf { kotlin.math.abs(fullResult[it].toInt()) }
        val latePeakIn = (lateStart until (lateStart + 200)).maxOf { kotlin.math.abs(input[it].toInt()) }
        assertTrue("Early portion should be boosted on full-track render", earlyPeakOut > earlyPeakIn)
        assertTrue("Late portion should be boosted on full-track render", latePeakOut > latePeakIn)
    }

    @Test
    fun non44100SampleRate_precisionAlignmentAndEffectScoping() {
        for (sr in listOf(22050, 48000)) {
            val durationMs = 3000L
            val totalSamples = sr * 3
            val input = ShortArray(totalSamples) { i ->
                (sin(2.0 * PI * 300.0 * i / sr) * 5000.0).toInt().toShort()
            }

            assertTrue(StudioAudioProcessor.isSubRangeSelection(totalSamples, 1000L, 2000L, sr))
            assertFalse(StudioAudioProcessor.isSubRangeSelection(totalSamples, 0L, durationMs, sr))

            val gainScoped = StudioAudioProcessor.applyGainDb(input, 6f, 1000L, 2000L, sampleRate = sr)
            assertEquals(input.size, gainScoped.size)
            assertEquals(input[sr / 4], gainScoped[sr / 4])
            assertEquals(input[(sr * 2.75).toInt()], gainScoped[(sr * 2.75).toInt()])
            val midIdx = (sr * 1.5).toInt()
            val midPeakOut = (midIdx until (midIdx + 200)).maxOf { kotlin.math.abs(gainScoped[it].toInt()) }
            val midPeakIn = (midIdx until (midIdx + 200)).maxOf { kotlin.math.abs(input[it].toInt()) }
            assertTrue(
                "Middle of 1000..2000ms at $sr Hz should be amplified",
                midPeakOut > midPeakIn
            )

            val faded = StudioAudioProcessor.fadeInSelection(input, 1000L, 2000L, sampleRate = sr)
            assertEquals(input[sr / 2], faded[sr / 2])
            assertEquals(0, faded[sr].toInt())

            val deleted = StudioAudioProcessor.deleteSelection(input, 1000L, 2000L, sampleRate = sr)
            assertEquals(sr * 2, deleted.size)

            val hpf = StudioAudioProcessor.applyToSelectionRange(input, 1000L, 2000L, sampleRate = sr) { region ->
                StudioAudioProcessor.applyHighPassFilter(region, 800f, sampleRate = sr)
            }
            assertEquals(input.size, hpf.size)
            assertEquals(input[sr / 5], hpf[sr / 5])
        }
    }

    @Test
    fun waveformViewportMath_recommendedStepMsAndZoomFeedback() {
        val durationMs = 120_000L
        val stepFull = WaveformViewportMath.recommendedStepMs(120_000L, durationMs)
        val stepMed = WaveformViewportMath.recommendedStepMs(10_000L, durationMs)
        val stepTight = WaveformViewportMath.recommendedStepMs(1_500L, durationMs)
        val stepMicro = WaveformViewportMath.recommendedStepMs(200L, durationMs)

        assertTrue("Steps should shrink monotonically as zoom increases", stepFull > stepMed)
        assertTrue(stepMed > stepTight)
        assertTrue(stepTight > stepMicro)
        assertEquals(25L, stepMicro)

        val feedback = WaveformViewportMath.formatZoomFeedback(
            zoomFactor = 4.0f,
            windowSpanMs = 1_500L,
            durationMs = 6_000L,
            cursorMs = 2_000L
        )
        assertTrue(feedback.contains("4.0x"))
        assertTrue(feedback.contains("step"))
        assertTrue(feedback.contains("cursor"))
    }

    @Test
    fun trimWorkspace_zoomNeverAutoPlaysAndStepControlsAlignWithZoom() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val player = AudioPlayerManager(context)
        val recorder = AudioRecorderManager(context)
        val processor = WavAudioProcessor(context)
        val mediaRepo = MediaRepository(context)
        val sr = 44100
        // 20 seconds audio
        val pcm = ShortArray(sr * 20) { i ->
            (sin(2.0 * PI * 440.0 * i / sr) * 6000.0).toInt().toShort()
        }
        val session = AudioProjectSessionState(
            projectId = "trim_zoom_step_test",
            title = "Long Speech",
            baseFileName = "LongSpeech",
            pcm = pcm,
            sampleRate = sr,
            trimStartMs = 2000L,
            trimEndMs = 8000L
        )

        try {
            composeRule.setContent {
                AccessibleStudioTheme {
                    AudioFeatureWorkspaceScreen(
                        tool = AudioFeatureTool.TRIM_CUT,
                        session = session,
                        audioProcessor = processor,
                        playerManager = player,
                        recorderManager = recorder,
                        mediaRepository = mediaRepo,
                        hapticsEnabled = false,
                        isHighContrast = false,
                        defaultExportFormat = "WAV",
                        followCursor = true,
                        onToggleHighContrast = {},
                        onOpenAbout = {},
                        onOpenSettings = {},
                        onOpenHelp = {},
                        onOpenWhatsNew = {},
                        onOpenBatchProcessing = {},
                        onSaveAndReturn = {},
                        onCancelBack = {},
                        recordingSettings = StudioPreferences.loadSettings(context)
                    )
                }
            }
            composeRule.waitForIdle()

            // Place cursor at an exact non-zero timestamp before zooming
            player.seekTo(7500L)
            composeRule.waitForIdle()
            assertFalse("Playback must initially be stopped", player.isPlaying.value)

            // Trigger Zoom In twice — must NOT start playback and must preserve exact cursor position
            composeRule.onNodeWithTag("btn_zoom_in").performScrollTo().performClick()
            composeRule.waitForIdle()
            assertFalse("Zoom In must NEVER auto-play audio", player.isPlaying.value)
            assertEquals("Zoom In must preserve cursor position", 7500L, player.currentPositionMs.value)

            composeRule.onNodeWithTag("btn_zoom_in").performScrollTo().performClick()
            composeRule.waitForIdle()
            assertFalse("Second Zoom In must NEVER auto-play audio", player.isPlaying.value)
            assertEquals(7500L, player.currentPositionMs.value)

            // Expected step at 5000 ms window (20_000 -> 10_000 -> 5_000): 250 ms
            val expectedStep = WaveformViewportMath.recommendedStepMs(5000L, 20_000L)
            composeRule.onNodeWithTag("btn_workspace_step_forward").performScrollTo().assertIsDisplayed().performClick()
            composeRule.waitForIdle()
            assertEquals(7500L + expectedStep, player.currentPositionMs.value)

            composeRule.onNodeWithTag("btn_workspace_step_back").performScrollTo().assertIsDisplayed().performClick()
            composeRule.waitForIdle()
            assertEquals(7500L, player.currentPositionMs.value)

            // Trigger Zoom Out — must NOT start playback and must preserve cursor
            composeRule.onNodeWithTag("btn_zoom_out").performScrollTo().performClick()
            composeRule.waitForIdle()
            assertFalse("Zoom Out must NEVER auto-play audio", player.isPlaying.value)
            assertEquals(7500L, player.currentPositionMs.value)

            // Dedicated preview buttons are present
            composeRule.onNodeWithTag("btn_workspace_preview").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("btn_preview_cursor").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("btn_preview_trim").performScrollTo().assertIsDisplayed()
        } finally {
            player.release()
        }
    }

    @Test
    fun effectsWorkspace_targetScopeAndNoiseProfileSeparation() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val player = AudioPlayerManager(context)
        val recorder = AudioRecorderManager(context)
        val processor = WavAudioProcessor(context)
        val mediaRepo = MediaRepository(context)
        val sr = 44100
        // 3-second PCM with distinct regions: 0..1s = 2000, 1..2s = ramp, 2..3s = 6000
        val pcm = ShortArray(sr * 3) { i ->
            when {
                i < sr -> 2000
                i < sr * 2 -> ((i - sr) / 5).coerceIn(-30000, 30000).toShort()
                else -> 6000
            }
        }
        val session = AudioProjectSessionState(
            projectId = "effects_scope_test",
            title = "Scoped Signal",
            baseFileName = "ScopedSignal",
            pcm = pcm,
            sampleRate = sr,
            trimStartMs = 1000L,
            trimEndMs = 2000L
        )
        var savedSession: AudioProjectSessionState? = null

        try {
            composeRule.setContent {
                AccessibleStudioTheme {
                    AudioFeatureWorkspaceScreen(
                        tool = AudioFeatureTool.EFFECTS_CLEANING,
                        session = session,
                        audioProcessor = processor,
                        playerManager = player,
                        recorderManager = recorder,
                        mediaRepository = mediaRepo,
                        hapticsEnabled = false,
                        isHighContrast = false,
                        defaultExportFormat = "WAV",
                        followCursor = true,
                        onToggleHighContrast = {},
                        onOpenAbout = {},
                        onOpenSettings = {},
                        onOpenHelp = {},
                        onOpenWhatsNew = {},
                        onOpenBatchProcessing = {},
                        onSaveAndReturn = { savedSession = it },
                        onCancelBack = {},
                        recordingSettings = StudioPreferences.loadSettings(context)
                    )
                }
            }
            composeRule.waitForIdle()

            // The Effects Scope card now carries the whole flow: play, mark, scope, apply all
            composeRule.onNodeWithTag("card_effects_target_scope").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("btn_effects_play").assertExists()
            composeRule.onNodeWithTag("btn_effects_set_start").assertExists()
            composeRule.onNodeWithTag("btn_effects_set_end").assertExists()
            composeRule.onNodeWithTag("btn_effects_apply_all").assertExists()
            composeRule.onNodeWithTag("btn_effects_full_track").assertIsDisplayed()

            // Open Adaptive Spectral De-Noise single-effect panel, test Noise Profile learning, then go back
            composeRule.onNodeWithTag("btn_fx_tab_adaptive_denoise").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("btn_dn_learn_profile").performScrollTo().assertIsDisplayed().performClick()
            composeRule.waitUntil(timeoutMillis = 3_000L) {
                composeRule.onAllNodesWithTag("btn_dn_clear_profile").fetchSemanticsNodes().isNotEmpty()
            }
            assertTrue(
                "Learning noise profile should expose Auto Adaptive clear button",
                composeRule.onAllNodesWithTag("btn_dn_clear_profile").fetchSemanticsNodes().isNotEmpty()
            )
            composeRule.onNodeWithTag("btn_fx_back_to_list").performScrollTo().performClick()
            composeRule.waitForIdle()

            // Open Speed & Reverse single-effect panel and apply Reverse strictly on [1000ms..2000ms]; panel auto-closes
            composeRule.onNodeWithTag("btn_fx_tab_speed_reverse").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("btn_fx_reverse").performScrollTo().performClick()
            composeRule.waitUntil(timeoutMillis = 3_000L) {
                composeRule.onAllNodesWithTag("btn_fx_tab_adaptive_denoise").fetchSemanticsNodes().isNotEmpty()
            }

            // Switch target scope to Full Track without clearing learned noise profile
            composeRule.onNodeWithTag("btn_effects_full_track").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("btn_fx_tab_adaptive_denoise").performScrollTo().performClick()
            composeRule.waitForIdle()
            assertTrue(
                "Switching target scope to Full Track must keep learned noise profile",
                composeRule.onAllNodesWithTag("btn_dn_clear_profile").fetchSemanticsNodes().isNotEmpty()
            )
            composeRule.onNodeWithTag("btn_fx_back_to_list").performScrollTo().performClick()
            composeRule.waitForIdle()

            // Save and inspect resulting PCM
            composeRule.onNodeWithTag("btn_workspace_save").performClick()
            composeRule.waitForIdle()

            val saved = savedSession
            assertNotNull(saved)
            // Outer regions outside [1000..2000ms] fade window must remain untouched
            assertEquals(2000.toShort(), saved!!.pcm[sr / 2])
            assertEquals(6000.toShort(), saved.pcm[(sr * 2.5).toInt()])
        } finally {
            player.release()
        }
    }

    @Test
    fun directEntryAndVoiceRecorder_invariance() {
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

        // Direct entry into Trim without "Create Project" first
        composeRule.onNodeWithTag("btn_home_audio_editor").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("btn_audio_editor_trim").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("card_workspace_load_audio_inline").assertExists()

        // Backing out returns cleanly to Project Hub, and Voice Recorder opens directly without file picker
        composeRule.onNodeWithTag("btn_workspace_back").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hub_features_grid").performScrollToNode(hasTestTag(AudioFeatureTool.RECORD_VOICE.tag))
        composeRule.onNodeWithTag(AudioFeatureTool.RECORD_VOICE.tag).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dialog_audio_source_prompt").assertDoesNotExist()
        composeRule.onNodeWithTag("card_workspace_load_audio_inline").assertDoesNotExist()
        composeRule.onNodeWithTag("btn_workspace_start_record").assertExists()
    }
}
