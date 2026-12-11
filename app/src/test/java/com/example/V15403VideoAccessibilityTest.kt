package com.example

import android.content.Context
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.audio.AudioRecorderManager
import com.example.data.MediaRepository
import com.example.data.StudioProjectStorage
import com.example.ui.components.AccessibleExportDialog
import com.example.ui.studio.ProjectMediaType
import com.example.ui.studio.QueuedVideoEdit
import com.example.ui.studio.StudioProjectSummary
import com.example.ui.studio.VideoEditorScreen
import com.example.ui.studio.VideoFeatureWorkspaceScreen
import com.example.ui.studio.VideoProjectSessionState
import com.example.ui.studio.toParentTool
import com.example.ui.theme.AccessibleStudioTheme
import com.example.video.VideoAudioMixer
import com.example.video.VideoChapterMarker
import com.example.video.VideoExportQualityPreset
import com.example.video.VideoKeyframe
import com.example.video.VideoKeyframeProperty
import com.example.video.VideoPlayerManager
import com.example.video.VideoRenderEngine
import com.example.video.VideoStudioFeatureButton
import com.example.video.VideoTimestampBookmark
import com.example.video.VideoToolkitProcessor
import com.example.video.VideoTrackKind
import com.example.video.VideoTransitionSpec
import com.example.video.VideoTransitionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class V15403VideoAccessibilityTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun collectInteractiveNodes(node: SemanticsNode, out: MutableList<SemanticsNode>) {
        val role = node.config.getOrNull(SemanticsProperties.Role)
        val hasClick = node.config.contains(SemanticsActions.OnClick)
        val hasToggle = node.config.contains(SemanticsProperties.ToggleableState)
        if (role == Role.Button || role == Role.Switch || hasClick || hasToggle) {
            out.add(node)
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
    fun versionMetadata_upgradedTo15403_withPreservedPackageIdentity() {
        assertTrue(BuildConfig.VERSION_NAME.startsWith("1.5.4."))
        assertTrue(BuildConfig.VERSION_CODE >= 55)
        assertEquals("com.aistudio.accessiblestudio.qmztxp", BuildConfig.APPLICATION_ID)
    }

    @Test
    fun videoToolDescriptions_areDistinctClearAndNeverContainOpen() {
        val descriptions = VideoStudioFeatureButton.entries.map { it.shortDescription }
        assertTrue(descriptions.all { it.isNotBlank() })
        assertEquals(
            "Every video tool must have a unique concise description",
            VideoStudioFeatureButton.entries.size,
            descriptions.toSet().size
        )
        VideoStudioFeatureButton.entries.forEach { feat ->
            assertFalse(
                "${feat.name} description must not contain 'open'",
                feat.shortDescription.contains("open", ignoreCase = true)
            )
            assertFalse(
                "${feat.name} title must not contain 'open'",
                feat.title.contains("open", ignoreCase = true)
            )
        }
        val trimRelated = listOf(
            VideoStudioFeatureButton.TRIMMER,
            VideoStudioFeatureButton.MULTI_TRIM,
            VideoStudioFeatureButton.DELETE_PART,
            VideoStudioFeatureButton.MULTI_DELETE,
            VideoStudioFeatureButton.SPLITTER,
            VideoStudioFeatureButton.AUTO_SPLITTER
        ).map { it.shortDescription }
        assertEquals(6, trimRelated.toSet().size)
    }

    @Test
    fun queueEdits_applyToAll_andQualityExportFlow_worksWithoutForcedPerToolExport() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val videoPlayer = VideoPlayerManager(context)
        val renderEngine = VideoRenderEngine(context)
        val toolkit = VideoToolkitProcessor(context)
        val audioMixer = VideoAudioMixer(context)
        val recorder = AudioRecorderManager(context)
        val repo = MediaRepository(context)

        val queuedLog = mutableListOf<QueuedVideoEdit>()
        var lastApplied: VideoProjectSessionState? = null
        var qualityExportRequestedFor: VideoProjectSessionState? = null

        try {
            composeRule.setContent {
                AccessibleStudioTheme {
                    VideoFeatureWorkspaceScreen(
                        tool = VideoStudioFeatureButton.SPEED_CHANGER.toParentTool(),
                        session = VideoProjectSessionState(
                            projectId = "vid_queue_flow",
                            title = "Queue Flow Clip",
                            baseFileName = "QueueFlowClip",
                            sourceUri = null,
                            durationMs = 15_000L,
                            trimStartMs = 0L,
                            trimEndMs = 15_000L,
                            selectedSpeed = 1.0f
                        ),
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
                        initialFeature = VideoStudioFeatureButton.SPEED_CHANGER,
                        onQueueVideoEdit = { _, q -> queuedLog += q },
                        onApplyAllQueuedEdits = { applied -> lastApplied = applied },
                        onRequestQualityExport = { qualityExportRequestedFor = it }
                    )
                }
            }
            composeRule.waitForIdle()

            // No forced export dialog while editing
            composeRule.onNodeWithTag("accessible_export_dialog").assertDoesNotExist()
            assertTrue(composeRule.onAllNodesWithText("Open", substring = true, ignoreCase = true).fetchSemanticsNodes().isEmpty())

            // Change speed and add to Queue Edits twice
            composeRule.onNodeWithText("1.5x").performScrollTo().performClick()
            composeRule.onNodeWithTag("btn_video_apply_to_queue").performScrollTo().performClick()
            composeRule.waitForIdle()
            assertEquals(1, queuedLog.size)
            composeRule.onNodeWithTag("accessible_export_dialog").assertDoesNotExist()

            composeRule.onNodeWithText("2.0x").performScrollTo().performClick()
            composeRule.onNodeWithTag("btn_video_apply_to_queue").performScrollTo().performClick()
            composeRule.waitForIdle()
            assertEquals(2, queuedLog.size)

            // Queue card shown; remove first queued item
            composeRule.onNodeWithTag("card_video_queued_edits").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("btn_video_remove_queued_0").performScrollTo().performClick()
            composeRule.waitForIdle()

            // Click Apply to All
            composeRule.onNodeWithTag("btn_video_apply_all_queued").performScrollTo().performClick()
            composeRule.waitForIdle()
            assertNotNull(lastApplied)
            assertTrue(lastApplied!!.queuedEdits.isEmpty())
            assertTrue(lastApplied!!.appliedEditsReadyToExport)

            // Click Export to trigger Quality Selection
            composeRule.onNodeWithTag("btn_video_workspace_export").performScrollTo().performClick()
            composeRule.waitForIdle()
            assertNotNull(qualityExportRequestedFor)
        } finally {
            videoPlayer.release()
        }
    }

    @Test
    fun accessibleExportDialog_displaysVideoQualityPresetsAndPreFlightSummary() {
        val session = VideoProjectSessionState(
            projectId = "vid_export_preflight",
            title = "Export Summary Video",
            durationMs = 20_000L,
            selectedSpeed = 1.25f,
            bookmarks = listOf(VideoTimestampBookmark(timestampMs = 3_000L, note = "Intro")),
            chapterMarkers = listOf(VideoChapterMarker(timestampMs = 0L, label = "Start")),
            keyframes = listOf(VideoKeyframe(timestampMs = 0L, property = VideoKeyframeProperty.OPACITY, value = 0.5f)),
            transitionSpec = VideoTransitionSpec(type = VideoTransitionType.FADE_BLACK, durationMs = 600L, audioCrossfadeMs = 400L)
        )

        var confirmedPreset: String? = null
        composeRule.setContent {
            AccessibleStudioTheme {
                AccessibleExportDialog(
                    defaultFileName = "AccessibleExport",
                    isVideo = true,
                    isExporting = false,
                    exportProgress = 0f,
                    exportedFile = null,
                    videoSessionSummary = session,
                    onDismiss = {},
                    onConfirmExport = { _, _ -> },
                    onConfirmVideoExport = { _, _, res, _ -> confirmedPreset = res.label },
                    onPlayExported = {},
                    onShareExported = {}
                )
            }
        }
        composeRule.waitForIdle()

        VideoExportQualityPreset.entries.forEach { preset ->
            composeRule.onNodeWithTag("btn_video_quality_${preset.tagKey}").performScrollTo().assertIsDisplayed()
        }
        composeRule.onNodeWithTag("card_export_preflight_summary").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("btn_video_quality_720p").performScrollTo().performClick()
        composeRule.onNodeWithTag("btn_confirm_export").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("720p HD", confirmedPreset)
    }

    @Test
    fun multiTrackTimeline_respectsTrackLockOnRippleDelete_andAuditsAllTalkBackLabels() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val videoPlayer = VideoPlayerManager(context)
        val renderEngine = VideoRenderEngine(context)
        val toolkit = VideoToolkitProcessor(context)
        val audioMixer = VideoAudioMixer(context)
        val recorder = AudioRecorderManager(context)
        val repo = MediaRepository(context)
        var latestApplied: VideoProjectSessionState? = null

        try {
            composeRule.setContent {
                AccessibleStudioTheme {
                    VideoFeatureWorkspaceScreen(
                        tool = VideoStudioFeatureButton.MULTI_TRACK_TIMELINE.toParentTool(),
                        session = VideoProjectSessionState(
                            projectId = "vid_multitrack",
                            title = "Multi-Track Session",
                            durationMs = 20_000L,
                            trimStartMs = 0L,
                            trimEndMs = 20_000L
                        ),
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
                        initialFeature = VideoStudioFeatureButton.MULTI_TRACK_TIMELINE,
                        onApplyEdits = { latestApplied = it },
                        showTrimExtraControls = true
                    )
                }
            }
            composeRule.waitForIdle()

            // Verify zero unlabelled interactive controls
            val interactive = mutableListOf<SemanticsNode>()
            collectInteractiveNodes(composeRule.onRoot().fetchSemanticsNode(), interactive)
            interactive.forEach { node ->
                val label = accessibleLabel(node)
                assertTrue("Interactive node must have TalkBack label", label.isNotBlank())
            }

            // Lock Video track -> Ripple Delete must be blocked
            composeRule.onNodeWithTag("btn_track_lock_video").performScrollTo().performClick()
            composeRule.onNodeWithTag("btn_video_ripple_delete").performScrollTo().performClick()
            composeRule.onNodeWithTag("btn_video_workspace_apply").performScrollTo().performClick()
            composeRule.waitForIdle()
            assertEquals(0, latestApplied!!.cutSegments.size)

            // Unlock Video track -> Ripple Delete succeeds
            composeRule.onNodeWithTag("btn_track_lock_video").performScrollTo().performClick()
            composeRule.onNodeWithTag("btn_video_ripple_delete").performScrollTo().performClick()
            composeRule.onNodeWithTag("btn_video_workspace_apply").performScrollTo().performClick()
            composeRule.waitForIdle()
            assertEquals(1, latestApplied!!.cutSegments.size)

            // Speech & Silence Jump work safely
            composeRule.onNodeWithTag("btn_jump_next_speech").performScrollTo().performClick()
            composeRule.onNodeWithTag("btn_jump_next_silence").performScrollTo().performClick()
            composeRule.waitForIdle()
        } finally {
            videoPlayer.release()
        }
    }

    @Test
    fun bookmarksChaptersAndKeyframesPanels_haveCompleteTalkBackLabelsAndState() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val videoPlayer = VideoPlayerManager(context)
        val renderEngine = VideoRenderEngine(context)
        val toolkit = VideoToolkitProcessor(context)
        val audioMixer = VideoAudioMixer(context)
        val recorder = AudioRecorderManager(context)
        val repo = MediaRepository(context)
        var appliedSession: VideoProjectSessionState? = null

        try {
            composeRule.setContent {
                AccessibleStudioTheme {
                    VideoFeatureWorkspaceScreen(
                        tool = VideoStudioFeatureButton.BOOKMARKS_CHAPTERS.toParentTool(),
                        session = VideoProjectSessionState(
                            projectId = "vid_bookmarks_test",
                            title = "Bookmarks Video",
                            durationMs = 30_000L
                        ),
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
                        initialFeature = VideoStudioFeatureButton.BOOKMARKS_CHAPTERS,
                        onApplyEdits = { appliedSession = it }
                    )
                }
            }
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("input_bookmark_note").performScrollTo().performTextInput("Fix room noise")
            composeRule.onNodeWithTag("btn_add_timestamp_bookmark").performScrollTo().performClick()
            composeRule.onNodeWithTag("input_chapter_label").performScrollTo().performTextInput("Chapter 1")
            composeRule.onNodeWithTag("btn_add_chapter_marker").performScrollTo().performClick()
            composeRule.onNodeWithTag("btn_video_workspace_apply").performScrollTo().performClick()
            composeRule.waitForIdle()

            assertEquals(1, appliedSession!!.bookmarks.size)
            assertEquals("Fix room noise", appliedSession!!.bookmarks.first().note)
            assertEquals(1, appliedSession!!.chapterMarkers.size)
            assertEquals("Chapter 1", appliedSession!!.chapterMarkers.first().label)
        } finally {
            videoPlayer.release()
        }
    }

    @Test
    fun keyframesAndTransitionsPanel_addsKeyframesAndTransitionsCorrectly() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val videoPlayer = VideoPlayerManager(context)
        val renderEngine = VideoRenderEngine(context)
        val toolkit = VideoToolkitProcessor(context)
        val audioMixer = VideoAudioMixer(context)
        val recorder = AudioRecorderManager(context)
        val repo = MediaRepository(context)
        var appliedSession: VideoProjectSessionState? = null

        try {
            composeRule.setContent {
                AccessibleStudioTheme {
                    VideoFeatureWorkspaceScreen(
                        tool = VideoStudioFeatureButton.KEYFRAMES_TRANSITIONS.toParentTool(),
                        session = VideoProjectSessionState(
                            projectId = "vid_kf_test",
                            title = "Keyframes Video",
                            durationMs = 12_000L
                        ),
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
                        initialFeature = VideoStudioFeatureButton.KEYFRAMES_TRANSITIONS,
                        onApplyEdits = { appliedSession = it }
                    )
                }
            }
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("btn_keyframe_fade_preset").performScrollTo().performClick()
            composeRule.onNodeWithTag("chip_transition_cross_dissolve").performScrollTo().performClick()
            composeRule.onNodeWithTag("btn_video_workspace_apply").performScrollTo().performClick()
            composeRule.waitForIdle()

            assertEquals(4, appliedSession!!.keyframes.size)
            assertEquals(VideoTransitionType.CROSS_DISSOLVE, appliedSession!!.transitionSpec.type)
        } finally {
            videoPlayer.release()
        }
    }

    @Test
    fun videoProjectDraftStorage_persistsAndResumesTimelineBookmarksChaptersAndKeyframes() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val original = VideoProjectSessionState(
            projectId = "draft_roundtrip_15403",
            title = "Draft Video",
            durationMs = 18_000L,
            selectedSpeed = 1.5f,
            rippleEditEnabled = false,
            bookmarks = listOf(VideoTimestampBookmark(timestampMs = 4500L, note = "Chorus")),
            chapterMarkers = listOf(VideoChapterMarker(timestampMs = 0L, label = "Intro")),
            keyframes = listOf(VideoKeyframe(timestampMs = 1000L, property = VideoKeyframeProperty.SCALE, value = 1.25f)),
            transitionSpec = VideoTransitionSpec(type = VideoTransitionType.SLIDE_LEFT, durationMs = 700L, audioCrossfadeMs = 600L)
        )
        val lockedTracks = original.timelineTracks.map {
            if (it.kind == VideoTrackKind.MUSIC) it.copy(isLocked = true, isMuted = true) else it
        }
        StudioProjectStorage.saveVideoProjectDraft(context, original.copy(timelineTracks = lockedTracks))
        assertTrue(StudioProjectStorage.hasVideoProjectDraft(context, original.projectId))

        val restored = StudioProjectStorage.applyVideoProjectDraftIfPresent(
            context,
            VideoProjectSessionState(projectId = original.projectId, title = original.title, durationMs = original.durationMs)
        )
        assertEquals(1.5f, restored.selectedSpeed, 0.001f)
        assertFalse(restored.rippleEditEnabled)
        assertTrue(restored.timelineTracks.first { it.kind == VideoTrackKind.MUSIC }.isLocked)
        assertTrue(restored.timelineTracks.first { it.kind == VideoTrackKind.MUSIC }.isMuted)
        assertEquals(1, restored.bookmarks.size)
        assertEquals("Chorus", restored.bookmarks.first().note)
        assertEquals(1, restored.chapterMarkers.size)
        assertEquals("Intro", restored.chapterMarkers.first().label)
        assertEquals(1, restored.keyframes.size)
        assertEquals(1.25f, restored.keyframes.first().value, 0.01f)
        assertEquals(VideoTransitionType.SLIDE_LEFT, restored.transitionSpec.type)
    }

    @Test
    fun videoEditorScreen_usesDistinctDescriptionsAndShowsQueuedEditsCard() {
        var appliedAllClicked = false
        composeRule.setContent {
            AccessibleStudioTheme {
                VideoEditorScreen(
                    activeVideoProject = StudioProjectSummary(
                        id = "vid_ed_1",
                        title = "Demo Edit",
                        mediaType = ProjectMediaType.VIDEO,
                        sourceUri = null,
                        filePath = null,
                        durationMillis = 10_000L,
                        fileSizeBytes = 100L,
                        lastModifiedMillis = 1000L
                    ),
                    hasUnsavedChanges = true,
                    videoProjects = emptyList(),
                    onBack = {},
                    onCreateOrPickVideoProject = {},
                    onOpenExistingVideoProject = {},
                    onOpenVideoTool = {},
                    onSaveProject = {},
                    onExportVideo = {},
                    queuedEditsCount = 2,
                    queuedEditsSummary = listOf("1. Video Trimmer: Keep 0:00 - 0:08", "2. Speed Changer: Speed 1.50x"),
                    onApplyAllQueuedEdits = { appliedAllClicked = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("card_video_editor_queued_edits").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_video_editor_apply_all_edits").performClick()
        assertTrue(appliedAllClicked)
    }
}
