package com.example

import android.content.Context
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.audio.AudioPlayerManager
import com.example.audio.ScrubDirection
import com.example.audio.StudioDspChainStep
import com.example.audio.StudioDspConfig
import com.example.audio.StudioDspEffectType
import com.example.audio.StudioMasteringDspEngine
import com.example.data.MediaRepository
import com.example.data.StudioPreferences
import com.example.data.StudioProjectStorage
import com.example.ui.studio.ProjectMediaType
import com.example.ui.studio.StudioHomeScreen
import com.example.ui.studio.StudioProjectSummary
import com.example.ui.theme.AccessibleStudioTheme
import com.example.video.VideoPlayerManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.math.PI
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProDspAndBugFixesTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun all20StudioDspEffects_andPresetsAndChains_executeCleanlyWithNoForbiddenBranding() {
        assertEquals(20, StudioDspEffectType.entries.size)

        val sr = 44100
        // 1.5 seconds multi-harmonic vocal-like test signal
        val pcm = ShortArray((sr * 1.5).toInt()) { i ->
            val t = i.toDouble() / sr
            val fundamental = sin(2.0 * PI * 220.0 * t)
            val harmonic = 0.4 * sin(2.0 * PI * 880.0 * t)
            val sibilant = 0.25 * sin(2.0 * PI * 6500.0 * t)
            ((fundamental + harmonic + sibilant) * 11000.0).toInt().coerceIn(-32767, 32767).toShort()
        }

        val defaultConfig = StudioDspConfig()
        val urduScriptRegex = Regex("[\\u0600-\\u06FF]")
        StudioDspEffectType.entries.forEach { effect ->
            // Verify clean English labels, zero Urdu labels & zero forbidden naming
            assertTrue("${effect.name} English title missing", effect.titleEn.isNotBlank())
            assertFalse("${effect.name} should not contain Urdu script", urduScriptRegex.containsMatchIn(effect.titleEn))
            assertFalse("${effect.name} category should not contain Urdu script", urduScriptRegex.containsMatchIn(effect.category.labelEn))
            assertFalse("${effect.name} contains forbidden branding", effect.titleEn.contains("reaper", ignoreCase = true))
            assertFalse("${effect.name} contains forbidden prefix", effect.titleEn.startsWith("Rea", ignoreCase = false))

            val output = StudioMasteringDspEngine.applySingleEffect(
                samples = pcm,
                sampleRate = sr,
                effect = effect,
                config = defaultConfig
            )
            assertTrue("${effect.name} returned empty buffer", output.isNotEmpty())
        }

        // Verify effect chain with enabled and bypassed steps
        val chain = listOf(
            StudioDspChainStep("s1", StudioDspEffectType.NOISE_GATE, enabled = true, config = defaultConfig),
            StudioDspChainStep("s2", StudioDspEffectType.DYNAMIC_EQ, enabled = false, config = defaultConfig),
            StudioDspChainStep("s3", StudioDspEffectType.MASTERING_MAXIMIZER, enabled = true, config = defaultConfig)
        )
        val chainOut = StudioMasteringDspEngine.applyEffectChain(pcm, chain, sr)
        assertEquals(pcm.size, chainOut.size)

        // Verify all curated presets run cleanly
        assertTrue(StudioMasteringDspEngine.DEFAULT_PRESETS.isNotEmpty())
        StudioMasteringDspEngine.DEFAULT_PRESETS.forEach { preset ->
            assertFalse(preset.nameEn.contains("reaper", ignoreCase = true))
            assertFalse("${preset.id} should not contain Urdu script", urduScriptRegex.containsMatchIn(preset.nameEn))
            val out = StudioMasteringDspEngine.applyEffectChain(pcm, preset.steps, sr)
            assertTrue(out.isNotEmpty())
        }

        // Verify stereo mid-side imager interleaved output
        val stereoInput = ShortArray(sr * 2) { idx -> if (idx % 2 == 0) 9000 else -4000 }
        val stereoOut = StudioMasteringDspEngine.applyStereoImagerInterleaved(stereoInput, width = 1.4f, lowMonoHz = 120f, sampleRate = sr)
        assertEquals(stereoInput.size, stereoOut.size)
    }

    @Test
    fun savedVideoProject_persistsInternalCopyAndReloadsPlayableUri() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sourceMp4 = File(context.cacheDir, "sample_source_clip.mp4").apply {
            writeBytes(byteArrayOf(0x00, 0x00, 0x00, 0x18, 0x66, 0x74, 0x79, 0x70, 0x6D, 0x70, 0x34, 0x32))
        }
        val project = StudioProjectSummary(
            id = "vid_persist_test_01",
            title = "Saved Video Test",
            mediaType = ProjectMediaType.VIDEO,
            sourceUri = Uri.fromFile(sourceMp4),
            filePath = null,
            durationMillis = 4500L,
            fileSizeBytes = sourceMp4.length(),
            lastModifiedMillis = System.currentTimeMillis(),
            statusBadge = "Saved"
        )

        val saved = StudioProjectStorage.saveVideoProject(
            context = context,
            project = project,
            sourceUri = Uri.fromFile(sourceMp4),
            durationMs = 4500L
        )
        assertNotNull(saved.filePath)
        val persistedFile = File(saved.filePath!!)
        assertTrue("Video copy must exist in internal studio_projects", persistedFile.exists() && persistedFile.length() == sourceMp4.length())

        // Delete original source to verify Saved Project plays independently
        sourceMp4.delete()

        val reloaded = StudioProjectStorage.loadSavedProjects(context).firstOrNull { it.id == project.id }
        assertNotNull(reloaded)
        assertEquals(persistedFile.absolutePath, reloaded?.filePath)
        assertEquals(Uri.fromFile(persistedFile), reloaded?.sourceUri)
    }

    @Test
    fun audioPlayerRewindScrub_andVideoPlayerQueuedPlay_behaveSafely() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audioPlayer = AudioPlayerManager(context)
        val shortClip = ShortArray(44100 / 2) { 1200 } // 500ms
        audioPlayer.loadPcmData(shortClip, 44100)
        audioPlayer.seekTo(0L)
        audioPlayer.startScrub(ScrubDirection.REWIND)
        // Starting rewind from paused 0ms jumps into clip so user can scrub backwards safely even on short clips
        assertEquals(ScrubDirection.REWIND, audioPlayer.scrubDirection.value)
        assertTrue(audioPlayer.currentPositionMs.value > 0L)
        audioPlayer.stopScrub()
        assertEquals(ScrubDirection.NONE, audioPlayer.scrubDirection.value)
        audioPlayer.stop()
        audioPlayer.seekTo(0L)
        assertEquals(0L, audioPlayer.currentPositionMs.value)
        audioPlayer.release()

        val videoPlayer = VideoPlayerManager(context)
        assertFalse(videoPlayer.hasLoadedSource())
        // Queuing play before preparation completes must not crash
        videoPlayer.play()
        videoPlayer.release()
    }

    @Test
    fun storageAccessPromptFlag_defaultsFalseAfterClearData_andTogglesCleanly() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("accessible_studio_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        assertFalse(StudioPreferences.isStorageAccessPromptDone(context))
        StudioPreferences.setStorageAccessPromptDone(context, true)
        assertTrue(StudioPreferences.isStorageAccessPromptDone(context))
    }

    @Test
    fun homeScreen_exposesDirectRecordingSettingsAndAboutButtons_andVersionLocked15406() {
        assertEquals("1.5.4.06", BuildConfig.VERSION_NAME)

        var recordingClicks = 0
        var aboutClicks = 0

        composeRule.setContent {
            AccessibleStudioTheme(isHighContrast = false) {
                StudioHomeScreen(
                    projects = emptyList(),
                    onCreateNewProject = {},
                    onOpenExistingProject = {},
                    onOpenExports = {},
                    onOpenAbout = { aboutClicks++ },
                    onOpenRecordingSettings = { recordingClicks++ },
                    onOpenSettings = {},
                    onOpenWhatsNew = {},
                    onOpenHelp = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("btn_home_recording_settings").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("btn_home_about").assertIsDisplayed().performClick()

        assertEquals(1, recordingClicks)
        assertEquals(1, aboutClicks)
    }
}
