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
        val f = st.onnxFile
        w("dir " + f.parentFile?.absolutePath)
        for (x in arrayOf(f, File(f.absolutePath + ".data"), ModelGraphPatch.patched(f))) {
            if (!x.isFile) { w(x.name + " MISSING"); continue }
            val md = java.security.MessageDigest.getInstance("SHA-256")
            x.inputStream().use { ins ->
                val buf = ByteArray(1 shl 20)
                while (true) { val n = ins.read(buf); if (n <= 0) break; md.update(buf, 0, n) }
            }
            w(x.name + " " + x.length() + " " + md.digest().joinToString("") { String.format("%02x", it) })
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
