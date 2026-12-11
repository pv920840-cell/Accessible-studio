package com.example

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.audio.AudioPlayerManager
import com.example.audio.AudioRecorderManager
import com.example.audio.StudioAudioProcessor
import com.example.audio.WavAudioProcessor
import com.example.data.MediaRepository
import com.example.ui.components.VideoAutoSplitterPanel
import com.example.ui.studio.AudioFeatureTool
import com.example.ui.studio.AudioFeatureWorkspaceScreen
import com.example.ui.studio.AudioProjectSessionState
import com.example.ui.studio.resolveTrimDeleteRangeMs
import com.example.ui.theme.AccessibleStudioTheme
import com.example.video.AutoSplitMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
class V51402TrimFeaturesTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun collectInteractiveNodes(node: SemanticsNode, out: MutableList<SemanticsNode>) {
        val role = node.config.getOrNull(SemanticsProperties.Role)
        val hasClick = node.config.contains(SemanticsActions.OnClick)
        if (role == Role.Button || hasClick) {
            out.add(node)
        }
        node.children.forEach { child -> collectInteractiveNodes(child, out) }
    }

    private fun nodeAccessibleLabel(node: SemanticsNode): String {
        val desc = node.config.getOrNull(SemanticsProperties.ContentDescription)
            ?.joinToString(" ")?.trim().orEmpty()
        if (desc.isNotEmpty()) return desc
        val txt = node.config.getOrNull(SemanticsProperties.Text)
            ?.joinToString(" ") { it.text }?.trim().orEmpty()
        return txt
    }

    @Test
    fun versionMetadata_matchesBuild51402() {
        assertTrue(BuildConfig.VERSION_NAME.startsWith("1.5.4."))
        assertTrue(BuildConfig.VERSION_CODE >= 55)
        assertEquals("com.aistudio.accessiblestudio.qmztxp", BuildConfig.APPLICATION_ID)
    }

    @Test
    fun trimScreen_hasZeroUnlabelledButtonsOrStrayItems_acrossExtraControlsStates() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sr = 16000
        val raw = ShortArray(sr * 5) { i -> (sin(2.0 * PI * 330.0 * i / sr) * 9000.0).toInt().toShort() }
        val session = AudioProjectSessionState(
            projectId = "trim_labels_51402",
            title = "Label Check Track",
            baseFileName = "LabelCheck",
            pcm = raw,
            sampleRate = sr,
            trimStartMs = 0L,
            trimEndMs = 5000L
        )
        val processor = WavAudioProcessor(context)
        val player = AudioPlayerManager(context)
        val recorder = AudioRecorderManager(context)
        val repo = MediaRepository(context)
        var showExtra by mutableStateOf(true)

        composeRule.setContent {
            AccessibleStudioTheme(isHighContrast = false) {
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
        composeRule.waitForIdle()

        fun assertAllButtonsLabelled(stateLabel: String) {
            val root = composeRule.onAllNodes(isRoot(), useUnmergedTree = false).fetchSemanticsNodes().first()
            val interactive = mutableListOf<SemanticsNode>()
            collectInteractiveNodes(root, interactive)
            assertTrue("Expected interactive controls in $stateLabel", interactive.isNotEmpty())
            val unlabelled = interactive.filter { nodeAccessibleLabel(it).isBlank() }
            assertTrue(
                "Found unlabelled buttons in $stateLabel: ${unlabelled.map { it.config }}",
                unlabelled.isEmpty()
            )
            val tags = interactive.mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag) }
            val loopIdx = tags.indexOf("btn_workspace_loop_selection")
            if (loopIdx >= 0) {
                assertEquals("btn_workspace_jump_end", tags.getOrNull(loopIdx + 1))
                assertEquals("btn_set_trim_start", tags.getOrNull(loopIdx + 2))
            }
        }

        assertAllButtonsLabelled("ExtraControls=ON")

        composeRule.runOnUiThread { showExtra = false }
        composeRule.waitForIdle()
        assertAllButtonsLabelled("ExtraControls=OFF")

        player.release()
    }

    @Test
    fun extraControlsOff_hidesAll7ControlsOnSplitterAndVideoPanels_andShowsWhenOn() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sr = 16000
        val raw = ShortArray(sr * 6) { i -> (sin(2.0 * PI * 260.0 * i / sr) * 8000.0).toInt().toShort() }
        val session = AudioProjectSessionState(
            projectId = "split_extra_51402",
            title = "Split Extra Check",
            baseFileName = "SplitExtra",
            pcm = raw,
            sampleRate = sr,
            trimStartMs = 0L,
            trimEndMs = 6000L
        )
        val processor = WavAudioProcessor(context)
        val player = AudioPlayerManager(context)
        val recorder = AudioRecorderManager(context)
        val repo = MediaRepository(context)
        var showExtra by mutableStateOf(false)

        composeRule.setContent {
            AccessibleStudioTheme(isHighContrast = false) {
                Column {
                    AudioFeatureWorkspaceScreen(
                        tool = AudioFeatureTool.AUTO_SPLITTER,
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
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        VideoAutoSplitterPanel(
                            durationMs = 20_000L,
                            currentPositionMs = 0L,
                            trimStartMs = 0L,
                            trimEndMs = 20_000L,
                            autoSplitMode = AutoSplitMode.BY_FILE_COUNT,
                            autoSplitIntervalMs = 5_000L,
                            autoSplitFileCount = 2,
                            autoSplitTargetSizeMb = 5f,
                            estimatedTotalBytes = 10_000_000L,
                            onUpdateBounds = { _, _ -> },
                            onUpdateAutoSplitConfig = { _, _, _, _ -> },
                            onPlaySelection = { _, _ -> },
                            showTrimExtraControls = showExtra
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        val extraTags = listOf(
            "btn_toggle_visual_mode",
            "btn_workspace_jump_start",
            "btn_workspace_play_selection",
            "btn_workspace_loop_selection",
            "btn_audio_auto_splitter_step_decrease",
            "btn_audio_auto_splitter_step_increase",
            "btn_auto_splitter_step_decrease",
            "btn_auto_splitter_step_increase"
        )
        extraTags.forEach { tag ->
            assertTrue("Expected $tag hidden when Extra Controls is OFF", composeRule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isEmpty())
        }

        composeRule.runOnUiThread { showExtra = true }
        composeRule.waitForIdle()

        extraTags.forEach { tag ->
            assertTrue("Expected $tag visible when Extra Controls is ON", composeRule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty())
        }

        player.release()
    }

    @Test
    fun movingStartMarkerForwardAndBackward_startsPlaybackFromUpdatedStartMarker() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sr = 16000
        val raw = ShortArray(sr * 6) { i -> (sin(2.0 * PI * 440.0 * i / sr) * 9000.0).toInt().toShort() }
        val session = AudioProjectSessionState(
            projectId = "play_start_marker_51402",
            title = "Start Marker Play Test",
            baseFileName = "StartPlay",
            pcm = raw,
            sampleRate = sr,
            trimStartMs = 0L,
            trimEndMs = 6000L
        )
        val processor = WavAudioProcessor(context)
        val player = AudioPlayerManager(context)
        val recorder = AudioRecorderManager(context)
        val repo = MediaRepository(context)

        composeRule.setContent {
            AccessibleStudioTheme(isHighContrast = false) {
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
                    onCancelBack = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Move Start Marker forward twice (0 -> 2000ms)
        composeRule.onNodeWithTag("btn_start_plus_1s").performScrollTo().performClick()
        composeRule.onNodeWithTag("btn_start_plus_1s").performClick()
        composeRule.waitForIdle()
        assertEquals(2000L, player.currentPositionMs.value)

        // Move Start Marker backward once (2000 -> 1000ms)
        composeRule.onNodeWithTag("btn_start_minus_1s").performClick()
        composeRule.waitForIdle()
        assertEquals(1000L, player.currentPositionMs.value)

        // Press Play: playback must begin from updated Start Marker position (1000ms)
        composeRule.onNodeWithTag("btn_play_pause").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(player.isPlaying.value)
        assertTrue("Expected playback position >= 1000ms, got ${player.currentPositionMs.value}", player.currentPositionMs.value >= 1000L)

        // Stop, move Start Marker forward to 2000ms, press Play -> starts from 2000ms
        composeRule.onNodeWithTag("btn_stop_playback").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(0L, player.currentPositionMs.value)

        composeRule.onNodeWithTag("btn_start_plus_1s").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(2000L, player.currentPositionMs.value)

        composeRule.onNodeWithTag("btn_play_pause").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(player.isPlaying.value)
        assertTrue("Expected playback position >= 2000ms, got ${player.currentPositionMs.value}", player.currentPositionMs.value >= 2000L)

        player.release()
    }

    @Test
    fun resolveTrimDeleteRangeMs_handlesStartMarkerGapAndExplicitEndMarkerCleanly() {
        assertNull(resolveTrimDeleteRangeMs(0L, 6000L, 6000L, 0L, hasExplicitEndMarker = false, gapInitialMarkMs = null))
        assertNull(resolveTrimDeleteRangeMs(2000L, 6000L, 6000L, 2000L, hasExplicitEndMarker = false, gapInitialMarkMs = 2000L))

        // Playing across unwanted section from Start Marker (1500ms) up to playhead (4200ms) with no End Marker
        assertEquals(
            1500L to 4200L,
            resolveTrimDeleteRangeMs(1500L, 6000L, 6000L, 4200L, hasExplicitEndMarker = false, gapInitialMarkMs = 1500L)
        )

        // Marked initial point (1500ms), moved Start Marker across gap to 3100ms, playhead at 3600ms
        assertEquals(
            1500L to 3600L,
            resolveTrimDeleteRangeMs(3100L, 6000L, 6000L, 3600L, hasExplicitEndMarker = false, gapInitialMarkMs = 1500L)
        )

        // Marked initial point (1500ms), moved Start Marker forward to 3500ms even if playhead lagged at 2900ms
        assertEquals(
            1500L to 3500L,
            resolveTrimDeleteRangeMs(3500L, 6000L, 6000L, 2900L, hasExplicitEndMarker = false, gapInitialMarkMs = 1500L)
        )

        // Explicit End Marker takes precedence cleanly
        assertEquals(
            1000L to 4000L,
            resolveTrimDeleteRangeMs(1000L, 4000L, 6000L, 2500L, hasExplicitEndMarker = true, gapInitialMarkMs = 1000L)
        )
    }

    @Test
    fun trimWorkflow_markStartWhilePlayingAcrossGap_deleteWithoutEndMarker_ripplesAudioCleanly() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sr = 16000
        // 6s track: 0..1.5s loud (9000), 1.5..3.5s unwanted quiet/hum (200), 3.5..6s loud (9000)
        val raw = ShortArray(sr * 6) { i ->
            val amp = if (i in (sr * 3 / 2) until (sr * 7 / 2)) 200.0 else 9000.0
            (sin(2.0 * PI * 440.0 * i / sr) * amp).toInt().toShort()
        }
        val session = AudioProjectSessionState(
            projectId = "gap_delete_51402",
            title = "Gap Ripple Delete",
            baseFileName = "GapDelete",
            pcm = raw,
            sampleRate = sr,
            trimStartMs = 0L,
            trimEndMs = 6000L
        )
        val processor = WavAudioProcessor(context)
        val player = AudioPlayerManager(context)
        val recorder = AudioRecorderManager(context)
        val repo = MediaRepository(context)
        var savedSession: AudioProjectSessionState? = null

        composeRule.setContent {
            AccessibleStudioTheme(isHighContrast = false) {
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
                    onSaveAndReturn = { savedSession = it },
                    onCancelBack = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Start playback, reach 1500ms and mark Start Here without setting any End Marker
        composeRule.onNodeWithTag("btn_play_pause").performScrollTo().performClick()
        composeRule.waitForIdle()
        player.seekTo(1500L)
        composeRule.onNodeWithTag("btn_set_trim_start").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue("Continuous playback must keep running when marking Start", player.isPlaying.value)

        // Advance playback across the unwanted 1.5s..3.5s gap up to 3500ms, then press Delete
        player.seekTo(3500L)
        composeRule.onNodeWithTag("btn_workspace_delete").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 3_000L) {
            composeRule.onAllNodes(hasTestTag("btn_workspace_undo")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("btn_workspace_save").performClick()
        composeRule.waitForIdle()

        val saved = savedSession!!
        // Unwanted 1.5s..~3.5s gap removed with ripple adjustment (around 4s remaining, well below original 6s)
        assertTrue("Expected ripple-deleted length ~4s, got ${saved.pcm.size}", saved.pcm.size in (sr * 3)..(sr * 9 / 2))
        // Region right after the splice (around 2.2s in updated track) should contain post-gap loud audio, zero gap
        val samplePeakAfterSplice = (0 until 400).maxOf { kotlin.math.abs(saved.pcm[(2.2 * sr).toInt() + it].toInt()) }
        assertTrue("Expected ripple-spliced loud audio at 2.2s, got peak $samplePeakAfterSplice", samplePeakAfterSplice > 4000)

        player.release()
    }

    @Test
    fun trimWorkflow_explicitStartAndEndMarkers_deletePreservesExistingBehavior() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sr = 16000
        val raw = ShortArray(sr * 6) { i -> (sin(2.0 * PI * 440.0 * i / sr) * 9000.0).toInt().toShort() }
        val session = AudioProjectSessionState(
            projectId = "explicit_delete_51402",
            title = "Explicit Start End Delete",
            baseFileName = "ExplicitDelete",
            pcm = raw,
            sampleRate = sr,
            trimStartMs = 0L,
            trimEndMs = 6000L
        )
        val processor = WavAudioProcessor(context)
        val player = AudioPlayerManager(context)
        val recorder = AudioRecorderManager(context)
        val repo = MediaRepository(context)
        var savedSession: AudioProjectSessionState? = null

        composeRule.setContent {
            AccessibleStudioTheme(isHighContrast = false) {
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
                    onSaveAndReturn = { savedSession = it },
                    onCancelBack = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("btn_start_plus_1s").performScrollTo().performClick() // Start = 1s
        composeRule.onNodeWithTag("btn_end_minus_1s").performScrollTo().performClick() // End = 5s
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("btn_workspace_delete").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 3_000L) {
            composeRule.onAllNodes(hasTestTag("btn_workspace_undo")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("btn_workspace_save").performClick()
        composeRule.waitForIdle()

        assertEquals(2 * sr, savedSession!!.pcm.size)
        player.release()
    }
}
