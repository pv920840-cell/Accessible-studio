package com.example.audio

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build

/**
 * Turns a recording into a work file, a piece at a time, so a long one is never held in memory.
 *
 * It reads the source with the same extractor and decoder the app already uses, but instead of
 * collecting the audio into one array it hands each piece to the writer, resampling as it goes.
 * The spoken progress is the position of the reader in the file, which is an honest fraction of
 * the work done.
 */
object LongRecordingDecoder {

    /**
     * Decodes [uri] into a work file. Returns null when the source cannot be streamed, so the
     * caller can fall back to the ordinary in-memory path.
     */
    fun decode(
        context: Context,
        uri: Uri,
        targetSampleRate: Int,
        title: String,
        onProgress: (Float) -> Unit = {}
    ): LongRecording? {
        var extractor: MediaExtractor? = null
        var codec: MediaCodec? = null
        var writer: LongRecording.Writer? = null
        var finished = false
        try {
            extractor = MediaExtractor()
            extractor.setDataSource(context, uri, null)

            var audioTrack = -1
            var trackFormat: MediaFormat? = null
            var mime = ""
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val candidate = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (candidate.startsWith("audio/")) {
                    audioTrack = i
                    trackFormat = format
                    mime = candidate
                    break
                }
            }
            if (audioTrack < 0 || trackFormat == null || mime.isBlank()) return null

            extractor.selectTrack(audioTrack)

            var sourceRate = if (trackFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                trackFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000)
            } else {
                targetSampleRate
            }
            var channelCount = if (trackFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                trackFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            } else {
                1
            }
            var pcmEncoding = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                trackFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)
            ) {
                trackFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
            } else {
                AudioFormat.ENCODING_PCM_16BIT
            }
            val totalUs = if (trackFormat.containsKey(MediaFormat.KEY_DURATION)) {
                try {
                    trackFormat.getLong(MediaFormat.KEY_DURATION)
                } catch (_: Throwable) {
                    0L
                }
            } else {
                0L
            }

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(trackFormat, null, null, 0)
            codec.start()

            writer = LongRecording.writer(context, targetSampleRate)
            var resampler: StreamingResampler? = null
            var resamplerRate = -1
            var scratch = ByteArray(16384)
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var idleLoops = 0
            var lastReported = -1

            while (!outputDone && idleLoops < 4000) {
                if (!inputDone) {
                    val inIndex = codec.dequeueInputBuffer(5000)
                    if (inIndex >= 0) {
                        val input = codec.getInputBuffer(inIndex)
                        if (input != null) {
                            input.clear()
                            val size = extractor.readSampleData(input, 0)
                            if (size < 0) {
                                codec.queueInputBuffer(inIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                val ptsUs = extractor.sampleTime.coerceAtLeast(0L)
                                codec.queueInputBuffer(inIndex, 0, size, ptsUs, 0)
                                extractor.advance()
                                if (totalUs > 0) {
                                    val percent = ((ptsUs * 100) / totalUs).toInt().coerceIn(0, 99)
                                    if (percent != lastReported) {
                                        lastReported = percent
                                        onProgress(percent / 100f)
                                    }
                                }
                            }
                        }
                    }
                }

                val outIndex = codec.dequeueOutputBuffer(info, 5000)
                when {
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFormat = codec.outputFormat
                        if (outFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sourceRate = outFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000)
                        }
                        if (outFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channelCount = outFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                            outFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)
                        ) {
                            pcmEncoding = outFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        }
                        idleLoops = 0
                    }
                    outIndex >= 0 -> {
                        idleLoops = 0
                        val output = codec.getOutputBuffer(outIndex)
                        if (output != null && info.size > 0) {
                            output.position(info.offset)
                            output.limit(info.offset + info.size)
                            if (scratch.size < info.size) scratch = ByteArray(info.size)
                            output.get(scratch, 0, info.size)
                            val mono = WavAudioProcessor.downmixPcmBytesToMono(
                                pcmBytes = scratch,
                                byteCount = info.size,
                                channelCount = channelCount,
                                pcmEncoding = pcmEncoding
                            )
                            if (mono.isNotEmpty()) {
                                if (resampler == null || resamplerRate != sourceRate) {
                                    resampler = StreamingResampler(sourceRate, targetSampleRate)
                                    resamplerRate = sourceRate
                                }
                                val target = writer
                                resampler?.process(mono, mono.size) { piece, count -> target.append(piece, count) }
                            }
                        }
                        codec.releaseOutputBuffer(outIndex, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                    else -> {
                        idleLoops++
                    }
                }
            }

            val tailWriter = writer
            resampler?.finish { piece, count -> tailWriter.append(piece, count) }
            onProgress(1f)
            val recording = writer.finish(title)
            finished = recording.sampleCount > 0L
            return if (finished) recording else null
        } catch (_: Throwable) {
            return null
        } finally {
            try { codec?.stop() } catch (_: Throwable) {}
            try { codec?.release() } catch (_: Throwable) {}
            try { extractor?.release() } catch (_: Throwable) {}
            if (!finished) {
                val abandoned = writer
                try { abandoned?.close() } catch (_: Throwable) {}
                try { abandoned?.file?.delete() } catch (_: Throwable) {}
            }
        }
    }

    /** The length of a source in milliseconds, or 0 when it cannot be read. */
    fun durationMs(context: Context, uri: Uri): Long {
        var extractor: MediaExtractor? = null
        return try {
            extractor = MediaExtractor()
            extractor.setDataSource(context, uri, null)
            var result = 0L
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/") && format.containsKey(MediaFormat.KEY_DURATION)) {
                    result = format.getLong(MediaFormat.KEY_DURATION) / 1000L
                    break
                }
            }
            result
        } catch (_: Throwable) {
            0L
        } finally {
            try { extractor?.release() } catch (_: Throwable) {}
        }
    }
}
