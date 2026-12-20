package com.example.audio

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import android.app.ActivityManager
import android.content.Context
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.CancellationException
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Offline ONNX Runtime inference engine for the Mel-Band RoFormer Duality Kara2 Student
 * stem separation model (44.1 kHz stereo STFT, 3-stem Lead Vocals / Backing Vocals /
 * Instruments decomposition).
 *
 * Processes audio strictly in bounded ~11s windows so memory footprint remains safe and
 * deterministic on mobile devices, releasing native ORT sessions and tensors in `finally`
 * blocks immediately upon completion or cancellation.
 */
object RoformerOnnxSeparator {

    const val MODEL_SAMPLE_RATE = 44100
    const val N_FFT = 2048
    const val FREQ_BINS = N_FFT / 2 + 1 // 1025
    const val HOP_LENGTH = 441
    /** How long one cooldown pause lasts, and the most a whole run may spend pausing. */
    private const val THERMAL_PAUSE_MS = 1_500L
    private const val THERMAL_PAUSE_TOTAL_CAP_MS = 60_000L

    /** Which engine the last run actually used: the accelerator, or the processor. */
    @Volatile
    var lastEngineProvider: String = "the processor"

    const val DEFAULT_TIME_FRAMES = 1100
    private const val CHANNELS = 2
    private const val MIN_RECOMMENDED_RAM_MB = 350L
    private const val STREAM_FLUSH_BYTES = 16384
    var lastChunkLabel = ""

    private val hannWindow: FloatArray by lazy {
        FloatArray(N_FFT) { n ->
            (0.5 * (1.0 - cos(2.0 * PI * n / N_FFT))).toFloat()
        }
    }

    private val bitReverseTable: IntArray by lazy {
        IntArray(N_FFT).also { table ->
            var j = 0
            for (i in 1 until N_FFT) {
                var bit = N_FFT shr 1
                while (j and bit != 0) {
                    j = j xor bit
                    bit = bit shr 1
                }
                j = j xor bit
                table[i] = j
            }
        }
    }

    private val cosFwd: FloatArray by lazy {
        FloatArray(N_FFT / 2) { k -> cos(-2.0 * PI * k / N_FFT).toFloat() }
    }

    private val sinFwd: FloatArray by lazy {
        FloatArray(N_FFT / 2) { k -> sin(-2.0 * PI * k / N_FFT).toFloat() }
    }

    class InsufficientMemoryForModelException(message: String) : RuntimeException(message)

    fun hasSufficientMemoryForInference(context: Context): Boolean {
        return try {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                ?: return true
            val info = ActivityManager.MemoryInfo()
            am.getMemoryInfo(info)
            val availMb = info.availMem / (1024L * 1024L)
            !info.lowMemory && availMb >= MIN_RECOMMENDED_RAM_MB
        } catch (_: Throwable) {
            true
        }
    }

    /**
     * Separates [samples] (at [sampleRate]) into stem WAV files in [outputDir] using the
     * downloaded Mel-Band RoFormer ONNX model. Supports 2-stem and 3-stem directly via AI
     * masks, and 4/5/6-stem via AI vocal separation + spectral sub-stem decomposition of the
     * neural instrumental stem.
     */
    /**
     * Android's own heat reading. 0 is fine, 1 is light, 2 is moderate, 3 and up is severe.
     * Anything older than Android 10 cannot report it, and then the answer is 0.
     */
    private fun currentThermalStatus(context: Context): Int {
        if (android.os.Build.VERSION.SDK_INT < 29) return 0
        return try {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
            pm?.currentThermalStatus ?: 0
        } catch (_: Throwable) {
            0
        }
    }

    fun separateToFiles(
        context: Context,
        onnxFile: File,
        samples: ShortArray,
        right: ShortArray? = null,
        sampleRate: Int,
        mode: StemSeparationMode,
        outputDir: File,
        baseName: String,
        isCancelled: () -> Boolean = { false },
        onFirstChunkMasks: ((Float, Float) -> Unit)? = null,
        onProgress: (Float) -> Unit = {}
    ): Map<String, File> {
        if (!onnxFile.isFile || onnxFile.length() <= 0L) {
            throw IllegalStateException("AI stem model file is missing or incomplete.")
        }
        // AI-MEMORY-FROM-MODEL-V1
        // What the run needs is driven by the weights, not by a constant: measured peak use is
        // about four times the model file plus the rest of the app.
        val modelBytes = onnxFile.length().coerceAtLeast(1L)
        val requiredMemMb = (modelBytes * 4L) / (1024L * 1024L) + 200L
        val availMemMb = run {
            val am = context.getSystemService(android.content.Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
            if (am == null) {
                -1L
            } else {
                val mi = android.app.ActivityManager.MemoryInfo()
                am.getMemoryInfo(mi)
                mi.availMem / (1024L * 1024L)
            }
        }
        if (availMemMb in 0 until requiredMemMb) {
            throw InsufficientMemoryForModelException(
                "This model needs about " + requiredMemMb + " megabytes of free memory and there are " + availMemMb +
                    ". Free some memory and try again, or install the smaller model."
            )
        }
        if (!hasSufficientMemoryForInference(context)) {
            throw InsufficientMemoryForModelException(
                "Available device RAM is low for the AI model. Free memory or disable AI mode to use fast DSP."
            )
        }
        if (!outputDir.exists()) outputDir.mkdirs()

        val safeSr = sampleRate.coerceIn(8000, 96000)
        val stemNames = mode.stemNames
        val stemCount = stemNames.size
        val cleanBase = baseName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "Track" }

        val files = Array(stemCount) { idx ->
            val safeStem = stemNames[idx].replace(" ", "_")
            File(outputDir, "${cleanBase}_${safeStem}_${mode.stemCount}stems.wav")
        }

        if (samples.isEmpty()) {
            val outMap = LinkedHashMap<String, File>(stemCount)
            for (sIdx in 0 until stemCount) {
                FileOutputStream(files[sIdx]).use { fos ->
                    fos.write(buildWavHeader(0L, safeSr, 1))
                }
                outMap[stemNames[sIdx]] = files[sIdx]
            }
            onProgress(1f)
            return outMap
        }

        val streams = Array(stemCount) { idx ->
            BufferedOutputStream(FileOutputStream(files[idx]), STREAM_FLUSH_BYTES).also {
                it.write(buildWavHeader(0L, safeSr, 1))
            }
        }
        val writtenSamplesCount = LongArray(stemCount)

        var session: OrtSession? = null
        var sessionOptions: OrtSession.SessionOptions? = null
        var ortEnv: OrtEnvironment? = null

        try {
            val env = OrtEnvironment.getEnvironment()
            ortEnv = env
            // XNNPACK is a faster engine for the same processor: the same sums, done by a library
            // built for them. It replaced the phone's accelerator, which measured slower on the
            // phone it was tried on. If it cannot be added or cannot open the model, the run falls
            // back to the plain processor session and says so, because a wrong stem is far worse
            // than a slow one.
            var onXnnpack = false
            var engineName = "the processor"
            var ortSessionOpt: OrtSession? = null
            var opts: OrtSession.SessionOptions? = null
            try {
                val xnnOpts = OrtSession.SessionOptions().apply {
                    setIntraOpNumThreads(Runtime.getRuntime().availableProcessors().coerceIn(2, 4))
                    setInterOpNumThreads(1)
                    setOptimizationLevel(OrtSession.SessionOptions.OptLevel.NO_OPT)
                    addXnnpack(java.util.HashMap<String, String>())
                }
                ortSessionOpt = env.createSession(onnxFile.absolutePath, xnnOpts)
                opts = xnnOpts
                onXnnpack = true
                engineName = "the processor, with XNNPACK"
            } catch (t: Throwable) {
                try {
                    ortSessionOpt?.close()
                } catch (_: Throwable) {
                }
                ortSessionOpt = null
                opts = null
            }
            if (ortSessionOpt == null) {
                val cpuOpts = OrtSession.SessionOptions().apply {
                    setIntraOpNumThreads(Runtime.getRuntime().availableProcessors().coerceIn(2, 4))
                    setInterOpNumThreads(1)
                    setOptimizationLevel(OrtSession.SessionOptions.OptLevel.NO_OPT)
                }
                ortSessionOpt = env.createSession(onnxFile.absolutePath, cpuOpts)
                opts = cpuOpts
                engineName = "the processor"
            }
            sessionOptions = opts
            var ortSession: OrtSession = ortSessionOpt
                ?: throw IllegalStateException("The AI model could not be opened.")
            session = ortSession
            lastEngineProvider = engineName
            // Said once, before the first window, so he knows which one is doing the work.
            com.example.accessibility.AccessibilityHelper.announceForAccessibility(
                context,
                "The large AI model is running on " + engineName + "."
            )

            val inputName = ortSession.inputNames.firstOrNull() ?: "stft_repr"
            val outputName = ortSession.outputNames.firstOrNull() ?: "masks"
            val maskPlanes = resolveMaskPlaneCount(ortSession, outputName)
            if (maskPlanes < 2 && mode == StemSeparationMode.THREE_STEMS) {
                throw IllegalStateException("This model cannot split lead and backing vocals. Pick 2 stems, or install the karaoke model.")
            }
            val timeFrames = resolveExpectedTimeFrames(ortSession, inputName)
            val chunkSamples44k = timeFrames * HOP_LENGTH // e.g., 1100 * 441 = 485,100 samples
            val overlapSamples44k = 44100 // 1 second crossfade overlap
            val stepSamples44k = (chunkSamples44k - overlapSamples44k).coerceAtLeast(chunkSamples44k / 2)

            val ratioTo44k = MODEL_SAMPLE_RATE.toDouble() / safeSr.toDouble()
            val ratioToOrig = safeSr.toDouble() / MODEL_SAMPLE_RATE.toDouble()
            val stepOrig = kotlin.math.max(1, (stepSamples44k * ratioToOrig).roundToInt())
            val overlapOrig = kotlin.math.max(0, (overlapSamples44k * ratioToOrig).roundToInt())
            val chunkOrigLen = kotlin.math.max(stepOrig + overlapOrig, (chunkSamples44k * ratioToOrig).roundToInt())

            // Direct FloatBuffer reused across every 11s window to prevent heap churn
            val inputFloatsCount = 1 * (CHANNELS * FREQ_BINS) * timeFrames * 2
            val directInputByteBuf = ByteBuffer
                .allocateDirect(inputFloatsCount * 4)
                .order(ByteOrder.nativeOrder())
            val inputFloatBuf = directInputByteBuf.asFloatBuffer()
            val stftReprArray = FloatArray(inputFloatsCount)

            val chunkMono44k = FloatArray(chunkSamples44k)
            val rightSafe = if (right != null && right.size == samples.size) right else null
            val chunkRight44k = if (rightSafe != null) FloatArray(chunkSamples44k) else null
            val vocalsBuf44k = FloatArray(chunkSamples44k)
            val backingBuf44k = FloatArray(chunkSamples44k)
            val instBuf44k = FloatArray(chunkSamples44k)

            var prevOverlapTails: Array<FloatArray>? = null
            val stemPeak = DoubleArray(stemCount)
            var posOrig = 0
            val totalOrig = samples.size
            // Heat: a warm phone gets a short pause before the next window, said out loud once so
            // the wait is never a mystery, and capped in total so a run can never stall on it.
            var heatPausedMs = 0L
            var heatSaid = false
            val runStartedMs = System.currentTimeMillis()

            while (posOrig < totalOrig) {
                if (isCancelled()) throw CancellationException("AI stem separation cancelled")
                if (currentThermalStatus(context) >= 2 /* moderate or worse */ &&
                    heatPausedMs < THERMAL_PAUSE_TOTAL_CAP_MS
                ) {
                    if (!heatSaid) {
                        heatSaid = true
                        com.example.accessibility.AccessibilityHelper.announceForAccessibility(
                            context,
                            "The phone is warm, so this pauses for a moment between parts to let it cool."
                        )
                    }
                    try {
                        Thread.sleep(THERMAL_PAUSE_MS)
                    } catch (_: InterruptedException) {
                        // A cancelled run stops at the next check anyway.
                    }
                    heatPausedMs += THERMAL_PAUSE_MS
                }
                val validOrigLen = (totalOrig - posOrig).coerceAtMost(chunkOrigLen)

                // Resample current chunk slice to 44.1 kHz
                resampleShortToFloat(
                    src = samples,
                    srcOffset = posOrig,
                    srcLen = validOrigLen,
                    srcSampleRate = safeSr,
                    dst = chunkMono44k,
                    dstSampleRate = MODEL_SAMPLE_RATE
                )

                // Zero out tail if shorter than full model chunk
                val valid44kLen = (validOrigLen * ratioTo44k).roundToInt().coerceIn(1, chunkSamples44k)
                if (valid44kLen < chunkSamples44k) {
                    for (i in valid44kLen until chunkSamples44k) {
                        val back = valid44kLen - 1 - ((i - valid44kLen) % valid44kLen)
                        chunkMono44k[i] = chunkMono44k[back]
                    }
                }
                if (rightSafe != null && chunkRight44k != null) {
                    resampleShortToFloat(rightSafe, posOrig, validOrigLen, safeSr, chunkRight44k, MODEL_SAMPLE_RATE)
                    if (valid44kLen < chunkSamples44k) {
                        for (i in valid44kLen until chunkSamples44k) {
                            chunkRight44k[i] = chunkRight44k[valid44kLen - 1 - ((i - valid44kLen) % valid44kLen)]
                        }
                    }
                }

                // Compute stereo STFT tensor [1, 2050, timeFrames, 2] (mono mirrored to L & R)
                lastChunkLabel = "" + (posOrig / stepOrig) + "/" + ((totalOrig + stepOrig - 1) / stepOrig)
                stftStereoRepr(chunkMono44k, chunkRight44k ?: chunkMono44k, timeFrames, stftReprArray)
                // AI-SANITISE-V1
                // A non-finite value, or a band whose energy is exactly zero, can turn the
                // whole mask into NaN. Replace both with a value far below audibility.
                var repairedBins = 0
                for (si in stftReprArray.indices) {
                    val sv = stftReprArray[si]
                    if (!sv.isFinite()) {
                        stftReprArray[si] = 0f
                        repairedBins++
                    } else if (sv == 0f) {
                        stftReprArray[si] = 1e-9f
                        repairedBins++
                    }
                }
                if (repairedBins > 0) lastRepairedBins = repairedBins
                inputFloatBuf.clear()
                inputFloatBuf.put(stftReprArray)
                inputFloatBuf.rewind()

                val shape = longArrayOf(1L, (CHANNELS * FREQ_BINS).toLong(), timeFrames.toLong(), 2L)
                var inputTensor: OnnxTensor? = null
                var ortResult: OrtSession.Result? = null
                try {
                    inputTensor = OnnxTensor.createTensor(env, inputFloatBuf, shape)
                    ortResult = ortSession.run(mapOf(inputName to inputTensor))
                    val maskTensor = ortResult[outputName].orElse(null) as? OnnxTensor
                        ?: (ortResult.firstOrNull()?.value as? OnnxTensor)
                        ?: throw IllegalStateException("AI model did not return separation masks.")
                    val maskInfo = maskTensor.info as? TensorInfo
                    var maskShape = maskInfo?.shape ?: longArrayOf(2L, (CHANNELS * FREQ_BINS).toLong(), timeFrames.toLong(), 2L)
                    var maskBuffer = maskTensor.floatBuffer
                    // AI-NAN-RETRY-V2
                    // The masks are exactly scale-invariant, so a NaN mask is worth one second
                    // pass on a quieter copy of the same chunk before the chunk is given up on.
                    var chunkRetried = false
                    var maskIsNaN = false
                    var probeNaN = 0
                    val probeLen = maskBuffer.remaining()
                    for (pi in 0 until probeLen) if (maskBuffer.get(pi).isNaN()) probeNaN++
                    if (probeNaN > 0) {
                        for (si in stftReprArray.indices) stftReprArray[si] *= 0.25f
                        inputFloatBuf.clear()
                        inputFloatBuf.put(stftReprArray)
                        inputFloatBuf.rewind()
                        val retryTensor = OnnxTensor.createTensor(env, inputFloatBuf, shape)
                        val retryResult = ortSession.run(mapOf(inputName to retryTensor))
                        val retryMask = retryResult[outputName].orElse(null) as? OnnxTensor
                            ?: (retryResult.firstOrNull()?.value as? OnnxTensor)
                        if (retryMask != null) {
                            maskBuffer = retryMask.floatBuffer
                            maskShape = (retryMask.info as? TensorInfo)?.shape ?: maskShape
                            var stillNaN = 0
                            val retryLen = maskBuffer.remaining()
                            for (pi in 0 until retryLen) if (maskBuffer.get(pi).isNaN()) stillNaN++
                            if (stillNaN > 0) maskIsNaN = true else chunkRetried = true
                        } else {
                            maskIsNaN = true
                        }
                    }

                    // The accelerator gave something unusable. Say so, and finish the run on the
                    // processor, because a wrong stem is worse than a slow one.
                    if (maskIsNaN && onXnnpack) {
                        onXnnpack = false
                        engineName = "the processor, after XNNPACK gave an unusable result"
                        lastEngineProvider = engineName
                        try {
                            ortSession.close()
                        } catch (_: Throwable) {
                        }
                        try {
                            sessionOptions?.close()
                        } catch (_: Throwable) {
                        }
                        val cpuOpts = OrtSession.SessionOptions().apply {
                            setIntraOpNumThreads(Runtime.getRuntime().availableProcessors().coerceIn(2, 4))
                            setInterOpNumThreads(1)
                            setOptimizationLevel(OrtSession.SessionOptions.OptLevel.NO_OPT)
                        }
                        sessionOptions = cpuOpts
                        ortSession = env.createSession(onnxFile.absolutePath, cpuOpts)
                        session = ortSession
                        com.example.accessibility.AccessibilityHelper.announceForAccessibility(
                            context,
                            "The phone's accelerator gave an unusable result, so the rest of this run is on the processor."
                        )
                    }

                    if (posOrig == 0 && onFirstChunkMasks != null) {
                        val planeFloats = CHANNELS * FREQ_BINS * timeFrames * 2
                        val maskFloats = maskBuffer.remaining()
                        var sum0 = 0.0
                        var count0 = 0
                        var k0 = 0
                        while (k0 < planeFloats && k0 < maskFloats) {
                            sum0 += kotlin.math.abs(maskBuffer.get(k0)).toDouble()
                            count0++
                            k0 += 2
                        }
                        var sum1 = 0.0
                        var count1 = 0
                        var k1 = planeFloats
                        while (k1 < 2 * planeFloats && k1 < maskFloats) {
                            sum1 += kotlin.math.abs(maskBuffer.get(k1)).toDouble()
                            count1++
                            k1 += 2
                        }
                        onFirstChunkMasks(
                            (sum0 / count0.coerceAtLeast(1)).toFloat(),
                            (sum1 / count1.coerceAtLeast(1)).toFloat()
                        )
                    }

                    if (posOrig == 0 && mode == StemSeparationMode.THREE_STEMS) {
                        val planeFloats = CHANNELS * FREQ_BINS * timeFrames * 2
                        if (maskBuffer.remaining() >= 2 * planeFloats) {
                            var acc = 0.0
                            var cnt = 0
                            var k = planeFloats
                            while (k < 2 * planeFloats) {
                                acc += kotlin.math.abs(maskBuffer.get(k)).toDouble()
                                cnt++
                                k += 2
                            }
                            val meanBack = acc / cnt.coerceAtLeast(1)
                            if (kotlin.math.abs(meanBack - 0.5) < 0.01) {
                                throw IllegalStateException(
                                    "AI backing mask is flat at " + meanBack +
                                        ": the model is not splitting lead from backing, so Vocals and Backing Vocals would be identical. Run 2 stems instead."
                                )
                            }
                        }
                    }

                    if (maskIsNaN) {
                        // AI-NAN-PASSTHROUGH-V1: this chunk stays as it is; the rest of the track
                        // is still separated, and he is told which chunk it was.
                        for (i in chunkMono44k.indices) {
                            vocalsBuf44k[i] = chunkMono44k[i]
                            backingBuf44k[i] = 0f
                            instBuf44k[i] = 0f
                        }
                        com.example.accessibility.AccessibilityHelper.announceForAccessibility(
                            context,
                            "Chunk " + lastChunkLabel + " could not be separated, so that part is left as it was. The rest of the track is separated."
                        )
                    } else {
                        if (chunkRetried) {
                            com.example.accessibility.AccessibilityHelper.announceForAccessibility(
                                context,
                                "Chunk " + lastChunkLabel + " needed a second pass, and it separated."
                            )
                        }
                        decodeRoformerMasksToTimeDomain(
                            stftRepr = stftReprArray,
                            maskBuffer = maskBuffer,
                            maskShape = maskShape,
                            timeFrames = timeFrames,
                            chunkMono44k = chunkMono44k,
                            vocalsOut44k = vocalsBuf44k,
                            backingOut44k = backingBuf44k,
                            instOut44k = instBuf44k
                        )
                    }
                } finally {
                    try {
                        ortResult?.close()
                    } catch (_: Throwable) {
                    }
                    try {
                        inputTensor?.close()
                    } catch (_: Throwable) {
                    }
                }

                val isLastChunk = posOrig + stepOrig >= totalOrig || validOrigLen <= stepOrig
                val chunkOutOrigLen = if (isLastChunk) validOrigLen else kotlin.math.min(validOrigLen, stepOrig + overlapOrig)
                val stepWriteOrig = if (isLastChunk) validOrigLen else stepOrig

                val leadArr = FloatArray(chunkOutOrigLen)
                val backArr = FloatArray(chunkOutOrigLen)
                val instArr = FloatArray(chunkOutOrigLen)
                resampleFloatToFloat(vocalsBuf44k, valid44kLen, MODEL_SAMPLE_RATE, leadArr, safeSr)
                resampleFloatToFloat(backingBuf44k, valid44kLen, MODEL_SAMPLE_RATE, backArr, safeSr)
                resampleFloatToFloat(instBuf44k, valid44kLen, MODEL_SAMPLE_RATE, instArr, safeSr)

                val chunkStemFloats = buildModeChunkStems(
                    mode = mode,
                    leadOrFullVocals = leadArr,
                    backingVocals = backArr,
                    instrumental = instArr,
                    sampleRate = safeSr
                )

                val writeCountForChunk = if (isLastChunk) chunkOutOrigLen else stepWriteOrig
                val fadeLen = kotlin.math.min(overlapOrig, writeCountForChunk)
                val prevTails = prevOverlapTails

                for (sIdx in 0 until stemCount) {
                    val stemArr = chunkStemFloats[sIdx]
                    if (prevTails != null && fadeLen > 0) {
                        val tail = prevTails[sIdx]
                        val actualFade = kotlin.math.min(fadeLen, tail.size)
                        for (i in 0 until actualFade) {
                            val alpha = i.toFloat() / actualFade.toFloat()
                            stemArr[i] = tail[i] * (1f - alpha) + stemArr[i] * alpha
                        }
                    }
                    writeFloatSamplesAsPcm16(streams[sIdx], stemArr, 0, writeCountForChunk)
                    writtenSamplesCount[sIdx] += writeCountForChunk.toLong()
                    var chunkPeak = 0.0
                    for (pi in 0 until writeCountForChunk) {
                        val av = kotlin.math.abs(stemArr[pi]).toDouble()
                        if (av > chunkPeak) chunkPeak = av
                    }
                    if (chunkPeak > stemPeak[sIdx]) stemPeak[sIdx] = chunkPeak
                }

                if (!isLastChunk && overlapOrig > 0) {
                    val tailLen = (chunkOutOrigLen - stepWriteOrig).coerceAtLeast(0)
                    prevOverlapTails = Array(stemCount) { sIdx ->
                        FloatArray(tailLen) { j -> chunkStemFloats[sIdx][stepWriteOrig + j] }
                    }
                } else {
                    prevOverlapTails = null
                }

                // Said once, after the first part is done, so he and we have a number instead of
                // an impression. Nothing is said after it.
                if (posOrig == 0) {
                    val secondsPerPart = ((System.currentTimeMillis() - runStartedMs) / 1000L).coerceAtLeast(1L)
                    com.example.accessibility.AccessibilityHelper.announceForAccessibility(
                        context,
                        "Each part takes about " + secondsPerPart + " seconds."
                    )
                }
                posOrig += stepOrig
                val pct = (posOrig.toFloat() / totalOrig.toFloat()).coerceIn(0.02f, 0.99f)
                onProgress(pct)
            }

            var loudestStem = 0.0
            for (pk in stemPeak) if (pk > loudestStem) loudestStem = pk
            if (loudestStem <= 1e-4) {
                throw IllegalStateException(
                    "AI separation produced silence: every stem came out empty, so nothing was written. " +
                        "No substitute separator was used."
                )
            }

            for (sIdx in 0 until stemCount) {
                streams[sIdx].flush()
                streams[sIdx].close()
                patchWavHeaderSizes(files[sIdx], writtenSamplesCount[sIdx] * 2L)
            }
            onProgress(1f)

            val outMap = LinkedHashMap<String, File>(stemCount)
            for (sIdx in 0 until stemCount) {
                outMap[stemNames[sIdx]] = files[sIdx]
            }
            return outMap
        } catch (oom: OutOfMemoryError) {
            cleanupFiles(files)
            throw InsufficientMemoryForModelException(
                "Out of memory while running AI stem model. Turn off AI model to use fast low-memory DSP."
            )
        } catch (ce: CancellationException) {
            cleanupFiles(files)
            throw ce
        } catch (t: Throwable) {
            cleanupFiles(files)
            throw t
        } finally {
            for (sIdx in 0 until stemCount) {
                try {
                    streams[sIdx].close()
                } catch (_: Throwable) {
                }
            }
            try {
                session?.close()
            } catch (_: Throwable) {
            }
            try {
                sessionOptions?.close()
            } catch (_: Throwable) {
            }
            ortEnv = null
        }
    }

    /**
     * Computes a rebalanced mix using neural Vocals vs Instruments separation (plus spectral
     * Bass/Percussion/Other balance on the neural instrumental branch).
     */
    fun rebalanceWithAiModel(
        context: Context,
        onnxFile: File,
        samples: ShortArray,
        sampleRate: Int,
        vocalsGain: Float,
        bassGain: Float,
        percussionGain: Float,
        otherGain: Float,
        isCancelled: () -> Boolean = { false },
        onProgress: (Float) -> Unit = {}
    ): ShortArray {
        if (samples.isEmpty()) {
            onProgress(1f)
            return ShortArray(0)
        }
        val tempDir = File(context.cacheDir, "stems/ai_rebalance_tmp")
        tempDir.listFiles()?.forEach { try { it.delete() } catch (_: Throwable) {} }
        try {
            val stems = separateToFiles(
                context = context,
                onnxFile = onnxFile,
                samples = samples,
                sampleRate = sampleRate,
                mode = StemSeparationMode.TWO_STEMS,
                outputDir = tempDir,
                baseName = "rebalance",
                isCancelled = isCancelled,
                onProgress = { onProgress(it * 0.85f) }
            )
            val vocalsFile = stems["Vocals"] ?: return samples.copyOf()
            val instFile = stems["Instruments"] ?: return samples.copyOf()

            val vPcm = readWavPcm16(vocalsFile, samples.size)
            val iPcm = readWavPcm16(instFile, samples.size)
            val rebalancedInst = MusicRebalanceProcessor.rebalanceMix(
                samples = iPcm,
                sampleRate = sampleRate,
                vocalsGain = otherGain,
                bassGain = bassGain,
                percussionGain = percussionGain,
                otherGain = otherGain,
                isCancelled = isCancelled
            ) { pct -> onProgress(0.85f + pct * 0.15f) }

            val len = minOf(samples.size, vPcm.size, rebalancedInst.size)
            val out = ShortArray(len)
            for (i in 0 until len) {
                val mixed = vPcm[i] * vocalsGain + rebalancedInst[i]
                out[i] = softClipSample(mixed)
            }
            onProgress(1f)
            return out
        } finally {
            tempDir.deleteRecursively()
        }
    }

    private fun resolveMaskPlaneCount(session: OrtSession, outputName: String): Int {
        val info = session.outputInfo[outputName]?.info as? TensorInfo
        val shape = info?.shape
        if (shape == null || shape.isEmpty()) return 2
        val first = if (shape.size >= 5) shape[1] else shape[0]
        return if (first in 1L..4L) first.toInt() else 2
    }

    private fun resolveExpectedTimeFrames(session: OrtSession, inputName: String): Int {
        val info = session.inputInfo[inputName]?.info as? TensorInfo
        val shape = info?.shape
        if (shape != null && shape.size >= 4) {
            val dimT = shape[2]
            if (dimT > 0L && dimT <= 8192L) {
                return dimT.toInt()
            }
        }
        return DEFAULT_TIME_FRAMES
    }

    /**
     * Computes forward STFT for a single audio channel into a complex `[FREQ_BINS, timeFrames, 2]` array
     * (and mirrors channel 0 into channel 1 when filling stereo tensor `[1, 2050, timeFrames, 2]`).
     */
    fun stftMonoToStereoRepr(
        monoAudio: FloatArray,
        timeFrames: Int,
        outRepr: FloatArray
    ) = stftStereoRepr(monoAudio, monoAudio, timeFrames, outRepr)

    /**
     * True two-channel STFT into the model's [1, 2050, T, 2] layout: axis 1 is
     * 2 * freq + channel, axis 3 is re/im, exactly as the reference host packs it.
     */
    fun stftStereoRepr(
        leftAudio: FloatArray,
        rightAudio: FloatArray,
        timeFrames: Int,
        outRepr: FloatArray
    ) {
        val window = hannWindow
        val halfN = N_FFT / 2
        val real = FloatArray(N_FFT)
        val imag = FloatArray(N_FFT)

        for (t in 0 until timeFrames) {
            val center = t * HOP_LENGTH
            for (ch in 0 until 2) {
                val src = if (ch == 0) leftAudio else rightAudio
                for (n in 0 until N_FFT) {
                    real[n] = src[reflectIndex(center + n - halfN, src.size)] * window[n]
                    imag[n] = 0f
                }
                fftRadix2(real, imag, inverse = false)
                for (b in 0 until FREQ_BINS) {
                    val off = ((2 * b + ch) * timeFrames + t) * 2
                    outRepr[off] = real[b]
                    outRepr[off + 1] = imag[b]
                }
            }
        }
    }

    /**
     * Applies Mel-Band RoFormer 2-mask decomposition on complex STFT frames and reconstructs
     * Full/Lead Vocals, Backing Vocals, and Instruments waveforms via Hann OLA iSTFT.
     */
    @Volatile
    private var lastRepairedBins: Int = 0

    fun decodeRoformerMasksToTimeDomain(
        stftRepr: FloatArray,
        maskBuffer: FloatBuffer,
        maskShape: LongArray,
        timeFrames: Int,
        chunkMono44k: FloatArray,
        vocalsOut44k: FloatArray,
        backingOut44k: FloatArray,
        instOut44k: FloatArray
    ) {
        // Support [2, 2050, T, 2] or [1, 2, 2050, T, 2]
        val strideMask = (CHANNELS * FREQ_BINS * timeFrames * 2)
        val mask0Base = if (maskShape.size == 5) 0 else 0
        val mask1Base = if (maskShape.size == 5) strideMask else strideMask
        val neededFloats = mask1Base + FREQ_BINS * timeFrames * 2
        val totalMaskFloats = maskBuffer.remaining()

        val masksArray = FloatArray(totalMaskFloats)
        maskBuffer.get(masksArray)
        var nanMasks = 0
        for (v in masksArray) if (v.isNaN()) nanMasks++
        if (nanMasks > 0) {
            var nonFiniteIn = 0
            var zeroIn = 0
            var minIn = Float.MAX_VALUE
            var maxIn = -Float.MAX_VALUE
            for (v in stftRepr) {
                if (!v.isFinite()) nonFiniteIn++ else if (v == 0f) zeroIn++
                if (v.isFinite()) {
                    if (v < minIn) minIn = v
                    if (v > maxIn) maxIn = v
                }
            }
            throw IllegalStateException(
                "masks NaN " + nanMasks +
                    " inNonFinite " + nonFiniteIn +
                    " zeroBins " + zeroIn +
                    " repairedBins " + lastRepairedBins +
                    " inMin " + minIn +
                    " inMax " + maxIn +
                    " chunk " + lastChunkLabel
            )
        }

        val normRing = FloatArray(chunkMono44k.size)
        val leadAccum = FloatArray(chunkMono44k.size)
        val backingAccum = FloatArray(chunkMono44k.size)
        val fullVocalsAccum = FloatArray(chunkMono44k.size)

        val synLeadRe = FloatArray(N_FFT)
        val synLeadIm = FloatArray(N_FFT)
        val synBackRe = FloatArray(N_FFT)
        val synBackIm = FloatArray(N_FFT)
        val synVocRe = FloatArray(N_FFT)
        val synVocIm = FloatArray(N_FFT)
        val window = hannWindow
        val halfN = N_FFT / 2

        for (t in 0 until timeFrames) {
            java.util.Arrays.fill(synLeadRe, 0f)
            java.util.Arrays.fill(synLeadIm, 0f)
            java.util.Arrays.fill(synBackRe, 0f)
            java.util.Arrays.fill(synBackIm, 0f)
            java.util.Arrays.fill(synVocRe, 0f)
            java.util.Arrays.fill(synVocIm, 0f)

            for (b in 0 until FREQ_BINS) {
                val cellOffset = ((2 * b) * timeFrames + t) * 2
                val sRe = stftRepr[cellOffset]
                val sIm = stftRepr[cellOffset + 1]

                val m0Idx = mask0Base + cellOffset
                val m1Idx = mask1Base + cellOffset
                val m0Re = if (m0Idx + 1 < totalMaskFloats) masksArray[m0Idx] else 0f
                val m0Im = if (m0Idx + 1 < totalMaskFloats) masksArray[m0Idx + 1] else 0f
                val m1Re = if (neededFloats <= totalMaskFloats && m1Idx + 1 < totalMaskFloats) masksArray[m1Idx] else 0f
                val m1Im = if (neededFloats <= totalMaskFloats && m1Idx + 1 < totalMaskFloats) masksArray[m1Idx + 1] else 0f

                // Complex product: vocals = stft * mask[0]
                val vRe = sRe * m0Re - sIm * m0Im
                val vIm = sRe * m0Im + sIm * m0Re

                // Complex product: backing = vocals * mask[1]
                val bRe = vRe * m1Re - vIm * m1Im
                val bIm = vRe * m1Im + vIm * m1Re

                // Lead = vocals - backing
                val lRe = vRe - bRe
                val lIm = vIm - bIm

                synVocRe[b] = vRe
                synVocIm[b] = vIm
                synBackRe[b] = bRe
                synBackIm[b] = bIm
                synLeadRe[b] = lRe
                synLeadIm[b] = lIm

                if (b in 1 until N_FFT / 2) {
                    val mirror = N_FFT - b
                    synVocRe[mirror] = vRe
                    synVocIm[mirror] = -vIm
                    synBackRe[mirror] = bRe
                    synBackIm[mirror] = -bIm
                    synLeadRe[mirror] = lRe
                    synLeadIm[mirror] = -lIm
                }
            }

            fftRadix2(synVocRe, synVocIm, inverse = true)
            fftRadix2(synBackRe, synBackIm, inverse = true)
            fftRadix2(synLeadRe, synLeadIm, inverse = true)

            val center = t * HOP_LENGTH
            for (n in 0 until N_FFT) {
                val outIdx = center + n - halfN
                if (outIdx in chunkMono44k.indices) {
                    val w = window[n]
                    fullVocalsAccum[outIdx] += synVocRe[n] * w
                    backingAccum[outIdx] += synBackRe[n] * w
                    leadAccum[outIdx] += synLeadRe[n] * w
                    normRing[outIdx] += w * w
                }
            }
        }

        for (i in chunkMono44k.indices) {
            val norm = normRing[i]
            val fullV = if (norm > 1e-6f) fullVocalsAccum[i] / norm else 0f
            val back = if (norm > 1e-6f) backingAccum[i] / norm else 0f
            val lead = if (norm > 1e-6f) leadAccum[i] / norm else 0f
            // Store full vocals when 2-stem, lead vocals via backing separation:
            // Note: we pass lead into vocalsOut44k + backing into backingOut44k so
            // 2-stem sums vocalsOut + backingOut = fullV cleanly!
            vocalsOut44k[i] = lead
            backingOut44k[i] = back
            instOut44k[i] = chunkMono44k[i] - fullV
        }
    }

    /**
     * Exact STFT -> iSTFT round-trip helper used by unit tests to verify window OLA unity.
     */
    fun stftIstftRoundTrip(monoAudio: FloatArray, timeFrames: Int): FloatArray {
        if (monoAudio.isEmpty()) return FloatArray(0)
        val window = hannWindow
        val halfN = N_FFT / 2
        val real = FloatArray(N_FFT)
        val imag = FloatArray(N_FFT)
        val out = FloatArray(monoAudio.size)
        val norm = FloatArray(monoAudio.size)

        for (t in 0 until timeFrames) {
            val center = t * HOP_LENGTH
            for (n in 0 until N_FFT) {
                val idx = reflectIndex(center + n - halfN, monoAudio.size)
                real[n] = monoAudio[idx] * window[n]
                imag[n] = 0f
            }
            fftRadix2(real, imag, inverse = false)
            fftRadix2(real, imag, inverse = true)
            for (n in 0 until N_FFT) {
                val outIdx = center + n - halfN
                if (outIdx in out.indices) {
                    val w = window[n]
                    out[outIdx] += real[n] * w
                    norm[outIdx] += w * w
                }
            }
        }
        for (i in out.indices) {
            if (norm[i] > 1e-6f) out[i] /= norm[i]
        }
        return out
    }

    private fun buildModeChunkStems(
        mode: StemSeparationMode,
        leadOrFullVocals: FloatArray,
        backingVocals: FloatArray,
        instrumental: FloatArray,
        sampleRate: Int
    ): Array<FloatArray> {
        val len = instrumental.size
        val fullVocals = FloatArray(len) { i -> leadOrFullVocals[i] + backingVocals[i] }
        return when (mode) {
            StemSeparationMode.TWO_STEMS -> arrayOf(fullVocals, instrumental)
            StemSeparationMode.THREE_STEMS -> arrayOf(fullVocals, backingVocals, instrumental)
            StemSeparationMode.FOUR_STEMS,
            StemSeparationMode.FIVE_STEMS,
            StemSeparationMode.SIX_STEMS -> {
                // Separate neural instrumental residual cleanly into bass / drums / piano / guitar / other
                val instPcm = ShortArray(len) { i -> softClipSample(instrumental[i] * 32767f) }
                val subMode = when (mode) {
                    StemSeparationMode.FOUR_STEMS -> StemSeparationMode.FOUR_STEMS
                    StemSeparationMode.FIVE_STEMS -> StemSeparationMode.FIVE_STEMS
                    else -> StemSeparationMode.SIX_STEMS
                }
                val subStems = MusicRebalanceProcessor.separateStems(instPcm, sampleRate, subMode)
                val outList = Array(mode.stemNames.size) { FloatArray(len) }
                outList[0] = fullVocals
                for (sIdx in 1 until mode.stemNames.size) {
                    val name = mode.stemNames[sIdx]
                    val arr = subStems[name]
                    if (arr != null) {
                        val dest = outList[sIdx]
                        for (i in 0 until minOf(len, arr.size)) {
                            dest[i] = arr[i] / 32767f
                        }
                    }
                }
                outList
            }
        }
    }

    private fun reflectIndex(idx: Int, size: Int): Int {
        if (size <= 1) return 0
        var i = idx
        while (i < 0 || i >= size) {
            if (i < 0) i = -i
            if (i >= size) i = (size - 1) * 2 - i
        }
        return i
    }

    private fun resampleShortToFloat(
        src: ShortArray,
        srcOffset: Int,
        srcLen: Int,
        srcSampleRate: Int,
        dst: FloatArray,
        dstSampleRate: Int
    ) {
        if (srcLen <= 0) {
            java.util.Arrays.fill(dst, 0f)
            return
        }
        val expectedDstLen = ((srcLen.toDouble() * dstSampleRate) / srcSampleRate).roundToInt().coerceIn(1, dst.size)
        if (srcSampleRate == dstSampleRate) {
            val copyLen = minOf(srcLen, dst.size)
            for (i in 0 until copyLen) {
                dst[i] = src[srcOffset + i] / 32767f
            }
            if (copyLen < dst.size) java.util.Arrays.fill(dst, copyLen, dst.size, 0f)
            return
        }
        val ratio = srcSampleRate.toDouble() / dstSampleRate.toDouble()
        for (i in 0 until expectedDstLen) {
            val pos = i * ratio
            val i0 = pos.toInt().coerceIn(0, srcLen - 1)
            val i1 = (i0 + 1).coerceAtMost(srcLen - 1)
            val frac = (pos - i0).toFloat()
            val s0 = src[srcOffset + i0] / 32767f
            val s1 = src[srcOffset + i1] / 32767f
            dst[i] = s0 + (s1 - s0) * frac
        }
        if (expectedDstLen < dst.size) {
            java.util.Arrays.fill(dst, expectedDstLen, dst.size, 0f)
        }
    }

    private fun resampleFloatToFloat(
        src: FloatArray,
        srcValidLen: Int,
        srcSampleRate: Int,
        dst: FloatArray,
        dstSampleRate: Int
    ) {
        val srcLen = srcValidLen.coerceIn(0, src.size)
        if (srcLen <= 0 || dst.isEmpty()) {
            java.util.Arrays.fill(dst, 0f)
            return
        }
        if (srcSampleRate == dstSampleRate) {
            val copyLen = minOf(srcLen, dst.size)
            System.arraycopy(src, 0, dst, 0, copyLen)
            if (copyLen < dst.size) java.util.Arrays.fill(dst, copyLen, dst.size, 0f)
            return
        }
        val ratio = srcSampleRate.toDouble() / dstSampleRate.toDouble()
        for (i in dst.indices) {
            val pos = i * ratio
            val i0 = pos.toInt().coerceIn(0, srcLen - 1)
            val i1 = (i0 + 1).coerceAtMost(srcLen - 1)
            val frac = (pos - i0).toFloat()
            dst[i] = src[i0] + (src[i1] - src[i0]) * frac
        }
    }

    private fun writeFloatSamplesAsPcm16(
        out: BufferedOutputStream,
        samples: FloatArray,
        offset: Int,
        count: Int
    ) {
        val buf = ByteArray(STREAM_FLUSH_BYTES)
        var cursor = 0
        for (i in offset until (offset + count)) {
            val s = softClipSample(samples[i] * 32767f).toInt()
            buf[cursor++] = (s and 0xFF).toByte()
            buf[cursor++] = ((s ushr 8) and 0xFF).toByte()
            if (cursor >= buf.size) {
                out.write(buf, 0, cursor)
                cursor = 0
            }
        }
        if (cursor > 0) {
            out.write(buf, 0, cursor)
        }
    }

    internal fun readWavPcm16(file: File, expectedSamples: Int): ShortArray {
        val bytes = file.readBytes()
        val headerOffset = 44.coerceAtMost(bytes.size)
        val count = ((bytes.size - headerOffset) / 2).coerceAtMost(expectedSamples)
        val out = ShortArray(count)
        for (i in 0 until count) {
            val lo = bytes[headerOffset + i * 2].toInt() and 0xFF
            val hi = bytes[headerOffset + i * 2 + 1].toInt()
            out[i] = ((hi shl 8) or lo).toShort()
        }
        return out
    }

    private fun cleanupFiles(files: Array<File>) {
        files.forEach { f ->
            try {
                if (f.exists()) f.delete()
            } catch (_: Throwable) {
            }
        }
    }

    private fun softClipSample(value: Float): Short {
        val scaled = value / 32767f
        val clipped = when {
            scaled > 1f -> 1f - exp(-(scaled - 1f)) * 0.1f
            scaled < -1f -> -1f + exp(-(-scaled - 1f)) * 0.1f
            else -> scaled
        }
        val outF = clipped * 32767f
        if (outF.isNaN()) return 0
        return outF.roundToInt().coerceIn(-32767, 32767).toShort()
    }

    private fun buildWavHeader(totalAudioBytes: Long, sampleRate: Int, channels: Int): ByteArray {
        val totalDataLen = totalAudioBytes + 36L
        val byteRate = (16L * sampleRate * channels) / 8L
        val header = ByteArray(44)
        header[0] = 'R'.code.toByte(); header[1] = 'I'.code.toByte()
        header[2] = 'F'.code.toByte(); header[3] = 'F'.code.toByte()
        header[4] = (totalDataLen and 0xff).toByte()
        header[5] = ((totalDataLen shr 8) and 0xff).toByte()
        header[6] = ((totalDataLen shr 16) and 0xff).toByte()
        header[7] = ((totalDataLen shr 24) and 0xff).toByte()
        header[8] = 'W'.code.toByte(); header[9] = 'A'.code.toByte()
        header[10] = 'V'.code.toByte(); header[11] = 'E'.code.toByte()
        header[12] = 'f'.code.toByte(); header[13] = 'm'.code.toByte()
        header[14] = 't'.code.toByte(); header[15] = ' '.code.toByte()
        header[16] = 16; header[20] = 1; header[22] = channels.toByte()
        header[24] = (sampleRate.toLong() and 0xff).toByte()
        header[25] = ((sampleRate.toLong() shr 8) and 0xff).toByte()
        header[26] = ((sampleRate.toLong() shr 16) and 0xff).toByte()
        header[27] = ((sampleRate.toLong() shr 24) and 0xff).toByte()
        header[28] = (byteRate and 0xff).toByte()
        header[29] = ((byteRate shr 8) and 0xff).toByte()
        header[30] = ((byteRate shr 16) and 0xff).toByte()
        header[31] = ((byteRate shr 24) and 0xff).toByte()
        header[32] = (channels * 16 / 8).toByte()
        header[34] = 16
        header[36] = 'd'.code.toByte(); header[37] = 'a'.code.toByte()
        header[38] = 't'.code.toByte(); header[39] = 'a'.code.toByte()
        header[40] = (totalAudioBytes and 0xff).toByte()
        header[41] = ((totalAudioBytes shr 8) and 0xff).toByte()
        header[42] = ((totalAudioBytes shr 16) and 0xff).toByte()
        header[43] = ((totalAudioBytes shr 24) and 0xff).toByte()
        return header
    }

    private fun patchWavHeaderSizes(file: File, totalAudioBytes: Long) {
        val totalDataLen = totalAudioBytes + 36L
        val bb = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN)
        RandomAccessFile(file, "rw").use { raf ->
            bb.clear()
            bb.putInt((totalDataLen and 0xFFFFFFFFL).toInt())
            raf.seek(4L)
            raf.write(bb.array())

            bb.clear()
            bb.putInt((totalAudioBytes and 0xFFFFFFFFL).toInt())
            raf.seek(40L)
            raf.write(bb.array())
        }
    }

    private fun fftRadix2(real: FloatArray, imag: FloatArray, inverse: Boolean) {
        val n = real.size
        val br = bitReverseTable
        for (i in 1 until n) {
            val j = br[i]
            if (i < j) {
                val tr = real[i]; real[i] = real[j]; real[j] = tr
                val ti = imag[i]; imag[i] = imag[j]; imag[j] = ti
            }
        }

        val cTbl = cosFwd
        val sTbl = sinFwd
        val signMul = if (inverse) -1f else 1f
        var len = 2
        while (len <= n) {
            val half = len shr 1
            val stride = n / len
            var i = 0
            while (i < n) {
                for (k in 0 until half) {
                    val tblIdx = k * stride
                    val wR = cTbl[tblIdx]
                    val wI = sTbl[tblIdx] * signMul
                    val uR = real[i + k]
                    val uI = imag[i + k]
                    val idx2 = i + k + half
                    val vR = real[idx2] * wR - imag[idx2] * wI
                    val vI = real[idx2] * wI + imag[idx2] * wR
                    real[i + k] = uR + vR
                    imag[i + k] = uI + vI
                    real[idx2] = uR - vR
                    imag[idx2] = uI - vI
                }
                i += len
            }
            len = len shl 1
        }

        if (inverse) {
            val invN = 1f / n
            for (i in 0 until n) {
                real[i] *= invN
                imag[i] *= invN
            }
        }
    }
}

fun showAiErrorDialog(ctx: android.content.Context, t: Throwable) {
    // Every failure goes through the one reporter, so the copied text carries the step, the exception,
    // the device and the app version, and the Copy Error bar offers the same text as well.
    val failure = com.example.util.StudioErrorReport.report(
        ctx,
        "Stem separation",
        t,
        detail = "The stem model ran on this phone and stopped. Engine: " +
            com.example.audio.MdxOnnxSeparator.lastEngineSpoken
    )
    android.os.Handler(android.os.Looper.getMainLooper()).post {
        try {
            val d = android.app.AlertDialog.Builder(ctx)
            d.setTitle("Stem separation failed")
            d.setMessage(failure.full)
            d.setPositiveButton("Copy Error") { _, _ ->
                com.example.util.StudioErrorReport.copy(ctx, failure)
            }
            d.setNegativeButton("Close", null)
            d.show()
        } catch (_: Throwable) { }
    }
}
