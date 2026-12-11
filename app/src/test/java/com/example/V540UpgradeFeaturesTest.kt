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
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.audio.AudioEditSettings
import com.example.audio.AudioEffectsProEngine
import com.example.audio.AudioPlayerManager
import com.example.audio.AudioRecorderManager
import com.example.audio.EqPreset
import com.example.audio.StudioAudioProcessor
import com.example.audio.StudioFxSettings
import com.example.audio.WavAudioProcessor
import com.example.data.MediaRepository
import com.example.data.StudioPreferences
import com.example.data.StudioSettingsState
import com.example.ui.components.AccessibilitySettingsSheet
import com.example.ui.components.AccessibleTrimSection
import com.example.ui.components.AudioProjectTab
import com.example.ui.components.OpenProjectsTabBar
import com.example.ui.components.PRECISION_TIMELINE_STEPS_MS
import com.example.ui.components.StudioMixAudioDialog
import com.example.ui.components.VideoAutoSplitterPanel
import com.example.ui.components.formatTimelineStepShort
import com.example.ui.studio.AudioFeatureTool
import com.example.ui.studio.AudioFeatureWorkspaceScreen
import com.example.ui.studio.AudioProjectSessionState
import com.example.ui.studio.AudioWorkspaceEffectsSection
import com.example.ui.studio.AudioWorkspaceToolsSection
import com.example.ui.theme.AccessibleStudioTheme
import com.example.video.AutoSplitMode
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
class V540UpgradeFeaturesTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun versionMetadata_upgradedCleanlyTo540WithPreservedSigningIdentity() {
        assertTrue(BuildConfig.VERSION_NAME.startsWith("1.5.4."))
        assertTrue(BuildConfig.VERSION_CODE >= 55)
        assertEquals("com.aistudio.accessiblestudio.qmztxp", BuildConfig.APPLICATION_ID)
    }

    @Test
    fun settings_trimExtraControlsSwitch_persistsAndCompletelyHidesTrimExtraButtons() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        StudioPreferences.saveSettings(context, StudioSettingsState())
        assertTrue(StudioPreferences.loadSettings(context).showTrimExtraControls)

        var latestState = StudioSettingsState()
        composeRule.setContent {
            AccessibleStudioTheme(isHighContrast = false) {
                AccessibilitySettingsSheet(
                    isHighContrast = false,
                    isHapticsEnabled = true,
                    defaultExportFormat = "WAV",
                    currentSettings = latestState,
                    onImmediateSettingsUpdate = {
                        latestState = it
                        StudioPreferences.saveSettings(context, it)
                    },
                    onSaveSettings = { _, _, _ -> },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("switch_trim_extra_controls").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        assertFalse(latestState.showTrimExtraControls)
        assertFalse(StudioPreferences.loadSettings(context).showTrimExtraControls)
    }

    @Test
    fun workspaceAndTabBar_hideTrimExtraControlsWhenToggleOff_andShowWhenOn() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sr = 16000
        val raw = ShortArray(sr * 3) { i -> (sin(2.0 * PI * 220.0 * i / sr) * 9000.0).toInt().toShort() }
        val session = AudioProjectSessionState(
            projectId = "v540_trim_toggle",
            title = "Trim Toggle Track",
            baseFileName = "TrimToggle",
            pcm = raw,
            sampleRate = sr,
            trimStartMs = 0L,
            trimEndMs = 3000L
        )
        val processor = WavAudioProcessor(context)
        val player = AudioPlayerManager(context)
        val recorder = AudioRecorderManager(context)
        val repo = MediaRepository(context)
        var showExtra by mutableStateOf(false)

        composeRule.setContent {
            AccessibleStudioTheme(isHighContrast = false) {
                Column {
                    OpenProjectsTabBar(
                        projects = listOf(AudioProjectTab(id = "t1", title = "Track 1", pcm = raw, sampleRate = sr)),
                        activeIndex = 0,
                        onSelectProject = {},
                        onCloseProject = {},
                        onNewBlankProject = {},
                        onOpenMixDialog = {},
                        showNewBlankTab = showExtra
                    )
                    AudioFeatureWorkspaceScreen(
                        tool = AudioFeatureTool.TRIM_CUT,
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
                        showTrimExtraControls = showExtra
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // When OFF: omitted completely from Compose / TalkBack tree
        assertTrue(composeRule.onAllNodes(hasTestTag("btn_tab_new_blank")).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodes(hasTestTag("btn_toggle_visual_mode")).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodes(hasTestTag("btn_toggle_loop")).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodes(hasTestTag("btn_workspace_step_back")).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodes(hasTestTag("btn_workspace_step_forward")).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodes(hasTestTag("btn_workspace_jump_start")).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodes(hasTestTag("btn_workspace_play_selection")).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodes(hasTestTag("btn_workspace_loop_selection")).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodes(hasTestTag("btn_workspace_jump_end")).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodes(hasTestTag("btn_audio_trim_marker_step_decrease")).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodes(hasTestTag("btn_audio_trim_marker_step_increase")).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodes(hasTestTag("btn_workspace_pre_roll")).fetchSemanticsNodes().isEmpty())

        // Core controls remain visible
        composeRule.onNodeWithTag("btn_play_pause").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("btn_rewind_5s").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("btn_forward_5s").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("btn_workspace_preview").performScrollTo().assertIsDisplayed()

        // Turn ON and confirm all extra controls appear
        composeRule.runOnUiThread { showExtra = true }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("btn_tab_new_blank").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_toggle_visual_mode").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("btn_toggle_loop").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("btn_workspace_step_back").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("btn_workspace_step_forward").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("btn_workspace_jump_start").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("btn_workspace_play_selection").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("btn_workspace_loop_selection").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("btn_workspace_jump_end").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("btn_audio_trim_marker_step_decrease").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("btn_audio_trim_marker_step_increase").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("btn_workspace_pre_roll").performScrollTo().assertIsDisplayed()

        player.release()
    }

    @Test
    fun precisionTrim_supports0msTo60mSteps_andImmediateCommitPreview() {
        assertEquals(0L, PRECISION_TIMELINE_STEPS_MS.first())
        assertEquals(3_600_000L, PRECISION_TIMELINE_STEPS_MS.last())
        assertEquals("0ms", formatTimelineStepShort(0L))
        assertEquals("60m", formatTimelineStepShort(3_600_000L))

        var trimStart by mutableLongStateOf(200L)
        var trimEnd by mutableLongStateOf(5000L)
        var committedStepPreview: Triple<Long, Long, Long>? = null

        composeRule.setContent {
            AccessibleStudioTheme(isHighContrast = false) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    AccessibleTrimSection(
                        currentMs = 200L,
                        durationMs = 10_000L,
                        trimStartMs = trimStart,
                        trimEndMs = trimEnd,
                        stepMs = 1000L,
                        onSetTrimStart = { trimStart = it },
                        onSetTrimEnd = { trimEnd = it },
                        onFineTuneStart = { d -> trimStart = (trimStart + d).coerceIn(0L, trimEnd - 1L) },
                        onFineTuneEnd = { d -> trimEnd = (trimEnd + d).coerceIn(trimStart + 1L, 10_000L) },
                        onPreviewTrim = {},
                        onMarkerCommittedPreview = { s, e, _, step ->
                            committedStepPreview = Triple(s, e, step)
                        }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Default marker step starts at 1000ms (or user can dial 0ms..60m); click Start Later
        composeRule.onNodeWithTag("btn_start_plus_1s").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals(1200L, trimStart)
        assertNotNull(committedStepPreview)
        assertEquals(1200L, committedStepPreview?.first)
        assertEquals(1000L, committedStepPreview?.third)
    }

    @Test
    fun playerShortFadedPreviewAndLiveMixVolume_runSafelyAtLowVolumeAndMicroZoom() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val player = AudioPlayerManager(context)
        val sr = 16000
        val main = ShortArray(sr * 2) { i -> (sin(2.0 * PI * 440.0 * i / sr) * 14000.0).toInt().toShort() }
        val overlay = ShortArray(sr * 2) { i -> (sin(2.0 * PI * 660.0 * i / sr) * 12000.0).toInt().toShort() }

        // Zoomed 20ms short faded preview does not crash and keeps cursor position valid
        player.loadPcmData(main, sr)
        player.playShortFadedPreview(startMs = 500L, durationMs = 20L, returnCursorToMs = 500L)
        assertEquals(500L, player.currentPositionMs.value)

        // Live Mix Preview + live low-volume updates (10% main, 10% overlay) without crash or restart
        player.startLiveMixPreview(
            main = main,
            overlay = overlay,
            startMs = 0L,
            mainVolume = 1.0f,
            overlayVolume = 0.85f,
            applyPeakLimiter = true,
            sampleRate = sr
        )
        assertTrue(player.isMixPreviewActive())
        player.updateMixPreviewVolumes(mainVolume = 0.10f, overlayVolume = 0.10f, applyLimiter = true)
        assertTrue(player.isMixPreviewActive())

        // Bounds-safe processor mix at 10%
        val mixedLow = StudioAudioProcessor.mixAudioTracks(main, overlay, 0L, 0.10f, 0.10f, true, sr)
        assertEquals(main.size, mixedLow.size)
        val mixedEmpty = StudioAudioProcessor.mixAudioTracks(ShortArray(0), ShortArray(0), 0L, 0.10f, 0.10f, true, sr)
        assertEquals(0, mixedEmpty.size)

        // Fast Voiceover preview cached speech mask + streaming safety
        val cached1 = AudioEffectsProEngine.computeSpeechFramesForPreview(main, sr, 160)
        val cached2 = AudioEffectsProEngine.computeSpeechFramesForPreview(main, sr, 160)
        assertTrue(cached1.isNotEmpty())
        assertEquals(cached1.size, cached2.size)
        player.playVoiceoverDuckingPreview(main, overlay, duckLevel = 0.2f, sampleRate = sr)

        player.release()
    }

    @Test
    fun studioMixDialog_firesLiveVolumeCallbackImmediately() {
        var liveVolumes: Triple<Float, Float, Boolean>? = null
        val clip = ShortArray(4000) { 1000 }
        composeRule.setContent {
            AccessibleStudioTheme(isHighContrast = false) {
                StudioMixAudioDialog(
                    currentTrackTitle = "Main Track",
                    clipboardPcm = clip,
                    otherProjects = emptyList(),
                    pickedMixTitle = null,
                    pickedMixPcm = null,
                    sampleRate = 16000,
                    currentCursorMs = 0L,
                    isPreviewPlaying = false,
                    onPreviewMix = { _, _, _, _, _ -> },
                    onStopPreview = {},
                    onPickFileToMix = {},
                    onConfirmMix = { _, _, _, _, _, _ -> },
                    onDismiss = {},
                    onLiveVolumeChange = { m, o, l -> liveVolumes = Triple(m, o, l) }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("slider_mix_main_vol_decrease").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertNotNull(liveVolumes)
        assertTrue((liveVolumes?.first ?: 1.0f) < 1.0f)
    }

    @Test
    fun autoSplitter_audioAndVideo_computeLiveRangesAndPreviewPlayStopToggle() {
        val sr = 16000
        val pcm = ShortArray(sr * 12) { i -> (sin(2.0 * PI * 300.0 * i / sr) * 10000.0).toInt().toShort() }
        val countRanges = StudioAudioProcessor.computeAutoSplitRanges(
            samples = pcm,
            sampleRate = sr,
            mode = "COUNT",
            partCount = 4,
            rangeStartMs = 2000L,
            rangeEndMs = 10_000L
        )
        assertEquals(4, countRanges.size)
        assertEquals(2000L, countRanges.first().first)
        assertEquals(10_000L, countRanges.last().second)

        var seqPlayed: List<Pair<Long, Long>>? = null
        var stopClicks = 0
        var isPlaying by mutableStateOf(false)

        composeRule.setContent {
            AccessibleStudioTheme(isHighContrast = false) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    VideoAutoSplitterPanel(
                        durationMs = 30_000L,
                        currentPositionMs = 0L,
                        trimStartMs = 0L,
                        trimEndMs = 30_000L,
                        autoSplitMode = AutoSplitMode.BY_FILE_COUNT,
                        autoSplitIntervalMs = 10_000L,
                        autoSplitFileCount = 3,
                        autoSplitTargetSizeMb = 10f,
                        estimatedTotalBytes = 30L * 1024L * 1024L,
                        onUpdateBounds = { _, _ -> },
                        onUpdateAutoSplitConfig = { _, _, _, _ -> },
                        onPlaySelection = { _, _ -> },
                        isPlayingPreview = isPlaying,
                        onStopPreview = { stopClicks++ },
                        onPlayRangeSequence = { seqPlayed = it }
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("txt_auto_splitter_summary").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("btn_auto_splitter_play").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(3, seqPlayed?.size)

        composeRule.runOnUiThread { isPlaying = true }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("btn_auto_splitter_play").performClick()
        assertEquals(1, stopClicks)
    }

    @Test
    fun audioAutoSplitter_displaysRangeSummaryAndPlayPreviewButton() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sr = 16000
        val pcm = ShortArray(sr * 10) { i -> (sin(2.0 * PI * 350.0 * i / sr) * 9000.0).toInt().toShort() }
        val processor = WavAudioProcessor(context)
        val player = AudioPlayerManager(context)
        val recorder = AudioRecorderManager(context)
        val repo = MediaRepository(context)

        composeRule.setContent {
            AccessibleStudioTheme(isHighContrast = false) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    AudioWorkspaceToolsSection(
                        tool = AudioFeatureTool.AUTO_SPLITTER,
                        sessionTitle = "Split Test",
                        pcm = pcm,
                        sampleRate = sr,
                        currentPosMs = 0L,
                        durationMs = 10_000L,
                        trimStartMs = 0L,
                        trimEndMs = 10_000L,
                        clipboardPcm = null,
                        cuePoints = emptyList(),
                        audioProcessor = processor,
                        playerManager = player,
                        recorderManager = recorder,
                        mediaRepository = repo,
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
        composeRule.onNodeWithTag("txt_audio_auto_splitter_range_summary").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("btn_audio_auto_splitter_play").performScrollTo().assertIsDisplayed().performClick()
        player.release()
    }

    @Test
    fun repairCategory_exposesDedicatedDcOffsetAndPopClickButtons_withoutOpenWord() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sr = 16000
        val pcm = ShortArray(sr) { i -> (sin(2.0 * PI * 400.0 * i / sr) * 9000.0).toInt().toShort() }
        val processor = WavAudioProcessor(context)

        composeRule.setContent {
            AccessibleStudioTheme(isHighContrast = false) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    AudioWorkspaceEffectsSection(
                        pcm = pcm,
                        sampleRate = sr,
                        currentPosMs = 0L,
                        durationMs = 1000L,
                        trimStartMs = 0L,
                        trimEndMs = 1000L,
                        editSettings = AudioEditSettings(),
                        fxSettings = StudioFxSettings(),
                        selectedEq = EqPreset.VOCAL_CLARITY,
                        audioProcessor = processor,
                        onUpdateEditSettings = {},
                        onUpdateFxSettings = {},
                        onSelectEq = {},
                        onSetTrimRange = { _, _ -> },
                        onApplyPcmTransform = { _, _ -> },
                        onApplyFullTrackTransform = { _, _ -> },
                        onAuditionTransform = { _, _ -> },
                        onAuditionPreviewBuffer = { _, _ -> }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val dcNode = composeRule.onNodeWithTag("btn_fx_tab_dc_offset").performScrollTo().assertIsDisplayed()
        val dcDesc = dcNode.fetchSemanticsNode().config.getOrElse(SemanticsProperties.ContentDescription) { emptyList() }
            .joinToString(" ").lowercase()
        assertTrue(dcDesc.contains("dc offset"))
        assertFalse(dcDesc.contains("open"))

        val popNode = composeRule.onNodeWithTag("btn_fx_tab_de_click").performScrollTo().assertIsDisplayed()
        val popDesc = popNode.fetchSemanticsNode().config.getOrElse(SemanticsProperties.ContentDescription) { emptyList() }
            .joinToString(" ").lowercase()
        assertTrue(popDesc.contains("pop/click"))
        assertFalse(popDesc.contains("open"))

        // Clicking Pop/Click opens dedicated isolated Pop/Click Repair panel with Preview button
        popNode.performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("card_single_fx_de_click").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("btn_fx_preview_de_click").performScrollTo().assertIsDisplayed()
    }
}
