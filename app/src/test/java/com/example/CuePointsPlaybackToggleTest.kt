package com.example

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.audio.AudioPlayerManager
import com.example.audio.AudioRecorderManager
import com.example.audio.CuePoint
import com.example.audio.WavAudioProcessor
import com.example.data.MediaRepository
import com.example.ui.components.StudioCuePointsSection
import com.example.ui.components.VideoBookmarksChaptersPanel
import com.example.ui.studio.AudioFeatureTool
import com.example.ui.studio.AudioWorkspaceToolsSection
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
class CuePointsPlaybackToggleTest {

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
    fun workspaceCuePointsTool_singlePlayPauseButton_togglesPlayAndPauseAndDropsCues() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audioProcessor = WavAudioProcessor(context)
        val playerManager = AudioPlayerManager(context)
        val recorderManager = AudioRecorderManager(context)
        val mediaRepository = MediaRepository(context)
        val samplePcm = ShortArray(44100) { idx -> (idx % 200).toShort() }
        var toggleCalls = 0
        var playingState by mutableStateOf(false)
        var cueList by mutableStateOf<List<CuePoint>>(emptyList())

        composeRule.setContent {
            AccessibleStudioTheme {
                AudioWorkspaceToolsSection(
                    tool = AudioFeatureTool.CUE_POINTS,
                    sessionTitle = "Voice Note",
                    pcm = samplePcm,
                    sampleRate = 44100,
                    currentPosMs = 1500L,
                    durationMs = 5000L,
                    trimStartMs = 0L,
                    trimEndMs = 5000L,
                    clipboardPcm = null,
                    cuePoints = cueList,
                    audioProcessor = audioProcessor,
                    playerManager = playerManager,
                    recorderManager = recorderManager,
                    mediaRepository = mediaRepository,
                    defaultExportFormat = "WAV",
                    onUpdateCuePoints = { cueList = it },
                    onApplyPcmTransform = { _, _ -> },
                    onAuditionPreviewBuffer = { _, _ -> },
                    onSeekTo = {},
                    onOpenRecordPermissionRequest = {},
                    isCuePlayingOverride = playingState,
                    onToggleCuePlayPause = {
                        toggleCalls++
                        playingState = !playingState
                    }
                )
            }
        }

        composeRule.onNodeWithTag("card_workspace_cue_points").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_cue_play_pause")
            .assertIsDisplayed()
            .assertTextContains("Play")
            .assert(hasStateDescription("Paused"))
            .performClick()

        composeRule.waitForIdle()
        assertEquals(1, toggleCalls)
        assertTrue(playingState)
        composeRule.onNodeWithTag("btn_cue_play_pause")
            .assertTextContains("Pause")
            .assert(hasStateDescription("Playing"))
            .performClick()

        composeRule.waitForIdle()
        assertEquals(2, toggleCalls)
        assertTrue(!playingState)
        composeRule.onNodeWithTag("btn_cue_play_pause")
            .assertTextContains("Play")
            .assert(hasStateDescription("Paused"))

        composeRule.onNodeWithTag("btn_cue_add").performClick()
        composeRule.waitForIdle()
        assertEquals(1, cueList.size)
        assertEquals(1500L, cueList.first().positionMs)

        val interactive = mutableListOf<SemanticsNode>()
        collectInteractiveNodes(composeRule.onRoot().fetchSemanticsNode(), interactive)
        assertTrue("Expected interactive controls", interactive.isNotEmpty())
        interactive.forEach { node ->
            assertTrue(
                "Interactive control must have non-empty accessible label",
                accessibleLabel(node).isNotBlank()
            )
        }
        playerManager.release()
    }

    @Test
    fun studioCuePointsSection_singlePlayPauseButton_togglesAndAllNodesLabelled() {
        var playing by mutableStateOf(false)
        var dropped = 0
        var jumpedPrev = 0
        var jumpedNext = 0

        composeRule.setContent {
            AccessibleStudioTheme {
                var cues by remember { mutableStateOf(listOf(CuePoint(positionMs = 2000L, name = "Cue 1"))) }
                var cursor by remember { mutableLongStateOf(4000L) }
                StudioCuePointsSection(
                    cuePoints = cues,
                    currentMs = cursor,
                    isPlaying = playing,
                    onTogglePlayPause = { playing = !playing },
                    onDropCue = {
                        dropped++
                        cues = cues + CuePoint(positionMs = cursor, name = "Cue ${cues.size + 1}")
                    },
                    onJumpPrevCue = {
                        jumpedPrev++
                        cursor = 2000L
                    },
                    onJumpNextCue = { jumpedNext++ },
                    onSeekToCue = { cursor = it.positionMs },
                    onDeleteCue = { target -> cues = cues.filterNot { it.id == target.id } }
                )
            }
        }

        composeRule.onNodeWithTag("btn_studio_cue_play_pause")
            .assertIsDisplayed()
            .assertTextContains("Play")
            .assert(hasStateDescription("Paused"))
            .performClick()

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("btn_studio_cue_play_pause")
            .assertTextContains("Pause")
            .assert(hasStateDescription("Playing"))
            .performClick()

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("btn_studio_cue_play_pause")
            .assertTextContains("Play")
            .assert(hasStateDescription("Paused"))

        composeRule.onNodeWithTag("btn_studio_drop_cue").performClick()
        composeRule.onNodeWithTag("btn_jump_prev_cue").performClick()
        assertEquals(1, dropped)
        assertEquals(1, jumpedPrev)

        val interactive = mutableListOf<SemanticsNode>()
        collectInteractiveNodes(composeRule.onRoot().fetchSemanticsNode(), interactive)
        interactive.forEach { node ->
            assertTrue(
                "StudioCuePointsSection control must have accessible label",
                accessibleLabel(node).isNotBlank()
            )
        }
    }

    @Test
    fun videoBookmarksChaptersPanel_singlePlayPauseButton_togglesCleanly() {
        var playing by mutableStateOf(false)

        composeRule.setContent {
            AccessibleStudioTheme {
                VideoBookmarksChaptersPanel(
                    currentPositionMs = 2500L,
                    durationMs = 10000L,
                    bookmarks = emptyList(),
                    chapterMarkers = emptyList(),
                    onUpdateBookmarks = {},
                    onUpdateChapters = {},
                    onSeekTo = {},
                    isPlaying = playing,
                    onTogglePlayPause = { playing = !playing }
                )
            }
        }

        composeRule.onNodeWithTag("btn_video_bookmarks_play_pause")
            .assertIsDisplayed()
            .assertTextContains("Play")
            .assert(hasStateDescription("Paused"))
            .performClick()

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("btn_video_bookmarks_play_pause")
            .assertTextContains("Pause")
            .assert(hasStateDescription("Playing"))
            .performClick()

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("btn_video_bookmarks_play_pause")
            .assertTextContains("Play")
            .assert(hasStateDescription("Paused"))
    }
}
