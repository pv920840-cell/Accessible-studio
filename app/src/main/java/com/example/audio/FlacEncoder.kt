package com.example.audio

import android.media.MediaCodec
import android.media.MediaFormat
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream

/**
 * Real FLAC export. Android has shipped a FLAC encoder since 4.1, but it only produces the
 * encoded frames and the STREAMINFO block; there is no FLAC muxer, so the container is written
 * here: the four byte fLaC marker, the STREAMINFO block the encoder hands back as csd-0, then
 * every encoded frame in order.
 */
object FlacEncoder {

    fun encode(
        pcm: ShortArray,
        outFile: File,
        sampleRate: Int,
        channels: Int,
        // The right channel of a real stereo take. Null keeps the mono path exactly as it was.
        rightPcm: ShortArray? = null
    ): Boolean {
        if (pcm.isEmpty()) return false
        val channelCount = channels.coerceIn(1, 2)
        val second = rightPcm?.takeIf { it.size == pcm.size }
        var codec: MediaCodec? = null
        var output: BufferedOutputStream? = null
        var wroteFrames = false
        try {
            val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_FLAC, sampleRate, channelCount)
            format.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384 * channelCount)
            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_FLAC)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            output = BufferedOutputStream(FileOutputStream(outFile), 1 shl 16)
            val info = MediaCodec.BufferInfo()
            val bytesPerFrame = 2 * channelCount
            val chunkFrames = 2048
            var offsetFrames = 0
            var inputDone = false
            var streamInfoWritten = false
            var idleSpins = 0
            while (idleSpins < 400) {
                if (!inputDone) {
                    val inputIndex = codec.dequeueInputBuffer(10_000L)
                    if (inputIndex >= 0) {
                        val inputBuffer = codec.getInputBuffer(inputIndex)
                        if (inputBuffer != null) {
                            inputBuffer.clear()
                            val remainingFrames = pcm.size - offsetFrames
                            if (remainingFrames <= 0) {
                                codec.queueInputBuffer(
                                    inputIndex,
                                    0,
                                    0,
                                    (offsetFrames.toLong() * 1_000_000L) / sampleRate,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                inputDone = true
                            } else {
                                val framesToWrite = minOf(chunkFrames, remainingFrames)
                                val byteCount = framesToWrite * bytesPerFrame
                                val target = ByteArray(byteCount)
                                for (frame in 0 until framesToWrite) {
                                    val leftSample = pcm[offsetFrames + frame].toInt()
                                    val rightSample = if (second != null) second[offsetFrames + frame].toInt() else leftSample
                                    for (channel in 0 until channelCount) {
                                        val sample = if (channel == 0) leftSample else rightSample
                                        val low = (sample and 0xFF).toByte()
                                        val high = ((sample shr 8) and 0xFF).toByte()
                                        target[frame * bytesPerFrame + channel * 2] = low
                                        target[frame * bytesPerFrame + channel * 2 + 1] = high
                                    }
                                }
                                inputBuffer.put(target, 0, byteCount)
                                codec.queueInputBuffer(
                                    inputIndex,
                                    0,
                                    byteCount,
                                    (offsetFrames.toLong() * 1_000_000L) / sampleRate,
                                    0
                                )
                                offsetFrames += framesToWrite
                            }
                        }
                    }
                }
                val outputIndex = codec.dequeueOutputBuffer(info, 10_000L)
                if (outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER) {
                    idleSpins++
                    continue
                }
                if (outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    if (!streamInfoWritten) {
                        val csd = codec.outputFormat.getByteBuffer("csd-0")
                        if (csd != null && csd.remaining() > 0) {
                            val block = ByteArray(csd.remaining())
                            csd.get(block)
                            output.write(byteArrayOf(0x66, 0x4C, 0x61, 0x43))
                            output.write(block)
                            streamInfoWritten = true
                        }
                    }
                    continue
                }
                if (outputIndex < 0) continue
                idleSpins = 0
                val outputBuffer = codec.getOutputBuffer(outputIndex)
                if (outputBuffer != null && info.size > 0 && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                    if (!streamInfoWritten) {
                        val csd = codec.outputFormat.getByteBuffer("csd-0")
                        if (csd != null && csd.remaining() > 0) {
                            val block = ByteArray(csd.remaining())
                            csd.get(block)
                            output.write(byteArrayOf(0x66, 0x4C, 0x61, 0x43))
                            output.write(block)
                            streamInfoWritten = true
                        }
                    }
                    val frame = ByteArray(info.size)
                    outputBuffer.position(info.offset)
                    outputBuffer.limit(info.offset + info.size)
                    outputBuffer.get(frame)
                    output.write(frame)
                    wroteFrames = true
                }
                val endOfStream = (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                codec.releaseOutputBuffer(outputIndex, false)
                if (endOfStream) break
            }
        } catch (t: Throwable) {
            return false
        } finally {
            try {
                output?.flush()
                output?.close()
            } catch (_: Throwable) {
            }
            try {
                codec?.stop()
            } catch (_: Throwable) {
            }
            try {
                codec?.release()
            } catch (_: Throwable) {
            }
        }
        if (!wroteFrames) {
            try {
                outFile.delete()
            } catch (_: Throwable) {
            }
        }
        return wroteFrames
    }
}
