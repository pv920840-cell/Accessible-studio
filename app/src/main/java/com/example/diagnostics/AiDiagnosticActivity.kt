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
        w(p.name + " ort " + env.version)
        val T = 1100
        val tone = FloatArray(44100 * 11) { i -> (0.3 * sin(2 * Math.PI * 440.0 * i / 44100) + 0.2 * sin(2 * Math.PI * 1600.0 * i / 44100)).toFloat() }
        val repr = FloatArray(2050 * T * 2)
        RoformerOnnxSeparator.stftMonoToStereoRepr(tone, T, repr)
        var n0 = 0
        for (x in repr) if (x.isNaN()) n0++
        w("input nan " + n0)
        val fb = ByteBuffer.allocateDirect(repr.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        for (i in 0 until 3) {
            val file = if (i < 2) p else st.onnxFile
            val thr = if (i == 0) Runtime.getRuntime().availableProcessors().coerceIn(2, 4) else 2
            val tag = (if (i < 2) "patched" else "orig") + " thr" + thr + " io" + (if (i == 0) 1 else 0)
            var s: OrtSession? = null
            try {
                val o = OrtSession.SessionOptions()
                o.setIntraOpNumThreads(thr)
                if (i == 0) o.setInterOpNumThreads(1)
                o.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                s = env.createSession(file.absolutePath, o)
                fb.clear(); fb.put(repr); fb.rewind()
                val t0 = System.currentTimeMillis()
                val r = OnnxTensor.createTensor(env, fb, longArrayOf(1L, 2050L, T.toLong(), 2L)).use { ti -> s.run(mapOf(s.inputNames.first() to ti)) }
                val ms = System.currentTimeMillis() - t0
                val out = r.get(s.outputNames.first()).orElse(null) as? OnnxTensor
                var n = 0
                if (out != null) { val ob = out.floatBuffer; while (ob.hasRemaining()) if (ob.get().isNaN()) n++ }
                w(tag + " " + ms + "ms nan " + n + " of " + (2050 * T * 2))
                r.close()
            } catch (t: Throwable) { w(tag + " ERR " + (t.message ?: t.javaClass.simpleName)) }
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
