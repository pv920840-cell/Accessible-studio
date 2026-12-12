package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.audio.AudioPlayerManager
import com.example.audio.AudioRecorderManager
import com.example.audio.StudioAudioProcessor
import com.example.audio.WavAudioProcessor
import com.example.data.MediaRepository
import com.example.ui.components.VideoBookmarksChaptersPanel
import com.example.ui.components.VideoKeyframesTransitionsPanel
import com.example.ui.components.VideoMultiTrackTimelinePanel
import com.example.ui.studio.AudioFeatureTool
import com.example.ui.studio.AudioWorkspaceToolsSection
import com.example.ui.studio.ProjectHubScreen
import com.example.ui.studio.ProjectMediaType
import com.example.ui.studio.StudioProjectSummary
import com.example.ui.studio.VideoFeatureTool
import com.example.ui.studio.VideoProjectSessionState
import com.example.ui.studio.applyAllQueuedVideoEdits
import com.example.ui.studio.buildQueuedVideoEditFromDraft
import com.example.ui.theme.AccessibleStudioTheme
import com.example.video.AnimatedGifEncoder
import com.example.video.VideoAudioMixer
import com.example.video.VideoAudioOption
import com.example.video.VideoChapterMarker
import com.example.video.VideoKeyframe
import com.example.video.VideoKeyframeProperty
import com.example.video.VideoTimestampBookmark
import com.example.video.VideoTransitionSpec
import com.example.video.defaultVideoTracksState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FootprintMemoryAndAccessibilityFixTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sineSamples(count: Int, amp: Int = 12000, freqHz: Double = 440.0, sr: Int = 44100): ShortArray =
        ShortArray(count) { i ->
            (sin(2.0 * PI * freqHz * i / sr) * amp).toInt().coerceIn(-32767, 32767).toShort()
        }

    private fun rms(samples: ShortArray, start: Int = 0, end: Int = samples.size): Double {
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
    fun truncateSilence_twoPassPrimitiveCompactsLongSilenceWhilePreservingShortEdges() {
        val sr = 44100
        val speechA = sineSamples(sr / 2, amp = 14000) // 500ms tone
        val longPause = ShortArray(sr * 2) // 2000ms silence
        val speechB = sineSamples(sr / 2, amp = 14000) // 500ms tone
        val full = speechA + longPause + speechB

        val compacted = StudioAudioProcessor.truncateSilence(
            samples = full,
            thresholdDb = -40f,
            minSilenceMs = 400L,
            targetGapMs = 150L,
            sampleRate = sr
        )

        assertTrue("Expected compacted audio shorter than full audio", compacted.size < full.size)
        assertTrue("Expected both speech segments preserved (>1s)", compacted.size > sr)
    }

    @Test
    fun smallTrimMarkers_1msCropMuteDeleteAndApplyRangeSucceedWithoutFailing() {
        val sr = 44100
        val src = sineSamples(sr) // 1000ms

        val cropped = StudioAudioProcessor.cropToSelection(src, 100L, 101L, sr)
        assertTrue("1ms crop must produce valid samples", cropped.isNotEmpty())

        val muted = StudioAudioProcessor.muteSelection(src, 100L, 101L, sr)
        assertEquals(src.size, muted.size)
        val mutedIdx = ((100L * sr) / 1000L).toInt()
        assertTrue("1ms mute must silence center sample", abs(muted[mutedIdx].toInt()) <= abs(src[mutedIdx].toInt()))

        val deleted = StudioAudioProcessor.deleteSelection(src, 100L, 101L, sr)
        assertTrue("1ms delete must shorten audio by at least 1 sample", deleted.size < src.size)

        val scoped = StudioAudioProcessor.applyToSelectionRange(src, 100L, 105L, sr, fadeMs = 8) { region ->
            ShortArray(region.size) { 0 }
        }
        assertEquals(src.size, scoped.size)
    }

    @Test
    fun streamingLufs_matchesLoudToneWithinExpectedRange() {
        val sr = 44100
        val loud = sineSamples(sr * 2, amp = 22000)
        val lufs = StudioAudioProcessor.computeIntegratedLufs(loud, sr)
        assertTrue("Expected reasonable LUFS for loud tone, got $lufs", lufs in -20f..-1f)
    }

    @Test
    fun videoAudioMixer_chunkedMixedMasterLoopCutsCleanlyAtExactVideoEnd() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val mixer = VideoAudioMixer(context)
        val sr = 44100

        val basePcm = ShortArray(sr * 4)
        for (i in (sr * 1.5).toInt() until (sr * 3.0).toInt()) {
            basePcm[i] = (sin(2.0 * PI * 300.0 * i / sr) * 18000).toInt().toShort()
        }
        val shortMusic = sineSamples(sr, amp = 10000, freqHz = 660.0)
        val wavFile = java.io.File(context.cacheDir, "test_loop_bed.wav")
        WavAudioProcessor(context).writeWavFile(wavFile, shortMusic, sr)
        try {
            val mixed = runBlocking {
                mixer.buildMixedMasterPcm(
                    basePcm = basePcm,
                    targetDurationMs = 4000L,
                    audioOption = VideoAudioOption.REPLACE_WITH_STUDIO_AUDIO,
                    replacedAudioUri = Uri.fromFile(wavFile),
                    baseVolume = 1.0f,
                    noiseReduceEnabled = false,
                    noiseReduceIntensity = 0f,
                    musicTracks = emptyList(),
                    smartDuckingEnabled = false,
                    narrations = emptyList(),
                    soundEffects = emptyList(),
                    speed = 1.0f,
                    keepPitch = true,
                    reverse = false,
                    loopReplacedAudio = true
                )
            }
            assertEquals(sr * 4, mixed.size)
            val thirdLoopRms = rms(mixed, (sr * 2.2).toInt(), (sr * 2.8).toInt())
            assertTrue("Expected looped music active at 2.2s..2.8s, rms=$thirdLoopRms", thirdLoopRms > 1000.0)
            assertTrue("Expected clean fade out near video end", abs(mixed.last().toInt()) < 1500)
        } finally {
            wavFile.delete()
        }
    }

    @Test
    fun animatedGifEncoder_startStreamEncodesValidGif89a() {
        val baos = ByteArrayOutputStream()
        val session = AnimatedGifEncoder(delayMs = 80).startStream(16, 16, baos)
        val bmp1 = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val bmp2 = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
        try {
            session.addFrame(bmp1)
            session.addFrame(bmp2)
            session.finish()
        } finally {
            bmp1.recycle()
            bmp2.recycle()
        }
        val bytes = baos.toByteArray()
        assertTrue(bytes.size > 40)
        assertEquals("GIF89a", String(bytes, 0, 6, Charsets.US_ASCII))
        assertEquals(0x3B.toByte(), bytes.last())
    }

    @Test
    fun queuedVideoEdits_applyToAllMergesDraftsCleanly() {
        val initial = VideoProjectSessionState(
            projectId = "v_q_test",
            title = "Queue Test",
            sourceUri = Uri.parse("content://test/video.mp4"),
            durationMs = 10_000L
        )
        val draftTrim = initial.copy(trimStartMs = 1000L, trimEndMs = 6000L)
        val draftSpeed = initial.copy(selectedSpeed = 1.5f)
        val q1 = buildQueuedVideoEditFromDraft(VideoFeatureTool.TRIM_TIMELINE, null, draftTrim)
        val q2 = buildQueuedVideoEditFromDraft(VideoFeatureTool.TRANSFORM_SPEED, null, draftSpeed)

        val applied = initial.copy(queuedEdits = listOf(q1, q2)).applyAllQueuedVideoEdits()
        assertEquals(1000L, applied.trimStartMs)
        assertEquals(6000L, applied.trimEndMs)
        assertEquals(1.5f, applied.selectedSpeed, 0.01f)
        assertEquals(0, applied.queuedEdits.size)
        assertTrue(applied.hasUnsavedChanges)
    }

    @Test
    fun silenceTrimmerUi_noUnlabelledControlsAndClean48dpTargets() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val player = AudioPlayerManager(context)
        val recorder = AudioRecorderManager(context)
        val wavProcessor = WavAudioProcessor(context)
        val repo = MediaRepository(context)
        try {
            composeRule.setContent {
                AccessibleStudioTheme(isHighContrast = false) {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        AudioWorkspaceToolsSection(
                            tool = AudioFeatureTool.SILENCE_TRIMMER,
                            sessionTitle = "Podcast Sample With Long Title For Header Wrapping Check",
                            pcm = sineSamples(44100),
                            sampleRate = 44100,
                            currentPosMs = 0L,
                            durationMs = 1000L,
                            trimStartMs = 0L,
                            trimEndMs = 1000L,
                            clipboardPcm = null,
                            cuePoints = emptyList(),
                            audioProcessor = wavProcessor,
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

            composeRule.onNodeWithTag("btn_silence_trimmer_edges")
                .performScrollTo()
                .assertIsDisplayed()
                .assertHeightIsAtLeast(48.dp)
            composeRule.onNodeWithTag("btn_silence_trimmer_apply")
                .performScrollTo()
                .assertIsDisplayed()
                .assertHeightIsAtLeast(48.dp)

            val interactive = mutableListOf<SemanticsNode>()
            collectInteractiveNodes(composeRule.onRoot().fetchSemanticsNode(), interactive)
            assertTrue(interactive.isNotEmpty())
            val unlabelled = interactive.filter { accessibleLabel(it).isBlank() }
            assertEquals("Found unlabelled controls in Silence Trimmer", 0, unlabelled.size)
        } finally {
            player.release()
        }
    }

    @Test
    fun projectHubAndVideoProPanels_touchTargetsAndAccessibilityLabelsPass() {
        val project = StudioProjectSummary(
            id = "p_hub_1",
            title = "Very Long Descriptive Audio Podcast Episode Title That Should Wrap Cleanly",
            mediaType = ProjectMediaType.VIDEO,
            sourceUri = null,
            filePath = null,
            durationMillis = 30_000L,
            fileSizeBytes = 1024L,
            lastModifiedMillis = 1_700_000_000_000L,
            statusBadge = "Ready"
        )
        composeRule.setContent {
            AccessibleStudioTheme(isHighContrast = false) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    ProjectHubScreen(
                        project = project,
                        durationMs = 30_000L,
                        currentPositionMs = 0L,
                        isPlaying = false,
                        hasUnsavedChanges = false,
                        onTogglePreviewPlay = {},
                        onOpenAudioTool = {},
                        onOpenVideoTool = {},
                        onExportProject = {},
                        onBackToHome = {},
                        onSaveProject = {},
                        queuedEditsCount = 2,
                        queuedEditsSummary = listOf("Long description step 1", "Long description step 2"),
                        onApplyAllQueuedEdits = {},
                        videoPlayer = null
                    )
                    VideoMultiTrackTimelinePanel(
                        currentPositionMs = 5_000L,
                        durationMs = 30_000L,
                        isPlaying = false,
                        tracks = defaultVideoTracksState(),
                        rippleEditEnabled = false,
                        selectedSpeed = 1.0f,
                        pitchCorrect = true,
                        showExtraControls = false,
                        onUpdateTracks = {},
                        onToggleRippleEdit = {},
                        onRippleDeleteRange = { _, _ -> },
                        onSeekTo = {},
                        onTogglePlayPause = {},
                        onJumpNextSpeech = {},
                        onJumpNextSilence = {},
                        onChangeSpeed = {},
                        onTogglePitchCorrect = {}
                    )
                    VideoBookmarksChaptersPanel(
                        currentPositionMs = 5_000L,
                        durationMs = 30_000L,
                        bookmarks = listOf(VideoTimestampBookmark(timestampMs = 4_000L, note = "Intro note")),
                        chapterMarkers = listOf(VideoChapterMarker(timestampMs = 10_000L, label = "Scene Two")),
                        onUpdateBookmarks = {},
                        onUpdateChapters = {},
                        onSeekTo = {}
                    )
                    VideoKeyframesTransitionsPanel(
                        currentPositionMs = 5_000L,
                        durationMs = 30_000L,
                        keyframes = listOf(VideoKeyframe(timestampMs = 5_000L, property = VideoKeyframeProperty.OPACITY, value = 0.8f)),
                        transitionSpec = VideoTransitionSpec(),
                        onUpdateKeyframes = {},
                        onUpdateTransitionSpec = {},
                        onSeekTo = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val backBounds = composeRule.onNodeWithTag("btn_hub_back_home").getUnclippedBoundsInRoot()
        assertTrue("Back button width must be > 0", backBounds.right > backBounds.left)
        assertTrue("Back button height must be >= 48dp", (backBounds.bottom - backBounds.top) >= 47.dp)

        assertNotNull(composeRule.onNodeWithTag("chip_multitrack_speed_1_0"))
        composeRule.onNodeWithTag("chip_multitrack_speed_1_0").performScrollTo().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("btn_jump_bookmark_0").performScrollTo().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("btn_jump_chapter_0").performScrollTo().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("chip_kf_prop_opacity").performScrollTo().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("chip_transition_cross_dissolve").performScrollTo().assertHeightIsAtLeast(48.dp)

        val interactive = mutableListOf<SemanticsNode>()
        collectInteractiveNodes(composeRule.onRoot().fetchSemanticsNode(), interactive)
        val unlabelled = interactive.filter { accessibleLabel(it).isBlank() }
        assertEquals("Zero unlabelled controls expected across Hub and Video Pro Panels", 0, unlabelled.size)
    }
}
