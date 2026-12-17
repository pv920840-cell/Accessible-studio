package com.example.audio

import java.io.File
import java.io.RandomAccessFile
import java.nio.FloatBuffer
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * The mask behind one separation, kept on disk next to the stems.
 *
 * The small model returns a spectrum, not a mask, so the engine turns its output into one: for
 * every bin, what came back divided by what went in. That number is the whole of Music in vocals.
 * Raising it to a power keeps the bins the model was sure of and hands the rest of the bin's
 * energy to the instrumental file.
 *
 * It goes in a file, not in memory: four minutes of audio is about thirty megabytes of mask. The
 * file is deleted when a new run starts and when the Stem Extractor is closed. One value covers
 * two neighbouring bins, which halves the file and smooths the mask.
 */
object StemMaskStore {

    const val FILE_NAME = "mdx_mask_store.bin"

    private const val MAGIC = "MDXMASKS"
    private const val HEADER_BYTES = 24L

    /** A mask bigger than this is not kept at all: one long track must not fill the phone. */
    const val MAX_BYTES = 160L * 1024L * 1024L

    /**
     * The room the write itself needs on top of the mask: one chunk, the header, and the file
     * system's own bookkeeping. Sixteen megabytes, not a blanket ninety-six: a guard that
     * refuses a 22 MB mask for want of 120 MB turns a working control off on a phone that has
     * the room, and the writer reports a real failure anyway when the space truly is not there.
     */
    private const val WORKING_MARGIN = 16L * 1024L * 1024L
    private const val EPS = 1e-7f

    /** Everything the reader and the writer must agree about, without the file being open. */
    data class Session(
        val file: File,
        val dimF: Int,
        val dimT: Int,
        val halfBins: Int,
        val chunkCount: Int,
        /** True when the model's first file is the vocal, so the kept mask is the vocal's own. */
        val vocalFirst: Boolean
    ) {
        val recordBytes: Int get() = 2 * halfBins * dimT
        val totalBytes: Long get() = HEADER_BYTES + recordBytes.toLong() * chunkCount
    }

    fun sessionFor(file: File, dimF: Int, dimT: Int, chunkCount: Int, vocalFirst: Boolean): Session =
        Session(file, dimF, dimT, (dimF + 1) / 2, chunkCount, vocalFirst)

    /** Why the mask cannot be kept for this track, in the user's words, or null when it can. */
    fun unavailableReason(session: Session, dir: File): String? {
        if (session.chunkCount <= 0) return "This track is too short to keep a separation mask."
        if (session.totalBytes > MAX_BYTES) {
            return "This track is too long to keep the separation mask. It would need about " +
                (session.totalBytes / (1024L * 1024L)) + " megabytes."
        }
        return try {
            if (!dir.exists()) dir.mkdirs()
            val free = dir.usableSpace
            if (free in 1 until (session.totalBytes + WORKING_MARGIN)) {
                "There is not enough free space to keep the separation mask for this track. It needs " +
                    ((session.totalBytes + WORKING_MARGIN) / (1024L * 1024L)) +
                    " megabytes and the phone reports " + (free / (1024L * 1024L)) + " free."
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        }
    }

    /** Writes the mask for one run, chunk by chunk, as the model returns them. */
    class Writer(private val session: Session) {

        /** The run writes beside the real file, so a failed run cannot destroy a good mask. */
        private val temp = File(session.file.parentFile, session.file.name + ".new")
        private val raf = RandomAccessFile(temp, "rw")
        private var written = 0

        init {
            raf.setLength(0L)
            raf.write(MAGIC.toByteArray(Charsets.US_ASCII))
            raf.writeInt(session.dimF)
            raf.writeInt(session.dimT)
            raf.writeInt(session.halfBins)
            raf.writeInt(0)
        }

        fun append(mask: ByteArray) {
            if (written >= session.chunkCount) return
            raf.seek(HEADER_BYTES + written.toLong() * session.recordBytes.toLong())
            raf.write(mask, 0, session.recordBytes)
            written++
        }

        /**
         * Closes what was written and puts it in place. Returns how many chunks it holds, which
         * is fewer than the track when a chunk failed: a part of the mask is worth keeping and
         * saying so, and the control says which part it covers.
         */
        fun finish(): Int {
            var kept = 0
            try {
                raf.seek(HEADER_BYTES - 4L)
                raf.writeInt(written)
                raf.setLength(HEADER_BYTES + written.toLong() * session.recordBytes.toLong())
                raf.close()
                kept = written
            } catch (_: Throwable) {
                kept = 0
            }
            if (kept <= 0) {
                deleteTemp()
                return 0
            }
            return try {
                if (session.file.exists()) session.file.delete()
                if (temp.renameTo(session.file)) kept else {
                    deleteTemp()
                    0
                }
            } catch (_: Throwable) {
                deleteTemp()
                0
            }
        }

        /** Closes and removes what this run wrote. The mask already on disk is left alone. */
        fun abort() {
            try {
                raf.close()
            } catch (_: Throwable) {
            }
            deleteTemp()
        }

        private fun deleteTemp() {
            try {
                temp.delete()
            } catch (_: Throwable) {
            }
        }
    }

    /** Reads a mask back. Null when the file is missing, cut short, or from another model. */
    fun open(session: Session): Reader? {
        if (!session.file.isFile || session.file.length() < HEADER_BYTES) return null
        var raf: RandomAccessFile? = null
        return try {
            raf = RandomAccessFile(session.file, "r")
            val magic = ByteArray(8)
            raf.readFully(magic)
            val dimF = raf.readInt()
            val dimT = raf.readInt()
            val halfBins = raf.readInt()
            val chunks = raf.readInt()
            val covered = chunks.coerceIn(0, session.chunkCount)
            val need = HEADER_BYTES + session.recordBytes.toLong() * covered.toLong()
            if (String(magic, Charsets.US_ASCII) != MAGIC || dimF != session.dimF ||
                dimT != session.dimT || halfBins != session.halfBins ||
                covered <= 0 || session.file.length() < need
            ) {
                raf.close()
                null
            } else {
                Reader(session, raf, covered)
            }
        } catch (_: Throwable) {
            try {
                raf?.close()
            } catch (_: Throwable) {
            }
            null
        }
    }

    class Reader internal constructor(
        private val session: Session,
        private val raf: RandomAccessFile,
        /** How many chunks this file really holds, which is fewer than the track when it stopped early. */
        val coveredChunks: Int
    ) {
        fun read(index: Int, into: ByteArray): Boolean {
            if (index < 0 || index >= coveredChunks) return false
            return try {
                raf.seek(HEADER_BYTES + index.toLong() * session.recordBytes.toLong())
                raf.readFully(into, 0, session.recordBytes)
                true
            } catch (_: Throwable) {
                false
            }
        }

        fun close() {
            try {
                raf.close()
            } catch (_: Throwable) {
            }
        }
    }

    fun delete(session: Session?) {
        if (session == null) return
        try {
            session.file.delete()
        } catch (_: Throwable) {
        }
    }

    /** The model's output for one chunk as mask bytes: what came back over what went in. */
    fun buildChunkMask(
        input: FloatArray,
        output: FloatBuffer,
        dimF: Int,
        dimT: Int,
        halfBins: Int,
        dest: ByteArray
    ) {
        val planeSize = dimF * dimT
        fillChannel(input, output, 0, dimF, dimT, halfBins, dest, 0)
        fillChannel(input, output, 2 * planeSize, dimF, dimT, halfBins, dest, halfBins * dimT)
    }

    private fun fillChannel(
        input: FloatArray,
        output: FloatBuffer,
        base: Int,
        dimF: Int,
        dimT: Int,
        halfBins: Int,
        dest: ByteArray,
        destBase: Int
    ) {
        val planeSize = dimF * dimT
        for (t in 0 until dimT) {
            for (b in 0 until halfBins) {
                val f0 = b * 2
                val fLast = if (f0 + 1 < dimF) f0 + 1 else f0
                var inEnergy = 0f
                var outEnergy = 0f
                var f = f0
                while (f <= fLast) {
                    val idx = f * dimT + t
                    val ir = input[base + idx]
                    val ii = input[base + planeSize + idx]
                    val or = output.get(base + idx)
                    val oi = output.get(base + planeSize + idx)
                    inEnergy += ir * ir + ii * ii
                    outEnergy += or * or + oi * oi
                    f++
                }
                var m = sqrt(outEnergy / (inEnergy + EPS))
                if (!(m > 0f)) m = 0f
                if (m > 1f) m = 1f
                dest[destBase + b * dimT + t] = (m * 255f).roundToInt().toByte()
            }
        }
    }

    /** One gain per stored byte, so a whole chunk costs a lookup and not a power per bin. */
    fun gainTable(power: Float): FloatArray =
        FloatArray(256) { i -> (i / 255f).toDouble().pow(power.toDouble()).toFloat() }

    /**
     * The same table for a model whose first file is the instrumental: the vocal's share of a bin
     * is one minus what the model kept, and sharpening that is the same curve as before.
     */
    fun complementGainTable(power: Float): FloatArray =
        FloatArray(256) { i -> (1f - i / 255f).toDouble().pow(power.toDouble()).toFloat() }

    /**
     * Writes the mask-applied spectrum into [dest], the four planes the model's output uses, and
     * returns the share of the vocal's energy still there, so the caller can say what moved.
     */
    fun applyMask(
        input: FloatArray,
        mask: ByteArray,
        dimF: Int,
        dimT: Int,
        halfBins: Int,
        gains: FloatArray,
        reference: FloatArray,
        dest: FloatBuffer
    ): Double {
        val planeSize = dimF * dimT
        var kept = 0.0
        var before = 0.0
        for (channel in 0 until 2) {
            val base = channel * 2 * planeSize
            val maskBase = channel * halfBins * dimT
            for (f in 0 until dimF) {
                val band = (f / 2) * dimT
                for (t in 0 until dimT) {
                    val idx = f * dimT + t
                    val byte = mask[maskBase + band + t].toInt() and 0xFF
                    val g = gains[byte]
                    val ir = input[base + idx]
                    val ii = input[base + planeSize + idx]
                    dest.put(base + idx, ir * g)
                    dest.put(base + planeSize + idx, ii * g)
                    val r = reference[byte]
                    val power = ir * ir + ii * ii
                    kept += power.toDouble() * g.toDouble() * g.toDouble()
                    before += power.toDouble() * r.toDouble() * r.toDouble()
                }
            }
        }
        return if (before <= 1e-12) 1.0 else (kept / before).coerceIn(0.0, 4.0)
    }
}

/**
 * The steps the Music in vocals buttons walk. Zero is the vocal exactly as the model made it, so a
 * user who never touches the control hears what he hears today.
 */
object MaskSteps {

    const val MAX_LESS = 4
    const val MAX_MORE = 5

    /** From this step the vocal itself starts to thin, and the user hears why, once. */
    const val THIN_FROM = 2

    fun clamp(level: Int): Int = level.coerceIn(-MAX_MORE, MAX_LESS)

    fun powerOf(level: Int): Float = 2.0.pow(clamp(level) * 0.5).toFloat()

    /** The one sentence said when a step is taken. Never an exponent. */
    fun spoken(level: Int): String {
        val safe = clamp(level)
        return when {
            safe == 0 -> "Music in vocals off. The vocal is exactly as the model made it."
            safe > 0 -> "Less music in vocals, step " + safe + " of " + MAX_LESS + "."
            else -> "More music in vocals, step " + (-safe) + " of " + MAX_MORE +
                ". More of the instrumental stays with the vocal."
        }
    }

    /** The same value as a short line under the buttons. */
    fun label(level: Int): String {
        val safe = clamp(level)
        return when {
            safe == 0 -> "Off. The vocal is as the model made it."
            safe > 0 -> "Less music, step " + safe + " of " + MAX_LESS + "."
            else -> "More music, step " + (-safe) + " of " + MAX_MORE + "."
        }
    }

    /** What the measured share means, as a sentence and not as a number of decibels. */
    fun movedSentence(keptFraction: Double): String {
        val delta = (1.0 - keptFraction) * 100.0
        return when {
            delta >= 1.0 -> "About " + delta.roundToInt() +
                " percent of what was in the vocal is in the instrumental now."
            delta <= -1.0 -> "About " + (-delta).roundToInt() + " percent more is in the vocal now."
            else -> "Almost nothing moved."
        }
    }

    /**
     * Said once, the first time the user goes past the point where the vocal starts to thin. The
     * second sentence is the row's own truth, not a hedge: on a model whose first file is the
     * instrumental the vocal is the leftover, so it thins sooner.
     */
    fun thinWarning(vocalFirst: Boolean): String {
        val first = "From here the vocal itself starts to thin. Where the vocal and the music sit " +
            "on the same frequency at the same moment, nothing can pull them apart."
        return if (vocalFirst) {
            first + " So the vocal loses a little body."
        } else {
            first + " On this model it thins sooner, because this model builds the vocal as the " +
                "leftover after the instrumental, so wherever it left music in the vocal, the vocal " +
                "goes thin there first."
        }
    }
}
