package com.example.audio

import android.media.MediaCodec
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import java.io.File

/**
 * Real Opus export in an Ogg container. Both the platform Opus encoder and the Ogg muxer
 * arrived in Android 10 (API 29), so anything older falls back to another format.
 */
object OpusOggEncoder {

    const val MIN_API = 29

    fun isSupported(): Boolean = Build.VERSION.SDK_INT >= MIN_API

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
        if (!isSupported()) return false
        val channelCount = channels.coerceIn(1, 2)
        val second = rightPcm?.takeIf { it.size == pcm.size }
        var codec: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var trackIndex = -1
        var muxerStarted = false
        var wroteAny = false
        try {
            val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_OPUS, sampleRate, channelCount)
            format.setInteger(MediaFormat.KEY_BIT_RATE, bitrateKbps.coerceIn(32, 256) * 1000)
            format.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384 * channelCount)
            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_OPUS)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_OGG)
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
                if (outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    if (!muxerStarted) {
                        trackIndex = muxer.addTrack(codec.outputFormat)
                        muxer.start()
                        muxerStarted = true
                    }
                    continue
                }
                if (outputIndex < 0) continue
                idleSpins = 0
                val outputBuffer = codec.getOutputBuffer(outputIndex)
                if (outputBuffer != null && info.size > 0 && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                    if (!muxerStarted) {
                        trackIndex = muxer.addTrack(codec.outputFormat)
                        muxer.start()
                        muxerStarted = true
                    }
                    muxer.writeSampleData(trackIndex, outputBuffer, info)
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
                if (muxerStarted) muxer?.stop()
            } catch (_: Throwable) {
            }
            try {
                muxer?.release()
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
