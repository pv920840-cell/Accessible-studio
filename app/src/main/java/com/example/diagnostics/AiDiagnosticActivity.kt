package com.example.diagnostics

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.widget.ScrollView
import android.widget.TextView
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.nio.ByteBuffer
import java.nio.ByteOrder

class AiDiagnosticActivity : Activity() {
    private val out = StringBuilder()
    private fun w(s: String) { out.append(s).append('\n') }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val tv = TextView(this)
        tv.textSize = 15f
        tv.text = "Running AI diagnostic, please wait..."
        setContentView(ScrollView(this).apply { addView(tv) })
        Thread {
            val r = try { checks() } catch (t: Throwable) { "FATAL " + t }
            runOnUiThread { tv.text = r }
        }.start()
    }

    private fun checks(): String {
        val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        w("Device " + Build.MANUFACTURER + " " + Build.MODEL)
        w("Android " + Build.VERSION.RELEASE + " SDK " + Build.VERSION.SDK_INT)
        w("ABI " + Build.SUPPORTED_ABIS.joinToString(", "))
        w("Free RAM " + (mi.availMem / 1048576) + " of " + (mi.totalMem / 1048576) + " MB")
        w("Heap max " + (Runtime.getRuntime().maxMemory() / 1048576) + " MB")
        val dir = File(filesDir, "ai_models/roformer_duality_kara2")
        w("Model dir exists " + dir.exists())
        val mf = File(dir, "model_ready.json")
        if (mf.isFile) { w("Manifest:"); w(mf.readText().take(1200)) } else { w("Manifest MISSING") }
        val files = dir.listFiles() ?: emptyArray()
        w("Files " + files.size + ":")
        files.sortedBy { it.name }.forEach { w("  " + it.name + " = " + it.length()) }
