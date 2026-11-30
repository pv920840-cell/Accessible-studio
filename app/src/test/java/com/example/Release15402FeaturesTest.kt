package com.example

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.accessibility.AccessibilityHelper
import com.example.audio.AudioPlayerManager
import com.example.audio.AudioRecorderManager
import com.example.audio.StudioAudioProcessor
import com.example.audio.WavAudioProcessor
import com.example.data.MediaRepository
import com.example.ui.studio.AudioFeatureTool
import com.example.ui.studio.AudioFeatureWorkspaceScreen
import com.example.ui.studio.AudioProjectSessionState
import com.example.ui.studio.StudioRootCoordinator
import android.content.Intent
import com.example.ui.components.AccessibilitySettingsSheet
import com.example.ui.components.WHATSAPP_GROUP_INVITE_URL
import com.example.ui.components.createWhatsAppGroupInviteIntent
import com.example.ui.theme.AccessibleStudioTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Release15402FeaturesTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun audioProcessor_multiTrimDeleteSplitAutoSplitAndJoinWorkAccurately() {
        val sr = 44100
        // 4 seconds test signal
        val pcm = ShortArray(sr * 4) { idx -> if ((idx / sr) % 2 == 0) 5000 else 15000 }

        val multiTrimmed = StudioAudioProcessor.multiTrimKeepRanges(
            samples = pcm,
            rangesMs = listOf(0L to 1000L, 2000L to 3000L),
            sampleRate = sr
        )
        assertTrue(multiTrimmed.size in (sr * 18 / 10)..(sr * 21 / 10))

        val deletedMulti = StudioAudioProcessor.deleteMultipleRanges(
            samples = pcm,
            deleteRangesMs = listOf(1000L to 2000L, 3000L to 4000L),
            sampleRate = sr
        )
        assertTrue(deletedMulti.size in (sr * 18 / 10)..(sr * 21 / 10))

        val splitParts = StudioAudioProcessor.splitAtPoints(pcm, listOf(1000L, 2500L), sr)
        assertEquals(3, splitParts.size)
        assertEquals(0L, splitParts[0].first)
        assertEquals(1000L, splitParts[0].second)
        assertEquals(2500L, splitParts[2].first)

        val autoEqual = StudioAudioProcessor.autoSplitByIntervalOrCount(pcm, sr, partCount = 4)
        assertEquals(4, autoEqual.size)

        // Build signal with middle 700ms silence for autoSplitBySilence
        val silenceTest = ShortArray(sr * 3) { idx ->
            if (idx in (sr * 11 / 10)..(sr * 19 / 10)) 0 else 8000
        }
        val autoSilenceParts = StudioAudioProcessor.autoSplitBySilence(silenceTest, thresholdDb = -35f, minSilenceMs = 450L, sampleRate = sr)
        assertEquals(2, autoSilenceParts.size)

        val joined = StudioAudioProcessor.joinAudioTracks(
            tracks = listOf(ShortArray(sr) { 1000 }, ShortArray(sr) { 2000 }),
            crossfadeMs = 20L,
            sampleRate = sr
        )
        assertTrue(joined.size in (sr * 19 / 10)..(sr * 2))
    }

    @Test
    fun voiceRecorder_opensDirectlyNeverShowingFilePicker() {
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

        composeRule.onNodeWithTag("btn_home_audio_editor").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("audio_editor_tools_list").performScrollToNode(hasTestTag("btn_audio_editor_record"))
        composeRule.onNodeWithTag("btn_audio_editor_record").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("dialog_audio_source_prompt").assertDoesNotExist()
        composeRule.onNodeWithTag("card_workspace_load_audio_inline").assertDoesNotExist()
        listOf(
            "row_workspace_transport_controls",
            "btn_workspace_rewind_scrub",
            "btn_workspace_play_pause",
            "btn_workspace_forward_scrub",
            "btn_workspace_stop",
            "slider_audio_workspace_preview",
            "btn_workspace_play_selection",
            "btn_workspace_loop_selection",
            "btn_workspace_jump_start",
            "btn_workspace_jump_end",
            "btn_workspace_toggle_speed_deck",
            "card_workspace_scrub_controls"
        ).forEach { removedTag ->
            composeRule.onNodeWithTag(removedTag).assertDoesNotExist()
        }
        composeRule.onNodeWithTag("btn_workspace_start_record").assertExists()
        composeRule.onNodeWithTag("btn_workspace_stop_record").assertExists()
        composeRule.onNodeWithTag("btn_workspace_save_recording").assertExists()
    }

    @Test
    fun newNonEffectToolsAndEffectPresetDropdowns_renderOutsideTrim() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = MediaRepository(context)
        val player = AudioPlayerManager(context)
        val recorder = AudioRecorderManager(context)
        val processor = WavAudioProcessor(context)
        val activeTool = mutableStateOf(AudioFeatureTool.TRIM_CUT)
        val session = AudioProjectSessionState(
            projectId = "release_15402_tools",
            title = "Studio Sample",
            baseFileName = "StudioSample",
            pcm = ShortArray(44100 * 2) { 4000 },
            sampleRate = 44100,
            trimStartMs = 0L,
            trimEndMs = 2000L
        )

        try {
            composeRule.setContent {
                AccessibleStudioTheme(isHighContrast = false) {
                    AudioFeatureWorkspaceScreen(
                        tool = activeTool.value,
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
                        onCancelBack = {}
                    )
                }
            }
            composeRule.waitForIdle()

            // Verify non-effect tools are NOT inside TRIM_CUT
            composeRule.onNodeWithTag("card_workspace_multi_trim").assertDoesNotExist()
            composeRule.onNodeWithTag("card_workspace_delete_part_multi").assertDoesNotExist()
            composeRule.onNodeWithTag("card_workspace_splitter").assertDoesNotExist()
            composeRule.onNodeWithTag("card_workspace_auto_splitter").assertDoesNotExist()
            composeRule.onNodeWithTag("card_workspace_join_merge").assertDoesNotExist()
            composeRule.onNodeWithTag("card_workspace_silence_trimmer").assertDoesNotExist()
            composeRule.onNodeWithTag("card_workspace_format_converter").assertDoesNotExist()

            // Verify Effects has Presets dropdown on Quick Effects, Adaptive De-Noise, and EQ Presets
            composeRule.runOnUiThread { activeTool.value = AudioFeatureTool.EFFECTS_CLEANING }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("dropdown_preset_quick_fx").performScrollTo().assertExists()
            composeRule.onNodeWithTag("dropdown_preset_adaptive_denoise").performScrollTo().assertExists()
            composeRule.onNodeWithTag("dropdown_preset_eq_presets").performScrollTo().assertExists()

            // Verify all 7 dedicated tools render with their controls and Feature Guides
            val checks = listOf(
                AudioFeatureTool.MULTI_TRIM to "card_workspace_multi_trim",
                AudioFeatureTool.DELETE_PART_MULTI to "card_workspace_delete_part_multi",
                AudioFeatureTool.SPLITTER to "card_workspace_splitter",
                AudioFeatureTool.AUTO_SPLITTER to "card_workspace_auto_splitter",
                AudioFeatureTool.JOIN_MERGE_AUDIO to "card_workspace_join_merge",
                AudioFeatureTool.SILENCE_TRIMMER to "card_workspace_silence_trimmer",
                AudioFeatureTool.FORMAT_CONVERTER to "card_workspace_format_converter"
            )
            checks.forEach { (tool, cardTag) ->
                composeRule.runOnUiThread { activeTool.value = tool }
                composeRule.waitForIdle()
                composeRule.onNodeWithTag(cardTag).assertExists()
                composeRule.onNodeWithTag("btn_workspace_apply").assertExists()
            }
        } finally {
            player.release()
        }
    }

    @Test
    fun singleFeatureApply_andMultiStepQueueApplyAllEdits_workThroughCoordinator() {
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

        // Direct open Silence Trimmer -> load blank 5s canvas -> Queue Edit -> returns to Hub
        composeRule.onNodeWithTag("btn_home_audio_editor").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("audio_editor_tools_list").performScrollToNode(hasTestTag("btn_audio_editor_silence_trimmer"))
        composeRule.onNodeWithTag("btn_audio_editor_silence_trimmer").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("btn_workspace_inline_blank_audio").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("btn_workspace_queue_edit").performClick()
        composeRule.waitForIdle()

        // Hub displays queued edits badge and Apply to All Edits button
        composeRule.onNodeWithTag("card_hub_queued_edits").assertExists()
        composeRule.onNodeWithTag("btn_hub_apply_all_edits").performClick()
        composeRule.waitUntil(timeoutMillis = 5000) {
            composeRule.onAllNodes(androidx.compose.ui.test.hasTestTag("card_hub_queued_edits")).fetchSemanticsNodes().isEmpty()
        }

        composeRule.onNodeWithTag("card_hub_queued_edits").assertDoesNotExist()
        composeRule.onNodeWithTag("btn_hub_export").assertExists()
        composeRule.onNodeWithTag("btn_hub_save").assertExists()

        // Also test single-feature Apply automatically returning from Tone Generator
        composeRule.onNodeWithTag("hub_features_grid").performScrollToNode(hasTestTag("hub_feature_audio_tone_generator"))
        composeRule.onNodeWithTag("hub_feature_audio_tone_generator").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("btn_workspace_apply").performClick()
        composeRule.waitUntil(timeoutMillis = 5000) {
            composeRule.onAllNodes(androidx.compose.ui.test.hasTestTag("btn_hub_export")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("btn_hub_export").assertExists()
    }

    @Test
    fun accessibilityHelper_zoomAnnouncementsRunCleanly() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        AccessibilityHelper.announceZoomIn(context, "Waveform zoomed in 2x")
        AccessibilityHelper.announceZoomOut(context, "Waveform zoomed out 2x")
        assertTrue(BuildConfig.VERSION_NAME == "1.5.4.03")
    }

    @Test
    fun settingsAbout_showsJoinWhatsAppGroupButtonWithExactInviteUrl() {
        assertEquals(
            "https://chat.whatsapp.com/LfeFkHZxHY42oliUY2NRBe?s=cl&p=a&iam=2",
            WHATSAPP_GROUP_INVITE_URL
        )
        val inviteIntent = createWhatsAppGroupInviteIntent()
        assertEquals(Intent.ACTION_VIEW, inviteIntent.action)
        assertEquals(
            "https://chat.whatsapp.com/LfeFkHZxHY42oliUY2NRBe?s=cl&p=a&iam=2",
            inviteIntent.dataString
        )

        composeRule.setContent {
            AccessibleStudioTheme(isHighContrast = false) {
                AccessibilitySettingsSheet(
                    isHighContrast = false,
                    isHapticsEnabled = false,
                    defaultExportFormat = "WAV",
                    onSaveSettings = { _, _, _ -> },
                    onOpenUserGuide = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("card_about_whatsapp_feedback").performScrollTo().assertExists()
        composeRule.onNodeWithTag("btn_about_join_whatsapp_group").performScrollTo().assertExists()
        composeRule.onNodeWithText("Join Our WhatsApp Group").assertExists()
    }
}
