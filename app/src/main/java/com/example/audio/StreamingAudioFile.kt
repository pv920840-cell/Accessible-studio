package com.example.audio

import android.content.Context
import android.net.Uri
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream

object StreamingAudioFile {

    const val BLOCK = 65536
    const val THRESHOLD_MINUTES = 20
    const val THRESHOLD_MS = THRESHOLD_MINUTES * 60_000L

    data class WavInfo(
        val sampleRate: Int,
        val channels: Int,
        val dataOffset: Long,
        val dataBytes: Long
    ) {
        val frameBytes: Int get() = (channels * 2).coerceAtLeast(2)
        val frames: Long get() = if (dataBytes <= 0L) 0L else dataBytes / frameBytes
        val durationMs: Long
            get() = if (sampleRate <= 0 || frames <= 0L) 0L
            else ((frames.toDouble() / sampleRate.toDouble()) * 1000.0).toLong().coerceAtLeast(1L)
    }

    interface BlockTransform {
        fun process(buf: ShortArray, count: Int, sampleRate: Int)
    }

    fun thresholdSamples(sampleRate: Int): Long {
        val sr = sampleRate.coerceAtLeast(8000).toLong()
        return THRESHOLD_MINUTES.toLong() * 60L * sr
    }

    fun isLongDuration(durationMs: Long): Boolean = durationMs > THRESHOLD_MS

    fun isLongFile(file: File): Boolean {
        val wav = info(file) ?: return false
        return wav.durationMs > THRESHOLD_MS
    }

    fun info(file: File): WavInfo? {
        if (!file.exists() || !file.isFile || file.length() < 44L) return null
        return try {
            val fileLen = file.length()
            BufferedInputStream(FileInputStream(file), 8192).use { input ->
                val riff = ByteArray(12)
                if (!readFully(input, riff, 0, 12)) return null
                if (!matchesAscii(riff, 0, "RIFF") || !matchesAscii(riff, 8, "WAVE")) return null

                var pos = 12L
                var foundFmt = false
                var audioFormat = 0
                var channels = 0
                var sampleRate = 0
                var bitsPerSample = 0
                var dataOffset = -1L
                var dataBytes = -1L
                val chunkHeader = ByteArray(8)
                val fmtBody = ByteArray(16)

                while (pos + 8L <= fileLen) {
                    if (!readFully(input, chunkHeader, 0, 8)) break
                    val chunkSize = readU32LE(chunkHeader, 4)
                    val isFmt = matchesAscii(chunkHeader, 0, "fmt ")
                    val isData = matchesAscii(chunkHeader, 0, "data")
                    val bodyPos = pos + 8L
                    val paddedSize = chunkSize + (chunkSize and 1L)

                    when {
                        isFmt -> {
                            if (chunkSize < 16L) return null
                            if (!readFully(input, fmtBody, 0, 16)) return null
                            audioFormat = readU16LE(fmtBody, 0)
                            channels = readU16LE(fmtBody, 2)
                            sampleRate = readU32LE(fmtBody, 4).toInt()
                            bitsPerSample = readU16LE(fmtBody, 14)
                            if (audioFormat != 1 || bitsPerSample != 16) return null
                            if (channels !in 1..8 || sampleRate !in 8000..192000) return null
                            foundFmt = true
                            val toSkip = paddedSize - 16L
                            if (toSkip > 0L && !skipFully(input, toSkip)) return null
                        }
                        isData -> {
                            dataOffset = bodyPos
                            dataBytes = minOf(chunkSize, (fileLen - bodyPos).coerceAtLeast(0L))
                            if (foundFmt) break
                            if (paddedSize > 0L && !skipFully(input, paddedSize)) break
                        }
                        else -> {
                            if (paddedSize > 0L && !skipFully(input, paddedSize)) break
                        }
                    }

                    val nextPos = bodyPos + paddedSize
                    if (nextPos <= pos) break
                    pos = nextPos
                }

                if (!foundFmt || dataOffset < 0L || dataBytes < 0L) return null
                WavInfo(
                    sampleRate = sampleRate,
                    channels = channels,
                    dataOffset = dataOffset,
                    dataBytes = dataBytes
                )
            }
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Runs a block transform over audio that is already in memory, one slice at a time, and says
     * how far along it has got after each slice. The transform keeps its own state between slices,
     * so this gives the same result as one long call, and a real percentage to speak instead of
     * elapsed seconds.
     */
    fun processInMemory(
        samples: ShortArray,
        sampleRate: Int,
        transform: BlockTransform,
        onProgress: (percent: Int) -> Unit
    ): ShortArray {
        if (samples.isEmpty()) return samples
        val out = samples.copyOf()
        val buffer = ShortArray(minOf(BLOCK, out.size))
        var position = 0
        var lastPercent = -1
        while (position < out.size) {
            val count = minOf(buffer.size, out.size - position)
            System.arraycopy(out, position, buffer, 0, count)
            transform.process(buffer, count, sampleRate)
            System.arraycopy(buffer, 0, out, position, count)
            position += count
            val percent = (position.toLong() * 100L / out.size).toInt()
            if (percent != lastPercent) {
                lastPercent = percent
                onProgress(percent)
            }
        }
        return out
    }

    fun process(input: File, output: File, transform: BlockTransform): Boolean {
        return processWithProgress(input, output, transform) {}
    }

    fun processWithProgress(
        input: File,
        output: File,
        transform: BlockTransform,
        onProgress: (percent: Int) -> Unit
    ): Boolean {
        val wav = info(input) ?: return false
        if (wav.channels != 1) return false
        return processWithProgress(input, output, { transform }, onProgress)
    }

    fun processWithProgress(
        input: File,
        output: File,
        transformFactory: () -> BlockTransform,
        onProgress: (percent: Int) -> Unit
    ): Boolean {
        val wav = info(input) ?: return false
        if (wav.channels !in 1..2) return false
        val sameFile = try {
            input.canonicalPath == output.canonicalPath
        } catch (_: Throwable) {
            input.absolutePath == output.absolutePath
        }
        if (sameFile) return false

        val frameBytes = wav.frameBytes
        val alignedBytes = (wav.dataBytes / frameBytes) * frameBytes
        val blockFrames = (BLOCK / wav.channels).coerceAtLeast(1)
        val blockSamples = blockFrames * wav.channels
        val blockBytes = blockSamples * 2
        val byteBuf = ByteArray(blockBytes)

        val isStereo = wav.channels == 2
        val monoBuf = if (!isStereo) ShortArray(blockSamples) else null
        val monoChain = if (!isStereo) transformFactory() else null
        val leftBuf = if (isStereo) ShortArray(blockFrames) else null
        val rightBuf = if (isStereo) ShortArray(blockFrames) else null
        val leftChain = if (isStereo) transformFactory() else null
        val rightChain = if (isStereo) transformFactory() else null

        try {
            output.parentFile?.mkdirs()
            BufferedInputStream(FileInputStream(input), 65536).use { ins ->
                if (!skipFully(ins, wav.dataOffset)) return false
                BufferedOutputStream(FileOutputStream(output), 65536).use { outs ->
                    outs.write(wavHeader(wav.sampleRate, wav.channels, alignedBytes))
                    var remaining = alignedBytes
                    var done = 0L
                    var lastPercent = -1

                    while (remaining > 0L) {
                        val rawWant = minOf(remaining, blockBytes.toLong()).toInt()
                        val want = (rawWant / frameBytes) * frameBytes
                        if (want <= 0) break

                        val read = readUpTo(ins, byteBuf, want)
                        val usableBytes = (read / frameBytes) * frameBytes
                        if (usableBytes <= 0) break

                        if (!isStereo) {
                            val shortBuf = monoBuf!!
                            val sampleCount = usableBytes / 2
                            var b = 0
                            var s = 0
                            while (s < sampleCount) {
                                val lo = byteBuf[b].toInt() and 0xFF
                                val hi = byteBuf[b + 1].toInt()
                                shortBuf[s] = ((hi shl 8) or lo).toShort()
                                b += 2
                                s++
                            }

                            monoChain!!.process(shortBuf, sampleCount, wav.sampleRate)

                            b = 0
                            s = 0
                            while (s < sampleCount) {
                                val v = shortBuf[s].toInt()
                                byteBuf[b] = (v and 0xFF).toByte()
                                byteBuf[b + 1] = ((v ushr 8) and 0xFF).toByte()
                                b += 2
                                s++
                            }
                        } else {
                            val lBuf = leftBuf!!
                            val rBuf = rightBuf!!
                            val frames = usableBytes / 4
                            var b = 0
                            var f = 0
                            while (f < frames) {
                                val lLo = byteBuf[b].toInt() and 0xFF
                                val lHi = byteBuf[b + 1].toInt()
                                lBuf[f] = ((lHi shl 8) or lLo).toShort()
                                val rLo = byteBuf[b + 2].toInt() and 0xFF
                                val rHi = byteBuf[b + 3].toInt()
                                rBuf[f] = ((rHi shl 8) or rLo).toShort()
                                b += 4
                                f++
                            }

                            leftChain!!.process(lBuf, frames, wav.sampleRate)
                            rightChain!!.process(rBuf, frames, wav.sampleRate)

                            b = 0
                            f = 0
                            while (f < frames) {
                                val lv = lBuf[f].toInt()
                                byteBuf[b] = (lv and 0xFF).toByte()
                                byteBuf[b + 1] = ((lv ushr 8) and 0xFF).toByte()
                                val rv = rBuf[f].toInt()
                                byteBuf[b + 2] = (rv and 0xFF).toByte()
                                byteBuf[b + 3] = ((rv ushr 8) and 0xFF).toByte()
                                b += 4
                                f++
                            }
                        }

                        outs.write(byteBuf, 0, usableBytes)
                        remaining -= usableBytes.toLong()
                        done += usableBytes.toLong()

                        if (alignedBytes > 0L) {
                            val pct = ((done * 100L) / alignedBytes).toInt().coerceIn(0, 100)
                            if (pct != lastPercent) {
                                lastPercent = pct
                                onProgress(pct)
                            }
                        }
                    }

                    if (lastPercent < 100) {
                        onProgress(100)
                    }
                    outs.flush()
                }
            }
            return true
        } catch (_: Throwable) {
            try {
                if (output.exists()) output.delete()
            } catch (_: Throwable) {
            }
            return false
        }
    }

    fun copyFile(source: File, target: File): Boolean {
        return copyFileWithProgress(source, target) {}
    }

    fun copyFileWithProgress(
        source: File,
        target: File,
        onProgress: (percent: Int) -> Unit
    ): Boolean {
        if (!source.exists() || !source.isFile) return false
        val sameFile = try {
            source.canonicalPath == target.canonicalPath
        } catch (_: Throwable) {
            source.absolutePath == target.absolutePath
        }
        if (sameFile) {
            onProgress(100)
            return true
        }
        return try {
            target.parentFile?.mkdirs()
            val total = source.length().coerceAtLeast(0L)
            val buf = ByteArray(BLOCK)
            var done = 0L
            var lastPct = -1
            BufferedInputStream(FileInputStream(source), BLOCK).use { ins ->
                BufferedOutputStream(FileOutputStream(target), BLOCK).use { outs ->
                    while (true) {
                        val n = ins.read(buf)
                        if (n <= 0) break
                        outs.write(buf, 0, n)
                        done += n.toLong()
                        if (total > 0L) {
                            val pct = ((done * 100L) / total).toInt().coerceIn(0, 100)
                            if (pct != lastPct) {
                                lastPct = pct
                                onProgress(pct)
                            }
                        }
                    }
                    outs.flush()
                }
            }
            if (lastPct < 100) onProgress(100)
            true
        } catch (_: Throwable) {
            try {
                if (target.exists()) target.delete()
            } catch (_: Throwable) {
            }
            false
        }
    }

    fun copyUriToWorkingWavIfLong(
        context: Context,
        uri: Uri,
        workDir: File,
        baseNameHint: String = "audio"
    ): Pair<File, WavInfo>? {
        return try {
            if (uri.scheme == "file") {
                val src = uri.path?.let { File(it) } ?: return null
                val wav = info(src) ?: return null
                if (wav.channels !in 1..2 || !isLongDuration(wav.durationMs)) return null
                workDir.mkdirs()
                val safeName = baseNameHint.replace(Regex("[^A-Za-z0-9._-]"), "_").take(40).ifBlank { "audio" }
                val dest = File(workDir, "${safeName}_${System.currentTimeMillis()}.wav")
                if (!copyFile(src, dest)) return null
                val copiedInfo = info(dest) ?: run {
                    dest.delete()
                    return null
                }
                if (copiedInfo.channels !in 1..2 || !isLongDuration(copiedInfo.durationMs)) {
                    dest.delete()
                    return null
                }
                dest to copiedInfo
            } else {
                val probe = File.createTempFile("wav_probe_", ".tmp", context.cacheDir)
                val probeInfo = try {
                    context.contentResolver.openInputStream(uri)?.use { ins ->
                        val headerBuf = ByteArray(65536)
                        val got = readUpTo(ins, headerBuf, headerBuf.size)
                        if (got < 44 || !matchesAscii(headerBuf, 0, "RIFF") || !matchesAscii(headerBuf, 8, "WAVE")) {
                            return null
                        }
                        FileOutputStream(probe).use { it.write(headerBuf, 0, got) }
                    } ?: return null

                    val totalSize = try {
                        context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
                    } catch (_: Throwable) {
                        -1L
                    }
                    parseHeaderInfo(probe.readBytes(), totalSize)
                } finally {
                    try { probe.delete() } catch (_: Throwable) {}
                } ?: return null

                if (probeInfo.channels !in 1..2 || !isLongDuration(probeInfo.durationMs)) return null

                workDir.mkdirs()
                val safeName = baseNameHint.replace(Regex("[^A-Za-z0-9._-]"), "_").take(40).ifBlank { "audio" }
                val dest = File(workDir, "${safeName}_${System.currentTimeMillis()}.wav")
                val copied = context.contentResolver.openInputStream(uri)?.use { ins ->
                    BufferedOutputStream(FileOutputStream(dest), BLOCK).use { outs ->
                        val buf = ByteArray(BLOCK)
                        while (true) {
                            val n = ins.read(buf)
                            if (n <= 0) break
                            outs.write(buf, 0, n)
                        }
                        outs.flush()
                    }
                    true
                } ?: false

                if (!copied) {
                    try { dest.delete() } catch (_: Throwable) {}
                    return null
                }
                val finalInfo = info(dest) ?: run {
                    try { dest.delete() } catch (_: Throwable) {}
                    return null
                }
                if (finalInfo.channels !in 1..2 || !isLongDuration(finalInfo.durationMs)) {
                    try { dest.delete() } catch (_: Throwable) {}
                    return null
                }
                dest to finalInfo
            }
        } catch (_: Throwable) {
            null
        }
    }

    fun wavHeader(sampleRate: Int, channels: Int, dataBytes: Long): ByteArray {
        val h = ByteArray(44)
        val byteRate = sampleRate.toLong() * channels.toLong() * 2L
        val blockAlign = channels * 2
        val riffSize = (36L + dataBytes).coerceIn(36L, 0xFFFF_FFFFL)

        writeAscii(h, 0, "RIFF")
        writeU32LE(h, 4, riffSize)
        writeAscii(h, 8, "WAVE")
        writeAscii(h, 12, "fmt ")
        writeU32LE(h, 16, 16L)
        writeU16LE(h, 20, 1)
        writeU16LE(h, 22, channels)
        writeU32LE(h, 24, sampleRate.toLong())
        writeU32LE(h, 28, byteRate)
        writeU16LE(h, 32, blockAlign)
        writeU16LE(h, 34, 16)
        writeAscii(h, 36, "data")
        writeU32LE(h, 40, dataBytes.coerceIn(0L, 0xFFFF_FFFFL))
        return h
    }

    private fun parseHeaderInfo(bytes: ByteArray, knownTotalSize: Long): WavInfo? {
        if (bytes.size < 44) return null
        if (!matchesAscii(bytes, 0, "RIFF") || !matchesAscii(bytes, 8, "WAVE")) return null
        var pos = 12
        var foundFmt = false
        var audioFormat = 0
        var channels = 0
        var sampleRate = 0
        var bitsPerSample = 0
        var dataOffset = -1L
        var dataBytes = -1L
        while (pos + 8 <= bytes.size) {
            val chunkSize = readU32LE(bytes, pos + 4)
            val isFmt = matchesAscii(bytes, pos, "fmt ")
            val isData = matchesAscii(bytes, pos, "data")
            val bodyPos = pos + 8
            val paddedSize = chunkSize + (chunkSize and 1L)
            if (isFmt) {
                if (chunkSize < 16L || bodyPos + 16 > bytes.size) return null
                audioFormat = readU16LE(bytes, bodyPos)
                channels = readU16LE(bytes, bodyPos + 2)
                sampleRate = readU32LE(bytes, bodyPos + 4).toInt()
                bitsPerSample = readU16LE(bytes, bodyPos + 14)
                if (audioFormat != 1 || bitsPerSample != 16) return null
                if (channels !in 1..8 || sampleRate !in 8000..192000) return null
                foundFmt = true
            } else if (isData) {
                dataOffset = bodyPos.toLong()
                dataBytes = if (knownTotalSize > dataOffset) {
                    minOf(chunkSize, knownTotalSize - dataOffset)
                } else {
                    chunkSize
                }
                if (foundFmt) break
            }
            val next = bodyPos.toLong() + paddedSize
            if (next <= pos || next > bytes.size) break
            pos = next.toInt()
        }
        if (!foundFmt || dataOffset < 0L || dataBytes < 0L) return null
        return WavInfo(sampleRate, channels, dataOffset, dataBytes)
    }

    private fun readFully(ins: InputStream, dst: ByteArray, offset: Int, len: Int): Boolean {
        var total = 0
        while (total < len) {
            val n = ins.read(dst, offset + total, len - total)
            if (n <= 0) return false
            total += n
        }
        return true
    }

    private fun readUpTo(ins: InputStream, dst: ByteArray, maxLen: Int): Int {
        var total = 0
        while (total < maxLen) {
            val n = ins.read(dst, total, maxLen - total)
            if (n <= 0) break
            total += n
        }
        return total
    }

    private fun skipFully(ins: InputStream, count: Long): Boolean {
        var remaining = count
        val scratch = ByteArray(minOf(8192L, maxOf(1L, remaining)).toInt())
        while (remaining > 0L) {
            val skipped = ins.skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
            } else {
                val n = ins.read(scratch, 0, minOf(remaining, scratch.size.toLong()).toInt())
                if (n <= 0) return false
                remaining -= n.toLong()
            }
        }
        return true
    }

    private fun matchesAscii(buf: ByteArray, offset: Int, text: String): Boolean {
        if (offset + text.length > buf.size) return false
        for (i in text.indices) {
            if (buf[offset + i].toInt().toChar() != text[i]) return false
        }
        return true
    }

    private fun writeAscii(buf: ByteArray, offset: Int, text: String) {
        for (i in text.indices) {
            buf[offset + i] = text[i].code.toByte()
        }
    }

    private fun readU16LE(buf: ByteArray, offset: Int): Int {
        return (buf[offset].toInt() and 0xFF) or ((buf[offset + 1].toInt() and 0xFF) shl 8)
    }

    private fun readU32LE(buf: ByteArray, offset: Int): Long {
        return (buf[offset].toLong() and 0xFFL) or
            ((buf[offset + 1].toLong() and 0xFFL) shl 8) or
            ((buf[offset + 2].toLong() and 0xFFL) shl 16) or
            ((buf[offset + 3].toLong() and 0xFFL) shl 24)
    }

    private fun writeU16LE(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = (value and 0xFF).toByte()
        buf[offset + 1] = ((value ushr 8) and 0xFF).toByte()
    }

    private fun writeU32LE(buf: ByteArray, offset: Int, value: Long) {
        buf[offset] = (value and 0xFFL).toByte()
        buf[offset + 1] = ((value ushr 8) and 0xFFL).toByte()
        buf[offset + 2] = ((value ushr 16) and 0xFFL).toByte()
        buf[offset + 3] = ((value ushr 24) and 0xFFL).toByte()
    }
}
