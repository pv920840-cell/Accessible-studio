package com.example

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.audio.AiStemModelState
import com.example.audio.RoformerModelManager
import com.example.audio.RoformerOnnxSeparator
import com.example.audio.StemSeparationMode
import com.example.ui.components.MusicRebalancePanel
import com.example.ui.components.StudioUserGuideContent
import com.example.ui.theme.AccessibleStudioTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoformerAiStemModelTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        RoformerModelManager.deleteModel(context)
    }

    @After
    fun tearDown() {
        RoformerModelManager.deleteModel(context)
    }

    @Test
    fun parseHuggingFaceTreeJson_extractsOnnxAndDataFiles_prefersLfsSize() {
        val sampleJson = """
            [
              {"type":"file","path":".gitattributes","size":1519},
              {"type":"file","path":"README.md","size":2400},
              {"type":"file","path":"config.yaml","size":842},
              {"type":"file","path":"duality_kara2_student_core_t1100.onnx","size":190000,"lfs":{"size":1240000}},
              {"type":"file","path":"duality_kara2_student_core_t1100.onnx.data","size":130,"lfs":{"size":462000000}}
            ]
        """.trimIndent()

        val catalog = RoformerModelManager.parseHuggingFaceTreeJson(
            repoId = "musetric/mel-band-roformer-duality-kara2-student-onnx",
            jsonPayload = sampleJson
        )
        assertNotNull(catalog)
        requireNotNull(catalog)
        assertEquals(3, catalog.files.size)
        assertEquals(462_000_000L + 1_240_000L + 842L, catalog.totalSizeBytes)
        assertTrue(catalog.files.any {
            it.fileName == "duality_kara2_student_core_t1100.onnx" &&
                it.downloadUrl == "https://huggingface.co/musetric/mel-band-roformer-duality-kara2-student-onnx/resolve/main/duality_kara2_student_core_t1100.onnx"
        })
        assertTrue(catalog.files.any { it.fileName == "duality_kara2_student_core_t1100.onnx.data" })
    }

    @Test
    fun parseHuggingFaceTreeJson_returnsNullWhenNoOnnxPresent() {
        val pytorchOnlyJson = """
            [
              {"type":"file","path":"model.safetensors","size":464000000},
              {"type":"file","path":"config.yaml","size":900}
            ]
        """.trimIndent()

        val catalog = RoformerModelManager.parseHuggingFaceTreeJson(
            repoId = "musetric/mel-band-roformer-duality-kara2-student",
            jsonPayload = pytorchOnlyJson
        )
        assertNull(catalog)
    }

    @Test
    fun modelInstallState_andDeleteLifecycle_workCleanly() {
        assertTrue(RoformerModelManager.getInstalledState(context) is AiStemModelState.NotDownloaded)

        val dir = RoformerModelManager.getModelDirectory(context)
        dir.mkdirs()
        // Partial .part file must not trigger Ready state
        File(dir, "model.onnx.part").writeBytes(byteArrayOf(1, 2, 3, 4))
        assertTrue(RoformerModelManager.getInstalledState(context) is AiStemModelState.NotDownloaded)

        // Write valid .onnx + .onnx.data + manifest
        val onnx = File(dir, "duality_kara2_student_core_t1100.onnx").apply { writeBytes(ByteArray(128) { 7 }) }
        val data = File(dir, "duality_kara2_student_core_t1100.onnx.data").apply { writeBytes(ByteArray(256) { 9 }) }
        File(dir, "model_ready.json").writeText(
            """
            {
              "repoId": "musetric/mel-band-roformer-duality-kara2-student-onnx",
              "onnxFile": "${onnx.name}",
              "files": [
                {"name": "${onnx.name}", "sizeBytes": ${onnx.length()}},
                {"name": "${data.name}", "sizeBytes": ${data.length()}}
              ]
            }
            """.trimIndent()
        )

        val ready = RoformerModelManager.getInstalledState(context)
        assertTrue(ready is AiStemModelState.Ready)
        require(ready is AiStemModelState.Ready)
        assertEquals(384L, ready.totalSizeBytes)
        assertEquals(onnx.absolutePath, ready.onnxFile.absolutePath)

        val afterDelete = RoformerModelManager.deleteModel(context)
        assertTrue(afterDelete is AiStemModelState.NotDownloaded)
        assertFalse(dir.exists())
    }

    @Test
    fun parseHuggingFaceTreeJson_selectsPrimaryVariantInSubdirectory() {
        val nestedJson = """
            [
              {"type":"file","path":"onnx/model_fp16.onnx","size":500000,"lfs":{"size":500000}},
              {"type":"file","path":"onnx/duality_kara2_student_core_t1100.onnx","size":6230015,"lfs":{"size":6230015}},
              {"type":"file","path":"onnx/duality_kara2_student_core_t1100.onnx.data","size":130,"lfs":{"size":235400588}},
              {"type":"file","path":"config.yaml","size":842}
            ]
        """.trimIndent()

        val catalog = RoformerModelManager.parseHuggingFaceTreeJson(
            repoId = "musetric/mel-band-roformer-duality-kara2-student-onnx",
            jsonPayload = nestedJson
        )
        assertNotNull(catalog)
        requireNotNull(catalog)
        assertTrue(catalog.files.any { it.fileName == "duality_kara2_student_core_t1100.onnx" })
        assertTrue(catalog.files.any { it.fileName == "duality_kara2_student_core_t1100.onnx.data" })
        assertFalse(catalog.files.any { it.fileName == "model_fp16.onnx" })
    }

    @Test
    fun getInstalledState_rejectsSmallOnnxMissingCompanionDataFile() {
        val dir = RoformerModelManager.getModelDirectory(context)
        dir.mkdirs()
        // Small .onnx (<20 MB) without companion .onnx.data must fail validation cleanly
        File(dir, "duality_kara2_student_core_t1100.onnx").writeBytes(ByteArray(128) { 7 })
        val state = RoformerModelManager.getInstalledState(context)
        assertTrue("Expected Error when .onnx.data missing, got $state", state is AiStemModelState.Error)
    }

    @Test
    fun stftIstftRoundTrip_andComplexMaskMath_reconstructSignalAccurately() {
        val frames = 20
        val sampleCount = frames * RoformerOnnxSeparator.HOP_LENGTH
        val input = FloatArray(sampleCount) { i ->
            0.6f * sin(2.0 * PI * 440.0 * i / RoformerOnnxSeparator.MODEL_SAMPLE_RATE).toFloat()
        }
        val reconstructed = RoformerOnnxSeparator.stftIstftRoundTrip(input, frames)
        assertEquals(sampleCount, reconstructed.size)

        // Ignore small edge taper at very first/last hop and assert crisp interior fidelity
        var maxErr = 0f
        for (i in RoformerOnnxSeparator.N_FFT until (sampleCount - RoformerOnnxSeparator.N_FFT)) {
            val err = abs(input[i] - reconstructed[i])
            if (err > maxErr) maxErr = err
        }
        assertTrue("STFT->iSTFT interior max error too high: $maxErr", maxErr < 0.02f)

        // Verify complex mask decomposition with (2 * bin + ch) packing:
        // mask0 = 0.75 + 0i (vocals), mask1 = 0.25 + 0i (backing ratio)
        val repr = FloatArray(2 * RoformerOnnxSeparator.FREQ_BINS * frames * 2)
        RoformerOnnxSeparator.stftMonoToStereoRepr(input, frames, repr)
        val maskStride = 2 * RoformerOnnxSeparator.FREQ_BINS * frames * 2
        val masks = FloatArray(maskStride * 2)
        for (b in 0 until RoformerOnnxSeparator.FREQ_BINS) {
            for (ch in 0 until 2) {
                for (t in 0 until frames) {
                    val cell = ((2 * b + ch) * frames + t) * 2
                    masks[cell] = 0.75f
                    masks[cell + 1] = 0f
                    masks[maskStride + cell] = 0.25f
                    masks[maskStride + cell + 1] = 0f
                }
            }
        }
        val leadOut = FloatArray(sampleCount)
        val backOut = FloatArray(sampleCount)
        val instOut = FloatArray(sampleCount)
        RoformerOnnxSeparator.decodeRoformerMasksToTimeDomain(
            stftRepr = repr,
            maskBuffer = FloatBuffer.wrap(masks),
            maskShape = longArrayOf(2L, 2050L, frames.toLong(), 2L),
            timeFrames = frames,
            chunkMono44k = input,
            vocalsOut44k = leadOut,
            backingOut44k = backOut,
            instOut44k = instOut
        )

        val mid = sampleCount / 2
        assertTrue("Lead vocal energy should exceed backing with 0.25 ratio", abs(leadOut[mid]) + 0.01f >= abs(backOut[mid]))
        // Check additive conservation: lead + backing + instrumental == original input
        val sumErr = abs((leadOut[mid] + backOut[mid] + instOut[mid]) - input[mid])
        assertTrue("Stem conservation residual too large: $sumErr", sumErr < 1e-4f)
    }

    @Test(expected = RoformerOnnxSeparator.ModelLoadException::class)
    fun decodeRoformerMasksToTimeDomain_throwsOnAllNaNMasks() {
        val frames = 10
        val sampleCount = frames * RoformerOnnxSeparator.HOP_LENGTH
        val input = FloatArray(sampleCount) { 0.1f }
        val repr = FloatArray(2 * RoformerOnnxSeparator.FREQ_BINS * frames * 2)
        val nanMasks = FloatArray(2 * 2 * RoformerOnnxSeparator.FREQ_BINS * frames * 2) { Float.NaN }
        RoformerOnnxSeparator.decodeRoformerMasksToTimeDomain(
            stftRepr = repr,
            maskBuffer = FloatBuffer.wrap(nanMasks),
            maskShape = longArrayOf(2L, 2050L, frames.toLong(), 2L),
            timeFrames = frames,
            chunkMono44k = input,
            vocalsOut44k = FloatArray(sampleCount),
            backingOut44k = FloatArray(sampleCount),
            instOut44k = FloatArray(sampleCount)
        )
    }

}
