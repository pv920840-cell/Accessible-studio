package com.example.util
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
object AiErrorReport {
    fun describe(t: Throwable): String {
        val sb = StringBuilder()
        sb.append("AI separation failed.\n\n")
        sb.append(t.javaClass.name).append('\n')
        sb.append(t.message ?: "(no message)").append('\n')
        val c = t.cause
        if (c != null) {
            sb.append("caused by ").append(c.javaClass.name)
            sb.append(": ").append(c.message ?: "")
        }
        return sb.toString().trim()
    }
    fun show(ctx: Context, text: String) {
        Handler(Looper.getMainLooper()).post {
            try {
                val d = android.app.AlertDialog.Builder(ctx)
                d.setTitle("AI separation failed")
                d.setMessage(text)
                d.setPositiveButton("Copy error") { _, _ ->
                    try {
                        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("AI error", text))
                        Toast.makeText(ctx, "Error copied", Toast.LENGTH_SHORT).show()
                    } catch (_: Throwable) { }
                }
                d.setNegativeButton("Close", null)
                d.show()
            } catch (_: Throwable) {
                Toast.makeText(ctx, text, Toast.LENGTH_LONG).show()
            }
        }
    }
}
