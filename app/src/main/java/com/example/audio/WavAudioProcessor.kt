package com.example.audio

import android.content.Context
import android.media.AudioFormat
import android.net.Uri
import com.example.storage.StorageExportManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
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
    val album: String = ""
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

        fun tryDecodeRiffWavDirect(file: File, targetSampleRate: Int = 44100): ShortArray? {
            return try {
                val bytes = file.readBytes()
                if (bytes.size < 44) return null
                if (String(bytes, 0, 4, Charsets.US_ASCII) != "RIFF") return null
                if (String(bytes, 8, 4, Charsets.US_ASCII) != "WAVE") return null

                val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
                var offset = 12
                var channels = 1
                var sampleRate = 44100
                var dataOffset = -1
                var dataSize = 0

                while (offset + 8 <= bytes.size) {
                    val chunkId = String(bytes, offset, 4, Charsets.US_ASCII)
                    val chunkSize = bb.getInt(offset + 4).coerceAtLeast(0)
                    val payloadStart = offset + 8
                    if (chunkId == "fmt " && chunkSize >= 16 && payloadStart + 16 <= bytes.size) {
                        channels = bb.getShort(payloadStart + 2).toInt().coerceAtLeast(1)
                        sampleRate = bb.getInt(payloadStart + 4).coerceAtLeast(8000)
                    } else if (chunkId == "data") {
                        dataOffset = payloadStart
                        dataSize = min(chunkSize, bytes.size - payloadStart)
                        break
                    }
                    offset += 8 + chunkSize + (chunkSize % 2)
                }

                if (dataOffset >= 0 && dataSize > 0) {
                    val raw = downmixPcmBytesToMono(bytes, dataSize, channels, AudioFormat.ENCODING_PCM_16BIT)
                    if (sampleRate != targetSampleRate && sampleRate > 0) {
                        StudioAudioProcessor.resamplePcmLinear(raw, sampleRate, targetSampleRate)
                    } else {
                        raw
                    }
                } else null
            } catch (_: Throwable) {
                null
            }
        }
    }

    suspend fun decodeUriToPcm(uri: Uri, targetSampleRate: Int = StudioAudioProcessor.SAMPLE_RATE): ShortArray = withContext(Dispatchers.IO) {
        val ctx = context ?: throw IllegalStateException("Context required to decode URI")
        try {
            ctx.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                val file = File("/proc/self/fd/${pfd.fd}")
                if (file.exists()) {
                    tryDecodeRiffWavDirect(file, targetSampleRate)?.let { return@withContext it }
                }
            }
        } catch (_: Throwable) {}

        try {
            ctx.contentResolver.openInputStream(uri)?.use { input ->
                val bytes = input.readBytes()
                val temp = File.createTempFile("decode_", ".wav", ctx.cacheDir)
                temp.writeBytes(bytes)
                val decoded = tryDecodeRiffWavDirect(temp, targetSampleRate)
                temp.delete()
                if (decoded != null) return@withContext decoded
            }
        } catch (_: Throwable) {}

        ShortArray(0)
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

    fun writeWavFile(
        file: File,
        pcm: ShortArray,
        sampleRate: Int = StudioAudioProcessor.SAMPLE_RATE,
        channels: Int = 1,
        bitDepth: Int = 16,
        options: AudioExportOptions = AudioExportOptions()
    ) {
        val byteRate = sampleRate * channels * (bitDepth / 8)
        val dataSize = pcm.size * (bitDepth / 8)
        val totalDataLen = dataSize + 36

        FileOutputStream(file).use { fos ->
            val bb = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            bb.put("RIFF".toByteArray(Charsets.US_ASCII))
            bb.putInt(totalDataLen)
            bb.put("WAVE".toByteArray(Charsets.US_ASCII))
            bb.put("fmt ".toByteArray(Charsets.US_ASCII))
            bb.putInt(16) // SubChunk1Size (16 for PCM)
            bb.putShort(1) // AudioFormat (1 for PCM)
            bb.putShort(channels.toShort())
            bb.putInt(sampleRate)
            bb.putInt(byteRate)
            bb.putShort((channels * (bitDepth / 8)).toShort()) // BlockAlign
            bb.putShort(bitDepth.toShort())
            bb.put("data".toByteArray(Charsets.US_ASCII))
            bb.putInt(dataSize)
            fos.write(bb.array())

            val pcmBytes = ByteBuffer.allocate(pcm.size * 2).order(ByteOrder.LITTLE_ENDIAN)
            for (s in pcm) {
                pcmBytes.putShort(s)
            }
            fos.write(pcmBytes.array())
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
            pcm = StudioAudioProcessor.reverseAudio(pcm)
        }

        if (settings.noiseGateEnabled) {
            val threshDb = (20.0 * kotlin.math.log10(settings.noiseGateThreshold.coerceIn(0.001f, 0.9f).toDouble())).toFloat()
            pcm = StudioMasteringDspEngine.applySingleEffect(
                pcm,
                StudioDspEffectType.NOISE_GATE,
                StudioDspConfig(gateThresholdDb = threshDb, gateRangeDb = -36f),
                sr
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
                pcm,
                StudioDspEffectType.PARAMETRIC_EQ,
                StudioDspConfig(
                    paramLowShelfDb = (settings.bassBoost * 8f + presetLow).coerceIn(-12f, 12f),
                    paramHighMidDb = presetMid,
                    paramHighShelfDb = (settings.trebleBoost * 8f + presetHigh).coerceIn(-12f, 12f)
                ),
                sr
            )
        }

        pcm = StudioAudioProcessor.applyStudioRack(pcm, settings.studioFx, sr)

        if (settings.echoEnabled) {
            pcm = StudioMasteringDspEngine.applySingleEffect(
                pcm,
                StudioDspEffectType.STEREO_DELAY,
                StudioDspConfig(
                    delayMs = settings.echoDelayMs,
                    delayFeedback = settings.echoFeedback,
                    delayMix = settings.echoMix
                ),
                sr
            )
        }

        if (settings.reverbEnabled) {
            pcm = StudioMasteringDspEngine.applySingleEffect(
                pcm,
                StudioDspEffectType.CONVOLUTION_REVERB,
                StudioDspConfig(
                    reverbRoomSize = settings.reverbRoomSize,
                    reverbDamping = settings.reverbDamping,
                    reverbMix = settings.reverbMix
                ),
                sr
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

    suspend fun exportSingleAudioFile(
        mainPcm: ShortArray,
        bgTrackConfig: BgTrackConfig?,
        bgPcm: ShortArray?,
        settings: AudioEditSettings,
        outputFileName: String,
        format: String,
        onProgress: (Float) -> Unit,
        options: AudioExportOptions = AudioExportOptions()
    ): File = withContext(Dispatchers.IO) {
        if (mainPcm.isEmpty()) {
            throw IllegalStateException("Cannot export empty audio track.")
        }
        onProgress(0.15f)

        val sr = options.sampleRate.coerceIn(8000, 96000)
        var rendered = processPcm(mainPcm, settings, sr, channels = 1)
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
        onProgress(0.65f)

        val finalPcm = if (options.stereoOutput) {
            ShortArray(rendered.size * 2).also { st ->
                for (i in rendered.indices) {
                    st[i * 2] = rendered[i]
                    st[i * 2 + 1] = rendered[i]
                }
            }
        } else {
            rendered
        }

        val cleanFormat = format.trim().uppercase()
        val ext = when (cleanFormat) {
            "MP3" -> "mp3"
            "FLAC" -> "flac"
            "M4A" -> "m4a"
            "AAC" -> "aac"
            "OPUS" -> "opus"
            else -> "wav"
        }
        val base = outputFileName.trim().ifBlank { "AccessibleStudio_${System.currentTimeMillis()}" }
            .replace(Regex("\\.(wav|mp3|flac|m4a|aac|opus)$", RegexOption.IGNORE_CASE), "")
        val targetName = "$base.$ext"

        val exportDir = context?.let { StorageExportManager.getAudioExportDirectory(it) }
            ?: File(System.getProperty("java.io.tmpdir") ?: "/tmp")
        if (!exportDir.exists()) exportDir.mkdirs()

        val tempFile = File(exportDir, targetName)
        writeWavFile(
            file = tempFile,
            pcm = finalPcm,
            sampleRate = sr,
            channels = if (options.stereoOutput) 2 else 1,
            bitDepth = options.bitDepth,
            options = options
        )
        onProgress(0.92f)

        val savedFile = if (context != null) {
            StorageExportManager.saveAudioFile(
                context = context,
                sourceFile = tempFile,
                targetFileName = targetName,
                mimeType = StorageExportManager.getAudioMimeType(targetName)
            )
        } else {
            tempFile
        }
        onProgress(1.0f)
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

    fun applyNoiseGate(input: ShortArray, threshold: Float = 0.05f): ShortArray {
        if (input.isEmpty()) return input
        val threshDb = (20.0 * kotlin.math.log10(threshold.coerceIn(0.001f, 0.9f).toDouble())).toFloat()
        return StudioMasteringDspEngine.applySingleEffect(samples = input, sampleRate = StudioAudioProcessor.SAMPLE_RATE, effect = StudioDspEffectType.NOISE_GATE, config = StudioDspConfig(gateThresholdDb = threshDb, gateRangeDb = -36f))
    }

    fun applyEqualizerPreset(input: ShortArray, preset: EqPreset): ShortArray {
        if (input.isEmpty()) return input
        val (low, mid, high) = when (preset) {
            EqPreset.BASS_BOOST -> Triple(6f, 0f, 0f)
            EqPreset.TREBLE_BOOST -> Triple(0f, 0f, 6f)
            EqPreset.VOCAL_BOOST -> Triple(-2f, 4f, 3f)
            EqPreset.RADIO_LOFI -> Triple(-6f, 5f, -8f)
            else -> Triple(0f, 0f, 0f)
        }
        return StudioMasteringDspEngine.applySingleEffect(samples = input, sampleRate = StudioAudioProcessor.SAMPLE_RATE, effect = StudioDspEffectType.PARAMETRIC_EQ, config = StudioDspConfig(paramLowShelfDb = low, paramHighMidDb = mid, paramHighShelfDb = high))
    }

    fun applyNoiseReduction(input: ShortArray, intensity: Float = 0.5f): ShortArray {
        if (input.isEmpty()) return input
        return AdaptiveSpectralDenoiser.processOffline(samples = input, sampleRate = StudioAudioProcessor.SAMPLE_RATE, channels = 1, params = SpectralDenoiseParams.fromLegacyIntensity(intensity, true))
    }
}
