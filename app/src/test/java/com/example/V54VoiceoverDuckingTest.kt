package com.example

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.audio.AudioEffectsProEngine
import com.example.audio.AudioPlayerManager
import com.example.audio.AudioRecorderManager
import com.example.audio.WavAudioProcessor
import com.example.data.MediaRepository
import com.example.ui.components.StudioVoiceOverDialog
import com.example.ui.components.VoiceOverApplyConfig
import com.example.ui.studio.AudioFeatureTool
import com.example.ui.studio.AudioWorkspaceToolsSection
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
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class V54VoiceoverDuckingTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun rmsRange(samples: ShortArray, startIdx: Int, endIdx: Int): Double {
        val from = startIdx.coerceIn(0, samples.lastIndex.coerceAtLeast(0))
        val to = endIdx.coerceIn(from + 1, samples.size)
        var sumSq = 0.0
        for (i in from until to) {
            val v = samples[i].toDouble()
            sumSq += v * v
        }
        return sqrt(sumSq / (to - from).coerceAtLeast(1))
    }

    private fun musicOnlyRmsRange(
        mixed: ShortArray,
        voice: ShortArray,
        voiceGain: Float,
        startIdx: Int,
        endIdx: Int
    ): Double {
        val from = startIdx.coerceIn(0, mixed.lastIndex.coerceAtLeast(0))
        val to = endIdx.coerceIn(from + 1, mixed.size)
        var sumSq = 0.0
        for (i in from until to) {
            val v = if (i < voice.size) voice[i] * voiceGain else 0f
            val residualMusic = mixed[i].toDouble() - v.toDouble()
            sumSq += residualMusic * residualMusic
        }
        return sqrt(sumSq / (to - from).coerceAtLeast(1))
    }

    @Test
    fun applySmartMusicBedAutoDuck_quietAndNormalSpeech_duckSmoothlyAndRecoverDuringPauses() {
        val sr = 16000
        // 5.5s total:
        // [0.0s..0.8s] silence
        // [0.8s..2.0s] active speech
        // [2.0s..3.2s] pause (1.2s)
        // [3.2s..4.2s] active speech
        // [4.2s..5.5s] post-speech tail
        val totalSamples = (5.5 * sr).toInt()
        val music = ShortArray(totalSamples) { i ->
            (10000.0 * sin(2.0 * PI * 220.0 * i / sr)).roundToInt().toShort()
        }

        for (speechAmp in listOf(480.0, 4500.0)) {
            val voice = ShortArray(totalSamples) { i ->
                val sec = i.toDouble() / sr
                val active = (sec in 0.8..2.0) || (sec in 3.2..4.2)
                if (active) {
                    (speechAmp * sin(2.0 * PI * 680.0 * i / sr)).roundToInt().toShort()
                } else {
                    0
                }
            }

            val mixed = AudioEffectsProEngine.applySmartMusicBedAutoDuck(
                voiceTrack = voice,
                musicPcm = music,
                duckLevel = 0.25f,
                voiceGain = 1.0f,
                musicBaseVolume = 0.60f,
                autoDuckEnabled = true,
                loopMusic = true,
                fadeOutTailMs = 0L,
                sampleRate = sr
            )
            assertEquals(totalSamples, mixed.size)
            assertTrue("Output must not hard-clip", mixed.maxOf { abs(it.toInt()) } < 32700)

            val introMusicRms = musicOnlyRmsRange(mixed, voice, 1.0f, (0.1 * sr).toInt(), (0.65 * sr).toInt())
            val speech1MusicRms = musicOnlyRmsRange(mixed, voice, 1.0f, (1.15 * sr).toInt(), (1.9 * sr).toInt())
            val pauseMusicRms = musicOnlyRmsRange(mixed, voice, 1.0f, (2.75 * sr).toInt(), (3.1 * sr).toInt())
            val speech2MusicRms = musicOnlyRmsRange(mixed, voice, 1.0f, (3.55 * sr).toInt(), (4.1 * sr).toInt())
            val tailMusicRms = musicOnlyRmsRange(mixed, voice, 1.0f, (4.9 * sr).toInt(), (5.4 * sr).toInt())

            assertTrue(
                "Intro unducked music RMS ($introMusicRms) should be near 0.6 * music RMS (~4242) for amp=$speechAmp",
                introMusicRms > 3800.0
            )
            assertTrue(
                "Music must duck strongly during speech segment 1 ($speech1MusicRms vs intro $introMusicRms) for amp=$speechAmp",
                speech1MusicRms < introMusicRms * 0.35
            )
            assertTrue(
                "Music must swell smoothly back up during pause ($pauseMusicRms vs intro $introMusicRms) for amp=$speechAmp",
                pauseMusicRms > introMusicRms * 0.72
            )
            assertTrue(
                "Music must duck again during speech segment 2 ($speech2MusicRms vs pause $pauseMusicRms) for amp=$speechAmp",
                speech2MusicRms < pauseMusicRms * 0.42
            )
            assertTrue(
                "Music must recover smoothly after speech ends ($tailMusicRms vs intro $introMusicRms) for amp=$speechAmp",
                tailMusicRms > introMusicRms * 0.75
            )

            // Verify smooth onset: 20ms into attack ramp should still be intermediate, not an abrupt instant drop
            val midAttackRms = musicOnlyRmsRange(mixed, voice, 1.0f, (0.77 * sr).toInt(), (0.81 * sr).toInt())
            assertTrue(
                "Attack transition should be smooth ($midAttackRms between $speech1MusicRms and $introMusicRms)",
                midAttackRms > speech1MusicRms * 1.15 && midAttackRms < introMusicRms * 0.98
            )
        }
    }

    @Test
    fun applySmartMusicBedAutoDuck_whenDisabled_keepsMusicSteadyAcrossSpeechAndPause() {
        val sr = 16000
        val totalSamples = sr * 3
        val music = ShortArray(totalSamples) { i ->
            (8000.0 * sin(2.0 * PI * 220.0 * i / sr)).roundToInt().toShort()
        }
        val voice = ShortArray(totalSamples) { i ->
            val sec = i.toDouble() / sr
            if (sec in 0.8..1.8) (4000.0 * sin(2.0 * PI * 500.0 * i / sr)).roundToInt().toShort() else 0
        }

        val mixed = AudioEffectsProEngine.applySmartMusicBedAutoDuck(
            voiceTrack = voice,
            musicPcm = music,
            duckLevel = 0.20f,
            voiceGain = 1.0f,
            musicBaseVolume = 0.60f,
            autoDuckEnabled = false,
            loopMusic = true,
            fadeOutTailMs = 0L,
            sampleRate = sr
        )

        val introRms = musicOnlyRmsRange(mixed, voice, 1.0f, (0.1 * sr).toInt(), (0.6 * sr).toInt())
        val duringSpeechRms = musicOnlyRmsRange(mixed, voice, 1.0f, (1.0 * sr).toInt(), (1.6 * sr).toInt())
        val afterSpeechRms = musicOnlyRmsRange(mixed, voice, 1.0f, (2.2 * sr).toInt(), (2.8 * sr).toInt())

        assertTrue("Music during speech ($duringSpeechRms) should match intro ($introRms) when auto-duck is off",
            abs(duringSpeechRms - introRms) < introRms * 0.05)
        assertTrue("Music after speech ($afterSpeechRms) should match intro ($introRms) when auto-duck is off",
            abs(afterSpeechRms - introRms) < introRms * 0.05)
    }

    @Test
    fun applyVoiceOverDuck_ducksSmoothlyDuringClipSpeechAndRecoversInPauseAndTail() {
        val sr = 16000
        val mainBg = ShortArray(sr * 5) { i ->
            (7000.0 * sin(2.0 * PI * 200.0 * i / sr)).roundToInt().toShort()
        }
        // Clip from 0.5s to 3.5s with internal pause between 1.5s and 2.6s (rel)
        val clip = ShortArray(sr * 3) { i ->
            val sec = i.toDouble() / sr
            val speaking = (sec in 0.1..1.2) || (sec in 2.3..2.9)
            if (speaking) (4500.0 * sin(2.0 * PI * 720.0 * i / sr)).roundToInt().toShort() else 0
        }

        val mixed = AudioEffectsProEngine.applyVoiceOverDuck(
            mainTrack = mainBg,
            voiceClip = clip,
            insertAtMs = 500L,
            musicDuckFactor = 0.25f,
            voiceGain = 1.0f,
            sampleRate = sr
        )

        val insertIdx = (0.5 * sr).toInt()
        val fullVoiceRef = ShortArray(mixed.size) { i ->
            val rel = i - insertIdx
            if (rel in clip.indices) clip[rel] else 0
        }

        val beforeClipRms = rmsRange(mixed, (0.05 * sr).toInt(), (0.4 * sr).toInt())
        val duringFirstSpeechRms = musicOnlyRmsRange(mixed, fullVoiceRef, 1.0f, (0.85 * sr).toInt(), (1.6 * sr).toInt())
        val duringClipPauseRms = musicOnlyRmsRange(mixed, fullVoiceRef, 1.0f, (2.25 * sr).toInt(), (2.65 * sr).toInt())
        val afterClipRms = rmsRange(mixed, (4.0 * sr).toInt(), (4.8 * sr).toInt())

        assertTrue("Pre-clip background ($beforeClipRms) should remain at full level", beforeClipRms > 4500.0)
        assertTrue("Background should duck during clip speech ($duringFirstSpeechRms vs $beforeClipRms)",
            duringFirstSpeechRms < beforeClipRms * 0.35)
        assertTrue("Background should recover during clip pause ($duringClipPauseRms vs $beforeClipRms)",
            duringClipPauseRms > beforeClipRms * 0.72)
        assertTrue("Background should recover after clip ends ($afterClipRms vs $beforeClipRms)",
            afterClipRms > beforeClipRms * 0.85)
    }

    @Test
    fun voiceOverWorkspace_previewAndApply_renderDuckedOutputAndExposeAccessibleControls() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sr = 16000
        val totalSamples = sr * 4
        // 0.0..0.7s silence, 0.7..2.2s speech, 2.2..4.0s pause
        val voice = ShortArray(totalSamples) { i ->
            val sec = i.toDouble() / sr
            if (sec in 0.7..2.2) (4500.0 * sin(2.0 * PI * 640.0 * i / sr)).roundToInt().toShort() else 0
        }
        val music = ShortArray(totalSamples) { i ->
            (9000.0 * sin(2.0 * PI * 220.0 * i / sr)).roundToInt().toShort()
        }

        val processor = WavAudioProcessor(context)
        val player = AudioPlayerManager(context)
        val recorder = AudioRecorderManager(context)
        val mediaRepo = MediaRepository(context)
        var capturedPreview: ShortArray? = null
        var capturedApplied: ShortArray? = null

        try {
            composeRule.setContent {
                AccessibleStudioTheme {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        AudioWorkspaceToolsSection(
                            tool = AudioFeatureTool.VOICE_OVER,
                            sessionTitle = "Narration.wav",
                            pcm = voice,
                            sampleRate = sr,
                            currentPosMs = 0L,
                            durationMs = 4000L,
                            trimStartMs = 0L,
                            trimEndMs = 4000L,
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
                            onAuditionPreviewBuffer = { buf, _ ->
                                capturedPreview = buf
                            },
                            onSeekTo = {},
                            onOpenRecordPermissionRequest = {}
                        )
                    }
                }
            }
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("btn_vo_select_audio").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("btn_vo_select_music").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("switch_vo_auto_duck").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("slider_vo_duck_level").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("btn_vo_preview_stop").performScrollTo().assertIsDisplayed()

            // Trigger Audio Preview and wait for background DSP buffer
            composeRule.onNodeWithTag("btn_vo_preview_play").performScrollTo().assertIsEnabled().performClick()
            composeRule.waitUntil(timeoutMillis = 5_000L) { capturedPreview != null }

            val previewBuf = capturedPreview!!
            assertEquals(totalSamples, previewBuf.size)
            val previewIntroRms = musicOnlyRmsRange(previewBuf, voice, 1.15f, (0.1 * sr).toInt(), (0.55 * sr).toInt())
            val previewSpeechRms = musicOnlyRmsRange(previewBuf, voice, 1.15f, (1.1 * sr).toInt(), (2.0 * sr).toInt())
            val previewTailRms = musicOnlyRmsRange(previewBuf, voice, 1.15f, (3.0 * sr).toInt(), (3.5 * sr).toInt())

            assertTrue(
                "Preview audio must visibly duck music during speech ($previewSpeechRms vs intro $previewIntroRms)",
                previewSpeechRms < previewIntroRms * 0.45
            )
            assertTrue(
                "Preview audio must restore music during trailing pause ($previewTailRms vs intro $previewIntroRms)",
                previewTailRms > previewIntroRms * 0.72
            )

            // Also verify Apply produces matching ducked audio
            composeRule.onNodeWithTag("btn_vo_apply").performScrollTo().performClick()
            composeRule.waitForIdle()
            assertNotNull(capturedApplied)
            val appliedBuf = capturedApplied!!
            val appliedSpeechRms = musicOnlyRmsRange(appliedBuf, voice, 1.15f, (1.1 * sr).toInt(), (2.0 * sr).toInt())
            assertTrue(
                "Final applied voiceover must duck equivalently to preview ($appliedSpeechRms vs $previewSpeechRms)",
                abs(appliedSpeechRms - previewSpeechRms) < previewIntroRms * 0.05
            )
        } finally {
            player.release()
        }
    }

    @Test
    fun studioVoiceOverDialog_exposesAudioPreviewAndAutoDuckControls() {
        var previewConfig by mutableStateOf<VoiceOverApplyConfig?>(null)
        var isPreviewPlaying by mutableStateOf(false)
        var stopCalls = 0

        composeRule.setContent {
            AccessibleStudioTheme {
                StudioVoiceOverDialog(
                    hasClipboard = true,
                    trimStartMs = 0L,
                    trimEndMs = 4000L,
                    currentPositionMs = 0L,
                    mainAudioTitle = "PodcastVoice.wav",
                    pickedAudioTitle = "WarmMusic.mp3",
                    pickedAudioDurationMs = 15_000L,
                    isPreviewPlaying = isPreviewPlaying,
                    onPreviewVoiceOver = { cfg ->
                        previewConfig = cfg
                        isPreviewPlaying = true
                    },
                    onStopPreview = {
                        stopCalls++
                        isPreviewPlaying = false
                    },
                    onApplyVoiceOver = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("btn_vo_select_audio").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("btn_vo_select_music").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("switch_vo_auto_duck").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("slider_vo_duck_level").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("btn_vo_dialog_preview_play").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        assertNotNull(previewConfig)
        assertTrue(previewConfig!!.autoDuckEnabled)
        assertTrue(isPreviewPlaying)

        composeRule.onNodeWithTag("btn_vo_dialog_preview_stop").performScrollTo().assertIsEnabled().performClick()
        composeRule.waitForIdle()
        assertEquals(1, stopCalls)
        assertFalse(isPreviewPlaying)
    }
}
