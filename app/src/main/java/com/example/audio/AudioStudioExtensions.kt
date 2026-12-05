package com.example.audio

import android.content.Context
import android.net.Uri
import java.io.File

fun WavAudioProcessor.applyEcho(
    input: ShortArray,
    delayMs: Long = 320L,
    feedback: Float = 0.35f,
    mix: Float = 0.4f,
    sampleRate: Int = StudioAudioProcessor.SAMPLE_RATE
): ShortArray {
    if (input.isEmpty()) return input
    return StudioMasteringDspEngine.applySingleEffect(
        samples = input,
        sampleRate = sampleRate,
        effect = StudioDspEffectType.STEREO_DELAY,
        config = StudioDspConfig(delayMs = delayMs, delayFeedback = feedback, delayMix = mix)
    )
}

fun WavAudioProcessor.applyReverb(
    input: ShortArray,
    roomSize: Float = 0.5f,
    damping: Float = 0.4f,
    mix: Float = 0.35f,
    sampleRate: Int = StudioAudioProcessor.SAMPLE_RATE
): ShortArray {
    if (input.isEmpty()) return input
    return StudioMasteringDspEngine.applySingleEffect(
        samples = input,
        sampleRate = sampleRate,
        effect = StudioDspEffectType.CONVOLUTION_REVERB,
        config = StudioDspConfig(reverbRoomSize = roomSize, reverbDamping = damping, reverbMix = mix)
    )
}

fun WavAudioProcessor.applyNoiseGate(
    input: ShortArray,
    threshold: Float = 0.05f
): ShortArray {
    if (input.isEmpty()) return input
    val threshDb = (20.0 * kotlin.math.log10(threshold.coerceIn(0.001f, 0.9f).toDouble())).toFloat()
    return StudioMasteringDspEngine.applySingleEffect(
        samples = input,
        sampleRate = StudioAudioProcessor.SAMPLE_RATE,
        effect = StudioDspEffectType.NOISE_GATE,
        config = StudioDspConfig(gateThresholdDb = threshDb, gateRangeDb = -36f)
    )
}

fun WavAudioProcessor.applyEqualizerPreset(
    input: ShortArray,
    preset: EqPreset
): ShortArray {
    if (input.isEmpty()) return input
    val (low, mid, high) = when (preset) {
        EqPreset.BASS_BOOST -> Triple(6f, 0f, 0f)
        EqPreset.TREBLE_BOOST -> Triple(0f, 0f, 6f)
        EqPreset.VOCAL_BOOST -> Triple(-2f, 4f, 3f)
        EqPreset.RADIO_LOFI -> Triple(-6f, 5f, -8f)
        else -> Triple(0f, 0f, 0f)
    }
    return StudioMasteringDspEngine.applySingleEffect(
        samples = input,
        sampleRate = StudioAudioProcessor.SAMPLE_RATE,
        effect = StudioDspEffectType.PARAMETRIC_EQ,
        config = StudioDspConfig(paramLowShelfDb = low, paramHighMidDb = mid, paramHighShelfDb = high)
    )
}

fun WavAudioProcessor.applyNoiseReduction(
    input: ShortArray,
    intensity: Float = 0.5f
): ShortArray {
    if (input.isEmpty()) return input
    return AdaptiveSpectralDenoiser.processOffline(
        samples = input,
        sampleRate = StudioAudioProcessor.SAMPLE_RATE,
        channels = 1,
        params = SpectralDenoiseParams.fromLegacyIntensity(intensity, true)
    )
}

fun WavAudioProcessor.queryAudioDisplayName(uri: Uri): String {
    return queryAudioDisplayName(null, uri)
}

fun WavAudioProcessor.generateDemoPcm(type: DemoAudioType, durationSec: Int = 3): ShortArray {
    return generateDemoPcm(StudioAudioProcessor.SAMPLE_RATE, durationSec)
}

// StudioAudioProcessor extensions
fun StudioAudioProcessor.applyEcho(
    input: ShortArray,
    delayMs: Float = 300f,
    feedback: Float = 0.4f,
    mix: Float = 0.4f
): ShortArray = WavAudioProcessor(null).applyEcho(input, delayMs.toLong(), feedback, mix)

fun StudioAudioProcessor.applyReverb(
    input: ShortArray,
    roomSize: Float = 0.5f,
    damping: Float = 0.5f,
    mix: Float = 0.35f
): ShortArray = WavAudioProcessor(null).applyReverb(input, roomSize, damping, mix)

fun StudioAudioProcessor.applyNoiseGate(
    input: ShortArray,
    threshold: Float = 0.05f
): ShortArray = WavAudioProcessor(null).applyNoiseGate(input, threshold)

fun StudioAudioProcessor.applyEqualizerPreset(
    input: ShortArray,
    preset: EqPreset
): ShortArray = WavAudioProcessor(null).applyEqualizerPreset(input, preset)

fun queryAudioDisplayName(context: Context?, uri: Uri): String {
    if (context != null) {
        try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        cursor.getString(idx)?.let { return it }
                    }
                }
            }
        } catch (_: Throwable) {}
    }
    return uri.lastPathSegment ?: "Audio.wav"
}

fun generateDemoPcm(sampleRate: Int = 44100, durationSec: Int = 3): ShortArray {
    return StudioAudioProcessor.generateTone("sine", 440f, durationSec, sampleRate)
}

// Formatting extensions
val Long.durationFormatted: String
    get() {
        val totalSec = (this / 1000).coerceAtLeast(0L)
        val mins = totalSec / 60
        val secs = totalSec % 60
        return String.format("%d:%02d", mins, secs)
    }

val Int.durationFormatted: String
    get() = (this.toLong()).durationFormatted

val Long.durationSpoken: String
    get() {
        val sec = (this / 1000).coerceAtLeast(0L)
        return if (sec < 60) "$sec seconds" else "${sec / 60} minutes and ${sec % 60} seconds"
    }

val Long.sizeFormatted: String
    get() {
        if (this < 1024) return "$this B"
        if (this < 1024 * 1024) return "${(this / 1024)} KB"
        return String.format("%.1f MB", this.toDouble() / (1024.0 * 1024.0))
    }

val File.sizeFormatted: String
    get() = if (exists()) length().sizeFormatted else "0 B"

val File.durationSpoken: String
    get() = "Audio file"

val File.durationFormatted: String
    get() = "0:00"

fun formatPlaybackRateLabel(rate: Float): String {
    return String.format("%.2fx", rate)
}

val summaryLabel: String
    get() = "Audio Summary"

val recordingChannelCount: Int = 1
