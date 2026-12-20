package com.example.audio

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import android.app.ActivityManager
import android.content.Context
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.CancellationException
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/**
 * MDX-Net stem separation engine, ported from Ultimate Vocal Remover's own MDX path.
 *
 * The model is a UVR MDX-Net ONNX file (UVR-MDX-NET-Voc_FT by default). Everything here follows
 * UVR's code, not a blog: `uvr6/archs/mdx_net/tfc_tdf_v3.py` for the STFT, `uvr6/inference/backends/mdx.py`
 * for the chunk loop and `uvr6/inference/backends/base.py` for the per-model settings.
 *
 * The contract, in one place, because every line of it has bitten a port before:
 *  - 44.1 kHz stereo. A mono source is duplicated into both channels.
 *  - STFT: periodic Hann of length n_fft, hop 1024, centred (reflect padding of n_fft/2),
 *    only the first dim_f bins are kept. n_fft is a property of the file (7680 for Voc_FT,
 *    5120 for Inst_Main) and is NOT 2 * dim_f.
 *  - Four planes per frame in the order L.re, L.im, R.re, R.im, each (dim_f, dim_t).
 *  - No normalisation of any kind. The three lowest bins are zeroed in all four planes.
 *  - The model returns a SPECTROGRAM, not a mask: it goes straight to the inverse STFT.
 *  - The second stem is mix - primary, in the waveform domain, after the primary is scaled by
 *    the model's `compensate` factor.
 *  - Chunk loop: chunk_size = hop * (dim_t - 1); trim = n_fft / 2; gen_size = chunk_size - 2 * trim;
 *    the mixture is padded with `trim` zeros at the head; the step is chunk_size - n_fft; every
 *    chunk is blended with a symmetric Hann window over its whole length and divided by the
 *    accumulated window.
 *
 * This object also owns the model download and the engine preference, so the UI card, the
 * dispatcher and the downloader cannot disagree about which file or which settings are in use.
 */
object MdxOnnxSeparator {

    const val MODEL_SAMPLE_RATE = 44100
    const val HOP_LENGTH = 1024
    private const val STREAM_FLUSH_BYTES = 16384
    private const val PREFS_NAME = "mdx_engine"
    private const val PREF_USE_MDX = "use_mdx_engine"
    private const val PREF_SELECTED_MODEL = "selected_model_id"
    private const val PREF_LAST_USED_MODEL = "last_used_model_id"

    /** The four headings the model picker walks, in the order it shows them. */
    const val MODEL_GROUP_VOCALS = "Vocals"
    const val MODEL_GROUP_KARAOKE = "Karaoke"
    const val MODEL_GROUP_INSTRUMENTAL = "Instrumental"
    const val MODEL_GROUP_REVERB = "Reverb"

    /**
     * The karaoke rows remove the lead vocal and keep the rest, so they are neither a vocals row
     * nor an instrumental one: their primary stem is Instruments and their secondary is Vocals,
     * exactly like an instrumental row. They are named here instead of guessed from the stems.
     */
    private val KARAOKE_IDS = setOf("uvr-mdxnet-kara2", "uvr-mdxnet-kara")

    /**
     * Which group one row belongs to, from what the model returns rather than from its name, so a
     * row added later lands somewhere sensible without a second list to keep in step.
     */
    fun categoryOf(spec: ModelSpec): String = when {
        spec.primaryStem == "Reverb" -> MODEL_GROUP_REVERB
        spec.id in KARAOKE_IDS -> MODEL_GROUP_KARAOKE
        spec.primaryStem == "Vocals" -> MODEL_GROUP_VOCALS
        else -> MODEL_GROUP_INSTRUMENTAL
    }

    /** Every extra row downloads from the same UVR release; only the file name changes. */
    private const val UVR_RELEASE_PREFIX =
        "https://github.com/TRvlvr/model_repo/releases/download/all_public_uvr_models/"

    /** One row per model file. Nothing here may be shared between models: n_fft is per file. */
    data class ModelSpec(
        val id: String,
        val fileName: String,
        val downloadUrl: String,
        val sizeBytes: Long,
        val nFft: Int,
        val dimF: Int,
        val dimT: Int,
        val compensate: Float,
        /** The stem the model itself returns, after it is scaled by [compensate]. */
        val primaryStem: String,
        /** The residual stem, the mixture minus the primary. */
        val secondaryStem: String,
        val spokenName: String,
        /** One plain sentence about what the two output files will contain. */
        val spokenResult: String
    )

    /**
     * UVR_MDXNET_KARA_2, re-exported by musetric as kara2.onnx (52,832,612 B).
     *
     * Measured off the graph: input `input` [1,4,2048,256] float32, output `output`
     * [1,4,2048,256] float32, opset 13. Its own model card gives the host contract: 44100 Hz
     * stereo, n_fft 5120, hop 1024, periodic Hann, frames centred with n_fft/2 of reflect
     * padding, the first 2048 of 2561 bins with bins 0-2 zeroed, planes
     * [left real, left imaginary, right real, right imaginary], 256 frames per chunk, and UVR's
     * compensation factor 1.065.
     *
     * It returns everything except the lead vocal, so the file called Instruments is the model
     * output and Vocals is the mixture minus it. Its card says it expects a vocal stem; on a full
     * mix it still removes the lead, which is the split this app needs, but the Instruments file
     * keeps the backing vocals.
     */
    val KARAOKE_MODEL = ModelSpec(
        id = "uvr-mdxnet-kara2",
        fileName = "kara2.onnx",
        downloadUrl = "https://huggingface.co/musetric/uvr-mdxnet-kara2-onnx/resolve/main/kara2.onnx",
        sizeBytes = 52_832_612L,
        nFft = 5120,
        dimF = 2048,
        dimT = 256,
        compensate = 1.065f,
        primaryStem = "Instruments",
        secondaryStem = "Vocals",
        spokenName = "Karaoke model",
        spokenResult = "Vocals is the lead vocal only. Instruments keeps the backing vocals."
    )

    /** UVR-MDX-NET-Voc_FT (66,762,490 B): n_fft 7680, dim_f 3072, dim_t 256, compensate 1.021. Returns the vocal. */
    val VOC_FT_MODEL = ModelSpec(
        id = "uvr-mdxnet-voc-ft",
        fileName = "UVR-MDX-NET-Voc_FT.onnx",
        downloadUrl = "https://github.com/TRvlvr/model_repo/releases/download/all_public_uvr_models/UVR-MDX-NET-Voc_FT.onnx",
        sizeBytes = 66_762_490L,
        nFft = 7680,
        dimF = 3072,
        dimT = 256,
        compensate = 1.021f,
        primaryStem = "Vocals",
        secondaryStem = "Instruments",
        spokenName = "Vocals model, large",
        spokenResult = "Vocals is the full vocal. Instruments is everything else."
    )

    /** UVR_MDXNET_9482 (29,704,436 B): n_fft 6144, dim_f 2048, dim_t 256, compensate 1.035. Returns the vocal. */
    val VOCALS_MODEL = ModelSpec(
        id = "uvr-mdxnet-9482",
        fileName = "UVR_MDXNET_9482.onnx",
        downloadUrl = "https://github.com/TRvlvr/model_repo/releases/download/all_public_uvr_models/UVR_MDXNET_9482.onnx",
        sizeBytes = 29_704_436L,
        nFft = 6144,
        dimF = 2048,
        dimT = 256,
        compensate = 1.035f,
        primaryStem = "Vocals",
        secondaryStem = "Instruments",
        spokenName = "Vocals model, small",
        spokenResult = "Vocals is the full vocal. Instruments is everything else."
    )

    /** UVR-MDX-NET-Inst_Main (52,786,726 B): n_fft 5120, dim_f 2048, dim_t 256, compensate 1.025. Returns the instrumental. */
    val INST_MAIN_MODEL = ModelSpec(
        id = "uvr-mdxnet-inst-main",
        fileName = "UVR-MDX-NET-Inst_Main.onnx",
        downloadUrl = "https://github.com/TRvlvr/model_repo/releases/download/all_public_uvr_models/UVR-MDX-NET-Inst_Main.onnx",
        sizeBytes = 52_786_726L,
        nFft = 5120,
        dimF = 2048,
        dimT = 256,
        compensate = 1.025f,
        primaryStem = "Instruments",
        secondaryStem = "Vocals",
        spokenName = "Instrumental model",
        spokenResult = "Instruments is the instrumental. Vocals is everything else, the whole vocal."
    )

    /** UVR-MDX-NET-Inst_HQ_4 (59,074,342 B): n_fft 5120, dim_f 2560, dim_t 256, compensate 1.019. Returns the instrumental. */
    val INST_HQ_4_MODEL = ModelSpec(
        id = "uvr-mdxnet-inst-hq-4",
        fileName = "UVR-MDX-NET-Inst_HQ_4.onnx",
        downloadUrl = "https://github.com/TRvlvr/model_repo/releases/download/all_public_uvr_models/UVR-MDX-NET-Inst_HQ_4.onnx",
        sizeBytes = 59_074_342L,
        nFft = 5120,
        dimF = 2560,
        dimT = 256,
        compensate = 1.019f,
        primaryStem = "Instruments",
        secondaryStem = "Vocals",
        spokenName = "Instrumental model, high quality",
        spokenResult = "Instruments is the instrumental. Vocals is everything else, the whole vocal."
    )

    /**
     * The rest of the two-stem models, one row per file from TRvlvr/model_repo, release
     * all_public_uvr_models. n_fft, dim_f, dim_t and compensate belong to the file, so a row is
     * only correct with its own numbers; the engine checks the graph against the row it is given.
     *
     * Only models that return a vocal or the instrumental are here. The drums, bass and other
     * models would be handed to the user as Vocals, and the crowd and reverb models are not stem
     * separators, so all of them are left out.
     */
    private val UVR_EXTRA_MODELS: List<ModelSpec> = listOf(
        ModelSpec(
            id = "uvr-kuielab-a-vocals",
            fileName = "kuielab_a_vocals.onnx",
            downloadUrl = UVR_RELEASE_PREFIX + "kuielab_a_vocals.onnx",
            sizeBytes = 29_703_204L,
            nFft = 6144,
            dimF = 2048,
            dimT = 512,
            compensate = 1.035f,
            primaryStem = "Vocals",
            secondaryStem = "Instruments",
            spokenName = "Kuielab A vocals",
            spokenResult = "Vocals is the full vocal. Instruments is everything else."
        ),
        ModelSpec(
            id = "uvr-kuielab-b-vocals",
            fileName = "kuielab_b_vocals.onnx",
            downloadUrl = UVR_RELEASE_PREFIX + "kuielab_b_vocals.onnx",
            sizeBytes = 29_703_204L,
            nFft = 6144,
            dimF = 2048,
            dimT = 256,
            compensate = 1.035f,
            primaryStem = "Vocals",
            secondaryStem = "Instruments",
            spokenName = "Kuielab B vocals",
            spokenResult = "Vocals is the full vocal. Instruments is everything else."
        ),
        ModelSpec(
            id = "uvr-mdxnet-1-9703",
            fileName = "UVR_MDXNET_1_9703.onnx",
            downloadUrl = UVR_RELEASE_PREFIX + "UVR_MDXNET_1_9703.onnx",
            sizeBytes = 29_704_436L,
            nFft = 6144,
            dimF = 2048,
            dimT = 256,
            compensate = 1.03f,
            primaryStem = "Vocals",
            secondaryStem = "Instruments",
            spokenName = "UVR MDX-Net 1 vocals",
            spokenResult = "Vocals is the full vocal. Instruments is everything else."
        ),
        ModelSpec(
            id = "uvr-mdxnet-2-9682",
            fileName = "UVR_MDXNET_2_9682.onnx",
            downloadUrl = UVR_RELEASE_PREFIX + "UVR_MDXNET_2_9682.onnx",
            sizeBytes = 29_704_436L,
            nFft = 6144,
            dimF = 2048,
            dimT = 256,
            compensate = 1.035f,
            primaryStem = "Vocals",
            secondaryStem = "Instruments",
            spokenName = "UVR MDX-Net 2 vocals",
            spokenResult = "Vocals is the full vocal. Instruments is everything else."
        ),
        ModelSpec(
            id = "uvr-mdxnet-3-9662",
            fileName = "UVR_MDXNET_3_9662.onnx",
            downloadUrl = UVR_RELEASE_PREFIX + "UVR_MDXNET_3_9662.onnx",
            sizeBytes = 29_704_436L,
            nFft = 6144,
            dimF = 2048,
            dimT = 256,
            compensate = 1.035f,
            primaryStem = "Vocals",
            secondaryStem = "Instruments",
            spokenName = "UVR MDX-Net 3 vocals",
            spokenResult = "Vocals is the full vocal. Instruments is everything else."
        ),
        ModelSpec(
            id = "uvr-mdxnet-kara",
            fileName = "UVR_MDXNET_KARA.onnx",
            downloadUrl = UVR_RELEASE_PREFIX + "UVR_MDXNET_KARA.onnx",
            sizeBytes = 29_704_436L,
            nFft = 6144,
            dimF = 2048,
            dimT = 256,
            compensate = 1.035f,
            primaryStem = "Instruments",
            secondaryStem = "Vocals",
            spokenName = "UVR MDX-Net karaoke",
            spokenResult = "Instruments is the instrumental. Vocals is everything else, the whole vocal."
        ),
        ModelSpec(
            id = "uvr-kim-vocal-1",
            fileName = "Kim_Vocal_1.onnx",
            downloadUrl = UVR_RELEASE_PREFIX + "Kim_Vocal_1.onnx",
            sizeBytes = 66_759_214L,
            nFft = 7680,
            dimF = 3072,
            dimT = 256,
            compensate = 1.043f,
            primaryStem = "Vocals",
            secondaryStem = "Instruments",
            spokenName = "Kim vocal 1",
            spokenResult = "Vocals is the full vocal. Instruments is everything else."
        ),
        ModelSpec(
            id = "uvr-kim-vocal-2",
            fileName = "Kim_Vocal_2.onnx",
            downloadUrl = UVR_RELEASE_PREFIX + "Kim_Vocal_2.onnx",
            sizeBytes = 66_759_214L,
            nFft = 7680,
            dimF = 3072,
            dimT = 256,
            compensate = 1.009f,
            primaryStem = "Vocals",
            secondaryStem = "Instruments",
            spokenName = "Kim vocal 2",
            spokenResult = "Vocals is the full vocal. Instruments is everything else."
        ),
        ModelSpec(
            id = "uvr-mdxnet-main",
            fileName = "UVR_MDXNET_Main.onnx",
            downloadUrl = UVR_RELEASE_PREFIX + "UVR_MDXNET_Main.onnx",
            sizeBytes = 66_759_214L,
            nFft = 7680,
            dimF = 3072,
            dimT = 256,
            compensate = 1.043f,
            primaryStem = "Vocals",
            secondaryStem = "Instruments",
            spokenName = "UVR MDX-Net main vocals",
            spokenResult = "Vocals is the full vocal. Instruments is everything else."
        ),
        ModelSpec(
            id = "uvr-mdxnet-inst-hq-5",
            fileName = "UVR-MDX-NET-Inst_HQ_5.onnx",
            downloadUrl = UVR_RELEASE_PREFIX + "UVR-MDX-NET-Inst_HQ_5.onnx",
            sizeBytes = 59_074_342L,
            nFft = 5120,
            dimF = 2560,
            dimT = 256,
            compensate = 1.01f,
            primaryStem = "Instruments",
            secondaryStem = "Vocals",
            spokenName = "Instrumental model, high quality 5",
            spokenResult = "Instruments is the instrumental. Vocals is everything else, the whole vocal."
        ),
        ModelSpec(
            id = "uvr-kim-inst",
            fileName = "Kim_Inst.onnx",
            downloadUrl = UVR_RELEASE_PREFIX + "Kim_Inst.onnx",
            sizeBytes = 66_759_214L,
            nFft = 7680,
            dimF = 3072,
            dimT = 256,
            compensate = 1.02f,
            primaryStem = "Instruments",
            secondaryStem = "Vocals",
            spokenName = "Kim instrumental",
            spokenResult = "Instruments is the instrumental. Vocals is everything else, the whole vocal."
        ),
        ModelSpec(
            id = "uvr-mdxnet-inst-1",
            fileName = "UVR-MDX-NET-Inst_1.onnx",
            downloadUrl = UVR_RELEASE_PREFIX + "UVR-MDX-NET-Inst_1.onnx",
            sizeBytes = 66_759_214L,
            nFft = 7680,
            dimF = 3072,
            dimT = 256,
            compensate = 1.045f,
            primaryStem = "Instruments",
            secondaryStem = "Vocals",
            spokenName = "Instrumental model 1",
            spokenResult = "Instruments is the instrumental. Vocals is everything else, the whole vocal."
        ),
        ModelSpec(
            id = "uvr-mdxnet-inst-2",
            fileName = "UVR-MDX-NET-Inst_2.onnx",
            downloadUrl = UVR_RELEASE_PREFIX + "UVR-MDX-NET-Inst_2.onnx",
            sizeBytes = 66_759_214L,
            nFft = 7680,
            dimF = 3072,
            dimT = 256,
            compensate = 1.035f,
            primaryStem = "Instruments",
            secondaryStem = "Vocals",
            spokenName = "Instrumental model 2",
            spokenResult = "Instruments is the instrumental. Vocals is everything else, the whole vocal."
        ),
        ModelSpec(
            id = "uvr-mdxnet-inst-3",
            fileName = "UVR-MDX-NET-Inst_3.onnx",
            downloadUrl = UVR_RELEASE_PREFIX + "UVR-MDX-NET-Inst_3.onnx",
            sizeBytes = 66_759_214L,
            nFft = 7680,
            dimF = 3072,
            dimT = 256,
            compensate = 1.028f,
            primaryStem = "Instruments",
            secondaryStem = "Vocals",
            spokenName = "Instrumental model 3",
            spokenResult = "Instruments is the instrumental. Vocals is everything else, the whole vocal."
        ),
        ModelSpec(
            id = "uvr-mdxnet-inst-hq-1",
            fileName = "UVR-MDX-NET-Inst_HQ_1.onnx",
            downloadUrl = UVR_RELEASE_PREFIX + "UVR-MDX-NET-Inst_HQ_1.onnx",
            sizeBytes = 66_759_214L,
            nFft = 6144,
            dimF = 3072,
            dimT = 256,
            compensate = 1.035f,
            primaryStem = "Instruments",
            secondaryStem = "Vocals",
            spokenName = "Instrumental model, high quality 1",
            spokenResult = "Instruments is the instrumental. Vocals is everything else, the whole vocal."
        ),
        ModelSpec(
            id = "uvr-mdxnet-inst-hq-2",
            fileName = "UVR-MDX-NET-Inst_HQ_2.onnx",
            downloadUrl = UVR_RELEASE_PREFIX + "UVR-MDX-NET-Inst_HQ_2.onnx",
            sizeBytes = 66_759_214L,
            nFft = 6144,
            dimF = 3072,
            dimT = 256,
            compensate = 1.033f,
            primaryStem = "Instruments",
            secondaryStem = "Vocals",
            spokenName = "Instrumental model, high quality 2",
            spokenResult = "Instruments is the instrumental. Vocals is everything else, the whole vocal."
        ),
        ModelSpec(
            id = "uvr-mdxnet-inst-hq-3",
            fileName = "UVR-MDX-NET-Inst_HQ_3.onnx",
            downloadUrl = UVR_RELEASE_PREFIX + "UVR-MDX-NET-Inst_HQ_3.onnx",
            sizeBytes = 66_759_214L,
            nFft = 6144,
            dimF = 3072,
            dimT = 256,
            compensate = 1.022f,
            primaryStem = "Instruments",
            secondaryStem = "Vocals",
            spokenName = "Instrumental model, high quality 3",
            spokenResult = "Instruments is the instrumental. Vocals is everything else, the whole vocal."
        ),
        ModelSpec(
            id = "uvr-reverb-hq-foxjoy",
            fileName = "Reverb_HQ_By_FoxJoy.onnx",
            downloadUrl = UVR_RELEASE_PREFIX + "Reverb_HQ_By_FoxJoy.onnx",
            sizeBytes = 66_780_123L,
            nFft = 6144,
            dimF = 3072,
            dimT = 512,
            compensate = 1.035f,
            primaryStem = "Reverb",
            secondaryStem = "Dry",
            spokenName = "Reverb model",
            spokenResult = "Reverb is the reverb only. Dry is the same track with the reverb taken out."
        ),
    )

    /** The picker walks this list. Adding a model is a row here, not a change in the card. */
    val MODELS: List<ModelSpec> = listOf(
        KARAOKE_MODEL,
        VOC_FT_MODEL,
        VOCALS_MODEL,
        INST_MAIN_MODEL,
        INST_HQ_4_MODEL
    ) + UVR_EXTRA_MODELS

    /** The 52 MB karaoke model is the default for two-stem runs. */
    val DEFAULT_MODEL: ModelSpec = KARAOKE_MODEL

    fun selectedModel(context: Context): ModelSpec = try {
        val id = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(PREF_SELECTED_MODEL, DEFAULT_MODEL.id)
        MODELS.firstOrNull { it.id == id } ?: DEFAULT_MODEL
    } catch (_: Throwable) {
        DEFAULT_MODEL
    }

    fun setSelectedModel(context: Context, spec: ModelSpec) {
        try {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putString(PREF_SELECTED_MODEL, spec.id).apply()
        } catch (_: Throwable) {
        }
    }

    /**
     * The model that last finished a run, or null before the first one. The picker offers it at
     * the top, so a model that turned out badly costs one tap to undo.
     */
    fun lastUsedModel(context: Context): ModelSpec? = try {
        val id = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(PREF_LAST_USED_MODEL, null)
        if (id == null) null else MODELS.firstOrNull { it.id == id }
    } catch (_: Throwable) {
        null
    }

    /** Remembers the model a run really used, so the picker can offer it back. */
    fun markModelUsed(context: Context, spec: ModelSpec) {
        try {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putString(PREF_LAST_USED_MODEL, spec.id).apply()
        } catch (_: Throwable) {
        }
    }

    fun indexOf(spec: ModelSpec): Int = MODELS.indexOfFirst { it.id == spec.id }.coerceAtLeast(0)

    fun nextModel(current: ModelSpec): ModelSpec = MODELS[(indexOf(current) + 1) % MODELS.size]

    /**
     * Peak memory for one chunk, from the graph's activation shape rather than the file size.
     *
     * Measured whole-process peaks on ONNX Runtime 1.23.2, CPU, one chunk: dim_f 2048 x dim_t 256
     * came in at 655, 955 and 973 MB; 2560 x 256 at 1180 MB; 3072 x 256 at 1389 and 1425 MB;
     * 2048 x 128 at 368 MB. The file size does not order those at all, the activation area does,
     * so the line below is fitted to the area and sits above every measurement: it predicts
     * 1138 MB for the 2048 x 256 shape (worst measured 973), 1348 for 2560 x 256 (1180), 1558 for
     * 3072 x 256 (1425) and 719 for 2048 x 128 (368). Over-predicting the small shapes is the
     * safe direction: it refuses a run that would have fitted, never one that would not.
     */
    fun estimatedPeakMb(spec: ModelSpec): Long =
        300L + (spec.dimF.toLong() * spec.dimT.toLong() * 160L) / 100_000L

    /**
     * The engine the last run actually used, in words a person hears: "the small MDX model, karaoke
     * model" or "the large AI model". The call sites announce this, so the message cannot claim an
     * engine that did not run.
     */
    @Volatile
    var lastEngineSpoken: String = "no engine"
        private set

    /** Plain-language note about the last run, for the diagnostic screen. */
    @Volatile
    var lastRunNote: String = ""
        private set

    @Volatile
    var lastChunkLabel: String = ""
        private set

    // ---------------------------------------------------------------- model files

    fun modelDirectory(context: Context): File = File(context.filesDir, "ai_models/mdx_net")

    fun modelFile(context: Context, spec: ModelSpec = DEFAULT_MODEL): File =
        File(modelDirectory(context), spec.fileName)

    fun isModelInstalled(context: Context, spec: ModelSpec = DEFAULT_MODEL): Boolean =
        modelProblem(context, spec) == null

    /**
     * Plain sentence about the model file on disk, or null when the whole file is there.
     *
     * The byte count has to match the row exactly. A download that stopped a byte short, or a row
     * whose size changed between builds, is a different file, and the only honest thing to do with
     * it is say so: the caller turns this into the message the user hears, and nothing falls
     * through to another separator without saying why.
     */
    fun modelProblem(context: Context, spec: ModelSpec = DEFAULT_MODEL): String? {
        val f = modelFile(context, spec)
        if (!f.isFile) {
            return "The " + spec.spokenName.lowercase() +
                " is not downloaded. Open the small model card and download it."
        }
        val got = f.length()
        if (got != spec.sizeBytes) {
            return "The " + spec.spokenName.lowercase() + " file is incomplete: " + got + " of " +
                spec.sizeBytes + " bytes. Download it again in the small model card."
        }
        return null
    }

    /**
     * True when the user has asked for the small model on a run of this shape: switched on, and
     * two stems. It says nothing about the file; [willUseSmallModel] adds the file check.
     */
    fun smallModelRequested(context: Context, mode: StemSeparationMode): Boolean =
        isEngineEnabled(context) && mode == StemSeparationMode.TWO_STEMS

    /**
     * True when the small model is what will really run: requested, and the whole file is there.
     * The call sites ask this so they do not depend on the RoFormer's model or switch, and so the
     * announcement can name the engine that actually ran.
     */
    fun willUseSmallModel(context: Context, mode: StemSeparationMode): Boolean =
        smallModelRequested(context, mode) && modelProblem(context, selectedModel(context)) == null

    fun installedModelFileOrNull(context: Context, spec: ModelSpec = DEFAULT_MODEL): File? =
        if (isModelInstalled(context, spec)) modelFile(context, spec) else null

    fun deleteModel(context: Context, spec: ModelSpec = DEFAULT_MODEL): Boolean {
        val f = modelFile(context, spec)
        File(modelDirectory(context), spec.fileName + ".part").delete()
        return try {
            !f.exists() || f.delete()
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Downloads one model file to the app's private storage. Plain HTTP with a byte counter so the
     * screen reader can hear progress, and a size check at the end: a truncated model would fail
     * much later, inside the inference session, where the message is useless.
     */
    fun downloadModel(
        context: Context,
        spec: ModelSpec = DEFAULT_MODEL,
        onProgress: (Float) -> Unit = {}
    ): File {
        val dir = modelDirectory(context)
        if (!dir.exists() && !dir.mkdirs()) {
            throw IllegalStateException("Cannot create the model folder: " + dir.absolutePath)
        }
        val target = File(dir, spec.fileName)
        val part = File(dir, spec.fileName + ".part")
        if (target.isFile && target.length() == spec.sizeBytes) {
            onProgress(1f)
            return target
        }
        if (part.exists()) part.delete()

        var connection: HttpURLConnection? = null
        try {
            connection = openFollowingRedirects(spec.downloadUrl)
            val code = connection.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("The model server answered " + code + ". Try again later.")
            }
            val total = connection.contentLengthLong
            var written = 0L
            BufferedInputStream(connection.inputStream).use { input ->
                BufferedOutputStream(FileOutputStream(part), 64 * 1024).use { output ->
                    val buf = ByteArray(64 * 1024)
                    var lastReported = -1
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        output.write(buf, 0, read)
                        written += read
                        val denom = if (total > 0) total else spec.sizeBytes
                        val pct = ((written.toFloat() / denom.toFloat()) * 100f).toInt()
                        if (pct != lastReported) {
                            lastReported = pct
                            onProgress((written.toFloat() / denom.toFloat()).coerceIn(0f, 0.99f))
                        }
                    }
                }
            }
            if (part.length() != spec.sizeBytes) {
                val got = part.length()
                part.delete()
                throw IllegalStateException(
                    "The model file came down as " + got + " bytes, expected " + spec.sizeBytes +
                        ". Download it again."
                )
            }
            if (target.exists()) target.delete()
            if (!part.renameTo(target)) {
                part.delete()
                throw IllegalStateException("Could not move the model file into place.")
            }
            onProgress(1f)
            return target
        } finally {
            try {
                connection?.disconnect()
            } catch (_: Throwable) {
            }
        }
    }

    private fun openFollowingRedirects(urlStr: String): HttpURLConnection {
        var current = urlStr
        var hops = 0
        while (hops < 8) {
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 30_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "AccessibleStudio/1.0")
                setRequestProperty("Accept", "*/*")
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IllegalStateException("The model server redirected without a target.")
                }
                current = if (location.startsWith("http")) location else URL(URL(current), location).toString()
                hops++
                continue
            }
            return conn
        }
        throw IllegalStateException("The model server redirected too many times.")
    }

    // ---------------------------------------------------------------- engine preference

    /**
     * On by default once the selected small model is on the phone, so downloading it is the whole
     * act of choosing it. An explicit switch off is remembered.
     */
    fun isEngineEnabled(context: Context): Boolean = try {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.contains(PREF_USE_MDX)) {
            prefs.getBoolean(PREF_USE_MDX, true)
        } else {
            isModelInstalled(context, selectedModel(context))
        }
    } catch (_: Throwable) {
        false
    }

    /** True when the choice was made explicitly, rather than inferred from what is installed. */
    fun hasExplicitEngineChoice(context: Context): Boolean = try {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).contains(PREF_USE_MDX)
    } catch (_: Throwable) {
        false
    }

    fun setEngineEnabled(context: Context, enabled: Boolean) {
        try {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putBoolean(PREF_USE_MDX, enabled).apply()
        } catch (_: Throwable) {
        }
    }

    // ---------------------------------------------------------------- dispatcher

    /**
     * Drop-in replacement for RoformerOnnxSeparator.separateToFiles with the same named
     * parameters. It picks the engine from the saved preference, so every existing call site
     * compiles and behaves exactly as before until the small model is switched on.
     */
    /**
     * The base name exactly as it appears in the file names the engine writes. The screen calls
     * this too, so the name it announces is the name on disk, character for character.
     */
    fun cleanBaseName(base: String): String =
        base.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "Track" }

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
        // Both call sites still pass this. The MDX models return a spectrum, not masks, so there is
        // no mask mean to report here; it is accepted and passed to the RoFormer path unchanged.
        onFirstChunkMasks: ((Float, Float) -> Unit)? = null,
        onProgress: (Float) -> Unit = {}
    ): Map<String, File> {
        val spec = selectedModel(context)
        // The small model stands on its own: its own file, its own switch, two stems. It no longer
        // waits for the RoFormer's model to be installed or for the RoFormer switch to be on.
        if (!smallModelRequested(context, mode)) {
            lastEngineSpoken = "the large AI model"
            lastRunNote = "Large model (RoFormer) engine"
            lastMaskSession = null
            lastMaskNote = "Music in vocals works with the small model only. Pick one in the small model card."
            return RoformerOnnxSeparator.separateToFiles(
                context = context,
                onnxFile = onnxFile,
                samples = samples,
                right = right,
                sampleRate = sampleRate,
                mode = mode,
                outputDir = outputDir,
                baseName = baseName,
                isCancelled = isCancelled,
                onFirstChunkMasks = onFirstChunkMasks,
                onProgress = onProgress
            )
        }
        // Asked for, but the file is not whole. Say so instead of quietly producing other stems:
        // a blind user cannot see a switch that lied to him.
        val problem = modelProblem(context, spec)
        if (problem != null) {
            lastEngineSpoken = "no engine"
            throw IllegalStateException(problem)
        }
        lastEngineSpoken = "the small MDX model, " + spec.spokenName.lowercase()
        val mdxFile = modelFile(context, spec)
        return separateWithMdx(
            context = context,
            spec = spec,
            onnxFile = mdxFile,
            samples = samples,
            right = right,
            sampleRate = sampleRate,
            outputDir = outputDir,
            baseName = baseName,
            isCancelled = isCancelled,
            onProgress = onProgress
        )
    }

    // ---------------------------------------------------------------- the engine

    /**
     * Two stems, always: [ModelSpec.primaryStem], which is what the model returns, and
     * [ModelSpec.secondaryStem], which is the mixture minus it. Which of the two is called Vocals
     * depends on the model: the vocals model returns the vocal, the karaoke model returns
     * everything except the lead vocal.
     */
    fun separateWithMdx(
        context: Context,
        spec: ModelSpec,
        onnxFile: File,
        samples: ShortArray,
        right: ShortArray?,
        sampleRate: Int,
        outputDir: File,
        baseName: String,
        isCancelled: () -> Boolean = { false },
        onProgress: (Float) -> Unit = {}
    ): Map<String, File> {
        if (!onnxFile.isFile || onnxFile.length() <= 0L) {
            throw IllegalStateException("The small model file is missing or incomplete.")
        }
        val needMb = estimatedPeakMb(spec)
        val availMb = availableMemoryMb(context)
        if (availMb in 0 until needMb) {
            throw IllegalStateException(
                "Not enough memory for the " + spec.spokenName + ". It needs about " + needMb +
                    " megabytes and the phone reports " + availMb + " megabytes free. " +
                    "Free some memory, or pick a smaller model in the small model card."
            )
        }
        if (!outputDir.exists()) outputDir.mkdirs()

        // Recorded here, not when the row is tapped: a model that was chosen but never ran is not
        // the one that "last finished a run", and the shortcut must not offer it as if it were.
        markModelUsed(context, spec)

        val safeSr = sampleRate.coerceIn(8000, 96000)
        val cleanBase = cleanBaseName(baseName)
        val primaryName = spec.primaryStem
        val secondaryName = spec.secondaryStem
        val stemNames = listOf(primaryName, secondaryName)
        val files = arrayOf(
            File(outputDir, cleanBase + "_" + primaryName.replace(" ", "_") + "_2stems.wav"),
            File(outputDir, cleanBase + "_" + secondaryName.replace(" ", "_") + "_2stems.wav")
        )
        val stereoOut = right != null && right.size == samples.size
        val outChannels = if (stereoOut) 2 else 1

        if (samples.isEmpty()) {
            for (f in files) {
                FileOutputStream(f).use { it.write(buildWavHeader(0L, safeSr, outChannels)) }
            }
            onProgress(1f)
            return linkedMapOf(stemNames[0] to files[0], stemNames[1] to files[1])
        }

        val streams = Array(2) { idx ->
            BufferedOutputStream(FileOutputStream(files[idx]), STREAM_FLUSH_BYTES).also {
                it.write(buildWavHeader(0L, safeSr, outChannels))
            }
        }
        val writtenSamples = LongArray(2)

        val nFft = spec.nFft
        val dimF = spec.dimF
        val dimT = spec.dimT
        val trim = nFft / 2
        val chunkSize = HOP_LENGTH * (dimT - 1)
        val genSize = chunkSize - 2 * trim
        val step = chunkSize - nFft
        if (step <= 0) {
            throw IllegalStateException("Model geometry is not usable: n_fft is too large for the frame count.")
        }
        val totalOrig = samples.size
        val ratioTo44 = MODEL_SAMPLE_RATE.toDouble() / safeSr.toDouble()
        val total44 = (totalOrig * ratioTo44).toInt().coerceAtLeast(1)
        val padZeros = genSize + trim - (total44 % genSize)
        val nPadded = trim.toLong() + total44.toLong() + padZeros.toLong()

        // The mask this run makes is kept on disk, so Music in vocals can sharpen it later
        // without running the model again. Nothing here is fatal: a run that cannot keep it
        // still writes the same two stems.
        val maskChunkCount = ((nPadded + step - 1) / step).toInt().coerceAtLeast(0)
        val maskSession = StemMaskStore.sessionFor(
            File(outputDir, StemMaskStore.FILE_NAME), dimF, dimT, maskChunkCount,
            primaryName == "Vocals"
        )
        // Every row with a vocal in the pair keeps its mask. On a karaoke or instrumental row
        // the kept mask is the instrumental's, and the control uses its complement.
        var maskNote: String? = if (primaryName == "Reverb") {
            "Music in vocals needs a vocal in the pair. This model returns " + primaryName +
                " and " + secondaryName + "."
        } else {
            null
        }
        if (maskNote == null) maskNote = StemMaskStore.unavailableReason(maskSession, outputDir)
        var maskWriter: StemMaskStore.Writer? = if (maskNote == null) {
            try {
                StemMaskStore.Writer(maskSession)
            } catch (t: Throwable) {
                maskNote = "The separation mask could not be written to the phone's cache."
                null
            }
        } else {
            null
        }
        val maskBytes = if (maskWriter != null) ByteArray(maskSession.recordBytes) else null
        // A run that keeps a mask leaves the previous one alone until it has one of its own.
        if (maskWriter == null) {
            lastMaskSession = null
            lastMaskNote = maskNote
        }

        val planeSize = dimF * dimT
        val inputFloats = FloatArray(4 * planeSize)
        val inputBytes = ByteBuffer.allocateDirect(4 * planeSize * 4).order(ByteOrder.nativeOrder())
        val inputBuf: FloatBuffer = inputBytes.asFloatBuffer()

        val fft = FourStepFft(nFft)
        val stftWindow = hannPeriodic(nFft)
        val blendWindow = FloatArray(chunkSize) { i ->
            (0.5 - 0.5 * cos(2.0 * PI * i / (chunkSize - 1))).toFloat()
        }
        val scratch = Scratch(nFft, chunkSize, dimF, dimT)

        val accLen = chunkSize + step
        val accL = FloatArray(accLen)
        val accR = FloatArray(accLen)
        val den = FloatArray(accLen)
        val rangeVoc = FloatArray(step + 2)
        val rangeInst = FloatArray(step + 2)
        val rangeVocR = FloatArray(step + 2)
        val rangeInstR = FloatArray(step + 2)
        val mixL = FloatArray(chunkSize)
        val mixR = FloatArray(chunkSize)
        val outL = FloatArray(chunkSize)
        val outR = FloatArray(chunkSize)

        var session: OrtSession? = null
        var sessionOptions: OrtSession.SessionOptions? = null
        val vocLimiter = PeakLimiter()
        val instLimiter = PeakLimiter()

        lastRunNote = "Small model (" + spec.fileName + "), n_fft " + nFft +
            ", " + spec.primaryStem + " from the model, " + spec.secondaryStem + " as the residual"

        try {
            val env = OrtEnvironment.getEnvironment()
            val opts = OrtSession.SessionOptions().apply {
                setIntraOpNumThreads(Runtime.getRuntime().availableProcessors().coerceIn(2, 4))
                setInterOpNumThreads(1)
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.NO_OPT)
            }
            sessionOptions = opts
            val ortSession = env.createSession(onnxFile.absolutePath, opts)
            session = ortSession

            val inputName = ortSession.inputNames.firstOrNull() ?: "input"
            val outputName = ortSession.outputNames.firstOrNull() ?: "output"
            val inInfo = ortSession.inputInfo[inputName]?.info as? TensorInfo
            val inShape = inInfo?.shape
            if (inShape != null && inShape.size == 4) {
                if (inShape[2] > 0 && inShape[2].toInt() != dimF) {
                    throw IllegalStateException(
                        "This model expects " + inShape[2] + " frequency bins but the engine was set up for " +
                            dimF + ". The model file and its settings row do not match."
                    )
                }
                if (inShape[3] > 0 && inShape[3].toInt() != dimT) {
                    throw IllegalStateException(
                        "This model expects " + inShape[3] + " frames but the engine was set up for " + dimT + "."
                    )
                }
                if (inShape[1] > 0 && inShape[1].toInt() != 4) {
                    throw IllegalStateException(
                        "This model expects " + inShape[1] + " input planes; the engine sends 4."
                    )
                }
            }

            val shape = longArrayOf(1L, 4L, dimF.toLong(), dimT.toLong())
            var accBase = 0L
            var nextOut = 0

            while (accBase < nPadded) {
                if (isCancelled()) throw CancellationException("Small model separation cancelled")
                lastChunkLabel = (accBase / step).toString() + "/" + ((nPadded + step - 1) / step).toString()

                // The padded mixture slice for this chunk: `trim` zeros, the signal, then zeros.
                for (i in 0 until chunkSize) {
                    val p = accBase + i - trim
                    val idx = p.toInt()
                    mixL[i] = if (idx in 0 until total44) sampleAt44k(samples, safeSr, totalOrig, idx) else 0f
                    if (stereoOut) {
                        mixR[i] = if (idx in 0 until total44) {
                            sampleAt44k(right!!, safeSr, totalOrig, idx)
                        } else 0f
                    }
                }
                if (!stereoOut) System.arraycopy(mixL, 0, mixR, 0, chunkSize)

                java.util.Arrays.fill(inputFloats, 0f)
                stftInto(mixL, fft, stftWindow, scratch, dimF, dimT, inputFloats, 0, planeSize)
                stftInto(mixR, fft, stftWindow, scratch, dimF, dimT, inputFloats, 2 * planeSize, planeSize)
                zeroLowestBins(inputFloats, planeSize, dimT)

                inputBuf.clear()
                inputBuf.put(inputFloats)
                inputBuf.rewind()

                var inputTensor: OnnxTensor? = null
                var result: OrtSession.Result? = null
                try {
                    inputTensor = OnnxTensor.createTensor(env, inputBuf, shape)
                    result = ortSession.run(mapOf(inputName to inputTensor))
                    val outTensor = result[outputName].orElse(null) as? OnnxTensor
                        ?: (result.firstOrNull()?.value as? OnnxTensor)
                        ?: throw IllegalStateException("The small model returned nothing.")
                    val outBuf = outTensor.floatBuffer
                    val needed = 4 * planeSize
                    if (outBuf.capacity() < needed) {
                        throw IllegalStateException(
                            "The small model returned " + outBuf.capacity() + " values, expected " + needed + "."
                        )
                    }
                    val writerNow = maskWriter
                    val bytesNow = maskBytes
                    if (writerNow != null && bytesNow != null) {
                        try {
                            StemMaskStore.buildChunkMask(
                                inputFloats, outBuf, dimF, dimT, maskSession.halfBins, bytesNow
                            )
                            writerNow.append(bytesNow)
                        } catch (t: Throwable) {
                            maskNote = "The separation mask could not be kept for this track."
                            writerNow.abort()
                            maskWriter = null
                        }
                    }
                    istftFrom(outBuf, 0, 1, fft, stftWindow, scratch, dimF, dimT, planeSize, outL)
                    istftFrom(outBuf, 2, 3, fft, stftWindow, scratch, dimF, dimT, planeSize, outR)
                } finally {
                    try {
                        result?.close()
                    } catch (_: Throwable) {
                    }
                    try {
                        inputTensor?.close()
                    } catch (_: Throwable) {
                    }
                }

                for (i in 0 until chunkSize) {
                    val w = blendWindow[i]
                    accL[i] += outL[i] * w
                    accR[i] += outR[i] * w
                    den[i] += w
                }

                // Everything before accBase + step is final now: the next chunk's window is zero there.
                val flushFrom = accBase
                val flushTo = accBase + step
                val origStart = (flushFrom - trim).toInt()
                val origEnd = (flushTo - trim).toInt()
                val lo = origStart.coerceAtLeast(0)
                val hi = origEnd.coerceAtMost(total44)
                var count = 0
                for (p in lo until hi) {
                    val local = (p + trim - accBase).toInt()
                    val d = den[local]
                    val voc = if (d > 1e-9f) accL[local] / d else 0f
                    val compensated = voc * spec.compensate
                    rangeVoc[count] = compensated
                    rangeInst[count] = sampleAt44k(samples, safeSr, totalOrig, p) - compensated
                    count++
                }
                // The right channel's stem is written as the same shape, resampled on its own.
                if (stereoOut) {
                    for (p in lo until hi) {
                        val local = (p + trim - accBase).toInt()
                        val d = den[local]
                        val voc = if (d > 1e-9f) accR[local] / d else 0f
                        val compensated = voc * spec.compensate
                        val k = p - lo
                        rangeVocR[k] = compensated
                        rangeInstR[k] = sampleAt44k(right!!, safeSr, totalOrig, p) - compensated
                    }
                }

                if (count > 0) {
                    vocLimiter.limit(rangeVoc, if (stereoOut) rangeVocR else null, count)
                    instLimiter.limit(rangeInst, if (stereoOut) rangeInstR else null, count)
                    val written = writeResampledRange(
                        streams = streams,
                        writtenSamples = writtenSamples,
                        safeSr = safeSr,
                        totalOrig = totalOrig,
                        nextOutRef = nextOut,
                        rangeStart44 = lo,
                        count = count,
                        vocL = rangeVoc,
                        instL = rangeInst,
                        vocR = if (stereoOut) rangeVocR else null,
                        instR = if (stereoOut) rangeInstR else null,
                        stereo = stereoOut
                    )
                    nextOut = written
                }

                System.arraycopy(accL, step, accL, 0, accLen - step)
                System.arraycopy(accR, step, accR, 0, accLen - step)
                System.arraycopy(den, step, den, 0, accLen - step)
                java.util.Arrays.fill(accL, accLen - step, accLen, 0f)
                java.util.Arrays.fill(accR, accLen - step, accLen, 0f)
                java.util.Arrays.fill(den, accLen - step, accLen, 0f)
                accBase += step

                onProgress((accBase.toFloat() / nPadded.toFloat()).coerceIn(0.02f, 0.99f))
            }

            for (sIdx in 0 until 2) {
                streams[sIdx].flush()
                streams[sIdx].close()
                patchWavHeaderSizes(files[sIdx], writtenSamples[sIdx] * 2L * outChannels)
            }
            val finishedWriter = maskWriter
            maskWriter = null
            val covered = if (finishedWriter != null) finishedWriter.finish() else 0
            if (covered > 0) {
                lastMaskSession = maskSession
                lastMaskNote = if (covered >= maskSession.chunkCount) {
                    null
                } else {
                    "The separation mask covers only the first " + covered + " of " +
                        maskSession.chunkCount + " parts of this track. Preview works on that " +
                        "part; Use this needs a complete one. Run the separation again to make " +
                        "a complete mask."
                }
            } else {
                lastMaskSession = null
                if (maskNote == null) {
                    maskNote = "The separation mask could not be written for this track."
                }
                lastMaskNote = maskNote
            }
            onProgress(1f)
            return linkedMapOf(stemNames[0] to files[0], stemNames[1] to files[1])
        } catch (oom: OutOfMemoryError) {
            cleanupFiles(files)
            throw IllegalStateException(
                "Out of memory while running the small model. Free some memory and try again."
            )
        } catch (ce: CancellationException) {
            cleanupFiles(files)
            throw ce
        } catch (t: Throwable) {
            cleanupFiles(files)
            throw t
        } finally {
            try {
                maskWriter?.abort()
            } catch (_: Throwable) {
            }
            maskWriter = null
            // Every path that leaves no mask leaves a reason as well, never a blank.
            if (lastMaskSession == null && lastMaskNote == null) {
                lastMaskNote = "The separation mask was not kept for this run. Run the separation " +
                    "again to make one."
            }
            for (sIdx in 0 until 2) {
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
        }
    }

    private class Scratch(val nFft: Int, val chunkSize: Int, val dimF: Int, val dimT: Int) {
        val re = FloatArray(nFft)
        val im = FloatArray(nFft)
        val olaRe = FloatArray((dimT - 1) * HOP_LENGTH + nFft)
        val olaEnv = FloatArray((dimT - 1) * HOP_LENGTH + nFft)
        val specRe = FloatArray(dimF)
        val specIm = FloatArray(dimF)
    }

    /** Peaks are limited at this level, half a decibel under full scale. */
    private const val LIMIT_THRESHOLD = 0.9441f

    /**
     * A peak limiter for the two stem files: the peaks a hard clamp would have flattened are
     * scaled down instead, so the waveform keeps its shape.
     *
     * It looks two milliseconds ahead, so the gain is already down when the peak arrives, and it
     * recovers over a tenth of a second. Where nothing goes over minus half a decibel the gain
     * stays exactly one and not a single sample is touched, which is why a file that peaks below
     * the threshold comes out identical.
     */
    private class PeakLimiter {
        private var target = FloatArray(0)
        private var gain = 1f
        private val lookAhead = (MODEL_SAMPLE_RATE * 2 / 1000).coerceAtLeast(1)
        private val release = kotlin.math.exp(-1.0 / (0.1 * MODEL_SAMPLE_RATE)).toFloat()

        fun limit(left: FloatArray, right: FloatArray?, count: Int) {
            if (count <= 0) return
            if (target.size < count) target = FloatArray(count)
            var over = false
            for (i in 0 until count) {
                var mag = kotlin.math.abs(left[i])
                if (right != null) {
                    val r = kotlin.math.abs(right[i])
                    if (r > mag) mag = r
                }
                if (mag > LIMIT_THRESHOLD) {
                    target[i] = LIMIT_THRESHOLD / mag
                    over = true
                } else {
                    target[i] = 1f
                }
            }
            if (!over && gain >= 1f) return
            for (i in 0 until count) {
                val t = target[i]
                if (t < 1f) {
                    var j = i - 1
                    val stop = (i - lookAhead).coerceAtLeast(0)
                    while (j >= stop && target[j] > t) {
                        target[j] = t
                        j--
                    }
                }
            }
            for (i in 0 until count) {
                val want = target[i]
                gain = if (want < gain) want else gain + (1f - gain) * (1f - release)
                if (gain > 1f) gain = 1f
                if (gain < 1f) {
                    left[i] = left[i] * gain
                    if (right != null) right[i] = right[i] * gain
                }
            }
        }
    }


    /** Free memory in megabytes, 0 when the system reports low memory, -1 when it cannot be read. */
    private fun availableMemoryMb(context: Context): Long {
        return try {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return -1L
            val info = ActivityManager.MemoryInfo()
            am.getMemoryInfo(info)
            if (info.lowMemory) 0L else info.availMem / (1024L * 1024L)
        } catch (_: Throwable) {
            -1L
        }
    }

    private fun sampleAt44k(src: ShortArray, srcRate: Int, totalOrig: Int, idx44: Int): Float {
        if (srcRate == MODEL_SAMPLE_RATE) {
            return if (idx44 in 0 until totalOrig) src[idx44] / 32767f else 0f
        }
        val pos = idx44.toDouble() * srcRate.toDouble() / MODEL_SAMPLE_RATE.toDouble()
        val i0 = floor(pos).toInt().coerceIn(0, totalOrig - 1)
        val i1 = (i0 + 1).coerceAtMost(totalOrig - 1)
        val frac = (pos - i0).toFloat()
        return (src[i0] + (src[i1] - src[i0]) * frac) / 32767f
    }

    /**
     * Converts the finished 44.1 kHz range to the project's sample rate and writes both stems.
     * Interpolation stays inside one range; the seam costs at most one sample every ~6 seconds.
     */
    private fun writeResampledRange(
        streams: Array<BufferedOutputStream>,
        writtenSamples: LongArray,
        safeSr: Int,
        totalOrig: Int,
        nextOutRef: Int,
        rangeStart44: Int,
        count: Int,
        vocL: FloatArray,
        instL: FloatArray,
        vocR: FloatArray?,
        instR: FloatArray?,
        stereo: Boolean
    ): Int {
        var o = nextOutRef
        var wrote = 0
        while (o < totalOrig) {
            val srcPos = o.toDouble() * MODEL_SAMPLE_RATE.toDouble() / safeSr.toDouble()
            val i0 = floor(srcPos).toInt()
            if (i0 >= rangeStart44 + count) break
            val k0 = (i0 - rangeStart44).coerceIn(0, count - 1)
            val k1 = if (k0 + 1 < count) k0 + 1 else k0
            val frac = if (i0 < rangeStart44) 0f else (srcPos - i0).toFloat()
            val vL = vocL[k0] + (vocL[k1] - vocL[k0]) * frac
            val iL = instL[k0] + (instL[k1] - instL[k0]) * frac
            val vR = if (stereo && vocR != null) vocR[k0] + (vocR[k1] - vocR[k0]) * frac else vL
            val iR = if (stereo && instR != null) instR[k0] + (instR[k1] - instR[k0]) * frac else iL
            if (stereo) {
                writeStereoFrame(streams[0], vL, vR)
                writeStereoFrame(streams[1], iL, iR)
                writtenSamples[0] += 1
                writtenSamples[1] += 1
            } else {
                writeMonoFrame(streams[0], vL)
                writeMonoFrame(streams[1], iL)
                writtenSamples[0] += 1
                writtenSamples[1] += 1
            }
            wrote++
            o++
        }
        return o
    }

    // ---------------------------------------------------------------- STFT / iSTFT

    private fun hannPeriodic(n: Int): FloatArray = FloatArray(n) { i ->
        (0.5 - 0.5 * cos(2.0 * PI * i / n)).toFloat()
    }

    private fun reflectIndex(idx: Int, size: Int): Int {
        if (size <= 1) return 0
        var i = idx
        var guard = 0
        while ((i < 0 || i >= size) && guard < 8) {
            if (i < 0) i = -i
            if (i >= size) i = (size - 1) * 2 - i
            guard++
        }
        return i.coerceIn(0, size - 1)
    }

    /**
     * Forward STFT of one chunk into two planes (real and imaginary), each (dimF, dimT).
     * Centred: frame t covers samples [t*hop - nFft/2, ...) with reflection outside the chunk.
     */
    private fun stftInto(
        src: FloatArray,
        fft: FourStepFft,
        window: FloatArray,
        scratch: Scratch,
        dimF: Int,
        dimT: Int,
        out: FloatArray,
        reBase: Int,
        planeSize: Int
    ) {
        val nFft = fft.n
        val half = nFft / 2
        val imBase = reBase + planeSize
        for (t in 0 until dimT) {
            val center = t * HOP_LENGTH - half
            for (k in 0 until nFft) {
                scratch.re[k] = src[reflectIndex(center + k, src.size)] * window[k]
                scratch.im[k] = 0f
            }
            fft.forward(scratch.re, scratch.im)
            for (f in 0 until dimF) {
                out[reBase + f * dimT + t] = scratch.re[f]
                out[imBase + f * dimT + t] = scratch.im[f]
            }
        }
    }

    /** Bins 0, 1 and 2 are zeroed in all four planes, as UVR does (mdx.py:621). */
    private fun zeroLowestBins(data: FloatArray, planeSize: Int, dimT: Int) {
        for (plane in 0 until 4) {
            val base = plane * planeSize
            for (f in 0 until 3) {
                val row = base + f * dimT
                for (t in 0 until dimT) data[row + t] = 0f
            }
        }
    }

    /**
     * Inverse STFT of one channel from the model's output planes. Bins above dim_f are zeroed,
     * the spectrum is mirrored into a full Hermitian spectrum, and the overlap-add is divided by
     * the window envelope, exactly as torch.istft does.
     */
    private fun istftFrom(
        src: FloatBuffer,
        rePlane: Int,
        imPlane: Int,
        fft: FourStepFft,
        window: FloatArray,
        scratch: Scratch,
        dimF: Int,
        dimT: Int,
        planeSize: Int,
        out: FloatArray
    ) {
        val nFft = fft.n
        val nBins = nFft / 2 + 1
        val half = nFft / 2
        java.util.Arrays.fill(scratch.olaRe, 0f)
        java.util.Arrays.fill(scratch.olaEnv, 0f)
        val reBase = rePlane * planeSize
        val imBase = imPlane * planeSize
        for (t in 0 until dimT) {
            for (k in 0 until nFft) {
                scratch.re[k] = 0f
                scratch.im[k] = 0f
            }
            for (f in 0 until dimF) {
                val vRe = src.get(reBase + f * dimT + t)
                val vIm = src.get(imBase + f * dimT + t)
                scratch.re[f] = vRe
                scratch.im[f] = vIm
            }
            for (f in 1 until nBins) {
                val mirror = nFft - f
                if (mirror < nFft) {
                    scratch.re[mirror] = scratch.re[f]
                    scratch.im[mirror] = -scratch.im[f]
                }
            }
            fft.inverse(scratch.re, scratch.im)
            val base = t * HOP_LENGTH
            for (k in 0 until nFft) {
                scratch.olaRe[base + k] += scratch.re[k] * window[k]
                scratch.olaEnv[base + k] += window[k] * window[k]
            }
        }
        for (i in 0 until (dimT - 1) * HOP_LENGTH) {
            val env = scratch.olaEnv[i + half]
            out[i] = if (env > 1e-9f) scratch.olaRe[i + half] / env else 0f
        }
    }

    // ---------------------------------------------------------------- four-step FFT

    /**
     * FFT of length n = n1 * n2 where n1 is the largest power of two dividing n and n2 is the
     * small remainder (7680 = 512 * 15, 5120 = 1024 * 5). The n1 dimension uses radix-2
     * butterflies; the n2 dimension is a direct DFT, which is cheaper than a general mixed-radix
     * stage at these sizes. None of the MDX n_fft values is a power of two, which is why the
     * separator's own radix-2 FFT cannot be reused.
     */
    private class FourStepFft(val n: Int) {
        private val n1: Int
        private val n2: Int
        private val bitRev: IntArray
        private val cosR: FloatArray
        private val sinR: FloatArray
        private val cosN: FloatArray
        private val sinN: FloatArray
        private val cosN2: FloatArray
        private val sinN2: FloatArray
        private val tmpRe: FloatArray
        private val tmpIm: FloatArray
        private val colRe: FloatArray
        private val colIm: FloatArray
        private val resRe: FloatArray
        private val resIm: FloatArray

        init {
            var a = 1
            while (n % (a * 2) == 0) a *= 2
            n1 = a
            n2 = n / a
            bitRev = IntArray(n1)
            var j = 0
            for (i in 1 until n1) {
                var bit = n1 shr 1
                while (j and bit != 0) {
                    j = j xor bit
                    bit = bit shr 1
                }
                j = j xor bit
                bitRev[i] = j
            }
            cosR = FloatArray(n1 / 2) { k -> cos(2.0 * PI * k / n1).toFloat() }
            sinR = FloatArray(n1 / 2) { k -> sin(2.0 * PI * k / n1).toFloat() }
            cosN = FloatArray(n) { k -> cos(2.0 * PI * k / n).toFloat() }
            sinN = FloatArray(n) { k -> sin(2.0 * PI * k / n).toFloat() }
            cosN2 = FloatArray(n2) { k -> cos(2.0 * PI * k / n2).toFloat() }
            sinN2 = FloatArray(n2) { k -> sin(2.0 * PI * k / n2).toFloat() }
            tmpRe = FloatArray(maxOf(n1, n2))
            tmpIm = FloatArray(maxOf(n1, n2))
            colRe = FloatArray(n)
            colIm = FloatArray(n)
            resRe = FloatArray(n)
            resIm = FloatArray(n)
        }

        fun forward(re: FloatArray, im: FloatArray) = transform(re, im, -1f, false)

        fun inverse(re: FloatArray, im: FloatArray) = transform(re, im, 1f, true)

        private fun transform(re: FloatArray, im: FloatArray, sign: Float, scale: Boolean) {
            if (n2 == 1) {
                radix2(re, im, n, sign)
                if (scale) {
                    val inv = 1f / n
                    for (i in 0 until n) {
                        re[i] *= inv
                        im[i] *= inv
                    }
                }
                return
            }
            // A: DFT over the n1 dimension for each n2 column. Index of x[n1*n2 + n2].
            for (col in 0 until n2) {
                for (k in 0 until n1) {
                    tmpRe[k] = re[k * n2 + col]
                    tmpIm[k] = im[k * n2 + col]
                }
                radix2(tmpRe, tmpIm, n1, sign)
                for (k in 0 until n1) {
                    re[k * n2 + col] = tmpRe[k]
                    im[k * n2 + col] = tmpIm[k]
                }
            }
            // B: twiddle W_n^{k1 * n2}.
            for (k1 in 1 until n1) {
                for (col in 1 until n2) {
                    val idx = (k1 * col) % n
                    val wr = cosN[idx]
                    val wi = sinN[idx] * sign
                    val at = k1 * n2 + col
                    val r = re[at]
                    val i = im[at]
                    re[at] = r * wr - i * wi
                    im[at] = r * wi + i * wr
                }
            }
            // C: direct DFT over the n2 dimension for each k1.
            for (k1 in 0 until n1) {
                val base = k1 * n2
                for (k2 in 0 until n2) {
                    var sr = 0f
                    var si = 0f
                    for (jj in 0 until n2) {
                        val ang = (jj * k2) % n2
                        val wr = cosN2[ang]
                        val wi = sinN2[ang] * sign
                        val r = re[base + jj]
                        val i = im[base + jj]
                        sr += r * wr - i * wi
                        si += r * wi + i * wr
                    }
                    tmpRe[k2] = sr
                    tmpIm[k2] = si
                }
                for (k2 in 0 until n2) {
                    re[base + k2] = tmpRe[k2]
                    im[base + k2] = tmpIm[k2]
                }
            }
            // D: X[k2*n1 + k1] = D[k1*n2 + k2].
            for (k1 in 0 until n1) {
                for (k2 in 0 until n2) {
                    resRe[k2 * n1 + k1] = re[k1 * n2 + k2]
                    resIm[k2 * n1 + k1] = im[k1 * n2 + k2]
                }
            }
            if (scale) {
                val inv = 1f / n
                for (i in 0 until n) {
                    re[i] = resRe[i] * inv
                    im[i] = resIm[i] * inv
                }
            } else {
                System.arraycopy(resRe, 0, re, 0, n)
                System.arraycopy(resIm, 0, im, 0, n)
            }
        }

        private fun radix2(re: FloatArray, im: FloatArray, size: Int, sign: Float) {
            for (i in 1 until size) {
                val j = bitRev[i]
                if (i < j) {
                    val tr = re[i]; re[i] = re[j]; re[j] = tr
                    val ti = im[i]; im[i] = im[j]; im[j] = ti
                }
            }
            var len = 2
            while (len <= size) {
                val half = len shr 1
                val stride = size / len
                var start = 0
                while (start < size) {
                    for (k in 0 until half) {
                        val tIdx = k * stride
                        val wR = cosR[tIdx]
                        val wI = sinR[tIdx] * sign
                        val i0 = start + k
                        val i1 = i0 + half
                        val uR = re[i0]
                        val uI = im[i0]
                        val vR = re[i1] * wR - im[i1] * wI
                        val vI = re[i1] * wI + im[i1] * wR
                        re[i0] = uR + vR
                        im[i0] = uI + vI
                        re[i1] = uR - vR
                        im[i1] = uI - vI
                    }
                    start += len
                }
                len = len shl 1
            }
        }
    }

    // ---------------------------------------------------------------- WAV output

    private fun softClipSample(value: Float): Short {
        val clipped = when {
            value > 1f -> 1f
            value < -1f -> -1f
            else -> value
        }
        if (clipped.isNaN()) return 0
        return (clipped * 32767f).toInt().coerceIn(-32767, 32767).toShort()
    }

    private fun writeMonoFrame(out: BufferedOutputStream, sample: Float) {
        val s = softClipSample(sample).toInt()
        out.write(s and 0xFF)
        out.write((s ushr 8) and 0xFF)
    }

    private fun writeStereoFrame(out: BufferedOutputStream, left: Float, right: Float) {
        val l = softClipSample(left).toInt()
        val r = softClipSample(right).toInt()
        out.write(l and 0xFF)
        out.write((l ushr 8) and 0xFF)
        out.write(r and 0xFF)
        out.write((r ushr 8) and 0xFF)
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

    private fun cleanupFiles(files: Array<File>) {
        for (f in files) {
            try {
                if (f.exists()) f.delete()
            } catch (_: Throwable) {
            }
        }
    }

    // ---------------------------------------------------------------- Music in vocals

    /** The mask the last run kept, and the reason it kept none when it did not. */
    @Volatile
    var lastMaskSession: StemMaskStore.Session? = null
        private set

    @Volatile
    var lastMaskNote: String? = null
        private set

    /** One rebuild from a kept mask: files when it wrote them, samples when it only listened. */
    data class MaskRender(val files: Map<String, File>?, val pcm: ShortArray?, val keptFraction: Double)

    /** Forgets the kept mask. The screen calls this when the Stem Extractor is closed. */
    fun dropMask() {
        StemMaskStore.delete(lastMaskSession)
        lastMaskSession = null
        lastMaskNote = null
    }

    /** Which chunk covers the playhead, so a listen costs one chunk and not the whole track. */
    fun chunkIndexAt(spec: ModelSpec, sampleRate: Int, totalSamples: Int, positionMs: Long): Int {
        val safeSr = sampleRate.coerceIn(8000, 96000)
        val trim = spec.nFft / 2
        val chunkSize = HOP_LENGTH * (spec.dimT - 1)
        val genSize = chunkSize - 2 * trim
        val step = chunkSize - spec.nFft
        if (step <= 0 || totalSamples <= 0) return 0
        val total44 = ((totalSamples.toLong() * MODEL_SAMPLE_RATE.toLong()) / safeSr.toLong())
            .toInt().coerceAtLeast(1)
        val padZeros = genSize + trim - (total44 % genSize)
        val chunkCount = ((trim.toLong() + total44.toLong() + padZeros.toLong() + step - 1) / step)
            .toInt().coerceAtLeast(1)
        val pos44 = ((positionMs.coerceAtLeast(0L) * MODEL_SAMPLE_RATE.toLong()) / 1000L).toInt()
        return ((pos44 + trim) / step).coerceIn(0, chunkCount - 1)
    }

    /**
     * Rebuilds the two stems from the mask the last run kept, with the mask raised to [power]: a
     * higher power keeps only the bins the model was sure of and hands the rest of that energy to
     * the instrumental file.
     *
     * When the model's first file is the instrumental the stored mask is the instrumental's, so
     * its complement is used and the vocal is the part the model did not keep.
     *
     * [chunkRange] limits the work to some chunks and, with no [targets], returns that part's vocal
     * as samples at 44.1 kHz for a listen from memory. With [targets] it writes both files, beside
     * the old pair and into place only when both are whole. Geometry, blending, compensation and
     * resampling are the separation's own, so nothing else about the stems moves.
     */
    fun renderMask(
        spec: ModelSpec,
        session: StemMaskStore.Session,
        samples: ShortArray,
        right: ShortArray?,
        sampleRate: Int,
        power: Float,
        chunkRange: IntRange? = null,
        targets: List<File>? = null,
        isCancelled: () -> Boolean = { false },
        onProgress: (Float) -> Unit = {},
        onEstimate: (Int) -> Unit = {}
    ): MaskRender {
        if (session.dimF != spec.dimF || session.dimT != spec.dimT) {
            throw IllegalStateException("The kept mask belongs to another model. Run the separation again.")
        }
        if (targets != null && targets.size != 2) {
            throw IllegalStateException("Music in vocals needs the two stem files this run wrote.")
        }
        val reader = StemMaskStore.open(session)
            ?: throw IllegalStateException(
                "The mask for this track is not on the phone any more. Run the separation again."
            )
        val safeSr = sampleRate.coerceIn(8000, 96000)
        val nFft = spec.nFft
        val dimF = spec.dimF
        val dimT = spec.dimT
        val trim = nFft / 2
        val chunkSize = HOP_LENGTH * (dimT - 1)
        val genSize = chunkSize - 2 * trim
        val step = chunkSize - nFft
        val totalOrig = samples.size
        val total44 = ((totalOrig.toLong() * MODEL_SAMPLE_RATE.toLong()) / safeSr.toLong())
            .toInt().coerceAtLeast(1)
        val padZeros = genSize + trim - (total44 % genSize)
        val nPadded = trim.toLong() + total44.toLong() + padZeros.toLong()
        val chunkCount = ((nPadded + step - 1) / step).toInt().coerceAtLeast(0)
        if (chunkCount != session.chunkCount) {
            throw IllegalStateException("The kept mask does not match this track. Run the separation again.")
        }
        val covered = reader.coveredChunks.coerceIn(0, chunkCount)
        if (covered <= 0) {
            throw IllegalStateException(
                "The kept mask holds no part of this track. Run the separation again."
            )
        }
        if (targets != null && covered < chunkCount) {
            throw IllegalStateException(
                "The kept mask covers only the first " + covered + " of " + chunkCount +
                    " parts of this track, so both files cannot be rebuilt. Run the separation again."
            )
        }
        val last = (if (targets != null) chunkCount else covered) - 1
        val firstChunk = (chunkRange?.first ?: 0).coerceIn(0, last)
        val lastChunk = (chunkRange?.last ?: last).coerceIn(firstChunk, last)
        val writing = targets != null
        val dir = targets?.get(0)?.parentFile ?: File(".")
        val temps = if (writing) arrayOf(
            File(dir, targets!![0].name + ".resharpen.tmp"),
            File(dir, targets!![1].name + ".resharpen.tmp")
        ) else null

        val planeSize = dimF * dimT
        val inputFloats = FloatArray(4 * planeSize)
        val maskedBytes = ByteBuffer.allocateDirect(4 * planeSize * 4).order(ByteOrder.nativeOrder())
        val maskedBuf: FloatBuffer = maskedBytes.asFloatBuffer()
        val gains = if (session.vocalFirst) {
            StemMaskStore.gainTable(power)
        } else {
            StemMaskStore.complementGainTable(power)
        }
        val reference = if (session.vocalFirst) {
            StemMaskStore.gainTable(1f)
        } else {
            StemMaskStore.complementGainTable(1f)
        }
        val maskBytes = ByteArray(session.recordBytes)

        val fft = FourStepFft(nFft)
        val stftWindow = hannPeriodic(nFft)
        val blendWindow = FloatArray(chunkSize) { i ->
            (0.5 - 0.5 * cos(2.0 * PI * i / (chunkSize - 1))).toFloat()
        }
        val scratch = Scratch(nFft, chunkSize, dimF, dimT)

        val accLen = chunkSize + step
        val accL = FloatArray(accLen)
        val accR = FloatArray(accLen)
        val den = FloatArray(accLen)
        val rangeVoc = FloatArray(step + 2)
        val rangeInst = FloatArray(step + 2)
        val rangeVocR = FloatArray(step + 2)
        val rangeInstR = FloatArray(step + 2)
        val mixL = FloatArray(chunkSize)
        val mixR = FloatArray(chunkSize)
        val outL = FloatArray(chunkSize)
        val outR = FloatArray(chunkSize)
        val collected = if (writing) null else FloatArray((lastChunk - firstChunk + 1) * (step + 2))
        val stereoOut = right != null && right.size == samples.size
        val outChannels = if (stereoOut) 2 else 1

        val streams = if (writing) Array(2) { idx ->
            BufferedOutputStream(FileOutputStream(temps!![idx]), STREAM_FLUSH_BYTES).also {
                it.write(buildWavHeader(0L, safeSr, outChannels))
            }
        } else null
        val writtenSamples = LongArray(2)
        var kept = 0.0
        var before = 0.0
        var collectedAt = 0
        var nextOut = 0
        var accBase = firstChunk.toLong() * step
        var chunkIndex = firstChunk
        val vocLimiter = PeakLimiter()
        val instLimiter = PeakLimiter()
        val startedAt = System.currentTimeMillis()
        try {
            while (chunkIndex <= lastChunk) {
                if (isCancelled()) throw CancellationException("Music in vocals cancelled")
                lastChunkLabel = (chunkIndex + 1).toString() + "/" + chunkCount.toString()
                for (i in 0 until chunkSize) {
                    val idx = (accBase + i - trim).toInt()
                    val live = idx in 0 until total44
                    mixL[i] = if (live) sampleAt44k(samples, safeSr, totalOrig, idx) else 0f
                    mixR[i] = if (live && stereoOut) sampleAt44k(right!!, safeSr, totalOrig, idx) else 0f
                }
                if (!stereoOut) System.arraycopy(mixL, 0, mixR, 0, chunkSize)

                java.util.Arrays.fill(inputFloats, 0f)
                stftInto(mixL, fft, stftWindow, scratch, dimF, dimT, inputFloats, 0, planeSize)
                stftInto(mixR, fft, stftWindow, scratch, dimF, dimT, inputFloats, 2 * planeSize, planeSize)
                zeroLowestBins(inputFloats, planeSize, dimT)

                if (!reader.read(chunkIndex, maskBytes)) {
                    throw IllegalStateException(
                        "The kept mask stops before the end of this track. Run the separation again."
                    )
                }
                val share = StemMaskStore.applyMask(
                    inputFloats, maskBytes, dimF, dimT, session.halfBins, gains, reference, maskedBuf
                )
                kept += share * step
                before += step.toDouble()

                maskedBuf.rewind()
                istftFrom(maskedBuf, 0, 1, fft, stftWindow, scratch, dimF, dimT, planeSize, outL)
                istftFrom(maskedBuf, 2, 3, fft, stftWindow, scratch, dimF, dimT, planeSize, outR)

                for (i in 0 until chunkSize) {
                    val w = blendWindow[i]
                    accL[i] += outL[i] * w
                    accR[i] += outR[i] * w
                    den[i] += w
                }

                val lo = (accBase - trim).toInt().coerceAtLeast(0)
                val hi = (accBase + step - trim).toInt().coerceAtMost(total44)
                var count = 0
                for (p in lo until hi) {
                    val local = (p + trim - accBase).toInt()
                    val d = den[local]
                    val vL = (if (d > 1e-9f) accL[local] / d else 0f) * spec.compensate
                    val vR = (if (d > 1e-9f) accR[local] / d else 0f) * spec.compensate
                    rangeVoc[count] = vL
                    rangeInst[count] = sampleAt44k(samples, safeSr, totalOrig, p) - vL
                    rangeVocR[count] = vR
                    rangeInstR[count] = if (stereoOut) {
                        sampleAt44k(right!!, safeSr, totalOrig, p) - vR
                    } else {
                        0f
                    }
                    count++
                }
                if (count > 0) {
                    vocLimiter.limit(rangeVoc, if (stereoOut) rangeVocR else null, count)
                    instLimiter.limit(rangeInst, if (stereoOut) rangeInstR else null, count)
                    if (writing) {
                        nextOut = writeResampledRange(
                            streams!!, writtenSamples, safeSr, totalOrig, nextOut, lo, count,
                            rangeVoc, rangeInst,
                            if (stereoOut) rangeVocR else null,
                            if (stereoOut) rangeInstR else null,
                            stereoOut
                        )
                    } else if (collected != null) {
                        for (k in 0 until count) {
                            val v = if (stereoOut) (rangeVoc[k] + rangeVocR[k]) * 0.5f else rangeVoc[k]
                            if (collectedAt < collected.size) collected[collectedAt++] = v
                        }
                    }
                }

                System.arraycopy(accL, step, accL, 0, accLen - step)
                System.arraycopy(accR, step, accR, 0, accLen - step)
                System.arraycopy(den, step, den, 0, accLen - step)
                java.util.Arrays.fill(accL, accLen - step, accLen, 0f)
                java.util.Arrays.fill(accR, accLen - step, accLen, 0f)
                java.util.Arrays.fill(den, accLen - step, accLen, 0f)
                accBase += step
                chunkIndex++
                onProgress(((chunkIndex - firstChunk).toFloat() /
                    (lastChunk - firstChunk + 1).toFloat()).coerceIn(0.02f, 0.99f))
                if (chunkIndex == firstChunk + 1 && lastChunk > firstChunk) {
                    val perChunk = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
                    onEstimate(((perChunk * (lastChunk - firstChunk + 1)) / 1000L).toInt().coerceAtLeast(1))
                }
            }

            val share = if (before > 0.0) (kept / before).coerceIn(0.0, 4.0) else 1.0
            if (!writing) {
                // A chunk on its own has no neighbouring frames to finish its two ends.
                val from = nFft
                val to = if (collected == null) 0 else (collectedAt - nFft).coerceAtMost(collectedAt)
                if (collected == null || to <= from) return MaskRender(null, ShortArray(0), share)
                val pcm = ShortArray(to - from)
                for (i in from until to) {
                    pcm[i - from] = (collected[i] * 32767f).coerceIn(-32768f, 32767f).toInt().toShort()
                }
                return MaskRender(null, pcm, share)
            }

            val outStreams = streams!!
            val tempFiles = temps!!
            val outTargets = targets!!
            for (sIdx in 0 until 2) {
                outStreams[sIdx].flush()
                outStreams[sIdx].close()
                patchWavHeaderSizes(tempFiles[sIdx], writtenSamples[sIdx] * 2L * outChannels)
            }
            for (sIdx in 0 until 2) {
                val target = outTargets[sIdx]
                val old = File(dir, target.name + ".resharpen.old")
                try {
                    if (old.exists()) old.delete()
                } catch (_: Throwable) {
                }
                if (target.exists() && !target.renameTo(old)) {
                    throw IllegalStateException("The old stem file could not be moved aside.")
                }
                if (!tempFiles[sIdx].renameTo(target)) {
                    try {
                        old.renameTo(target)
                    } catch (_: Throwable) {
                    }
                    throw IllegalStateException("The new stem file could not be put in place.")
                }
                try {
                    old.delete()
                } catch (_: Throwable) {
                }
            }
            onProgress(1f)
            return MaskRender(
                files = linkedMapOf(spec.primaryStem to outTargets[0], spec.secondaryStem to outTargets[1]),
                pcm = null,
                keptFraction = share
            )
        } catch (oom: OutOfMemoryError) {
            cleanupFiles(temps ?: arrayOf<File>())
            throw IllegalStateException("Out of memory while rebuilding the stems. Free some memory and try again.")
        } catch (ce: CancellationException) {
            cleanupFiles(temps ?: arrayOf<File>())
            throw ce
        } catch (t: Throwable) {
            cleanupFiles(temps ?: arrayOf<File>())
            throw t
        } finally {
            if (streams != null) {
                for (sIdx in 0 until 2) {
                    try {
                        streams[sIdx].close()
                    } catch (_: Throwable) {
                    }
                }
            }
            reader.close()
        }
    }
}
