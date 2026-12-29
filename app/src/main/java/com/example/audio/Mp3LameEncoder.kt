package com.example.audio

import com.github.axet.lamejni.Lame
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream

/**
 * Real MP3 export through the LAME library.
 *
 * Android has no MP3 encoder of its own, so this wraps com.github.axet:lame:1.0.9 (LAME 3.100,
 * LGPL). The library loads its native code in a static initialiser, so anything that can go wrong
 * with it happens on the first construction: every call is wrapped, and a failure returns false
 * so the caller can save a real WAV instead of a broken file.
 */
object Mp3LameEncoder {

    const val UNAVAILABLE_MESSAGE = "MP3 encoder is not available on this phone, saved as WAV instead"

    fun isAvailable(): Boolean = try {
        Lame()
        true
    } catch (t: Throwable) {
        false
    }

    fun encode(
        pcm: ShortArray,
        outFile: File,
        sampleRate: Int,
        channels: Int,
        bitrateKbps: Int,
        // The right channel of a real stereo take. Null keeps the mono path exactly as it was.
        rightPcm: ShortArray? = null
    ): Boolean {
        if (pcm.isEmpty()) return false
        val channelCount = channels.coerceIn(1, 2)
        val second = rightPcm?.takeIf { it.size == pcm.size }
        var encoder: Lame? = null
        var output: BufferedOutputStream? = null
        try {
            val lame = Lame()
            encoder = lame
            lame.open(channelCount, sampleRate, bitrateKbps.coerceIn(64, 320), 2)
            output = BufferedOutputStream(FileOutputStream(outFile), 1 shl 16)
            val chunkSamples = 4096
            if (channelCount == 2 && second != null) {
                // The two real channels are interleaved a piece at a time, so a long stereo take
                // is never held in memory a second time.
                var position = 0
                while (position < pcm.size) {
                    val length = minOf(chunkSamples, pcm.size - position)
                    val block = ShortArray(length * 2)
                    for (k in 0 until length) {
                        block[k * 2] = pcm[position + k]
                        block[k * 2 + 1] = second[position + k]
                    }
                    val encoded = lame.encode(block, 0, block.size)
                    if (encoded != null && encoded.isNotEmpty()) output.write(encoded)
                    position += length
                }
            } else {
                val source = if (channelCount == 2) duplicateToStereo(pcm) else pcm
                var position = 0
                while (position < source.size) {
                    val length = minOf(chunkSamples, source.size - position)
                    val encoded = lame.encode(source, position, length)
                    if (encoded != null && encoded.isNotEmpty()) output.write(encoded)
                    position += length
                }
            }
            val tail = lame.close()
            encoder = null
            if (tail != null && tail.isNotEmpty()) output.write(tail)
            output.flush()
        } catch (t: Throwable) {
            try {
                outFile.delete()
            } catch (_: Throwable) {
            }
            return false
        } finally {
            try {
                output?.flush()
                output?.close()
            } catch (_: Throwable) {
            }
            try {
                encoder?.close()
            } catch (_: Throwable) {
            }
        }
        return outFile.exists() && outFile.length() > 0L
    }

    private fun duplicateToStereo(pcm: ShortArray): ShortArray {
        val stereo = ShortArray(pcm.size * 2)
        for (index in pcm.indices) {
            stereo[index * 2] = pcm[index]
            stereo[index * 2 + 1] = pcm[index]
        }
        return stereo
    }
}
