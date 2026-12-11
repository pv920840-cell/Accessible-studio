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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.audio.WavAudioProcessor
import com.example.ui.components.StudioVoiceOverDialog
import com.example.ui.components.VideoAudioMusicPanel
import com.example.ui.studio.VideoFeatureTool
import com.example.ui.studio.VideoProjectSessionState
import com.example.ui.studio.applyAllQueuedVideoEdits
import com.example.ui.studio.buildQueuedVideoEditFromDraft
import com.example.ui.theme.AccessibleStudioTheme
import com.example.video.MultiMusicPreviewController
import com.example.video.MusicLayerTrack
import com.example.video.NarrationSegment
import com.example.video.VideoAudioMixer
import com.example.video.VideoAudioOption
import com.example.video.VideoStudioFeatureButton
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VoiceoverRepeatLoopAndAutoVersionTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun collectInteractiveNodes(node: SemanticsNode, out: MutableList<SemanticsNode>) {
        val role = node.config.getOrNull(SemanticsProperties.Role)
        val hasClick = node.config.contains(androidx.compose.ui.semantics.SemanticsActions.OnClick)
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

    private fun rmsRange(samples: ShortArray, start: Int, end: Int): Double {
        val s = start.coerceIn(0, samples.size)
        val e = end.coerceIn(s, samples.size)
        if (e <= s) return 0.0
        var sum = 0.0
        for (i in s until e) {
            val v = samples[i].toDouble()
            sum += v * v
        }
        return sqrt(sum / (e - s))
    }

    @Test
    fun versionMetadata_autoVersionFormatAndMinimumFloorValid() {
        assertTrue(
            "VERSION_NAME should match dotted numeric format, was ${BuildConfig.VERSION_NAME}",
            Regex("""^\d+\.\d+\.\d+\.\d+\.\d+$""").matches(BuildConfig.VERSION_NAME)
        )
        assertTrue(BuildConfig.VERSION_CODE >= 55)
        assertEquals("com.aistudio.accessiblestudio.qmztxp", BuildConfig.APPLICATION_ID)
    }

    @Test
    fun multiMusicPreview_stopsLoopedTrackCleanlyWhenVideoEnds() {
        val trackDurMs = 60_000L
        val videoDurMs = 150_000L

        // Loops into 2nd/3rd iteration while video is playing before end
        assertEquals(
            15_000L,
            MultiMusicPreviewController.computeTrackPreviewPosition(
                videoPositionMs = 135_000L,
                trackStartMs = 0L,
                trackDurationMs = trackDurMs,
                loop = true,
                videoDurationMs = videoDurMs
            )
        )

        // Stops right at/past videoDurationMs even when loop = true
        assertNull(
            MultiMusicPreviewController.computeTrackPreviewPosition(
                videoPositionMs = 150_000L,
                trackStartMs = 0L,
                trackDurationMs = trackDurMs,
                loop = true,
                videoDurationMs = videoDurMs
            )
        )
        assertNull(
            MultiMusicPreviewController.computeTrackPreviewPosition(
                videoPositionMs = 151_500L,
                trackStartMs = 0L,
                trackDurationMs = trackDurMs,
                loop = true,
                videoDurationMs = videoDurMs
            )
        )
    }

    @Test
    fun audioMixer_repeatLoopReplacementMusic_matchesExactVideoDurationAndCutsCleanly() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val mixer = VideoAudioMixer(context)
        val wavProcessor = WavAudioProcessor(context)
        val sr = mixer.sampleRate

        val oneSecTone = ShortArray(sr) { i ->
            (sin(2.0 * PI * 330.0 * i / sr) * 14000.0).toInt().toShort()
        }
        val wavFile = File(context.cacheDir, "test_replace_loop.wav")
        wavProcessor.writeWavFile(wavFile, oneSecTone, sr, 1)
        val uri = Uri.fromFile(wavFile)

        try {
            val targetMs = 3400L
            val looped = mixer.buildMixedMasterPcm(
                basePcm = ShortArray(0),
                targetDurationMs = targetMs,
                audioOption = VideoAudioOption.REPLACE_WITH_STUDIO_AUDIO,
                replacedAudioUri = uri,
                baseVolume = 0.8f,
                noiseReduceEnabled = false,
                noiseReduceIntensity = 0f,
                musicTracks = emptyList(),
                smartDuckingEnabled = true,
                narrations = emptyList(),
                soundEffects = emptyList(),
                speed = 1.0f,
                keepPitch = true,
                reverse = false,
                loopReplacedAudio = true
            )

            val expectedSamples = ((targetMs / 1000.0) * sr).toInt()
            assertEquals("Output PCM must stop at exact video duration", expectedSamples, looped.size)

            // 3rd iteration (2.2s - 2.9s) must be loud
            val midLoopRms = rmsRange(looped, (2.2 * sr).toInt(), (2.9 * sr).toInt())
            assertTrue("Expected audible looped replacement music at 2.2s-2.9s, rms=$midLoopRms", midLoopRms > 3000.0)

            // Last sample tapers cleanly toward 0 so cut at video end produces no pop/click
            assertTrue("Expected final sample near zero taper, got ${looped.last()}", abs(looped.last().toInt()) < 400)

            // When loopReplacedAudio = false, audio beyond 1.0s must be silent
            val unlooped = mixer.buildMixedMasterPcm(
                basePcm = ShortArray(0),
                targetDurationMs = targetMs,
                audioOption = VideoAudioOption.REPLACE_WITH_STUDIO_AUDIO,
                replacedAudioUri = uri,
                baseVolume = 0.8f,
                noiseReduceEnabled = false,
                noiseReduceIntensity = 0f,
                musicTracks = emptyList(),
                smartDuckingEnabled = true,
                narrations = emptyList(),
                soundEffects = emptyList(),
                speed = 1.0f,
                keepPitch = true,
                reverse = false,
                loopReplacedAudio = false
            )
            val tailOnceRms = rmsRange(unlooped, (1.5 * sr).toInt(), (3.0 * sr).toInt())
            assertEquals(0.0, tailOnceRms, 0.01)
        } finally {
            wavFile.delete()
        }
    }

    @Test
    fun audioMixer_autoDuckingWorksAcrossLoopedMusicSegments_andStopsAtEnd() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val mixer = VideoAudioMixer(context)
        val wavProcessor = WavAudioProcessor(context)
        val sr = mixer.sampleRate

        val oneSecMusic = ShortArray(sr) { i ->
            (sin(2.0 * PI * 220.0 * i / sr) * 14000.0).toInt().toShort()
        }
        val wavFile = File(context.cacheDir, "test_duck_across_loops.wav")
        wavProcessor.writeWavFile(wavFile, oneSecMusic, sr, 1)
        val uri = Uri.fromFile(wavFile)

        // Spoken narration placed in loop iteration #3 (2.2s - 3.2s)
        val narrationPcm = ShortArray(sr) { i ->
            (sin(2.0 * PI * 880.0 * i / sr) * 9000.0).toInt().toShort()
        }
        val narration = NarrationSegment(
            id = "narr_1",
            label = "Voiceover 1",
            startMs = 2200L,
            pcmSamples = narrationPcm,
            durationMs = 1000L
        )

        try {
            val mixed = mixer.buildMixedMasterPcm(
                basePcm = ShortArray(0),
                targetDurationMs = 4500L,
                audioOption = VideoAudioOption.MUTE,
                replacedAudioUri = null,
                baseVolume = 1.0f,
                noiseReduceEnabled = false,
                noiseReduceIntensity = 0f,
                musicTracks = listOf(
                    MusicLayerTrack(
                        id = "m_duck",
                        title = "Background Bed",
                        uri = uri,
                        startMs = 0L,
                        volume = 0.8f,
                        loop = true,
                        durationMs = 1000L
                    )
                ),
                smartDuckingEnabled = true,
                narrations = listOf(narration),
                soundEffects = emptyList(),
                speed = 1.0f,
                keepPitch = true,
                reverse = false
            )

            // Music-only RMS before narration (1.2s - 1.8s, inside loop #2) vs after narration recovers (3.8s - 4.3s, inside loop #4)
            val loop2Rms = rmsRange(mixed, (1.2 * sr).toInt(), (1.8 * sr).toInt())
            val loop4RecoveredRms = rmsRange(mixed, (3.8 * sr).toInt(), (4.3 * sr).toInt())
            assertTrue("Loop #2 music should be strong ($loop2Rms)", loop2Rms > 4000.0)
            assertTrue("Loop #4 music should recover after narration ($loop4RecoveredRms)", loop4RecoveredRms > 3500.0)

            // Extract music-only residual during narration window (2.5s - 3.0s) by subtracting voiceover contribution
            var sumMusicSq = 0.0
            val dStart = (2.5 * sr).toInt()
            val dEnd = (3.0 * sr).toInt()
            val nStartIdx = ((2200L / 1000.0) * sr).toInt()
            for (i in dStart until dEnd) {
                val narrSample = narrationPcm[i - nStartIdx] * 1.1f
                val musicOnly = mixed[i] - narrSample
                sumMusicSq += musicOnly * musicOnly
            }
            val duckedMusicRms = sqrt(sumMusicSq / (dEnd - dStart))
            assertTrue(
                "Looped music must duck significantly during narration ($duckedMusicRms vs un-ducked $loop2Rms)",
                duckedMusicRms < loop2Rms * 0.45
            )
            assertTrue("Video end must fade cleanly ($ {mixed.last()})", abs(mixed.last().toInt()) < 400)
        } finally {
            wavFile.delete()
        }
    }

    @Test
    fun narrationVoiceoverView_exposesRepeatLoopAndTalkBackLabelsWithZeroUnlabelled() {
        val track = MusicLayerTrack(
            id = "tr_vo_1",
            title = "Soft Piano.mp3",
            uri = Uri.parse("content://media/external/audio/77"),
            startMs = 0L,
            volume = 0.6f,
            loop = true,
            durationMs = 45_000L
        )
        var capturedLoop = true

        composeRule.setContent {
            var tracks by remember { mutableStateOf(listOf(track)) }
            var defaultLoop by remember { mutableStateOf(true) }
            var smartDuck by remember { mutableStateOf(true) }

            AccessibleStudioTheme(isHighContrast = false) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    VideoAudioMusicPanel(
                        currentPositionMs = 0L,
                        isRecordingNarration = false,
                        recordingDurationMs = 0L,
                        recordingAmplitude = 0f,
                        narrations = emptyList(),
                        onToggleRecordNarration = {},
                        onDeleteNarration = {},
                        musicTracks = tracks,
                        smartDucking = smartDuck,
                        onAddMusicTrack = {},
                        onUpdateMusicVolume = { id, v ->
                            tracks = tracks.map { if (it.id == id) it.copy(volume = v) else it }
                        },
                        onRemoveMusicTrack = { id -> tracks = tracks.filterNot { it.id == id } },
                        onToggleSmartDucking = { smartDuck = it },
                        soundEffects = emptyList(),
                        onAddSoundEffect = { _, _, _, _ -> },
                        onRemoveSoundEffect = {},
                        audioOption = VideoAudioOption.ORIGINAL_AUDIO,
                        replacedAudioUri = null,
                        audioVolume = 1.0f,
                        onSelectAudioOption = {},
                        onPickReplacementAudio = {},
                        onChangeAudioVolume = {},
                        noiseReduceEnabled = false,
                        noiseReduceStrength = 0.75f,
                        onToggleNoiseReduce = {},
                        onChangeNoiseReduceStrength = {},
                        onExtractVideoToAudio = {},
                        onToggleMusicLoop = { id, on ->
                            tracks = tracks.map { if (it.id == id) it.copy(loop = on) else it }
                        },
                        defaultLoopNewTracks = defaultLoop,
                        onToggleDefaultLoopNewTracks = { on ->
                            defaultLoop = on
                            capturedLoop = on
                            tracks = tracks.map { it.copy(loop = on) }
                        },
                        videoDurationMs = 180_000L,
                        initialFocusedFeature = VideoStudioFeatureButton.NARRATION,
                        showSectionFeatureButtons = false
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("btn_narration_add_music").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("switch_narration_repeat_loop").performScrollTo().assertIsDisplayed().assertIsOn()
        composeRule.onNodeWithTag("switch_narration_smart_ducking").performScrollTo().assertIsDisplayed().assertIsOn()
        composeRule.onNodeWithTag("switch_narration_music_loop_tr_vo_1").performScrollTo().assertIsDisplayed().assertIsOn()

        val loopNode = composeRule.onNodeWithTag("switch_narration_repeat_loop").fetchSemanticsNode()
        val loopDesc = loopNode.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ").orEmpty()
        assertTrue("Expected Repeat Loop TalkBack description, got: $loopDesc", loopDesc.contains("Repeat Loop"))
        assertTrue("Expected video end cutoff info in TalkBack, got: $loopDesc", loopDesc.contains("ends"))

        // Toggling Repeat Loop updates master and per-track loop state cleanly
        composeRule.onNodeWithTag("switch_narration_repeat_loop").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertFalse(capturedLoop)
        composeRule.onNodeWithTag("switch_narration_repeat_loop").assertIsOff()
        composeRule.onNodeWithTag("switch_narration_music_loop_tr_vo_1").assertIsOff()

        // Ensure zero unlabelled interactive elements in Voiceover/Narration screen
        val interactive = mutableListOf<SemanticsNode>()
        collectInteractiveNodes(composeRule.onRoot().fetchSemanticsNode(), interactive)
        assertTrue(interactive.isNotEmpty())
        interactive.forEach { node ->
            assertTrue(
                "Unlabelled interactive node found in Narration/Voiceover view: $node",
                accessibleLabel(node).isNotBlank()
            )
        }
    }

    @Test
    fun audioManagerReplaceAudio_exposesRepeatLoopToggleAndPreservesQueueEdits() {
        var loopReplaced = true

        composeRule.setContent {
            var opt by remember { mutableStateOf(VideoAudioOption.REPLACE_WITH_STUDIO_AUDIO) }
            var repLoop by remember { mutableStateOf(true) }

            AccessibleStudioTheme(isHighContrast = false) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    VideoAudioMusicPanel(
                        currentPositionMs = 0L,
                        isRecordingNarration = false,
                        recordingDurationMs = 0L,
                        recordingAmplitude = 0f,
                        narrations = emptyList(),
                        onToggleRecordNarration = {},
                        onDeleteNarration = {},
                        musicTracks = emptyList(),
                        smartDucking = true,
                        onAddMusicTrack = {},
                        onUpdateMusicVolume = { _, _ -> },
                        onRemoveMusicTrack = {},
                        onToggleSmartDucking = {},
                        soundEffects = emptyList(),
                        onAddSoundEffect = { _, _, _, _ -> },
                        onRemoveSoundEffect = {},
                        audioOption = opt,
                        replacedAudioUri = Uri.parse("content://media/external/audio/99"),
                        audioVolume = 1.0f,
                        onSelectAudioOption = { opt = it },
                        onPickReplacementAudio = {},
                        onChangeAudioVolume = {},
                        noiseReduceEnabled = false,
                        noiseReduceStrength = 0.75f,
                        onToggleNoiseReduce = {},
                        onChangeNoiseReduceStrength = {},
                        onExtractVideoToAudio = {},
                        loopReplacedAudio = repLoop,
                        onToggleLoopReplacedAudio = {
                            repLoop = it
                            loopReplaced = it
                        },
                        videoDurationMs = 120_000L,
                        initialFocusedFeature = VideoStudioFeatureButton.AUDIO_MANAGER,
                        showSectionFeatureButtons = false
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("switch_replace_audio_repeat_loop").performScrollTo().assertIsDisplayed().assertIsOn()
        composeRule.onNodeWithTag("switch_replace_audio_repeat_loop").performClick()
        composeRule.waitForIdle()
        assertFalse(loopReplaced)
        composeRule.onNodeWithTag("switch_replace_audio_repeat_loop").assertIsOff()

        // Verify Queue Edits -> Apply to All preserves Repeat Loop settings for both NARRATION and AUDIO_MANAGER
        val musicTrack = MusicLayerTrack(
            id = "q_m1",
            title = "Bed.mp3",
            uri = Uri.parse("content://media/external/audio/5"),
            loop = true,
            durationMs = 30_000L
        )
        val draftNarration = VideoProjectSessionState(
            projectId = "q_proj",
            title = "Vlog.mp4",
            durationMs = 120_000L,
            musicTracks = listOf(musicTrack),
            smartDucking = true,
            defaultLoopMusicTracks = true
        )
        val queuedNarration = buildQueuedVideoEditFromDraft(
            tool = VideoFeatureTool.AUDIO_MUSIC,
            initialFeature = VideoStudioFeatureButton.NARRATION,
            draft = draftNarration
        )
        val draftReplace = VideoProjectSessionState(
            projectId = "q_proj",
            title = "Vlog.mp4",
            durationMs = 120_000L,
            audioOption = VideoAudioOption.REPLACE_WITH_STUDIO_AUDIO,
            replacedAudioUri = Uri.parse("content://media/external/audio/99"),
            loopReplacedAudio = false,
            audioVolume = 0.9f
        )
        val queuedReplace = buildQueuedVideoEditFromDraft(
            tool = VideoFeatureTool.AUDIO_MUSIC,
            initialFeature = VideoStudioFeatureButton.AUDIO_MANAGER,
            draft = draftReplace
        )

        val base = VideoProjectSessionState(
            projectId = "q_proj",
            title = "Vlog.mp4",
            durationMs = 120_000L,
            queuedEdits = listOf(queuedNarration, queuedReplace)
        )
        val applied = base.applyAllQueuedVideoEdits()
        assertTrue(applied.appliedEditsReadyToExport)
        assertTrue(applied.defaultLoopMusicTracks)
        assertEquals(1, applied.musicTracks.size)
        assertEquals(VideoAudioOption.REPLACE_WITH_STUDIO_AUDIO, applied.audioOption)
        assertFalse(applied.loopReplacedAudio)
    }

    @Test
    fun studioVoiceOverDialog_repeatLoopSwitchHasClearTalkBackDescription() {
        composeRule.setContent {
            AccessibleStudioTheme {
                StudioVoiceOverDialog(
                    hasClipboard = false,
                    trimStartMs = 0L,
                    trimEndMs = 30_000L,
                    currentPositionMs = 0L,
                    mainAudioTitle = "Voice.wav",
                    pickedAudioTitle = "Music.mp3",
                    pickedAudioDurationMs = 10_000L,
                    onApplyVoiceOver = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        val loopSwitch = composeRule.onNodeWithTag("switch_vo_loop_music").performScrollTo()
        loopSwitch.assertIsDisplayed().assertIsOn()
        val desc = loopSwitch.fetchSemanticsNode().config
            .getOrNull(SemanticsProperties.ContentDescription)
            ?.joinToString(" ")
            .orEmpty()
        assertTrue("Expected Repeat Loop TalkBack label, got: $desc", desc.contains("Repeat Loop"))
    }
}
