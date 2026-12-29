package com.example.audio

import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

/**
 * Container writers used by the export path that need nothing beyond java.io and Kotlin.
 *
 * They stay free of Android types on purpose: that keeps them testable on a plain JVM and
 * keeps the export path working when a platform encoder is missing.
 */
object AudioExportWriters {

    private fun ascii(text: String): ByteArray = text.toByteArray(Charsets.US_ASCII)

    private fun le16(value: Int): ByteArray = byteArrayOf(
        (value and 0xFF).toByte(),
        ((value shr 8) and 0xFF).toByte()
    )

    private fun le32(value: Long): ByteArray = byteArrayOf(
        (value and 0xFF).toByte(),
        ((value shr 8) and 0xFF).toByte(),
        ((value shr 16) and 0xFF).toByte(),
        ((value shr 24) and 0xFF).toByte()
    )

    private fun be16(value: Int): ByteArray = byteArrayOf(
        ((value shr 8) and 0xFF).toByte(),
        (value and 0xFF).toByte()
    )

    private fun be32(value: Long): ByteArray = byteArrayOf(
        ((value shr 24) and 0xFF).toByte(),
        ((value shr 16) and 0xFF).toByte(),
        ((value shr 8) and 0xFF).toByte(),
        (value and 0xFF).toByte()
    )

    private fun be64(value: Long): ByteArray = ByteArray(8) { index ->
        ((value ushr (56 - 8 * index)) and 0xFF).toByte()
    }

    /** 80-bit IEEE 754 extended precision, which is how AIFF stores its sample rate. */
    private fun extended80(value: Double): ByteArray {
        val out = ByteArray(10)
        if (value <= 0.0) return out
        var mantissaValue = value
        var exponent = 0
        while (mantissaValue >= 2.0) {
            mantissaValue /= 2.0
            exponent++
        }
        while (mantissaValue < 1.0) {
            mantissaValue *= 2.0
            exponent--
        }
        val biased = exponent + 16383
        out[0] = ((biased shr 8) and 0xFF).toByte()
        out[1] = (biased and 0xFF).toByte()
        val bits = java.lang.Double.doubleToLongBits(mantissaValue) shl 11
        for (index in 0 until 8) {
            out[2 + index] = ((bits ushr (56 - 8 * index)) and 0xFF).toByte()
        }
        return out
    }

    private fun safeChannels(channels: Int): Int = channels.coerceIn(1, 2)

    private fun safeBitDepth(bitDepth: Int): Int = if (bitDepth >= 24) 24 else 16

    private fun frameCount(pcm: ShortArray): Int = pcm.size

    /**
     * WAV holding 32-bit IEEE float samples (format tag 3), which is what editors and DAWs
     * expect when they ask for a float file.
     */
    fun writeWavFloat32(
        file: File,
        pcm: ShortArray,
        sampleRate: Int,
        channels: Int = 1,
        expandMonoToStereo: Boolean = false
    ) {
        val ch = if (expandMonoToStereo) 2 else safeChannels(channels)
        val frames = frameCount(pcm)
        val dataBytes = frames.toLong() * ch.toLong() * 4L
        val header = ByteArrayOutputStream()
        header.write(ascii("RIFF"))
        header.write(le32(4L + 8L + 18L + 8L + dataBytes))
        header.write(ascii("WAVE"))
        header.write(ascii("fmt "))
        header.write(le32(18L))
        header.write(le16(3))
        header.write(le16(ch))
        header.write(le32(sampleRate.toLong()))
        header.write(le32(sampleRate.toLong() * ch.toLong() * 4L))
        header.write(le16(ch * 4))
        header.write(le16(32))
        header.write(le16(0))
        header.write(ascii("data"))
        header.write(le32(dataBytes))

        BufferedOutputStream(FileOutputStream(file), 1 shl 16).use { out ->
            out.write(header.toByteArray())
            val buffer = ByteArray(4096 * 8)
            var position = 0
            for (frame in 0 until frames) {
                val value = (pcm[frame].toFloat() / 32768f).coerceIn(-1f, 1f)
                val bits = java.lang.Float.floatToIntBits(value)
                for (channel in 0 until ch) {
                    buffer[position++] = (bits and 0xFF).toByte()
                    buffer[position++] = ((bits shr 8) and 0xFF).toByte()
                    buffer[position++] = ((bits shr 16) and 0xFF).toByte()
                    buffer[position++] = ((bits shr 24) and 0xFF).toByte()
                }
                if (position >= buffer.size - 8) {
                    out.write(buffer, 0, position)
                    position = 0
                }
            }
            if (position > 0) out.write(buffer, 0, position)
        }
    }

    /** AIFF, big-endian linear PCM in FORM/COMM/SSND chunks. */
    fun writeAiff(
        file: File,
        pcm: ShortArray,
        sampleRate: Int,
        channels: Int = 1,
        bitDepth: Int = 16,
        expandMonoToStereo: Boolean = false,
        // The right channel of a real stereo take. Null keeps the mono path exactly as it was.
        rightPcm: ShortArray? = null
    ) {
        val ch = if (expandMonoToStereo) 2 else safeChannels(channels)
        val bits = safeBitDepth(bitDepth)
        val bytesPerSample = bits / 8
        val frames = frameCount(pcm)
        val dataBytes = frames.toLong() * ch.toLong() * bytesPerSample.toLong()
        val ssndSize = 8L + dataBytes
        val ssndPadded = ssndSize + if (ssndSize % 2L == 1L) 1L else 0L
        val formSize = 4L + 8L + 18L + 8L + ssndPadded
        val header = ByteArrayOutputStream()
        header.write(ascii("FORM"))
        header.write(be32(formSize))
        header.write(ascii("AIFF"))
        header.write(ascii("COMM"))
        header.write(be32(18L))
        header.write(be16(ch))
        header.write(be32(frames.toLong()))
        header.write(be16(bits))
        header.write(extended80(sampleRate.toDouble()))
        header.write(ascii("SSND"))
        header.write(be32(ssndSize))
        header.write(be32(0L))
        header.write(be32(0L))

        BufferedOutputStream(FileOutputStream(file), 1 shl 16).use { out ->
            out.write(header.toByteArray())
            val buffer = ByteArray(4096 * 6)
            var position = 0
            val second = rightPcm?.takeIf { it.size == pcm.size }
            for (frame in 0 until frames) {
                val leftSample = pcm[frame].toInt()
                val rightSample = if (second != null) second[frame].toInt() else leftSample
                for (channel in 0 until ch) {
                    val sample = if (channel == 0) leftSample else rightSample
                    if (bytesPerSample == 3) {
                        buffer[position++] = ((sample shr 8) and 0xFF).toByte()
                        buffer[position++] = (sample and 0xFF).toByte()
                        buffer[position++] = 0
                    } else {
                        buffer[position++] = ((sample shr 8) and 0xFF).toByte()
                        buffer[position++] = (sample and 0xFF).toByte()
                    }
                }
                if (position >= buffer.size - 6) {
                    out.write(buffer, 0, position)
                    position = 0
                }
            }
            if (position > 0) out.write(buffer, 0, position)
            if (ssndSize % 2L == 1L) out.write(0)
        }
    }

}
