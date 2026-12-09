package com.example

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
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
import com.example.ui.components.AccessibleTrimSection
import com.example.ui.studio.AudioFeatureTool
import com.example.ui.studio.AudioFeatureWorkspaceScreen
import com.example.ui.studio.AudioProjectSessionState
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
class V5401TalkBackMarkerButtonsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val markerButtons = listOf(
        "btn_start_minus_1s" to "Move start marker earlier",
        "btn_start_plus_1s" to "Move start marker later",
        "btn_end_minus_1s" to "Move finish marker earlier",
        "btn_end_plus_1s" to "Move finish marker later"
    )

    @Test
    fun versionMetadata_upgradedCleanlyTo5401WithPreservedSigningIdentity() {
        assertEquals("5.4.0.1", BuildConfig.VERSION_NAME)
        assertEquals(49, BuildConfig.VERSION_CODE)
        assertEquals("com.aistudio.accessiblestudio.qmztxp", BuildConfig.APPLICATION_ID)
    }

    @Test
    fun trimMarkerButtons_whenAudioLoaded_stayEnabledWithClearTalkBackLabelsAndMoveMarkers() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sr = StudioAudioProcessor.SAMPLE_RATE
        val raw = ShortArray(6 * sr) { i ->
            (sin(2.0 * PI * 440.0 * i / sr) * 12000.0).toInt().toShort()
        }
        val session = AudioProjectSessionState(
            projectId = "tb_marker_v5401",
            title = "Marker TalkBack Track",
            baseFileName = "MarkerTalkBack",
            pcm = raw,
            sampleRate = sr,
            trimStartMs = 0L,
            trimEndMs = 6000L
        )
        val audioProcessor = WavAudioProcessor(context)
        val playerManager = AudioPlayerManager(context)
        val recorderManager = AudioRecorderManager(context)
        val repo = MediaRepository(context)

        composeRule.setContent {
            AccessibleStudioTheme(isHighContrast = false) {
                AudioFeatureWorkspaceScreen(
                    tool = AudioFeatureTool.TRIM_CUT,
                    session = session,
                    audioProcessor = audioProcessor,
                    playerManager = playerManager,
                    recorderManager = recorderManager,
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

        // Even at initial 0ms..6000ms bounds, all 4 marker buttons must remain enabled & non-unavailable
        for ((tag, expectedPrefix) in markerButtons) {
            val node = composeRule.onNodeWithTag(tag).performScrollTo()
            node.assertIsEnabled()
            val sem = node.fetchSemanticsNode()
            assertFalse("Disabled semantics should not be present on $tag", sem.config.contains(SemanticsProperties.Disabled))
            assertEquals(Role.Button, sem.config.getOrNull(SemanticsProperties.Role))
            assertNotNull("OnClick action missing on $tag", sem.config.getOrNull(SemanticsActions.OnClick))
            val cd = sem.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ") ?: ""
            assertTrue("Expected contentDescription starting with '$expectedPrefix' on $tag, got '$cd'", cd.startsWith(expectedPrefix))
            assertFalse("Unexpected Unavailable in contentDescription on $tag: '$cd'", cd.contains("Unavailable", ignoreCase = true))
            val sd = sem.config.getOrNull(SemanticsProperties.StateDescription) ?: ""
            assertFalse("Unexpected Unavailable in stateDescription on $tag: '$sd'", sd.contains("Unavailable", ignoreCase = true))
            assertTrue("Expected positive touch bounds on $tag", sem.boundsInRoot.width > 0f && sem.boundsInRoot.height > 0f)
        }

        // Move Start marker later (0 -> 1s) then earlier (1s -> 0s)
        composeRule.onNodeWithTag("btn_start_plus_1s").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("txt_trim_selection_summary").assertTextContains("Start 00:01.000", substring = true)

        composeRule.onNodeWithTag("btn_start_minus_1s").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("txt_trim_selection_summary").assertTextContains("Start 00:00.000", substring = true)

        // Move Finish marker earlier (6s -> 5s) then later (5s -> 6s)
        composeRule.onNodeWithTag("btn_end_minus_1s").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("txt_trim_selection_summary").assertTextContains("End 00:05.000", substring = true)

        composeRule.onNodeWithTag("btn_end_plus_1s").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("txt_trim_selection_summary").assertTextContains("End 00:06.000", substring = true)

        playerManager.release()
    }

    @Test
    fun trimMarkerButtons_disabledOnlyWhenNoAudioLoaded_andReenabledWhenAudioLoaded() {
        var durationState by mutableLongStateOf(0L)
        var trimStartState by mutableLongStateOf(0L)
        var trimEndState by mutableLongStateOf(0L)

        composeRule.setContent {
            AccessibleStudioTheme(isHighContrast = false) {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    AccessibleTrimSection(
                        currentMs = 0L,
                        durationMs = durationState,
                        trimStartMs = trimStartState,
                        trimEndMs = trimEndState,
                        onSetTrimStart = { trimStartState = it },
                        onSetTrimEnd = { trimEndState = it },
                        onFineTuneStart = { delta ->
                            trimStartState = (trimStartState + delta).coerceIn(0L, (trimEndState - 1L).coerceAtLeast(0L))
                        },
                        onFineTuneEnd = { delta ->
                            trimEndState = (trimEndState + delta).coerceIn((trimStartState + 1L).coerceAtMost(durationState), durationState)
                        },
                        onPreviewTrim = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        for ((tag, _) in markerButtons) {
            composeRule.onNodeWithTag(tag).performScrollTo().assertIsNotEnabled()
        }

        // Load audio (duration > 0)
        composeRule.runOnIdle {
            durationState = 5000L
            trimStartState = 0L
            trimEndState = 5000L
        }
        composeRule.waitForIdle()

        for ((tag, _) in markerButtons) {
            composeRule.onNodeWithTag(tag).performScrollTo().assertIsEnabled()
        }
    }
}
