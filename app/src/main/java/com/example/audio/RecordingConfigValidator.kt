package com.example.audio

import com.example.data.RecordingAudioSource
import com.example.data.StudioSettingsState

data class ResolvedRecordingConfig(
    val sampleRateHz: Int,
    val bitrateKbps: Int,
    val channelCount: Int,
    val channelMask: Int,
    val audioSource: RecordingAudioSource,
    val minBufferBytes: Int,
    val fallbackNotes: List<String>
) {
    fun summaryLabel(): String = "${if (channelCount == 2) "Stereo" else "Mono"}, ${sampleRateHz}Hz"
}

interface RecordingCapabilityProbe {
    fun isSampleRateSupported(sampleRateHz: Int): Boolean = true
    fun isSourceSupported(source: RecordingAudioSource): Boolean = true
}

object AndroidRecordingCapabilityProbe : RecordingCapabilityProbe

object RecordingConfigValidator {
    fun resolve(
        settings: StudioSettingsState,
        probe: RecordingCapabilityProbe = AndroidRecordingCapabilityProbe
    ): ResolvedRecordingConfig {
        val sr = if (probe.isSampleRateSupported(settings.recordingSampleRateHz)) settings.recordingSampleRateHz else 44100
        val source = if (probe.isSourceSupported(settings.recordingAudioSource)) settings.recordingAudioSource else RecordingAudioSource.VOICE_RECOGNITION
        val chCount = settings.recordingChannelMode.channelCount
        val chMask = settings.recordingChannelMode.channelMask
        val minBuf = 2048 * chCount * 2
        val notes = mutableListOf<String>()
        if (sr != settings.recordingSampleRateHz) {
            notes.add("Sample rate ${settings.recordingSampleRateHz} fell back to $sr Hz.")
        }
        if (source != settings.recordingAudioSource) {
            notes.add("Audio source fell back to ${source.label}.")
        }
        return ResolvedRecordingConfig(
            sampleRateHz = sr,
            bitrateKbps = settings.recordingBitrateKbps,
            channelCount = chCount,
            channelMask = chMask,
            audioSource = source,
            minBufferBytes = minBuf,
            fallbackNotes = notes
        )
    }

    fun sourceFallbackChain(preferred: RecordingAudioSource): List<RecordingAudioSource> {
        val list = mutableListOf(preferred)
        for (src in RecordingAudioSource.entries) {
            if (src !in list) list.add(src)
        }
        return list
    }
}
