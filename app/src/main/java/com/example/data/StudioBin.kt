package com.example.data

import android.content.Context
import android.net.Uri
import com.example.ui.studio.ProjectMediaType
import com.example.ui.studio.StudioProjectSummary
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * A bin for what he deleted. A deleted project or export is moved here instead of being wiped,
 * so a wrong delete can be undone. Nothing here is spoken: the screens that list it say the words.
 */
object StudioBin {
    private const val PREFS = "studio_bin_prefs"
    private const val KEY_INDEX = "bin_index_json"
    private const val DIR = "studio_bin"

    const val KIND_PROJECT = "project"
    const val KIND_EXPORT = "export"
    const val KIND_RECORDING = "recording"

    /** One deleted thing: what it was called, where it lived, and where it waits now. */
    data class BinnedItem(
        val id: String,
        val name: String,
        val kind: String,
        val savedPath: String,
        val originalPath: String,
        val deletedAt: Long,
        val projectJson: String,
        /** A take has two files: its sound and the note that says where it stopped. */
        val savedPath2: String = "",
        val originalPath2: String = ""
    ) {
        val kindWords: String get() = when (kind) {
            KIND_PROJECT -> "project"
            KIND_RECORDING -> "recording"
            else -> "export"
        }
    }

    private fun binDir(context: Context): File =
        File(context.filesDir, DIR).apply { if (!exists()) mkdirs() }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Everything waiting in the bin, newest first. */
    fun items(context: Context): List<BinnedItem> {
        val raw = prefs(context).getString(KEY_INDEX, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<BinnedItem>()
            for (index in 0 until arr.length()) {
                val obj = arr.optJSONObject(index) ?: continue
                val id = obj.optString("id", "")
                if (id.isBlank()) continue
                list.add(
                    BinnedItem(
                        id = id,
                        name = obj.optString("name", "Untitled"),
                        kind = obj.optString("kind", KIND_EXPORT),
                        savedPath = obj.optString("savedPath", ""),
                        originalPath = obj.optString("originalPath", ""),
                        deletedAt = obj.optLong("deletedAt", 0L),
                        projectJson = obj.optString("projectJson", ""),
                        savedPath2 = obj.optString("savedPath2", ""),
                        originalPath2 = obj.optString("originalPath2", "")
                    )
                )
            }
            list.sortedByDescending { it.deletedAt }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun count(context: Context): Int = items(context).size

    private fun saveItems(context: Context, items: List<BinnedItem>) {
        try {
            val arr = JSONArray()
            for (item in items) {
                arr.put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("name", item.name)
                        put("kind", item.kind)
                        put("savedPath", item.savedPath)
                        put("originalPath", item.originalPath)
                        put("deletedAt", item.deletedAt)
                        put("projectJson", item.projectJson)
                        put("savedPath2", item.savedPath2)
                        put("originalPath2", item.originalPath2)
                    }
                )
            }
            prefs(context).edit().putString(KEY_INDEX, arr.toString()).apply()
        } catch (_: Throwable) {}
    }

    private fun projectJsonFor(project: StudioProjectSummary): String = try {
        JSONObject().apply {
            put("id", project.id)
            put("title", project.title)
            put("mediaType", project.mediaType.name)
            put("filePath", project.filePath ?: "")
            put("sourceUri", project.sourceUri?.toString() ?: "")
            put("durationMillis", project.durationMillis)
            put("fileSizeBytes", project.fileSizeBytes)
            put("lastModifiedMillis", project.lastModifiedMillis)
            put("statusBadge", project.statusBadge)
        }.toString()
    } catch (_: Throwable) {
        ""
    }

    private fun summaryFromJson(raw: String): StudioProjectSummary? = try {
        val obj = JSONObject(raw)
        val id = obj.optString("id", "")
        if (id.isBlank()) {
            null
        } else {
            val mediaType = try {
                ProjectMediaType.valueOf(obj.optString("mediaType", "AUDIO"))
            } catch (_: Throwable) {
                ProjectMediaType.AUDIO
            }
            val filePath = obj.optString("filePath", "").takeIf { it.isNotBlank() }
            val sourceUriStr = obj.optString("sourceUri", "")
            StudioProjectSummary(
                id = id,
                title = obj.optString("title", "Untitled Project"),
                mediaType = mediaType,
                sourceUri = if (sourceUriStr.isNotBlank()) Uri.parse(sourceUriStr) else filePath?.let { Uri.fromFile(File(it)) },
                filePath = filePath,
                durationMillis = obj.optLong("durationMillis", 0L),
                fileSizeBytes = obj.optLong("fileSizeBytes", 0L),
                lastModifiedMillis = obj.optLong("lastModifiedMillis", System.currentTimeMillis()),
                statusBadge = obj.optString("statusBadge", "Saved")
            )
        }
    } catch (_: Throwable) {
        null
    }

    private fun moveIntoBin(context: Context, source: File, itemId: String): String? = try {
        if (!source.exists()) {
            null
        } else {
            val target = File(binDir(context), "${itemId}_${source.name}")
            if (target.exists()) target.delete()
            val moved = source.renameTo(target) || (source.copyTo(target, overwrite = true).let { source.delete(); true })
            if (moved && target.exists()) target.absolutePath else null
        }
    } catch (_: Throwable) {
        null
    }

    /** Puts a deleted project in the bin. Returns true when the file is safely in the bin. */
    fun binProject(context: Context, project: StudioProjectSummary): Boolean {
        val id = "project_${System.currentTimeMillis()}"
        val source = project.filePath?.let { File(it) }
        // A project he made from a file he picked has no file of the app's own, so only the project
        // itself is kept. The record is what he loses when he deletes it, and it is what comes back.
        val saved = if (source != null && source.exists()) (moveIntoBin(context, source, id) ?: "") else ""
        val item = BinnedItem(
            id = id,
            name = project.title.ifBlank { source?.name ?: "Project" }.toString(),
            kind = KIND_PROJECT,
            savedPath = saved,
            originalPath = source?.absolutePath ?: "",
            deletedAt = System.currentTimeMillis(),
            projectJson = projectJsonFor(project)
        )
        saveItems(context, items(context) + item)
        return items(context).any { it.id == id }
    }

    /** Puts a deleted export in the bin. Returns true when the file is safely in the bin. */
    fun binExport(context: Context, file: File, name: String): Boolean {
        if (!file.exists()) return false
        val id = "export_${System.currentTimeMillis()}"
        val saved = moveIntoBin(context, file, id) ?: return false
        val item = BinnedItem(
            id = id,
            name = name.ifBlank { file.name },
            // A saved recording is a recording, not an export, whatever shelf it sat on.
            kind = if (name.startsWith("Recording", ignoreCase = true) || file.name.startsWith("Recording", ignoreCase = true)) {
                KIND_RECORDING
            } else {
                KIND_EXPORT
            },
            savedPath = saved,
            originalPath = file.absolutePath,
            deletedAt = System.currentTimeMillis(),
            projectJson = ""
        )
        saveItems(context, items(context) + item)
        return true
    }

    /** Puts a recording he threw away in the bin, with the note that lets it be recovered. */
    fun binRecording(context: Context, audioFile: File, journalFile: File?, name: String): Boolean {
        if (!audioFile.exists()) return false
        val id = "recording_${System.currentTimeMillis()}"
        val saved = moveIntoBin(context, audioFile, id) ?: return false
        val savedJournal = journalFile?.let { moveIntoBin(context, it, "${id}_note") } ?: ""
        val item = BinnedItem(
            id = id,
            name = name.ifBlank { audioFile.name },
            kind = KIND_RECORDING,
            savedPath = saved,
            originalPath = audioFile.absolutePath,
            deletedAt = System.currentTimeMillis(),
            projectJson = "",
            savedPath2 = savedJournal,
            originalPath2 = journalFile?.absolutePath ?: ""
        )
        saveItems(context, items(context) + item)
        return true
    }

    /** Brings one thing back. A project returns to the project list as well as to its file. */
    fun restore(context: Context, item: BinnedItem): Boolean {
        if (item.savedPath.isBlank()) {
            // Nothing was moved into the bin for this one: only its record has to come back.
            if (item.kind == KIND_PROJECT) {
                val summary = summaryFromJson(item.projectJson)
                if (summary != null) {
                    val current = StudioProjectStorage.loadSavedProjects(context).filterNot { it.id == summary.id }
                    StudioProjectStorage.restoreProject(context, summary, current)
                    saveItems(context, items(context).filterNot { it.id == item.id })
                    return true
                }
            }
            return false
        }
        val saved = File(item.savedPath)
        if (!saved.exists()) {
            saveItems(context, items(context).filterNot { it.id == item.id })
            return false
        }
        val target = File(item.originalPath)
        return try {
            target.parentFile?.let { if (!it.exists()) it.mkdirs() }
            if (target.exists()) target.delete()
            val moved = saved.renameTo(target) || (saved.copyTo(target, overwrite = true).let { saved.delete(); true })
            if (!moved) {
                false
            } else {
                if (item.savedPath2.isNotBlank() && item.originalPath2.isNotBlank()) {
                    runCatching {
                        val noteSaved = File(item.savedPath2)
                        val noteTarget = File(item.originalPath2)
                        if (noteSaved.exists()) {
                            noteTarget.parentFile?.let { if (!it.exists()) it.mkdirs() }
                            if (!noteSaved.renameTo(noteTarget)) {
                                noteSaved.copyTo(noteTarget, overwrite = true)
                                noteSaved.delete()
                            }
                        }
                    }
                }
                if (item.kind == KIND_PROJECT) {
                    val summary = summaryFromJson(item.projectJson)
                    if (summary != null) {
                        val current = StudioProjectStorage.loadSavedProjects(context).filterNot { it.id == summary.id }
                        StudioProjectStorage.restoreProject(context, summary, current)
                    }
                }
                saveItems(context, items(context).filterNot { it.id == item.id })
                true
            }
        } catch (_: Throwable) {
            false
        }
    }

    /** Deletes one thing for good. */
    fun purge(context: Context, item: BinnedItem): Boolean {
        val deleted = try {
            val saved = File(item.savedPath)
            if (item.savedPath2.isNotBlank()) {
                runCatching { File(item.savedPath2).takeIf { it.exists() }?.delete() }
            }
            !saved.exists() || saved.delete()
        } catch (_: Throwable) {
            false
        }
        if (deleted) saveItems(context, items(context).filterNot { it.id == item.id })
        return deleted
    }

    /** Empties the bin. Returns how many things went. */
    fun empty(context: Context): Int {
        val all = items(context)
        var gone = 0
        for (item in all) {
            val saved = File(item.savedPath)
            if (item.savedPath2.isNotBlank()) {
                runCatching { File(item.savedPath2).takeIf { it.exists() }?.delete() }
            }
            if (!saved.exists() || saved.delete()) gone++
        }
        saveItems(context, emptyList())
        return gone
    }
}
