package com.example.diagnostics

import android.app.Activity
import android.os.Bundle
import android.widget.ScrollView
import android.widget.TextView
import ai.onnxruntime.*
import com.example.audio.AiStemModelState
import com.example.audio.ModelGraphPatch
import com.example.audio.RoformerModelManager
import com.example.audio.RoformerOnnxSeparator
import java.io.File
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
        v.text = "Running repeat test..."
        tv = v
        setContentView(ScrollView(this).apply { addView(v) })
        Thread {
            try { run() } catch (t: Throwable) { w("FATAL " + t.stackTraceToString().take(900)) }
        }.start()
    }

    private fun run() {
        val st = RoformerModelManager.getInstalledState(this)
        if (st !is AiStemModelState.Ready) { w("MODEL NOT READY"); return }
        val p = ModelGraphPatch.patched(st.onnxFile)
        w("model " + p.name)
        val T = 1100
        val tone = FloatArray(44100 * 11) { i ->
            (0.3 * sin(2 * Math.PI * 440.0 * i / 44100) + 0.2 * sin(2 * Math.PI * 1600.0 * i / 44100)).toFloat()
        }
        val reprTone = FloatArray(2050 * T * 2)
        RoformerOnnxSeparator.stftMonoToStereoRepr(tone, T, reprTone)
        val reprZero = FloatArray(2050 * T * 2)
        RoformerOnnxSeparator.stftMonoToStereoRepr(FloatArray(44100 * 11), T, reprZero)

        val env = OrtEnvironment.getEnvironment()
        val fb = ByteBuffer.allocateDirect(reprTone.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        val s1 = newSession(env, p)
        go(env, s1, fb, reprTone, "A tone same-session")
        go(env, s1, fb, reprZero, "B zeros same-session")
        s1.close()
        val s2 = newSession(env, p)
        go(env, s2, fb, reprZero, "C zeros fresh-session")
        s2.close()
        w("DONE")
    }

    private fun newSession(env: OrtEnvironment, p: File): OrtSession {
        val o = OrtSession.SessionOptions()
        o.setIntraOpNumThreads(2)
        o.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
        return env.createSession(p.absolutePath, o)
    }

    private fun go(env: OrtEnvironment, s: OrtSession, fb: java.nio.FloatBuffer, repr: FloatArray, label: String) {
        val T = 1100
        fb.clear()
        fb.put(repr)
        fb.rewind()
        val t1 = System.currentTimeMillis()
        val r = OnnxTensor.createTensor(env, fb, longArrayOf(1L, 2050L, T.toLong(), 2L)).use { ti ->
            s.run(mapOf(s.inputNames.first() to ti))
        }
        val tr = System.currentTimeMillis() - t1
        val res = r.get(s.outputNames.first()).orElse(null) as? OnnxTensor
        var nan = 0
        var inf = 0
        var sum = 0.0
        var c = 0
        val ob = res?.floatBuffer
        if (ob != null) while (ob.hasRemaining()) {
            val x = ob.get().toDouble()
            if (x.isNaN()) nan++ else if (x.isInfinite()) inf++ else { sum += x; c++ }
        }
        w(label + " " + tr + "ms nan " + nan + " inf " + inf +
            " mean " + String.format("%.4f", if (c > 0) sum / c else 0.0))
        r.close()
    }
}
