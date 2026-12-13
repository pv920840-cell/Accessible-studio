package com.example.diagnostics

import android.app.Activity
import android.os.Bundle
import android.widget.ScrollView
import android.widget.TextView
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class AiDiagnosticActivity : Activity() {
    private val sb = StringBuilder()
    private fun w(s: String) { sb.append(s).append('\n') }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val tv = TextView(this)
        tv.textSize = 15f
        tv.text = "Running AI diagnostic..."
        setContentView(ScrollView(this).apply { addView(tv) })
        Thread {
            val r = try { checks() } catch (t: Throwable) { "FATAL " + t.stackTraceToString() }
            runOnUiThread { tv.text = r }
        }.start()
    }

    private fun checks(): String {
        w("heapMB " + Runtime.getRuntime().maxMemory() / 1048576)
        val dir = File(filesDir, "ai_models/roformer_duality_kara2")
        val files = dir.listFiles() ?: emptyArray()
        w("files " + files.size)
        files.forEach { w(" " + it.name + " " + it.length()) }
        val onnx = files.filter { it.isFile && it.extension.equals("onnx", true) && it.length() > 0L }.maxByOrNull { it.length() }
        if (onnx == null) { w("NO ONNX"); return sb.toString() }
        try {
            val env = OrtEnvironment.getEnvironment()
            w("ORT " + env.version)
            val opts = OrtSession.SessionOptions().apply {
                setIntraOpNumThreads(2)
                setInterOpNumThreads(1)
            }
            val s = env.createSession(onnx.absolutePath, opts)
            w("LOAD OK " + onnx.name)
            val inName = s.inputNames.firstOrNull() ?: "stft_repr"
            val outName = s.outputNames.firstOrNull()
            val ii = s.inputInfo[inName]?.info as? TensorInfo
            val oi = if (outName != null) s.outputInfo[outName]?.info as? TensorInfo else null
            w("in " + s.inputNames.joinToString() + " " + (ii?.shape?.joinToString() ?: "null"))
            w("out " + s.outputNames.joinToString() + " " + (oi?.shape?.joinToString() ?: "null"))
            val dimT = ii?.shape?.getOrNull(2) ?: -1L
            val tf = if (dimT > 0L && dimT <= 8192L) dimT.toInt() else 1100
            val n = 2050 * tf * 2
            val arr = FloatArray(n) { 0.01f * kotlin.math.sin(it * 0.01).toFloat() }
            val buf = ByteBuffer.allocateDirect(n * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
            buf.put(arr)
            buf.rewind()
            val shape = longArrayOf(1L, 2050L, tf.toLong(), 2L)
            val t = OnnxTensor.createTensor(env, buf, shape)
            try {
                val t0 = System.currentTimeMillis()
                val res = s.run(mapOf(inName to t))
                w("INFER OK " + (System.currentTimeMillis() - t0) + "ms")
                val ot = (res[outName ?: ""].orElse(null) as? OnnxTensor) ?: (res.firstOrNull()?.value as? OnnxTensor)
                if (ot == null) {
                    w("OUT NULL")
                } else {
                    val fb = ot.floatBuffer
                    val c = fb.remaining()
                    var lo = Float.MAX_VALUE
                    var hi = -Float.MAX_VALUE
                    var sum = 0.0
                    var nan = 0
                    for (i in 0 until c) {
                        val v = fb.get(i)
                        if (v.isNaN()) nan++ else { if (v < lo) lo = v; if (v > hi) hi = v; sum += v }
                    }
                    w("VALUES " + c + " min " + lo + " max " + hi + " mean " + (sum / c) + " nan " + nan)
                }
                res.close()
            } finally {
                t.close()
            }
        } catch (e: Throwable) {
            w("ERROR " + e.stackTraceToString().take(2000))
        }
        return sb.toString()
    }
}
