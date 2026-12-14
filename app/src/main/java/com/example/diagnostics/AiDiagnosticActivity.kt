package com.example.diagnostics

import android.app.Activity
import android.os.Bundle
import android.widget.ScrollView
import android.widget.TextView
import com.example.audio.AiStemModelState
import com.example.audio.RoformerModelManager
import java.io.File
import java.security.MessageDigest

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
        v.text = "Checking model files..."
        tv = v
        setContentView(ScrollView(this).apply { addView(v) })
        Thread {
            try { run() } catch (t: Throwable) { w("FATAL " + t.message) }
        }.start()
    }

    private fun sha(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { ins ->
            val buf = ByteArray(1 shl 20)
            while (true) {
                val r = ins.read(buf)
                if (r <= 0) break
                md.update(buf, 0, r)
            }
        }
        val out = StringBuilder()
        for (b in md.digest()) out.append(String.format("%02x", b))
        return out.toString()
    }

    private fun run() {
        val st = RoformerModelManager.getInstalledState(this)
        if (st !is AiStemModelState.Ready) { w("MODEL NOT READY"); return }
        val onnx = st.onnxFile
        val data = File(onnx.parentFile, onnx.name + ".data")
        val expOnnx = "86a884e0225233a7d77f88e60d9a7e2febdb0d386d19ddc9476fcf51ed858228"
        val expData = "176673d2446d8578976dd1a17ebca5fa0651dd23446967ff44fad5bf22c45d5c"
        val a = sha(onnx)
        w("onnx " + onnx.length() + " " + if (a == expOnnx) "OK" else "BAD " + a)
        val d = sha(data)
        w("data " + data.length() + " " + if (d == expData) "OK" else "BAD " + d)
        val m = File(onnx.parentFile, "model_ready.json")
        if (m.isFile) w(m.readText().replace("\n", " ").replace("  ", "").take(260)) else w("no manifest")
        w("CHECK DONE")
    }
}
