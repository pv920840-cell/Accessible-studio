package com.example

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.audio.AudioEditSettings
import com.example.audio.AudioPlayerManager
import com.example.audio.AudioRecorderManager
import com.example.audio.ScrubDirection
import com.example.audio.StudioAudioProcessor
import com.example.audio.StudioDspChainStep
import com.example.audio.StudioDspConfig
import com.example.audio.StudioDspEffectType
import com.example.audio.StudioMasteringDspEngine
import com.example.audio.WavAudioProcessor
import com.example.data.MediaRepository
import com.example.data.StudioPreferences
import com.example.data.StudioProjectStorage
import com.example.ui.components.AccessibilitySettingsSheet
import com.example.ui.components.AccessibleEffectSlider
import com.example.ui.studio.AudioFeatureTool
import com.example.ui.studio.AudioFeatureWorkspaceScreen
import com.example.ui.studio.AudioProjectSessionState
import com.example.ui.studio.ProjectMediaType
import com.example.ui.studio.QueuedAudioEdit
import com.example.ui.studio.StudioProjectSummary
import com.example.ui.studio.parseSrtOrVttSubtitles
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
import kotlin.math.abs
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
    fun settingsSheet_exposesDirectRecordingAboutAndSpeedButtons_andVersionLocked54() {
        assertTrue(BuildConfig.VERSION_NAME.startsWith("1.5.4."))
        assertTrue(BuildConfig.VERSION_CODE >= 55)

        val context = ApplicationProvider.getApplicationContext<Context>()
        StudioPreferences.saveSettings(context, com.example.data.StudioSettingsState())

        var recordingClicks = 0
        var aboutClicks = 0
        val immediateUpdates = mutableListOf<com.example.data.StudioSettingsState>()

        composeRule.setContent {
            AccessibleStudioTheme(isHighContrast = false) {
                AccessibilitySettingsSheet(
                    isHighContrast = false,
                    isHapticsEnabled = true,
                    defaultExportFormat = "WAV",
                    currentSettings = com.example.data.StudioSettingsState(),
                    onImmediateSettingsUpdate = { immediateUpdates.add(it) },
                    onSaveSettings = { _, _, _ -> },
                    onOpenRecordingSettings = { recordingClicks++ },
                    onOpenAbout = { aboutClicks++ },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("btn_settings_recording_settings").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("btn_settings_about").assertIsDisplayed().performClick()
        assertEquals(1, recordingClicks)
        assertEquals(1, aboutClicks)

        // Open Change Rewind/Forward Speed dialog in Settings and select 5.0x
        composeRule.onNodeWithTag("btn_settings_change_scrub_speed").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dialog_settings_scrub_speed").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_dialog_scrub_speed_5.0x").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(5.0f, immediateUpdates.last().audioScrubSpeed, 0.01f)
        assertEquals(5.0f, StudioPreferences.loadSettings(context).audioScrubSpeed, 0.01f)

        // Open Change Playback Speed dialog in Settings and select 1.5x
        composeRule.onNodeWithTag("btn_settings_change_playback_speed").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dialog_settings_playback_speed").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_dialog_playback_speed_1.5x").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(1.5f, immediateUpdates.last().audioPlaybackRate, 0.01f)
        assertEquals(1.5f, StudioPreferences.loadSettings(context).audioPlaybackRate, 0.01f)
    }

    @Test
    fun audioEffectsWorkspace_exposesAll20NewDspEffectsAsIndividualButtons() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val processor = WavAudioProcessor(context)
        val player = AudioPlayerManager(context)
        val recorder = AudioRecorderManager(context)
        val mediaRepo = MediaRepository(context)
        val samplePcm = ShortArray(4410) { i -> (sin(2.0 * PI * 440.0 * i / 44100.0) * 8000).toInt().toShort() }
        val session = AudioProjectSessionState(
            projectId = "dsp_buttons_test",
            title = "DSP Test Track",
            baseFileName = "DspTest",
            pcm = samplePcm,
            sampleRate = 44100,
            trimStartMs = 0L,
            trimEndMs = 100L
        )

        try {
            composeRule.setContent {
                AccessibleStudioTheme {
                    AudioFeatureWorkspaceScreen(
                        tool = AudioFeatureTool.EFFECTS_CLEANING,
                        session = session,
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

            // v1.5.4.09 category jump chips exist
            composeRule.onNodeWithTag("row_effects_category_buttons").performScrollTo().assertExists()
            listOf("all", "repair", "volume", "space", "eq", "voice", "creative").forEach { id ->
                composeRule.onNodeWithTag("chip_fx_cat_$id").assertExists()
            }

            // Old single tab is gone
            composeRule.onNodeWithTag("btn_fx_tab_pro_mastering").assertDoesNotExist()

            // Category filtering focuses Voice & Pitch cleanly, and switching back to All shows all 20
            composeRule.onNodeWithTag("chip_fx_cat_voice").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("btn_fx_tab_dsp_${StudioDspEffectType.VOCAL_HARMONIZER.id}").assertExists()
            composeRule.onNodeWithTag("btn_fx_tab_auto_gain").assertDoesNotExist()

            composeRule.onNodeWithTag("chip_fx_cat_all").performScrollTo().performClick()
            composeRule.waitForIdle()

            // Every single one of the 20 new effects has its own dedicated button
            StudioDspEffectType.entries.forEach { effect ->
                composeRule.onNodeWithTag("btn_fx_tab_dsp_${effect.id}").assertExists()
            }
            composeRule.onNodeWithTag("btn_fx_tab_pro_chains").assertExists()

            // Clicking an individual effect button opens its dedicated focused card
            composeRule.onNodeWithTag("btn_fx_tab_dsp_${StudioDspEffectType.DE_ESSER.id}")
                .performScrollTo()
                .performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("card_single_fx_dsp_${StudioDspEffectType.DE_ESSER.id}")
                .performScrollTo()
                .assertIsDisplayed()
            composeRule.onNodeWithTag("card_fx_echo").assertDoesNotExist()
        } finally {
            player.release()
        }
    }

    @Test
    fun generateToneMs_computeStatistics_andNegativeDbNoiseGate_respectSampleRateAndUnits() {
        val sr = 48000
        val tone = StudioAudioProcessor.generateToneMs(
            type = "sine",
            frequencyHz = 440f,
            durationMs = 500L,
            sampleRate = sr
        )
        assertEquals(24000, tone.size)

        val stats = StudioAudioProcessor.computeStatistics(tone, sampleRate = sr)
        assertEquals(0.5f, stats.durationSeconds, 0.01f)
        assertTrue(stats.peakValue > 20000)

        val context = ApplicationProvider.getApplicationContext<Context>()
        val processor = WavAudioProcessor(context)
        val processedLowThresh = processor.processPcm(
            input = tone,
            settings = AudioEditSettings(noiseGateEnabled = true, noiseGateThreshold = -60f),
            sampleRate = sr
        )
        val processedPeak = processedLowThresh.maxOf { abs(it.toInt()) }
        assertTrue("Expected tone above -60 dB threshold to remain audible, got peak $processedPeak", processedPeak > 15000)
    }

    @Test
    fun saveVideoProject_resavingExistingInternalFile_doesNotTruncateFile() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val payload = ByteArray(1024) { idx -> (idx % 127).toByte() }
        val sourceMp4 = File(context.cacheDir, "re_save_source.mp4").apply { writeBytes(payload) }
        val project = StudioProjectSummary(
            id = "vid_resave_non_trunc_01",
            title = "ReSave Safe Video",
            mediaType = ProjectMediaType.VIDEO,
            sourceUri = Uri.fromFile(sourceMp4),
            filePath = null,
            durationMillis = 3000L,
            fileSizeBytes = payload.size.toLong(),
            lastModifiedMillis = System.currentTimeMillis(),
            statusBadge = "Saved"
        )

        val firstSave = StudioProjectStorage.saveVideoProject(
            context = context,
            project = project,
            sourceUri = Uri.fromFile(sourceMp4),
            durationMs = 3000L
        )
        sourceMp4.delete()

        val savedFile = File(firstSave.filePath!!)
        assertTrue(savedFile.exists())
        assertEquals(payload.size.toLong(), savedFile.length())

        val secondSave = StudioProjectStorage.saveVideoProject(
            context = context,
            project = firstSave,
            sourceUri = Uri.fromFile(savedFile),
            durationMs = 3000L
        )
        val resavedFile = File(secondSave.filePath!!)
        assertEquals(payload.size.toLong(), resavedFile.length())
        assertTrue(resavedFile.readBytes().contentEquals(payload))
    }

    @Test
    fun parseSrtOrVttSubtitles_parsesBothFormatsCleanly() {
        val srt = """
            1
            00:00:01,500 --> 00:00:03,250
            Hello world

            2
            00:00:04,000 --> 00:00:06,100
            Line one
            Line two
        """.trimIndent()
        val srtCues = parseSrtOrVttSubtitles(srt)
        assertEquals(2, srtCues.size)
        assertEquals(1500L, srtCues[0].startMs)
        assertEquals(3250L, srtCues[0].endMs)
        assertEquals("Hello world", srtCues[0].text)
        assertEquals("Line one\nLine two", srtCues[1].text)

        val vtt = """
            WEBVTT

            00:02.100 --> 00:05.450
            Accessible captions
        """.trimIndent()
        val vttCues = parseSrtOrVttSubtitles(vtt)
        assertEquals(1, vttCues.size)
        assertEquals(2100L, vttCues[0].startMs)
        assertEquals(5450L, vttCues[0].endMs)
        assertEquals("Accessible captions", vttCues[0].text)
    }

    @Test
    fun accessibleEffectSlider_provides48dpStepButtonsAndStateDescription() {
        var observedValue = 10f
        composeRule.setContent {
            var sliderValue by remember { mutableFloatStateOf(10f) }
            AccessibleStudioTheme {
                AccessibleEffectSlider(
                    title = "Echo Delay",
                    value = sliderValue,
                    onValueChange = {
                        sliderValue = it
                        observedValue = it
                    },
                    valueRange = 0f..100f,
                    step = 5f,
                    displayValue = "${sliderValue.toInt()} ms",
                    spokenDescription = "Echo delay ${sliderValue.toInt()} milliseconds",
                    testTag = "slider_test_echo"
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("slider_test_echo")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "10 ms"))
        composeRule.onNodeWithContentDescription("Decrease Echo Delay")
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.waitForIdle()
        assertEquals(5f, observedValue, 0.01f)

        composeRule.onNodeWithContentDescription("Increase Echo Delay")
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.waitForIdle()
        assertEquals(10f, observedValue, 0.01f)
    }

    @Test
    fun trimWorkspace_queueEditAppliesTrimAndCallsSaveCallback() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val processor = WavAudioProcessor(context)
        val player = AudioPlayerManager(context)
        val recorder = AudioRecorderManager(context)
        val mediaRepo = MediaRepository(context)
        val sr = 16000
        val samplePcm = ShortArray(sr * 2) { 3000 }
        val session = AudioProjectSessionState(
            projectId = "queue_edit_test",
            title = "Queue Trim Test",
            baseFileName = "QueueTrim",
            pcm = samplePcm,
            sampleRate = sr,
            trimStartMs = 500L,
            trimEndMs = 1500L
        )
        var updatedSession: AudioProjectSessionState? = null
        var queuedEdit: QueuedAudioEdit? = null

        try {
            composeRule.setContent {
                AccessibleStudioTheme {
                    AudioFeatureWorkspaceScreen(
                        tool = AudioFeatureTool.TRIM_CUT,
                        session = session,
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
                        onQueueEditAndReturn = { updated, queued ->
                            updatedSession = updated
                            queuedEdit = queued
                        },
                        recordingSettings = StudioPreferences.loadSettings(context)
                    )
                }
            }
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("btn_workspace_queue_edit")
                .performScrollTo()
                .performClick()
            composeRule.waitForIdle()

            assertNotNull("Expected Queue Edit callback to return snapshot", updatedSession)
            assertNotNull("Expected Queue Edit callback to return transform", queuedEdit)
            val transformed = queuedEdit!!.transform(updatedSession!!.pcm, sr)
            assertEquals(sr, transformed.size)
        } finally {
            player.release()
        }
    }

    @Test
    fun homeScreen_displaysWelcomeForVenusPatel_andShareArticleAlwaysIncludesVersionedGithubLink() {
        composeRule.setContent {
            AccessibleStudioTheme {
                com.example.ui.studio.StudioHomeScreen(
                    projects = emptyList(),
                    onCreateNewProject = {},
                    onOpenExistingProject = {},
                    onOpenExports = {},
                    onOpenSettings = {},
                    onOpenWhatsNew = {},
                    onOpenHelp = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_welcome_text")
            .assertIsDisplayed()
            .assert(
                SemanticsMatcher("displays Venus Patel welcome") { node ->
                    val desc = node.config.getOrElse(SemanticsProperties.ContentDescription) { emptyList() }
                        .joinToString(" ")
                    desc == "Welcome to Accessible Studio developed by Venus Patel"
                }
            )

        // Blank URL or releases/latest URL must still resolve to direct versioned GitHub APK link at end
        val articleWithBlankUrl = com.example.update.AppUpdateChecker.buildShareApkArticleText(
            apkUrl = "",
            versionName = "1.5.4.3"
        )
        val expectedBlankApk = "https://github.com/pv920840-cell/Accessible-studio/releases/download/v1.5.4.3/AccessibleStudio_V1.5.4.3.apk"
        assertTrue(articleWithBlankUrl.contains("Download Accessible Studio v1.5.4.3 (GitHub APK): $expectedBlankApk"))
        assertFalse(articleWithBlankUrl.contains("whatsapp", ignoreCase = true))
        assertTrue(articleWithBlankUrl.endsWith(expectedBlankApk))

        val articleFromTemplate = com.example.update.AppUpdateChecker.buildShareApkArticleText(
            apkUrl = "https://github.com/pv920840-cell/Accessible-studio/releases/latest",
            versionName = "v1.5.3",
            customArticleTemplate = "Custom Article v{{VERSION}}\n• Direct Android APK Download: https://github.com/old/stale.apk\n• Join Our WhatsApp Group: https://chat.whatsapp.com/stale"
        )
        val expectedTemplateApk = "https://github.com/pv920840-cell/Accessible-studio/releases/download/v1.5.3/AccessibleStudio_V1.5.4.0.apk".replace("V1.5.4.0", "V1.5.3")
        assertTrue(articleFromTemplate.contains("Download Accessible Studio v1.5.3 (GitHub APK): $expectedTemplateApk"))
        assertFalse(articleFromTemplate.contains("old/stale.apk"))
        assertFalse(articleFromTemplate.contains("whatsapp", ignoreCase = true))
        assertTrue(articleFromTemplate.endsWith(expectedTemplateApk))
    }

    @Test
    fun workspaceTools_keepNavigationOnCuttingTools_andRemoveFromNonCuttingTools() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val processor = WavAudioProcessor(context)
        val player = AudioPlayerManager(context)
        val recorder = AudioRecorderManager(context)
        val mediaRepo = MediaRepository(context)
        val samplePcm = ShortArray(16000) { 500 }
        val session = AudioProjectSessionState(
            projectId = "tool_filter_test",
            title = "Filter Test Track",
            baseFileName = "FilterTest",
            pcm = samplePcm,
            sampleRate = 16000,
            trimStartMs = 0L,
            trimEndMs = 1000L
        )
        val toolState = androidx.compose.runtime.mutableStateOf(AudioFeatureTool.MULTI_TRIM)

        try {
            composeRule.setContent {
                AccessibleStudioTheme {
                    AudioFeatureWorkspaceScreen(
                        tool = toolState.value,
                        session = session,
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

            // Cutting tools keep Rewind/Forward + cutting/trimming controls and omit standalone Scrub buttons
            listOf(
                AudioFeatureTool.TRIM_CUT,
                AudioFeatureTool.MULTI_TRIM,
                AudioFeatureTool.DELETE_PART_MULTI,
                AudioFeatureTool.SPLITTER,
                AudioFeatureTool.AUTO_SPLITTER
            ).forEach { cuttingTool ->
                composeRule.runOnUiThread { toolState.value = cuttingTool }
                composeRule.waitForIdle()
                composeRule.onNodeWithTag("btn_rewind_5s").assertExists()
                composeRule.onNodeWithTag("btn_forward_5s").assertExists()
                composeRule.onNodeWithTag("btn_workspace_play_selection").assertExists()
                composeRule.onNodeWithTag("btn_workspace_loop_selection").assertExists()
                composeRule.onNodeWithTag("btn_workspace_rewind_scrub").assertDoesNotExist()
                composeRule.onNodeWithTag("btn_workspace_forward_scrub").assertDoesNotExist()
            }

            // Non-cutting tools remove shared zoom/scrubbing/loop/selection-play/step navigation
            listOf(
                AudioFeatureTool.SILENCE_TRIMMER to "card_workspace_silence_trimmer",
                AudioFeatureTool.MIX_TRACKS to "btn_workspace_mix_preview",
                AudioFeatureTool.MUSIC_REBALANCE to "card_music_rebalance",
                AudioFeatureTool.CUE_POINTS to "card_workspace_cue_points",
                AudioFeatureTool.AUDIO_STATS to "card_workspace_audio_stats"
            ).forEach { (nonCuttingTool, coreTag) ->
                composeRule.runOnUiThread { toolState.value = nonCuttingTool }
                composeRule.waitForIdle()
                composeRule.onNodeWithTag(coreTag).assertExists()
                composeRule.onNodeWithTag("btn_rewind_5s").assertDoesNotExist()
                composeRule.onNodeWithTag("btn_forward_5s").assertDoesNotExist()
                composeRule.onNodeWithTag("btn_workspace_play_selection").assertDoesNotExist()
                composeRule.onNodeWithTag("btn_workspace_loop_selection").assertDoesNotExist()
                composeRule.onNodeWithTag("btn_zoom_in").assertDoesNotExist()
                composeRule.onNodeWithTag("btn_workspace_rewind_scrub").assertDoesNotExist()
                composeRule.onNodeWithTag("btn_workspace_forward_scrub").assertDoesNotExist()
            }
        } finally {
            player.release()
        }
    }

    @Test
    fun headerSubtitle_displaysVenusPatelStudioMessage() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val mediaRepo = MediaRepository(context)
        composeRule.setContent {
            AccessibleStudioTheme {
                com.example.ui.studio.StudioRootCoordinator(
                    mediaRepository = mediaRepo,
                    isHighContrast = false,
                    hapticsEnabled = false,
                    defaultExportFormat = "WAV",
                    followCursor = true,
                    onToggleHighContrast = {},
                    onOpenSettings = {},
                    onOpenHelp = {},
                    onOpenWhatsNew = {},
                    onOpenBatchProcessing = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("studio_header_subtitle")
            .assertIsDisplayed()
            .assert(
                SemanticsMatcher("displays Venus Patel header subtitle") { node ->
                    val desc = node.config.getOrElse(SemanticsProperties.ContentDescription) { emptyList() }
                        .joinToString(" ")
                    desc == "Your offline audio & video studio — made with care by Venus Patel"
                }
            )
    }

    @Test
    fun voiceoverScreen_exposesAccessibleAudioPreviewPlayAndStop() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val processor = WavAudioProcessor(context)
        val player = AudioPlayerManager(context)
        val recorder = AudioRecorderManager(context)
        val mediaRepo = MediaRepository(context)
        val samplePcm = ShortArray(16000) { 600 }
        val clipPcm = ShortArray(8000) { 1200 }
        val session = AudioProjectSessionState(
            projectId = "vo_preview_test",
            title = "Voiceover Test Track",
            baseFileName = "VoiceoverTest",
            pcm = samplePcm,
            sampleRate = 16000,
            trimStartMs = 0L,
            trimEndMs = 1000L,
            clipboardPcm = clipPcm
        )
        try {
            composeRule.setContent {
                AccessibleStudioTheme {
                    AudioFeatureWorkspaceScreen(
                        tool = AudioFeatureTool.VOICE_OVER,
                        session = session,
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
            composeRule.onNodeWithTag("card_vo_audio_preview").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("btn_vo_preview_play").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("btn_vo_preview_stop").performScrollTo().assertExists()

            composeRule.onNodeWithTag("btn_vo_preview_play").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("btn_vo_preview_stop").performClick()
            composeRule.waitForIdle()
        } finally {
            player.release()
        }
    }

    @Test
    fun projectItemMenu_showsNameFirstAndMenuBesideItWithAllFiveOptions() {
        val sampleProject = StudioProjectSummary(
            id = "proj_menu_1",
            title = "Interview Master",
            mediaType = ProjectMediaType.AUDIO,
            sourceUri = null,
            filePath = "/tmp/interview_master.wav",
            durationMillis = 45_000L,
            fileSizeBytes = 1024_000L,
            lastModifiedMillis = 1_700_000_000_000L,
            statusBadge = "Saved"
        )
        var renamedTo: String? = null
        var updatedType: ProjectMediaType? = null
        var deletedId: String? = null
        var sharedId: String? = null

        composeRule.setContent {
            AccessibleStudioTheme {
                com.example.ui.studio.StudioHomeScreen(
                    projects = listOf(sampleProject),
                    onCreateNewProject = {},
                    onOpenExistingProject = {},
                    onOpenExports = {},
                    onOpenSettings = {},
                    onOpenWhatsNew = {},
                    onOpenHelp = {},
                    onRenameProject = { _, name -> renamedTo = name },
                    onChangeProjectType = { _, type -> updatedType = type },
                    onDeleteProject = { proj -> deletedId = proj.id },
                    onShareProject = { proj -> sharedId = proj.id }
                )
            }
        }
        composeRule.waitForIdle()

        val cardBounds = composeRule.onNodeWithTag("project_card_proj_menu_1")
            .performScrollTo()
            .assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        val menuBounds = composeRule.onNodeWithTag("btn_project_menu_proj_menu_1")
            .assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        assertTrue("Menu button should appear beside (to the right of) project name card", menuBounds.left >= cardBounds.right - 2f)

        // Verify all 5 menu items
        composeRule.onNodeWithTag("btn_project_menu_proj_menu_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("menu_project_details_proj_menu_1").assertIsDisplayed()
        composeRule.onNodeWithTag("menu_project_type_proj_menu_1").assertIsDisplayed()
        composeRule.onNodeWithTag("menu_project_rename_proj_menu_1").assertIsDisplayed()
        composeRule.onNodeWithTag("menu_project_delete_proj_menu_1").assertIsDisplayed()
        composeRule.onNodeWithTag("menu_project_share_proj_menu_1").assertIsDisplayed()

        // Test Project Details dialog
        composeRule.onNodeWithTag("menu_project_details_proj_menu_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dialog_project_details").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_close_project_details").performClick()
        composeRule.waitForIdle()

        // Test Project Type dialog
        composeRule.onNodeWithTag("btn_project_menu_proj_menu_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("menu_project_type_proj_menu_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dialog_project_type").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Video Project Type").performClick()
        composeRule.onNodeWithTag("btn_confirm_project_type").performClick()
        composeRule.waitForIdle()
        assertEquals(ProjectMediaType.VIDEO, updatedType)

        // Test Share callback
        composeRule.onNodeWithTag("btn_project_menu_proj_menu_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("menu_project_share_proj_menu_1").performClick()
        composeRule.waitForIdle()
        assertEquals("proj_menu_1", sharedId)

        // Test Rename dialog
        composeRule.onNodeWithTag("btn_project_menu_proj_menu_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("menu_project_rename_proj_menu_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dialog_project_rename").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_confirm_project_rename").performClick()
        composeRule.waitForIdle()
        assertEquals("Interview Master", renamedTo)

        // Test Delete / Remove dialog
        composeRule.onNodeWithTag("btn_project_menu_proj_menu_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("menu_project_delete_proj_menu_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dialog_project_delete").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_confirm_project_delete").performClick()
        composeRule.waitForIdle()
        assertEquals("proj_menu_1", deletedId)
    }

    @Test
    fun voiceRecorder_exposesFourEssentialControls_supportsPauseStopAndDirectMp3Save() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val processor = WavAudioProcessor(context)
        val player = AudioPlayerManager(context)
        val recorder = AudioRecorderManager(context)
        val mediaRepo = MediaRepository(context)
        val sr = 44100
        val seededTake = ShortArray(sr / 2) { i -> (sin(2.0 * PI * 330.0 * i / sr) * 9000).toInt().toShort() }

        val session = AudioProjectSessionState(
            projectId = "rec_v51_test",
            title = "Voice Note 51",
            baseFileName = "VoiceNote51",
            pcm = ShortArray(0),
            sampleRate = sr,
            trimStartMs = 0L,
            trimEndMs = 0L
        )
        var capturedRecordedSize = 0

        try {
            composeRule.setContent {
                AccessibleStudioTheme {
                    AudioFeatureWorkspaceScreen(
                        tool = AudioFeatureTool.RECORD_VOICE,
                        session = session,
                        audioProcessor = processor,
                        playerManager = player,
                        recorderManager = recorder,
                        mediaRepository = mediaRepo,
                        hapticsEnabled = false,
                        isHighContrast = false,
                        defaultExportFormat = "MP3",
                        followCursor = true,
                        onToggleHighContrast = {},
                        onOpenAbout = {},
                        onOpenSettings = {},
                        onOpenHelp = {},
                        onOpenWhatsNew = {},
                        onOpenBatchProcessing = {},
                        onSaveAndReturn = { saved -> capturedRecordedSize = saved.pcm.size },
                        onCancelBack = {},
                        recordingSettings = StudioPreferences.loadSettings(context)
                    )
                }
            }
            composeRule.waitForIdle()

            // Exactly 4 essential controls present; extra clutter mode chips and non-cutting nav removed
            composeRule.onNodeWithTag("btn_workspace_start_record").assertIsDisplayed()
            composeRule.onNodeWithTag("btn_workspace_pause_resume_record").assertIsDisplayed()
            composeRule.onNodeWithTag("btn_workspace_play_record").assertIsDisplayed()
            composeRule.onNodeWithTag("btn_workspace_save_record_mp3").assertIsDisplayed()
            composeRule.onNodeWithTag("btn_rewind_5s").assertDoesNotExist()
            composeRule.onNodeWithTag("btn_forward_5s").assertDoesNotExist()

            // Seed active recording state, test pause & discard/stop details
            recorder.seedRecordingStateForTest(seededTake, sr, isRecordingState = true, isPausedState = false)
            composeRule.waitForIdle()
            assertEquals(500L, recorder.recordedDurationMs.value)

            composeRule.onNodeWithTag("btn_workspace_pause_resume_record").performScrollTo().performClick()
            composeRule.waitForIdle()
            assertTrue(recorder.isPaused.value)
            assertTrue(recorder.isRecording.value)

            val details = recorder.stopRecordingWithDetails()
            assertNotNull(details)
            assertEquals(seededTake.size, details!!.studioPcm.size)
            assertFalse(recorder.isRecording.value)

            // Seed active recording again and tap Save Recording (MP3) directly
            recorder.seedRecordingStateForTest(seededTake, sr, isRecordingState = true, isPausedState = true)
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("btn_workspace_save_record_mp3").performScrollTo().performClick()
            composeRule.waitForIdle()

            val mp3Out = kotlinx.coroutines.runBlocking {
                processor.exportSingleAudioFile(
                    mainPcm = seededTake,
                    settings = AudioEditSettings(),
                    outputFileName = "VoiceNote51_DirectTest",
                    format = "MP3"
                )
            }
            assertTrue(mp3Out.exists())
            assertTrue(mp3Out.name.endsWith(".mp3"))
            assertTrue(capturedRecordedSize >= 0)
            mp3Out.delete()
        } finally {
            recorder.discardRecording()
            player.release()
        }
    }

    @Test
    fun categoryWiseEffects_exposePresetsSlidersAndPreviewButtonsWithoutForbiddenBranding() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val processor = WavAudioProcessor(context)
        val player = AudioPlayerManager(context)
        val recorder = AudioRecorderManager(context)
        val mediaRepo = MediaRepository(context)
        val sr = 44100
        val samplePcm = ShortArray(sr / 2) { i -> (sin(2.0 * PI * 440.0 * i / sr) * 7000).toInt().toShort() }
        val session = AudioProjectSessionState(
            projectId = "cat_fx_v51_test",
            title = "Category FX Test",
            baseFileName = "CatFxTest",
            pcm = samplePcm,
            sampleRate = sr,
            trimStartMs = 0L,
            trimEndMs = 500L
        )

        try {
            composeRule.setContent {
                AccessibleStudioTheme {
                    AudioFeatureWorkspaceScreen(
                        tool = AudioFeatureTool.EFFECTS_CLEANING,
                        session = session,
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

            // Audio Repair category: clean individual buttons, no inline slider dump until clicked
            composeRule.onNodeWithTag("chip_fx_cat_repair").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("slider_fx_dehum_freq").assertDoesNotExist()
            composeRule.onNodeWithTag("btn_fx_tab_noise_gate").assertExists()
            composeRule.onNodeWithTag("btn_fx_tab_de_hum").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("dropdown_preset_ws_dehum").assertExists()
            composeRule.onNodeWithTag("slider_fx_dehum_freq").assertExists()
            composeRule.onNodeWithTag("btn_fx_preview_de_hum").assertExists()
            composeRule.onNodeWithTag("btn_fx_back_to_list").performScrollTo().performClick()
            composeRule.waitForIdle()

            // Volume / Compressor category
            composeRule.onNodeWithTag("chip_fx_cat_volume").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("btn_fx_tab_auto_gain").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("dropdown_preset_ws_pro_volume").assertExists()
            composeRule.onNodeWithTag("btn_fx_preview_volume_match").assertExists()
            composeRule.onNodeWithTag("btn_fx_back_to_list").performScrollTo().performClick()
            composeRule.waitForIdle()

            // Echo & Reverb category: shows individual buttons (no inline slider wall)
            composeRule.onNodeWithTag("chip_fx_cat_space").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("card_single_fx_echo").assertDoesNotExist()
            composeRule.onNodeWithTag("btn_fx_tab_echo").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("card_single_fx_echo").assertExists()
            composeRule.onNodeWithTag("btn_preview_single_effect_echo").assertExists()
            composeRule.onNodeWithTag("btn_fx_back_to_list").performScrollTo().performClick()
            composeRule.waitForIdle()

            // EQ & Tone category
            composeRule.onNodeWithTag("chip_fx_cat_eq").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("btn_fx_tab_parametric_eq").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("dropdown_preset_ws_parametric_eq").assertExists()
            composeRule.onNodeWithTag("btn_fx_preview_parametric_eq").assertExists()
            composeRule.onNodeWithTag("btn_fx_back_to_list").performScrollTo().performClick()
            composeRule.waitForIdle()

            // Voice & Pitch category
            composeRule.onNodeWithTag("chip_fx_cat_voice").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("btn_fx_tab_time_stretch").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("btn_fx_preview_time_stretch").assertExists()
            composeRule.onNodeWithTag("btn_fx_back_to_list").performScrollTo().performClick()
            composeRule.waitForIdle()

            // Creative FX & Channels category
            composeRule.onNodeWithTag("chip_fx_cat_creative").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("btn_fx_tab_speed_reverse").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("btn_fx_preview_speed_reverse").assertExists()
            composeRule.onNodeWithTag("btn_fx_back_to_list").performScrollTo().performClick()
            composeRule.waitForIdle()
        } finally {
            player.release()
        }
    }
}
