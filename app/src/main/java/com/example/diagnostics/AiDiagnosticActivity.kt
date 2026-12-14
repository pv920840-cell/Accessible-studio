package com.example.diagnostics

import android.app.Activity
import android.os.Bundle
import android.widget.ScrollView
import android.widget.TextView
import com.example.audio.AiStemModelState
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
        val sr = 44100
        val n = sr * 11
        val pcm = ShortArray(n) { i ->
            ((0.3 * sin(2 * Math.PI * 440.0 * i / sr) + 0.2 * sin(2 * Math.PI * 1600.0 * i / sr)) * 32767).toInt().toShort()
        }
        val dir = File(cacheDir, "diagstems")
        dir.mkdirs()
        dir.listFiles()?.forEach { it.delete() }
        val t0 = System.currentTimeMillis()
        val stems = try {
            RoformerOnnxSeparator.separateToFiles(
                this, st.onnxFile, pcm, sr, StemSeparationMode.THREE_STEMS, dir, "diag"
            ) { }
        } catch (t: Throwable) {
            w("SEPARATE FAILED " + t.stackTraceToString().take(1600))
            return sb.toString()
        }
        w("SEPARATE OK " + (System.currentTimeMillis() - t0) + "ms")
        val data = stems.map { (k, f) -> k to pcm(f) }
        data.forEach { w(it.first + " rms " + rms(it.second)) }
        for (i in data.indices) for (j in i + 1 until data.size) {
            w("corr " + data[i].first + "/" + data[j].first + " " + corr(data[i].second, data[j].second))
        }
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
