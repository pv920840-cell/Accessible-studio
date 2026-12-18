package com.example.audio

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import kotlinx.coroutines.CancellationException
import com.example.video.SubtitleCue
import org.json.JSONObject
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Automatic captions from a video's own sound, on the phone, with Whisper tiny.
 *
 * The pipeline here is a port of a version that was run against the real model on real speech and checked
 * word for word, so the mel filterbank, the decoder loop, the cue times and the tokenizer are not guesses.
 *
 * Nothing here touches the project: it takes 16 kHz mono samples and hands back cues. The caller decides
 * what to do with them, and every failure comes back as a message the caller can speak.
 */
object CaptionEngine {

    const val SAMPLE_RATE = 16_000
    class UsePhoneForLanguage(val code: String) : Exception()
    const val MODEL_TOTAL_BYTES = 43_330_105L

    private const val BASE_URL = "https://huggingface.co/pdnhan/whisper-tiny-mobile/resolve/main/"
    private const val ENCODER_FILE = "encoder_model_quantized.onnx"
    private const val DECODER_FILE = "decoder_model_merged_quantized.onnx"
    private const val TOKENIZER_FILE = "tokenizer.json"
    private const val VOCAB_CACHE = "vocab.tsv"

    private const val N_FFT = 400
    private const val HOP = 160
    private const val N_MEL = 80
    private const val MAX_FRAMES = 3000
    private const val CHUNK_SAMPLES = 480_000

    private const val TOKEN_SOT = 50258L
    private const val TOKEN_EOT = 50257L
    private const val FIRST_LANGUAGE_TOKEN = 50259
    // Ordered by special-token ID in the bundled tokenizer.json.
    private val languageCodes = listOf(
        "en", "zh", "de", "es", "ru", "ko", "fr", "ja", "pt", "tr", "pl", "ca", "nl", "ar", "sv",
        "it", "id", "hi", "fi", "vi", "he", "uk", "el", "ms", "cs", "ro", "da", "hu", "ta", "no",
        "th", "ur", "hr", "bg", "lt", "la", "mi", "ml", "cy", "sk", "te", "fa", "lv", "bn", "sr",
        "az", "sl", "kn", "et", "mk", "br", "eu", "is", "hy", "ne", "mn", "bs", "kk", "sq", "sw",
        "gl", "mr", "pa", "si", "km", "sn", "yo", "so", "af", "oc", "ka", "be", "tg", "sd", "gu",
        "am", "yi", "lo", "uz", "fo", "ht", "ps", "tk", "nn", "mt", "sa", "lb", "my", "bo", "tl",
        "mg", "as", "tt", "haw", "ln", "ha", "ba", "jw", "su"
    )
    private const val TOKEN_TRANSCRIBE = 50359L
    private const val TOKEN_NO_TIMESTAMPS = 50363L
    private const val TOKEN_TIMESTAMP_BEGIN = 50364L
    private const val MAX_TOKENS = 80

    /** A run that has gone on this long is not going to finish usefully; stop and say so. */
    private const val MAX_RUN_MS = 10L * 60L * 1000L

    /** A word below this confidence is marked separately for review. */
    private const val UNCERTAIN_PROBABILITY = 0.35f

    private data class Spec(val fileName: String, val remotePath: String, val sizeBytes: Long)

    private val SPECS = listOf(
        Spec(ENCODER_FILE, "onnx/$ENCODER_FILE", 10_124_670L),
        Spec(DECODER_FILE, "onnx/$DECODER_FILE", 30_724_969L),
        Spec(TOKENIZER_FILE, TOKENIZER_FILE, 2_480_466L)
    )

    fun modelDirectory(context: Context): File = File(context.filesDir, "caption_model")

    fun isModelReady(context: Context): Boolean = SPECS.all { spec ->
        val file = File(modelDirectory(context), spec.fileName)
        file.isFile && file.length() == spec.sizeBytes
    }

    /**
     * Copies the speech model out of the app's own assets, once, the first time captions are used.
     *
     * The model ships inside the APK, so there is nothing to download and nothing to fail without a network.
     * A copy is used rather than reading the assets in place because the inference sessions want a real file.
     */
    fun prepareFromAssets(context: Context, onProgress: (Float) -> Unit = {}) {
        val dir = modelDirectory(context)
        if (!dir.exists() && !dir.mkdirs()) {
            throw IllegalStateException("Cannot create the caption model folder.")
        }
        var done = 0L
        for (spec in SPECS) {
            val target = File(dir, spec.fileName)
            if (target.isFile && target.length() == spec.sizeBytes) {
                done += spec.sizeBytes
                onProgress((done.toFloat() / MODEL_TOTAL_BYTES.toFloat()).coerceIn(0f, 1f))
                continue
            }
            val part = File(dir, spec.fileName + ".part")
            if (part.exists()) part.delete()
            try {
                context.assets.open("caption_model/" + spec.fileName).use { input ->
                    part.outputStream().use { output ->
                        val buffer = ByteArray(256 * 1024)
                        var written = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            written += read
                            val base = done
                            onProgress(((base + written).toFloat() / MODEL_TOTAL_BYTES.toFloat()).coerceIn(0f, 0.99f))
                        }
                        if (written != spec.sizeBytes) {
                            throw IllegalStateException("The speech model inside the app is incomplete. Reinstall the app.")
                        }
                    }
                }
                if (!part.renameTo(target)) {
                    throw IllegalStateException("The speech model could not be prepared.")
                }
            } catch (missing: java.io.FileNotFoundException) {
                runCatching { part.delete() }
                throw IllegalStateException("This build of the app does not carry the speech model.")
            }
            done += spec.sizeBytes
            onProgress((done.toFloat() / MODEL_TOTAL_BYTES.toFloat()).coerceIn(0f, 1f))
        }
    }

    /** Transcribes 16 kHz mono samples into cues, in order, speaking progress as it goes. */
    /**
     * Runs the model off the UI thread, always. The work below is minutes of native calls, and
     * running it on the main thread is what froze the app on the first phone that got this far.
     */
    suspend fun transcribe(
        context: Context,
        pcm16k: ShortArray,
        languageToken: Long? = null,
        onLanguage: (String) -> Unit = {},
        onProgress: (Float) -> Unit = {},
        onCue: (SubtitleCue) -> Unit = {},
        shouldStop: () -> Boolean = { false }
    ): List<SubtitleCue> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
        transcribeBlocking(context, pcm16k, languageToken, onLanguage, onProgress, onCue, shouldStop)
    }

    /** The blocking body. Only called from [transcribe], which moves it off the UI thread. */
    private fun transcribeBlocking(
        context: Context,
        pcm16k: ShortArray,
        languageToken: Long? = null,
        onLanguage: (String) -> Unit = {},
        onProgress: (Float) -> Unit = {},
        onCue: (SubtitleCue) -> Unit = {},
        shouldStop: () -> Boolean = { false }
    ): List<SubtitleCue> {
        if (!isModelReady(context)) {
            throw IllegalStateException("The speech model is not ready in this app. Reinstall the app and try again.")
        }
        if (pcm16k.isEmpty()) {
            throw IllegalStateException("This video has no sound to caption.")
        }
        val dir = modelDirectory(context)
        markAttempt(context)
        var encoder: OrtSession? = null
        var decoder: OrtSession? = null
        var resolvedLanguage = languageToken
        fun languageDetail(): String = resolvedLanguage?.let {
            val code = languageCodes[(it - FIRST_LANGUAGE_TOKEN).toInt()]
            val source = if (languageToken == null) "detected" else "chosen"
            "$source language $code ($it)"
        } ?: "automatic language, not yet detected"
        fun stage(message: String) = markStage(context, "$message, ${languageDetail()}")
        try {
            resolvedLanguage?.let { onLanguage(languageCodes[(it - FIRST_LANGUAGE_TOKEN).toInt()]) }
            val vocab = loadVocabulary(dir)
            val melFilters = melFilters()
            val chirp = chirpTable()
            val chirpSpectrum = chirpSpectrum(chirp)
            val env = OrtEnvironment.getEnvironment()
            val options = sessionOptions()
            var decoderPastNames: List<String> = emptyList()
            val cues = mutableListOf<SubtitleCue>()
            val chunkCount = ((pcm16k.size + CHUNK_SAMPLES - 1) / CHUNK_SAMPLES).coerceAtLeast(1)
            val runStartedAt = System.currentTimeMillis()
            for (chunk in 0 until chunkCount) {
                if (shouldStop()) throw CancellationException("Captions were stopped.")
                if (System.currentTimeMillis() - runStartedAt > MAX_RUN_MS) {
                    throw IllegalStateException(
                        "Captions stopped after " + (MAX_RUN_MS / 60000L) + " minutes. " +
                            "Caption the video in shorter pieces, or use a shorter clip."
                    )
                }
                val from = chunk * CHUNK_SAMPLES
                val to = minOf(pcm16k.size, from + CHUNK_SAMPLES)
                if (from >= to) break
                val slice = pcm16k.copyOfRange(from, to)

                // One session per run, opened once and kept open, the way the stem separator does it. Loading and
                // tearing down a thirty megabyte native session per chunk is what the last build did, and that
                // churn is the shape of a native abort.
                if (encoder == null) {
                    stage("opening the listening model")
                    encoder = env.createSession(File(dir, ENCODER_FILE).absolutePath, options)
                }
                if (decoder == null) {
                    stage("opening the writing model")
                    decoder = env.createSession(File(dir, DECODER_FILE).absolutePath, options)
                    decoderPastNames = decoder!!.inputNames.filter { it.startsWith("past_key_values") }
                }
                stage("reading chunk " + (chunk + 1) + " of " + chunkCount)
                stage("sound for chunk " + (chunk + 1) + " of " + chunkCount + ": " + describeSound(slice))
                if (slice.all { it == 0.toShort() }) continue
                val features = logMel(slice, melFilters, chirp, chirpSpectrum)
                val encoderInput = OnnxTensor.createTensor(
                    env,
                    FloatBuffer.wrap(features),
                    longArrayOf(1L, N_MEL.toLong(), MAX_FRAMES.toLong())
                )
                stage("listening to chunk " + (chunk + 1) + " of " + chunkCount)
                val hidden = encoderInput.use { tensor ->
                    encoder!!.run(mapOf("input_features" to tensor)).use { result ->
                        val out = result.get(0) as OnnxTensor
                        val shape = out.info.shape.copyOf()
                        val flat = FloatArray(shape.fold(1L) { acc, v -> acc * v }.toInt())
                        out.floatBuffer.get(flat)
                        flat to shape
                    }
                }
                val hiddenTensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(hidden.first), hidden.second)
                try {
                    val chunkOffsetMs = (from.toLong() * 1000L) / SAMPLE_RATE.toLong()
                    if (resolvedLanguage == null) {
                        if (shouldStop()) throw CancellationException("Captions were stopped.")
                        stage("detecting the spoken language")
                        resolvedLanguage = detectLanguage(env, decoder!!, hiddenTensor, decoderPastNames)
                        stage("spoken language detected")
                        onLanguage(languageCodes[(requireNotNull(resolvedLanguage) - FIRST_LANGUAGE_TOKEN).toInt()])
                    }
                    val sourceCode = languageCodes[(requireNotNull(resolvedLanguage) - FIRST_LANGUAGE_TOKEN).toInt()]
                    // Automatic selects a route before this bundled model emits any text.
                    if (languageToken == null || sourceCode != "en") throw UsePhoneForLanguage(sourceCode)
                    val chunkCues = decodeChunk(
                        env = env,
                        decoder = decoder!!,
                        encoderHidden = hiddenTensor,
                        pastNames = decoderPastNames,
                        onStage = ::stage,
                        shouldStop = shouldStop,
                        vocab = vocab,
                        languageToken = requireNotNull(resolvedLanguage),
                        chunkOffsetMs = chunkOffsetMs,
                        chunkLengthMs = (slice.size.toLong() * 1000L) / SAMPLE_RATE
                    )
                    cues.addAll(chunkCues)
                    chunkCues.forEach(onCue)
                } finally {
                    hiddenTensor.close()
                }
                onProgress(((chunk + 1).toFloat() / chunkCount.toFloat()).coerceIn(0f, 1f))
            }
            clearAttempt(context)
            return cues
        } catch (t: Throwable) {
            // A native abort cannot be caught, but everything that can be caught is turned into one plain
            // sentence, and the marker file stays behind so the next launch can speak what happened.
            if (t is CancellationException || t is UsePhoneForLanguage) throw t
            val reason = t.message?.takeIf { it.isNotBlank() } ?: t.javaClass.simpleName
            writeAttemptReason(context, "$reason, ${languageDetail()}")
            com.example.util.StudioErrorReport.report(
                context,
                "Automatic captions",
                t,
                detail = "The caption run stopped. The marker file holds: $reason, ${languageDetail()}"
            )
            throw IllegalStateException("Captions stopped: $reason")
        } finally {
            runCatching { encoder?.close() }
            runCatching { decoder?.close() }
        }
    }

    /**
     * The same options the stem separator uses, because that path is the one already proven on this phone:
     * intra-op threads from the processor count clamped between two and four, one inter-op thread, and no
     * graph optimisation, which skips the rewrites that hold extra copies of the weights.
     */
    private fun sessionOptions(): OrtSession.SessionOptions = OrtSession.SessionOptions().apply {
        setIntraOpNumThreads(Runtime.getRuntime().availableProcessors().coerceIn(2, 4))
        setInterOpNumThreads(1)
        setOptimizationLevel(OrtSession.SessionOptions.OptLevel.NO_OPT)
    }

    // ---------------------------------------------------------------- crash marker

    private val markerLock = Any()
    private var lastStage: String? = null

    private fun markerFile(context: Context): File = File(context.filesDir, "caption_attempt.txt")

    /** Writes where the run is, with the time, so a frozen or killed run still says where it stopped. */
    fun writeHeartbeat(context: Context, stage: String) = synchronized(markerLock) {
        lastStage = stage
        refreshHeartbeat(context)
    }

    fun refreshHeartbeat(context: Context) {
        synchronized(markerLock) {
            val stage = lastStage ?: return
            runCatching {
                val stamp = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(java.util.Date())
                markerFile(context).writeText("stage: $stage at $stamp, ${memoryLine()}")
            }
        }
    }

    /** Heap, native heap and total process memory, in megabytes, for the marker file. */
    fun memoryLine(): String {
        val runtime = Runtime.getRuntime()
        val usedHeap = (runtime.totalMemory() - runtime.freeMemory()) / (1024L * 1024L)
        val maxHeap = runtime.maxMemory() / (1024L * 1024L)
        val nativeMb = runCatching { android.os.Debug.getNativeHeapAllocatedSize() / (1024L * 1024L) }.getOrDefault(-1L)
        val rssMb = runCatching {
            val statm = java.io.File("/proc/self/statm").readText().trim().split(" ")
            val pages = statm[1].toLong()
            pages * android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE) / (1024L * 1024L)
        }.getOrDefault(-1L)
        return "heap " + usedHeap + " of " + maxHeap + " MB, native " + nativeMb + " MB, process " + rssMb + " MB"
    }

    /** Records how far the run got, so an abort that cannot be caught still says where it happened. */
    private fun markStage(context: Context, stage: String) {
        writeHeartbeat(context, stage)
    }

    private fun markAttempt(context: Context) {
        writeHeartbeat(context, "opening the app's caption model")
    }

    private fun writeAttemptReason(context: Context, reason: String) {
        writeHeartbeat(context, reason)
    }

    private fun clearAttempt(context: Context) {
        synchronized(markerLock) {
            lastStage = null
            runCatching { markerFile(context).delete() }
        }
    }

    /** What the last caption attempt was doing if the app stopped inside it, or null if the last run finished. */
    fun pendingFailure(context: Context): String? {
        val file = markerFile(context)
        if (!file.isFile) return null
        val text = runCatching { file.readText() }.getOrDefault("")
        return text.takeIf { it.isNotBlank() }
    }

    fun clearPendingFailure(context: Context) {
        clearAttempt(context)
    }

    // ---------------------------------------------------------------- decoding

    // Whisper's language detection uses a single SOT token, then considers language IDs only.
    private fun detectLanguage(
        env: OrtEnvironment,
        decoder: OrtSession,
        encoderHidden: OnnxTensor,
        pastNames: List<String>
    ): Long {
        val inputs = HashMap<String, OnnxTensor>()
        try {
            inputs["input_ids"] = OnnxTensor.createTensor(env, LongBuffer.wrap(longArrayOf(TOKEN_SOT)), longArrayOf(1L, 1L))
            val flag = java.nio.ByteBuffer.allocateDirect(1)
            flag.put(0, 0.toByte())
            inputs["use_cache_branch"] = OnnxTensor.createTensor(env, flag, longArrayOf(1L), ai.onnxruntime.OnnxJavaType.BOOL)
            pastNames.forEach { name ->
                inputs[name] = OnnxTensor.createTensor(env, FloatBuffer.allocate(0), longArrayOf(1L, 6L, 0L, 64L))
            }
            inputs["encoder_hidden_states"] = encoderHidden
            return decoder.run(inputs, setOf("logits")).use { result ->
                val scores = (result.get(0) as OnnxTensor).floatBuffer
                (FIRST_LANGUAGE_TOKEN until FIRST_LANGUAGE_TOKEN + languageCodes.size)
                    .filter { it < scores.limit() && scores.get(it).isFinite() }
                    .maxByOrNull { scores.get(it) }?.toLong()
                    ?: error("The app's caption model could not identify the language. Choose a language and try again.")
            }
        } finally {
            inputs.filterKeys { it != "encoder_hidden_states" }.values.forEach { runCatching { it.close() } }
        }
    }

    private fun decodeChunk(
        env: OrtEnvironment,
        decoder: OrtSession,
        encoderHidden: OnnxTensor,
        pastNames: List<String>,
        vocab: Map<Long, String>,
        languageToken: Long,
        chunkOffsetMs: Long,
        chunkLengthMs: Long,
        onStage: (String) -> Unit = {},
        shouldStop: () -> Boolean = { false }
    ): List<SubtitleCue> {
        // Timed cues require timestamps; do not put <|notimestamps|> in this prompt.
        val tokens = mutableListOf(TOKEN_SOT, languageToken, TOKEN_TRANSCRIBE)
        val probabilities = mutableListOf<Float>()
        // One buffer reused for every step instead of a fresh array per step.
        var logitsBuffer: FloatArray? = null
        var tokenScores: FloatArray? = null
        // Every three word run already produced. A candidate that would repeat one is blocked,
        // which is what stops the same phrase being chanted for a whole piece of sound.
        val seenTrigrams = HashSet<Long>()
        var blockedInARow = 0
        val zeroPast = pastNames.associateWith { name ->
            OnnxTensor.createTensor(env, FloatBuffer.allocate(0), longArrayOf(1L, 6L, 0L, 64L))
        }
        try {
            for (step in 0 until MAX_TOKENS) {
                if (shouldStop()) throw CancellationException("Captions were stopped.")
                val ids = tokens.toLongArray()
                val inputs = HashMap<String, OnnxTensor>()
                val idTensor = OnnxTensor.createTensor(env, LongBuffer.wrap(ids), longArrayOf(1L, ids.size.toLong()))
                // use_cache_branch is declared bool by the model, so it must be built as a bool tensor.
                // Building it as a byte tensor is what the first phone run rejected:
                // "Actual: (tensor(int8)), expected: (tensor(bool))".
                val cacheBuffer = java.nio.ByteBuffer.allocateDirect(1)
                cacheBuffer.put(0, 0.toByte())
                val cacheFlag = OnnxTensor.createTensor(
                    env,
                    cacheBuffer,
                    longArrayOf(1L),
                    ai.onnxruntime.OnnxJavaType.BOOL
                )
                try {
                    inputs["input_ids"] = idTensor
                    inputs["encoder_hidden_states"] = encoderHidden
                    inputs["use_cache_branch"] = cacheFlag
                    zeroPast.forEach { (name, tensor) -> inputs[name] = tensor }
                    onStage("writing the words, step " + (step + 1) + ", last token " + tokens.last())
                    // Only the logits are asked for. The merged decoder also returns sixteen cache
                    // tensors per step, about nineteen megabytes in total at this model's fixed
                    // window, and fetching them every step is what grew the process until Android
                    // closed it. They are not needed on this path, so they are not collected.
                    val logits = decoder.run(inputs, setOf("logits")).use { result ->
                        val out = result.get(0) as OnnxTensor
                        val shape = out.info.shape
                        val vocabSize = shape.last().toInt()
                        val total = shape.fold(1L) { acc, v -> acc * v }.toInt()
                        val flat = logitsBuffer?.takeIf { it.size == total } ?: FloatArray(total).also { logitsBuffer = it }
                        out.floatBuffer.get(flat)
                        val start = total - vocabSize
                        val scores = tokenScores?.takeIf { it.size == vocabSize } ?: FloatArray(vocabSize).also { tokenScores = it }
                        System.arraycopy(flat, start, scores, 0, vocabSize)
                        scores
                    }
                    for (id in TOKEN_SOT.toInt()..TOKEN_NO_TIMESTAMPS.toInt()) logits[id] = Float.NEGATIVE_INFINITY
                    if (step == 0) {
                        // Whisper timed decoding starts with an opening timestamp within the first second.
                        for (id in logits.indices) {
                            if (id != TOKEN_EOT.toInt() && id !in TOKEN_TIMESTAMP_BEGIN.toInt()..TOKEN_TIMESTAMP_BEGIN.toInt() + 50) {
                                logits[id] = Float.NEGATIVE_INFINITY
                            }
                        }
                    }
                    val blocked = blockedCandidates(tokens, seenTrigrams)
                    var best = -1
                    for (i in logits.indices) {
                        if (!logits[i].isFinite() || blocked.contains(i.toLong())) continue
                        if (best < 0 || logits[i] > logits[best]) best = i
                    }
                    if (best < 0) break
                    blockedInARow = if (blocked.contains(best.toLong())) blockedInARow + 1 else 0
                    val softmax = softmaxAt(logits, best)
                    probabilities.add(softmax)
                    val next = best.toLong()
                    if (next == TOKEN_EOT) break
                    tokens.add(next)
                    if (tokens.size >= 3) {
                        seenTrigrams.add(
                            trigramKey(tokens[tokens.size - 3], tokens[tokens.size - 2], tokens[tokens.size - 1])
                        )
                    }
                    if (blockedInARow >= 8) {
                        onStage("stopped a repeated phrase at step " + (step + 1))
                        break
                    }
                    // Whisper can settle on one word and repeat it for ever. Twelve in a row is not
                    // speech, so the piece ends here instead of running to the step limit.
                    if (tokens.size >= 12) {
                        val tail = tokens.subList(tokens.size - 12, tokens.size)
                        if (tail.all { it == next }) {
                            onStage("stopped repeating the same word at step " + (step + 1))
                            break
                        }
                    }
                } catch (oom: OutOfMemoryError) {
                    // Better a short caption with a spoken reason than a process that vanishes.
                    onStage("out of memory at step " + (step + 1) + ", " + memoryLine())
                    break
                } finally {
                    runCatching { idTensor.close() }
                    runCatching { cacheFlag.close() }
                }
            }
        } finally {
            zeroPast.values.forEach { runCatching { it.close() } }
        }
        return dropRepeatedCues(buildCues(tokens, probabilities, vocab, chunkOffsetMs, chunkLengthMs))
    }

    private fun softmaxAt(logits: FloatArray, index: Int): Float {
        var maxLogit = -Float.MAX_VALUE
        for (value in logits) if (value > maxLogit) maxLogit = value
        var sum = 0.0
        for (value in logits) sum += exp((value - maxLogit).toDouble())
        return (exp((logits[index] - maxLogit).toDouble()) / sum).toFloat()
    }

    /** The candidates that would repeat a three word run already produced. */
    private fun blockedCandidates(tokens: List<Long>, seen: Set<Long>): Set<Long> {
        if (tokens.size < 2 || seen.isEmpty()) return emptySet()
        val a = tokens[tokens.size - 2]
        val b = tokens[tokens.size - 1]
        val out = HashSet<Long>()
        seen.forEach { key ->
            if ((key ushr 40) == a && ((key ushr 20) and 0xFFFFF) == b) {
                out.add(key and 0xFFFFF)
            }
        }
        return out
    }

    private fun trigramKey(a: Long, b: Long, c: Long): Long =
        ((a and 0xFFFFF) shl 40) or ((b and 0xFFFFF) shl 20) or (c and 0xFFFFF)

    /** Peak, level and the first few samples, so a silent decode is named instead of guessed at. */
    private fun describeSound(pcm: ShortArray): String {
        if (pcm.isEmpty()) return "no samples at all"
        var peak = 0
        var sumSquares = 0.0
        for (value in pcm) {
            val magnitude = kotlin.math.abs(value.toInt())
            if (magnitude > peak) peak = magnitude
            sumSquares += value.toDouble() * value.toDouble()
        }
        val rms = kotlin.math.sqrt(sumSquares / pcm.size)
        val head = pcm.take(4).joinToString(",")
        return pcm.size.toString() + " samples, peak " + peak + ", rms " +
            String.format(java.util.Locale.US, "%.1f", rms) + ", first " + head
    }

    /** A piece that says the same line again and again keeps only the first one. */
    private fun dropRepeatedCues(cues: List<SubtitleCue>): List<SubtitleCue> {
        if (cues.size < 2) return cues
        val out = mutableListOf<SubtitleCue>()
        for (cue in cues) {
            val words = cue.text.trim().lowercase()
            val previous = out.lastOrNull()?.text?.trim()?.lowercase()
            if (words.isNotEmpty() && words == previous) continue
            out.add(cue)
        }
        return out
    }

    /** Turns the token stream into cues: text between one timestamp token and the next. */
    private fun buildCues(
        tokens: List<Long>,
        probabilities: List<Float>,
        vocab: Map<Long, String>,
        chunkOffsetMs: Long,
        chunkLengthMs: Long
    ): List<SubtitleCue> {
        val cues = mutableListOf<SubtitleCue>()
        var segmentStartMs: Long? = null
        var words = mutableListOf<Pair<String, Float>>()
        val currentWord = java.io.ByteArrayOutputStream()
        var currentWordWorst = 1f

        fun flushWord() {
            if (currentWord.size() > 0) {
                val decoded = currentWord.toByteArray().toString(Charsets.UTF_8)
                if (decoded.isNotBlank()) words.add(decoded to currentWordWorst)
                currentWord.reset()
                currentWordWorst = 1f
            }
        }

        fun flushSegment(endMs: Long?) {
            flushWord()
            if (segmentStartMs != null && words.isNotEmpty() && endMs != null && endMs > segmentStartMs!!) {
                cues.addAll(splitSegment(segmentStartMs!!, endMs, words, chunkOffsetMs))
            }
            words = mutableListOf()
            segmentStartMs = endMs
        }

        for ((index, token) in tokens.withIndex()) {
            if (index < 3) continue
            if (token == TOKEN_EOT) break
            if (token >= TOKEN_TIMESTAMP_BEGIN) {
                val atMs = ((token - TOKEN_TIMESTAMP_BEGIN) * 20L).coerceAtMost(chunkLengthMs)
                flushSegment(atMs)
                continue
            }
            val text = vocab[token] ?: continue
            val probability = probabilities.getOrNull(index - 3) ?: 1f
            for (symbol in text) {
                val byte = byteByTokenSymbol[symbol] ?: continue
                if (byte == 32 || byte in 9..13) {
                    flushWord()
                } else {
                    currentWord.write(byte)
                    currentWordWorst = minOf(currentWordWorst, probability)
                }
            }
        }
        if (segmentStartMs != null) {
            flushWord()
            val end = minOf(segmentStartMs!! + 2000L, chunkLengthMs)
            if (words.isNotEmpty()) cues.addAll(splitSegment(segmentStartMs!!, end, words, chunkOffsetMs))
        }
        return cues.filter { it.text.isNotBlank() && it.endMs > it.startMs }
    }

    /**
     * Cues from a segment of text with its own time window, used when the words come from the
     * phone's speech engine rather than this model: the words are known, the word times are not,
     * so the window is shared out by word count and long segments are split the same way.
     */
    fun cuesFromSegments(segments: List<Pair<Pair<Long, Long>, String>>): List<SubtitleCue> {
        val out = mutableListOf<SubtitleCue>()
        for ((window, text) in segments) {
            val startMs = window.first
            val endMs = window.second
            val cleaned = text.trim()
            if (cleaned.isEmpty() || endMs <= startMs) continue
            val words = cleaned.split(' ').filter { it.isNotBlank() }
            if (words.isEmpty()) continue
            val pieces = mutableListOf<MutableList<String>>()
            var current = mutableListOf<String>()
            var chars = 0
            for (word in words) {
                current.add(word)
                chars += word.length + 1
                if (chars >= 42) {
                    pieces.add(current)
                    current = mutableListOf()
                    chars = 0
                }
            }
            if (current.isNotEmpty()) pieces.add(current)
            if (pieces.isEmpty()) continue
            val span = (endMs - startMs).coerceAtLeast(500L)
            var cursor = startMs
            for ((index, piece) in pieces.withIndex()) {
                val share = if (index == pieces.lastIndex) endMs - cursor else (span * piece.size) / words.size
                val pieceEnd = if (index == pieces.lastIndex) endMs else cursor + share.coerceAtLeast(400L)
                out.add(
                    SubtitleCue(
                        startMs = cursor,
                        endMs = pieceEnd,
                        text = piece.joinToString(" ")
                    )
                )
                cursor = pieceEnd
            }
        }
        return out.filter { it.text.isNotBlank() && it.endMs > it.startMs }
    }

    /** A caption that runs too long is split by its words, so each line stays readable. */
    private fun splitSegment(
        startMs: Long,
        endMs: Long,
        words: List<Pair<String, Float>>,
        chunkOffsetMs: Long
    ): List<SubtitleCue> {
        val totalChars = words.sumOf { it.first.length + 1 }.coerceAtLeast(1)
        val pieces = mutableListOf<MutableList<Pair<String, Float>>>()
        var current = mutableListOf<Pair<String, Float>>()
        var currentChars = 0
        for (word in words) {
            current.add(word)
            currentChars += word.first.length + 1
            if (currentChars >= 42) {
                pieces.add(current)
                current = mutableListOf()
                currentChars = 0
            }
        }
        if (current.isNotEmpty()) pieces.add(current)
        if (pieces.isEmpty()) return emptyList()
        val span = (endMs - startMs).coerceAtLeast(500L)
        var cursor = startMs
        val result = mutableListOf<SubtitleCue>()
        for ((index, piece) in pieces.withIndex()) {
            val share = if (index == pieces.lastIndex) endMs - cursor else (span * piece.size) / words.size
            val pieceEnd = if (index == pieces.lastIndex) endMs else cursor + share.coerceAtLeast(400L)
            val unsure = piece.filter { it.second < UNCERTAIN_PROBABILITY }.map { it.first }
            val text = piece.joinToString(" ") { word -> word.first }
            result.add(
                SubtitleCue(
                    startMs = chunkOffsetMs + cursor,
                    endMs = chunkOffsetMs + pieceEnd,
                    text = text,
                    uncertainWords = unsure
                )
            )
            cursor = pieceEnd
        }
        return result
    }

    // ---------------------------------------------------------------- mel

    private fun hzToMelSlaney(hz: Double): Double =
        if (hz < 1000.0) 3.0 * hz / 200.0 else 15.0 + ln(hz / 1000.0) / (ln(6.4) / 27.0)

    private fun melToHzSlaney(mel: Double): Double =
        if (mel < 15.0) 200.0 * mel / 3.0 else 1000.0 * exp((mel - 15.0) * (ln(6.4) / 27.0))

    private val melFiltersCache: Array<FloatArray>? = null

    private fun melFilters(): Array<FloatArray> {
        val bins = N_FFT / 2 + 1
        val melMin = hzToMelSlaney(0.0)
        val melMax = hzToMelSlaney(8000.0)
        val points = DoubleArray(N_MEL + 2) { index ->
            melToHzSlaney(melMin + (melMax - melMin) * index / (N_MEL + 1).toDouble())
        }
        val freqs = DoubleArray(bins) { it * SAMPLE_RATE.toDouble() / N_FFT.toDouble() }
        return Array(N_MEL) { filter ->
            val weights = FloatArray(bins)
            val left = points[filter]
            val centre = points[filter + 1]
            val right = points[filter + 2]
            val norm = 2.0 / (right - left)
            for (bin in 0 until bins) {
                val hz = freqs[bin]
                if (hz < left || hz > right) continue
                val weight = if (hz <= centre) (hz - left) / (centre - left) else (right - hz) / (right - centre)
                weights[bin] = (weight * norm).toFloat()
            }
            weights
        }
    }

    /** The log-mel features the encoder expects, 80 rows of 3000 values, padded with the quiet floor. */
    private fun logMel(
        pcm: ShortArray,
        filters: Array<FloatArray>,
        chirp: DoubleArray,
        chirpSpectrum: DoubleArray
    ): FloatArray {
        val samples = DoubleArray(CHUNK_SAMPLES)
        val copyCount = minOf(pcm.size, CHUNK_SAMPLES)
        for (index in 0 until copyCount) samples[index] = pcm[index] / 32768.0
        val half = N_FFT / 2
        val padded = DoubleArray(CHUNK_SAMPLES + N_FFT)
        for (index in 0 until padded.size) {
            val source = index - half
            padded[index] = when {
                source < 0 -> samples[minOf(-source, samples.size - 1)]
                source >= CHUNK_SAMPLES -> samples[maxOf(0, 2 * CHUNK_SAMPLES - source - 2).coerceAtMost(samples.size - 1)]
                else -> samples[source]
            }
        }
        val window = DoubleArray(N_FFT) { index -> 0.5 - 0.5 * cos(2.0 * PI * index / N_FFT) }
        val frameCount = 1 + (padded.size - N_FFT) / HOP
        val mel = Array(N_MEL) { FloatArray(MAX_FRAMES) }
        val frame = DoubleArray(N_FFT)
        val bins = N_FFT / 2 + 1
        val power = DoubleArray(bins)
        for (frameIndex in 0 until minOf(frameCount, MAX_FRAMES)) {
            val offset = frameIndex * HOP
            for (index in 0 until N_FFT) frame[index] = padded[offset + index] * window[index]
            bluesteinPower(frame, chirp, chirpSpectrum, power)
            for (filter in 0 until N_MEL) {
                var sum = 0.0
                val weights = filters[filter]
                for (bin in 0 until bins) sum += weights[bin] * power[bin]
                mel[filter][frameIndex] = log10(max(sum, 1e-10)).toFloat()
            }
        }
        var maximum = -Float.MAX_VALUE
        for (filter in 0 until N_MEL) for (frameIndex in 0 until MAX_FRAMES) {
            if (mel[filter][frameIndex] > maximum) maximum = mel[filter][frameIndex]
        }
        val floor = maximum - 8f
        val flat = FloatArray(N_MEL * MAX_FRAMES)
        for (filter in 0 until N_MEL) for (frameIndex in 0 until MAX_FRAMES) {
            val clamped = max(mel[filter][frameIndex], floor)
            flat[filter * MAX_FRAMES + frameIndex] = (clamped + 4f) / 4f
        }
        return flat
    }

    // ---------------------------------------------------------------- 400 point FFT

    private fun chirpTable(): DoubleArray {
        val table = DoubleArray(2 * N_FFT)
        for (index in 0 until N_FFT) {
            val angle = -PI * (index.toDouble() * index.toDouble()) / N_FFT.toDouble()
            table[2 * index] = cos(angle)
            table[2 * index + 1] = sin(angle)
        }
        return table
    }

    /** The transform of the chirp filter, precomputed once per run. */
    private fun chirpSpectrum(chirp: DoubleArray): DoubleArray {
        val re = DoubleArray(BLUESTEIN_SIZE)
        val im = DoubleArray(BLUESTEIN_SIZE)
        for (index in 0 until N_FFT) {
            re[index] = chirp[2 * index]
            im[index] = -chirp[2 * index + 1]
        }
        for (index in 1 until N_FFT) {
            re[BLUESTEIN_SIZE - index] = chirp[2 * index]
            im[BLUESTEIN_SIZE - index] = -chirp[2 * index + 1]
        }
        fft(re, im, false)
        val spectrum = DoubleArray(2 * BLUESTEIN_SIZE)
        for (index in 0 until BLUESTEIN_SIZE) {
            spectrum[2 * index] = re[index]
            spectrum[2 * index + 1] = im[index]
        }
        return spectrum
    }

    private const val BLUESTEIN_SIZE = 1024

    private fun bluesteinPower(samples: DoubleArray, chirp: DoubleArray, chirpSpectrum: DoubleArray, out: DoubleArray) {
        val re = DoubleArray(BLUESTEIN_SIZE)
        val im = DoubleArray(BLUESTEIN_SIZE)
        for (index in 0 until N_FFT) {
            val value = samples[index]
            val chirpRe = chirp[2 * index]
            val chirpIm = chirp[2 * index + 1]
            re[index] = value * chirpRe
            im[index] = value * chirpIm
        }
        fft(re, im, false)
        for (index in 0 until BLUESTEIN_SIZE) {
            val ar = re[index]
            val ai = im[index]
            val br = chirpSpectrum[2 * index]
            val bi = chirpSpectrum[2 * index + 1]
            re[index] = ar * br - ai * bi
            im[index] = ar * bi + ai * br
        }
        fft(re, im, true)
        for (bin in 0 until N_FFT / 2 + 1) {
            val chirpRe = chirp[2 * bin]
            val chirpIm = chirp[2 * bin + 1]
            val xr = re[bin] * chirpRe - im[bin] * chirpIm
            val xi = re[bin] * chirpIm + im[bin] * chirpRe
            out[bin] = xr * xr + xi * xi
        }
    }

    /** Ordinary iterative radix-2 Cooley-Tukey, in place. */
    private fun fft(re: DoubleArray, im: DoubleArray, inverse: Boolean) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j or bit
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }
        var length = 2
        while (length <= n) {
            val angle = 2.0 * PI / length * if (inverse) 1.0 else -1.0
            val wRe = cos(angle)
            val wIm = sin(angle)
            var start = 0
            while (start < n) {
                var curRe = 1.0
                var curIm = 0.0
                for (k in 0 until length / 2) {
                    val evenIndex = start + k
                    val oddIndex = evenIndex + length / 2
                    val oddRe = re[oddIndex] * curRe - im[oddIndex] * curIm
                    val oddIm = re[oddIndex] * curIm + im[oddIndex] * curRe
                    re[oddIndex] = re[evenIndex] - oddRe
                    im[oddIndex] = im[evenIndex] - oddIm
                    re[evenIndex] += oddRe
                    im[evenIndex] += oddIm
                    val nextRe = curRe * wRe - curIm * wIm
                    curIm = curRe * wIm + curIm * wRe
                    curRe = nextRe
                    k.let { }
                }
                start += length
            }
            length = length shl 1
        }
        if (inverse) {
            for (index in 0 until n) {
                re[index] /= n.toDouble()
                im[index] /= n.toDouble()
            }
        }
    }

    // Invert Whisper's ByteLevel symbol table. Join bytes before UTF-8 decoding because a
    // character (for example a Devanagari vowel mark) can span multiple model tokens.
    private val byteByTokenSymbol: Map<Char, Int> = buildMap {
        var extra = 0
        for (byte in 0..255) {
            val visible = byte in 33..126 || byte in 161..172 || byte in 174..255
            put((if (visible) byte else 256 + extra++).toChar(), byte)
        }
    }

    // ---------------------------------------------------------------- vocabulary

    private fun loadVocabulary(dir: File): Map<Long, String> {
        val cache = File(dir, VOCAB_CACHE)
        val map = HashMap<Long, String>(60_000)
        if (cache.isFile) {
            cache.forEachLine { line ->
                val tab = line.indexOf('\t')
                if (tab > 0) {
                    val id = line.substring(0, tab).toLongOrNull()
                    if (id != null) map[id] = line.substring(tab + 1)
                }
            }
            if (map.isNotEmpty()) return map
        }
        val json = JSONObject(File(dir, TOKENIZER_FILE).readText())
        val vocab = json.getJSONObject("model").getJSONObject("vocab")
        val builder = StringBuilder()
        val keys = vocab.keys()
        while (keys.hasNext()) {
            val token = keys.next()
            val id = vocab.optLong(token, -1L)
            if (id >= 0) {
                map[id] = token
                builder.append(id).append('\t').append(token).append('\n')
            }
        }
        runCatching { cache.writeText(builder.toString()) }
        return map
    }
}
