package com.example.data

import android.content.Context
import android.net.Uri
import com.example.ui.studio.ProjectMediaType
import com.example.ui.studio.StudioProjectSummary
import com.example.ui.studio.VideoProjectSessionState
import com.example.video.AspectRatioFitMode
import com.example.video.AutoSplitMode
import com.example.video.BlurRegionConfig
import com.example.video.CompressorQuality
import com.example.video.SubtitleCue
import com.example.video.TextAnimationStyle
import com.example.video.TextOverlayPosition
import com.example.video.VideoAspectRatio
import com.example.video.VideoAudioOption
import com.example.video.VideoChapterMarker
import com.example.video.VideoCutSegment
import com.example.video.VideoFilter
import com.example.video.VideoFormatOption
import com.example.video.VideoKeyframe
import com.example.video.VideoKeyframeProperty
import com.example.video.VideoResolutionPreset
import com.example.video.VideoRotation
import com.example.video.VideoTimelineTrackState
import com.example.video.VideoTimestampBookmark
import com.example.video.MusicLayerTrack
import com.example.video.NarrationSegment
import com.example.video.SoundEffectOverlay
import com.example.video.SoundEffectPreset
import com.example.video.VideoTrackKind
import com.example.video.VideoTransitionSpec
import com.example.video.VideoTransitionType
import com.example.video.VideoVfx
import com.example.video.defaultVideoTracksState
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

object StudioProjectStorage {
    private const val PREFS_NAME = "accessible_studio_projects_prefs"
    private const val KEY_PROJECTS_JSON = "key_saved_projects_json"
    private const val NARRATION_SAMPLE_RATE = 44100

    fun loadSavedProjects(context: Context): List<StudioProjectSummary> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_PROJECTS_JSON, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<StudioProjectSummary>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val id = obj.optString("id", "")
                val title = obj.optString("title", "Untitled Project")
                val mediaTypeStr = obj.optString("mediaType", "AUDIO")
                val mediaType = try { ProjectMediaType.valueOf(mediaTypeStr) } catch (_: Throwable) { ProjectMediaType.AUDIO }
                val filePath = obj.optString("filePath", "").takeIf { it.isNotBlank() }
                val sourceUriStr = obj.optString("sourceUri", "")
                val sourceUri = if (sourceUriStr.isNotBlank()) Uri.parse(sourceUriStr) else filePath?.let { Uri.fromFile(File(it)) }
                val durationMillis = obj.optLong("durationMillis", 0L)
                val fileSizeBytes = obj.optLong("fileSizeBytes", 0L)
                val lastModifiedMillis = obj.optLong("lastModifiedMillis", System.currentTimeMillis())
                val statusBadge = obj.optString("statusBadge", "Saved")

                if (id.isNotBlank()) {
                    list.add(
                        StudioProjectSummary(
                            id = id,
                            title = title,
                            mediaType = mediaType,
                            sourceUri = sourceUri,
                            filePath = filePath,
                            durationMillis = durationMillis,
                            fileSizeBytes = fileSizeBytes,
                            lastModifiedMillis = lastModifiedMillis,
                            statusBadge = statusBadge
                        )
                    )
                }
            }
            list
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun persistProjects(context: Context, projects: List<StudioProjectSummary>) {
        try {
            val arr = JSONArray()
            for (p in projects) {
                val obj = JSONObject().apply {
                    put("id", p.id)
                    put("title", p.title)
                    put("mediaType", p.mediaType.name)
                    put("filePath", p.filePath ?: "")
                    put("sourceUri", p.sourceUri?.toString() ?: "")
                    put("durationMillis", p.durationMillis)
                    put("fileSizeBytes", p.fileSizeBytes)
                    put("lastModifiedMillis", p.lastModifiedMillis)
                    put("statusBadge", p.statusBadge)
                }
                arr.put(obj)
            }
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_PROJECTS_JSON, arr.toString())
                .apply()
        } catch (_: Throwable) {}
    }

    fun saveAudioProject(
        context: Context,
        project: StudioProjectSummary,
        pcm: ShortArray,
        sampleRate: Int,
        writeWav: (File, ShortArray, Int, Int) -> Unit,
        rightPcm: ShortArray? = null,
        writeWavStereo: ((File, ShortArray, ShortArray, Int) -> Unit)? = null
    ): StudioProjectSummary {
        val projectsDir = File(context.filesDir, "studio_projects").apply { if (!exists()) mkdirs() }
        val targetFile = File(projectsDir, "${project.id}.wav")
        // A stereo take is written with both channels, so reopening the project gives back the
        // audio that was there rather than the left channel on its own.
        val stereo = rightPcm != null && rightPcm.size == pcm.size && pcm.isNotEmpty() && writeWavStereo != null
        try {
            if (stereo) {
                writeWavStereo?.invoke(targetFile, pcm, rightPcm!!, sampleRate)
            } else {
                writeWav(targetFile, pcm, sampleRate, 1)
            }
        } catch (_: Throwable) {
            // If the stereo file cannot be written, still save the take as mono rather than lose it.
            try {
                writeWav(targetFile, pcm, sampleRate, 1)
            } catch (_: Throwable) {
            }
        }

        val durMs = if (sampleRate > 0) ((pcm.size.toDouble() / sampleRate.toDouble()) * 1000.0).toLong() else 0L
        val savedChannels = if (stereo) 2 else 1
        val sizeBytes = if (targetFile.exists()) targetFile.length() else (pcm.size * 2L * savedChannels + 44L)

        val updated = project.copy(
            filePath = targetFile.absolutePath,
            sourceUri = Uri.fromFile(targetFile),
            durationMillis = durMs,
            fileSizeBytes = sizeBytes,
            lastModifiedMillis = System.currentTimeMillis(),
            statusBadge = "Saved"
        )

        val current = loadSavedProjects(context).toMutableList()
        val idx = current.indexOfFirst { it.id == project.id }
        if (idx >= 0) {
            current[idx] = updated
        } else {
            current.add(0, updated)
        }
        persistProjects(context, current)
        return updated
    }

    fun saveVideoProject(
        context: Context,
        project: StudioProjectSummary,
        sourceUri: Uri?,
        durationMs: Long
    ): StudioProjectSummary {
        val projectsDir = File(context.filesDir, "studio_projects").apply { if (!exists()) mkdirs() }
        val targetFile = File(projectsDir, "${project.id}.mp4")
        var copiedBytes = if (targetFile.exists() && targetFile.length() > 0L) targetFile.length() else 0L
        if (sourceUri != null) {
            val isSameFile = try {
                sourceUri.scheme == "file" &&
                    sourceUri.path != null &&
                    File(sourceUri.path!!).canonicalPath == targetFile.canonicalPath
            } catch (_: Throwable) {
                false
            }
            if (!isSameFile) {
                val tmpFile = File(projectsDir, "${project.id}.mp4.tmp")
                try {
                    context.contentResolver.openInputStream(sourceUri)?.use { input ->
                        tmpFile.outputStream().use { output ->
                            input.copyTo(output)
                        }
                    }
                    if (tmpFile.exists() && tmpFile.length() > 0L) {
                        if (targetFile.exists()) targetFile.delete()
                        if (tmpFile.renameTo(targetFile)) {
                            copiedBytes = targetFile.length()
                        } else {
                            tmpFile.copyTo(targetFile, overwrite = true)
                            copiedBytes = targetFile.length()
                        }
                    }
                } catch (_: Throwable) {
                    // Keep any valid existing targetFile or original sourceUri
                } finally {
                    try {
                        if (tmpFile.exists()) tmpFile.delete()
                    } catch (_: Throwable) {}
                }
            }
        }

        val finalPath = if (targetFile.exists() && targetFile.length() > 0L) targetFile.absolutePath else project.filePath
        val finalUri = if (targetFile.exists() && targetFile.length() > 0L) Uri.fromFile(targetFile) else sourceUri

        val updated = project.copy(
            filePath = finalPath,
            sourceUri = finalUri,
            durationMillis = durationMs.coerceAtLeast(project.durationMillis),
            fileSizeBytes = copiedBytes.takeIf { it > 0L } ?: project.fileSizeBytes,
            lastModifiedMillis = System.currentTimeMillis(),
            statusBadge = "Saved"
        )

        val current = loadSavedProjects(context).toMutableList()
        val idx = current.indexOfFirst { it.id == project.id }
        if (idx >= 0) {
            current[idx] = updated
        } else {
            current.add(0, updated)
        }
        persistProjects(context, current)
        return updated
    }

    fun renameProject(
        context: Context,
        projectId: String,
        newTitle: String
    ): List<StudioProjectSummary> {
        val cleanTitle = newTitle.trim().ifBlank { "Untitled Project" }
        val current = loadSavedProjects(context).toMutableList()
        val idx = current.indexOfFirst { it.id == projectId }
        if (idx >= 0) {
            current[idx] = current[idx].copy(
                title = cleanTitle,
                lastModifiedMillis = System.currentTimeMillis()
            )
            persistProjects(context, current)
        }
        return current
    }

    fun updateProjectType(
        context: Context,
        projectId: String,
        newType: ProjectMediaType
    ): List<StudioProjectSummary> {
        val current = loadSavedProjects(context).toMutableList()
        val idx = current.indexOfFirst { it.id == projectId }
        if (idx >= 0) {
            current[idx] = current[idx].copy(
                mediaType = newType,
                lastModifiedMillis = System.currentTimeMillis()
            )
            persistProjects(context, current)
        }
        return current
    }

    /** Puts a project back in the list after it comes out of the bin. */
    fun restoreProject(
        context: Context,
        summary: StudioProjectSummary,
        existing: List<StudioProjectSummary>
    ) {
        val updated = (existing.filterNot { it.id == summary.id } + summary)
            .sortedByDescending { it.lastModifiedMillis }
        persistProjects(context, updated)
    }

    fun deleteProject(
        context: Context,
        projectId: String
    ): List<StudioProjectSummary> {
        val current = loadSavedProjects(context).toMutableList()
        val target = current.firstOrNull { it.id == projectId }
        current.removeAll { it.id == projectId }
        persistProjects(context, current)
        try {
            val projectsDir = File(context.filesDir, "studio_projects").canonicalFile
            // The project's audio goes to the bin first, so a wrong delete can be undone.
            val binned = target?.let { StudioBin.binProject(context, it) } ?: false
            if (!binned) {
                target?.filePath?.let { path ->
                    val f = File(path).canonicalFile
                    if (f.parentFile == projectsDir && f.exists()) {
                        f.delete()
                    }
                }
            }
        } catch (_: Throwable) {}
        try {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove("video_draft_$projectId")
                .apply()
        } catch (_: Throwable) {}
        return current
    }

    fun hasVideoProjectDraft(context: Context, projectId: String): Boolean {
        if (projectId.isBlank()) return false
        return !context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString("video_draft_$projectId", null)
            .isNullOrBlank()
    }

    fun saveVideoProjectDraft(context: Context, session: VideoProjectSessionState) {
        try {
            val obj = JSONObject().apply {
                put("projectId", session.projectId)
                put("title", session.title)
                put("baseFileName", session.baseFileName ?: "")
                put("durationMs", session.durationMs)
                put("trimStartMs", session.trimStartMs)
                put("trimEndMs", session.trimEndMs)
                put("streamCopyTrim", session.streamCopyTrim)
                put("rippleEditEnabled", session.rippleEditEnabled)
                put("textOverlay", session.textOverlay)
                put("textPosition", session.textPosition.name)
                put("textAnimStyle", session.textAnimStyle.name)
                put("selectedFilter", session.selectedFilter.name)
                put("brightness", session.brightness.toDouble())
                put("contrast", session.contrast.toDouble())
                put("saturation", session.saturation.toDouble())
                put("selectedVfx", session.selectedVfx.name)
                put("selectedSpeed", session.selectedSpeed.toDouble())
                put("speedRampStart", session.speedRampStart.toDouble())
                put("speedRampEnd", session.speedRampEnd.toDouble())
                put("videoOverlayUri", session.videoOverlay.uri?.toString() ?: "")
                put("videoOverlayName", session.videoOverlay.displayName)
                put("videoOverlayStartMs", session.videoOverlay.startMs)
                put("videoOverlayEndMs", session.videoOverlay.endMs)
                put("videoOverlayScale", session.videoOverlay.scalePercent.toDouble())
                put("videoOverlayCorner", session.videoOverlay.corner.name)
                put("stabilization", session.stabilization.name)
                put("pitchCorrect", session.pitchCorrect)
                put("resolutionPreset", session.resolutionPreset.name)
                put("customWidth", session.customWidth)
                put("customHeight", session.customHeight)
                put("lockAspectRatio", session.lockAspectRatio)
                put("aspectRatio", session.aspectRatio.name)
                put("aspectFitMode", session.aspectFitMode.name)
                put("rotation", session.rotation.name)
                put("flipH", session.flipH)
                put("flipV", session.flipV)
                put("reverseVideo", session.reverseVideo)
                put("compressorQuality", session.compressorQuality.name)
                put("customBitrateMbps", session.customBitrateMbps.toDouble())
                put("outputFormat", session.outputFormat.name)
                put("audioOption", session.audioOption.name)
                put("loopReplacedAudio", session.loopReplacedAudio)
                put("audioVolume", session.audioVolume.toDouble())
                put("noiseReduceEnabled", session.noiseReduceEnabled)
                put("noiseReduceStrength", session.noiseReduceStrength.toDouble())
                put("voiceChainEnabled", session.voiceChainEnabled)
                put("cleanAudioApplied", session.cleanAudioApplied)
                put("videoAudioTools", com.example.audio.VideoAudioTools.encode(session.audioTools))
                put("voiceHighPassHz", session.voiceSettings.highPassHz.toDouble())
                put("voiceEqCutHz", session.voiceSettings.eqCutHz.toDouble())
                put("voiceEqCutDb", session.voiceSettings.eqCutDb.toDouble())
                put("voiceEqBoostHz", session.voiceSettings.eqBoostHz.toDouble())
                put("voiceEqBoostDb", session.voiceSettings.eqBoostDb.toDouble())
                put("voiceEqQ", session.voiceSettings.eqQ.toDouble())
                put("voiceCompThresholdDb", session.voiceSettings.compThresholdDb.toDouble())
                put("voiceCompRatio", session.voiceSettings.compRatio.toDouble())
                put("voiceCompAttackMs", session.voiceSettings.compAttackMs.toDouble())
                put("voiceCompReleaseMs", session.voiceSettings.compReleaseMs.toDouble())
                put("voiceCompMakeupDb", session.voiceSettings.compMakeupDb.toDouble())
                put("voiceTargetLufs", session.voiceSettings.targetLufs.toDouble())
                put("voiceTruePeakDb", session.voiceSettings.truePeakDb.toDouble())
                put("voiceTargetLra", session.voiceSettings.targetLra.toDouble())
                put("smartDucking", session.smartDucking)
                put("autoDuckDepth", session.autoDuckDepth.toDouble())
                put("defaultLoopMusicTracks", session.defaultLoopMusicTracks)
                put("transitionType", session.transitionSpec.type.name)
                put("transitionDurationMs", session.transitionSpec.durationMs)
                put("audioCrossfadeMs", session.transitionSpec.audioCrossfadeMs)
                put("cutSegments", JSONArray().apply {
                    session.cutSegments.forEach { seg ->
                        put(JSONObject().put("id", seg.id).put("startMs", seg.startMs).put("endMs", seg.endMs))
                    }
                })
                put("multiTrimClips", JSONArray().apply {
                    session.multiTrimClips.forEach { seg ->
                        put(JSONObject().put("id", seg.id).put("startMs", seg.startMs).put("endMs", seg.endMs))
                    }
                })
                put("splitPointsMs", JSONArray().apply {
                    session.splitPointsMs.forEach { put(it) }
                })
                put("timelineTracks", JSONArray().apply {
                    session.timelineTracks.forEach { tr ->
                        put(
                            JSONObject()
                                .put("kind", tr.kind.name)
                                .put("isLocked", tr.isLocked)
                                .put("isMuted", tr.isMuted)
                                .put("isSolo", tr.isSolo)
                        )
                    }
                })
                put("bookmarks", JSONArray().apply {
                    session.bookmarks.forEach { bm ->
                        put(
                            JSONObject()
                                .put("id", bm.id)
                                .put("timestampMs", bm.timestampMs)
                                .put("note", bm.note)
                        )
                    }
                })
                put("chapterMarkers", JSONArray().apply {
                    session.chapterMarkers.forEach { ch ->
                        put(
                            JSONObject()
                                .put("id", ch.id)
                                .put("timestampMs", ch.timestampMs)
                                .put("label", ch.label)
                        )
                    }
                })
                put("keyframes", JSONArray().apply {
                    session.keyframes.forEach { kf ->
                        put(
                            JSONObject()
                                .put("id", kf.id)
                                .put("timestampMs", kf.timestampMs)
                                .put("property", kf.property.name)
                                .put("value", kf.value.toDouble())
                        )
                    }
                })
                put("musicTracks", JSONArray().apply {
                    session.musicTracks.forEach { tr ->
                        put(
                            JSONObject()
                                .put("id", tr.id)
                                .put("title", tr.title)
                                .put("uri", tr.uri.toString())
                                .put("startMs", tr.startMs)
                                .put("volume", tr.volume.toDouble())
                                .put("loop", tr.loop)
                                .put("durationMs", tr.durationMs)
                                .put("fadeInMs", tr.fadeInMs)
                                .put("fadeOutMs", tr.fadeOutMs)
                        )
                    }
                })
                put("videoClips", JSONArray().apply {
                    session.videoClips.forEach { clip ->
                        put(
                            JSONObject()
                                .put("id", clip.id)
                                .put("uri", clip.uri)
                                .put("displayName", clip.displayName)
                                .put("sourceInMs", clip.sourceInMs)
                                .put("sourceOutMs", clip.sourceOutMs)
                        )
                    }
                })
                put("narrations", JSONArray().apply {
                    session.narrations.forEach { seg ->
                        put(
                            JSONObject()
                                .put("id", seg.id)
                                .put("label", seg.label)
                                .put("startMs", seg.startMs)
                                .put("durationMs", seg.durationMs)
                                .put("volume", seg.volume.toDouble())
                                .put("filePath", seg.filePath ?: "")
                        )
                    }
                })
                put("soundEffects", JSONArray().apply {
                    session.soundEffects.forEach { sfx ->
                        put(
                            JSONObject()
                                .put("id", sfx.id)
                                .put("name", sfx.name)
                                .put("preset", sfx.preset.name)
                                .put("customUri", sfx.customUri?.toString() ?: "")
                                .put("timestampMs", sfx.timestampMs)
                                .put("durationMs", sfx.durationMs)
                                .put("volume", sfx.volume.toDouble())
                                .put("freezeFrameAtTimestamp", sfx.freezeFrameAtTimestamp)
                                .put("fadeInMs", sfx.fadeInMs)
                                .put("fadeOutMs", sfx.fadeOutMs)
                        )
                    }
                })
            }
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString("video_draft_${session.projectId}", obj.toString())
                .apply()
        } catch (_: Throwable) {}
    }

    fun applyVideoProjectDraftIfPresent(
        context: Context,
        baseSession: VideoProjectSessionState
    ): VideoProjectSessionState {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString("video_draft_${baseSession.projectId}", null)
            ?: return baseSession
        return try {
            val obj = JSONObject(raw)
            fun parseSegments(arr: JSONArray?): List<VideoCutSegment> {
                if (arr == null) return emptyList()
                return (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: return@mapNotNull null
                    VideoCutSegment(
                        id = o.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                        startMs = o.optLong("startMs", 0L),
                        endMs = o.optLong("endMs", 0L)
                    )
                }
            }
            val splitArr = obj.optJSONArray("splitPointsMs")
            val splits = if (splitArr != null) {
                (0 until splitArr.length()).map { splitArr.optLong(it) }
            } else {
                baseSession.splitPointsMs
            }
            val tracksArr = obj.optJSONArray("timelineTracks")
            val tracks = if (tracksArr != null && tracksArr.length() > 0) {
                (0 until tracksArr.length()).mapNotNull { i ->
                    val o = tracksArr.optJSONObject(i) ?: return@mapNotNull null
                    val kind = runCatching { VideoTrackKind.valueOf(o.optString("kind")) }.getOrNull() ?: return@mapNotNull null
                    VideoTimelineTrackState(
                        kind = kind,
                        isLocked = o.optBoolean("isLocked", false),
                        isMuted = o.optBoolean("isMuted", false),
                        isSolo = o.optBoolean("isSolo", false)
                    )
                }.ifEmpty { defaultVideoTracksState() }
            } else {
                baseSession.timelineTracks
            }
            val bmArr = obj.optJSONArray("bookmarks")
            val bookmarks = if (bmArr != null) {
                (0 until bmArr.length()).mapNotNull { i ->
                    val o = bmArr.optJSONObject(i) ?: return@mapNotNull null
                    VideoTimestampBookmark(
                        id = o.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                        timestampMs = o.optLong("timestampMs", 0L),
                        note = o.optString("note", "")
                    )
                }
            } else baseSession.bookmarks
            val chArr = obj.optJSONArray("chapterMarkers")
            val chapters = if (chArr != null) {
                (0 until chArr.length()).mapNotNull { i ->
                    val o = chArr.optJSONObject(i) ?: return@mapNotNull null
                    VideoChapterMarker(
                        id = o.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                        timestampMs = o.optLong("timestampMs", 0L),
                        label = o.optString("label", "Chapter ${i + 1}")
                    )
                }
            } else baseSession.chapterMarkers
            val kfArr = obj.optJSONArray("keyframes")
            val keyframes = if (kfArr != null) {
                (0 until kfArr.length()).mapNotNull { i ->
                    val o = kfArr.optJSONObject(i) ?: return@mapNotNull null
                    val prop = runCatching { VideoKeyframeProperty.valueOf(o.optString("property")) }.getOrNull() ?: return@mapNotNull null
                    VideoKeyframe(
                        id = o.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                        timestampMs = o.optLong("timestampMs", 0L),
                        property = prop,
                        value = o.optDouble("value", prop.defaultValue.toDouble()).toFloat()
                    )
                }
            } else baseSession.keyframes

            val mtArr = obj.optJSONArray("musicTracks")
            val musicTracksRestored = if (mtArr != null) {
                (0 until mtArr.length()).mapNotNull { i ->
                    val o = mtArr.optJSONObject(i) ?: return@mapNotNull null
                    val uriText = o.optString("uri")
                    if (uriText.isBlank()) return@mapNotNull null
                    MusicLayerTrack(
                        id = o.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                        title = o.optString("title"),
                        uri = android.net.Uri.parse(uriText),
                        startMs = o.optLong("startMs", 0L),
                        volume = o.optDouble("volume", 0.6).toFloat(),
                        loop = o.optBoolean("loop", true),
                        durationMs = o.optLong("durationMs", 0L),
                        fadeInMs = o.optLong("fadeInMs", 0L),
                        fadeOutMs = o.optLong("fadeOutMs", 0L)
                    )
                }
            } else baseSession.musicTracks

            val sfxArr = obj.optJSONArray("soundEffects")
            val soundEffectsRestored = if (sfxArr != null) {
                (0 until sfxArr.length()).mapNotNull { i ->
                    val o = sfxArr.optJSONObject(i) ?: return@mapNotNull null
                    val preset = runCatching { SoundEffectPreset.valueOf(o.optString("preset")) }.getOrNull() ?: SoundEffectPreset.CHIME
                    val custom = o.optString("customUri")
                    SoundEffectOverlay(
                        id = o.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                        name = o.optString("name"),
                        preset = preset,
                        customUri = if (custom.isBlank()) null else android.net.Uri.parse(custom),
                        timestampMs = o.optLong("timestampMs", 0L),
                        durationMs = o.optLong("durationMs", 1500L),
                        volume = o.optDouble("volume", 0.9).toFloat(),
                        freezeFrameAtTimestamp = o.optBoolean("freezeFrameAtTimestamp", false),
                        fadeInMs = o.optLong("fadeInMs", 0L),
                        fadeOutMs = o.optLong("fadeOutMs", 0L)
                    )
                }
            } else baseSession.soundEffects

            val clipArr = obj.optJSONArray("videoClips")
            val videoClipsRestored = if (clipArr != null) {
                (0 until clipArr.length()).mapNotNull { i ->
                    val o = clipArr.optJSONObject(i) ?: return@mapNotNull null
                    val uriText = o.optString("uri")
                    if (uriText.isBlank()) return@mapNotNull null
                    com.example.video.VideoTimelineClip(
                        id = o.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                        uri = uriText,
                        displayName = o.optString("displayName"),
                        sourceInMs = o.optLong("sourceInMs", 0L),
                        sourceOutMs = o.optLong("sourceOutMs", 0L)
                    )
                }
            } else baseSession.videoClips

            val narrArr = obj.optJSONArray("narrations")
            val narrationsRestored = if (narrArr != null) {
                (0 until narrArr.length()).mapNotNull { i ->
                    val o = narrArr.optJSONObject(i) ?: return@mapNotNull null
                    val path = o.optString("filePath")
                    val pcm = if (path.isNotBlank()) {
                        runCatching {
                            val f = java.io.File(path)
                            if (f.exists()) {
                                val expected = ((o.optLong("durationMs", 0L) / 1000.0) * NARRATION_SAMPLE_RATE).toInt()
                                    .coerceAtLeast(f.length().toInt() / 2)
                                com.example.audio.RoformerOnnxSeparator.readWavPcm16(f, expected)
                            } else {
                                ShortArray(0)
                            }
                        }.getOrDefault(ShortArray(0))
                    } else {
                        ShortArray(0)
                    }
                    NarrationSegment(
                        id = o.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                        label = o.optString("label", "Narration"),
                        startMs = o.optLong("startMs", 0L),
                        pcmSamples = pcm,
                        durationMs = o.optLong("durationMs", 0L),
                        volume = o.optDouble("volume", 1.0).toFloat(),
                        filePath = if (path.isBlank()) null else path
                    )
                }
            } else baseSession.narrations

            val dur = obj.optLong("durationMs", baseSession.durationMs).coerceAtLeast(baseSession.durationMs)
            val maxDur = dur.coerceAtLeast(1000L)
            val restoredEnd = obj.optLong("trimEndMs", baseSession.trimEndMs).coerceIn(1L, maxDur)
            val restoredStart = obj.optLong("trimStartMs", baseSession.trimStartMs).coerceIn(0L, (restoredEnd - 1L).coerceAtLeast(0L))
            baseSession.copy(
                title = obj.optString("title", baseSession.title).ifBlank { baseSession.title },
                baseFileName = obj.optString("baseFileName").ifBlank { baseSession.baseFileName },
                trimStartMs = restoredStart,
                trimEndMs = restoredEnd,
                streamCopyTrim = obj.optBoolean("streamCopyTrim", baseSession.streamCopyTrim),
                rippleEditEnabled = obj.optBoolean("rippleEditEnabled", baseSession.rippleEditEnabled),
                textOverlay = obj.optString("textOverlay", baseSession.textOverlay),
                textPosition = runCatching { TextOverlayPosition.valueOf(obj.optString("textPosition")) }.getOrDefault(baseSession.textPosition),
                textAnimStyle = runCatching { TextAnimationStyle.valueOf(obj.optString("textAnimStyle")) }.getOrDefault(baseSession.textAnimStyle),
                selectedFilter = runCatching { VideoFilter.valueOf(obj.optString("selectedFilter")) }.getOrDefault(baseSession.selectedFilter),
                selectedVfx = runCatching { VideoVfx.valueOf(obj.optString("selectedVfx")) }.getOrDefault(baseSession.selectedVfx),
                selectedSpeed = obj.optDouble("selectedSpeed", baseSession.selectedSpeed.toDouble()).toFloat().coerceIn(0.25f, 4.0f),
                speedRampStart = obj.optDouble("speedRampStart", baseSession.speedRampStart.toDouble()).toFloat().coerceIn(0.25f, 4.0f),
                stabilization = runCatching { com.example.video.StabilizationLevel.valueOf(obj.optString("stabilization", baseSession.stabilization.name)) }.getOrDefault(baseSession.stabilization),
                speedRampEnd = obj.optDouble("speedRampEnd", baseSession.speedRampEnd.toDouble()).toFloat().coerceIn(0.25f, 4.0f),
                videoOverlay = com.example.video.VideoOverlayConfig(
                    uri = obj.optString("videoOverlayUri").takeIf { it.isNotBlank() }?.let { android.net.Uri.parse(it) },
                    displayName = obj.optString("videoOverlayName", baseSession.videoOverlay.displayName),
                    startMs = obj.optLong("videoOverlayStartMs", baseSession.videoOverlay.startMs),
                    endMs = obj.optLong("videoOverlayEndMs", baseSession.videoOverlay.endMs),
                    scalePercent = obj.optDouble("videoOverlayScale", baseSession.videoOverlay.scalePercent.toDouble()).toFloat().coerceIn(0.15f, 0.6f),
                    corner = runCatching { com.example.video.PipCorner.valueOf(obj.optString("videoOverlayCorner", baseSession.videoOverlay.corner.name)) }.getOrDefault(baseSession.videoOverlay.corner)
                ),
                pitchCorrect = obj.optBoolean("pitchCorrect", baseSession.pitchCorrect),
                resolutionPreset = runCatching { VideoResolutionPreset.valueOf(obj.optString("resolutionPreset")) }.getOrDefault(baseSession.resolutionPreset),
                customWidth = obj.optInt("customWidth", baseSession.customWidth),
                customHeight = obj.optInt("customHeight", baseSession.customHeight),
                lockAspectRatio = obj.optBoolean("lockAspectRatio", baseSession.lockAspectRatio),
                aspectRatio = runCatching { VideoAspectRatio.valueOf(obj.optString("aspectRatio")) }.getOrDefault(baseSession.aspectRatio),
                aspectFitMode = runCatching { AspectRatioFitMode.valueOf(obj.optString("aspectFitMode")) }.getOrDefault(baseSession.aspectFitMode),
                rotation = runCatching { VideoRotation.valueOf(obj.optString("rotation")) }.getOrDefault(baseSession.rotation),
                flipH = obj.optBoolean("flipH", baseSession.flipH),
                flipV = obj.optBoolean("flipV", baseSession.flipV),
                reverseVideo = obj.optBoolean("reverseVideo", baseSession.reverseVideo),
                compressorQuality = runCatching { CompressorQuality.valueOf(obj.optString("compressorQuality")) }.getOrDefault(baseSession.compressorQuality),
                customBitrateMbps = obj.optDouble("customBitrateMbps", baseSession.customBitrateMbps.toDouble()).toFloat().coerceIn(0.5f, 12.0f),
                outputFormat = runCatching { VideoFormatOption.valueOf(obj.optString("outputFormat")) }.getOrDefault(baseSession.outputFormat),
                brightness = obj.optDouble("brightness", baseSession.brightness.toDouble()).toFloat(),
                contrast = obj.optDouble("contrast", baseSession.contrast.toDouble()).toFloat(),
                saturation = obj.optDouble("saturation", baseSession.saturation.toDouble()).toFloat(),
                audioOption = runCatching { VideoAudioOption.valueOf(obj.optString("audioOption")) }.getOrDefault(baseSession.audioOption),
                loopReplacedAudio = obj.optBoolean("loopReplacedAudio", baseSession.loopReplacedAudio),
                audioVolume = obj.optDouble("audioVolume", baseSession.audioVolume.toDouble()).toFloat(),
                noiseReduceEnabled = obj.optBoolean("noiseReduceEnabled", baseSession.noiseReduceEnabled),
                noiseReduceStrength = obj.optDouble("noiseReduceStrength", baseSession.noiseReduceStrength.toDouble()).toFloat(),
                voiceChainEnabled = obj.optBoolean("voiceChainEnabled", baseSession.voiceChainEnabled),
                cleanAudioApplied = obj.optBoolean("cleanAudioApplied", baseSession.cleanAudioApplied),
                audioTools = com.example.audio.VideoAudioTools.decode(
                    obj.optString("videoAudioTools", ""),
                    baseSession.audioTools
                ),
                voiceSettings = com.example.audio.StudioVoiceSettings(
                    highPassHz = obj.optDouble("voiceHighPassHz", baseSession.voiceSettings.highPassHz.toDouble()).toFloat(),
                    eqCutHz = obj.optDouble("voiceEqCutHz", baseSession.voiceSettings.eqCutHz.toDouble()).toFloat(),
                    eqCutDb = obj.optDouble("voiceEqCutDb", baseSession.voiceSettings.eqCutDb.toDouble()).toFloat(),
                    eqBoostHz = obj.optDouble("voiceEqBoostHz", baseSession.voiceSettings.eqBoostHz.toDouble()).toFloat(),
                    eqBoostDb = obj.optDouble("voiceEqBoostDb", baseSession.voiceSettings.eqBoostDb.toDouble()).toFloat(),
                    eqQ = obj.optDouble("voiceEqQ", baseSession.voiceSettings.eqQ.toDouble()).toFloat(),
                    compThresholdDb = obj.optDouble("voiceCompThresholdDb", baseSession.voiceSettings.compThresholdDb.toDouble()).toFloat(),
                    compRatio = obj.optDouble("voiceCompRatio", baseSession.voiceSettings.compRatio.toDouble()).toFloat(),
                    compAttackMs = obj.optDouble("voiceCompAttackMs", baseSession.voiceSettings.compAttackMs.toDouble()).toFloat(),
                    compReleaseMs = obj.optDouble("voiceCompReleaseMs", baseSession.voiceSettings.compReleaseMs.toDouble()).toFloat(),
                    compMakeupDb = obj.optDouble("voiceCompMakeupDb", baseSession.voiceSettings.compMakeupDb.toDouble()).toFloat(),
                    targetLufs = obj.optDouble("voiceTargetLufs", baseSession.voiceSettings.targetLufs.toDouble()).toFloat(),
                    truePeakDb = obj.optDouble("voiceTruePeakDb", baseSession.voiceSettings.truePeakDb.toDouble()).toFloat(),
                    targetLra = obj.optDouble("voiceTargetLra", baseSession.voiceSettings.targetLra.toDouble()).toFloat()
                ),
                smartDucking = obj.optBoolean("smartDucking", baseSession.smartDucking),
                autoDuckDepth = obj.optDouble("autoDuckDepth", baseSession.autoDuckDepth.toDouble()).toFloat(),
                defaultLoopMusicTracks = obj.optBoolean("defaultLoopMusicTracks", baseSession.defaultLoopMusicTracks),
                cutSegments = parseSegments(obj.optJSONArray("cutSegments")),
                multiTrimClips = parseSegments(obj.optJSONArray("multiTrimClips")),
                splitPointsMs = splits,
                timelineTracks = tracks,
                bookmarks = bookmarks,
                chapterMarkers = chapters,
                keyframes = keyframes,
                videoClips = videoClipsRestored,
                musicTracks = musicTracksRestored,
                soundEffects = soundEffectsRestored,
                narrations = narrationsRestored,
                transitionSpec = VideoTransitionSpec(
                    type = runCatching { VideoTransitionType.valueOf(obj.optString("transitionType")) }.getOrDefault(VideoTransitionType.NONE),
                    durationMs = obj.optLong("transitionDurationMs", 600L),
                    audioCrossfadeMs = obj.optLong("audioCrossfadeMs", 500L)
                )
            )
        } catch (_: Throwable) {
            baseSession
        }
    }
}
