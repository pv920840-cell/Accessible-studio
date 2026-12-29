package com.example.audio

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.sin

/**
 * The spectrum noise models that ship inside the app.
 *
 * Both of them work on the same picture of the sound as the Voice Cleaner: a short window of samples
 * turned into 481 complex bins, 960 samples per window with 480 of overlap. The model is given the
 * real and imaginary part of every bin and gives back a cleaned version of the same picture, so the
 * code around both is the same.
 *
 * Nothing here is allowed to break a recording. A missing asset, a refused graph, a wrong shape or
 * running out of memory all come back as null, and the caller falls back to the tuned spectral
 * cleaner it already had.
 */
object Spectrum48k {
    const val FFT_SIZE = 960
    const val HOP = 480
    const val BINS = FFT_SIZE / 2 + 1

    /**
     * The vorbis window, which is what these two models were trained on. It is not the half-sine
     * squared the Voice Cleaner uses, and using the wrong one hands the model a picture of the sound
     * it has never seen.
     */
    val window = FloatArray(FFT_SIZE) { i ->
        val inner = kotlin.math.sin(PI * (i + 0.5) / FFT_SIZE)
        kotlin.math.sin(0.5 * PI * inner * inner).toFloat()
    }
}

/** The two models that can be chosen for noise reduction. */
enum class SpectrumModel(val assetName: String, val spoken: String) {
    DPDFNET("dpdfnet2_48khz_hr.onnx", "DPDFNet"),
    GTCRN("gtcrn48k_fp32.onnx", "GTCRN")
}

/**
 * One stream of windows in, one stream of windows out, with the overlap kept between windows so a
 * recording is never cut into pieces that click at the joins.
 */
/**
 * Cuts the sound into windows and puts it back together exactly the way the models' reference
 * implementation does: an unnormalised transform on the way in, and a weighted overlap-add divided
 * by the summed window energy on the way out. Feeding a model a differently scaled spectrum is what
 * made its output come back about thirty decibels too quiet.
 */
private class SpectrumFrames(private val total: Int) {
    private val fft = Fft(Spectrum48k.FFT_SIZE / 2)
    val out = FloatArray(total + Spectrum48k.FFT_SIZE)
    val weight = FloatArray(total + Spectrum48k.FFT_SIZE)

    fun analysis(input: FloatArray, offset: Int, outSpec: ComplexArray) {
        val n = Spectrum48k.FFT_SIZE
        val buf = FloatArray(n)
        for (i in 0 until n) {
            val idx = offset + i
            buf[i] = (if (idx < input.size) input[idx] else 0f) * Spectrum48k.window[i]
        }
        fft.realForward(buf, outSpec)
    }

    fun synthesis(spec: ComplexArray, offset: Int) {
        val n = Spectrum48k.FFT_SIZE
        val x = FloatArray(n)
        fft.realInverse(spec, x)
        for (i in 0 until n) {
            val idx = offset + i
            if (idx < out.size) {
                val w = Spectrum48k.window[i]
                out[idx] += x[i] * w
                weight[idx] += w * w
            }
        }
    }
}

/**
 * Runs one of the shipped models over a whole recording.
 *
 * The recording is brought to 48 kHz, because that is what both models were made for, run in
 * windows, and brought back to its own rate afterwards. `amount` mixes the cleaned signal with the
 * original, so a light setting is a light setting rather than all or nothing.
 */
object SpectrumDenoiser {

    private var env: OrtEnvironment? = null
    private var failure: String? = null
    private val sessions = HashMap<SpectrumModel, OrtSession>()

    /** Plain words for why a model could not start, or null when it can. */
    @Synchronized
    fun failureReason(context: Context, model: SpectrumModel): String? {
        obtain(context, model)
        return failure
    }

    @Synchronized
    fun isReady(context: Context, model: SpectrumModel): Boolean = obtain(context, model) != null

    @Synchronized
    private fun obtain(context: Context, model: SpectrumModel): OrtSession? {
        sessions[model]?.let { return it }
        failure = null
        return try {
            val e = env ?: OrtEnvironment.getEnvironment().also { env = it }
            val options = OrtSession.SessionOptions().apply {
                setIntraOpNumThreads(1)
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            }
            val bytes = context.applicationContext.assets.open("neural/" + model.assetName).use { it.readBytes() }
            val made = e.createSession(bytes, options)
            sessions[model] = made
            made
        } catch (t: Throwable) {
            failure = t.localizedMessage ?: t.javaClass.simpleName
            null
        }
    }

    /**
     * Clean a whole recording with the chosen model, at the recording's own sample rate.
     *
     * Returns null when the model cannot run at all, so the caller can use the spectral cleaner
     * instead. `amount` is 0 to 1: 0 leaves the recording as it was, 1 is the model's own output.
     */
    fun denoise(context: Context, samples: ShortArray, sampleRate: Int, model: SpectrumModel, amount: Float): ShortArray? {
        if (samples.isEmpty()) return samples
        val session = obtain(context, model) ?: return null
        val e = env ?: return null
        val mix = amount.coerceIn(0f, 1f)
        if (mix <= 0f) return samples
        return try {
            val at48 = if (sampleRate == 48000) samples else AudioRecorderManager.resampleLinear(samples, sampleRate, 48000)
            val dry = FloatArray(at48.size) { at48[it] / 32768f }
            val wet = when (model) {
                SpectrumModel.DPDFNET -> runDpdfNet(e, session, dry)
                SpectrumModel.GTCRN -> runGtcrn(e, session, dry)
            }
            val out = ShortArray(dry.size) { i ->
                val v = dry[i] * (1f - mix) + wet[i] * mix
                (v.coerceIn(-1f, 1f) * 32767f).toInt().toShort()
            }
            if (sampleRate == 48000) out else AudioRecorderManager.resampleLinear(out, 48000, sampleRate)
        } catch (t: Throwable) {
            failure = t.localizedMessage ?: t.javaClass.simpleName
            null
        }
    }

    /** DPDFNet carries a state of its own from one window to the next, so it runs window by window. */
    private fun runDpdfNet(e: OrtEnvironment, session: OrtSession, dry: FloatArray): FloatArray {
        val hop = Spectrum48k.HOP
        val bins = Spectrum48k.BINS
        val n = Spectrum48k.FFT_SIZE
        val padded = FloatArray(dry.size + n)
        System.arraycopy(dry, 0, padded, n / 2, dry.size)
        val frames = SpectrumFrames(padded.size)
        val spec = ComplexArray(bins)
        var state = FloatArray(56436)
        var offset = 0
        while (offset + n <= padded.size) {
            frames.analysis(padded, offset, spec)
            val specBuf = FloatArray(bins * 2)
            for (i in 0 until bins) {
                specBuf[i * 2] = spec.re[i]
                specBuf[i * 2 + 1] = spec.im[i]
            }
            val specTensor = OnnxTensor.createTensor(e, FloatBuffer.wrap(specBuf), longArrayOf(1, 1, bins.toLong(), 2))
            val stateTensor = OnnxTensor.createTensor(e, FloatBuffer.wrap(state), longArrayOf(state.size.toLong()))
            session.run(mapOf("spec" to specTensor, "state_in" to stateTensor)).use { result ->
                val cleaned = result.get("spec_e").orElseThrow() as OnnxTensor
                val nextState = result.get("state_out").orElseThrow() as OnnxTensor
                val values = cleaned.value as Array<Array<Array<FloatArray>>>
                val frame = values[0][0]
                for (i in 0 until bins) {
                    spec.re[i] = frame[i][0]
                    spec.im[i] = frame[i][1]
                }
                // The state comes back flat on some builds and as a single row on others.
                val rawState = nextState.value
                state = when (rawState) {
                    is FloatArray -> rawState
                    is Array<*> -> (rawState.firstOrNull() as? FloatArray) ?: state
                    else -> state
                }
            }
            specTensor.close()
            stateTensor.close()
            frames.synthesis(spec, offset)
            offset += hop
        }
        return collapse(frames, dry.size, n / 2)
    }

    /** GTCRN takes a batch of windows at once, so they are handed over in groups. */
    private fun runGtcrn(e: OrtEnvironment, session: OrtSession, dry: FloatArray): FloatArray {
        val hop = Spectrum48k.HOP
        val bins = Spectrum48k.BINS
        val n = Spectrum48k.FFT_SIZE
        val padded = FloatArray(dry.size + n)
        System.arraycopy(dry, 0, padded, n / 2, dry.size)
        val frames = SpectrumFrames(padded.size)
        val frameCount = ((padded.size - n) / hop) + 1
        val batchSize = 32
        var done = 0
        val specs = ArrayList<ComplexArray>(batchSize)
        val positions = ArrayList<Int>(batchSize)
        while (done < frameCount) {
            specs.clear()
            positions.clear()
            var offset = done * hop
            while (specs.size < batchSize && done < frameCount) {
                val one = ComplexArray(bins)
                frames.analysis(padded, offset, one)
                specs.add(one)
                positions.add(offset)
                done++
                offset += hop
            }
            val flat = FloatArray(specs.size * bins * 2)
            for (f in specs.indices) {
                val one = specs[f]
                for (i in 0 until bins) {
                    flat[(f * bins + i) * 2] = one.re[i]
                    flat[(f * bins + i) * 2 + 1] = one.im[i]
                }
            }
            val tensor = OnnxTensor.createTensor(
                e,
                FloatBuffer.wrap(flat),
                longArrayOf(1, specs.size.toLong(), bins.toLong(), 2)
            )
            session.run(mapOf("spec_ri" to tensor)).use { result ->
                val cleaned = result.get("enh_ri").orElseThrow() as OnnxTensor
                val values = cleaned.value as Array<Array<Array<FloatArray>>>
                val framesOut = values[0]
                for (f in specs.indices) {
                    val one = specs[f]
                    val row = framesOut[f]
                    for (i in 0 until bins) {
                        one.re[i] = row[i][0]
                        one.im[i] = row[i][1]
                    }
                }
            }
            tensor.close()
            for (f in specs.indices) frames.synthesis(specs[f], positions[f])
        }
        return collapse(frames, dry.size, n / 2)
    }

    /** Divides the summed windows back out, which is what makes the level come out where it should. */
    private fun collapse(frames: SpectrumFrames, length: Int, shift: Int): FloatArray =
        FloatArray(length) { i ->
            val idx = i + shift
            val w = frames.weight[idx]
            if (w > 1e-6f) frames.out[idx] / w else 0f
        }
}
