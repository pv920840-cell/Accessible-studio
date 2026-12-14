package com.example.diagnostics

import android.app.Activity
import android.os.Bundle
import android.widget.ScrollView
import android.widget.TextView
import ai.onnxruntime.*
import com.example.audio.AiStemModelState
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
        v.text = "Testing patched models..."
        tv = v
        setContentView(ScrollView(this).apply { addView(v) })
        Thread {
            try { run() } catch (t: Throwable) { w("FATAL " + t.stackTraceToString().take(900)) }
        }.start()
    }

    private fun patch(from: Float, to: Float, bytes: ByteArray) {
        val a = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putFloat(from).array()
        val b = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putFloat(to).array()
        var i = 0
        while (i <= bytes.size - 4) {
            if (bytes[i] == a[0] && bytes[i + 1] == a[1] && bytes[i + 2] == a[2] && bytes[i + 3] == a[3]) {
                for (k in 0..3) bytes[i + k] = b[k]
                i += 4
            } else {
                i++
            }
        }
    }

    private fun run() {
        val st = RoformerModelManager.getInstalledState(this)
        if (st !is AiStemModelState.Ready) { w("MODEL NOT READY"); return }
        val src = st.onnxFile
        val T = 1100
        val mono = FloatArray(44100 * 11) { i ->
            (0.3 * sin(2 * Math.PI * 440.0 * i / 44100) + 0.2 * sin(2 * Math.PI * 1600.0 * i / 44100)).toFloat()
        }
        val repr = FloatArray(2050 * T * 2)
        RoformerOnnxSeparator.stftMonoToStereoRepr(mono, T, repr)
        val env = OrtEnvironment.getEnvironment()
        for (eps in floatArrayOf(1e-6f, 1e-3f)) {
            val bytes = src.readBytes()
            patch(1e-9f, eps, bytes)
            patch(1e-12f, eps, bytes)
            val out = File(src.parentFile, "patched_" + src.name)
            out.writeBytes(bytes)
            val fb = ByteBuffer.allocateDirect(repr.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
            fb.put(repr)
            fb.rewind()
            val o = OrtSession.SessionOptions()
            o.setIntraOpNumThreads(2)
            o.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            val sess = env.createSession(out.absolutePath, o)
            val t1 = System.currentTimeMillis()
            val r = OnnxTensor.createTensor(env, fb, longArrayOf(1L, 2050L, T.toLong(), 2L)).use { ti ->
                sess.run(mapOf(sess.inputNames.first() to ti))
            }
            val tr = System.currentTimeMillis() - t1
            val res = r.get(sess.outputNames.first()).orElse(null) as? OnnxTensor
            var nan = 0
            var inf = 0
            var sum = 0.0
            var mx = 0.0
            var c = 0
            val ob = res?.floatBuffer
            if (ob != null) while (ob.hasRemaining()) {
                val x = ob.get().toDouble()
                if (x.isNaN()) nan++ else if (x.isInfinite()) inf++ else {
                    sum += x
                    if (Math.abs(x) > mx) mx = Math.abs(x)
                    c++
                }
            }
            w("EPS " + eps + " run " + tr + "ms nan " + nan + " inf " + inf +
                " mean " + String.format("%.4f", if (c > 0) sum / c else 0.0) +
                " absmax " + String.format("%.4f", mx))
            r.close()
            sess.close()
        }
        w("DONE")
    }
}
