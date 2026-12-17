package com.example.audio

/**
 * DeepFilterNet3 encoder head, computed from the checkpoint weights in head.bin.
 *
 * The published ONNX encoder gets the ERB branch right (e0..e3) but its complex-spectrum
 * branch does not match the reference model, so this head is computed here instead. Layer
 * order and flattening match DeepFilterNet/df/deepfilternet3.py:
 *
 *   df_conv0: pad 2 frames front on T, 1 each side on F -> Conv2d(2,64,3x3,groups=2)
 *             -> Conv2d(64,64,1x1) -> BatchNorm2d -> ReLU        [64,T,96]
 *   df_conv1: Conv2d(64,64,(1,3),stride F 2,groups=64,pad F 1) -> Conv2d(64,64,1x1)
 *             -> BatchNorm2d -> ReLU                              [64,T,48]
 *   cemb:     permute(0,2,3,1).flatten(2) i.e. frequency-major -> GroupedLinear(3072->512)
 *   emb:      e3 flattened frequency-major, + cemb -> GroupedLinear(512->256) -> ReLU
 *             -> GRU(256,256) -> GroupedLinear(256->512) -> ReLU
 */
class NeuralHead(raw: ByteArray) {

    private val f: FloatArray = FloatArray(raw.size / 4) { i ->
        val o = i * 4
        java.lang.Float.intBitsToFloat(
            (raw[o].toInt() and 0xFF) or
                ((raw[o + 1].toInt() and 0xFF) shl 8) or
                ((raw[o + 2].toInt() and 0xFF) shl 16) or
                ((raw[o + 3].toInt() and 0xFF) shl 24)
        )
    }

    // offsets into head.bin, from head_manifest.json
    private val C0W = 0            // [64,1,3,3]
    private val C0P = 576          // [64,64] batch norm folded in
    private val C0B = 4672         // [64]
    private val C1W = 4736         // [64,1,1,3]
    private val C1P = 4928         // [64,64] batch norm folded in
    private val C1B = 9024         // [64]
    private val FCEMB = 9088       // [32,96,16]
    private val LIN_IN = 58240     // [16,32,16]
    private val GRU_IH = 66432     // [768,256]
    private val GRU_HH = 263040    // [768,256]
    private val GRU_BI = 459648    // [768]
    private val GRU_BH = 460416    // [768]
    private val LIN_OUT = 461184   // [16,16,32]

    /** featSpec: [T][192] (first 96 real, next 96 imaginary), returns [64,T,96] index (o*T+t)*96+f. */
    fun conv0(featSpec: Array<FloatArray>): FloatArray {
        val t = featSpec.size
        val out = FloatArray(NB_CH * t * NB_DF)
        val c0w = C0W
        for (o in 0 until NB_CH) {
            val g = o / 32          // groups=2, 32 output channels each
            for (tt in 0 until t) {
                for (ff in 0 until NB_DF) {
                    var acc = 0f
                    for (ky in 0 until 3) {
                        val srcT = tt + ky - 2
                        if (srcT < 0 || srcT >= t) continue
                        val row = featSpec[srcT]
                        for (kx in 0 until 3) {
                            val srcF = ff + kx - 1
                            if (srcF < 0 || srcF >= NB_DF) continue
                            val w = f[c0w + ((o * 3 + ky) * 3 + kx)]
                            val v = if (g == 0) row[srcF] else row[NB_DF + srcF]
                            acc += w * v
                        }
                    }
                    out[(o * t + tt) * NB_DF + ff] = acc
                }
            }
        }
        // 1x1 over channels, then batch norm + relu
        val y = FloatArray(out.size)
        for (tt in 0 until t) for (ff in 0 until NB_DF) {
            for (o in 0 until NB_CH) {
                var acc = 0f
                for (i in 0 until NB_CH) acc += f[C0P + o * NB_CH + i] * out[(i * t + tt) * NB_DF + ff]
                y[(o * t + tt) * NB_DF + ff] = acc
            }
        }
        return biasRelu(y, t, NB_DF, C0B)
    }

    /** c0 [64,T,96] -> [64,T,48], index (o*T+t)*48+f. */
    fun conv1(c0: FloatArray, t: Int): FloatArray {
        val fOut = NB_DF / 2
        val out = FloatArray(NB_CH * t * fOut)
        for (o in 0 until NB_CH) {
            for (tt in 0 until t) {
                for (ff in 0 until fOut) {
                    var acc = 0f
                    for (kx in 0 until 3) {
                        val srcF = ff * 2 + kx - 1
                        if (srcF < 0 || srcF >= NB_DF) continue
                        acc += f[C1W + o * 3 + kx] * c0[(o * t + tt) * NB_DF + srcF]
                    }
                    out[(o * t + tt) * fOut + ff] = acc
                }
            }
        }
        val y = FloatArray(out.size)
        for (tt in 0 until t) for (ff in 0 until fOut) {
            for (o in 0 until NB_CH) {
                var acc = 0f
                for (i in 0 until NB_CH) acc += f[C1P + o * NB_CH + i] * out[(i * t + tt) * fOut + ff]
                y[(o * t + tt) * fOut + ff] = acc
            }
        }
        return biasRelu(y, t, fOut, C1B)
    }

    /** Batch norm is folded into the preceding 1x1 convolution by the exporter, so only a bias remains. */
    private fun biasRelu(x: FloatArray, t: Int, nf: Int, b: Int): FloatArray {
        val out = FloatArray(x.size)
        for (o in 0 until NB_CH) {
            val scale = 1f
            val shift = f[b + o]
            val base = o * t * nf
            for (i in 0 until t * nf) {
                val v = x[base + i] + shift
                out[base + i] = if (v > 0f) v else 0f
            }
        }
        return out
    }

    /** grouped linear: x [T,I] flat, w [G, I/G, H/G] at offset -> [T,H] flat. */
    private fun groupedLinear(x: FloatArray, t: Int, iDim: Int, wOff: Int, g: Int, hDim: Int): FloatArray {
        val ig = iDim / g
        val hg = hDim / g
        val out = FloatArray(t * hDim)
        for (ti in 0 until t) {
            val xb = ti * iDim
            val ob = ti * hDim
            for (gi in 0 until g) {
                val wb = wOff + gi * ig * hg
                val xg = xb + gi * ig
                val og = ob + gi * hg
                for (h in 0 until hg) {
                    var acc = 0f
                    for (i in 0 until ig) acc += f[wb + i * hg + h] * x[xg + i]
                    out[og + h] = acc
                }
            }
        }
        return out
    }

    /**
     * e3: [64,T,8] index (c*T+t)*8+f from the enc graph; featSpec [T][192] (padded features).
     * Returns emb [T,512].
     */
    fun emb(e3: FloatArray, featSpec: Array<FloatArray>, t: Int, hState: FloatArray): FloatArray {
        val c0 = conv0(featSpec)
        val c1 = conv1(c0, t)
        val fOut = NB_DF / 2
        val cembIn = FloatArray(t * (NB_CH * fOut))
        for (ti in 0 until t) for (ff in 0 until fOut) for (c in 0 until NB_CH) {
            cembIn[ti * (NB_CH * fOut) + ff * NB_CH + c] = c1[(c * t + ti) * fOut + ff]
        }
        var cemb = groupedLinear(cembIn, t, NB_CH * fOut, FCEMB, 32, 512)
        for (i in cemb.indices) if (cemb[i] < 0f) cemb[i] = 0f

        val e3f = FloatArray(t * 512)
        for (ti in 0 until t) for (ff in 0 until 8) for (c in 0 until NB_CH) {
            e3f[ti * 512 + ff * NB_CH + c] = e3[(c * t + ti) * 8 + ff]
        }
        val x = FloatArray(t * 512)
        for (i in x.indices) x[i] = e3f[i] + cemb[i]
        var h1 = groupedLinear(x, t, 512, LIN_IN, 16, 256)
        for (i in h1.indices) if (h1[i] < 0f) h1[i] = 0f

        // GRU, 256 hidden, PyTorch gate order r, z, n
        val H = 256
        val outs = FloatArray(t * H)
        val h = hState
        val gi = FloatArray(3 * H)
        val gh = FloatArray(3 * H)
        for (ti in 0 until t) {
            for (r in 0 until 3 * H) {
                var a = f[GRU_BI + r]
                var b = f[GRU_BH + r]
                val wRow = r * 256
                for (k in 0 until H) {
                    a += f[GRU_IH + wRow + k] * h1[ti * H + k]
                    b += f[GRU_HH + wRow + k] * h[k]
                }
                gi[r] = a
                gh[r] = b
            }
            for (k in 0 until H) {
                val rr = sigmoid(gi[k] + gh[k])
                val zz = sigmoid(gi[H + k] + gh[H + k])
                val nn = kotlin.math.tanh(gi[2 * H + k] + rr * gh[2 * H + k])
                h[k] = (1f - zz) * nn + zz * h[k]
            }
            System.arraycopy(h, 0, outs, ti * H, H)
        }
        var o = groupedLinear(outs, t, H, LIN_OUT, 16, 512)
        for (i in o.indices) if (o[i] < 0f) o[i] = 0f
        return o
    }

    private fun sigmoid(v: Float): Float = 1f / (1f + kotlin.math.exp(-v))

    companion object {
        const val NB_CH = 64
        const val NB_DF = 96
    }
}
