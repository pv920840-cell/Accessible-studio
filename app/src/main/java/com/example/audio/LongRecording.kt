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
 * The work file is raw samples, two bytes each, mono or interleaved stereo, at the recording's own
 * rate. It is made in the app's own storage and deleted when the recording is closed. A recording
 * opened in place over an existing WAV file carries its sample-data offset and is never deleted by
 * this class. [sampleCount] counts frames (one sample per channel).
 */
class LongRecording private constructor(
    val file: File,
    val sampleRate: Int,
    val sampleCount: Long,
    val title: String,
    private val dataOffset: Long = 0L,
    private val ownsFile: Boolean = true,
    val channels: Int = 1
) {

    val frameBytes: Int
        get() = channels.coerceIn(1, 2) * 2

    val durationMs: Long
        get() = if (sampleRate > 0) sampleCount * 1000L / sampleRate.toLong() else 0L

    /** Copies [count] frames starting at [startSample] into [into]. Returns how many frames were read. */
    fun read(startSample: Long, into: ShortArray, count: Int = into.size / channels.coerceIn(1, 2)): Int {
        val ch = channels.coerceIn(1, 2)
        val fb = ch * 2
        if (count <= 0 || sampleRate <= 0) return 0
        val maxFrames = into.size / ch
        val start = startSample.coerceIn(0L, sampleCount)
        val wanted = minOf(count.toLong(), maxFrames.toLong(), sampleCount - start).toInt()
        if (wanted <= 0) return 0
        RandomAccessFile(file, "r").use { input ->
            input.seek(dataOffset + start * fb.toLong())
            val bytes = ByteArray(wanted * fb)
            var read = 0
            while (read < bytes.size) {
                val got = input.read(bytes, read, bytes.size - read)
                if (got <= 0) break
                read += got
            }
            val frames = read / fb
            val samples = frames * ch
            for (i in 0 until samples) {
                val low = bytes[i * 2].toInt() and 0xFF
                val high = bytes[i * 2 + 1].toInt()
                into[i] = ((high shl 8) or low).toShort()
            }
            return frames
        }
    }

    /** Puts [count] frames from [data] back into the file at [startSample]. */
    fun write(startSample: Long, data: ShortArray, count: Int = data.size / channels.coerceIn(1, 2)) {
        val ch = channels.coerceIn(1, 2)
        val fb = ch * 2
        val frames = minOf(count, data.size / ch)
        if (frames <= 0) return
        val samples = frames * ch
        RandomAccessFile(file, "rw").use { output ->
            output.seek(dataOffset + startSample.coerceAtLeast(0L) * fb.toLong())
            val bytes = ByteArray(samples * 2)
            for (i in 0 until samples) {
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
        var remaining = sampleCount * frameBytes.toLong()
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

    /** Writes the recording into [target] as a 16-bit PCM WAV, keeping its channel count. */
    fun saveWav(target: File) {
        val dataBytes = sampleCount * frameBytes.toLong()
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
        val ch = channels.coerceIn(1, 2)
        val fb = ch * 2
        val header = ByteArray(44)
        fun putAscii(offset: Int, text: String) {
            for (i in text.indices) header[offset + i] = text[i].code.toByte()
        }
        fun putShort(offset: Int, value: Int) {
            header[offset] = (value and 0xFF).toByte()
            header[offset + 1] = ((value shr 8) and 0xFF).toByte()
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
        putShort(20, 1)
        putShort(22, ch)
        putInt(24, sampleRate)
        putInt(28, sampleRate * fb)
        putShort(32, fb)
        putShort(34, 16)
        putAscii(36, "data")
        putInt(40, dataBytes.toInt())
        return header
    }

    // ---------------------------------------------------------------- edits on a long recording
    // Each of these builds a new work file from this one, so an hour-long recording is never held
    // in memory: the samples are copied across in small pieces.

    private fun copyRangeTo(writer: Writer, fromSample: Long, toSample: Long) {
        val ch = channels.coerceIn(1, 2)
        val bufferFrames = if (ch == 1) 64 * 1024 else 32 * 1024
        val buffer = ShortArray(bufferFrames * ch)
        var position = fromSample.coerceAtLeast(0L)
        val end = toSample.coerceAtMost(sampleCount)
        while (position < end) {
            val want = minOf(bufferFrames.toLong(), end - position).toInt()
            val got = read(position, buffer, want)
            if (got <= 0) break
            writer.append(buffer, got)
            position += got.toLong()
        }
    }

    private fun appendSilence(writer: Writer, samples: Long) {
        val ch = channels.coerceIn(1, 2)
        val bufferFrames = if (ch == 1) 64 * 1024 else 32 * 1024
        val buffer = ShortArray(bufferFrames * ch)
        var left = samples
        while (left > 0L) {
            val take = minOf(bufferFrames.toLong(), left).toInt()
            writer.append(buffer, take)
            left -= take.toLong()
        }
    }

    /** A new recording holding only the marked stretch. */
    fun trimmed(context: Context, startSample: Long, endSample: Long): LongRecording? {
        val from = startSample.coerceIn(0L, sampleCount)
        val to = endSample.coerceIn(from, sampleCount)
        if (to <= from) return null
        val writer = writer(context, sampleRate, channels)
        copyRangeTo(writer, from, to)
        return writer.finish(title)
    }

    /** A new recording with the marked stretch taken out. */
    fun without(context: Context, startSample: Long, endSample: Long): LongRecording? {
        val from = startSample.coerceIn(0L, sampleCount)
        val to = endSample.coerceIn(from, sampleCount)
        if (to <= from) return null
        val writer = writer(context, sampleRate, channels)
        copyRangeTo(writer, 0L, from)
        copyRangeTo(writer, to, sampleCount)
        return writer.finish(title)
    }

    /** A new recording with silence inserted at [atSample] frames. */
    fun withSilence(context: Context, atSample: Long, silenceSamples: Long): LongRecording? {
        if (silenceSamples <= 0L) return null
        val at = atSample.coerceIn(0L, sampleCount)
        val writer = writer(context, sampleRate, channels)
        copyRangeTo(writer, 0L, at)
        appendSilence(writer, silenceSamples)
        copyRangeTo(writer, at, sampleCount)
        return writer.finish(title)
    }

    /** Turns the marked stretch to silence, in place. */
    fun mute(startSample: Long, endSample: Long) {
        val ch = channels.coerceIn(1, 2)
        val from = startSample.coerceIn(0L, sampleCount)
        val to = endSample.coerceIn(from, sampleCount)
        if (to <= from) return
        val zeroFrames = if (ch == 1) 64 * 1024 else 32 * 1024
        val zeros = ShortArray(zeroFrames * ch)
        var position = from
        while (position < to) {
            val take = minOf(zeroFrames.toLong(), to - position).toInt()
            write(position, zeros, take)
            position += take.toLong()
        }
    }

    /** Writes a stretch of this recording into [target] as a 16-bit PCM WAV, keeping its channel count. */
    fun saveWavRange(target: File, startSample: Long, endSample: Long) {
        val ch = channels.coerceIn(1, 2)
        val fb = ch * 2
        val from = startSample.coerceIn(0L, sampleCount)
        val to = endSample.coerceIn(from, sampleCount)
        if (to <= from) throw IllegalStateException("nothing to write")
        val dataBytes = (to - from) * fb.toLong()
        if (dataBytes > Int.MAX_VALUE.toLong() - 64L) {
            throw IllegalStateException("the stretch is too long for a single WAV file")
        }
        target.parentFile?.mkdirs()
        BufferedOutputStream(FileOutputStream(target), 256 * 1024).use { output ->
            output.write(wavHeader(dataBytes))
            val bufferFrames = if (ch == 1) 64 * 1024 else 32 * 1024
            val buffer = ShortArray(bufferFrames * ch)
            val bytes = ByteArray(buffer.size * 2)
            var position = from
            while (position < to) {
                val want = minOf(bufferFrames.toLong(), to - position).toInt()
                val got = read(position, buffer, want)
                if (got <= 0) break
                val samples = got * ch
                for (i in 0 until samples) {
                    val value = buffer[i].toInt()
                    bytes[i * 2] = (value and 0xFF).toByte()
                    bytes[i * 2 + 1] = ((value shr 8) and 0xFF).toByte()
                }
                output.write(bytes, 0, got * fb)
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

    /** Appends decoded frames to a new work file, then hands back the finished recording. */
    class Writer internal constructor(
        private val target: File,
        private val sampleRate: Int,
        val channels: Int = 1
    ) : Closeable {

        val file: File get() = target
        private val ch = channels.coerceIn(1, 2)
        private val fb = ch * 2
        private val out = BufferedOutputStream(FileOutputStream(target), 256 * 1024)
        private val bytes = ByteArray(64 * 1024)
        private var written = 0L
        private var closed = false

        val sampleCount: Long get() = written

        /** Appends [count] frames from [chunk] (interleaved when [channels] is 2). */
        fun append(chunk: ShortArray, count: Int = chunk.size / ch) {
            val frames = minOf(count, chunk.size / ch)
            if (frames <= 0 || closed) return
            var offsetFrames = 0
            val maxChunkFrames = (bytes.size / fb).coerceAtLeast(1)
            while (offsetFrames < frames) {
                val takeFrames = minOf(frames - offsetFrames, maxChunkFrames)
                val baseSample = offsetFrames * ch
                val sampleCount = takeFrames * ch
                for (i in 0 until sampleCount) {
                    val value = chunk[baseSample + i].toInt()
                    bytes[i * 2] = (value and 0xFF).toByte()
                    bytes[i * 2 + 1] = ((value shr 8) and 0xFF).toByte()
                }
                out.write(bytes, 0, takeFrames * fb)
                offsetFrames += takeFrames
                written += takeFrames.toLong()
            }
        }

        /** Closes the file and returns the recording it holds. */
        fun finish(title: String): LongRecording {
            close()
            return LongRecording(target, sampleRate, written, title, dataOffset = 0L, ownsFile = true, channels = ch)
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
        fun writer(context: Context, sampleRate: Int, channels: Int = 1): Writer {
            val safeCh = channels.coerceIn(1, 2)
            val directory = workDirectory(context)
            val file = File(directory, "recording_" + System.currentTimeMillis() + ".pcm")
            return Writer(file, sampleRate, safeCh)
        }

        fun open(file: File, sampleRate: Int, title: String, channels: Int = 1): LongRecording? {
            if (!file.isFile || channels !in 1..2) return null
            val fb = channels * 2L
            val frames = file.length() / fb
            if (frames <= 0L) return null
            return LongRecording(file, sampleRate, frames, title, dataOffset = 0L, ownsFile = true, channels = channels)
        }

        /** Opens an existing 16-bit mono or stereo WAV file in place without copying or taking ownership. */
        fun openWav(
            file: File,
            sampleRate: Int,
            sampleCount: Long,
            dataOffset: Long,
            title: String,
            channels: Int = 1
        ): LongRecording? {
            if (!file.isFile || sampleRate <= 0 || sampleCount <= 0L || dataOffset < 0L || channels !in 1..2) return null
            val fb = channels * 2L
            if (sampleCount > (file.length() - dataOffset) / fb) return null
            return LongRecording(
                file = file,
                sampleRate = sampleRate,
                sampleCount = sampleCount,
                title = title,
                dataOffset = dataOffset,
                ownsFile = false,
                channels = channels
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
