package com.example.audio

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

object ModelGraphPatch {
    fun patched(src: File): File {
        val out = File(src.parentFile, "eps_" + src.name)
        if (out.isFile && out.length() == src.length() &&
            out.lastModified() >= src.lastModified()) return out
        val bytes = src.readBytes()
        var hits = 0
        for (pair in arrayOf(floatArrayOf(1e-9f, 1e-6f), floatArrayOf(1e-12f, 1e-6f))) {
            val a = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putFloat(pair[0]).array()
            val b = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putFloat(pair[1]).array()
            var i = 0
            while (i <= bytes.size - 4) {
                if (bytes[i] == a[0] && bytes[i + 1] == a[1] &&
                    bytes[i + 2] == a[2] && bytes[i + 3] == a[3]) {
                    for (k in 0..3) bytes[i + k] = b[k]
                    i += 4
                    hits++
                } else {
                    i++
                }
            }
        }
        if (hits == 0) return src
        out.writeBytes(bytes)
        return out
    }
}
