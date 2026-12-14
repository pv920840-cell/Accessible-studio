package com.example.diagnostics

import android.app.Activity
import android.os.Bundle
import android.widget.ScrollView
import android.widget.TextView
import ai.onnxruntime.*
import com.example.audio.AiStemModelState
import com.example.audio.ModelGraphPatch
import java.nio.ByteBuffer
import java.nio.ByteOrder
import com.example.audio.RoformerModelManager
import com.example.audio.RoformerOnnxSeparator
import com.example.audio.StemSeparationMode
import java.io.File
import kotlin.math.sin
import kotlin.math.sqrt

class AiDiagnosticActivity : Activity() {
    private val sb = StringBuilder()
    private fun w(s: String) { sb.append(s).append('\n') }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val tv = TextView(this)
        tv.textSize = 15f
        tv.text = "Running AI pipeline test..."
        setContentView(ScrollView(this).apply { addView(tv) })
        Thread {
            val r = try { run() } catch (t: Throwable) { "FATAL " + t.stackTraceToString().take(1500) }
            runOnUiThread { tv.text = r }
        }.start()
    }

    private fun run(): String {
        val st = RoformerModelManager.getInstalledState(this)
        if (st !is AiStemModelState.Ready) { w("MODEL NOT READY"); return sb.toString() }
        val p = ModelGraphPatch.patched(st.onnxFile)
        val env = OrtEnvironment.getEnvironment()
        val T = 1100
        val n = 44100 * 11
        val music = FloatArray(n) { i ->
            val t = i / 44100.0
            var v = 0.25 * sin(2 * Math.PI * 220 * t) + 0.2 * sin(2 * Math.PI * 330 * t) + 0.15 * sin(2 * Math.PI * 440 * t)
            v += 0.12 * sin(2 * Math.PI * (600 + 30 * sin(2 * Math.PI * 5 * t)) * t)
            val b = (t * 2) % 1
            if (b < 0.08) v += 0.5 * sin(2 * Math.PI * 80 * t) * Math.exp(-b * 30)
            v.toFloat()
        }
        val base = FloatArray(2050 * T * 2)
        RoformerOnnxSeparator.stftMonoToStereoRepr(music, T, base)
        w("in " + String.format("%.1f", base.maxOrNull() ?: 0f))
        val scales = floatArrayOf(1f, 0.25f, 0.0625f, 0.015625f)
        for (k in scales.indices) {
            val repr = FloatArray(base.size)
            for (i in base.indices) repr[i] = base[i] * scales[k]
            var s: OrtSession? = null
            try {
                val o = OrtSession.SessionOptions()

                                          o.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                s = env.createSession(p.absolutePath, o)
                val fb = ByteBuffer.allocateDirect(repr.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
                fb.put(repr); fb.rewind()
                val r = OnnxTensor.createTensor(env, fb, longArrayOf(1L, 2050L, T.toLong(), 2L)).use { ti -> s.run(mapOf(s.inputNames.first() to ti)) }
                val out = r.get(s.outputNames.first()).orElse(null) as? OnnxTensor
                if (out != null) {
                    val mb = out.floatBuffer
                    val arr = FloatArray(mb.remaining())
                    mb.get(arr)
                    val per = arr.size / 4
                    var a = 0f
                    var b = 0f
                    for (i in 0 until per) {
                        a += Math.abs(arr[i * 2]) + Math.abs(arr[i * 2 + 1])
                        val j = (i + per) * 2
                        b += Math.abs(arr[j]) + Math.abs(arr[j + 1])
                    }
                    w("k" + k + " m0 " + String.format("%.3f", a / per) + " m1 " + String.format("%.3f", b / per))
                    r.close()
                }
            } catch (t: Throwable) { w("k" + k + " ERR " + t.message) }
            finally { try { s?.close() } catch (_: Throwable) { } }
        }
        w("DONE")
        return sb.toString()
    }

    private fun pcm(f: File): ShortArray {
        val bytes = f.readBytes()
        if (bytes.size <= 44) return ShortArray(0)
        val out = ShortArray((bytes.size - 44) / 2)
        for (i in out.indices) {
            val lo = bytes[44 + i * 2].toInt() and 255
            val hi = bytes[45 + i * 2].toInt()
            out[i] = ((hi shl 8) or lo).toShort()
        }
        return out
    }

    private fun rms(s: ShortArray): Double {
        if (s.isEmpty()) return 0.0
        var sum = 0.0
        for (v in s) sum += v.toDouble() * v
        return sqrt(sum / s.size)
    }

    private fun corr(a: ShortArray, b: ShortArray): Double {
        val n = minOf(a.size, b.size)
        if (n == 0) return 0.0
        var sa = 0.0
        var sb2 = 0.0
        var sab = 0.0
        for (i in 0 until n) {
            val x = a[i].toDouble()
            val y = b[i].toDouble()
            sa += x * x
            sb2 += y * y
            sab += x * y
        }
        if (sa <= 0.0 || sb2 <= 0.0) return 0.0
        return sab / sqrt(sa * sb2)
    }
}
