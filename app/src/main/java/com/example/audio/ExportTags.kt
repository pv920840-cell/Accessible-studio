package com.example.audio

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Writes the name, the artist, the album and the track number into the file itself.
 *
 * The phone's music list can show a title without the file carrying one, but a file sent to someone
 * else only knows what is inside it. This puts the four details inside the file for the two formats
 * that need it most: an MP3 gets an ID3 tag at the front, and a FLAC gets a comment block after its
 * stream information. A WAV already carries them as RIFF text chunks, so it is left alone.
 *
 * Nothing here re-encodes audio; the samples are copied through untouched.
 */
object ExportTags {

    /** Adds the details to [file] when the format supports it. Safe to call on any file. */
    fun apply(file: File, extension: String, options: AudioExportOptions) {
        if (!file.exists() || file.length() <= 0L) return
        val title = options.title.trim()
        val artist = options.artist.trim()
        val album = options.album.trim()
        val track = options.trackNumber.trim()
        if (title.isEmpty() && artist.isEmpty() && album.isEmpty() && track.isEmpty()) return
        try {
            when (extension.lowercase()) {
                "mp3" -> writeId3(file, title, artist, album, track)
                "flac" -> writeFlacComment(file, title, artist, album, track)
                else -> Unit
            }
        } catch (_: Throwable) {
            // A tag that cannot be written must never cost someone their export.
        }
    }

    // ---- MP3: an ID3v2.3 tag at the front of the file ----

    private fun writeId3(file: File, title: String, artist: String, album: String, track: String) {
        val body = ByteArrayOutputStream()
        fun frame(id: String, value: String) {
            if (value.isEmpty()) return
            // UTF-16 with a byte order mark is what version 2.3 understands for any script.
            val text = ByteArrayOutputStream()
            text.write(0x01)
            text.write(0xFF)
            text.write(0xFE)
            for (ch in value) {
                text.write(ch.code and 0xFF)
                text.write((ch.code shr 8) and 0xFF)
            }
            val payload = text.toByteArray()
            body.write(id.toByteArray(Charsets.US_ASCII))
            body.write(be32(payload.size))
            body.write(byteArrayOf(0, 0))
            body.write(payload)
        }
        frame("TIT2", title)
        frame("TPE1", artist)
        frame("TALB", album)
        frame("TRCK", track)
        val payload = body.toByteArray()
        if (payload.isEmpty()) return
        val header = ByteArrayOutputStream()
        header.write("ID3".toByteArray(Charsets.US_ASCII))
        header.write(3)
        header.write(0)
        header.write(0)
        header.write(syncSafe(payload.size))
        replaceWithPrefix(file, header.toByteArray() + payload)
    }

    // ---- FLAC: a Vorbis comment block, written after the stream information ----

    private fun writeFlacComment(file: File, title: String, artist: String, album: String, track: String) {
        val raf = RandomAccessFile(file, "r")
        val header = ByteArray(4)
        if (raf.read(header) != 4 || String(header, Charsets.US_ASCII) != "fLaC") {
            raf.close()
            return
        }
        val blocks = ArrayList<Triple<Int, Boolean, ByteArray>>()
        var last = false
        while (!last) {
            val first = raf.read()
            if (first < 0) break
            last = (first and 0x80) != 0
            val type = first and 0x7F
            val lengthBytes = ByteArray(3)
            if (raf.read(lengthBytes) != 3) break
            val length = ((lengthBytes[0].toInt() and 0xFF) shl 16) or
                ((lengthBytes[1].toInt() and 0xFF) shl 8) or
                (lengthBytes[2].toInt() and 0xFF)
            val data = ByteArray(length)
            if (raf.read(data) != length) break
            blocks.add(Triple(type, last, data))
        }
        val audioStart = raf.filePointer
        raf.close()
        if (blocks.isEmpty()) return

        val comment = vorbisComment(title, artist, album, track)
        val rebuilt = ArrayList<Triple<Int, Boolean, ByteArray>>()
        var replaced = false
        for (block in blocks) {
            if (block.first == 4) {
                rebuilt.add(Triple(4, block.second, comment))
                replaced = true
            } else {
                rebuilt.add(block)
            }
        }
        if (!replaced) {
            val streamInfo = rebuilt.removeAt(0)
            rebuilt.add(0, streamInfo)
            rebuilt.add(1, Triple(4, false, comment))
            // The block that used to be last is no longer last.
            val oldLastIndex = rebuilt.indexOfLast { it.second }
            if (oldLastIndex >= 0) {
                val entry = rebuilt[oldLastIndex]
                rebuilt[oldLastIndex] = Triple(entry.first, false, entry.third)
            }
        }

        val out = FileOutputStream(file.absolutePath + ".tags", false)
        try {
            out.write("fLaC".toByteArray(Charsets.US_ASCII))
            for (index in rebuilt.indices) {
                val block = rebuilt[index]
                val isLast = index == rebuilt.size - 1
                out.write((if (isLast) 0x80 else 0) or block.first)
                val size = block.third.size
                out.write((size shr 16) and 0xFF)
                out.write((size shr 8) and 0xFF)
                out.write(size and 0xFF)
                out.write(block.third)
            }
            val audio = RandomAccessFile(file, "r")
            audio.seek(audioStart)
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = audio.read(buffer)
                if (read <= 0) break
                out.write(buffer, 0, read)
            }
            audio.close()
        } finally {
            out.close()
        }
        val tagged = File(file.absolutePath + ".tags")
        if (tagged.exists() && tagged.length() > 0L) {
            if (file.delete()) tagged.renameTo(file) else tagged.delete()
        }
    }

    private fun vorbisComment(title: String, artist: String, album: String, track: String): ByteArray {
        val out = ByteArrayOutputStream()
        val vendor = "Accessible Studio".toByteArray(Charsets.UTF_8)
        out.write(le32(vendor.size))
        out.write(vendor)
        val entries = ArrayList<String>()
        if (title.isNotEmpty()) entries.add("TITLE=" + title)
        if (artist.isNotEmpty()) entries.add("ARTIST=" + artist)
        if (album.isNotEmpty()) entries.add("ALBUM=" + album)
        if (track.isNotEmpty()) entries.add("TRACKNUMBER=" + track)
        out.write(le32(entries.size))
        for (entry in entries) {
            val bytes = entry.toByteArray(Charsets.UTF_8)
            out.write(le32(bytes.size))
            out.write(bytes)
        }
        return out.toByteArray()
    }

    // ---- small helpers ----

    private fun replaceWithPrefix(file: File, prefix: ByteArray) {
        val tagged = File(file.absolutePath + ".tags")
        val out = FileOutputStream(tagged, false)
        try {
            out.write(prefix)
            val input = java.io.FileInputStream(file)
            try {
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    out.write(buffer, 0, read)
                }
            } finally {
                input.close()
            }
        } finally {
            out.close()
        }
        if (tagged.exists() && tagged.length() > 0L) {
            if (file.delete()) tagged.renameTo(file) else tagged.delete()
        }
    }

    private fun be32(value: Int): ByteArray =
        ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(value).array()

    private fun le32(value: Int): ByteArray =
        ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array()

    private fun syncSafe(value: Int): ByteArray = byteArrayOf(
        ((value shr 21) and 0x7F).toByte(),
        ((value shr 14) and 0x7F).toByte(),
        ((value shr 7) and 0x7F).toByte(),
        (value and 0x7F).toByte()
    )
}
