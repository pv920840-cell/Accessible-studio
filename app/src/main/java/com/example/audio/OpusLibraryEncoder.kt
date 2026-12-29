package com.example.audio

import com.github.axet.opusjni.Opus
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream

/**
 * Opus export through the app's own bundled libopus, wrapped in our own Ogg writer.
 *
 * The platform Opus encoder only exists from Android 10, so this is what makes Opus work on
 * older phones. The library loads its native code in a static initialiser, so a broken or
 * missing library fails on the first construction: everything is wrapped, and a failure returns
 * false so the caller can try the platform path and then fall back to a real WAV.
 */
object OpusLibraryEncoder {

    const val REQUIRED_SAMPLE_RATE = 48000
    const val FRAME_SAMPLES = 960
    const val PRE_SKIP = 312

    fun isAvailable(): Boolean = try {
        Opus()
        true
    } catch (t: Throwable) {
        false
    }

    fun encode(
        pcm: ShortArray,
        outFile: File,
        channels: Int,
        bitrateKbps: Int,
        // The right channel of a real stereo take. Null keeps the mono path exactly as it was.
        rightPcm: ShortArray? = null
    ): Boolean {
        if (pcm.isEmpty()) return false
        val channelCount = channels.coerceIn(1, 2)
        val second = rightPcm?.takeIf { it.size == pcm.size }
        var encoder: Opus? = null
        var stream: BufferedOutputStream? = null
        var wrotePacket = false
        try {
            val opus = Opus()
            encoder = opus
            opus.open(channelCount, REQUIRED_SAMPLE_RATE, bitrateKbps.coerceIn(32, 256))
            val output = BufferedOutputStream(FileOutputStream(outFile), 1 shl 16)
            stream = output
            val writer = OggOpusWriter.Writer(output, channelCount, PRE_SKIP, REQUIRED_SAMPLE_RATE)
            writer.start()
            val frameShorts = FRAME_SAMPLES * channelCount
            if (channelCount == 2 && second != null) {
                // Both real channels, interleaved one frame at a time.
                var position = 0
                val frameBuffer = ShortArray(frameShorts)
                while (position < pcm.size) {
                    val frames = minOf(FRAME_SAMPLES, pcm.size - position)
                    java.util.Arrays.fill(frameBuffer, 0)
                    for (k in 0 until frames) {
                        frameBuffer[k * 2] = pcm[position + k]
                        frameBuffer[k * 2 + 1] = second[position + k]
                    }
                    val packet = opus.encode(frameBuffer, 0, frameShorts)
                    if (packet != null && packet.isNotEmpty()) {
                        writer.writePacket(packet, FRAME_SAMPLES)
                        wrotePacket = true
                    }
                    position += frames
                }
            } else {
                val source = if (channelCount == 2) duplicateToStereo(pcm) else pcm
                var position = 0
                while (position + frameShorts <= source.size) {
                    val packet = opus.encode(source, position, frameShorts)
                    if (packet != null && packet.isNotEmpty()) {
                        writer.writePacket(packet, FRAME_SAMPLES)
                        wrotePacket = true
                    }
                    position += frameShorts
                }
                val remaining = source.size - position
                if (remaining > 0) {
                    val tail = ShortArray(frameShorts)
                    System.arraycopy(source, position, tail, 0, remaining)
                    val packet = opus.encode(tail, 0, frameShorts)
                    if (packet != null && packet.isNotEmpty()) {
                        writer.writePacket(packet, FRAME_SAMPLES)
                        wrotePacket = true
                    }
                }
            }
            if (!wrotePacket) {
                try {
                    outFile.delete()
                } catch (_: Throwable) {
                }
                return false
            }
            writer.finish(pcm.size)
            output.flush()
        } catch (t: Throwable) {
            try {
                outFile.delete()
            } catch (_: Throwable) {
            }
            return false
        } finally {
            try {
                stream?.flush()
                stream?.close()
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
