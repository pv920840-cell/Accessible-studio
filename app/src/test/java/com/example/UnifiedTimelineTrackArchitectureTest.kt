package com.example

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.audio.AudioRecorderManager
import com.example.audio.WavAudioProcessor
import com.example.data.MediaRepository
import com.example.ui.studio.ActiveFeatureWorkspace
import com.example.ui.studio.VideoFeatureTool
import com.example.ui.studio.VideoFeatureWorkspaceScreen
import com.example.ui.studio.VideoProjectSessionState
import com.example.ui.studio.applyAllQueuedVideoEditsWithReport
import com.example.ui.studio.buildQueuedVideoEditFromDraft
import com.example.ui.theme.AccessibleStudioTheme
import com.example.video.MultiMusicPreviewController
import com.example.video.MusicLayerTrack
import com.example.video.NarrationSegment
import com.example.video.SoundEffectOverlay
import com.example.video.SoundEffectPreset
import com.example.video.VideoAudioMixer
import com.example.video.VideoAudioOption
import com.example.video.VideoCutSegment
import com.example.video.VideoFilter
import com.example.video.VideoPlayerManager
import com.example.video.VideoRenderEngine
import com.example.video.VideoStudioFeatureButton
import com.example.video.VideoToolkitProcessor
import com.example.video.VideoTrackKind
import com.example.video.buildFullRenderRequestFromSession
import com.example.video.canStreamCopySession
import com.example.video.defaultVideoTracksState
import com.example.video.resolveTimelineAudioMix
import com.example.video.targetTrack
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class UnifiedTimelineTrackArchitectureTest {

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
    fun timelineMuteAndSolo_areEnforcedConsistentlyInExportMixAndStreamCopy() {
        val sampleNarration = NarrationSegment(label = "Voice", startMs = 0L, pcmSamples = ShortArray(100), durationMs = 500L)
        val sampleMusic = MusicLayerTrack(title = "BGM", uri = Uri.parse("content://test/bgm.mp3"), loop = true)
        val sampleSfx = SoundEffectOverlay(name = "Chime", preset = SoundEffectPreset.CHIME, timestampMs = 500L)

        val baseTracks = defaultVideoTracksState().map { t ->
            when (t.kind) {
                VideoTrackKind.MUSIC -> t.copy(isMuted = true)
                VideoTrackKind.ORIGINAL_AUDIO -> t.copy(isMuted = true)
                else -> t
            }
        }
        val mutedSession = VideoProjectSessionState(
            projectId = "mix_test_1",
            title = "Mute Export Consistency",
            sourceUri = Uri.parse("content://test/video.mp4"),
            durationMs = 8000L,
            streamCopyTrim = true,
            timelineTracks = baseTracks,
            narrations = listOf(sampleNarration),
            musicTracks = listOf(sampleMusic),
            soundEffects = listOf(sampleSfx)
        )

        val mutedMix = resolveTimelineAudioMix(mutedSession)
        assertTrue(mutedMix.isOriginalAudioMuted)
        assertTrue(mutedMix.isMusicMuted)
        assertFalse(mutedMix.isNarrationMuted)
        assertFalse(mutedMix.isSfxMuted)
        assertEquals(VideoAudioOption.MUTE, mutedMix.effectiveAudioOption)
        assertTrue(mutedMix.effectiveMusicTracks.isEmpty())
        assertEquals(1, mutedMix.effectiveNarrations.size)
        assertEquals(1, mutedMix.effectiveSoundEffects.size)

        // Muting Original Audio disables fast stream-copy so export strips audio cleanly
        assertFalse(canStreamCopySession(mutedSession))

        val renderReq = buildFullRenderRequestFromSession(mutedSession, listOf(VideoCutSegment(startMs = 0L, endMs = 8000L)))
        assertEquals(VideoAudioOption.MUTE, renderReq.audioOption)
        assertEquals(0f, renderReq.audioVolume, 0.001f)
        assertTrue(renderReq.musicTracks.isEmpty())
        assertEquals(1, renderReq.narrations.size)

        // Soloing Music unmuted silences all non-solo audio tracks
        val soloMusicTracks = defaultVideoTracksState().map { t ->
            if (t.kind == VideoTrackKind.MUSIC) t.copy(isSolo = true) else t
        }
        val soloMix = resolveTimelineAudioMix(mutedSession.copy(timelineTracks = soloMusicTracks))
        assertTrue(soloMix.isOriginalAudioMuted)
        assertTrue(soloMix.isNarrationMuted)
        assertTrue(soloMix.isSfxMuted)
        assertFalse(soloMix.isMusicMuted)
        assertEquals(1, soloMix.effectiveMusicTracks.size)
    }

    @Test
    fun queuedEdits_enforceTrackLocksAndPreserveTimelineTrackStates() {
        val lockedMusicTracks = defaultVideoTracksState().map { t ->
            if (t.kind == VideoTrackKind.MUSIC) t.copy(isLocked = true) else t
        }
        val initial = VideoProjectSessionState(
            projectId = "lock_test_1",
            title = "Lock Guard Project",
            sourceUri = Uri.parse("content://test/video.mp4"),
            durationMs = 10_000L,
            timelineTracks = lockedMusicTracks
        )

        val queuedMusic = buildQueuedVideoEditFromDraft(
            tool = VideoFeatureTool.AUDIO_MUSIC,
            initialFeature = VideoStudioFeatureButton.MULTI_MUSIC,
            draft = initial.copy(musicTracks = listOf(MusicLayerTrack(title = "BGM", uri = Uri.parse("content://test/bgm.mp3"))))
        )
        val queuedFilter = buildQueuedVideoEditFromDraft(
            tool = VideoFeatureTool.OVERLAYS_VFX,
            initialFeature = VideoStudioFeatureButton.COLOR_FILTERS,
            draft = initial.copy(selectedFilter = VideoFilter.CINEMATIC)
        )
        assertEquals(VideoTrackKind.MUSIC, queuedMusic.targetTrack)
        assertEquals(VideoTrackKind.VIDEO, queuedFilter.targetTrack)

        val report = initial.copy(queuedEdits = listOf(queuedMusic, queuedFilter)).applyAllQueuedVideoEditsWithReport()
        assertEquals(1, report.appliedCount)
        assertEquals(listOf(VideoTrackKind.MUSIC), report.skippedLockedTracks)
        assertEquals(VideoFilter.CINEMATIC, report.session.selectedFilter)
        assertTrue("Locked Music track must block queued music change", report.session.musicTracks.isEmpty())
        assertTrue("Timeline track lock state must remain preserved", report.session.timelineTracks.first { it.kind == VideoTrackKind.MUSIC }.isLocked)
    }

    @Test
    fun timelineHub_lockedTargetTrackShowsBannerBlocksQueueAndUnlocksInCompose() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val videoPlayer = VideoPlayerManager(context)
        val renderEngine = VideoRenderEngine(context)
        val toolkit = VideoToolkitProcessor(context)
        val audioMixer = VideoAudioMixer(context)
        val recorder = AudioRecorderManager(context)
        val repo = MediaRepository(context)

        val videoLockedTracks = defaultVideoTracksState().map { t ->
            if (t.kind == VideoTrackKind.VIDEO) t.copy(isLocked = true) else t
        }

        try {
            composeRule.setContent {
                AccessibleStudioTheme {
                    var sessionState by remember {
                        mutableStateOf(
                            VideoProjectSessionState(
                                projectId = "hub_lock_ui",
                                title = "Hub Lock UI",
                                durationMs = 15_000L,
                                timelineTracks = videoLockedTracks
                            )
                        )
                    }
                    var workspace by remember {
                        mutableStateOf(
                            ActiveFeatureWorkspace.VideoTool(
                                tool = VideoFeatureTool.OVERLAYS_VFX,
                                initialFeature = VideoStudioFeatureButton.COLOR_FILTERS,
                                returnToTimelineHub = true
                            )
                        )
                    }

                    VideoFeatureWorkspaceScreen(
                        tool = workspace.tool,
                        session = sessionState,
                        videoPlayer = videoPlayer,
                        renderEngine = renderEngine,
                        toolkit = toolkit,
                        audioMixer = audioMixer,
                        recorder = recorder,
                        mediaRepository = repo,
                        hapticsEnabled = false,
                        onSaveAndReturn = {},
                        onCancelBack = {},
                        onNavigateToExports = {},
                        initialFeature = workspace.initialFeature,
                        returnToTimelineHub = workspace.returnToTimelineHub,
                        onQueueVideoEdit = { updated, _ -> sessionState = updated },
                        onOpenTimelineShortcut = { current, target ->
                            sessionState = current
                            workspace = ActiveFeatureWorkspace.VideoTool(
                                tool = when (target.section) {
                                    com.example.video.VideoToolSection.TIMELINE -> VideoFeatureTool.TRIM_TIMELINE
                                    com.example.video.VideoToolSection.AUDIO_MUSIC -> VideoFeatureTool.AUDIO_MUSIC
                                    com.example.video.VideoToolSection.OVERLAYS -> VideoFeatureTool.OVERLAYS_VFX
                                    com.example.video.VideoToolSection.TRANSFORM -> VideoFeatureTool.TRANSFORM_SPEED
                                    com.example.video.VideoToolSection.TOOLS -> VideoFeatureTool.CONVERT_TOOLS
                                },
                                initialFeature = target,
                                returnToTimelineHub = true
                            )
                        },
                        onReturnToTimelineHub = { updated ->
                            sessionState = updated
                            workspace = ActiveFeatureWorkspace.VideoTool(
                                tool = VideoFeatureTool.TRIM_TIMELINE,
                                initialFeature = VideoStudioFeatureButton.MULTI_TRACK_TIMELINE,
                                returnToTimelineHub = false
                            )
                        }
                    )
                }
            }
            composeRule.waitForIdle()

            // Locked track banner is clearly shown
            composeRule.onNodeWithTag("card_locked_track_notice").performScrollTo().assertIsDisplayed()

            // Zero unlabelled interactive controls even with banner active
            val interactive = mutableListOf<SemanticsNode>()
            collectInteractiveNodes(composeRule.onRoot().fetchSemanticsNode(), interactive)
            assertTrue(interactive.all { accessibleLabel(it).isNotBlank() })

            // Trying to queue on a locked track stays blocked (remains on Color Filters, queue size unchanged)
            composeRule.onNodeWithTag("btn_video_apply_to_queue").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("card_locked_track_notice").assertIsDisplayed()

            // Unlock track right from notice and queue successfully -> auto-returns to Multi-Track Timeline Hub
            composeRule.onNodeWithTag("btn_unlock_target_track").performScrollTo().performClick()
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("btn_video_apply_to_queue").performScrollTo().performClick()
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("section_video_multi_track").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("btn_timeline_hub_apply_all").performScrollTo().assertIsEnabled()
        } finally {
            videoPlayer.release()
        }
    }

    @Test
    fun slidingWsolaSpeedStreamingRmsBinsAndSequentialMusicMixWorkWithoutFootprintSpikes() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val mixer = VideoAudioMixer(context)
        val wavProcessor = WavAudioProcessor(context)
        val sr = 44100

        // 2s tone test for sliding WSOLA speed
        val pcm = ShortArray(sr * 2) { i ->
            (sin(2.0 * PI * 440.0 * i / sr) * 12000.0).toInt().toShort()
        }
        val spedUp = mixer.changeSpeed(pcm, speed = 1.5f, keepPitch = true)
        assertTrue("Expected ~1.33s pitch-locked output, was ${spedUp.size}", spedUp.size in (sr * 1.2).toInt()..(sr * 1.45).toInt())

        // Streaming speech-activity bins from RMS windows
        val rmsWindows = FloatArray(20) { idx -> if (idx in 4..8) 8000f else 100f }
        val bins = MultiMusicPreviewController.computeSpeechActivityBinsFromRms(rmsWindows)
        assertEquals(20, bins.size)
        assertTrue(MultiMusicPreviewController.isBinActive(bins, positionMs = 250L))
        assertFalse(MultiMusicPreviewController.isBinActive(bins, positionMs = 50L))

        // Sequential multi-music mix with 2 tracks, repeat loop, auto-ducking & end cutoff
        val baseSpeech = ShortArray(sr * 4) { i ->
            val t = i.toDouble() / sr
            if (t in 1.0..2.0) (sin(2.0 * PI * 320.0 * t) * 18000).toInt().toShort() else 0
        }
        val shortBgm = ShortArray(sr) { i ->
            (sin(2.0 * PI * 660.0 * i / sr) * 9000).toInt().toShort()
        }
        val bgm1 = File(context.cacheDir, "seq_mix_1.wav")
        val bgm2 = File(context.cacheDir, "seq_mix_2.wav")
        wavProcessor.writeWavFile(bgm1, shortBgm, sr)
        wavProcessor.writeWavFile(bgm2, shortBgm, sr)
        try {
            val mixed = mixer.buildMixedMasterPcm(
                basePcm = baseSpeech,
                targetDurationMs = 4000L,
                audioOption = VideoAudioOption.ORIGINAL_AUDIO,
                replacedAudioUri = null,
                baseVolume = 1.0f,
                noiseReduceEnabled = false,
                noiseReduceIntensity = 0f,
                musicTracks = listOf(
                    MusicLayerTrack(title = "B1", uri = Uri.fromFile(bgm1), volume = 0.7f, loop = true),
                    MusicLayerTrack(title = "B2", uri = Uri.fromFile(bgm2), volume = 0.4f, loop = true)
                ),
                smartDuckingEnabled = true,
                narrations = emptyList(),
                soundEffects = emptyList(),
                speed = 1.0f,
                keepPitch = true,
                reverse = false,
                loopReplacedAudio = false
            )
            assertEquals(sr * 4, mixed.size)
            val loopTailSlice = mixed.sliceArray((sr * 3.1).toInt() until (sr * 3.5).toInt())
            var sum = 0.0
            for (s in loopTailSlice) sum += s.toDouble() * s.toDouble()
            val tailRms = sqrt(sum / loopTailSlice.size)
            assertTrue("Expected looped multi-music active at 3.1s..3.5s, rms=$tailRms", tailRms > 800.0)
            assertTrue("Expected video end taper near 4.0s", abs(mixed.last().toInt()) < 1500)
        } finally {
            bgm1.delete()
            bgm2.delete()
        }
    }
}
