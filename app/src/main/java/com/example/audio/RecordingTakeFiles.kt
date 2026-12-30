package com.example.audio

import android.content.Context
import android.os.StatFs
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * One take that is written to a file on the phone while it records, so the sound is already on
 * disk before the take ends. A crash, a killed app or a full battery cannot take it away, and a
 * long take no longer has to fit in memory while it is being recorded.
 */
class RecordingTakeFile internal constructor(
    val audioFile: File,
    val journalFile: File,
    val sampleRateHz: Int,
    val channelCount: Int,
    val startedAtMs: Long
) {
    private var stream: FileOutputStream? = null
    private val lock = Any()
    private var bytesWritten: Long = 0L

    internal fun open(): Boolean {
        return try {
            audioFile.parentFile?.mkdirs()
            val out = FileOutputStream(audioFile, false)
            out.write(RecordingTakeStore.wavHeader(sampleRateHz, channelCount, 0L))
            out.flush()
            synchronized(lock) { stream = out }
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun append(buffer: ByteArray, length: Int): Long {
        if (length <= 0) return bytesSoFar()
        synchronized(lock) {
            val out = stream ?: return bytesWritten
            return try {
                out.write(buffer, 0, length)
                bytesWritten += length.toLong()
                bytesWritten
            } catch (_: Throwable) {
                bytesWritten
            }
        }
    }

    fun bytesSoFar(): Long = synchronized(lock) { bytesWritten }

    fun durationMs(): Long {
        val frameBytes = (channelCount.coerceIn(1, 2) * 2).toLong()
        val frames = bytesSoFar() / frameBytes
        val sr = sampleRateHz.coerceAtLeast(8000).toLong()
        return (frames * 1000L) / sr
    }

    /** Flushes the sound and writes down what the take is, so a killed app leaves a usable file. */
    fun flushToDisk(peakSample: Int, markersMs: List<Long>) {
        synchronized(lock) {
            try { stream?.flush() } catch (_: Throwable) {}
        }
        RecordingTakeStore.writeJournal(
            journalFile = journalFile,
            audioFileName = audioFile.name,
            sampleRateHz = sampleRateHz,
            channelCount = channelCount,
            startedAtMs = startedAtMs,
            bytes = bytesSoFar(),
            peakSample = peakSample,
            markersMs = markersMs
        )
    }

    /** Closes the file, writes the real sizes into its header and takes the journal away. */
    fun finish(): File? {
        val out = synchronized(lock) {
            val open = stream
            stream = null
            open
        }
        try { out?.flush() } catch (_: Throwable) {}
        try { out?.close() } catch (_: Throwable) {}
        val written = bytesSoFar()
        if (written <= 0L) {
            abandon()
            return null
        }
        val ok = RecordingTakeStore.writeHeaderIntoFile(audioFile, sampleRateHz, channelCount, written)
        if (!ok) return null
        try { journalFile.delete() } catch (_: Throwable) {}
        return audioFile
    }

    fun abandon() {
        val out = synchronized(lock) {
            val open = stream
            stream = null
            open
        }
        try { out?.close() } catch (_: Throwable) {}
        try { audioFile.delete() } catch (_: Throwable) {}
        try { journalFile.delete() } catch (_: Throwable) {}
    }
}

/** A take that was being written when the app stopped, found again on the next visit. */
data class PendingTake(
    val audioFile: File,
    val journalFile: File,
    val sampleRateHz: Int,
    val channelCount: Int,
    val startedAtMs: Long,
    val durationMs: Long,
    val peakSample: Int,
    val markersMs: List<Long>
) {
    /** True when the take is too long to hold in memory, so it is kept as a file instead. */
    val isLong: Boolean get() = durationMs > StreamingAudioFile.THRESHOLD_MS
}

/** How much recording the phone has room for at the settings in use. */
data class RecordingCapacity(
    val minutes: Int,
    val freeStorageBytes: Long,
    val freeMemoryBytes: Long,
    val sampleRateHz: Int,
    val channelCount: Int,
    val limitedByMemory: Boolean
)

/** One microphone he can pick, and whether the phone can see it right now. */
data class RecordingMicOption(
    val key: String,
    val label: String,
    val available: Boolean
)

object RecordingTakeStore {

    const val MIC_BUILTIN = "builtin"
    const val MIC_WIRED = "wired"
    const val MIC_BLUETOOTH = "bluetooth"

    private const val DIR_NAME = "recording_takes"
    private const val HEADER_BYTES = 44L

    fun directory(context: Context): File {
        val dir = File(context.filesDir, DIR_NAME)
        try { dir.mkdirs() } catch (_: Throwable) {}
        return dir
    }

    fun startTake(context: Context, sampleRateHz: Int, channelCount: Int): RecordingTakeFile? {
        return try {
            val stamp = System.currentTimeMillis()
            val dir = directory(context)
            val take = RecordingTakeFile(
                audioFile = File(dir, "take_$stamp.wav"),
                journalFile = File(dir, "take_$stamp.json"),
                sampleRateHz = sampleRateHz.coerceAtLeast(8000),
                channelCount = channelCount.coerceIn(1, 2),
                startedAtMs = stamp
            )
            if (!take.open()) {
                take.abandon()
                null
            } else {
                take.flushToDisk(0, emptyList())
                take
            }
        } catch (_: Throwable) {
            null
        }
    }

    /** The newest take that was still being written when the app last stopped, if there is one. */
    fun pendingTake(context: Context): PendingTake? {
        val dir = try { directory(context) } catch (_: Throwable) { return null }
        val journals = try {
            dir.listFiles { file -> file.isFile && file.name.endsWith(".json") }
        } catch (_: Throwable) {
            null
        } ?: return null
        var newest: PendingTake? = null
        for (journal in journals) {
            val take = readJournal(journal) ?: continue
            val best = newest
            if (best == null || take.startedAtMs > best.startedAtMs) newest = take
        }
        return newest
    }

    private fun readJournal(journalFile: File): PendingTake? {
        return try {
            val root = JSONObject(journalFile.readText())
            if (root.optString("state") != "recording") return null
            val audioFile = File(journalFile.parentFile, root.optString("audio"))
            if (!audioFile.exists() || audioFile.length() <= HEADER_BYTES) return null
            val sampleRateHz = root.optInt("sampleRate", StudioAudioProcessor.SAMPLE_RATE).coerceAtLeast(8000)
            val channelCount = root.optInt("channels", 1).coerceIn(1, 2)
            val startedAtMs = root.optLong("startedAtMs", journalFile.lastModified())
            val bytes = root.optLong("bytes", audioFile.length() - HEADER_BYTES).coerceAtLeast(0L)
            val frameBytes = (channelCount * 2).toLong()
            val durationMs = if (frameBytes > 0L) (bytes / frameBytes) * 1000L / sampleRateHz else 0L
            val markers = mutableListOf<Long>()
            val markersJson = root.optJSONArray("markers")
            if (markersJson != null) {
                for (index in 0 until markersJson.length()) {
                    markers.add(markersJson.optLong(index))
                }
            }
            PendingTake(
                audioFile = audioFile,
                journalFile = journalFile,
                sampleRateHz = sampleRateHz,
                channelCount = channelCount,
                startedAtMs = startedAtMs,
                durationMs = durationMs,
                peakSample = root.optInt("peak", 0),
                markersMs = markers
            )
        } catch (_: Throwable) {
            null
        }
    }

    internal fun writeJournal(
        journalFile: File,
        audioFileName: String,
        sampleRateHz: Int,
        channelCount: Int,
        startedAtMs: Long,
        bytes: Long,
        peakSample: Int,
        markersMs: List<Long>
    ) {
        try {
            val root = JSONObject()
            root.put("state", "recording")
            root.put("audio", audioFileName)
            root.put("sampleRate", sampleRateHz)
            root.put("channels", channelCount)
            root.put("startedAtMs", startedAtMs)
            root.put("bytes", bytes)
            root.put("peak", peakSample)
            val markers = JSONArray()
            for (mark in markersMs) markers.put(mark)
            root.put("markers", markers)
            val text = root.toString()
            val temp = File(journalFile.parentFile, journalFile.name + ".tmp")
            temp.writeText(text)
            if (!temp.renameTo(journalFile)) {
                journalFile.writeText(text)
                try { temp.delete() } catch (_: Throwable) {}
            }
        } catch (_: Throwable) {
        }
    }

    fun wavHeader(sampleRateHz: Int, channelCount: Int, dataBytes: Long): ByteArray {
        val sampleRate = sampleRateHz.coerceAtLeast(8000)
        val channels = channelCount.coerceIn(1, 2)
        val bitsPerSample = 16
        val blockAlign = channels * bitsPerSample / 8
        val byteRate = sampleRate * blockAlign
        val buffer = ByteBuffer.allocate(HEADER_BYTES.toInt()).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put("RIFF".toByteArray(Charsets.US_ASCII))
        buffer.putInt((36L + dataBytes).toInt())
        buffer.put("WAVE".toByteArray(Charsets.US_ASCII))
        buffer.put("fmt ".toByteArray(Charsets.US_ASCII))
        buffer.putInt(16)
        buffer.putShort(1.toShort())
        buffer.putShort(channels.toShort())
        buffer.putInt(sampleRate)
        buffer.putInt(byteRate)
        buffer.putShort(blockAlign.toShort())
        buffer.putShort(bitsPerSample.toShort())
        buffer.put("data".toByteArray(Charsets.US_ASCII))
        buffer.putInt(dataBytes.toInt())
        return buffer.array()
    }

    fun writeHeaderIntoFile(file: File, sampleRateHz: Int, channelCount: Int, dataBytes: Long): Boolean {
        return try {
            RandomAccessFile(file, "rw").use { handle ->
                handle.seek(0L)
                handle.write(wavHeader(sampleRateHz, channelCount, dataBytes))
            }
            true
        } catch (_: Throwable) {
            false
        }
    }

    /** Reads a found take back as sound, at the rate the editor works in. */
    fun readTakePcm(take: PendingTake, targetSampleRateHz: Int = StudioAudioProcessor.SAMPLE_RATE): ShortArray? {
        return try {
            val length = take.audioFile.length()
            if (length <= HEADER_BYTES) return null
            val dataBytes = (length - HEADER_BYTES).toInt()
            val bytes = ByteArray(dataBytes)
            RandomAccessFile(take.audioFile, "r").use { handle ->
                handle.seek(HEADER_BYTES)
                handle.readFully(bytes)
            }
            val count = bytes.size / 2
            if (count <= 0) return null
            val samples = ShortArray(count)
            ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(samples)
            if (take.sampleRateHz == targetSampleRateHz) {
                samples
            } else {
                AudioRecorderManager.resampleLinear(samples, take.sampleRateHz, targetSampleRateHz)
            }
        } catch (_: Throwable) {
            null
        }
    }

    /** Writes the header the file was missing and hands the sound over to the exports folder. */
    fun saveTakeToExports(context: Context, take: PendingTake): File? {
        return try {
            val dataBytes = (take.audioFile.length() - HEADER_BYTES).coerceAtLeast(0L)
            writeHeaderIntoFile(take.audioFile, take.sampleRateHz, take.channelCount, dataBytes)
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(take.startedAtMs))
            val saved = com.example.storage.StorageExportManager.saveAudioFile(
                context = context,
                sourceFile = take.audioFile,
                targetFileName = "Recording_$stamp.wav",
                titleTag = "Recording $stamp"
            )
            deleteTake(take)
            saved
        } catch (_: Throwable) {
            null
        }
    }

    /** Writes a take that outgrew memory into the exports folder, under its own name. */
    fun saveFinishedTakeToExports(context: Context, audioFile: File, sampleRateHz: Int, channelCount: Int): File? {
        return try {
            val dataBytes = (audioFile.length() - HEADER_BYTES).coerceAtLeast(0L)
            writeHeaderIntoFile(audioFile, sampleRateHz, channelCount, dataBytes)
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val saved = com.example.storage.StorageExportManager.saveAudioFile(
                context = context,
                sourceFile = audioFile,
                targetFileName = "Recording_$stamp.wav",
                titleTag = "Recording $stamp"
            )
            try { audioFile.delete() } catch (_: Throwable) {}
            saved
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Throws a take away because he said so, keeping it in the bin first, so a wrong discard can be undone.
     * Returns true when the sound is safely in the bin.
     */
    fun discardTake(context: Context, take: PendingTake): Boolean {
        val name = "Recording of ${SimpleDateFormat("d MMM, HH:mm", Locale.US).format(Date(take.startedAtMs))}"
        val binned = try {
            com.example.data.StudioBin.binRecording(context, take.audioFile, take.journalFile, name)
        } catch (_: Throwable) {
            false
        }
        if (!binned) return false
        // The bin now holds both files, so the working copies are only removed when they are still there.
        try { if (take.audioFile.exists()) take.audioFile.delete() } catch (_: Throwable) {}
        try { if (take.journalFile.exists()) take.journalFile.delete() } catch (_: Throwable) {}
        return true
    }

    /** Removes a found take once its sound has been taken into the editor. */
    fun deleteTake(take: PendingTake) {
        try { take.audioFile.delete() } catch (_: Throwable) {}
        try { take.journalFile.delete() } catch (_: Throwable) {}
    }

    /**
     * How long he can record at these settings, from the storage and the memory the phone has free.
     * The smaller of the two wins: the sound is written to storage while it records, and the app
     * still has to hold the finished take in memory to edit it.
     */
    fun estimateCapacity(context: Context, sampleRateHz: Int, channelCount: Int): RecordingCapacity {
        val sampleRate = sampleRateHz.coerceAtLeast(8000)
        val channels = channelCount.coerceIn(1, 2)
        val bytesPerSecond = sampleRate.toLong() * channels.toLong() * 2L
        val freeStorage = try {
            StatFs(context.filesDir.absolutePath).availableBytes
        } catch (_: Throwable) {
            0L
        }
        val freeMemory = try {
            val runtime = Runtime.getRuntime()
            (runtime.maxMemory() - (runtime.totalMemory() - runtime.freeMemory())).coerceAtLeast(0L)
        } catch (_: Throwable) {
            0L
        }
        val usableStorage = (freeStorage * 9L) / 10L
        val usableMemory = (freeMemory * 8L) / 10L
        val storageMinutes = if (bytesPerSecond > 0L) (usableStorage / bytesPerSecond / 60L).toInt() else 0
        val memoryMinutes = if (bytesPerSecond > 0L) (usableMemory / bytesPerSecond / 60L).toInt() else 0
        return RecordingCapacity(
            minutes = minOf(storageMinutes, memoryMinutes).coerceAtLeast(0),
            freeStorageBytes = freeStorage,
            freeMemoryBytes = freeMemory,
            sampleRateHz = sampleRate,
            channelCount = channels,
            limitedByMemory = memoryMinutes <= storageMinutes
        )
    }
}
