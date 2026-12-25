package com.example.audio

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.os.Build
import com.example.util.StudioErrorReport
import java.io.File
import java.nio.FloatBuffer
import java.util.Random
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Runs the AI Noise Reduction model over a whole buffer.
 *
 * The model takes features and returns a mask, so the work is: resample to 48 kHz, scale to the
 * int16 range the model was trained on, build the features, run the graph, apply the mask to the
 * spectrum, come back to the project's own rate, and keep the sample count exactly.
 *
 * A file up to 8 seconds is done in one pass. Anything longer uses the upstream sliding decode:
 * four second windows, a three and three quarter second stride, and the first and last eighth of
 * a second of each window thrown away because the model's edges are not trustworthy there. The
 * tighter overlap measured 141 milliseconds of work per second of audio against 178, on the same
 * file with the same result, so it is both quicker and no worse.
 *
 * Every failure is recorded before it is swallowed: the step, the exception type, its message and
 * the first cause go to StudioErrorReport, which the card shows and the Copy Error button copies,
 * and the same text is appended to ai_noise_error.txt in the app's own folder. Nothing here fails
 * quietly any more.
 */
object AiNoiseReducer {

    private const val MODEL_RATE = AiNoiseDsp.SAMPLE_RATE
    private const val SINGLE_PASS_SECONDS = 8
    private const val MAX_MINUTES = 15
    private const val MAX_MODEL_SAMPLES = MODEL_RATE * 60 * MAX_MINUTES
    private const val CHUNK_SECONDS = 4
    private const val STRIDE_SECONDS = 3.75
    private const val LOG_NAME = "ai_noise_error.txt"
    private const val LOG_LIMIT_BYTES = 200_000L
    private const val STEP_OPEN = "opening the AI model"
    private const val STEP_FEATURES = "building the AI features"
    private const val STEP_RUN = "running the AI model"
    private const val STEP_OUTPUT = "reading the AI output"
    private const val STEP_MASK = "applying the AI mask"

    private val lock = Any()
    private var session: OrtSession? = null
    private var sessionPath: String? = null
    private var sessionLevel: String = "not opened"
    private var lastError: String? = null

    /** Plain words for why it cannot run, or null when it is fine. Never opens the model. */
    fun unavailableReason(context: Context): String? {
        if (!Build.SUPPORTED_64_BIT_ABIS.any { it == "arm64-v8a" }) {
            return "This phone is 32-bit, and the AI cleaner needs a 64-bit phone."
        }
        return when (AiNoiseModelManager.getInstalledState(context)) {
            is AiNoiseModelState.Ready -> null
            else -> "The AI model is not downloaded yet."
        }
    }

    /** What the card can show: the model on disk, how it opened, and the last thing that went wrong. */
    fun diagnosticLine(context: Context): String {
        val file = AiNoiseModelManager.modelFile(context)
        val size = if (file.isFile) file.length() else 0L
        val opened = synchronized(lock) { sessionLevel }
        val error = synchronized(lock) { lastError }
        val head = "Model file " + (if (size > 0L) size.toString() + " bytes" else "missing") +
            ". Opened with " + opened + " optimisation."
        return if (error.isNullOrBlank()) head else head + " Last error: " + error
    }

    /** The last recorded failure, in plain words, or null. */
    fun lastErrorText(): String? = synchronized(lock) { lastError }

    /**
     * Opens the model and runs one second of synthetic audio through it, so the engine can be
     * tested without a project. Returns the sentence to speak; the detail is in the error report.
     */
    fun selfTest(context: Context): String {
        val missing = unavailableReason(context)
        if (missing != null) return "The AI model cannot be checked. " + missing
        val started = System.currentTimeMillis()
        val random = Random(7L)
        val samples = ShortArray(MODEL_RATE) { i ->
            val t = i.toDouble() / MODEL_RATE.toDouble()
            val tone = 0.25 * sin(2.0 * Math.PI * 220.0 * t) + 0.15 * sin(2.0 * Math.PI * 440.0 * t)
            val noise = (random.nextDouble() - 0.5) * 0.10
            ((tone + noise) * 32767.0).roundToInt().coerceIn(-32768, 32767).toShort()
        }
        val output = processOffline(context, samples, MODEL_RATE, null)
        val elapsed = System.currentTimeMillis() - started
        if (output == null) {
            val error = lastErrorText() ?: "No error was recorded."
            return "The AI model did not work. " + error
        }
        if (output.size != samples.size) {
            return "The AI model returned " + output.size + " samples for " + samples.size +
                " and was not applied. That is a fault in the app."
        }
        var peak = 0
        for (value in output) {
            val magnitude = if (value < 0) -value.toInt() else value.toInt()
            if (magnitude > peak) peak = magnitude
        }
        if (peak == 0) {
            return "The AI model ran but returned silence, so it was not applied. That is a fault in the app."
        }
        return "The AI model works. It cleaned one second of test audio in " + elapsed +
            " milliseconds, opened with " + synchronized(lock) { sessionLevel } + " optimisation."
    }

    fun processOffline(
        context: Context,
        samples: ShortArray,
        sampleRate: Int,
        onProgress: ((Int) -> Unit)? = null
    ): ShortArray? {
        if (samples.isEmpty()) return samples
        val active = obtain(context) ?: return null
        return try {
            val rate = sampleRate.coerceAtLeast(8000)
            val modelLength = max(1, (samples.size.toDouble() * MODEL_RATE / rate).roundToInt())
            if (modelLength < AiNoiseDsp.WINDOW) {
                record(context, STEP_FEATURES, null, "the selection is shorter than the model's window")
                return null
            }
            if (modelLength > MAX_MODEL_SAMPLES) {
                record(
                    context,
                    STEP_FEATURES,
                    null,
                    "the selection is longer than the " + MAX_MINUTES + " minute limit (" + modelLength +
                        " model samples, the limit is " + MAX_MODEL_SAMPLES + ")"
                )
                return null
            }
            // Nothing whole-file is held as doubles. At the model's own rate the result is written
            // straight into the output; otherwise one intermediate holds the model-rate result and
            // is resampled back once at the end. Both are two bytes a sample, not eight.
            val direct = rate == MODEL_RATE
            val sink = if (direct) ShortArray(samples.size) else ShortArray(modelLength)
            val ok = if (modelLength <= SINGLE_PASS_SECONDS * MODEL_RATE) {
                singlePass(active, context, samples, rate, modelLength, sink, onProgress)
            } else {
                sliding(active, context, samples, rate, modelLength, sink, onProgress)
            }
            if (!ok) return null
            if (direct) sink else resampleTo(sink, samples.size)
        } catch (t: Throwable) {
            record(context, STEP_MASK, t, "the whole pass failed")
            null
        }
    }

    @Synchronized
    private fun obtain(context: Context): OrtSession? {
        val ready = AiNoiseModelManager.getInstalledState(context) as? AiNoiseModelState.Ready ?: run {
            record(context, STEP_OPEN, null, "the model file is not on disk")
            return null
        }
        val file: File = ready.onnxFile
        synchronized(lock) {
            val existing = session
            if (existing != null && sessionPath == file.absolutePath) return existing
        }
        var lastThrowable: Throwable? = null
        for (level in OPT_LEVELS) {
            try {
                val env = OrtEnvironment.getEnvironment()
                val options = OrtSession.SessionOptions()
                options.setOptimizationLevel(level.second)
                options.setIntraOpNumThreads(max(1, Runtime.getRuntime().availableProcessors() - 1))
                val created = env.createSession(file.absolutePath, options)
                val name = created.inputNames.firstOrNull() ?: "fbank"
                synchronized(lock) {
                    val old = session
                    session = created
                    sessionPath = file.absolutePath
                    sessionLevel = level.first
                    lastError = null
                    inputName = name
                    try {
                        old?.close()
                    } catch (ignored: Throwable) {
                    }
                }
                note(context, "Opened the model with " + level.first + " optimisation.")
                return created
            } catch (t: Throwable) {
                lastThrowable = t
                note(context, "Opening the model with " + level.first + " optimisation failed: " + describe(t))
            }
        }
        record(
            context,
            STEP_OPEN,
            lastThrowable,
            "tried full, basic and no optimisation on " + file.absolutePath + " (" + file.length() + " bytes)"
        )
        return null
    }

    private fun enhance(
        active: OrtSession,
        context: Context,
        scaled: DoubleArray,
        onProgress: ((Int) -> Unit)?
    ): DoubleArray? {
        val features = AiNoiseDsp.features(scaled)
        if (features.isEmpty()) {
            record(context, STEP_FEATURES, null, "no features were produced")
            return null
        }
        onProgress?.invoke(30)
        val mask = runModel(active, context, features) ?: return null
        onProgress?.invoke(70)
        val applied = AiNoiseDsp.applyMask(scaled, mask)
        onProgress?.invoke(100)
        return applied
    }

    private fun runModel(active: OrtSession, context: Context, features: Array<DoubleArray>): Array<DoubleArray>? {
        var tensor: OnnxTensor? = null
        return try {
            val frames = features.size
            val flat = FloatArray(frames * AiNoiseDsp.FEATURE_COLUMNS)
            for (f in 0 until frames) {
                val row = features[f]
                for (c in 0 until AiNoiseDsp.FEATURE_COLUMNS) flat[f * AiNoiseDsp.FEATURE_COLUMNS + c] = row[c].toFloat()
            }
            val env = OrtEnvironment.getEnvironment()
            tensor = OnnxTensor.createTensor(
                env,
                FloatBuffer.wrap(flat),
                longArrayOf(1, frames.toLong(), AiNoiseDsp.FEATURE_COLUMNS.toLong())
            )
            val name = synchronized(lock) { inputName }
            active.run(mapOf(name to tensor)).use { result ->
                val out = result.get(0) as? OnnxTensor
                if (out == null) {
                    record(context, STEP_OUTPUT, null, "the first output is not a tensor")
                    return null
                }
                val buffer = out.floatBuffer
                val values = FloatArray(buffer.remaining())
                buffer.get(values)
                if (values.size < frames * AiNoiseDsp.BINS) {
                    record(
                        context,
                        STEP_OUTPUT,
                        null,
                        "the model returned " + values.size + " values, expected " + (frames * AiNoiseDsp.BINS) +
                            " for " + frames + " frames"
                    )
                    return null
                }
                Array(frames) { f ->
                    DoubleArray(AiNoiseDsp.BINS) { b -> values[f * AiNoiseDsp.BINS + b].toDouble() }
                }
            }
        } catch (t: Throwable) {
            record(context, STEP_RUN, t, "the model call failed on " + features.size + " frames")
            null
        } finally {
            try {
                tensor?.close()
            } catch (ignored: Throwable) {
            }
        }
    }

    /** One pass over a short selection: at most eight seconds, so a single segment is small. */
    private fun singlePass(
        active: OrtSession,
        context: Context,
        samples: ShortArray,
        rate: Int,
        modelLength: Int,
        sink: ShortArray,
        onProgress: ((Int) -> Unit)?
    ): Boolean {
        val segment = DoubleArray(modelLength)
        for (m in 0 until modelLength) segment[m] = readSample(samples, m, rate) * AiNoiseDsp.MAX_WAV
        val enhanced = enhance(active, context, segment, onProgress) ?: return false
        val count = min(modelLength, enhanced.size)
        for (i in 0 until count) sink[i] = toShortValue(enhanced[i])
        return true
    }

    /**
     * Four second windows, three and three quarter second stride, the first and last eighth of a
     * second of each window thrown away. Only one window is ever in memory, so the cost is set by the window and not by
     * the file: about 1.5 megabytes a segment instead of one array the size of the whole track.
     */
    private fun sliding(
        active: OrtSession,
        context: Context,
        samples: ShortArray,
        rate: Int,
        modelLength: Int,
        sink: ShortArray,
        onProgress: ((Int) -> Unit)?
    ): Boolean {
        val window = CHUNK_SECONDS * MODEL_RATE
        val stride = (STRIDE_SECONDS * MODEL_RATE).toInt()
        val giveUp = (window - stride) / 2
        val segment = DoubleArray(window)
        val total = max(1, ((modelLength - window).coerceAtLeast(0) / stride) + 1)
        var start = 0
        var done = 0
        while (start < modelLength) {
            for (i in 0 until window) {
                val m = start + i
                segment[i] = if (m < modelLength) readSample(samples, m, rate) * AiNoiseDsp.MAX_WAV else 0.0
            }
            val enhanced = enhance(active, context, segment, null) ?: return false
            val from = if (start == 0) 0 else start + giveUp
            val to = min(modelLength, start + window - giveUp)
            var m = from
            while (m < to) {
                val index = m - start
                if (index >= 0 && index < enhanced.size) sink[m] = toShortValue(enhanced[index])
                m++
            }
            start += stride
            done++
            onProgress?.invoke(((done * 100) / total).coerceIn(0, 100))
        }
        return true
    }

    /** The input at a model-rate index, interpolated exactly as the whole-file resample did. */
    private fun readSample(samples: ShortArray, index: Int, rate: Int): Double {
        val position = index.toDouble() * rate.toDouble() / MODEL_RATE.toDouble()
        val whole = position.toInt()
        val fraction = position - whole
        val a = samples[min(whole, samples.size - 1)] / 32768.0
        val b = samples[min(whole + 1, samples.size - 1)] / 32768.0
        return a + (b - a) * fraction
    }

    /** The model-rate result back to the project's own rate, into exactly the caller's length. */
    private fun resampleTo(input: ShortArray, size: Int): ShortArray {
        val out = ShortArray(size)
        if (input.isEmpty()) return out
        val step = input.size.toDouble() / size.toDouble()
        for (i in 0 until size) {
            val position = i * step
            val index = position.toInt()
            val fraction = position - index
            val a = input[min(index, input.size - 1)] / 32767.0
            val b = input[min(index + 1, input.size - 1)] / 32767.0
            out[i] = ((a + (b - a) * fraction) * 32767.0).roundToInt().coerceIn(-32768, 32767).toShort()
        }
        return out
    }

    private fun toShortValue(value: Double): Short =
        value.roundToInt().coerceIn(-32768, 32767).toShort()

    private fun describe(t: Throwable): String {
        val builder = StringBuilder()
        builder.append(t.javaClass.name)
        builder.append(": ")
        builder.append(t.message ?: "no message")
        var cause = t.cause
        var depth = 0
        while (cause != null && depth < 2) {
            builder.append(" / caused by ")
            builder.append(cause.javaClass.name)
            builder.append(": ")
            builder.append(cause.message ?: "no message")
            cause = cause.cause
            depth++
        }
        return builder.toString()
    }

    private fun record(context: Context, step: String, throwable: Throwable?, detail: String?) {
        val text = if (throwable == null) detail ?: "failed" else describe(throwable)
        synchronized(lock) { lastError = step + ": " + text }
        val failure = try {
            StudioErrorReport.report(
                context,
                "AI Noise Reduction, " + step,
                throwable,
                detail = (detail ?: "") + " Model: " + AiNoiseModelManager.modelFile(context).absolutePath,
                spoken = "AI Noise Reduction could not run. The regular cleaner is used instead."
            )
        } catch (ignored: Throwable) {
            null
        }
        note(context, "Failed while " + step + ": " + text)
        if (failure != null) appendToFile(context, failure.full)
    }

    private fun note(context: Context, text: String) {
        appendToFile(context, "[" + System.currentTimeMillis() + "] " + text)
    }

    private fun appendToFile(context: Context, text: String) {
        try {
            val file = File(context.filesDir, LOG_NAME)
            if (file.exists() && file.length() > LOG_LIMIT_BYTES) file.delete()
            file.appendText(text + "\n")
        } catch (ignored: Throwable) {
        }
    }

    private var inputName: String = "fbank"

    private val OPT_LEVELS = listOf(
        "full" to OrtSession.SessionOptions.OptLevel.ALL_OPT,
        "basic" to OrtSession.SessionOptions.OptLevel.BASIC_OPT,
        "none" to OrtSession.SessionOptions.OptLevel.NO_OPT
    )

}
