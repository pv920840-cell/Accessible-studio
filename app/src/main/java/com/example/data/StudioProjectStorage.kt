package com.example.data

import android.content.Context
import android.net.Uri
import com.example.ui.studio.ProjectMediaType
import com.example.ui.studio.StudioProjectSummary
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

object StudioProjectStorage {
    private const val PREFS_NAME = "accessible_studio_projects_prefs"
    private const val KEY_PROJECTS_JSON = "key_saved_projects_json"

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
        writeWav: (File, ShortArray, Int, Int) -> Unit
    ): StudioProjectSummary {
        val projectsDir = File(context.filesDir, "studio_projects").apply { if (!exists()) mkdirs() }
        val targetFile = File(projectsDir, "${project.id}.wav")
        try {
            writeWav(targetFile, pcm, sampleRate, 1)
        } catch (_: Throwable) {}

        val durMs = if (sampleRate > 0) ((pcm.size.toDouble() / sampleRate.toDouble()) * 1000.0).toLong() else 0L
        val sizeBytes = if (targetFile.exists()) targetFile.length() else (pcm.size * 2L + 44L)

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
            target?.filePath?.let { path ->
                val f = File(path).canonicalFile
                if (f.parentFile == projectsDir && f.exists()) {
                    f.delete()
                }
            }
        } catch (_: Throwable) {}
        return current
    }
}
