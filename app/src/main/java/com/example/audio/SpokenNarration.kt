package com.example.audio

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Words he types, spoken by the phone's own text to speech engine and written to a WAV.
 *
 * Nothing is downloaded and nothing is added to the app: the engine is a system service. When the phone
 * has no engine, or no voice for a language, this says so in plain words instead of failing quietly.
 */
object SpokenNarration {

    data class VoiceChoice(val name: String, val label: String, val locale: String)

    /** The spoken words as the app needs them: samples at the app's own rate, a saved file, and a length. */
    data class SpokenClip(val pcm: ShortArray, val sampleRate: Int, val filePath: String, val durationMs: Long)

    class SpokenNarrationException(message: String) : Exception(message)

    private const val PREFS = "spoken_narration"
    private const val VOICE_KEY = "voice_name"

    /** The voice he chose last time, so the app opens on it instead of on whatever comes first. */
    fun savedVoiceName(context: Context): String? =
        runCatching {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(VOICE_KEY, null)
        }.getOrNull()?.takeIf { it.isNotBlank() }

    fun rememberVoice(context: Context, voiceName: String?) {
        runCatching {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(VOICE_KEY, voiceName)
                .apply()
        }
    }

    /** True when the list has a voice for this language, whatever the region. */
    fun hasLanguage(voices: List<VoiceChoice>, languageCode: String): Boolean =
        voices.any { choice ->
            choice.locale.substringBefore('-').equals(languageCode, ignoreCase = true)
        }

    /** Opens the phone's own text to speech settings, where a missing language is installed. */
    fun openTtsSettings(context: Context): Boolean {
        val tries = listOf(
            android.content.Intent("com.android.settings.TTS_SETTINGS"),
            android.content.Intent(android.provider.Settings.ACTION_SETTINGS)
        )
        for (intent in tries) {
            intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            val opened = runCatching { context.startActivity(intent) }.isSuccess
            if (opened) return true
        }
        return false
    }

    /**
     * Speaks a short sample with one voice and writes nothing, so a voice can be judged by ear.
     */
    suspend fun previewVoice(context: Context, voiceName: String, sample: String): Unit = withContext(Dispatchers.IO) {
        var engine: TextToSpeech? = null
        try {
            val ready = CountDownLatch(1)
            var status = TextToSpeech.ERROR
            engine = TextToSpeech(context.applicationContext) { result ->
                status = result
                ready.countDown()
            }
            if (!ready.await(12, TimeUnit.SECONDS)) {
                throw SpokenNarrationException("The phone's text to speech engine did not start.")
            }
            if (status != TextToSpeech.SUCCESS) {
                throw SpokenNarrationException("This phone has no text to speech engine installed.")
            }
            val voice = engine.voices?.firstOrNull { it.name == voiceName }
                ?: throw SpokenNarrationException("That voice is no longer installed on this phone.")
            engine.voice = voice
            engine.language = voice.locale
            val done = CountDownLatch(1)
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) {
                    done.countDown()
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    done.countDown()
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    done.countDown()
                }
            })
            engine.speak(sample, TextToSpeech.QUEUE_FLUSH, null, "voice_preview")
            if (!done.await(30, TimeUnit.SECONDS)) {
                throw SpokenNarrationException("The phone's speech engine did not finish the sample.")
            }
        } finally {
            runCatching { engine?.stop() }
            runCatching { engine?.shutdown() }
        }
    }

    /** Opens the engine, reports what it has, and closes it again. */
    suspend fun listVoices(context: Context): List<VoiceChoice> = withContext(Dispatchers.IO) {
        var engine: TextToSpeech? = null
        try {
            val latch = CountDownLatch(1)
            var status = TextToSpeech.ERROR
            engine = TextToSpeech(context.applicationContext) { result ->
                status = result
                latch.countDown()
            }
            if (!latch.await(12, TimeUnit.SECONDS)) {
                throw SpokenNarrationException("The phone's text to speech engine did not start.")
            }
            if (status != TextToSpeech.SUCCESS) {
                throw SpokenNarrationException("This phone has no text to speech engine installed.")
            }
            val voices = engine.voices ?: emptySet<Voice>()
            voices
                .filter { it.name.isNotBlank() && !it.isNetworkConnectionRequired }
                .map { voice ->
                    VoiceChoice(
                        name = voice.name,
                        label = describe(voice.locale, voice.name),
                        locale = voice.locale.toLanguageTag()
                    )
                }
                .sortedBy { it.label }
        } finally {
            runCatching { engine?.shutdown() }
        }
    }

    private fun describe(locale: Locale, name: String): String {
        val language = runCatching { locale.getDisplayLanguage(Locale.getDefault()) }.getOrDefault(locale.language)
        val country = runCatching { locale.getDisplayCountry(Locale.getDefault()) }.getOrDefault("")
        val where = if (country.isBlank()) language else "$language, $country"
        val shortName = name.substringAfterLast('-').ifBlank { name }
        return "$where, voice $shortName"
    }

    /**
     * Speaks the words into a WAV file. Returns the length in milliseconds, measured from the written file.
     */
    suspend fun speakToClip(
        context: Context,
        text: String,
        voiceName: String?,
        rate: Float = 1.0f,
        pitch: Float = 1.0f,
        label: String = "Spoken narration"
    ): SpokenClip = withContext(Dispatchers.IO) {
        if (text.isBlank()) throw SpokenNarrationException("There are no words to speak yet.")
        var engine: TextToSpeech? = null
        try {
            val ready = CountDownLatch(1)
            var status = TextToSpeech.ERROR
            engine = TextToSpeech(context.applicationContext) { result ->
                status = result
                ready.countDown()
            }
            if (!ready.await(12, TimeUnit.SECONDS)) {
                throw SpokenNarrationException("The phone's text to speech engine did not start.")
            }
            if (status != TextToSpeech.SUCCESS) {
                throw SpokenNarrationException("This phone has no text to speech engine installed, so the words cannot be spoken here.")
            }
            if (!voiceName.isNullOrBlank()) {
                val voice = engine.voices?.firstOrNull { it.name == voiceName }
                if (voice == null) {
                    throw SpokenNarrationException("That voice is no longer installed on this phone.")
                }
                engine.voice = voice
                engine.language = voice.locale
            } else {
                val language = engine.setLanguage(Locale.getDefault())
                if (language == TextToSpeech.LANG_MISSING_DATA || language == TextToSpeech.LANG_NOT_SUPPORTED) {
                    throw SpokenNarrationException("This phone has no voice for ${Locale.getDefault().displayLanguage}. Open the phone's text to speech settings to download one.")
                }
            }
            engine.setSpeechRate(rate.coerceIn(0.5f, 2.0f))
            engine.setPitch(pitch.coerceIn(0.5f, 2.0f))
            val tempFile = File(context.cacheDir, "tts_${System.currentTimeMillis()}.wav")
            if (tempFile.exists()) tempFile.delete()
            val done = CountDownLatch(1)
            var error: String? = null
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) {
                    done.countDown()
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    error = "The phone's speech engine could not write the words to a file."
                    done.countDown()
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    error = when (errorCode) {
                        TextToSpeech.ERROR_OUTPUT -> "The phone's speech engine could not write the file."
                        TextToSpeech.ERROR_SYNTHESIS -> "The phone's speech engine could not speak these words."
                        else -> "The phone's speech engine stopped with error $errorCode."
                    }
                    done.countDown()
                }
            })
            val params = Bundle()
            val result = engine.synthesizeToFile(text, params, tempFile, "caption_narration")
            if (result != TextToSpeech.SUCCESS) {
                throw SpokenNarrationException("The phone's speech engine refused to write the words to a file.")
            }
            if (!done.await(60, TimeUnit.SECONDS)) {
                throw SpokenNarrationException("The phone's speech engine did not finish in a minute.")
            }
            error?.let { throw SpokenNarrationException(it) }
            if (!tempFile.isFile || tempFile.length() < 44L) {
                throw SpokenNarrationException("The phone's speech engine wrote no sound.")
            }
            importClip(context, tempFile, label)
        } finally {
            runCatching { engine?.shutdown() }
        }
    }

    /** Reads what the engine wrote, resamples it to the app's own rate, and saves it beside the recordings. */
    private fun importClip(context: Context, tempFile: File, label: String): SpokenClip {
        val bytes = tempFile.readBytes()
        if (bytes.size < 44) throw SpokenNarrationException("The phone's speech engine wrote no sound.")
        fun int32(at: Int): Int =
            (bytes[at].toInt() and 0xFF) or
                ((bytes[at + 1].toInt() and 0xFF) shl 8) or
                ((bytes[at + 2].toInt() and 0xFF) shl 16) or
                ((bytes[at + 3].toInt() and 0xFF) shl 24)
        fun int16(at: Int): Int =
            (bytes[at].toInt() and 0xFF) or ((bytes[at + 1].toInt() and 0xFF) shl 8)
        var channels = 1
        var sourceRate = 22050
        var bits = 16
        var dataOffset = 44
        var dataSize = bytes.size - 44
        if (bytes.size > 36) {
            channels = int16(22).coerceAtLeast(1)
            sourceRate = int32(24).takeIf { it > 0 } ?: 22050
            bits = int16(34).takeIf { it > 0 } ?: 16
            val declared = int32(40)
            dataSize = if (declared in 1..(bytes.size - 44)) declared else bytes.size - 44
        }
        if (bits != 16) throw SpokenNarrationException("The phone's speech engine wrote sound this app cannot read.")
        val frames = (dataSize / 2 / channels).coerceAtLeast(1)
        val mono = ShortArray(frames)
        for (index in 0 until frames) {
            var sum = 0
            for (channel in 0 until channels) {
                val at = dataOffset + (index * channels + channel) * 2
                if (at + 1 < bytes.size) {
                    sum += ((bytes[at].toInt() and 0xFF) or (bytes[at + 1].toInt() shl 8))
                }
            }
            mono[index] = (sum / channels).toShort()
        }
        runCatching { tempFile.delete() }
        val target = StudioAudioProcessor.SAMPLE_RATE
        val resampled = if (sourceRate == target) {
            mono
        } else {
            val ratio = sourceRate.toDouble() / target.toDouble()
            val outCount = (frames / ratio).toInt().coerceAtLeast(1)
            ShortArray(outCount) { index ->
                val position = index * ratio
                val left = position.toInt().coerceIn(0, frames - 1)
                val right = (left + 1).coerceAtMost(frames - 1)
                val fraction = position - left
                ((mono[left] * (1.0 - fraction)) + (mono[right] * fraction)).toInt().toShort()
            }
        }
        val dir = File(context.filesDir, "narrations")
        if (!dir.exists()) dir.mkdirs()
        val saved = File(dir, "spoken_${System.currentTimeMillis()}.wav")
        WavAudioProcessor(context).writeWavFile(
            file = saved,
            pcm = resampled,
            sampleRate = target,
            channels = 1,
            bitDepth = 16
        )
        val durationMs = ((resampled.size.toDouble() / target.toDouble()) * 1000.0).toLong()
        return SpokenClip(resampled, target, saved.absolutePath, durationMs)
    }
}
