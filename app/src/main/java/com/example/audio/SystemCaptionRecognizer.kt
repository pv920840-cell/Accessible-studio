package com.example.audio

import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

/**
 * Captions from the phone's own speech engine, before the app's own model is tried.
 *
 * Android has an official way to hand a recogniser an audio file instead of the microphone:
 * RecognizerIntent.EXTRA_AUDIO_SOURCE, from Android 13, with the channel count, the encoding and
 * the sample rate beside it. From Android 16 the system also carries an on-device speech engine
 * with its own models in the system partition, so nothing is downloaded.
 *
 * Two things this refuses to do:
 *  - It never runs when on-device recognition is not genuinely available. The platform warns that
 *    a recogniser which does not support the audio source extra will quietly open the microphone
 *    instead, and a caption run that listens to the room is worse than no captions at all.
 *  - It never guesses. Every failure comes back as Unavailable with a plain reason, and the caller
 *    then uses the app's own model.
 */
object SystemCaptionRecognizer {

    data class Segment(val startMs: Long, val endMs: Long, val text: String)

    sealed class Outcome {
        data class Success(val segments: List<Segment>, val engine: String) : Outcome()
        data class Unavailable(val spoken: String, val detail: String) : Outcome()
    }

    /** The system engine is built for utterances, not half hour files, so the audio is fed in pieces. */
    const val SEGMENT_MS = 15_000L

    private const val SAMPLE_RATE = 16_000
    const val HINDI_LOCALE = "hi-IN"
    const val ENGLISH_LOCALE = "en-US"

    data class LocaleSupport(val installed: Boolean, val spoken: String, val detail: String)
    data class OfflineLanguageSupport(val spoken: String, val detail: String)

    suspend fun probeOfflineLanguages(context: Context): OfflineLanguageSupport {
        val hindi = probeLocale(context, HINDI_LOCALE, "Hindi")
        val english = probeLocale(context, ENGLISH_LOCALE, "English")
        val removal = if (english.installed) {
            "Without the bundled model, English would rely on the phone and would be unavailable for clips it cannot transcribe."
        } else {
            "Without the bundled model or another English fallback, English captions could be unavailable on this phone."
        }
        return OfflineLanguageSupport(
            "${hindi.spoken} ${english.spoken} $removal",
            "${hindi.detail}\n${english.detail}\n$removal\nInstalled support is reported by the phone and does not prove a video audio file will transcribe."
        )
    }

    /** Queries the recognizer with a silent file descriptor. It never starts recognition. */
    private suspend fun probeLocale(context: Context, tag: String, language: String): LocaleSupport = withContext(Dispatchers.Main) {
        if (!isOnDeviceAvailable(context)) return@withContext LocaleSupport(false,
            "No on-device recognizer was available to check $language.",
            "No on-device recognizer available for $tag on Android SDK ${Build.VERSION.SDK_INT}.")
        var sample: File? = null
        var descriptor: ParcelFileDescriptor? = null
        var engine: SpeechRecognizer? = null
        try {
            val file = withContext(Dispatchers.IO) {
                File.createTempFile("caption_support_", ".pcm", context.cacheDir).also { sample = it; writePcm(it, ShortArray(SAMPLE_RATE / 4)) }
            }
            val handle = withContext(Dispatchers.IO) {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).also { descriptor = it }
            }
            val recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            engine = recognizer
            checkLocaleSupport(context, recognizer, fileRequest(handle, tag), tag, language)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            LocaleSupport(false, "Offline $language support could not be checked.",
                "$tag support query failed: ${e.javaClass.simpleName}: ${e.message.orEmpty()}")
        } finally {
            runCatching { engine?.destroy() }
            runCatching { descriptor?.close() }
            withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) { sample?.delete() }
        }
    }

    fun isOnDeviceAvailable(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 33) return false
        return try {
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        } catch (_: Throwable) {
            false
        }
    }

    fun describe(context: Context): String {
        val sdk = Build.VERSION.SDK_INT
        val recognition = try {
            SpeechRecognizer.isRecognitionAvailable(context)
        } catch (_: Throwable) {
            false
        }
        val onDevice = isOnDeviceAvailable(context)
        return "Android SDK " + sdk + ", any recogniser: " + recognition + ", on device recogniser: " + onDevice
    }

    suspend fun transcribe(
        context: Context,
        pcm16k: ShortArray,
        languageTag: String? = null,
        onProgress: (Float) -> Unit = {}
    ): Outcome {
        if (Build.VERSION.SDK_INT < 33) {
            return Outcome.Unavailable(
                spoken = "This Android version cannot hand a sound file to its speech engine, so the app's own model is used.",
                detail = describe(context)
            )
        }
        if (!isOnDeviceAvailable(context)) {
            return Outcome.Unavailable(
                spoken = "This phone has no speech engine of its own that works without the network, so the app's own model is used.",
                detail = describe(context)
            )
        }
        if (pcm16k.isEmpty()) {
            return Outcome.Unavailable(
                spoken = "There is no sound in this video to caption.",
                detail = "The decoded audio was empty."
            )
        }
        val isHindi = languageTag == HINDI_LOCALE
        val windows = windowsFor(pcm16k.size)
        val segments = mutableListOf<Segment>()
        var index = 0
        // Each recogniser call hops to the main thread, which is where Android requires a
        // SpeechRecognizer to live, and every wait in this loop suspends rather than blocks.
        var timeouts = 0
        while (index < windows.size) {
            val window = windows[index]
            val slice = pcm16k.copyOfRange(window.first, window.second)
            val startMs = (window.first.toLong() * 1000L) / SAMPLE_RATE.toLong()
            val endMs = (window.second.toLong() * 1000L) / SAMPLE_RATE.toLong()
            when (val one = runOne(context, slice, languageTag, verifyHindi = index == 0 && languageTag == HINDI_LOCALE)) {
                is One.Failed -> {
                    if (one.supportRefusal) return Outcome.Unavailable(one.spoken, one.detail)
                    // One bad piece is not a reason to give up, but two in a row means this phone's
                    // engine is not going to answer, so the app's own model takes over at once
                    // instead of the user waiting out another timeout for every piece.
                    timeouts++
                    if (timeouts >= 2) {
                        val reason = if (isHindi) "The phone could not make offline Hindi captions from this video." else one.spoken
                        return Outcome.Unavailable(reason, one.detail + " | " + describe(context))
                    }
                    index++
                    continue
                }
                is One.Ok -> {
                    timeouts = 0
                    if (one.text.isNotBlank()) {
                        segments.add(Segment(startMs, endMs, one.text))
                    }
                }
            }
            index++
            onProgress(index.toFloat() / windows.size.toFloat())
        }
        if (segments.isEmpty()) {
            return Outcome.Unavailable(
                spoken = if (isHindi) "The phone did not return Hindi captions from this video." else
                    "The phone's speech engine heard no words, so the app's own model is used.",
                detail = "On device recognition ran over " + windows.size + " pieces and returned no text. " + describe(context)
            )
        }
        return Outcome.Success(segments, "the phone's own speech engine")
    }

    private fun windowsFor(sampleCount: Int): List<Pair<Int, Int>> {
        val per = (SEGMENT_MS * SAMPLE_RATE / 1000L).toInt()
        val out = mutableListOf<Pair<Int, Int>>()
        var from = 0
        while (from < sampleCount) {
            val to = minOf(sampleCount, from + per)
            if (to - from > SAMPLE_RATE / 4) out.add(from to to)
            from = to
        }
        return out
    }

    private sealed class One {
        data class Ok(val text: String) : One()
        data class Failed(val spoken: String, val detail: String, val supportRefusal: Boolean = false) : One()
    }

    private suspend fun runOne(
        context: Context,
        pcm: ShortArray,
        languageTag: String?,
        verifyHindi: Boolean
    ): One = withContext(Dispatchers.Main) {
        val file = File(context.cacheDir, "caption_seg_" + System.currentTimeMillis() + ".pcm")
        try {
            withContext(Dispatchers.IO) { writePcm(file, pcm) }
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            return@withContext One.Failed(
                "The sound could not be prepared for the phone's speech engine.",
                "Writing the segment failed: " + t.javaClass.name + ": " + (t.message ?: "")
            )
        }
        var descriptor: ParcelFileDescriptor? = null
        var recognizer: SpeechRecognizer? = null
        try {
            descriptor = withContext(Dispatchers.IO) {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            }
            val intent = fileRequest(descriptor, languageTag)
            val done = CompletableDeferred<One>()
            val created = if (languageTag == HINDI_LOCALE) {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            } else {
                SpeechRecognizer.createSpeechRecognizer(context)
            }
            recognizer = created
            val hindiSegments = mutableListOf<String>()
            created.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onResults(results: Bundle?) {
                    if (languageTag == HINDI_LOCALE) {
                        done.complete(One.Failed(
                            "The phone did not confirm that it used the video's audio for Hindi captions.",
                            "The hi-IN recognizer returned ordinary results instead of the requested audio-source session.",
                            supportRefusal = true
                        ))
                    } else {
                        val words = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.joinToString(" ")?.trim().orEmpty()
                        done.complete(One.Ok(words))
                    }
                }

                override fun onSegmentResults(segmentResults: Bundle) {
                    if (languageTag == HINDI_LOCALE) {
                        val line = segmentResults.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()?.trim().orEmpty()
                        if (line.isNotEmpty() && line != hindiSegments.lastOrNull()) hindiSegments.add(line)
                    }
                }

                override fun onEndOfSegmentedSession() {
                    if (languageTag == HINDI_LOCALE) done.complete(One.Ok(hindiSegments.joinToString(" ")))
                }

                override fun onError(error: Int) {
                    done.complete(One.Failed(spokenFor(error), "Recogniser error code " + error + " (" + nameFor(error) + ")"))
                }
            })
            if (verifyHindi) {
                val support = checkLocaleSupport(context, created, intent, HINDI_LOCALE, "Hindi")
                if (!support.installed) return@withContext One.Failed(support.spoken, support.detail, supportRefusal = true)
            }
            created.startListening(intent)
            // The engine is built for utterances. If it has not answered in twelve seconds it is
            // not going to, and the model path is the honest next step rather than a long wait.
            val timeoutMs = 12_000L
            val outcome = withTimeoutOrNull(timeoutMs) { done.await() }
            if (outcome == null) {
                One.Failed(
                    "The phone's speech engine did not answer in time, so the app's own model is used.",
                    "No result and no error within " + timeoutMs + " milliseconds."
                )
            } else {
                outcome
            }
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            One.Failed(
                "The phone's speech engine could not be used, so the app's own model is used.",
                "Starting the recogniser failed: " + t.javaClass.name + ": " + (t.message ?: "")
            )
        } finally {
            runCatching { recognizer?.stopListening() }
            runCatching { recognizer?.destroy() }
            runCatching { descriptor?.close() }
            runCatching { file.delete() }
        }
    }

    private fun fileRequest(descriptor: ParcelFileDescriptor, languageTag: String?) =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            if (!languageTag.isNullOrBlank()) putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, descriptor)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, SAMPLE_RATE)
            if (languageTag == HINDI_LOCALE) {
                putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_AUDIO_SOURCE)
            }
        }

    /** Check the same audio-source request on the actual recognizer, not a device-wide language list. */
    private suspend fun checkLocaleSupport(
        context: Context,
        recognizer: SpeechRecognizer,
        intent: Intent,
        tag: String,
        language: String
    ): LocaleSupport {
        if (Build.VERSION.SDK_INT < 33) return LocaleSupport(false,
            "This Android version cannot check offline $language support.",
            "$tag speech recognition support query requires Android 13 or later."
        )
        val callback = CompletableDeferred<Pair<RecognitionSupport?, Int?>>()
        recognizer.checkRecognitionSupport(intent, context.mainExecutor, object : RecognitionSupportCallback {
            override fun onSupportResult(support: RecognitionSupport) {
                callback.complete(support to null)
            }
            override fun onError(error: Int) {
                callback.complete(null to error)
            }
        })
        val reply = withTimeoutOrNull(4000L) { callback.await() }
        val support = reply?.first
        if (support == null) return LocaleSupport(false,
            "The phone's speech engine did not confirm offline $language for audio files.",
            "$tag request was not confirmed; support callback error: ${reply?.second ?: "none before timeout"}."
        )
        fun List<String>.matchesLocale() = any {
            val normalized = it.replace('_', '-')
            normalized.equals(tag, ignoreCase = true) || normalized.equals(tag.substringBefore('-'), ignoreCase = true)
        }
        val installed = support.installedOnDeviceLanguages
        val supported = support.supportedOnDeviceLanguages
        val pending = support.pendingOnDeviceLanguages
        val detail = "Requested $tag. Installed offline: $installed; supported offline: $supported; pending: $pending."
        return when {
            installed.matchesLocale() -> LocaleSupport(true, "The phone reports that offline $language is installed ($tag).", detail)
            pending.matchesLocale() -> LocaleSupport(false, "The phone's offline $language speech model is still downloading ($tag).", detail)
            supported.matchesLocale() -> LocaleSupport(false, "The phone supports offline $language, but its model is not installed ($tag).", detail)
            else -> LocaleSupport(false, "The phone did not report offline $language support ($tag).", detail)
        }
    }

    private fun writePcm(file: File, pcm: ShortArray) {
        file.outputStream().use { out ->
            val buffer = ByteArray(pcm.size * 2)
            var index = 0
            for (sample in pcm) {
                buffer[index] = (sample.toInt() and 0xFF).toByte()
                buffer[index + 1] = ((sample.toInt() shr 8) and 0xFF).toByte()
                index += 2
            }
            out.write(buffer)
        }
    }

    private fun spokenFor(error: Int): String = when (error) {
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
            "The phone's speech engine wanted the network, so the app's own model is used instead."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
            "The phone's speech engine needs the microphone permission, so the app's own model is used."
        SpeechRecognizer.ERROR_AUDIO ->
            "The phone's speech engine could not read the sound, so the app's own model is used."
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT, SpeechRecognizer.ERROR_NO_MATCH ->
            "The phone's speech engine heard no words, so the app's own model is used."
        SpeechRecognizer.ERROR_SERVER, SpeechRecognizer.ERROR_CLIENT ->
            "The phone's speech engine failed, so the app's own model is used."
        else -> "The phone's speech engine could not be used, so the app's own model is used."
    }

    private fun nameFor(error: Int): String = when (error) {
        SpeechRecognizer.ERROR_AUDIO -> "ERROR_AUDIO"
        SpeechRecognizer.ERROR_CLIENT -> "ERROR_CLIENT"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "ERROR_INSUFFICIENT_PERMISSIONS"
        SpeechRecognizer.ERROR_NETWORK -> "ERROR_NETWORK"
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "ERROR_NETWORK_TIMEOUT"
        SpeechRecognizer.ERROR_NO_MATCH -> "ERROR_NO_MATCH"
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "ERROR_RECOGNIZER_BUSY"
        SpeechRecognizer.ERROR_SERVER -> "ERROR_SERVER"
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "ERROR_SPEECH_TIMEOUT"
        SpeechRecognizer.ERROR_TOO_MANY_REQUESTS -> "ERROR_TOO_MANY_REQUESTS"
        else -> "error " + error
    }
}
