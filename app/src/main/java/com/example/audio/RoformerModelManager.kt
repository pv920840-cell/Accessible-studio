package com.example.audio

import android.content.Context
import android.os.StatFs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

data class AiStemModelFileSpec(
    val relativePath: String,
    val downloadUrl: String,
    val sizeBytes: Long
) {
    val fileName: String
        get() = relativePath.substringAfterLast('/')
}

data class AiStemRemoteCatalog(
    val repoId: String,
    val sourceRepoUrl: String,
    val files: List<AiStemModelFileSpec>,
    val totalSizeBytes: Long
)

sealed interface AiStemModelState {
    data class NotDownloaded(
        val estimatedSizeBytes: Long = DEFAULT_ESTIMATED_MODEL_BYTES
    ) : AiStemModelState

    data object Checking : AiStemModelState

    data class Downloading(
        val downloadedBytes: Long,
        val totalBytes: Long,
        val currentFileName: String,
        val currentFileIndex: Int,
        val totalFiles: Int,
        val progress: Float
    ) : AiStemModelState

    data class Ready(
        val modelDir: File,
        val onnxFile: File,
        val totalSizeBytes: Long,
        val repoId: String
    ) : AiStemModelState

    data class Error(
        val message: String
    ) : AiStemModelState

    companion object {
        const val DEFAULT_ESTIMATED_MODEL_BYTES = 241_630_603L
    }
}

/**
 * Manages discovery, streaming download, disk verification, and deletion of the
 * Mel-Band RoFormer Duality Kara2 Student ONNX stem separation model from Hugging Face.
 *
 * The upstream PyTorch repository (musetric/mel-band-roformer-duality-kara2-student) is
 * converted into ONNX weights in companion Hugging Face repositories so it can run offline
 * via ONNX Runtime on Android without downloading executable code.
 */
object RoformerModelManager {

    const val SOURCE_PYTORCH_REPO = "musetric/mel-band-roformer-duality-kara2-student"

    val ONNX_REPO_CANDIDATES = listOf(
        "musetric/mel-band-roformer-duality-kara2-student-onnx",
        "Acapellas/mel-band-roformer-duality-kara2-student-onnx"
    )

    const val GITHUB_REPO_SLUG = "pv920840-cell/Accessible-studio"
    // AI-MODEL-STUDENT-V3
    // The model is musetric's Mel-Band RoFormer Duality and KARA 2 student, Apache-2.0, distilled
    // from UVR MDX-Net KARA 2 and published as ONNX. It is a graph plus a weight shard beside it,
    // which is the shape this manager already downloads and verifies.
    //
    // The single 287 megabyte file this replaced was not ONNX at all: it came from a mirror that
    // stores its own container format, so the runtime refused it with a protobuf error however
    // well the download itself went. It is deleted wherever it is found.
    const val PINNED_MODEL_TAG = "musetric-kara2-student-onnx-v3"
    const val PINNED_MODEL_LABEL = "kara2 student, onnx graph and weights, 231 MB"
    const val PINNED_MODEL_TOTAL_BYTES = 241_630_603L
    const val PINNED_MODEL_BASE_URL =
        "https://huggingface.co/musetric/mel-band-roformer-duality-kara2-student-onnx/resolve/main/"
    const val PINNED_MODEL_SOURCE_URL =
        "https://huggingface.co/musetric/mel-band-roformer-duality-kara2-student-onnx"
    private val PINNED_MODEL_FILES = listOf(
        "duality_kara2_student_core_t1100.onnx" to 6_230_015L,
        "duality_kara2_student_core_t1100.onnx.data" to 235_400_588L
    )
    /** Published SHA-256 for each file, so a short or altered download cannot pass as the model. */
    private val PINNED_MODEL_HASHES = mapOf(
        "duality_kara2_student_core_t1100.onnx" to
            "86a884e0225233a7d77f88e60d9a7e2febdb0d386d19ddc9476fcf51ed858228",
        "duality_kara2_student_core_t1100.onnx.data" to
            "176673d2446d8578976dd1a17ebca5fa0651dd23446967ff44fad5bf22c45d5c"
    )
    /** Files that must not survive on the phone: the container that was never ONNX, and the int8 one. */
    private val OLD_PUBLIC_MODEL_NAMES = listOf(
        "mel_band_roformer_duality_kara2_student",
        "duality_kara2_student_core_t1100_int8w.onnx"
    )
    private val PINNED_MODEL_NAMES = PINNED_MODEL_FILES.map { it.first }.toSet()

    fun isPinnedModelFile(name: String): Boolean = PINNED_MODEL_NAMES.contains(name)

    private const val MODEL_DIR_NAME = "ai_models/roformer_duality_kara2"
    private const val MANIFEST_FILE_NAME = "model_ready.json"
    /** SHA-256 of a file, lowercase hex, used to check the published model files. */
    private fun sha256Hex(file: java.io.File): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(DOWNLOAD_BUFFER_BYTES)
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

    private const val DOWNLOAD_BUFFER_BYTES = 64 * 1024
    private const val PROGRESS_EMIT_INTERVAL_MS = 120L
    private const val CONNECT_TIMEOUT_MS = 20_000
    private const val READ_TIMEOUT_MS = 30_000
    private const val MAX_REDIRECTS = 6
    private const val FREE_SPACE_MARGIN_BYTES = 64L * 1024L * 1024L

    fun getModelDirectory(context: Context): File = File(context.filesDir, MODEL_DIR_NAME)

    private fun removeOldPublicModel(dir: java.io.File) {
        for (name in OLD_PUBLIC_MODEL_NAMES) {
            try {
                val old = java.io.File(dir, name)
                if (old.exists()) old.delete()
                java.io.File(dir, name + ".part").delete()
            } catch (_: Throwable) {
            }
        }
    }

    fun getInstalledState(context: Context): AiStemModelState {
        val dir = getModelDirectory(context)
        // The container file that was never ONNX is deleted as soon as it is seen, so 287 megabytes
        // of unreadable model do not sit on his phone taking up space.
        removeOldPublicModel(dir)
        if (!dir.exists() || !dir.isDirectory) {
            return AiStemModelState.NotDownloaded()
        }

        val manifestFile = File(dir, MANIFEST_FILE_NAME)
        if (manifestFile.isFile) {
            try {
                val json = JSONObject(manifestFile.readText())
                val onnxName = json.optString("onnxFile", "")
                if (onnxName.isNotBlank() && !isPinnedModelFile(onnxName)) {
                    return AiStemModelState.NotDownloaded(PINNED_MODEL_TOTAL_BYTES)
                }
                val repoId = json.optString("repoId", ONNX_REPO_CANDIDATES.first())
                val filesArray = json.optJSONArray("files")
                val onnxFile = if (onnxName.isNotBlank()) File(dir, onnxName) else null
                if (onnxFile != null && onnxFile.isFile && onnxFile.length() > 0L) {
                    var allPresent = true
                    var totalSize = 0L
                    if (filesArray != null) {
                        for (i in 0 until filesArray.length()) {
                            val item = filesArray.optJSONObject(i) ?: continue
                            val name = item.optString("name", "")
                            val expectedSize = item.optLong("sizeBytes", 0L)
                            val f = File(dir, name)
                            if (!f.isFile || f.length() <= 0L || (expectedSize > 0L && f.length() != expectedSize)) {
                                allPresent = false
                                break
                            }
                            totalSize += f.length()
                        }
                    } else {
                        totalSize = dir.listFiles()
                            ?.filter { it.isFile && !it.name.endsWith(".part") && it.name != MANIFEST_FILE_NAME }
                            ?.sumOf { it.length() } ?: onnxFile.length()
                    }
                    if (allPresent) {
                        return AiStemModelState.Ready(
                            modelDir = dir,
                            onnxFile = onnxFile,
                            totalSizeBytes = totalSize.coerceAtLeast(onnxFile.length()),
                            repoId = repoId
                        )
                    }
                }
            } catch (_: Throwable) {
                // Fall through to raw .onnx inspection or NotDownloaded
            }
        }

        // A model whose manifest was lost is still a model. The graph is the file ending in .onnx;
        // only when there is none does the largest pinned file stand in, so the weight shard is
        // never mistaken for the graph.
        val candidates = dir.listFiles()
            ?.filter {
                it.isFile && it.length() > 0L &&
                    (it.name.lowercase(Locale.US).endsWith(".onnx") || isPinnedModelFile(it.name))
            }
            .orEmpty()
        val directOnnx = candidates.firstOrNull { it.name.lowercase(Locale.US).endsWith(".onnx") }
            ?: candidates.maxByOrNull { it.length() }
        if (directOnnx != null) {
            val total = dir.listFiles()
                ?.filter { it.isFile && !it.name.endsWith(".part") && it.name != MANIFEST_FILE_NAME }
                ?.sumOf { it.length() } ?: directOnnx.length()
            return AiStemModelState.Ready(
                modelDir = dir,
                onnxFile = directOnnx,
                totalSizeBytes = total,
                repoId = ONNX_REPO_CANDIDATES.first()
            )
        }

        return AiStemModelState.NotDownloaded()
    }

    fun deleteModel(context: Context): AiStemModelState {
        val dir = getModelDirectory(context)
        if (dir.exists()) {
            dir.deleteRecursively()
        }
        return AiStemModelState.NotDownloaded()
    }

    /**
     * Parses a Hugging Face Hub `/api/models/<repo>/tree/main` JSON array and extracts
     * `.onnx` model graph, `.onnx.data` weight shard(s), and config metadata files.
     */
    fun parseHuggingFaceTreeJson(repoId: String, jsonPayload: String): AiStemRemoteCatalog? {
        val trimmed = jsonPayload.trim()
        if (!trimmed.startsWith("[")) return null
        val array = JSONArray(trimmed)
        val matched = mutableListOf<AiStemModelFileSpec>()

        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val entryType = obj.optString("type", "")
            val path = obj.optString("path", "")
            if (entryType != "file" || path.isBlank()) continue
            val lower = path.lowercase(Locale.US)
            val isRelevant = lower.endsWith(".onnx") ||
                lower.endsWith(".onnx.data") ||
                lower.endsWith(".onnx_data") ||
                lower == "config.yaml" ||
                lower == "config.yml" ||
                lower == "config.json"
            if (!isRelevant) continue

            val lfsObj = obj.optJSONObject("lfs")
            val sizeBytes = when {
                lfsObj != null && lfsObj.optLong("size", 0L) > 0L -> lfsObj.optLong("size", 0L)
                else -> obj.optLong("size", 0L)
            }.coerceAtLeast(0L)

            val encodedPath = path.split("/").joinToString("/") { segment ->
                java.net.URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
            }
            matched.add(
                AiStemModelFileSpec(
                    relativePath = path,
                    downloadUrl = "https://huggingface.co/$repoId/resolve/main/$encodedPath",
                    sizeBytes = sizeBytes
                )
            )
        }

        val hasOnnx = matched.any { it.relativePath.lowercase(Locale.US).endsWith(".onnx") }
        if (!hasOnnx) return null

        val sorted = matched.sortedWith(
            compareByDescending<AiStemModelFileSpec> { it.relativePath.lowercase(Locale.US).endsWith(".onnx") }
                .thenByDescending { it.sizeBytes }
                .thenBy { it.relativePath }
        )

        return AiStemRemoteCatalog(
            repoId = repoId,
            sourceRepoUrl = "https://huggingface.co/$SOURCE_PYTORCH_REPO",
            files = sorted,
            totalSizeBytes = sorted.sumOf { it.sizeBytes }
        )
    }

    suspend fun discoverRemoteModel(
        repoCandidates: List<String> = ONNX_REPO_CANDIDATES
    ): AiStemRemoteCatalog = withContext(Dispatchers.IO) {
        val files = PINNED_MODEL_FILES.map { spec ->
            AiStemModelFileSpec(
                relativePath = spec.first,
                downloadUrl = PINNED_MODEL_BASE_URL + spec.first,
                sizeBytes = spec.second
            )
        }
        AiStemRemoteCatalog(
            repoId = PINNED_MODEL_LABEL,
            sourceRepoUrl = PINNED_MODEL_SOURCE_URL,
            files = files,
            totalSizeBytes = PINNED_MODEL_FILES.sumOf { it.second }
        )
    }

    suspend fun downloadModel(
        context: Context,
        repoCandidates: List<String> = ONNX_REPO_CANDIDATES,
        onStateChanged: (AiStemModelState) -> Unit
    ): AiStemModelState = withContext(Dispatchers.IO) {
        val dir = getModelDirectory(context)
        try {
            onStateChanged(AiStemModelState.Checking)
            val catalog = discoverRemoteModel(repoCandidates)
            currentCoroutineContext().ensureActive()

            if (!dir.exists() && !dir.mkdirs()) {
                throw IOException("Cannot create AI model directory in app storage.")
            }

            // Verify sufficient internal storage before downloading large weights
            val requiredBytes = catalog.totalSizeBytes.coerceAtLeast(AiStemModelState.DEFAULT_ESTIMATED_MODEL_BYTES)
            val availableBytes = queryAvailableBytes(dir)
            if (availableBytes > 0L && availableBytes < requiredBytes + FREE_SPACE_MARGIN_BYTES) {
                val neededMb = (requiredBytes + FREE_SPACE_MARGIN_BYTES) / (1024L * 1024L)
                val availMb = availableBytes / (1024L * 1024L)
                val err = AiStemModelState.Error(
                    "Not enough free storage. Need ~${neededMb} MB, available ${availMb} MB."
                )
                onStateChanged(err)
                return@withContext err
            }

            // Clear stale manifest so interrupted downloads are never marked Ready
            File(dir, MANIFEST_FILE_NAME).delete()

            val totalKnownBytes = catalog.files.sumOf { it.sizeBytes }
            var completedFilesBytes = 0L
            val downloadedFiles = mutableListOf<Pair<File, Long>>()

            catalog.files.forEachIndexed { index, spec ->
                currentCoroutineContext().ensureActive()
                val finalFile = File(dir, spec.fileName)
                val expectedSize = spec.sizeBytes

                // Skip re-download if an exact verified file already exists
                if (finalFile.isFile && finalFile.length() > 0L && (expectedSize <= 0L || finalFile.length() == expectedSize)) {
                    completedFilesBytes += finalFile.length()
                    downloadedFiles.add(finalFile to finalFile.length())
                    val pct = if (totalKnownBytes > 0L) (completedFilesBytes.toFloat() / totalKnownBytes).coerceIn(0f, 1f) else 0f
                    onStateChanged(
                        AiStemModelState.Downloading(
                            downloadedBytes = completedFilesBytes,
                            totalBytes = totalKnownBytes,
                            currentFileName = spec.fileName,
                            currentFileIndex = index + 1,
                            totalFiles = catalog.files.size,
                            progress = pct
                        )
                    )
                    return@forEachIndexed
                }

                val partFile = File(dir, "${spec.fileName}.part")
                downloadSingleFile(
                    urlStr = spec.downloadUrl,
                    partFile = partFile,
                    expectedSize = expectedSize,
                    alreadyDownloadedOffset = completedFilesBytes,
                    overallTotalBytes = totalKnownBytes,
                    fileIndex = index + 1,
                    totalFiles = catalog.files.size,
                    displayName = spec.fileName,
                    onProgress = { state -> onStateChanged(state) }
                )

                if (finalFile.exists()) finalFile.delete()
                if (!partFile.renameTo(finalFile)) {
                    partFile.copyTo(finalFile, overwrite = true)
                    partFile.delete()
                }
                val actualLen = finalFile.length()
                if (actualLen <= 0L || (expectedSize > 0L && actualLen != expectedSize)) {
                    throw IOException("Downloaded file ${spec.fileName} failed size verification.")
                }
                // The published checksum is the only proof that what arrived is the model and not a
                // truncated or substituted file. Size alone cannot tell the difference.
                val expectedHash = PINNED_MODEL_HASHES[spec.fileName]
                if (expectedHash != null && !sha256Hex(finalFile).equals(expectedHash, ignoreCase = true)) {
                    finalFile.delete()
                    throw IOException("Downloaded file ${spec.fileName} did not match its published checksum.")
                }
                completedFilesBytes += actualLen
                downloadedFiles.add(finalFile to actualLen)
            }

            // The pinned model is one self-contained file whose name on the host carries no
            // extension at all (mel_band_roformer_duality_kara2_student, 287,177,416 bytes), so
            // looking only for a name ending in .onnx found nothing after a perfectly good
            // download and told him the graph was missing. A pinned file is a graph file.
            // The graph is the file ending in .onnx; the weight shard beside it ends in .onnx.data
            // and must never be taken for the graph itself.
            val onnxFile = downloadedFiles
                .map { it.first }
                .sortedByDescending { it.name.lowercase(Locale.US).endsWith(".onnx") }
                .firstOrNull {
                    it.name.lowercase(Locale.US).endsWith(".onnx") || isPinnedModelFile(it.name)
                }
                ?: throw IOException("Model graph (.onnx) missing after download.")

            val manifestJson = JSONObject().apply {
                put("repoId", catalog.repoId)
                put("sourceRepo", SOURCE_PYTORCH_REPO)
                put("onnxFile", onnxFile.name)
                put("downloadedAtMs", System.currentTimeMillis())
                put("files", JSONArray().apply {
                    downloadedFiles.forEach { (f, len) ->
                        put(JSONObject().apply {
                            put("name", f.name)
                            put("sizeBytes", len)
                        })
                    }
                })
            }
            File(dir, MANIFEST_FILE_NAME).writeText(manifestJson.toString(2))

            val readyState = AiStemModelState.Ready(
                modelDir = dir,
                onnxFile = onnxFile,
                totalSizeBytes = downloadedFiles.sumOf { it.second },
                repoId = catalog.repoId
            )
            onStateChanged(readyState)
            readyState
        } catch (ce: CancellationException) {
            cleanupPartFiles(dir)
            val restored = getInstalledState(context)
            onStateChanged(restored)
            throw ce
        } catch (t: Throwable) {
            cleanupPartFiles(dir)
            val err = AiStemModelState.Error(
                t.localizedMessage?.takeIf { it.isNotBlank() } ?: "Download failed. Check your internet connection."
            )
            onStateChanged(err)
            err
        }
    }

    private fun cleanupPartFiles(dir: File) {
        if (!dir.exists()) return
        dir.listFiles()?.forEach { file ->
            if (file.name.endsWith(".part")) {
                try {
                    file.delete()
                } catch (_: Throwable) {
                }
            }
        }
    }

    private fun queryAvailableBytes(dir: File): Long {
        return try {
            val stat = StatFs(dir.absolutePath)
            stat.availableBytes
        } catch (_: Throwable) {
            -1L
        }
    }

    private fun fetchTextUrl(urlStr: String): String {
        val conn = openConnectionFollowingRedirects(urlStr, rangeStart = 0L)
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IOException("HTTP $code from Hugging Face")
            }
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun downloadSingleFile(
        urlStr: String,
        partFile: File,
        expectedSize: Long,
        alreadyDownloadedOffset: Long,
        overallTotalBytes: Long,
        fileIndex: Int,
        totalFiles: Int,
        displayName: String,
        onProgress: (AiStemModelState.Downloading) -> Unit
    ) {
        val existingPartLen = if (partFile.isFile) partFile.length() else 0L
        val resumeFrom = if (existingPartLen > 0L && (expectedSize <= 0L || existingPartLen < expectedSize)) {
            existingPartLen
        } else {
            if (partFile.exists()) partFile.delete()
            0L
        }

        val conn = openConnectionFollowingRedirects(urlStr, rangeStart = resumeFrom)
        try {
            val code = conn.responseCode
            val isPartial = code == HttpURLConnection.HTTP_PARTIAL && resumeFrom > 0L
            if (code !in 200..299) {
                throw IOException("Download HTTP error $code for $displayName")
            }
            val startOffsetInFile = if (isPartial) resumeFrom else 0L
            if (!isPartial && partFile.exists()) {
                partFile.delete()
            }

            val totalForEstimate = if (overallTotalBytes > 0L) {
                overallTotalBytes
            } else {
                val contentLen = conn.contentLengthLong
                if (contentLen > 0L) alreadyDownloadedOffset + startOffsetInFile + contentLen else 0L
            }

            val buffer = ByteArray(DOWNLOAD_BUFFER_BYTES)
            var fileWritten = startOffsetInFile
            var lastEmitMs = 0L

            BufferedInputStream(conn.inputStream, DOWNLOAD_BUFFER_BYTES).use { input ->
                BufferedOutputStream(FileOutputStream(partFile, isPartial), DOWNLOAD_BUFFER_BYTES).use { output ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        fileWritten += read

                        val now = System.currentTimeMillis()
                        if (now - lastEmitMs >= PROGRESS_EMIT_INTERVAL_MS) {
                            lastEmitMs = now
                            val globalBytes = alreadyDownloadedOffset + fileWritten
                            val pct = if (totalForEstimate > 0L) {
                                (globalBytes.toFloat() / totalForEstimate).coerceIn(0f, 1f)
                            } else {
                                0f
                            }
                            onProgress(
                                AiStemModelState.Downloading(
                                    downloadedBytes = globalBytes,
                                    totalBytes = totalForEstimate,
                                    currentFileName = displayName,
                                    currentFileIndex = fileIndex,
                                    totalFiles = totalFiles,
                                    progress = pct
                                )
                            )
                        }
                    }
                    output.flush()
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun openConnectionFollowingRedirects(urlStr: String, rangeStart: Long): HttpURLConnection {
        var currentUrl = urlStr
        for (hop in 0..MAX_REDIRECTS) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", "AccessibleStudio-Android")
                if (rangeStart > 0L) {
                    setRequestProperty("Range", "bytes=$rangeStart-")
                }
            }
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_MOVED_PERM ||
                code == HttpURLConnection.HTTP_MOVED_TEMP ||
                code == HttpURLConnection.HTTP_SEE_OTHER ||
                code == 307 ||
                code == 308
            ) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IOException("Redirect without Location header from $currentUrl")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
            } else {
                return conn
            }
        }
        throw IOException("Too many redirects while contacting Hugging Face.")
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 MB"
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1024.0) {
            String.format(Locale.US, "%.2f GB", mb / 1024.0)
        } else {
            String.format(Locale.US, "%.1f MB", mb)
        }
    }
}
