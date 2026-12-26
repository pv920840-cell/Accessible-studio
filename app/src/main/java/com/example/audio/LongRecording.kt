package com.example.audio

import android.content.Context
import java.io.BufferedOutputStream
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile

/**
 * A recording that lives in a file instead of in memory.
 *
 * Everything the editor used to get from one big array comes from here instead: the length, the
 * rate, and any stretch of audio it asks for. Reading a stretch copies it out, writing puts it
 * back, and nothing ever holds the whole recording, so an hour costs the same as a minute.
 *
 * The work file is raw samples, two bytes each, mono, at the recording's own rate. It is made in
 * the app's own storage and deleted when the recording is closed. A recording opened in place over
 * an existing WAV file carries its sample-data offset and is never deleted by this class.
 */
class LongRecording private constructor(
    val file: File,
    val sampleRate: Int,
    val sampleCount: Long,
    val title: String,
    private val dataOffset: Long = 0L,
    private val ownsFile: Boolean = true
) {

    val durationMs: Long
        get() = if (sampleRate > 0) sampleCount * 1000L / sampleRate.toLong() else 0L

    /** Copies [count] samples starting at [startSample] into [into]. Returns how many were read. */
    fun read(startSample: Long, into: ShortArray, count: Int = into.size): Int {
        if (count <= 0 || sampleRate <= 0) return 0
        val start = startSample.coerceIn(0L, sampleCount)
        val wanted = minOf(count.toLong(), sampleCount - start).toInt()
        if (wanted <= 0) return 0
        RandomAccessFile(file, "r").use { input ->
            input.seek(dataOffset + start * 2L)
            val bytes = ByteArray(wanted * 2)
            var read = 0
            while (read < bytes.size) {
                val got = input.read(bytes, read, bytes.size - read)
                if (got <= 0) break
                read += got
            }
            val pairs = read / 2
            for (i in 0 until pairs) {
                val low = bytes[i * 2].toInt() and 0xFF
                val high = bytes[i * 2 + 1].toInt()
                into[i] = ((high shl 8) or low).toShort()
            }
            return pairs
        }
    }

    /** Puts [count] samples from [data] back into the file at [startSample]. */
    fun write(startSample: Long, data: ShortArray, count: Int = data.size) {
        if (count <= 0) return
        RandomAccessFile(file, "rw").use { output ->
            output.seek(dataOffset + startSample.coerceAtLeast(0L) * 2L)
            val bytes = ByteArray(count * 2)
            for (i in 0 until count) {
                val value = data[i].toInt()
                bytes[i * 2] = (value and 0xFF).toByte()
                bytes[i * 2 + 1] = ((value shr 8) and 0xFF).toByte()
            }
            output.write(bytes, 0, bytes.size)
        }
    }

    /** Copies the whole recording into [target] in pieces, for a save that must not load it all. */
    fun copyTo(target: File) {
        target.parentFile?.mkdirs()
        val buffer = ByteArray(256 * 1024)
        var remaining = sampleCount * 2L
        RandomAccessFile(file, "r").use { input ->
            input.seek(dataOffset)
            BufferedOutputStream(FileOutputStream(target), buffer.size).use { output ->
                while (remaining > 0L) {
                    val want = minOf(buffer.size.toLong(), remaining).toInt()
                    val read = input.read(buffer, 0, want)
                    if (read <= 0) break
                    output.write(buffer, 0, read)
                    remaining -= read.toLong()
                }
                output.flush()
            }
        }
    }

    /** Writes the recording into [target] as a 16-bit mono WAV, copying the samples in pieces. */
    fun saveWav(target: File) {
        val dataBytes = sampleCount * 2L
        if (dataBytes > Int.MAX_VALUE.toLong() - 64L) {
            throw IllegalStateException("the recording is too long for a single WAV file")
        }
        target.parentFile?.mkdirs()
        var remaining = dataBytes
        BufferedOutputStream(FileOutputStream(target), 256 * 1024).use { output ->
            output.write(wavHeader(dataBytes))
            RandomAccessFile(file, "r").use { input ->
                input.seek(dataOffset)
                val buffer = ByteArray(256 * 1024)
                while (remaining > 0L) {
                    val want = minOf(buffer.size.toLong(), remaining).toInt()
                    val read = input.read(buffer, 0, want)
                    if (read <= 0) break
                    output.write(buffer, 0, read)
                    remaining -= read.toLong()
                }
            }
            output.flush()
        }
    }

    private fun wavHeader(dataBytes: Long): ByteArray {
        val header = ByteArray(44)
        fun putAscii(offset: Int, text: String) {
            for (i in text.indices) header[offset + i] = text[i].code.toByte()
        }
        fun putInt(offset: Int, value: Int) {
            header[offset] = (value and 0xFF).toByte()
            header[offset + 1] = ((value shr 8) and 0xFF).toByte()
            header[offset + 2] = ((value shr 16) and 0xFF).toByte()
            header[offset + 3] = ((value shr 24) and 0xFF).toByte()
        }
        putAscii(0, "RIFF")
        putInt(4, (36L + dataBytes).toInt())
        putAscii(8, "WAVEfmt ")
        putInt(16, 16)
        putInt(20, 1)
        putInt(22, 1)
        putInt(24, sampleRate)
        putInt(28, sampleRate * 2)
        putInt(32, 2)
        putInt(34, 16)
        putAscii(36, "data")
        putInt(40, dataBytes.toInt())
        return header
    }

    // ---------------------------------------------------------------- edits on a long recording
    // Each of these builds a new work file from this one, so an hour-long recording is never held
    // in memory: the samples are copied across in small pieces.

    private fun copyRangeTo(writer: Writer, fromSample: Long, toSample: Long) {
        val buffer = ShortArray(64 * 1024)
        var position = fromSample.coerceAtLeast(0L)
        val end = toSample.coerceAtMost(sampleCount)
        while (position < end) {
            val want = minOf(buffer.size.toLong(), end - position).toInt()
            val got = read(position, buffer, want)
            if (got <= 0) break
            writer.append(buffer, got)
            position += got.toLong()
        }
    }

    private fun appendSilence(writer: Writer, samples: Long) {
        val buffer = ShortArray(64 * 1024)
        var left = samples
        while (left > 0L) {
            val take = minOf(buffer.size.toLong(), left).toInt()
            writer.append(buffer, take)
            left -= take.toLong()
        }
    }

    /** A new recording holding only the marked stretch. */
    fun trimmed(context: Context, startSample: Long, endSample: Long): LongRecording? {
        val from = startSample.coerceIn(0L, sampleCount)
        val to = endSample.coerceIn(from, sampleCount)
        if (to <= from) return null
        val writer = writer(context, sampleRate)
        copyRangeTo(writer, from, to)
        return writer.finish(title)
    }

    /** A new recording with the marked stretch taken out. */
    fun without(context: Context, startSample: Long, endSample: Long): LongRecording? {
        val from = startSample.coerceIn(0L, sampleCount)
        val to = endSample.coerceIn(from, sampleCount)
        if (to <= from) return null
        val writer = writer(context, sampleRate)
        copyRangeTo(writer, 0L, from)
        copyRangeTo(writer, to, sampleCount)
        return writer.finish(title)
    }

    /** A new recording with silence inserted at [atSample]. */
    fun withSilence(context: Context, atSample: Long, silenceSamples: Long): LongRecording? {
        if (silenceSamples <= 0L) return null
        val at = atSample.coerceIn(0L, sampleCount)
        val writer = writer(context, sampleRate)
        copyRangeTo(writer, 0L, at)
        appendSilence(writer, silenceSamples)
        copyRangeTo(writer, at, sampleCount)
        return writer.finish(title)
    }

    /** Turns the marked stretch to silence, in place. */
    fun mute(startSample: Long, endSample: Long) {
        val from = startSample.coerceIn(0L, sampleCount)
        val to = endSample.coerceIn(from, sampleCount)
        if (to <= from) return
        val zeros = ShortArray(64 * 1024)
        var position = from
        while (position < to) {
            val take = minOf(zeros.size.toLong(), to - position).toInt()
            write(position, zeros, take)
            position += take.toLong()
        }
    }

    /** Writes a stretch of this recording into [target] as a 16-bit mono WAV. */
    fun saveWavRange(target: File, startSample: Long, endSample: Long) {
        val from = startSample.coerceIn(0L, sampleCount)
        val to = endSample.coerceIn(from, sampleCount)
        if (to <= from) throw IllegalStateException("nothing to write")
        val dataBytes = (to - from) * 2L
        if (dataBytes > Int.MAX_VALUE.toLong() - 64L) {
            throw IllegalStateException("the stretch is too long for a single WAV file")
        }
        target.parentFile?.mkdirs()
        BufferedOutputStream(FileOutputStream(target), 256 * 1024).use { output ->
            output.write(wavHeader(dataBytes))
            val buffer = ShortArray(64 * 1024)
            val bytes = ByteArray(buffer.size * 2)
            var position = from
            while (position < to) {
                val want = minOf(buffer.size.toLong(), to - position).toInt()
                val got = read(position, buffer, want)
                if (got <= 0) break
                for (i in 0 until got) {
                    val value = buffer[i].toInt()
                    bytes[i * 2] = (value and 0xFF).toByte()
                    bytes[i * 2 + 1] = ((value shr 8) and 0xFF).toByte()
                }
                output.write(bytes, 0, got * 2)
                position += got.toLong()
            }
            output.flush()
        }
    }

    fun delete(): Boolean {
        if (!ownsFile) return false
        return try {
            file.delete()
        } catch (_: Throwable) {
            false
        }
    }

    /** Appends decoded pieces to a new work file, then hands back the finished recording. */
    class Writer internal constructor(
        private val target: File,
        private val sampleRate: Int
    ) : Closeable {

        val file: File get() = target
        private val out = BufferedOutputStream(FileOutputStream(target), 256 * 1024)
        private val bytes = ByteArray(64 * 1024)
        private var written = 0L
        private var closed = false

        val sampleCount: Long get() = written

        fun append(chunk: ShortArray, count: Int = chunk.size) {
            if (count <= 0 || closed) return
            var offset = 0
            while (offset < count) {
                val take = minOf(count - offset, bytes.size / 2)
                for (i in 0 until take) {
                    val value = chunk[offset + i].toInt()
                    bytes[i * 2] = (value and 0xFF).toByte()
                    bytes[i * 2 + 1] = ((value shr 8) and 0xFF).toByte()
                }
                out.write(bytes, 0, take * 2)
                offset += take
                written += take.toLong()
            }
        }

        /** Closes the file and returns the recording it holds. */
        fun finish(title: String): LongRecording {
            close()
            return LongRecording(target, sampleRate, written, title)
        }

        override fun close() {
            if (closed) return
            closed = true
            try {
                out.flush()
            } catch (_: Throwable) {
            }
            try {
                out.close()
            } catch (_: Throwable) {
            }
        }
    }

    companion object {

        /**
         * Recordings longer than this keep the old path, in memory. It is set so that anything
         * that fits comfortably on a phone today behaves exactly as it does now.
         */
        const val THRESHOLD_MINUTES = 20

        fun thresholdSamples(sampleRate: Int): Long =
            THRESHOLD_MINUTES.toLong() * 60L * sampleRate.toLong()

        fun isLong(sampleCount: Long, sampleRate: Int): Boolean =
            sampleRate > 0 && sampleCount > thresholdSamples(sampleRate)

        fun isLong(durationMs: Long): Boolean =
            durationMs > THRESHOLD_MINUTES.toLong() * 60_000L

        private fun workDirectory(context: Context): File =
            File(context.filesDir, "long_audio").apply { mkdirs() }

        /** A fresh work file, and the writer that fills it. */
        fun writer(context: Context, sampleRate: Int): Writer {
            val directory = workDirectory(context)
            val file = File(directory, "recording_" + System.currentTimeMillis() + ".pcm")
            return Writer(file, sampleRate)
        }

        fun open(file: File, sampleRate: Int, title: String): LongRecording? {
            if (!file.isFile) return null
            val samples = file.length() / 2L
            if (samples <= 0L) return null
            return LongRecording(file, sampleRate, samples, title)
        }

        /** Opens an existing 16-bit mono WAV file in place without copying or taking ownership. */
        fun openWav(
            file: File,
            sampleRate: Int,
            sampleCount: Long,
            dataOffset: Long,
            title: String
        ): LongRecording? {
            if (!file.isFile || sampleRate <= 0 || sampleCount <= 0L || dataOffset < 0L) return null
            if (sampleCount > (file.length() - dataOffset) / 2L) return null
            return LongRecording(
                file = file,
                sampleRate = sampleRate,
                sampleCount = sampleCount,
                title = title,
                dataOffset = dataOffset,
                ownsFile = false
            )
        }

        /** Removes any work files left behind by a run that ended badly. */
        fun clearStale(context: Context, keep: File?) {
            try {
                val directory = workDirectory(context)
                val files = directory.listFiles() ?: return
                for (file in files) {
                    if (keep != null && file.absolutePath == keep.absolutePath) continue
                    file.delete()
                }
            } catch (_: Throwable) {
            }
        }
    }
}
