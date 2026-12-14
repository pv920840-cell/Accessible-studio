package com.example.diagnostics

import android.app.Activity
import android.os.Bundle
import android.widget.ScrollView
import android.widget.TextView
import ai.onnxruntime.*
import com.example.audio.AiStemModelState
import com.example.audio.RoformerModelManager
import com.example.audio.RoformerOnnxSeparator
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sin

class AiDiagnosticActivity : Activity() {
    private val sb = StringBuilder()
    private var tv: TextView? = null
    private fun w(s: String) {
        sb.append(s).append('\n')
        val t = tv
        if (t != null) runOnUiThread { t.text = sb.toString() }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val v = TextView(this)
        v.textSize = 14f
        v.text = "Running AI runtime test..."
        tv = v
        setContentView(ScrollView(this).apply { addView(v) })
        Thread {
            try { run() } catch (t: Throwable) { w("FATAL " + t.stackTraceToString().take(1200)) }
        }.start()
    }

    private fun run() {
        val st = RoformerModelManager.getInstalledState(this)
        if (st !is AiStemModelState.Ready) { w("MODEL NOT READY"); return }
        val T = 1100
        val mono = FloatArray(44100 * 11) { i ->
            (0.3 * sin(2 * Math.PI * 440.0 * i / 44100) + 0.2 * sin(2 * Math.PI * 1600.0 * i / 44100)).toFloat()
        }
        val repr = FloatArray(2050 * T * 2)
        RoformerOnnxSeparator.stftMonoToStereoRepr(mono, T, repr)
        val fb = ByteBuffer.allocateDirect(repr.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        fb.put(repr)
        val names = arrayOf("all+mem", "all", "basic", "all-nogemm")
        val env = OrtEnvironment.getEnvironment()
        for (k in 0 until 4) {
            var s: OrtSession? = null
            try {
                val o = OrtSession.SessionOptions()
                o.setIntraOpNumThreads(2)
                if (k == 2) {
                    o.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.BASIC_OPT)
                } else {
                    o.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                    o.setMemoryPatternOptimization(k == 0)
                    if (k == 3) o.addConfigEntry("optimization.disable_specified_optimizers", "GemmTransposeFusion")
                }
                val sess = env.createSession(st.onnxFile.absolutePath, o)
                s = sess
                fb.rewind()
                val t1 = System.currentTimeMillis()
                val r = OnnxTensor.createTensor(env, fb, longArrayOf(1L, 2050L, T.toLong(), 2L)).use { ti ->
                    sess.run(mapOf(sess.inputNames.first() to ti))
                }
                val tr = System.currentTimeMillis() - t1
                val out = r.get(sess.outputNames.first()).orElse(null) as? OnnxTensor
                var nan = 0
                var inf = 0
                var sum = 0.0
                var mx = 0.0
                var c = 0
                val ob = out?.floatBuffer
                if (ob != null) while (ob.hasRemaining()) {
                    val x = ob.get().toDouble()
                    if (x.isNaN()) nan++ else if (x.isInfinite()) inf++ else {
                        sum += x
                        if (Math.abs(x) > mx) mx = Math.abs(x)
                        c++
                    }
                }
                w("CFG " + names[k] + " run " + tr + "ms nan " + nan + " inf " + inf +
                    " mean " + String.format("%.4f", if (c > 0) sum / c else 0.0) +
                    " absmax " + String.format("%.4f", mx))
                r.close()
            } catch (t: Throwable) {
                w("CFG " + names[k] + " ERROR " + (t.message ?: t.javaClass.simpleName))
            } finally {
                try { s?.close() } catch (_: Throwable) { }
            }
        }
        w("DONE")
    }
}
