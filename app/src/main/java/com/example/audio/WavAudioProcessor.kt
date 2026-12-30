package com.example.audio

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import com.example.storage.StorageExportManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.BufferedOutputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.min


enum class DemoAudioType(val displayName: String) {
    VOICE_SAMPLE("Voiceover Demo"),
    GUITAR_CHORD("Acoustic Guitar Demo"),
    SYNTH_BEAT("Studio Synth Demo")
}

data class BgTrackConfig(
    val volume: Float = 0.5f,
    val loop: Boolean = true,
    val startOffsetMs: Long = 0L
)

data class AudioEditSettings(
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 0L,
    val masterVolume: Float = 1.0f,
    val fadeInMs: Long = 0L,
    val fadeOutMs: Long = 0L,
    val speedMultiplier: Float = 1.0f,
    val eqPreset: EqPreset = EqPreset.NORMAL,
    val echoEnabled: Boolean = false,
    val echoDelayMs: Long = 320L,
    val echoFeedback: Float = 0.35f,
    val echoMix: Float = 0.4f,
    val reverbEnabled: Boolean = false,
    val reverbRoomSize: Float = 0.5f,
    val reverbDamping: Float = 0.4f,
    val reverbMix: Float = 0.35f,
    val noiseReductionEnabled: Boolean = false,
    val noiseReductionIntensity: Float = 0.5f,
    val noiseThresholdDb: Float = -35f,
    val noiseReductionDb: Float = 14f,
    val noiseSmoothing: Float = 0.45f,
    val noiseVoiceFocus: Boolean = true,
    val noiseBypass: Boolean = false,
    val noiseFftSize: Int = 2048,
    val noiseGateEnabled: Boolean = false,
    val noiseGateThreshold: Float = 0.05f,
    val bassBoost: Float = 0f,
    val trebleBoost: Float = 0f,
    val isReversed: Boolean = false,
    val studioFx: StudioFxSettings = StudioFxSettings()
) {
    fun effectiveDenoiseParams(): SpectralDenoiseParams {
        val base = SpectralDenoiseParams.fromLegacyIntensity(noiseReductionIntensity, noiseVoiceFocus)
        return SpectralDenoiseParams(
            thresholdDb = if (noiseThresholdDb != -35f) noiseThresholdDb else base.thresholdDb,
            reductionDb = if (noiseReductionDb != 14f) noiseReductionDb else base.reductionDb,
            smoothing = if (noiseSmoothing != 0.45f) noiseSmoothing else base.smoothing,
            voiceDialogueFocus = noiseVoiceFocus,
            fftSize = noiseFftSize
        ).clamped()
    }
}

data class AudioExportOptions(
    val sampleRate: Int = StudioAudioProcessor.SAMPLE_RATE,
    val bitDepth: Int = 16,
    val stereoOutput: Boolean = false,
    val bitrateKbps: Int = 192,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val trackNumber: String = "",
    /** Says the file's name and length at the very start of the exported audio. */
    val spokenSlate: Boolean = false
)

class WavAudioProcessor(val context: Context? = null) {

    companion object {
        fun downmixPcm16ToMono(
            pcmBytes: ByteArray,
            byteCount: Int,
            channelCount: Int
        ): ShortArray = downmixPcmBytesToMono(
            pcmBytes = pcmBytes,
            byteCount = byteCount,
            channelCount = channelCount,
            pcmEncoding = AudioFormat.ENCODING_PCM_16BIT
        )

        fun downmixPcmBytesToMono(
            pcmBytes: ByteArray,
            byteCount: Int,
            channelCount: Int,
            pcmEncoding: Int
        ): ShortArray {
            val safeBytes = byteCount.coerceIn(0, pcmBytes.size)
            val ch = channelCount.coerceAtLeast(1)
            return when (pcmEncoding) {
                AudioFormat.ENCODING_PCM_FLOAT -> {
                    val bytesPerFrame = 4 * ch
                    val frames = safeBytes / bytesPerFrame
                    val bb = ByteBuffer.wrap(pcmBytes, 0, frames * bytesPerFrame).order(ByteOrder.LITTLE_ENDIAN)
                    ShortArray(frames) {
                        var sum = 0f
                        for (c in 0 until ch) {
                            sum += bb.getFloat()
                        }
                        ((sum / ch) * 32767f).toInt().coerceIn(-32767, 32767).toShort()
                    }
                }
                else -> {
                    val bytesPerFrame = 2 * ch
                    val frames = safeBytes / bytesPerFrame
                    val bb = ByteBuffer.wrap(pcmBytes, 0, frames * bytesPerFrame).order(ByteOrder.LITTLE_ENDIAN)
                    ShortArray(frames) {
                        var sum = 0L
                        for (c in 0 until ch) {
                            sum += bb.getShort().toLong()
                        }
                        (sum / ch).toInt().coerceIn(-32767, 32767).toShort()
                    }
                }
            }
        }

        fun deinterleaveStereo(pcmBytes: ByteArray, byteCount: Int, channelCount: Int, pcmEncoding: Int): Pair<ShortArray, ShortArray>? {
            if (channelCount < 2) return null
            val safeBytes = byteCount.coerceIn(0, pcmBytes.size)
            if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
                val bpf = 4 * channelCount
                val frames = safeBytes / bpf
                if (frames <= 0) return null
                val bb = ByteBuffer.wrap(pcmBytes, 0, frames * bpf).order(ByteOrder.LITTLE_ENDIAN)
                val l = ShortArray(frames)
                val r = ShortArray(frames)
                for (i in 0 until frames) {
                    l[i] = (bb.float.coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                    r[i] = (bb.float.coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                    for (c in 2 until channelCount) bb.float
                }
                return l to r
            } else {
                val bpf = 2 * channelCount
                val frames = safeBytes / bpf
                if (frames <= 0) return null
                val bb = ByteBuffer.wrap(pcmBytes, 0, frames * bpf).order(ByteOrder.LITTLE_ENDIAN)
                val l = ShortArray(frames)
                val r = ShortArray(frames)
                for (i in 0 until frames) {
                    l[i] = bb.short
                    r[i] = bb.short
                    for (c in 2 until channelCount) bb.short
                }
                return l to r
            }
        }

        fun tryDecodeRiffWavDirect(file: File, targetSampleRate: Int = 44100): ShortArray? {
            return try {
                val fileLen = file.length()
                if (fileLen < 44L) return null
                java.io.BufferedInputStream(file.inputStream(), 16384).use { bis ->
                    val riffHdr = ByteArray(12)
                    if (bis.readNBytesCompat(riffHdr, 0, 12) < 12) return null
                    if (String(riffHdr, 0, 4, Charsets.US_ASCII) != "RIFF") return null
                    if (String(riffHdr, 8, 4, Charsets.US_ASCII) != "WAVE") return null

                    var audioFormat = 1
                    var channels = 1
                    var sampleRate = 44100
                    var bitsPerSample = 16
                    var dataSize = -1
                    var offset = 12L
                    val chunkHdr = ByteArray(8)
                    val chunkBb = ByteBuffer.wrap(chunkHdr).order(ByteOrder.LITTLE_ENDIAN)

                    while (offset + 8L <= fileLen) {
                        if (bis.readNBytesCompat(chunkHdr, 0, 8) < 8) break
                        offset += 8L
                        val chunkId = String(chunkHdr, 0, 4, Charsets.US_ASCII)
                        val chunkSize = chunkBb.getInt(4).toLong() and 0xFFFFFFFFL
                        if (chunkId == "fmt " && chunkSize >= 16L) {
                            val fmtLen = min(chunkSize, 1024L).toInt()
                            val fmtBuf = ByteArray(fmtLen)
                            if (bis.readNBytesCompat(fmtBuf, 0, fmtLen) < 16) return null
                            val fBb = ByteBuffer.wrap(fmtBuf).order(ByteOrder.LITTLE_ENDIAN)
                            audioFormat = fBb.getShort(0).toInt() and 0xFFFF
                            channels = fBb.getShort(2).toInt().coerceAtLeast(1)
                            sampleRate = fBb.getInt(4).coerceAtLeast(8000)
                            bitsPerSample = fBb.getShort(14).toInt() and 0xFFFF
                            val extraFmt = chunkSize - fmtLen + (chunkSize and 1L)
                            if (extraFmt > 0L) bis.skipFullyCompat(extraFmt)
                            offset += chunkSize + (chunkSize and 1L)
                        } else if (chunkId == "data") {
                            dataSize = min(chunkSize, (fileLen - offset).coerceAtLeast(0L))
                                .coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                            break
                        } else {
                            val skipLen = chunkSize + (chunkSize and 1L)
                            if (skipLen > 0L) bis.skipFullyCompat(skipLen)
                            offset += skipLen
                        }
                    }

                    if (dataSize <= 0) return null
                    val bytesPerSample = when {
                        audioFormat == 1 && bitsPerSample == 24 -> 3
                        audioFormat == 3 && bitsPerSample == 32 -> 4
                        else -> 2
                    }
                    val bytesPerFrame = bytesPerSample * channels
                    val totalFrames = dataSize / bytesPerFrame
                    if (totalFrames <= 0) return null

                    val raw = ShortArray(totalFrames)
                    val framesPerChunk = (16384 / bytesPerFrame).coerceIn(256, 4096)
                    val bufBytes = ByteArray(framesPerChunk * bytesPerFrame)
                    var framesRemaining = totalFrames
                    var outIdx = 0

                    while (framesRemaining > 0) {
                        val wantFrames = min(framesRemaining, framesPerChunk)
                        val wantBytes = wantFrames * bytesPerFrame
                        val readBytes = bis.readNBytesCompat(bufBytes, 0, wantBytes)
                        val gotFrames = readBytes / bytesPerFrame
                        if (gotFrames <= 0) break

                        when (bytesPerSample) {
                            3 -> {
                                for (f in 0 until gotFrames) {
                                    var sum = 0L
                                    for (c in 0 until channels) {
                                        val base = f * bytesPerFrame + c * 3
                                        val b0 = bufBytes[base].toInt() and 0xFF
                                        val b1 = bufBytes[base + 1].toInt() and 0xFF
                                        val b2 = bufBytes[base + 2].toInt()
                                        val sample24 = (b2 shl 16) or (b1 shl 8) or b0
                                        sum += (sample24 shr 8).toLong()
                                    }
                                    raw[outIdx++] = (sum / channels).toInt().coerceIn(-32767, 32767).toShort()
                                }
                            }
                            4 -> {
                                val fb = ByteBuffer.wrap(bufBytes, 0, gotFrames * bytesPerFrame).order(ByteOrder.LITTLE_ENDIAN)
                                for (f in 0 until gotFrames) {
                                    var sum = 0.0
                                    for (c in 0 until channels) {
                                        sum += fb.float.toDouble().coerceIn(-1.0, 1.0) * 32767.0
                                    }
                                    raw[outIdx++] = (sum / channels).toInt().coerceIn(-32767, 32767).toShort()
                                }
                            }
                            else -> {
                                val sb = ByteBuffer.wrap(bufBytes, 0, gotFrames * bytesPerFrame).order(ByteOrder.LITTLE_ENDIAN)
                                for (f in 0 until gotFrames) {
                                    var sum = 0L
                                    for (c in 0 until channels) {
                                        sum += sb.short.toLong()
                                    }
                                    raw[outIdx++] = (sum / channels).toInt().coerceIn(-32767, 32767).toShort()
                                }
                            }
                        }
                        framesRemaining -= gotFrames
                    }

                    val actual = if (outIdx < raw.size) raw.copyOf(outIdx) else raw
                    if (sampleRate != targetSampleRate && sampleRate > 0) {
                        StudioAudioProcessor.resamplePcmLinear(actual, sampleRate, targetSampleRate)
                    } else {
                        actual
                    }
                }
            } catch (_: Throwable) {
                null
            }
        }

        /**
         * Decodes a 2-channel RIFF WAV directly into separate left and right 16-bit PCM arrays.
         * Returns null if the file is not a valid stereo WAV so callers keep mono paths unchanged.
         */
        fun tryDecodeRiffWavDirectStereo(file: File, targetSampleRate: Int = 44100): Pair<ShortArray, ShortArray>? {
            return try {
                val fileLen = file.length()
                if (fileLen < 44L) return null
                java.io.BufferedInputStream(file.inputStream(), 16384).use { bis ->
                    val riffHdr = ByteArray(12)
                    if (bis.readNBytesCompat(riffHdr, 0, 12) < 12) return null
                    if (String(riffHdr, 0, 4, Charsets.US_ASCII) != "RIFF") return null
                    if (String(riffHdr, 8, 4, Charsets.US_ASCII) != "WAVE") return null

                    var audioFormat = 1
                    var channels = 1
                    var sampleRate = 44100
                    var bitsPerSample = 16
                    var dataSize = -1
                    var offset = 12L
                    val chunkHdr = ByteArray(8)
                    val chunkBb = ByteBuffer.wrap(chunkHdr).order(ByteOrder.LITTLE_ENDIAN)

                    while (offset + 8L <= fileLen) {
                        if (bis.readNBytesCompat(chunkHdr, 0, 8) < 8) break
                        offset += 8L
                        val chunkId = String(chunkHdr, 0, 4, Charsets.US_ASCII)
                        val chunkSize = chunkBb.getInt(4).toLong() and 0xFFFFFFFFL
                        if (chunkId == "fmt " && chunkSize >= 16L) {
                            val fmtLen = min(chunkSize, 1024L).toInt()
                            val fmtBuf = ByteArray(fmtLen)
                            if (bis.readNBytesCompat(fmtBuf, 0, fmtLen) < 16) return null
                            val fBb = ByteBuffer.wrap(fmtBuf).order(ByteOrder.LITTLE_ENDIAN)
                            audioFormat = fBb.getShort(0).toInt() and 0xFFFF
                            channels = fBb.getShort(2).toInt().coerceAtLeast(1)
                            sampleRate = fBb.getInt(4).coerceAtLeast(8000)
                            bitsPerSample = fBb.getShort(14).toInt() and 0xFFFF
                            val extraFmt = chunkSize - fmtLen + (chunkSize and 1L)
                            if (extraFmt > 0L) bis.skipFullyCompat(extraFmt)
                            offset += chunkSize + (chunkSize and 1L)
                        } else if (chunkId == "data") {
                            dataSize = min(chunkSize, (fileLen - offset).coerceAtLeast(0L))
                                .coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                            break
                        } else {
                            val skipLen = chunkSize + (chunkSize and 1L)
                            if (skipLen > 0L) bis.skipFullyCompat(skipLen)
                            offset += skipLen
                        }
                    }

                    if (channels != 2 || dataSize <= 0) return null
                    val bytesPerSample = when {
                        audioFormat == 1 && bitsPerSample == 24 -> 3
                        audioFormat == 3 && bitsPerSample == 32 -> 4
                        audioFormat == 1 && bitsPerSample == 16 -> 2
                        else -> return null
                    }
                    val bytesPerFrame = bytesPerSample * 2
                    val totalFrames = dataSize / bytesPerFrame
                    if (totalFrames <= 0) return null

                    val leftRaw = ShortArray(totalFrames)
                    val rightRaw = ShortArray(totalFrames)
                    val framesPerChunk = (16384 / bytesPerFrame).coerceIn(256, 4096)
                    val bufBytes = ByteArray(framesPerChunk * bytesPerFrame)
                    var framesRemaining = totalFrames
                    var outIdx = 0

                    while (framesRemaining > 0) {
                        val wantFrames = min(framesRemaining, framesPerChunk)
                        val wantBytes = wantFrames * bytesPerFrame
                        val readBytes = bis.readNBytesCompat(bufBytes, 0, wantBytes)
                        val gotFrames = readBytes / bytesPerFrame
                        if (gotFrames <= 0) break

                        when (bytesPerSample) {
                            3 -> {
                                for (f in 0 until gotFrames) {
                                    val baseL = f * bytesPerFrame
                                    val baseR = baseL + 3
                                    val l24 = (bufBytes[baseL + 2].toInt() shl 16) or
                                        ((bufBytes[baseL + 1].toInt() and 0xFF) shl 8) or
                                        (bufBytes[baseL].toInt() and 0xFF)
                                    val r24 = (bufBytes[baseR + 2].toInt() shl 16) or
                                        ((bufBytes[baseR + 1].toInt() and 0xFF) shl 8) or
                                        (bufBytes[baseR].toInt() and 0xFF)
                                    leftRaw[outIdx] = (l24 shr 8).coerceIn(-32767, 32767).toShort()
                                    rightRaw[outIdx] = (r24 shr 8).coerceIn(-32767, 32767).toShort()
                                    outIdx++
                                }
                            }
                            4 -> {
                                val fb = ByteBuffer.wrap(bufBytes, 0, gotFrames * bytesPerFrame).order(ByteOrder.LITTLE_ENDIAN)
                                for (f in 0 until gotFrames) {
                                    leftRaw[outIdx] = (fb.float.toDouble().coerceIn(-1.0, 1.0) * 32767.0).toInt().coerceIn(-32767, 32767).toShort()
                                    rightRaw[outIdx] = (fb.float.toDouble().coerceIn(-1.0, 1.0) * 32767.0).toInt().coerceIn(-32767, 32767).toShort()
                                    outIdx++
                                }
                            }
                            else -> {
                                val sb = ByteBuffer.wrap(bufBytes, 0, gotFrames * bytesPerFrame).order(ByteOrder.LITTLE_ENDIAN)
                                for (f in 0 until gotFrames) {
                                    leftRaw[outIdx] = sb.short
                                    rightRaw[outIdx] = sb.short
                                    outIdx++
                                }
                            }
                        }
                        framesRemaining -= gotFrames
                    }

                    val actualL = if (outIdx < leftRaw.size) leftRaw.copyOf(outIdx) else leftRaw
                    val actualR = if (outIdx < rightRaw.size) rightRaw.copyOf(outIdx) else rightRaw
                    if (actualL.isEmpty() || actualL.size != actualR.size) return null
                    if (sampleRate != targetSampleRate && sampleRate > 0) {
                        val resampledL = StudioAudioProcessor.resamplePcmLinear(actualL, sampleRate, targetSampleRate)
                        val resampledR = StudioAudioProcessor.resamplePcmLinear(actualR, sampleRate, targetSampleRate)
                        if (resampledL.isEmpty() || resampledL.size != resampledR.size) null else resampledL to resampledR
                    } else {
                        actualL to actualR
                    }
                }
            } catch (_: Throwable) {
                null
            }
        }

        private fun java.io.InputStream.readNBytesCompat(dst: ByteArray, offset: Int, length: Int): Int {
            var total = 0
            while (total < length) {
                val n = read(dst, offset + total, length - total)
                if (n <= 0) break
                total += n
            }
            return total
        }

        private fun java.io.InputStream.skipFullyCompat(count: Long) {
            var rem = count
            while (rem > 0L) {
                val skipped = skip(rem)
                if (skipped > 0L) {
                    rem -= skipped
                } else {
                    if (read() < 0) break
                    rem--
                }
            }
        }

        fun assembleAndResampleMonoChunks(
            monoChunks: List<ShortArray>,
            sourceSampleRate: Int,
            targetSampleRate: Int = StudioAudioProcessor.SAMPLE_RATE
        ): ShortArray {
            if (monoChunks.isEmpty()) return ShortArray(0)
            val totalSize = monoChunks.sumOf { it.size }
            if (totalSize <= 0) return ShortArray(0)
            val assembled = ShortArray(totalSize)
            var offset = 0
            for (chunk in monoChunks) {
                if (chunk.isNotEmpty()) {
                    System.arraycopy(chunk, 0, assembled, offset, chunk.size)
                    offset += chunk.size
                }
            }
            if (monoChunks is MutableList<ShortArray>) {
                monoChunks.clear()
            }
            return if (sourceSampleRate != targetSampleRate && sourceSampleRate > 0 && targetSampleRate > 0) {
                StudioAudioProcessor.resamplePcmLinear(assembled, sourceSampleRate, targetSampleRate)
            } else {
                assembled
            }
        }
    }

    suspend fun decodeUriToPcm(
        uri: Uri,
        targetSampleRate: Int = StudioAudioProcessor.SAMPLE_RATE,
        onProgress: (Float) -> Unit = {}
    ): ShortArray = withContext(Dispatchers.IO) {
        val ctx = context ?: throw IllegalStateException("Context required to decode URI")
        try {
            ctx.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                val fdFile = File("/proc/self/fd/${pfd.fd}")
                if (fdFile.exists()) {
                    tryDecodeRiffWavDirect(fdFile, targetSampleRate)?.let { return@withContext it }
                }
            }
        } catch (_: Throwable) {}

        // Direct MediaExtractor + MediaCodec pass (MP3, M4A, AAC, FLAC, OGG, OPUS, video audio)
        tryDecodeWithMediaExtractor(
            ctx, uri = uri, filePath = null, targetSampleRate = targetSampleRate, onProgress = onProgress
        )?.let {
            if (it.isNotEmpty()) {
                onProgress(1f)
                return@withContext it
            }
        }

        // Fallback: stream URI into cacheDir temp file and decode (handles non-seekable streams/providers)
        var temp: File? = null
        try {
            ctx.contentResolver.openInputStream(uri)?.use { input ->
                val stageFile = File.createTempFile("decode_", ".media", ctx.cacheDir)
                temp = stageFile
                stageFile.outputStream().use { out ->
                    input.copyTo(out)
                }
                tryDecodeRiffWavDirect(stageFile, targetSampleRate)?.let {
                    if (it.isNotEmpty()) return@withContext it
                }
                tryDecodeWithMediaExtractor(
                    ctx, uri = null, filePath = stageFile.absolutePath, targetSampleRate = targetSampleRate,
                    onProgress = onProgress
                )?.let {
                    if (it.isNotEmpty()) {
                        onProgress(1f)
                        return@withContext it
                    }
                }
            }
        } catch (_: Throwable) {
        } finally {
            try { temp?.delete() } catch (_: Throwable) {}
        }

        ShortArray(0)
    }

    /**
     * Decodes [uri] keeping left and right apart. Returns null for mono sources or any failure,
     * so callers fall back to the mono path.
     */
    suspend fun decodeUriToStereoPcm(
        uri: Uri,
        targetSampleRate: Int = StudioAudioProcessor.SAMPLE_RATE
    ): Pair<ShortArray, ShortArray>? = withContext(Dispatchers.IO) {
        val ctx = context ?: return@withContext null
        try {
            ctx.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                val fdFile = File("/proc/self/fd/${pfd.fd}")
                if (fdFile.exists()) {
                    tryDecodeRiffWavDirectStereo(fdFile, targetSampleRate)?.let { return@withContext it }
                }
            }
        } catch (_: Throwable) {}

        run {
            val leftChunks = ArrayList<ShortArray>()
            val rightChunks = ArrayList<ShortArray>()
            val rateOut = IntArray(1)
            val left = try {
                tryDecodeWithMediaExtractor(
                    ctx,
                    uri = uri,
                    filePath = null,
                    targetSampleRate = targetSampleRate,
                    rightChunks = rightChunks,
                    sourceRateOut = rateOut,
                    leftChunks = leftChunks
                )
            } catch (_: Throwable) {
                null
            }
            if (left != null && rightChunks.isNotEmpty()) {
                val srcRate = if (rateOut[0] >= 8000) rateOut[0] else targetSampleRate
                val right = assembleAndResampleMonoChunks(rightChunks, srcRate, targetSampleRate)
                if (left.isNotEmpty() && right.isNotEmpty() && left.size == right.size) {
                    return@withContext left to right
                }
            }
        }

        var temp: File? = null
        try {
            ctx.contentResolver.openInputStream(uri)?.use { input ->
                val stageFile = File.createTempFile("decode_stereo_", ".media", ctx.cacheDir)
                temp = stageFile
                stageFile.outputStream().use { out ->
                    input.copyTo(out)
                }
                tryDecodeRiffWavDirectStereo(stageFile, targetSampleRate)?.let { return@withContext it }
                val leftChunks = ArrayList<ShortArray>()
                val rightChunks = ArrayList<ShortArray>()
                val rateOut = IntArray(1)
                val left = tryDecodeWithMediaExtractor(
                    ctx,
                    uri = null,
                    filePath = stageFile.absolutePath,
                    targetSampleRate = targetSampleRate,
                    rightChunks = rightChunks,
                    sourceRateOut = rateOut,
                    leftChunks = leftChunks
                )
                if (left != null && rightChunks.isNotEmpty()) {
                    val srcRate = if (rateOut[0] >= 8000) rateOut[0] else targetSampleRate
                    val right = assembleAndResampleMonoChunks(rightChunks, srcRate, targetSampleRate)
                    if (left.isNotEmpty() && right.isNotEmpty() && left.size == right.size) {
                        return@withContext left to right
                    }
                }
            }
        } catch (_: Throwable) {
        } finally {
            try { temp?.delete() } catch (_: Throwable) {}
        }

        null
    }

    /**
     * Streams audio from [uri] in bounded chunks and computes one RMS amplitude value per
     * [windowMs] window (in linear 16-bit PCM scale 0..32767), without allocating a full-track
     * PCM buffer in heap. Also returns the total decoded audio duration in milliseconds.
     */
    suspend fun scanRmsWindowsFromUri(
        uri: Uri,
        windowMs: Long = 50L
    ): Pair<FloatArray, Long> = withContext(Dispatchers.IO) {
        val ctx = context ?: return@withContext FloatArray(0) to 0L
        val safeWinMs = windowMs.coerceIn(20L, 500L)

        try {
            ctx.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                val fdFile = File("/proc/self/fd/${pfd.fd}")
                if (fdFile.exists()) {
                    tryScanRiffWavRmsWindows(fdFile, safeWinMs)?.let { return@withContext it }
                }
            }
        } catch (_: Throwable) {}

        tryScanMediaExtractorRmsWindows(ctx, uri = uri, filePath = null, windowMs = safeWinMs)?.let {
            if (it.first.isNotEmpty()) return@withContext it
        }

        var temp: File? = null
        try {
            ctx.contentResolver.openInputStream(uri)?.use { input ->
                val stageFile = File.createTempFile("scan_", ".media", ctx.cacheDir)
                temp = stageFile
                stageFile.outputStream().use { out ->
                    val buf = ByteArray(16384)
                    while (true) {
                        val r = input.read(buf)
                        if (r <= 0) break
                        out.write(buf, 0, r)
                    }
                }
                tryScanRiffWavRmsWindows(stageFile, safeWinMs)?.let {
                    if (it.first.isNotEmpty()) return@withContext it
                }
                tryScanMediaExtractorRmsWindows(ctx, uri = null, filePath = stageFile.absolutePath, windowMs = safeWinMs)?.let {
                    if (it.first.isNotEmpty()) return@withContext it
                }
            }
        } catch (_: Throwable) {
        } finally {
            try { temp?.delete() } catch (_: Throwable) {}
        }

        FloatArray(0) to 0L
    }

    private fun tryScanRiffWavRmsWindows(file: File, windowMs: Long): Pair<FloatArray, Long>? {
        return try {
            val fileLen = file.length()
            if (fileLen < 44L) return null
            java.io.BufferedInputStream(file.inputStream(), 16384).use { bis ->
                val riffHdr = ByteArray(12)
                if (bis.readNBytesCompat(riffHdr, 0, 12) < 12) return null
                if (String(riffHdr, 0, 4, Charsets.US_ASCII) != "RIFF") return null
                if (String(riffHdr, 8, 4, Charsets.US_ASCII) != "WAVE") return null

                var audioFormat = 1
                var channels = 1
                var sampleRate = 44100
                var bitsPerSample = 16
                var dataSize = -1L
                var offset = 12L
                val chunkHdr = ByteArray(8)
                val chunkBb = ByteBuffer.wrap(chunkHdr).order(ByteOrder.LITTLE_ENDIAN)

                while (offset + 8L <= fileLen) {
                    if (bis.readNBytesCompat(chunkHdr, 0, 8) < 8) break
                    offset += 8L
                    val chunkId = String(chunkHdr, 0, 4, Charsets.US_ASCII)
                    val chunkSize = chunkBb.getInt(4).toLong() and 0xFFFFFFFFL
                    if (chunkId == "fmt " && chunkSize >= 16L) {
                        val fmtLen = min(chunkSize, 1024L).toInt()
                        val fmtBuf = ByteArray(fmtLen)
                        if (bis.readNBytesCompat(fmtBuf, 0, fmtLen) < 16) return null
                        val fBb = ByteBuffer.wrap(fmtBuf).order(ByteOrder.LITTLE_ENDIAN)
                        audioFormat = fBb.getShort(0).toInt() and 0xFFFF
                        channels = fBb.getShort(2).toInt().coerceAtLeast(1)
                        sampleRate = fBb.getInt(4).coerceAtLeast(8000)
                        bitsPerSample = fBb.getShort(14).toInt() and 0xFFFF
                        val extraFmt = chunkSize - fmtLen + (chunkSize and 1L)
                        if (extraFmt > 0L) bis.skipFullyCompat(extraFmt)
                        offset += chunkSize + (chunkSize and 1L)
                    } else if (chunkId == "data") {
                        dataSize = min(chunkSize, (fileLen - offset).coerceAtLeast(0L))
                        break
                    } else {
                        val skipLen = chunkSize + (chunkSize and 1L)
                        if (skipLen > 0L) bis.skipFullyCompat(skipLen)
                        offset += skipLen
                    }
                }

                if (dataSize <= 0L) return null
                val bytesPerSample = when {
                    audioFormat == 1 && bitsPerSample == 24 -> 3
                    audioFormat == 3 && bitsPerSample == 32 -> 4
                    else -> 2
                }
                val bytesPerFrame = bytesPerSample * channels
                val totalFrames = dataSize / bytesPerFrame
                if (totalFrames <= 0L) return null

                val winFrames = ((sampleRate * windowMs) / 1000L).toInt().coerceAtLeast(64)
                val rmsList = ArrayList<Float>()
                var sumSq = 0.0
                var winCount = 0
                var processedFrames = 0L

                val framesPerChunk = (16384 / bytesPerFrame).coerceIn(256, 4096)
                val bufBytes = ByteArray(framesPerChunk * bytesPerFrame)
                var remaining = totalFrames

                while (remaining > 0L) {
                    val wantFrames = min(remaining, framesPerChunk.toLong()).toInt()
                    val wantBytes = wantFrames * bytesPerFrame
                    val readBytes = bis.readNBytesCompat(bufBytes, 0, wantBytes)
                    val gotFrames = readBytes / bytesPerFrame
                    if (gotFrames <= 0) break

                    when (bytesPerSample) {
                        3 -> {
                            for (f in 0 until gotFrames) {
                                var sum = 0L
                                for (c in 0 until channels) {
                                    val base = f * bytesPerFrame + c * 3
                                    val b0 = bufBytes[base].toInt() and 0xFF
                                    val b1 = bufBytes[base + 1].toInt() and 0xFF
                                    val b2 = bufBytes[base + 2].toInt() and 0xFF
                                    val s24 = (b2 shl 16) or (b1 shl 8) or b0
                                    sum += (s24 shr 8).toLong()
                                }
                                val v = (sum / channels).toDouble()
                                sumSq += v * v
                                winCount++
                                if (winCount >= winFrames) {
                                    rmsList.add(kotlin.math.sqrt(sumSq / winCount).toFloat())
                                    sumSq = 0.0
                                    winCount = 0
                                }
                            }
                        }
                        4 -> {
                            val fb = ByteBuffer.wrap(bufBytes, 0, gotFrames * bytesPerFrame).order(ByteOrder.LITTLE_ENDIAN)
                            for (f in 0 until gotFrames) {
                                var sum = 0.0
                                for (c in 0 until channels) {
                                    sum += fb.float.toDouble().coerceIn(-1.0, 1.0) * 32767.0
                                }
                                val v = sum / channels
                                sumSq += v * v
                                winCount++
                                if (winCount >= winFrames) {
                                    rmsList.add(kotlin.math.sqrt(sumSq / winCount).toFloat())
                                    sumSq = 0.0
                                    winCount = 0
                                }
                            }
                        }
                        else -> {
                            val sb = ByteBuffer.wrap(bufBytes, 0, gotFrames * bytesPerFrame).order(ByteOrder.LITTLE_ENDIAN)
                            for (f in 0 until gotFrames) {
                                var sum = 0L
                                for (c in 0 until channels) {
                                    sum += sb.short.toLong()
                                }
                                val v = (sum / channels).toDouble()
                                sumSq += v * v
                                winCount++
                                if (winCount >= winFrames) {
                                    rmsList.add(kotlin.math.sqrt(sumSq / winCount).toFloat())
                                    sumSq = 0.0
                                    winCount = 0
                                }
                            }
                        }
                    }
                    processedFrames += gotFrames
                    remaining -= gotFrames
                }
                if (winCount > 0) {
                    rmsList.add(kotlin.math.sqrt(sumSq / winCount).toFloat())
                }
                val totalMs = ((processedFrames * 1000L) / sampleRate.coerceAtLeast(1)).coerceAtLeast(0L)
                rmsList.toFloatArray() to totalMs
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun tryScanMediaExtractorRmsWindows(
        ctx: Context,
        uri: Uri?,
        filePath: String?,
        windowMs: Long
    ): Pair<FloatArray, Long>? {
        var extractor: MediaExtractor? = null
        var codec: MediaCodec? = null
        return try {
            extractor = MediaExtractor()
            if (uri != null) {
                extractor.setDataSource(ctx, uri, null)
            } else if (!filePath.isNullOrBlank()) {
                extractor.setDataSource(filePath)
            } else {
                return null
            }

            var audioTrack = -1
            var trackFormat: MediaFormat? = null
            var mime = ""
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val m = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (m.startsWith("audio/")) {
                    audioTrack = i
                    trackFormat = fmt
                    mime = m
                    break
                }
            }
            if (audioTrack < 0 || trackFormat == null || mime.isBlank()) return null

            extractor.selectTrack(audioTrack)
            var sourceSampleRate = if (trackFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                trackFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000)
            } else 44100
            var channelCount = if (trackFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                trackFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            } else 1
            var pcmEncoding = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && trackFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                trackFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
            } else AudioFormat.ENCODING_PCM_16BIT

            // The extractor knows the length of the track, so the position it has read to is an
            // honest fraction of the file: that is what the import line shows.
            val totalUs = if (trackFormat.containsKey(MediaFormat.KEY_DURATION)) {
                try {
                    trackFormat.getLong(MediaFormat.KEY_DURATION)
                } catch (_: Throwable) {
                    0L
                }
            } else {
                0L
            }
            var lastReported = -1

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(trackFormat, null, null, 0)
            codec.start()

            val rmsList = ArrayList<Float>()
            var sumSq = 0.0
            var winCount = 0
            var totalFrames = 0L
            var scratchBytes = ByteArray(16384)
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var idleLoops = 0

            while (!outputDone && idleLoops < 4000) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(5000)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            inBuf.clear()
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime.coerceAtLeast(0L), 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(info, 5000)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sourceSampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channelCount = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            pcmEncoding = outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        }
                        idleLoops = 0
                    }
                    outIdx >= 0 -> {
                        idleLoops = 0
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            if (scratchBytes.size < info.size) scratchBytes = ByteArray(info.size)
                            outBuf.get(scratchBytes, 0, info.size)

                            val winFrames = ((sourceSampleRate * windowMs) / 1000L).toInt().coerceAtLeast(64)
                            val ch = channelCount.coerceAtLeast(1)
                            if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
                                val bytesPerFrame = 4 * ch
                                val frames = info.size / bytesPerFrame
                                val bb = ByteBuffer.wrap(scratchBytes, 0, frames * bytesPerFrame).order(ByteOrder.LITTLE_ENDIAN)
                                for (f in 0 until frames) {
                                    var sum = 0.0
                                    for (c in 0 until ch) sum += bb.float.toDouble().coerceIn(-1.0, 1.0) * 32767.0
                                    val v = sum / ch
                                    sumSq += v * v
                                    winCount++
                                    if (winCount >= winFrames) {
                                        rmsList.add(kotlin.math.sqrt(sumSq / winCount).toFloat())
                                        sumSq = 0.0
                                        winCount = 0
                                    }
                                }
                                totalFrames += frames
                            } else {
                                val bytesPerFrame = 2 * ch
                                val frames = info.size / bytesPerFrame
                                val bb = ByteBuffer.wrap(scratchBytes, 0, frames * bytesPerFrame).order(ByteOrder.LITTLE_ENDIAN)
                                for (f in 0 until frames) {
                                    var sum = 0L
                                    for (c in 0 until ch) sum += bb.short.toLong()
                                    val v = (sum / ch).toDouble()
                                    sumSq += v * v
                                    winCount++
                                    if (winCount >= winFrames) {
                                        rmsList.add(kotlin.math.sqrt(sumSq / winCount).toFloat())
                                        sumSq = 0.0
                                        winCount = 0
                                    }
                                }
                                totalFrames += frames
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                    else -> idleLoops++
                }
            }
            if (winCount > 0) {
                rmsList.add(kotlin.math.sqrt(sumSq / winCount).toFloat())
            }
            val totalMs = ((totalFrames * 1000L) / sourceSampleRate.coerceAtLeast(1)).coerceAtLeast(0L)
            if (rmsList.isNotEmpty()) rmsList.toFloatArray() to totalMs else null
        } catch (_: Throwable) {
            null
        } finally {
            try { codec?.stop() } catch (_: Throwable) {}
            try { codec?.release() } catch (_: Throwable) {}
            try { extractor?.release() } catch (_: Throwable) {}
        }
    }

    private fun tryDecodeWithMediaExtractor(
        ctx: Context,
        uri: Uri?,
        filePath: String?,
        targetSampleRate: Int,
        rightChunks: MutableList<ShortArray>? = null,
        sourceRateOut: IntArray? = null,
        onProgress: (Float) -> Unit = {},
        leftChunks: MutableList<ShortArray>? = null
    ): ShortArray? {
        var extractor: MediaExtractor? = null
        var codec: MediaCodec? = null
        return try {
            extractor = MediaExtractor()
            if (uri != null) {
                extractor.setDataSource(ctx, uri, null)
            } else if (!filePath.isNullOrBlank()) {
                extractor.setDataSource(filePath)
            } else {
                return null
            }

            var audioTrack = -1
            var trackFormat: MediaFormat? = null
            var mime = ""
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val m = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (m.startsWith("audio/")) {
                    audioTrack = i
                    trackFormat = fmt
                    mime = m
                    break
                }
            }
            if (audioTrack < 0 || trackFormat == null || mime.isBlank()) return null

            extractor.selectTrack(audioTrack)
            var sourceSampleRate = if (trackFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                trackFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000)
            } else {
                targetSampleRate
            }
            var channelCount = if (trackFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                trackFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            } else {
                1
            }
            var pcmEncoding = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && trackFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                trackFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
            } else {
                AudioFormat.ENCODING_PCM_16BIT
            }

            // The extractor knows the length of the track, so the position it has read to is an
            // honest fraction of the file: that is what the import line shows.
            val totalUs = if (trackFormat.containsKey(MediaFormat.KEY_DURATION)) {
                try {
                    trackFormat.getLong(MediaFormat.KEY_DURATION)
                } catch (_: Throwable) {
                    0L
                }
            } else {
                0L
            }
            var lastReported = -1

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(trackFormat, null, null, 0)
            codec.start()

            val chunks = ArrayList<ShortArray>()
            var scratchBytes = ByteArray(16384)
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var idleLoops = 0

            while (!outputDone && idleLoops < 4000) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(5000)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            inBuf.clear()
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                val ptsUs = extractor.sampleTime.coerceAtLeast(0L)
                                codec.queueInputBuffer(inIdx, 0, sampleSize, ptsUs, 0)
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

                val outIdx = codec.dequeueOutputBuffer(info, 5000)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sourceSampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channelCount = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            pcmEncoding = outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        }
                        idleLoops = 0
                    }
                    outIdx >= 0 -> {
                        idleLoops = 0
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            if (scratchBytes.size < info.size) {
                                scratchBytes = ByteArray(info.size)
                            }
                            outBuf.get(scratchBytes, 0, info.size)
                            if (rightChunks != null && leftChunks != null) {
                                if (channelCount >= 2) {
                                    val pair = deinterleaveStereo(scratchBytes, info.size, channelCount, pcmEncoding)
                                    if (pair != null) {
                                        leftChunks.add(pair.first)
                                        rightChunks.add(pair.second)
                                    }
                                }
                            } else {
                                val monoChunk = downmixPcmBytesToMono(scratchBytes, info.size, channelCount, pcmEncoding)
                                if (monoChunk.isNotEmpty()) {
                                    chunks.add(monoChunk)
                                }
                                if (rightChunks != null && channelCount >= 2) {
                                    val pair = deinterleaveStereo(scratchBytes, info.size, channelCount, pcmEncoding)
                                    if (pair != null) rightChunks.add(pair.second)
                                }
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                    else -> {
                        idleLoops++
                    }
                }
            }

            if (sourceRateOut != null && sourceRateOut.isNotEmpty()) sourceRateOut[0] = sourceSampleRate
            val assembled = if (rightChunks != null && leftChunks != null) {
                assembleAndResampleMonoChunks(leftChunks, sourceSampleRate, targetSampleRate)
            } else {
                assembleAndResampleMonoChunks(chunks, sourceSampleRate, targetSampleRate)
            }
            if (assembled.isNotEmpty()) assembled else null
        } catch (_: Throwable) {
            null
        } finally {
            try { codec?.stop() } catch (_: Throwable) {}
            try { codec?.release() } catch (_: Throwable) {}
            try { extractor?.release() } catch (_: Throwable) {}
        }
    }

    private fun encodePcmToM4aFile(
        pcm: ShortArray,
        outFile: File,
        sampleRate: Int,
        channels: Int,
        bitrateBps: Int,
        expandMonoToStereo: Boolean = false,
        // The right channel of a real stereo take. Null keeps the mono path exactly as it was.
        rightPcm: ShortArray? = null
    ): Boolean {
        if (pcm.isEmpty()) return false
        var codec: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        return try {
            val safeCh = channels.coerceIn(1, 2)
            val safeSr = sampleRate.coerceIn(8000, 48000)
            val dupStereo = expandMonoToStereo && safeCh == 2
            val second = rightPcm?.takeIf { it.size == pcm.size }
            val realStereo = second != null && safeCh == 2
            val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, safeSr, safeCh).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, bitrateBps.coerceIn(64_000, 320_000))
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 32768)
            }
            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()

            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var trackIndex = -1
            val info = MediaCodec.BufferInfo()
            val samplesPerChunk = if (dupStereo || realStereo) 1024 else 1024 * safeCh
            val scratchBytes = ByteArray(if (dupStereo || realStereo) samplesPerChunk * 4 else samplesPerChunk * 2)
            val scratchBb = ByteBuffer.wrap(scratchBytes).order(ByteOrder.LITTLE_ENDIAN)
            var sampleOffset = 0
            var inputDone = false
            var outputDone = false
            var idle = 0

            while (!outputDone && idle < 2000) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(5000)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            inBuf.clear()
                            val frameOffset = if (dupStereo || realStereo) sampleOffset else sampleOffset / safeCh
                            val ptsUs = (frameOffset * 1_000_000L) / safeSr
                            if (sampleOffset >= pcm.size) {
                                codec.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                val count = minOf(samplesPerChunk, pcm.size - sampleOffset)
                                scratchBb.clear()
                                if (realStereo) {
                                    for (k in 0 until count) {
                                        scratchBb.putShort(pcm[sampleOffset + k])
                                        scratchBb.putShort(second!![sampleOffset + k])
                                    }
                                    val byteLen = count * 4
                                    inBuf.put(scratchBytes, 0, byteLen)
                                    codec.queueInputBuffer(inIdx, 0, byteLen, ptsUs, 0)
                                } else if (dupStereo) {
                                    for (k in 0 until count) {
                                        val s = pcm[sampleOffset + k]
                                        scratchBb.putShort(s)
                                        scratchBb.putShort(s)
                                    }
                                    val byteLen = count * 4
                                    inBuf.put(scratchBytes, 0, byteLen)
                                    codec.queueInputBuffer(inIdx, 0, byteLen, ptsUs, 0)
                                } else {
                                    for (k in 0 until count) {
                                        scratchBb.putShort(pcm[sampleOffset + k])
                                    }
                                    val byteLen = count * 2
                                    inBuf.put(scratchBytes, 0, byteLen)
                                    codec.queueInputBuffer(inIdx, 0, byteLen, ptsUs, 0)
                                }
                                sampleOffset += count
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(info, 5000)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        idle = 0
                        if (!muxerStarted) {
                            trackIndex = muxer.addTrack(codec.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    }
                    outIdx >= 0 -> {
                        idle = 0
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && info.size > 0 && muxerStarted) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            muxer.writeSampleData(trackIndex, outBuf, info)
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                    else -> idle++
                }
            }
            muxerStarted && outFile.exists() && outFile.length() > 0L
        } catch (_: Throwable) {
            false
        } finally {
            try { codec?.stop() } catch (_: Throwable) {}
            try { codec?.release() } catch (_: Throwable) {}
            try { if (muxerStarted) muxer?.stop() } catch (_: Throwable) {}
            try { muxer?.release() } catch (_: Throwable) {}
        }
    }

    fun applySpeed(pcm: ShortArray, speed: Float): ShortArray {
        if (pcm.isEmpty() || abs(speed - 1.0f) < 0.02f) return pcm
        val factor = speed.coerceIn(0.25f, 4.0f)
        val newLen = (pcm.size / factor).toInt().coerceAtLeast(1)
        return ShortArray(newLen) { i ->
            val srcPos = (i.toDouble() / newLen) * (pcm.size - 1)
            val i0 = srcPos.toInt().coerceIn(0, pcm.size - 1)
            val i1 = (i0 + 1).coerceIn(0, pcm.size - 1)
            val f = (srcPos - i0).toFloat()
            (pcm[i0] * (1f - f) + pcm[i1] * f).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    /**
     * Writes two channels into one 16-bit stereo WAV, a piece at a time, so a long take is never
     * held in memory twice. [left] and [right] hold one sample per frame.
     */
    fun writeWavStereoFile(file: File, left: ShortArray, right: ShortArray, sampleRate: Int) {
        if (left.isEmpty()) throw IllegalArgumentException("There is no audio to write.")
        if (right.size != left.size) throw IllegalArgumentException("The two channels differ in length.")
        val safeRate = sampleRate.coerceAtLeast(8000)
        val frames = left.size
        val dataBytes = frames.toLong() * 4L
        if (dataBytes > Int.MAX_VALUE.toLong() - 64L) {
            throw IllegalStateException("the recording is too long for a single WAV file")
        }
        file.parentFile?.mkdirs()
        BufferedOutputStream(FileOutputStream(file), 256 * 1024).use { out ->
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            header.put("RIFF".toByteArray(Charsets.US_ASCII))
            header.putInt((36L + dataBytes).toInt())
            header.put("WAVE".toByteArray(Charsets.US_ASCII))
            header.put("fmt ".toByteArray(Charsets.US_ASCII))
            header.putInt(16)
            header.putShort(1)
            header.putShort(2)
            header.putInt(safeRate)
            header.putInt(safeRate * 4)
            header.putShort(4)
            header.putShort(16)
            header.put("data".toByteArray(Charsets.US_ASCII))
            header.putInt(dataBytes.toInt())
            out.write(header.array(), 0, 44)

            val chunkFrames = 16384
            val buffer = ByteArray(chunkFrames * 4)
            var position = 0
            while (position < frames) {
                val take = minOf(chunkFrames, frames - position)
                var b = 0
                for (i in 0 until take) {
                    val l = left[position + i].toInt()
                    val r = right[position + i].toInt()
                    buffer[b] = (l and 0xFF).toByte()
                    buffer[b + 1] = ((l shr 8) and 0xFF).toByte()
                    buffer[b + 2] = (r and 0xFF).toByte()
                    buffer[b + 3] = ((r shr 8) and 0xFF).toByte()
                    b += 4
                }
                out.write(buffer, 0, take * 4)
                position += take
            }
            out.flush()
        }
    }

    fun writeWavFile(
        file: File,
        pcm: ShortArray,
        sampleRate: Int = StudioAudioProcessor.SAMPLE_RATE,
        channels: Int = 1,
        bitDepth: Int = 16,
        options: AudioExportOptions = AudioExportOptions(),
        expandMonoToStereo: Boolean = false
    ) {
        val safeChannels = channels.coerceIn(1, 2)
        val safeBitDepth = if (bitDepth == 24) 24 else 16
        val bytesPerSample = safeBitDepth / 8
        val byteRate = sampleRate * safeChannels * bytesPerSample
        val dupStereo = expandMonoToStereo && safeChannels == 2
        val totalSamplesOut = if (dupStereo) pcm.size.toLong() * 2L else pcm.size.toLong()
        val dataSizeLong = totalSamplesOut * bytesPerSample.toLong()
        val dataSize = dataSizeLong.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        val dataPadByte = if (dataSizeLong % 2L != 0L) 1 else 0

        val infoChunks = java.io.ByteArrayOutputStream()
        fun writeInfoTag(tag: String, value: String) {
            if (value.isBlank()) return
            val strBytes = value.toByteArray(Charsets.UTF_8)
            val chunkLen = strBytes.size + 1
            infoChunks.write(tag.toByteArray(Charsets.US_ASCII))
            val lenBuf = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(chunkLen)
            infoChunks.write(lenBuf.array())
            infoChunks.write(strBytes)
            infoChunks.write(0)
            if (chunkLen % 2 != 0) infoChunks.write(0)
        }
        writeInfoTag("INAM", options.title)
        writeInfoTag("IART", options.artist)
        writeInfoTag("IPRD", options.album)
        val infoBytes = infoChunks.toByteArray()
        val listChunkSize = if (infoBytes.isNotEmpty()) 8 + 4 + infoBytes.size else 0

        val totalDataLen = 36 + dataSize + dataPadByte + listChunkSize

        java.io.BufferedOutputStream(FileOutputStream(file), 32768).use { fos ->
            val bb = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            bb.put("RIFF".toByteArray(Charsets.US_ASCII))
            bb.putInt(totalDataLen)
            bb.put("WAVE".toByteArray(Charsets.US_ASCII))
            bb.put("fmt ".toByteArray(Charsets.US_ASCII))
            bb.putInt(16) // SubChunk1Size (16 for PCM)
            bb.putShort(1) // AudioFormat (1 for PCM)
            bb.putShort(safeChannels.toShort())
            bb.putInt(sampleRate)
            bb.putInt(byteRate)
            bb.putShort((safeChannels * bytesPerSample).toShort()) // BlockAlign
            bb.putShort(safeBitDepth.toShort())
            bb.put("data".toByteArray(Charsets.US_ASCII))
            bb.putInt(dataSize)
            fos.write(bb.array())

            val chunkSamples = 4096
            val outBytes = ByteArray(chunkSamples * (if (dupStereo) 2 else 1) * bytesPerSample)
            var offset = 0
            while (offset < pcm.size) {
                val count = minOf(chunkSamples, pcm.size - offset)
                var outPos = 0
                if (safeBitDepth == 24) {
                    for (k in 0 until count) {
                        val s24 = pcm[offset + k].toInt() shl 8
                        val b0 = (s24 and 0xFF).toByte()
                        val b1 = ((s24 ushr 8) and 0xFF).toByte()
                        val b2 = ((s24 ushr 16) and 0xFF).toByte()
                        outBytes[outPos++] = b0
                        outBytes[outPos++] = b1
                        outBytes[outPos++] = b2
                        if (dupStereo) {
                            outBytes[outPos++] = b0
                            outBytes[outPos++] = b1
                            outBytes[outPos++] = b2
                        }
                    }
                } else {
                    for (k in 0 until count) {
                        val v = pcm[offset + k].toInt()
                        val lo = (v and 0xFF).toByte()
                        val hi = ((v ushr 8) and 0xFF).toByte()
                        outBytes[outPos++] = lo
                        outBytes[outPos++] = hi
                        if (dupStereo) {
                            outBytes[outPos++] = lo
                            outBytes[outPos++] = hi
                        }
                    }
                }
                fos.write(outBytes, 0, outPos)
                offset += count
            }
            if (dataPadByte == 1) fos.write(0)

            if (infoBytes.isNotEmpty()) {
                val listHeader = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
                listHeader.put("LIST".toByteArray(Charsets.US_ASCII))
                listHeader.putInt(4 + infoBytes.size)
                listHeader.put("INFO".toByteArray(Charsets.US_ASCII))
                fos.write(listHeader.array())
                fos.write(infoBytes)
            }
            fos.flush()
        }
    }

    fun processPcm(
        input: ShortArray,
        settings: AudioEditSettings,
        sampleRate: Int = StudioAudioProcessor.SAMPLE_RATE,
        channels: Int = 1
    ): ShortArray {
        if (input.isEmpty()) return input
        val sr = sampleRate.coerceIn(8000, 96000)

        val startIdx = if (settings.trimStartMs > 0L) {
            ((settings.trimStartMs.toDouble() / 1000.0) * sr * channels).toInt().coerceIn(0, input.size)
        } else 0
        val endIdx = if (settings.trimEndMs > settings.trimStartMs) {
            ((settings.trimEndMs.toDouble() / 1000.0) * sr * channels).toInt().coerceIn(startIdx, input.size)
        } else input.size

        var pcm = if (endIdx - startIdx > 0 && (startIdx > 0 || endIdx < input.size)) {
            input.copyOfRange(startIdx, endIdx)
        } else {
            input.copyOf()
        }

        if (settings.isReversed) {
            pcm = StudioAudioProcessor.reverseAudioInPlace(pcm)
        }

        if (settings.noiseGateEnabled) {
            val threshDb = if (settings.noiseGateThreshold <= 0f) {
                settings.noiseGateThreshold.coerceIn(-80f, -1f)
            } else {
                (20.0 * kotlin.math.log10(settings.noiseGateThreshold.coerceIn(0.001f, 0.9f).toDouble())).toFloat()
            }
            pcm = StudioMasteringDspEngine.applySingleEffect(
                samples = pcm,
                sampleRate = sr,
                effect = StudioDspEffectType.NOISE_GATE,
                config = StudioDspConfig(gateThresholdDb = threshDb, gateRangeDb = -36f)
            )
        }

        if (settings.noiseReductionEnabled && !settings.noiseBypass) {
            pcm = AdaptiveSpectralDenoiser.processOffline(
                samples = pcm,
                sampleRate = sr,
                channels = channels.coerceIn(1, 2),
                params = settings.effectiveDenoiseParams()
            )
        }

        if (settings.bassBoost > 0.01f || settings.trebleBoost > 0.01f || settings.eqPreset != EqPreset.NORMAL) {
            val presetLow = when (settings.eqPreset) {
                EqPreset.BASS_BOOST -> 5.0f
                EqPreset.VOCAL_BOOST -> -2.0f
                EqPreset.RADIO_LOFI -> -8.0f
                else -> 0f
            }
            val presetMid = when (settings.eqPreset) {
                EqPreset.VOCAL_BOOST -> 3.5f
                EqPreset.RADIO_LOFI -> 4.5f
                else -> 0f
            }
            val presetHigh = when (settings.eqPreset) {
                EqPreset.TREBLE_BOOST -> 5.5f
                EqPreset.VOCAL_BOOST -> 2.5f
                EqPreset.RADIO_LOFI -> -6.0f
                else -> 0f
            }
            pcm = StudioMasteringDspEngine.applySingleEffect(
                samples = pcm,
                sampleRate = sr,
                effect = StudioDspEffectType.PARAMETRIC_EQ,
                config = StudioDspConfig(
                    paramLowShelfDb = (settings.bassBoost * 8f + presetLow).coerceIn(-12f, 12f),
                    paramHighMidDb = presetMid,
                    paramHighShelfDb = (settings.trebleBoost * 8f + presetHigh).coerceIn(-12f, 12f)
                )
            )
        }

        pcm = StudioAudioProcessor.applyStudioRack(pcm, settings.studioFx, sr)

        if (settings.echoEnabled) {
            pcm = StudioMasteringDspEngine.applySingleEffect(
                samples = pcm,
                sampleRate = sr,
                effect = StudioDspEffectType.STEREO_DELAY,
                config = StudioDspConfig(
                    delayMs = settings.echoDelayMs,
                    delayFeedback = settings.echoFeedback,
                    delayMix = settings.echoMix
                )
            )
        }

        if (settings.reverbEnabled) {
            pcm = StudioMasteringDspEngine.applySingleEffect(
                samples = pcm,
                sampleRate = sr,
                effect = StudioDspEffectType.CONVOLUTION_REVERB,
                config = StudioDspConfig(
                    reverbRoomSize = settings.reverbRoomSize,
                    reverbDamping = settings.reverbDamping,
                    reverbMix = settings.reverbMix
                )
            )
        }

        if (abs(settings.speedMultiplier - 1.0f) > 0.02f) {
            pcm = applySpeed(pcm, settings.speedMultiplier)
        }

        if (abs(settings.masterVolume - 1.0f) > 0.01f) {
            val gain = settings.masterVolume.coerceIn(0f, 3.0f)
            for (i in pcm.indices) {
                pcm[i] = (pcm[i] * gain).toInt().coerceIn(-32767, 32767).toShort()
            }
        }

        if (settings.fadeInMs > 0L && pcm.isNotEmpty()) {
            val fadeSamp = ((settings.fadeInMs.toDouble() / 1000.0) * sr).toInt().coerceIn(1, pcm.size)
            for (i in 0 until fadeSamp) {
                pcm[i] = (pcm[i] * (i.toFloat() / fadeSamp)).toInt().toShort()
            }
        }

        if (settings.fadeOutMs > 0L && pcm.isNotEmpty()) {
            val fadeSamp = ((settings.fadeOutMs.toDouble() / 1000.0) * sr).toInt().coerceIn(1, pcm.size)
            val start = pcm.size - fadeSamp
            for (i in 0 until fadeSamp) {
                val factor = (fadeSamp - i).toFloat() / fadeSamp
                pcm[start + i] = (pcm[start + i] * factor).toInt().toShort()
            }
        }

        return pcm
    }

    private fun writeWavFloat32Stereo(
        file: File,
        left: ShortArray,
        right: ShortArray,
        sampleRate: Int
    ) {
        val frames = minOf(left.size, right.size)
        val dataBytes = frames.toLong() * 2L * 4L
        java.io.BufferedOutputStream(FileOutputStream(file), 1 shl 16).use { out ->
            val hdr = ByteBuffer.allocate(46).order(ByteOrder.LITTLE_ENDIAN)
            hdr.put("RIFF".toByteArray(Charsets.US_ASCII))
            hdr.putInt((4L + 8L + 18L + 8L + dataBytes).toInt())
            hdr.put("WAVE".toByteArray(Charsets.US_ASCII))
            hdr.put("fmt ".toByteArray(Charsets.US_ASCII))
            hdr.putInt(18)
            hdr.putShort(3) // IEEE float
            hdr.putShort(2) // stereo
            hdr.putInt(sampleRate)
            hdr.putInt(sampleRate * 8)
            hdr.putShort(8)
            hdr.putShort(32)
            hdr.putShort(0)
            hdr.put("data".toByteArray(Charsets.US_ASCII))
            hdr.putInt(dataBytes.toInt())
            // Copy header manually since chunk above is 46 bytes (12 + 26 + 8)
            out.write(hdr.array())
            val buf = ByteBuffer.allocate(4096 * 8).order(ByteOrder.LITTLE_ENDIAN)
            var frame = 0
            while (frame < frames) {
                val take = minOf(4096, frames - frame)
                buf.clear()
                for (i in 0 until take) {
                    buf.putFloat((left[frame + i].toFloat() / 32768f).coerceIn(-1f, 1f))
                    buf.putFloat((right[frame + i].toFloat() / 32768f).coerceIn(-1f, 1f))
                }
                out.write(buf.array(), 0, take * 8)
                frame += take
            }
            out.flush()
        }
    }

    /** Any rate to any other, for a spoken slate that has to match the export's rate. */
    private fun resampleLinearMono(pcm: ShortArray, fromRate: Int, toRate: Int): ShortArray {
        if (pcm.isEmpty() || fromRate == toRate || fromRate <= 0 || toRate <= 0) return pcm
        val ratio = fromRate.toDouble() / toRate.toDouble()
        val outCount = (pcm.size / ratio).toInt().coerceAtLeast(1)
        return ShortArray(outCount) { index ->
            val position = index * ratio
            val left = position.toInt().coerceIn(0, pcm.size - 1)
            val right = (left + 1).coerceAtMost(pcm.size - 1)
            val fraction = position - left
            ((pcm[left] * (1.0 - fraction)) + (pcm[right] * fraction)).toInt().toShort()
        }
    }

    suspend fun exportSingleAudioFile(
        mainPcm: ShortArray,
        bgTrackConfig: BgTrackConfig? = null,
        bgPcm: ShortArray? = null,
        settings: AudioEditSettings = AudioEditSettings(),
        outputFileName: String,
        format: String,
        onProgress: (Float) -> Unit = {},
        exportOptions: AudioExportOptions = AudioExportOptions(),
        onNotice: ((String) -> Unit)? = null,
        rightPcm: ShortArray? = null
    ): File = withContext(Dispatchers.IO) {
        if (mainPcm.isEmpty()) {
            throw IllegalStateException("Cannot export empty audio track.")
        }
        onProgress(0.15f)

        val sr = exportOptions.sampleRate.coerceIn(8000, 96000)
        val isStereoInput = rightPcm != null && rightPcm.size == mainPcm.size
        var renderedL: ShortArray? = null
        var renderedR: ShortArray? = null
        var rendered: ShortArray

        if (isStereoInput && rightPcm != null) {
            var procL = processPcm(mainPcm, settings, sr, channels = 1)
            if (procL.isEmpty()) procL = mainPcm.copyOf()
            var procR = processPcm(rightPcm, settings, sr, channels = 1)
            if (procR.isEmpty()) procR = rightPcm.copyOf()
            if (bgPcm != null && bgPcm.isNotEmpty() && bgTrackConfig != null) {
                procL = AudioEffectsProEngine.applySmartMusicBedAutoDuck(
                    voiceTrack = procL,
                    musicPcm = bgPcm,
                    musicBaseVolume = bgTrackConfig.volume,
                    autoDuckEnabled = false,
                    loopMusic = bgTrackConfig.loop,
                    sampleRate = sr,
                    startOffsetMs = bgTrackConfig.startOffsetMs
                )
                procR = AudioEffectsProEngine.applySmartMusicBedAutoDuck(
                    voiceTrack = procR,
                    musicPcm = bgPcm,
                    musicBaseVolume = bgTrackConfig.volume,
                    autoDuckEnabled = false,
                    loopMusic = bgTrackConfig.loop,
                    sampleRate = sr,
                    startOffsetMs = bgTrackConfig.startOffsetMs
                )
            }
            if (procL.size == procR.size) {
                renderedL = procL
                renderedR = procR
                rendered = ShortArray(procL.size) { i ->
                    ((procL[i].toInt() + procR[i].toInt()) / 2).toShort()
                }
            } else {
                val monoMix = ShortArray(mainPcm.size) { i ->
                    ((mainPcm[i].toInt() + rightPcm[i].toInt()) / 2).toShort()
                }
                rendered = processPcm(monoMix, settings, sr, channels = 1)
                if (rendered.isEmpty()) rendered = monoMix
                if (bgPcm != null && bgPcm.isNotEmpty() && bgTrackConfig != null) {
                    rendered = AudioEffectsProEngine.applySmartMusicBedAutoDuck(
                        voiceTrack = rendered,
                        musicPcm = bgPcm,
                        musicBaseVolume = bgTrackConfig.volume,
                        autoDuckEnabled = false,
                        loopMusic = bgTrackConfig.loop,
                        sampleRate = sr,
                        startOffsetMs = bgTrackConfig.startOffsetMs
                    )
                }
            }
        } else {
            rendered = processPcm(mainPcm, settings, sr, channels = 1)
            if (rendered.isEmpty()) rendered = mainPcm.copyOf()

            if (bgPcm != null && bgPcm.isNotEmpty() && bgTrackConfig != null) {
                rendered = AudioEffectsProEngine.applySmartMusicBedAutoDuck(
                    voiceTrack = rendered,
                    musicPcm = bgPcm,
                    musicBaseVolume = bgTrackConfig.volume,
                    autoDuckEnabled = false,
                    loopMusic = bgTrackConfig.loop,
                    sampleRate = sr,
                    startOffsetMs = bgTrackConfig.startOffsetMs
                )
            }
        }
        onProgress(0.65f)

        // A spoken slate: the file's name and how long it runs, said before the audio starts.
        val slateContext = context
        if (exportOptions.spokenSlate && slateContext != null) {
            val totalSeconds = (rendered.size.toLong() / sr.coerceAtLeast(1)).coerceAtLeast(0L)
            val minutes = totalSeconds / 60
            val seconds = totalSeconds % 60
            val lengthWords = when {
                minutes > 0L && seconds > 0L ->
                    "$minutes minute${if (minutes == 1L) "" else "s"} $seconds second${if (seconds == 1L) "" else "s"}"
                minutes > 0L -> "$minutes minute${if (minutes == 1L) "" else "s"}"
                else -> "$seconds second${if (seconds == 1L) "" else "s"}"
            }
            val spokenName = exportOptions.title.ifBlank { outputFileName }.trim().ifBlank { "Untitled" }
            val slateText = "$spokenName. $lengthWords."
            val clip = runCatching {
                SpokenNarration.speakToClip(
                    context = slateContext,
                    text = slateText,
                    voiceName = SpokenNarration.savedVoiceName(slateContext),
                    label = "Spoken slate"
                )
            }.getOrNull()
            if (clip != null && clip.pcm.isNotEmpty()) {
                val slatePcm = resampleLinearMono(clip.pcm, clip.sampleRate, sr)
                val gap = ShortArray((sr * 0.35f).toInt().coerceAtLeast(1))
                val slateWithGap = slatePcm + gap
                rendered = slateWithGap + rendered
                renderedL?.let { renderedL = slateWithGap + it }
                renderedR?.let { renderedR = slateWithGap + it }
                onNotice?.invoke("The export starts with a spoken slate: $slateText")
            } else {
                onNotice?.invoke("This phone could not speak the slate, so the export went ahead without it.")
            }
            runCatching { clip?.filePath?.let { File(it).delete() } }
        }

        val cleanFormat = format.trim().uppercase()
        val ext = when (cleanFormat) {
            "MP3" -> "mp3"
            "FLAC" -> "flac"
            "M4A" -> "m4a"
            "AAC" -> "aac"
            "OPUS" -> "opus"
            "AIFF" -> "aiff"
            else -> "wav"
        }
        val base = outputFileName.trim().ifBlank { "AccessibleStudio_${System.currentTimeMillis()}" }
            .replace(Regex("\\.(wav|mp3|flac|m4a|aac|opus|aiff)$", RegexOption.IGNORE_CASE), "")
        val targetName = "$base.$ext"

        val stagingDir = context?.cacheDir ?: File(System.getProperty("java.io.tmpdir") ?: "/tmp")
        if (!stagingDir.exists()) stagingDir.mkdirs()

        val tempFile = if (context != null) {
            File(stagingDir, "export_stage_${System.currentTimeMillis()}_$targetName")
        } else {
            File(stagingDir, targetName)
        }
        val outChannels = if (exportOptions.stereoOutput) 2 else 1
        val keepStereoWav = renderedL != null && renderedR != null
        // A stereo take keeps both channels in every format, not only in WAV. A mono take is
        // unchanged: one channel, or two copies when the Stereo Output switch is on.
        val stereoRight = if (keepStereoWav) renderedR else null
        val encoderChannels = if (stereoRight != null) 2 else outChannels
        val encoderExpand = if (stereoRight != null) false else exportOptions.stereoOutput
        var finalName = targetName
        var fallbackNotice: String? = null
        val savedFile = try {
            val encoded = when (ext) {
                "aac" -> AdtsAacEncoder.encode(
                    pcm = rendered,
                    outFile = tempFile,
                    sampleRate = sr,
                    channels = encoderChannels,
                    bitrateBps = exportOptions.bitrateKbps.coerceIn(64, 320) * 1000,
                    rightPcm = stereoRight
                )
                "m4a" -> encodePcmToM4aFile(
                    pcm = rendered,
                    outFile = tempFile,
                    sampleRate = sr,
                    channels = encoderChannels,
                    bitrateBps = exportOptions.bitrateKbps.coerceIn(64, 320) * 1000,
                    expandMonoToStereo = encoderExpand,
                    rightPcm = stereoRight
                )
                "mp3" -> Mp3LameEncoder.encode(
                    pcm = rendered,
                    outFile = tempFile,
                    sampleRate = sr,
                    channels = encoderChannels,
                    bitrateKbps = exportOptions.bitrateKbps,
                    rightPcm = stereoRight
                )
                "flac" -> FlacEncoder.encode(
                    pcm = rendered,
                    outFile = tempFile,
                    sampleRate = sr,
                    channels = encoderChannels,
                    rightPcm = stereoRight
                )
                "opus" -> {
                    val viaBundledLibrary = sr == OpusLibraryEncoder.REQUIRED_SAMPLE_RATE &&
                        OpusLibraryEncoder.encode(
                            pcm = rendered,
                            outFile = tempFile,
                            channels = encoderChannels,
                            bitrateKbps = exportOptions.bitrateKbps,
                            rightPcm = stereoRight
                        )
                    if (viaBundledLibrary) {
                        true
                    } else {
                        OpusOggEncoder.encode(
                            pcm = rendered,
                            outFile = tempFile,
                            sampleRate = sr,
                            channels = encoderChannels,
                            bitrateKbps = exportOptions.bitrateKbps,
                            rightPcm = stereoRight
                        )
                    }
                }
                "aiff" -> {
                    AudioExportWriters.writeAiff(
                        file = tempFile,
                        pcm = rendered,
                        sampleRate = sr,
                        channels = encoderChannels,
                        bitDepth = exportOptions.bitDepth,
                        expandMonoToStereo = encoderExpand,
                        rightPcm = stereoRight
                    )
                    true
                }
                "wav" -> if (exportOptions.bitDepth >= 32) {
                    if (keepStereoWav && renderedL != null && renderedR != null) {
                        writeWavFloat32Stereo(tempFile, renderedL, renderedR, sr)
                    } else {
                        AudioExportWriters.writeWavFloat32(
                            file = tempFile,
                            pcm = rendered,
                            sampleRate = sr,
                            channels = outChannels,
                            expandMonoToStereo = exportOptions.stereoOutput
                        )
                    }
                    true
                } else {
                    false
                }
                else -> false
            }
            if (encoded && stereoRight == null && isStereoInput && ext != "wav") {
                fallbackNotice = "Saved as mono $cleanFormat. Choose WAV to keep both stereo channels."
            }
            if (!encoded) {
                if (ext != "wav") {
                    finalName = "$base.wav"
                    fallbackNotice = if (keepStereoWav) {
                        "This phone cannot make $cleanFormat files. Saved as stereo WAV instead."
                    } else {
                        "This phone cannot make $cleanFormat files. Saved as WAV instead."
                    }
                } else if (isStereoInput && !keepStereoWav) {
                    fallbackNotice = "Saved as mono WAV because an effect changed the channel length."
                }
                if (keepStereoWav && renderedL != null && renderedR != null) {
                    val interleaved = ShortArray(renderedL.size * 2)
                    for (i in renderedL.indices) {
                        interleaved[i * 2] = renderedL[i]
                        interleaved[i * 2 + 1] = renderedR[i]
                    }
                    writeWavFile(
                        file = tempFile,
                        pcm = interleaved,
                        sampleRate = sr,
                        channels = 2,
                        bitDepth = exportOptions.bitDepth,
                        options = exportOptions,
                        expandMonoToStereo = false
                    )
                } else {
                    writeWavFile(
                        file = tempFile,
                        pcm = rendered,
                        sampleRate = sr,
                        channels = outChannels,
                        bitDepth = exportOptions.bitDepth,
                        options = exportOptions,
                        expandMonoToStereo = exportOptions.stereoOutput
                    )
                }
            }
            onProgress(0.92f)

            ExportTags.apply(tempFile, finalName.substringAfterLast('.', "wav"), exportOptions)

            if (context != null) {
                StorageExportManager.saveAudioFile(
                    context = context,
                    sourceFile = tempFile,
                    targetFileName = finalName,
                    mimeType = StorageExportManager.getAudioMimeType(finalName),
                    titleTag = exportOptions.title.takeIf { it.isNotBlank() },
                    artistTag = exportOptions.artist.takeIf { it.isNotBlank() },
                    albumTag = exportOptions.album.takeIf { it.isNotBlank() }
                )
            } else {
                tempFile
            }
        } finally {
            if (context != null) {
                try { if (tempFile.exists()) tempFile.delete() } catch (_: Throwable) {}
            }
        }
        onProgress(1.0f)
        val notice = fallbackNotice
        if (notice != null) onNotice?.invoke(notice)
        savedFile
    }

    fun queryAudioDisplayName(uri: Uri): String? {
        val ctx = context ?: return uri.lastPathSegment
        try {
            ctx.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        cursor.getString(idx)?.let { return it }
                    }
                }
            }
        } catch (_: Throwable) {}
        return uri.lastPathSegment
    }

    fun generateDemoPcm(type: DemoAudioType, durationSec: Int = 3): ShortArray {
        val freq = when (type) {
            DemoAudioType.VOICE_SAMPLE -> 220f
            DemoAudioType.GUITAR_CHORD -> 330f
            DemoAudioType.SYNTH_BEAT -> 110f
        }
        return StudioAudioProcessor.generateTone("sine", freq, durationSec, StudioAudioProcessor.SAMPLE_RATE)
    }

    fun applyEcho(input: ShortArray, delayMs: Long = 320L, feedback: Float = 0.35f, mix: Float = 0.4f, sampleRate: Int = StudioAudioProcessor.SAMPLE_RATE): ShortArray {
        if (input.isEmpty()) return input
        return StudioMasteringDspEngine.applySingleEffect(samples = input, sampleRate = sampleRate, effect = StudioDspEffectType.STEREO_DELAY, config = StudioDspConfig(delayMs = delayMs, delayFeedback = feedback, delayMix = mix))
    }

    fun applyEcho(input: ShortArray, delayMs: Float = 300f, feedback: Float = 0.4f, mix: Float = 0.4f): ShortArray {
        return applyEcho(input, delayMs.toLong(), feedback, mix, StudioAudioProcessor.SAMPLE_RATE)
    }

    fun applyReverb(input: ShortArray, roomSize: Float = 0.5f, damping: Float = 0.4f, mix: Float = 0.35f, sampleRate: Int = StudioAudioProcessor.SAMPLE_RATE): ShortArray {
        if (input.isEmpty()) return input
        return StudioMasteringDspEngine.applySingleEffect(samples = input, sampleRate = sampleRate, effect = StudioDspEffectType.CONVOLUTION_REVERB, config = StudioDspConfig(reverbRoomSize = roomSize, reverbDamping = damping, reverbMix = mix))
    }

    fun applyReverb(input: ShortArray, roomSize: Float = 0.5f, damping: Float = 0.5f, mix: Float = 0.35f): ShortArray {
        return applyReverb(input, roomSize, damping, mix, StudioAudioProcessor.SAMPLE_RATE)
    }

    @JvmOverloads
    fun applyNoiseGate(
        input: ShortArray,
        threshold: Float = 0.05f,
        sampleRate: Int = StudioAudioProcessor.SAMPLE_RATE
    ): ShortArray {
        if (input.isEmpty()) return input
        val threshDb = (20.0 * kotlin.math.log10(threshold.coerceIn(0.001f, 0.9f).toDouble())).toFloat()
        return StudioMasteringDspEngine.applySingleEffect(samples = input, sampleRate = sampleRate, effect = StudioDspEffectType.NOISE_GATE, config = StudioDspConfig(gateThresholdDb = threshDb, gateRangeDb = -36f))
    }

    @JvmOverloads
    fun applyEqualizerPreset(
        input: ShortArray,
        preset: EqPreset,
        sampleRate: Int = StudioAudioProcessor.SAMPLE_RATE
    ): ShortArray {
        if (input.isEmpty()) return input
        val (low, mid, high) = StudioAudioProcessor.eqPresetShelfAmounts(preset)
        return StudioMasteringDspEngine.applySingleEffect(samples = input, sampleRate = sampleRate, effect = StudioDspEffectType.PARAMETRIC_EQ, config = StudioDspConfig(paramLowShelfDb = low, paramHighMidDb = mid, paramHighShelfDb = high))
    }

    fun applyNoiseReduction(
        input: ShortArray,
        intensity: Float = 0.5f,
        sampleRate: Int = StudioAudioProcessor.SAMPLE_RATE,
        channels: Int = 1
    ): ShortArray {
        if (input.isEmpty()) return input
        return AdaptiveSpectralDenoiser.processOffline(
            samples = input,
            sampleRate = sampleRate,
            channels = channels.coerceIn(1, 2),
            params = SpectralDenoiseParams.fromLegacyIntensity(intensity, true)
        )
    }

    fun studioDeepClean(
        input: ShortArray,
        sampleRate: Int = StudioAudioProcessor.SAMPLE_RATE,
        channels: Int = 1,
        customNoisePrintPcm: ShortArray? = null
    ): ShortArray {
        if (input.isEmpty()) return input
        val preset = VocalIsolationPreset.STUDIO_DEEP_CLEAN
        return VocalIsolationProcessor.isolateSpokenAudio(
            samples = input,
            subtractionStrength = preset.subtractionStrength,
            humRemovalStrength = preset.humRemovalStrength,
            vocalClarityBoost = preset.vocalClarityBoost,
            spectralFloorOverride = preset.spectralFloor,
            vocalBandEmphasisOverride = preset.vocalBandEmphasis,
            pauseGateFloorOverride = preset.pauseGateFloor,
            highPassHz = preset.highPassHz,
            sampleRate = sampleRate,
            channels = channels,
            fanMotorRemovalStrength = preset.fanMotorRemovalStrength,
            studioMaxClean = true,
            customNoisePrintPcm = customNoisePrintPcm
        )
    }
}
