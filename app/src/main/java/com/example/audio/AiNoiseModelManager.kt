package com.example.audio

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** What the app knows about the AI Noise Reduction model on this phone. */
sealed interface AiNoiseModelState {
    data object NotDownloaded : AiNoiseModelState
    data class Downloading(val progress: Float) : AiNoiseModelState
    data object Verifying : AiNoiseModelState
    data class Ready(val onnxFile: File) : AiNoiseModelState
    data object NotPublishedYet : AiNoiseModelState
    data class Failed(val reason: String) : AiNoiseModelState
}

/**
 * The AI Noise Reduction model: downloaded once, checked against a pinned byte count and SHA-256,
 * and deletable so the space comes back. Nothing here is a permanent failure: every state is read
 * back from the disk, so a download that failed today is simply offered again later.
 */
object AiNoiseModelManager {

    const val RELEASE_TAG = "models-mossformer2-se-48k-int8"
    const val ASSET_NAME = "mossformer2_se_48k_int8.onnx"
    const val MODEL_URL =
        "https://github.com/pv920840-cell/Accessible-studio/releases/download/" +
            RELEASE_TAG + "/" + ASSET_NAME

    const val MODEL_BYTES = 76637140L
    const val MODEL_SHA256 = "f80eb9800c33b87d4ffe4f9bf7c534e801937926e4bb0aa0f44922edfc2edffa"
    const val SIZE_WORDS = "about 77 megabytes"

    private const val DIR_NAME = "ai_models/mossformer2_se_48k"
    private const val FREE_SPACE_MARGIN_BYTES = 64L * 1024L * 1024L
    private const val BUFFER_BYTES = 64 * 1024
    private const val CONNECT_TIMEOUT_MS = 30_000
    private const val READ_TIMEOUT_MS = 60_000

    fun modelFile(context: Context): File = File(File(context.filesDir, DIR_NAME), ASSET_NAME)

    /** Reads the disk. Never trusts a remembered state. */
    fun getInstalledState(context: Context): AiNoiseModelState {
        val file = modelFile(context)
        if (!file.isFile || file.length() <= 0L) return AiNoiseModelState.NotDownloaded
        if (file.length() != MODEL_BYTES) return AiNoiseModelState.NotDownloaded
        return AiNoiseModelState.Ready(file)
    }

    fun isReady(context: Context): Boolean = getInstalledState(context) is AiNoiseModelState.Ready

    fun deleteModel(context: Context): Boolean = File(context.filesDir, DIR_NAME).deleteRecursively()

    /**
     * Downloads the model. Every failure comes back as a state with plain words in it, and nothing
     * is left half written: the download lands in a part file and is only renamed once the byte
     * count and the hash both match.
     */
    suspend fun downloadModel(
        context: Context,
        onProgress: (Float) -> Unit = {}
    ): AiNoiseModelState = withContext(Dispatchers.IO) {
        val target = modelFile(context)
        if (target.isFile && target.length() == MODEL_BYTES) return@withContext AiNoiseModelState.Ready(target)
        target.parentFile?.mkdirs()
        val part = File(target.parentFile, ASSET_NAME + ".part")
        if (part.exists()) part.delete()

        val free = context.filesDir.usableSpace
        val needed = MODEL_BYTES + FREE_SPACE_MARGIN_BYTES
        if (free in 1 until needed) {
            return@withContext AiNoiseModelState.Failed(
                "Not enough storage. Free at least " + ((needed - free) / (1024L * 1024L)) +
                    " megabytes, then tap Download again."
            )
        }

        var connection: HttpURLConnection? = null
        try {
            connection = (URL(MODEL_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
                requestMethod = "GET"
            }
            val code = connection.responseCode
            if (code == 404) return@withContext AiNoiseModelState.NotPublishedYet
            if (code != HttpURLConnection.HTTP_OK) {
                return@withContext AiNoiseModelState.Failed(
                    "The download could not start. The server answered " + code +
                        ". Try again in a few minutes."
                )
            }
            val total = connection.contentLengthLong
            var written = 0L
            connection.inputStream.use { input ->
                part.outputStream().use { output ->
                    val buffer = ByteArray(BUFFER_BYTES)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        written += read
                        if (total > 0L) onProgress((written.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                    }
                    output.flush()
                }
            }
            if (part.length() != MODEL_BYTES) {
                part.delete()
                return@withContext AiNoiseModelState.Failed(
                    "The download was not the right size, so it was thrown away. Tap Download to try again."
                )
            }
            onProgress(1f)
            if (!sha256(part).equals(MODEL_SHA256, ignoreCase = true)) {
                part.delete()
                return@withContext AiNoiseModelState.Failed(
                    "The download did not match its fingerprint, so it was thrown away. Tap Download to try again."
                )
            }
            if (target.exists()) target.delete()
            if (!part.renameTo(target)) {
                part.delete()
                return@withContext AiNoiseModelState.Failed(
                    "The model could not be put in place. Tap Download to try again."
                )
            }
            AiNoiseModelState.Ready(target)
        } catch (t: Throwable) {
            part.delete()
            AiNoiseModelState.Failed(
                "The download stopped before it finished. Check the connection and tap Download again."
            )
        } finally {
            connection?.disconnect()
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(BUFFER_BYTES)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        val out = StringBuilder(64)
        for (b in digest.digest()) out.append("%02x".format(b))
        return out.toString()
    }
}
