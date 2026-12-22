package com.example.audio

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.os.Build
import java.io.File
import java.nio.FloatBuffer
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Runs the AI Noise Reduction model over a whole buffer.
 *
 * The model takes features and returns a mask, so the work is: resample to 48 kHz, scale to the
 * int16 range the model was trained on, build the features, run the graph, apply the mask to the
 * spectrum, come back to the project's own rate, and keep the sample count exactly.
 *
 * A file up to 20 seconds is done in one pass. Anything longer uses the upstream sliding decode:
 * four second windows, a three second stride, and the first and last half second of each window
 * thrown away because the model's edges are not trustworthy there.
 *
 * Every entry point returns null instead of throwing, so the caller can fall back to the classical
 * cleaner and never leaves the listener with silence.
 */
object AiNoiseReducer {

    private const val MODEL_RATE = AiNoiseDsp.SAMPLE_RATE
    private const val SINGLE_PASS_SECONDS = 20
    private const val CHUNK_SECONDS = 4
    private const val STRIDE_SECONDS = 3

    private var session: OrtSession? = null
    private var sessionPath: String? = null
    private var inputName: String = "fbank"

    /** True when the model is on disk, this is a 64-bit phone, and the session opens. */
    fun isUsable(context: Context): Boolean = obtain(context) != null

    /** Plain words for why it cannot run, or null when it is fine. */
    fun unavailableReason(context: Context): String? {
        if (!Build.SUPPORTED_64_BIT_ABIS.any { it == "arm64-v8a" }) {
            return "This phone is 32-bit, and the AI cleaner needs a 64-bit phone."
        }
        return when (AiNoiseModelManager.getInstalledState(context)) {
            is AiNoiseModelState.Ready ->
                if (obtain(context) == null) "The AI model could not start on this phone." else null
            else -> "The AI model is not downloaded yet."
        }
    }

    @Synchronized
    private fun obtain(context: Context): OrtSession? {
        val ready = AiNoiseModelManager.getInstalledState(context) as? AiNoiseModelState.Ready ?: return null
        val file: File = ready.onnxFile
        val existing = session
        if (existing != null && sessionPath == file.absolutePath) return existing
        return try {
            val env = OrtEnvironment.getEnvironment()
            val options = OrtSession.SessionOptions()
            options.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            options.setIntraOpNumThreads(max(1, Runtime.getRuntime().availableProcessors() - 1))
            val created = env.createSession(file.absolutePath, options)
            inputName = created.inputNames.firstOrNull() ?: "fbank"
            existing?.close()
            session = created
            sessionPath = file.absolutePath
            created
        } catch (t: Throwable) {
            null
        }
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
            val atModelRate = resample(toDouble(samples), rate, MODEL_RATE)
            val scaled = DoubleArray(atModelRate.size) { atModelRate[it] * AiNoiseDsp.MAX_WAV }
            if (scaled.size < AiNoiseDsp.WINDOW) return null
            val enhanced = if (scaled.size <= SINGLE_PASS_SECONDS * MODEL_RATE) {
                enhance(active, scaled)
            } else {
                sliding(active, scaled, onProgress)
            } ?: return null
            val back = DoubleArray(enhanced.size) { enhanced[it] / AiNoiseDsp.MAX_WAV }
            toShort(resample(back, MODEL_RATE, rate), samples.size)
        } catch (t: Throwable) {
            null
        }
    }

    private fun enhance(active: OrtSession, scaled: DoubleArray): DoubleArray? {
        val features = AiNoiseDsp.features(scaled)
        if (features.isEmpty()) return null
        val mask = runModel(active, features) ?: return null
        return AiNoiseDsp.applyMask(scaled, mask)
    }

    private fun runModel(active: OrtSession, features: Array<DoubleArray>): Array<DoubleArray>? {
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
            active.run(mapOf(inputName to tensor)).use { result ->
                val out = result.get(0) as? OnnxTensor ?: return null
                val buffer = out.floatBuffer
                val values = FloatArray(buffer.remaining())
                buffer.get(values)
                if (values.size < frames * AiNoiseDsp.BINS) return null
                Array(frames) { f ->
                    DoubleArray(AiNoiseDsp.BINS) { b -> values[f * AiNoiseDsp.BINS + b].toDouble() }
                }
            }
        } catch (t: Throwable) {
            null
        } finally {
            try {
                tensor?.close()
            } catch (ignored: Throwable) {
            }
        }
    }

    private fun sliding(active: OrtSession, scaled: DoubleArray, onProgress: ((Int) -> Unit)?): DoubleArray? {
        val window = CHUNK_SECONDS * MODEL_RATE
        val stride = STRIDE_SECONDS * MODEL_RATE
        val giveUp = (window - stride) / 2
        val pad = max(0, window - scaled.size % stride)
        val padded = DoubleArray(scaled.size + pad)
        System.arraycopy(scaled, 0, padded, 0, scaled.size)
        val out = DoubleArray(padded.size)
        val total = max(1, ((padded.size - window) / stride) + 1)
        var start = 0
        var done = 0
        while (start + window <= padded.size) {
            val segment = DoubleArray(window)
            System.arraycopy(padded, start, segment, 0, window)
            val enhanced = enhance(active, segment) ?: return null
            if (start == 0) {
                System.arraycopy(enhanced, 0, out, start, window - giveUp)
            } else {
                System.arraycopy(enhanced, giveUp, out, start + giveUp, window - giveUp * 2)
            }
            start += stride
            done++
            onProgress?.invoke(((done * 100) / total).coerceIn(0, 100))
        }
        return out.copyOf(scaled.size)
    }

    private fun toDouble(samples: ShortArray): DoubleArray =
        DoubleArray(samples.size) { samples[it] / 32768.0 }

    private fun toShort(values: DoubleArray, size: Int): ShortArray {
        val out = ShortArray(size)
        val count = min(size, values.size)
        for (i in 0 until count) {
            out[i] = (values[i] * 32767.0).roundToInt().coerceIn(-32768, 32767).toShort()
        }
        return out
    }

    /** Linear resampling, run once up and once back. */
    private fun resample(input: DoubleArray, from: Int, to: Int): DoubleArray {
        if (from == to || input.isEmpty()) return input
        val outLength = max(1, (input.size.toDouble() * to / from).roundToInt())
        val out = DoubleArray(outLength)
        val step = from.toDouble() / to.toDouble()
        for (i in 0 until outLength) {
            val position = i * step
            val index = position.toInt()
            val fraction = position - index
            val a = input[min(index, input.size - 1)]
            val b = input[min(index + 1, input.size - 1)]
            out[i] = a + (b - a) * fraction
        }
        return out
    }
}
