package com.example.audio

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.InputStream
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Speech de-noise with DeepFilterNet3 (48 kHz, 960-point FFT, 480-sample hop).
 *
 * The three ONNX graphs supply the ERB encoder outputs (e0..e3) and both decoders; the
 * complex-spectrum branch of the encoder is computed here from the checkpoint weights
 * ([NeuralHead]) because the published graphs do not reproduce it.
 *
 * This never touches the spectral de-noiser. Callers check [isAvailable] and fall back to the
 * tuned spectral chain if it is false, or if [process] throws.
 */
class NeuralDenoiser(private val source: ModelSource) {

    interface ModelSource {
        fun open(name: String): InputStream
    }

    companion object {
        const val SAMPLE_RATE = 48000
        const val FFT_SIZE = 960
        const val HOP = 480
        const val NB_ERB = 32
        const val NB_DF = 96
        const val NB_CH = 64
        const val DF_ORDER = 5
        const val DF_LOOKAHEAD = 2
        const val CONV_LOOKAHEAD = 2
        const val N_FREQS = FFT_SIZE / 2 + 1
        const val ALPHA = 0.99f
        const val CHUNK = 500
        const val WARM = 16

        val ERB_WIDTHS = intArrayOf(
            2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 5, 5, 7,
            7, 8, 10, 12, 13, 15, 18, 20, 24, 28, 31, 37, 42, 50, 56, 67
        )
    }

    private val window = FloatArray(FFT_SIZE) { i ->
        val s = sin(0.5 * PI * (i + 0.5) / (FFT_SIZE / 2))
        sin(0.5 * PI * s * s).toFloat()
    }
    private val wnorm = 1.0f / (FFT_SIZE.toFloat() * FFT_SIZE.toFloat() / (2 * HOP))

    private val bandStart = IntArray(NB_ERB)
    private val meanState = FloatArray(NB_ERB)
    private val unitState = FloatArray(NB_DF)
    private val gruState = FloatArray(256)
    private val analysisMem = FloatArray(HOP)
    private val synthesisMem = FloatArray(HOP)
    private val fft = Fft(FFT_SIZE / 2)

    private val env: OrtEnvironment? = try { OrtEnvironment.getEnvironment() } catch (t: Throwable) { null }
    private var enc: OrtSession? = null
    private var erbDec: OrtSession? = null
    private var dfDec: OrtSession? = null
    private var head: NeuralHead? = null

    /** True when every asset loaded and the runtime is ready; false means use the spectral chain. */
    var isAvailable: Boolean = false
        private set

    /** Debug hook: when set, runGraphs writes its intermediate arrays here. */
    var debugDir: String? = null
    private var dbgBlock = 0

    init {
        var acc = 0
        for (b in 0 until NB_ERB) {
            bandStart[b] = acc
            acc += ERB_WIDTHS[b]
        }
        require(acc == N_FREQS) { "ERB widths must sum to $N_FREQS" }
        try {
            val e = env ?: throw IllegalStateException("onnxruntime unavailable")
            val opts = OrtSession.SessionOptions()
            opts.setIntraOpNumThreads(1)
            opts.setInterOpNumThreads(1)
            enc = e.createSession(source.open("enc.onnx").readBytes(), opts)
            erbDec = e.createSession(source.open("erb_dec.onnx").readBytes(), opts)
            dfDec = e.createSession(source.open("df_dec.onnx").readBytes(), opts)
            head = NeuralHead(source.open("head.bin").readBytes())
            isAvailable = true
        } catch (t: Throwable) {
            System.err.println("neural init failed: " + t)
            isAvailable = false
        }
        resetStates()
    }

    fun close() {
        try { enc?.close() } catch (t: Throwable) {}
        try { erbDec?.close() } catch (t: Throwable) {}
        try { dfDec?.close() } catch (t: Throwable) {}
        enc = null; erbDec = null; dfDec = null
        isAvailable = false
    }

    private fun resetStates() {
        for (i in 0 until NB_ERB) meanState[i] = -60f - i * (30f / (NB_ERB - 1))
        for (i in 0 until NB_DF) unitState[i] = 0.001f + i * (0.0001f - 0.001f) / (NB_DF - 1)
        analysisMem.fill(0f)
        synthesisMem.fill(0f)
        gruState.fill(0f)
    }

    // ------------------------------------------------------------- analysis

    private fun analysis(padded: FloatArray, offset: Int, out: ComplexArray) {
        val buf = FloatArray(FFT_SIZE)
        for (i in 0 until FFT_SIZE - HOP) buf[i] = analysisMem[i] * window[i]
        for (i in 0 until HOP) buf[FFT_SIZE - HOP + i] = padded[offset + i] * window[FFT_SIZE - HOP + i]
        for (i in 0 until HOP) analysisMem[i] = padded[offset + i]
        fft.realForward(buf, out)
        for (i in 0 until N_FREQS) {
            out.re[i] *= wnorm
            out.im[i] *= wnorm
        }
    }

    private fun synthesis(spec: ComplexArray, out: FloatArray, outOffset: Int) {
        val x = FloatArray(FFT_SIZE)
        fft.realInverse(spec, x)
        for (i in 0 until FFT_SIZE) x[i] *= window[i] * FFT_SIZE
        for (i in 0 until HOP) out[outOffset + i] = x[i] + synthesisMem[i]
        for (i in 0 until HOP) synthesisMem[i] = x[HOP + i]
    }

    private fun erbFeature(spec: ComplexArray, out: FloatArray) {
        for (b in 0 until NB_ERB) {
            val start = bandStart[b]
            val n = ERB_WIDTHS[b]
            var sum = 0.0f
            for (i in 0 until n) {
                val k = start + i
                sum += spec.re[k] * spec.re[k] + spec.im[k] * spec.im[k]
            }
            val v = 10f * log10(sum / n + 1e-10f)
            meanState[b] = v * (1f - ALPHA) + meanState[b] * ALPHA
            out[b] = (v - meanState[b]) / 40f
        }
    }

    private fun cplxFeature(spec: ComplexArray, out: FloatArray) {
        for (k in 0 until NB_DF) {
            val re = spec.re[k]
            val im = spec.im[k]
            unitState[k] = sqrt(re * re + im * im) * (1f - ALPHA) + unitState[k] * ALPHA
            val d = sqrt(unitState[k])
            out[k] = re / d
            out[NB_DF + k] = im / d
        }
    }

    // ------------------------------------------------------------- process

    /** Denoise mono int16-scale audio at 48 kHz; returns the same length. */
    fun process(input: ShortArray): FloatArray =
        processFloats(FloatArray(input.size) { input[it].toFloat() })

    fun processFloats(input: FloatArray): FloatArray {
        if (!isAvailable) throw IllegalStateException("neural model unavailable")
        resetStates()
        val origLen = input.size
        // The .90 de-noise tuning dropped the old IIR rumble filter, which was also blocking DC,
        // so the offset is removed here explicitly and put back afterwards.
        var mean = 0.0f
        for (v in input) mean += v
        if (origLen > 0) mean /= origLen
        val padded = FloatArray(origLen + 2 * HOP)
        for (i in 0 until origLen) padded[i] = (input[i] - mean) / 32768f
        val nFrames = padded.size / HOP
        if (nFrames <= 0) return FloatArray(origLen)

        // Frames are analysed, fed to the model and synthesised in blocks, so a long recording
        // only ever holds one block's working arrays. The window is one block plus the warm-up
        // frames, the two conv lookahead frames and the deep-filter lookahead.
        val ring = WARM + CHUNK + 2 * (CONV_LOOKAHEAD + DF_LOOKAHEAD) + 4
        val specRing = Array(ring) { ComplexArray(N_FREQS) }
        val erbRing = Array(ring) { FloatArray(NB_ERB) }
        val specFeatRing = Array(ring) { FloatArray(2 * NB_DF) }

        var nextFrame = 0
        val out = FloatArray(nFrames * HOP)
        val enh = ComplexArray(N_FREQS)
        val accRe = FloatArray(NB_DF)
        val accIm = FloatArray(NB_DF)

        var c0f = 0
        while (c0f < nFrames) {
            val c1f = min(c0f + CHUNK, nFrames)
            val target = min(nFrames, c1f + CONV_LOOKAHEAD + DF_LOOKAHEAD + 2)
            while (nextFrame < target) {
                val t = nextFrame
                val slot = t % ring
                analysis(padded, t * HOP, specRing[slot])
                erbFeature(specRing[slot], erbRing[slot])
                cplxFeature(specRing[slot], specFeatRing[slot])
                nextFrame++
            }

            val f0 = max(0, c0f - WARM)
            val s = min(c1f + CONV_LOOKAHEAD, nFrames) - f0
            val erbIn = Array(s) { i ->
                val src = f0 + CONV_LOOKAHEAD + i
                if (src < nFrames) erbRing[src % ring] else FloatArray(NB_ERB)
            }
            val specIn = Array(s) { i ->
                val src = f0 + CONV_LOOKAHEAD + i
                if (src < nFrames) specFeatRing[src % ring] else FloatArray(2 * NB_DF)
            }
            val g = runGraphs(erbIn, specIn)

            for (t in c0f until c1f) {
                val spec = specRing[t % ring]
                val mask = g.masks[t - f0]
                for (b in 0 until NB_ERB) {
                    val bStart = bandStart[b]
                    val n = ERB_WIDTHS[b]
                    for (i in 0 until n) {
                        val k = bStart + i
                        enh.re[k] = spec.re[k] * mask[b]
                        enh.im[k] = spec.im[k] * mask[b]
                    }
                }
                java.util.Arrays.fill(accRe, 0f)
                java.util.Arrays.fill(accIm, 0f)
                val cf = g.coefs[t - f0]
                for (k in 0 until NB_DF) {
                    for (order in 0 until DF_ORDER) {
                        val j = t - DF_LOOKAHEAD + order
                        if (j < 0 || j >= nFrames) continue
                        val src = specRing[j % ring]
                        val cr = cf[(k * DF_ORDER + order) * 2]
                        val ci = cf[(k * DF_ORDER + order) * 2 + 1]
                        accRe[k] += src.re[k] * cr - src.im[k] * ci
                        accIm[k] += src.re[k] * ci + src.im[k] * cr
                    }
                }
                for (k in 0 until NB_DF) {
                    enh.re[k] = accRe[k]
                    enh.im[k] = accIm[k]
                }
                synthesis(enh, out, t * HOP)
            }
            c0f = c1f
        }

        val delay = FFT_SIZE - HOP
        val res = FloatArray(origLen)
        for (i in 0 until origLen) {
            val j = i + delay
            res[i] = (if (j < out.size) out[j] * 32768f else 0f) + mean
        }
        // The model takes a little of the very lowest energy out with the noise, so the result is
        // not exactly back at the level it went in with. Shift it by that difference: the cleaner
        // should change noise, not the level of the recording.
        if (origLen > 0) {
            var outMean = 0.0f
            for (v in res) outMean += v
            outMean /= origLen
            val shift = mean - outMean
            if (shift != 0f) {
                for (i in res.indices) res[i] += shift
            }
        }
        return res
    }

    // ------------------------------------------------------------- graphs

    class GraphOut(val masks: Array<FloatArray>, val coefs: Array<FloatArray>)

    private fun runGraphs(erbIn: Array<FloatArray>, specIn: Array<FloatArray>): GraphOut {
        val e = env ?: throw IllegalStateException("onnxruntime unavailable")
        val s = erbIn.size
        val erbFlat = FloatArray(s * NB_ERB)
        for (i in 0 until s) System.arraycopy(erbIn[i], 0, erbFlat, i * NB_ERB, NB_ERB)
        val specFlat = FloatArray(s * 2 * NB_DF)
        for (i in 0 until s) System.arraycopy(specIn[i], 0, specFlat, i * 2 * NB_DF, 2 * NB_DF)

        val tErb = OnnxTensor.createTensor(e, FloatBuffer.wrap(erbFlat), longArrayOf(1, 1, s.toLong(), NB_ERB.toLong()))
        val tSpec = OnnxTensor.createTensor(e, FloatBuffer.wrap(specFlat), longArrayOf(1, 2, s.toLong(), NB_DF.toLong()))
        try {
            enc!!.run(mapOf("feat_erb" to tErb, "feat_spec" to tSpec)).use { r ->
                val e0 = r.get("e0").orElseThrow() as OnnxTensor
                val e1 = r.get("e1").orElseThrow() as OnnxTensor
                val e2 = r.get("e2").orElseThrow() as OnnxTensor
                val e3 = r.get("e3").orElseThrow() as OnnxTensor
                val e3f = e3.value as Array<Array<Array<FloatArray>>>
                val flatE3 = FloatArray(NB_CH * s * 8)
                for (c in 0 until NB_CH) for (t in 0 until s) for (k in 0 until 8) {
                    flatE3[(c * s + t) * 8 + k] = e3f[0][c][t][k]
                }
                val emb = head!!.emb(flatE3, specIn, s, gruState)
                val c0 = head!!.conv0(specIn)
                debugDir?.let { dir ->
                    java.io.File(dir, "dbg_e3.bin").writeBytes(toBytes(flatE3))
                    java.io.File(dir, "dbg_c0.bin").writeBytes(toBytes(c0))
                    java.io.File(dir, "dbg_emb.bin").writeBytes(toBytes(emb))
                }

                val tEmb = OnnxTensor.createTensor(e, FloatBuffer.wrap(emb), longArrayOf(1, s.toLong(), 512))
                val tC0 = OnnxTensor.createTensor(e, FloatBuffer.wrap(c0), longArrayOf(1, NB_CH.toLong(), s.toLong(), NB_DF.toLong()))
                try {
                    var masks: Array<FloatArray>? = null
                    erbDec!!.run(mapOf("emb" to tEmb, "e3" to e3, "e2" to e2, "e1" to e1, "e0" to e0)).use { rd ->
                        val md = (rd.get("m").orElseThrow() as OnnxTensor).value as Array<Array<Array<FloatArray>>>
                        masks = Array(s) { t -> FloatArray(NB_ERB) { b -> md[0][0][t][b] } }
                    }
                    var coefs: Array<FloatArray>? = null
                    dfDec!!.run(mapOf("emb" to tEmb, "c0" to tC0)).use { rf ->
                        val cd = (rf.get("coefs").orElseThrow() as OnnxTensor).value as Array<Array<Array<FloatArray>>>
                        coefs = Array(s) { t ->
                            FloatArray(NB_DF * DF_ORDER * 2) { i ->
                                cd[0][t][i / (DF_ORDER * 2)][i % (DF_ORDER * 2)]
                            }
                        }
                    }
                    debugDir?.let { dir ->
                        val bi = dbgBlock++
                        java.io.File(dir, "dbg_mask_$bi.bin").writeBytes(toBytes(flatOf(masks!!)))
                        java.io.File(dir, "dbg_coef_$bi.bin").writeBytes(toBytes(flatOf(coefs!!)))
                    }
                    return GraphOut(masks!!, coefs!!)
                } finally {
                    tEmb.close(); tC0.close()
                }
            }
        } finally {
            tErb.close(); tSpec.close()
        }
    }

    private fun toBytes(a: FloatArray): ByteArray {
        val bb = java.nio.ByteBuffer.allocate(a.size * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        for (v in a) bb.putFloat(v)
        return bb.array()
    }

    private fun flatOf(a: Array<FloatArray>): FloatArray {
        var n = 0
        for (x in a) n += x.size
        val out = FloatArray(n)
        var o = 0
        for (x in a) { System.arraycopy(x, 0, out, o, x.size); o += x.size }
        return out
    }
}
