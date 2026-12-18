package com.example.audio

import android.app.ActivityManager
import android.content.Context
import android.os.SystemClock
import com.example.video.SubtitleCue
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineNemoEncDecCtcModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.math.roundToLong

/** The optional IndicConformer Hindi trial. Only model data is downloaded; video audio stays local. */
internal object SherpaHindiCaptions {
    const val DOWNLOAD_BYTES = 140_519_161L
    private const val SAMPLE_RATE = 16_000
    private const val REVISION = "7c3806fe01eb9b50784f09fe22cfeabf642c218e"
    private const val MODEL_DIR = "sherpa_hindi_indicconformer_v1"
    private const val BASE = "https://huggingface.co/ngiftsun/indicconformer-hi-int8-sherpa/resolve/$REVISION/"
    private const val SOURCE_CREDIT = "AI4Bharat IndicConformer Hindi, via trysem and ngiftsun; CC BY 4.0."
    private val installLock = Mutex()
    private data class Asset(val name: String, val bytes: Long, val sha256: String)
    private val assets = listOf(
        Asset("model.int8.onnx", 140_451_556L, "fc0c7db7c0e0c11d4ed540dc2cddca03a42fcba3568a0e0607c3631d87fa9f8a"),
        Asset("tokens.txt", 67_605L, "ee60967630213f31951817ac8b402b92ec18cce80718a24a49b388e56672dfb2")
    )
    private fun directory(context: Context) = File(context.filesDir, MODEL_DIR)

    fun isReady(context: Context): Boolean {
        val dir = directory(context)
        return File(dir, "source.txt").isFile && assets.all { File(dir, it.name).length() == it.bytes }
    }

    suspend fun removeDownloadedPack(context: Context) = withContext(Dispatchers.IO) {
        installLock.withLock {
            val dir = directory(context)
            check(!dir.exists() || dir.deleteRecursively()) { "The downloaded Hindi pack could not be removed." }
        }
    }

    suspend fun download(context: Context, progress: (Int) -> Unit) = withContext(Dispatchers.IO) {
        installLock.withLock {
            if (isReady(context)) return@withLock
            val available = context.filesDir.usableSpace
            check(available == 0L || available >= DOWNLOAD_BYTES + 25_000_000L) {
                "Not enough storage. Free at least 166 MB before downloading the Hindi caption model."
            }
            val dir = File.createTempFile("sherpa-hindi-", null, context.filesDir).also { check(it.delete() && it.mkdir()) }
            val budgetEnd = SystemClock.elapsedRealtime() + 10 * 60_000L
            var finished = 0L
            var lastProgress = -5
            try {
                for (asset in assets) {
                    val data = File(dir, asset.name)
                    val digest = MessageDigest.getInstance("SHA-256")
                    val conn = URL(BASE + asset.name).openConnection() as HttpURLConnection
                    var read = 0L
                    try {
                        conn.connectTimeout = 15_000
                        conn.readTimeout = 15_000
                        conn.instanceFollowRedirects = true
                        check(conn.responseCode == HttpURLConnection.HTTP_OK && conn.url.protocol == "https") {
                            "The offline Hindi model could not be downloaded. Try again later."
                        }
                        conn.inputStream.use { input ->
                            data.outputStream().buffered().use { output ->
                                val buffer = ByteArray(64 * 1024)
                                while (true) {
                                    currentCoroutineContext().ensureActive()
                                    check(SystemClock.elapsedRealtime() < budgetEnd) { "The Hindi model download took too long. Try again on a faster connection." }
                                    val count = input.read(buffer)
                                    if (count < 0) break
                                    read += count
                                    check(read <= asset.bytes) { "An unexpected Hindi model file was received." }
                                    digest.update(buffer, 0, count)
                                    output.write(buffer, 0, count)
                                    val value = ((finished + read) * 100 / DOWNLOAD_BYTES).toInt().coerceAtMost(99)
                                    if (value >= lastProgress + 5) {
                                        progress(value)
                                        lastProgress = value
                                    }
                                }
                            }
                        }
                    } finally {
                        conn.disconnect()
                    }
                    val hash = digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
                    check(read == asset.bytes && hash == asset.sha256) { "The Hindi model did not pass verification and was not installed." }
                    finished += asset.bytes
                }
                File(dir, "source.txt").writeText("$SOURCE_CREDIT\n$BASE\nhttps://creativecommons.org/licenses/by/4.0/")
                currentCoroutineContext().ensureActive()
                val dest = directory(context)
                if (dest.exists()) check(dest.deleteRecursively()) { "Could not replace an incomplete Hindi model download." }
                check(dir.renameTo(dest)) { "Could not install the offline Hindi model." }
                progress(100)
            } finally {
                // Only delete the download's own staging directory, never any other model.
                dir.deleteRecursively()
            }
        }
    }

    /** The desktop trial needed about 520 MiB over baseline. Keep a conservative buffer on phones. */
    private fun checkMemory(context: Context) {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            ?: error("The phone could not report enough memory information to start the Hindi trial safely.")
        val info = ActivityManager.MemoryInfo()
        manager.getMemoryInfo(info)
        check(!info.lowMemory && info.availMem >= 850L * 1024L * 1024L) {
            "The phone is short on memory for the Hindi caption trial. Close some other apps and try again."
        }
    }

    suspend fun transcribe(context: Context, pcm: ShortArray, update: (Int) -> Unit): List<SubtitleCue> =
        withContext(Dispatchers.Default) {
            check(isReady(context)) { "Download the optional offline Hindi caption model before trying it." }
            checkMemory(context)
            check(pcm.isNotEmpty()) { "The video has no audio to caption." }
            val started = SystemClock.elapsedRealtime()
            val dir = directory(context)
            CaptionEngine.writeHeartbeat(context, "loading sherpa-onnx IndicConformer, language hi-IN")
            val recognizer = OfflineRecognizer(config = OfflineRecognizerConfig(
                featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = 80),
                modelConfig = OfflineModelConfig(
                    nemo = OfflineNemoEncDecCtcModelConfig(model = File(dir, assets[0].name).absolutePath),
                    tokens = File(dir, assets[1].name).absolutePath,
                    numThreads = 2,
                    provider = "cpu"
                )
            ))
            val output = mutableListOf<SubtitleCue>()
            try {
                var from = 0
                while (from < pcm.size) {
                    currentCoroutineContext().ensureActive()
                    check(SystemClock.elapsedRealtime() - started < 10 * 60_000L) { "The Hindi caption trial took longer than ten minutes and was stopped." }
                    val to = quietBoundary(pcm, from)
                    if ((from until to).any { pcm[it] != 0.toShort() }) {
                        // Give the context a little overlap but keep each word in one source window.
                        val pad = SAMPLE_RATE * 300 / 1000
                        val begin = (from - pad).coerceAtLeast(0)
                        val end = (to + pad).coerceAtMost(pcm.size)
                        val audio = FloatArray(end - begin) { pcm[begin + it] / 32768f }
                        CaptionEngine.writeHeartbeat(context, "sherpa-onnx Hindi decoding, ${from / SAMPLE_RATE} seconds into the video")
                        val stream = recognizer.createStream()
                        try {
                            stream.acceptWaveform(audio, SAMPLE_RATE)
                            recognizer.decode(stream)
                            currentCoroutineContext().ensureActive()
                            val found = recognizer.getResult(stream)
                            if (found.text.isNotBlank()) {
                                check(found.tokens.size == found.timestamps.size && found.timestamps.isNotEmpty()) {
                                    "The Hindi model did not return timing information. No untimed captions were added."
                                }
                                val clipStart = sampleTime(begin)
                                val kept = tokenWords(found.tokens, found.timestamps, clipStart, sampleTime(end))
                                    .filter { word -> word.startMs in sampleTime(from) until sampleTime(to) }
                                output.addAll(lineCues(kept, sampleTime(to)))
                            }
                        } finally {
                            stream.release()
                        }
                    }
                    from = to
                    update((from * 100L / pcm.size).toInt())
                }
            } finally {
                recognizer.release()
            }
            output
        }

    private fun quietBoundary(pcm: ShortArray, start: Int): Int {
        val max = (start.toLong() + 12 * SAMPLE_RATE).coerceAtMost(pcm.size.toLong()).toInt()
        if (max == pcm.size) return max
        val window = SAMPLE_RATE / 25
        var best = max
        var bestPower = Long.MAX_VALUE
        for (cut in (start + 8 * SAMPLE_RATE)..max step window) {
            var power = 0L
            for (i in (cut - window) until cut) {
                val value = pcm[i].toLong()
                power += value * value
            }
            if (power <= bestPower) {
                bestPower = power
                best = cut
            }
        }
        return best
    }

    private fun sampleTime(index: Int) = index * 1000L / SAMPLE_RATE
    private data class Word(val value: String, val startMs: Long, val endMs: Long)

    /** CTC gives the observed start of each text piece. Word ends are estimates. */
    private fun tokenWords(tokens: Array<String>, times: FloatArray, offset: Long, limit: Long): List<Word> {
        val words = mutableListOf<Word>()
        val text = StringBuilder()
        var start = 0L
        var last = 0L
        fun flush(next: Long) {
            val word = text.toString().trim()
            if (word.isNotEmpty()) {
                val end = minOf(next, last + 150L, limit).coerceAtLeast(start)
                if (end > start) words.add(Word(word, start, end))
            }
            text.clear()
        }
        for ((index, raw) in tokens.withIndex()) {
            if (!times[index].isFinite()) continue
            val at = (offset + (times[index] * 1000).roundToLong()).coerceIn(offset, limit)
            val token = raw.replace('▁', ' ')
            if (token.firstOrNull()?.isWhitespace() == true) flush(at)
            val wordPart = token.trim()
            if (wordPart.isEmpty()) continue
            if (text.isEmpty()) start = at
            text.append(wordPart)
            last = at
        }
        flush(limit)
        return words
    }

    private fun lineCues(words: List<Word>, limit: Long): List<SubtitleCue> {
        val result = mutableListOf<SubtitleCue>()
        val line = mutableListOf<Word>()
        var chars = 0
        fun flush(next: Long) {
            if (line.isEmpty()) return
            val start = line.first().startMs
            val end = minOf(next, limit, maxOf(line.last().endMs, start + 450L))
            if (end > start) result.add(SubtitleCue(start, end, line.joinToString(" ") { it.value }))
            line.clear()
            chars = 0
        }
        for (word in words) {
            if (line.isNotEmpty() && (chars + word.value.length > 43 || word.startMs - line.last().endMs > 450L || word.endMs - line.first().startMs > 4500L)) {
                flush(word.startMs)
            }
            line.add(word)
            chars += word.value.length + 1
        }
        flush(limit)
        return result
    }
}
