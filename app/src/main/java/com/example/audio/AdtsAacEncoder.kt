package com.example.audio

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream

/**
 * Writes a raw AAC stream in ADTS framing, which is what a file named .aac is supposed to hold.
 * The .m4a path keeps using the MP4 muxer; this one skips the container entirely.
 *
 * The input is mono PCM; when channels is 2 the same sample is written to both channels, which
 * is the same expansion the WAV writer does.
 */
object AdtsAacEncoder {

    private val SAMPLE_RATE_INDEXES = intArrayOf(
        96000, 88200, 64000, 48000, 44100, 32000, 24000, 22050, 16000, 12000, 11025, 8000, 7350
    )

    private fun sampleRateIndex(sampleRate: Int): Int {
        val exact = SAMPLE_RATE_INDEXES.indexOf(sampleRate)
        if (exact >= 0) return exact
        var best = 4
        var bestDelta = Int.MAX_VALUE
        for (index in SAMPLE_RATE_INDEXES.indices) {
            val delta = kotlin.math.abs(SAMPLE_RATE_INDEXES[index] - sampleRate)
            if (delta < bestDelta) {
                bestDelta = delta
                best = index
            }
        }
        return best
    }

    /** Seven byte ADTS header, no CRC: syncword, profile, rate index, channel config, frame length. */
    fun adtsHeader(payloadBytes: Int, sampleRate: Int, channels: Int): ByteArray {
        val frameLength = payloadBytes + 7
        val profile = 1
        val frequencyIndex = sampleRateIndex(sampleRate)
        val channelConfig = channels.coerceIn(1, 2)
        return byteArrayOf(
            0xFF.toByte(),
            0xF1.toByte(),
            ((profile shl 6) or (frequencyIndex shl 2) or ((channelConfig shr 2) and 0x01)).toByte(),
            (((channelConfig and 0x03) shl 6) or ((frameLength shr 11) and 0x03)).toByte(),
            ((frameLength shr 3) and 0xFF).toByte(),
            (((frameLength and 0x07) shl 5) or 0x1F).toByte(),
            0xFC.toByte()
        )
    }

    fun encode(
        pcm: ShortArray,
        outFile: File,
        sampleRate: Int,
        channels: Int,
        bitrateBps: Int,
        // The right channel of a real stereo take. Null keeps the mono path exactly as it was.
        rightPcm: ShortArray? = null
    ): Boolean {
        if (pcm.isEmpty()) return false
        val channelCount = channels.coerceIn(1, 2)
        val second = rightPcm?.takeIf { it.size == pcm.size }
        var codec: MediaCodec? = null
        var output: BufferedOutputStream? = null
        var wroteAny = false
        try {
            val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channelCount)
            format.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            format.setInteger(MediaFormat.KEY_BIT_RATE, bitrateBps.coerceIn(16000, 320000))
            format.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384 * channelCount)
            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            output = BufferedOutputStream(FileOutputStream(outFile), 1 shl 16)
            val info = MediaCodec.BufferInfo()
            val bytesPerFrame = 2 * channelCount
            val chunkFrames = 2048
            var offsetFrames = 0
            var inputDone = false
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
                if (outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) continue
                if (outputIndex < 0) continue
                idleSpins = 0
                val outputBuffer = codec.getOutputBuffer(outputIndex)
                if (outputBuffer != null && info.size > 0 && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                    val payload = ByteArray(info.size)
                    outputBuffer.position(info.offset)
                    outputBuffer.limit(info.offset + info.size)
                    outputBuffer.get(payload)
                    output.write(adtsHeader(payload.size, sampleRate, channelCount))
                    output.write(payload)
                    wroteAny = true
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
        if (!wroteAny) {
            try {
                outFile.delete()
            } catch (_: Throwable) {
            }
        }
        return wroteAny
    }
}
