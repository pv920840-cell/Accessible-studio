package com.example.audio

import android.content.Context
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Takes, kept on disk so several passes at the same passage can be compared and the best stretch
 * of each can be used.
 *
 * A take is stored as raw samples with a small header, which needs no encoder and costs nothing to
 * read back. They live in the app's own folder, are never shared, and are deleted with the app.
 */
object Takes {

    private const val MAGIC = 0x4153544B // ASTK
    private const val HEADER_BYTES = 12

    /** The folder for one project's takes. */
    fun folder(context: Context, projectId: String): File {
        val safe = projectId.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "project" }
        val dir = File(File(context.filesDir, "takes"), safe)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    /** Every take for a project, oldest first. */
    fun list(context: Context, projectId: String): List<File> =
        folder(context, projectId)
            .listFiles()
            ?.filter { it.isFile && it.extension == "take" }
            ?.sortedBy { it.name }
            ?: emptyList()

    /** Saves one take and returns the file, or null when it could not be written. */
    fun save(context: Context, projectId: String, pcm: ShortArray, sampleRate: Int): File? {
        if (pcm.isEmpty()) return null
        val dir = folder(context, projectId)
        val existing = list(context, projectId).size
        val target = File(dir, "take_" + (existing + 1) + ".take")
        return try {
            DataOutputStream(FileOutputStream(target).buffered(65536)).use { out ->
                out.writeInt(MAGIC)
                out.writeInt(sampleRate)
                out.writeInt(pcm.size)
                for (sample in pcm) out.writeShort(sample.toInt())
            }
            target
        } catch (_: Throwable) {
            try {
                target.delete()
            } catch (_: Throwable) {
            }
            null
        }
    }

    /** Reads a take back, with the rate it was recorded at. */
    fun load(file: File): Pair<ShortArray, Int>? {
        if (!file.exists() || file.length() <= HEADER_BYTES) return null
        return try {
            DataInputStream(FileInputStream(file).buffered(65536)).use { input ->
                val magic = input.readInt()
                if (magic != MAGIC) return null
                val rate = input.readInt()
                val count = input.readInt()
                if (rate <= 0 || count <= 0) return null
                val pcm = ShortArray(count)
                for (i in 0 until count) pcm[i] = input.readShort()
                Pair(pcm, rate)
            }
        } catch (_: Throwable) {
            null
        }
    }

    /** A take's length in seconds, for a spoken label. Read from the file's size, not its audio. */
    fun seconds(file: File): Int {
        if (!file.exists() || file.length() <= HEADER_BYTES) return 0
        var rate = 44100
        var count = 0L
        try {
            DataInputStream(FileInputStream(file)).use { input ->
                input.readInt()
                rate = input.readInt().coerceAtLeast(1)
                count = input.readInt().toLong()
            }
        } catch (_: Throwable) {
            return 0
        }
        if (count <= 0L) return 0
        return (count / rate).toInt()
    }

    /** Deletes every take for a project. */
    fun clear(context: Context, projectId: String) {
        for (file in list(context, projectId)) {
            try {
                file.delete()
            } catch (_: Throwable) {
            }
        }
    }
}
