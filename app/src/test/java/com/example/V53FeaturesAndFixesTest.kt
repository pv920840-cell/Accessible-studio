package com.example

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.example.video.VideoCutSegment
import com.example.audio.AudioEffectsProEngine
import com.example.audio.AudioPlayerManager
import com.example.audio.AudioRecorderManager
import com.example.audio.StudioAudioProcessor
import com.example.audio.WavAudioProcessor
import com.example.data.MediaRepository
import com.example.data.StudioPreferences
import com.example.ui.components.VideoDeletePartPanel
import com.example.ui.components.VideoMultiDeletePanel
import com.example.ui.components.VideoMultiTrimPanel
import com.example.ui.components.VideoTrimmerPrecisionPanel
import com.example.ui.studio.AudioFeatureTool
import com.example.ui.studio.AudioFeatureWorkspaceScreen
import com.example.ui.studio.AudioProjectSessionState
import com.example.ui.theme.AccessibleStudioTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class V53FeaturesAndFixesTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun countZeroCrossings(samples: ShortArray, startIdx: Int, endIdx: Int): Int {
        var count = 0
        val from = startIdx.coerceIn(0, samples.lastIndex.coerceAtLeast(0))
        val to = endIdx.coerceIn(from + 1, samples.size)
        for (i in from + 1 until to) {
            if ((samples[i - 1] < 0 && samples[i] >= 0) || (samples[i - 1] >= 0 && samples[i] < 0)) {
                count++
            }
        }
        return count
    }

    @Test
    fun dopplerDsp_producesDurationIndependentPitchSweepAndMeasuredDcOffset() {
        val sr = 44100
        // 1s and 5s sine waves at 440Hz
        for (seconds in listOf(1, 5)) {
            val tone = ShortArray(sr * seconds) { i ->
                (sin(2.0 * PI * 440.0 * i / sr) * 18000.0).toInt().toShort()
            }
            val dopplered = AudioEffectsProEngine.applyDopplerMotion(
                samples = tone,
                dopplerIntensity = 0.85f,
                proximityDepth = 0.80f,
                passes = 1,
                sampleRate = sr
            )
            assertEquals(tone.size, dopplered.size)
            val maxPeak = dopplered.maxOf { abs(it.toInt()) }
            assertTrue("Doppler output should remain non-clipped and audible ($maxPeak)", maxPeak in 4000..32767)

            val earlyZc = countZeroCrossings(dopplered, 0, dopplered.size / 4)
            val lateZc = countZeroCrossings(dopplered, (dopplered.size * 3) / 4, dopplered.size)
            assertTrue("Early approach should be higher pitch than late recede ($earlyZc vs $lateZc)", earlyZc > lateZc)
        }

        // Verify DC Offset measurement & removal
        val biased = ShortArray(sr) { i ->
            (3277 + (sin(2.0 * PI * 300.0 * i / sr) * 5000.0).toInt()).toShort()
        }
        val measuredPct = StudioAudioProcessor.measureDcOffsetPercent(biased)
        assertTrue("Detected DC offset should be ~+10%, was $measuredPct", measuredPct > 8.0f && measuredPct < 12.0f)
        val centered = StudioAudioProcessor.removeDcOffset(biased)
        val postPct = StudioAudioProcessor.measureDcOffsetPercent(centered)
        assertTrue("DC offset after removal should be near 0%, was $postPct", abs(postPct) < 0.5f)
    }

    @Test
    fun fxButtons_excludeOpenWord_andSeparateDopplerAndDcOffsetPanels() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sr = 44100
        val raw = ShortArray(sr * 2) { i ->
            (2500 + (sin(2.0 * PI * 350.0 * i / sr) * 8000.0).toInt()).toShort()
        }
        val session = AudioProjectSessionState(
            projectId = "v53_fx_sep",
            title = "V53 FX Test",
            baseFileName = "V53Fx",
            pcm = raw,
            sampleRate = sr,
            trimStartMs = 0L,
            trimEndMs = 2000L
        )
        val processor = WavAudioProcessor(context)
        val player = AudioPlayerManager(context)
        val recorder = AudioRecorderManager(context)
        val repo = MediaRepository(context)

        try {
            composeRule.setContent {
                AccessibleStudioTheme {
                    AudioFeatureWorkspaceScreen(
                        tool = AudioFeatureTool.EFFECTS_CLEANING,
                        session = session,
                        audioProcessor = processor,
                        playerManager = player,
                        recorderManager = recorder,
                        mediaRepository = repo,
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

            // Verify zero FX category buttons contain the word "Open" in text or TalkBack description
            val fxTabTags = listOf(
                "btn_fx_tab_adaptive_denoise",
                "btn_fx_tab_dc_offset",
                "btn_fx_tab_doppler",
                "btn_fx_tab_dsp_compressor",
                "btn_fx_tab_pro_chains"
            )
            fxTabTags.forEach { tag ->
                val node = composeRule.onNodeWithTag(tag).performScrollTo().fetchSemanticsNode()
                val textJoined = node.config.getOrElse(SemanticsProperties.Text) { emptyList() }.joinToString(" ") { it.text }
                val cdJoined = node.config.getOrElse(SemanticsProperties.ContentDescription) { emptyList() }.joinToString(" ")
                assertFalse("FX button $tag visible text must not contain 'Open': $textJoined", textJoined.contains("Open", ignoreCase = true))
                assertFalse("FX button $tag contentDescription must not contain 'Open': $cdJoined", cdJoined.contains("Open", ignoreCase = true))
            }

            // Separate DC Offset panel
            composeRule.onNodeWithTag("btn_fx_tab_dc_offset").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("card_single_fx_dc_offset").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("txt_dc_offset_detected").assertExists()
            composeRule.onNodeWithTag("slider_fx_dc_offset_shift").assertExists()
            composeRule.onNodeWithTag("btn_fx_dc_offset").performScrollTo().performClick()
            composeRule.waitUntil(timeoutMillis = 3_000L) {
                composeRule.onAllNodes(hasTestTag("card_effects_category_list")).fetchSemanticsNodes().isNotEmpty()
            }

            // Separate Doppler panel
            composeRule.onNodeWithTag("btn_fx_tab_doppler").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("card_single_fx_doppler").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("slider_fx_doppler_intensity").assertExists()
            composeRule.onNodeWithTag("slider_fx_doppler_proximity").assertExists()
            composeRule.onNodeWithTag("slider_fx_doppler_passes").assertExists()
            composeRule.onNodeWithTag("btn_fx_apply_doppler").assertExists()
        } finally {
            player.release()
        }
    }

    @Test
    fun videoPrecisionPanels_stepSliderSingleTapTimeReadoutDoubleTapSliderPlayAndStreamCopy() {
        var trimStart by mutableLongStateOf(1000L)
        var trimEnd by mutableLongStateOf(5000L)
        var trimStreamCopy by mutableStateOf(true)
        var multiTrimStreamCopy by mutableStateOf(true)
        var delStreamCopy by mutableStateOf(true)
        var multiDelStreamCopy by mutableStateOf(true)
        var doubleTapPlayedFrom = -1L

        composeRule.setContent {
            AccessibleStudioTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    VideoTrimmerPrecisionPanel(
                        durationMs = 20_000L,
                        currentPositionMs = 4250L,
                        trimStartMs = trimStart,
                        trimEndMs = trimEnd,
                        streamCopyTrim = trimStreamCopy,
                        onUpdateTrim = { s, e, sc ->
                            trimStart = s
                            trimEnd = e
                            trimStreamCopy = sc
                        },
                        onPlaySelection = { s, _ -> doubleTapPlayedFrom = s },
                        onScrubPreview = {}
                    )
                    VideoMultiTrimPanel(
                        durationMs = 20_000L,
                        currentPositionMs = 4250L,
                        multiTrimClips = listOf(VideoCutSegment(startMs = 0L, endMs = 8000L)),
                        onUpdateMultiTrimClips = {},
                        onPlaySelection = { _, _ -> },
                        onScrubPreview = {},
                        streamCopyTrim = multiTrimStreamCopy,
                        onToggleStreamCopyTrim = { multiTrimStreamCopy = it }
                    )
                    VideoDeletePartPanel(
                        durationMs = 20_000L,
                        currentPositionMs = 4250L,
                        cutSegments = listOf(VideoCutSegment(startMs = 2000L, endMs = 5000L)),
                        onUpdateCutSegments = {},
                        onPlaySelection = { _, _ -> },
                        onScrubPreview = {},
                        streamCopyTrim = delStreamCopy,
                        onToggleStreamCopyTrim = { delStreamCopy = it }
                    )
                    VideoMultiDeletePanel(
                        durationMs = 20_000L,
                        currentPositionMs = 4250L,
                        cutSegments = emptyList(),
                        onUpdateCutSegments = {},
                        onPlaySelection = { _, _ -> },
                        onScrubPreview = {},
                        streamCopyTrim = multiDelStreamCopy,
                        onToggleStreamCopyTrim = { multiDelStreamCopy = it }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Step Slider defaults to 1 s and steps cleanly down to 1 ms via Finer button
        composeRule.onNodeWithTag("slider_trimmer_step").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("txt_trimmer_step_value").assertExists()

        // Single-tap directly on readout opens MM:SS:mmm dialog (combinedClickable waits doubleTapTimeout for single tap)
        composeRule.onNodeWithTag("readout_trimmer_start_time").performScrollTo().performClick()
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dialog_direct_time_input").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_time_input_cancel").performClick()
        composeRule.waitForIdle()

        // Double-tap on Start slider plays from trimStart
        composeRule.onNodeWithTag("slider_trimmer_start").performScrollTo().performTouchInput {
            doubleClick()
        }
        composeRule.waitForIdle()
        assertTrue("Double-tapping trimmer start slider should trigger playback ($doubleTapPlayedFrom)", doubleTapPlayedFrom >= 0L)

        // Stream copy toggles exist across Multi-Trim, Delete Part, and Multi-Delete panels
        composeRule.onNodeWithTag("switch_multi_trim_stream_copy").performScrollTo().assertExists()
        composeRule.onNodeWithTag("switch_delete_part_stream_copy").performScrollTo().assertExists()
        composeRule.onNodeWithTag("switch_multi_delete_stream_copy").performScrollTo().assertExists()
    }

    @Test
    fun voiceOver_presentsTwoCleanOptions_selectAudioAndSelectMusic_evenWhenEmpty() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val processor = WavAudioProcessor(context)
        val player = AudioPlayerManager(context)
        val recorder = AudioRecorderManager(context)
        val mediaRepo = MediaRepository(context)
        val emptySession = AudioProjectSessionState(
            projectId = "vo_two_options",
            title = "Voiceover Direct",
            baseFileName = "VoiceoverDirect",
            pcm = ShortArray(0),
            sampleRate = 44100
        )

        try {
            composeRule.setContent {
                AccessibleStudioTheme {
                    AudioFeatureWorkspaceScreen(
                        tool = AudioFeatureTool.VOICE_OVER,
                        session = emptySession,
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

            composeRule.onNodeWithTag("card_workspace_voice_over").assertIsDisplayed()
            composeRule.onNodeWithTag("btn_vo_select_audio").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("btn_vo_select_music").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("card_vo_audio_preview").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("btn_vo_pick_clip").assertDoesNotExist()
            composeRule.onNodeWithTag("card_workspace_load_audio_inline").assertDoesNotExist()
        } finally {
            player.release()
        }
    }
}
