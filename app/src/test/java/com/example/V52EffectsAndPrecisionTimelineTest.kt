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
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.example.audio.AudioPlayerManager
import com.example.audio.AudioRecorderManager
import com.example.audio.StudioDspEffectType
import com.example.audio.WavAudioProcessor
import com.example.data.MediaRepository
import com.example.data.StudioPreferences
import com.example.ui.components.VideoSplitterPanel
import com.example.ui.components.VideoTrimmerPrecisionPanel
import com.example.ui.studio.AudioFeatureTool
import com.example.ui.studio.AudioFeatureWorkspaceScreen
import com.example.ui.studio.AudioProjectSessionState
import com.example.ui.theme.AccessibleStudioTheme
import org.junit.Assert.assertEquals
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
class V52EffectsAndPrecisionTimelineTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun effectsWorkspace_opensSingleEffectPanelWithPresetsAndAutoClosesOnApplyPreservingOuterRange() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sr = 44100
        // 3 seconds total: 0..1s quiet (+2000), 1..2s mid tone, 2..3s quiet (+6000)
        val raw = ShortArray(sr * 3) { idx ->
            when {
                idx < sr -> 2000
                idx < sr * 2 -> (sin(2.0 * PI * 440.0 * idx / sr) * 4000.0).toInt().toShort()
                else -> 6000
            }
        }
        val session = AudioProjectSessionState(
            projectId = "v52_fx_isolation",
            title = "V52 FX Isolation",
            baseFileName = "V52Fx",
            pcm = raw,
            sampleRate = sr,
            trimStartMs = 1000L,
            trimEndMs = 2000L
        )
        val processor = WavAudioProcessor(context)
        val player = AudioPlayerManager(context)
        val recorder = AudioRecorderManager(context)
        val repo = MediaRepository(context)
        var saved: AudioProjectSessionState? = null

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
                        onSaveAndReturn = { saved = it },
                        onCancelBack = {},
                        recordingSettings = StudioPreferences.loadSettings(context)
                    )
                }
            }
            composeRule.waitForIdle()

            // Start and end marker buttons now sit in the Effects Scope card
            composeRule.onNodeWithTag("btn_effects_set_start").assertExists()
            composeRule.onNodeWithTag("btn_effects_set_end").assertExists()
            composeRule.onNodeWithTag("card_effects_category_list").assertIsDisplayed()

            // Open single Pro DSP effect (Parametric EQ) and confirm isolated panel has presets + sliders + preview + apply + cancel/back
            composeRule.onNodeWithTag("btn_fx_tab_dsp_${StudioDspEffectType.PARAMETRIC_EQ.id}")
                .performScrollTo()
                .performClick()
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("card_single_fx_dsp_${StudioDspEffectType.PARAMETRIC_EQ.id}").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("row_dsp_single_presets").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("chip_dsp_preset_studio_balanced").performScrollTo().performClick()
            composeRule.onNodeWithTag("btn_dsp_preview_single").assertExists()
            composeRule.onNodeWithTag("btn_fx_back_to_list").assertExists()
            // Sibling list must be hidden while inside a single-effect panel
            composeRule.onNodeWithTag("card_effects_category_list").assertDoesNotExist()

            // Apply single DSP effect and verify panel auto-closes back to category list
            composeRule.onNodeWithTag("btn_dsp_apply_single").performScrollTo().performClick()
            composeRule.waitUntil(timeoutMillis = 3_000L) {
                composeRule.onAllNodes(hasTestTag("card_effects_category_list")).fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("card_effects_category_list").performScrollTo().assertIsDisplayed()

            // Save and verify full track duration & untouched outer audio
            composeRule.onNodeWithTag("btn_workspace_save").performClick()
            composeRule.waitForIdle()
            val out = saved!!
            assertEquals(raw.size, out.pcm.size)
            assertEquals(2000.toShort(), out.pcm[sr / 2])
            assertEquals(6000.toShort(), out.pcm[(sr * 2.5).toInt()])
        } finally {
            player.release()
        }
    }

    @Test
    fun videoTrimmerAndSplitter_support1MsStepAndDirectMMSSmmmEntry() {
        var trimStart by mutableLongStateOf(1000L)
        var trimEnd by mutableLongStateOf(5000L)
        var streamCopy by mutableStateOf(true)
        var splitPoints by mutableStateOf(emptyList<Long>())
        var previewSplitMs = -1L

        composeRule.setContent {
            AccessibleStudioTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    VideoTrimmerPrecisionPanel(
                        durationMs = 20_000L,
                        currentPositionMs = 4250L,
                        trimStartMs = trimStart,
                        trimEndMs = trimEnd,
                        streamCopyTrim = streamCopy,
                        onUpdateTrim = { s, e, sc ->
                            trimStart = s
                            trimEnd = e
                            streamCopy = sc
                        },
                        onPlaySelection = { _, _ -> },
                        onScrubPreview = {}
                    )
                    VideoSplitterPanel(
                        durationMs = 20_000L,
                        currentPositionMs = 4250L,
                        trimStartMs = 0L,
                        trimEndMs = 20_000L,
                        splitPointsMs = splitPoints,
                        onUpdateSplitPoints = { splitPoints = it },
                        onPlayFrom = { previewSplitMs = it },
                        onScrubPreview = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Step Slider spans 1 s down to 1 ms: tap Finer (-) to reach 1 ms and verify +1 ms nudge
        composeRule.onNodeWithTag("slider_trimmer_step").performScrollTo().assertIsDisplayed()
        repeat(8) {
            composeRule.onNodeWithTag("btn_trimmer_step_decrease").performScrollTo().performClick()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("btn_trimmer_start_plus").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(1001L, trimStart)

        // Live playback marker updates Trim Finish to 4250ms
        composeRule.onNodeWithTag("btn_trimmer_move_finish_now").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(4250L, trimEnd)

        // Direct MM:SS:mmm edit button opens DirectTimeInputDialog and sets exact Start time 00:02:150
        composeRule.onNodeWithTag("readout_trimmer_start_time_edit").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dialog_direct_time_input").assertIsDisplayed()
        composeRule.onNodeWithTag("input_time_minutes").performTextReplacement("00")
        composeRule.onNodeWithTag("input_time_seconds").performTextReplacement("02")
        composeRule.onNodeWithTag("input_time_millis").performTextReplacement("150")
        composeRule.onNodeWithTag("btn_time_input_apply").performClick()
        composeRule.waitForIdle()
        assertEquals(2150L, trimStart)

        // Splitter Now Playing -> Add point
        composeRule.onNodeWithTag("btn_splitter_move_point_now").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("btn_splitter_play_from").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(4250L, previewSplitMs)
        composeRule.onNodeWithTag("btn_splitter_add_point").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(splitPoints.contains(4250L))
    }

    @Test
    fun audioNonTrimPrecisionTools_andOriginalAudioTrim_coexistCleanly() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val processor = WavAudioProcessor(context)
        val player = AudioPlayerManager(context)
        val recorder = AudioRecorderManager(context)
        val repo = MediaRepository(context)
        val sr = 44100
        val raw = ShortArray(sr * 10) { idx -> (sin(2.0 * PI * 300.0 * idx / sr) * 6000.0).toInt().toShort() }
        val session = AudioProjectSessionState(
            projectId = "audio_precision_test",
            title = "Audio Precision",
            baseFileName = "AudioPrecision",
            pcm = raw,
            sampleRate = sr,
            trimStartMs = 0L,
            trimEndMs = 10_000L
        )
        var currentTool by mutableStateOf(AudioFeatureTool.TRIM_CUT)

        try {
            composeRule.setContent {
                AccessibleStudioTheme {
                    AudioFeatureWorkspaceScreen(
                        tool = currentTool,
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

            // Original Audio Trim screen remains completely intact
            composeRule.onNodeWithTag("card_accessible_trim_section").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("btn_set_trim_start").performScrollTo().assertExists()

            // Switch to Audio Multi-Delete: 1 ms step + Now markers + direct time input
            currentTool = AudioFeatureTool.DELETE_PART_MULTI
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("card_workspace_delete_multi").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("btn_audio_del_multi_start_now").assertExists()
            composeRule.onNodeWithTag("btn_audio_del_multi_finish_now").assertExists()
            composeRule.onNodeWithTag("readout_audio_del_multi_start_edit").assertExists()

            // Switch to Audio Splitter & Auto Splitter
            currentTool = AudioFeatureTool.SPLITTER
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("card_workspace_splitter").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("btn_audio_splitter_point_now").assertExists()

            currentTool = AudioFeatureTool.AUTO_SPLITTER
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("card_workspace_auto_splitter").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("btn_audio_auto_splitter_start_now").assertExists()
            composeRule.onNodeWithTag("btn_audio_auto_splitter_finish_now").assertExists()
        } finally {
            player.release()
        }
    }
}
