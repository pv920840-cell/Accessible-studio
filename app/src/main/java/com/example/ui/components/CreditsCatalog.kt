package com.example.ui.components

import com.example.audio.MdxOnnxSeparator
import com.example.audio.RoformerModelManager

/**
 * Who made the AI models and the components this app uses, and under what license.
 *
 * The model rows are built from [MdxOnnxSeparator.MODELS], the same list the picker walks, so a
 * model that can be downloaded cannot be missing from the Credits screen. The developer and the
 * license come from the publisher's own page, never from memory: where a publisher states no
 * license at all, the row says exactly that instead of guessing one.
 *
 * TalkBack: every row is one sentence, starting with the person who made it.
 * [CreditEntry.spokenSummary] builds that sentence and the screen shows the same text, so what is
 * read out and what is written down cannot drift apart.
 */
data class CreditEntry(
    val title: String,
    val developer: String,
    val license: String,
    val sourceUrl: String,
    val note: String = "",
    val modelId: String = ""
) {
    /** The row as one sentence: who made it, the thing, its license, then the short note. */
    fun spokenSummary(): String {
        val sentence = StringBuilder()
        sentence.append(developer)
        sentence.append(". ")
        sentence.append(title)
        sentence.append(". ")
        if (license == CreditsCatalog.NO_LICENSE_STATED) {
            sentence.append("The publisher states no license.")
        } else {
            sentence.append("License: ")
            sentence.append(license)
            sentence.append(".")
        }
        if (note.isNotBlank()) {
            sentence.append(" ")
            sentence.append(note)
        }
        return sentence.toString()
    }

    /** The site name alone, so a button can be understood without hearing a whole address. */
    fun sourceHost(): String = sourceUrl
        .removePrefix("https://")
        .removePrefix("http://")
        .substringBefore("/")
}

/**
 * The credit list, in the order the screen shows it. No license here is a guess: each row has the
 * one its publisher states, and a publisher who states none gets [NO_LICENSE_STATED].
 */
object CreditsCatalog {

    /** The honest value for a model whose publisher declares no license at all. */
    const val NO_LICENSE_STATED = "no license stated by the publisher"

    const val REPO_CREDITS_URL =
        "https://github.com/pv920840-cell/Accessible-studio/blob/main/CREDITS.md"
    const val REPO_LICENSES_URL =
        "https://github.com/pv920840-cell/Accessible-studio/blob/main/THIRD_PARTY_LICENSES.md"

    private const val UVR_SET_PAGE =
        "https://github.com/TRvlvr/model_repo/releases/tag/all_public_uvr_models"
    private const val UVR_PROJECT_PAGE = "https://github.com/Anjok07/ultimatevocalremovergui"
    /** UVR records no author for a file of its own family, only its core developers as a pair. */
    private const val UVR_DEVELOPERS = "Anjok07 and aufr33, UVR's core developers"

    private data class ModelCredit(
        val developer: String,
        val license: String,
        val sourceUrl: String,
        val note: String
    )

    private val KARA2 = ModelCredit(
        developer = "musetric",
        license = "MIT",
        sourceUrl = "https://huggingface.co/musetric/uvr-mdxnet-kara2-onnx",
        note = "UVR's KARA 2 karaoke model, exported to ONNX by musetric, who declares it MIT."
    )
    private val KUIELAB = ModelCredit(
        developer = "KUIELab and Woosung Choi",
        license = NO_LICENSE_STATED,
        sourceUrl = UVR_SET_PAGE,
        note = "The MDX-Net network behind it is MIT; these weights state no license."
    )
    /** UVR's README lists "Kim Vocal 1 and 2, Kim Inst" under this name. */
    private val KIM = ModelCredit(
        developer = "Kimberley Jensen",
        license = NO_LICENSE_STATED,
        sourceUrl = UVR_SET_PAGE,
        note = ""
    )
    /** UVR's README credits "de-echo, de-reverb and denoise models" to this handle. */
    private val FOXJOY = ModelCredit(
        developer = "FoxJoy",
        license = NO_LICENSE_STATED,
        sourceUrl = UVR_SET_PAGE,
        note = ""
    )
    private val UVR_SET = ModelCredit(
        developer = UVR_DEVELOPERS,
        license = NO_LICENSE_STATED,
        sourceUrl = UVR_SET_PAGE,
        note = ""
    )

    /**
     * The developer of one model file, by the file itself. Every name is one the source records:
     * UVR's README names Kimberley Jensen for the Kim models and FoxJoy for the reverb models, and
     * says its core developers trained the rest of its own collection, which is why those rows
     * name Anjok07 and aufr33. A file from a family not listed here still gets a credit line, with
     * its own download address as the source, rather than a wrong name.
     */
    private fun creditFor(spec: MdxOnnxSeparator.ModelSpec): ModelCredit {
        val fileName = spec.fileName
        return when {
            fileName == "kara2.onnx" -> KARA2
            fileName.startsWith("kuielab") -> KUIELAB
            fileName.startsWith("Kim_") -> KIM
            fileName.startsWith("Reverb_HQ_By_FoxJoy") -> FOXJOY
            spec.downloadUrl.contains("TRvlvr/model_repo") -> UVR_SET
            else -> ModelCredit(
                developer = "the publisher of this file",
                license = NO_LICENSE_STATED,
                sourceUrl = spec.downloadUrl,
                note = "The source page is the publisher's own page for this model."
            )
        }
    }

    /** The large model first, then the small ones in the order the picker shows them. */
    val MODEL_ENTRIES: List<CreditEntry> = listOf(
        CreditEntry(
            title = "AI model, the large one",
            developer = "musetric",
            license = "Apache 2.0",
            sourceUrl = RoformerModelManager.PINNED_MODEL_SOURCE_URL,
            note = "Musetric's own Apache-2.0 ONNX export, distilled from Aname's Mel-Band Roformer Duality, and its lead and backing split distilled from UVR MDX-Net KARA 2 by Anjok07 and contributors.",
            modelId = "mel-band-roformer-duality-kara2-student"
        )
    ) + MdxOnnxSeparator.MODELS.map { spec ->
        val credit = creditFor(spec)
        CreditEntry(
            title = spec.spokenName,
            developer = credit.developer,
            license = credit.license,
            sourceUrl = credit.sourceUrl,
            note = credit.note,
            modelId = spec.id
        )
    }

    val COMPONENT_ENTRIES: List<CreditEntry> = listOf(
        CreditEntry(
            title = "DPDFNet speech enhancement model",
            developer = "Ceva-IP",
            license = "Apache 2.0",
            sourceUrl = "https://huggingface.co/Ceva-IP/DPDFNet",
            note = "The 48 kHz spectrum model used by the Noise Reduction panel when DPDFNet is chosen. It ships inside the app and runs on the phone."
        ),
        CreditEntry(
            title = "GTCRN speech enhancement model",
            developer = "the GTCRN authors",
            license = "MIT",
            sourceUrl = "https://github.com/infinity-man/browser-noise-free-mic",
            note = "The smaller 48 kHz spectrum model used by the Noise Reduction panel when GTCRN is chosen. It ships inside the app and runs on the phone."
        ),
        CreditEntry(
            title = "ONNX Runtime for Android",
            developer = "Microsoft",
            license = "MIT",
            sourceUrl = "https://github.com/microsoft/onnxruntime",
            note = "Runs the AI models on the phone."
        ),
        CreditEntry(
            title = "Ultimate Vocal Remover's MDX-Net engine",
            developer = "Anjok07 and the UVR contributors",
            license = "MIT",
            sourceUrl = UVR_PROJECT_PAGE,
            note = "The two-stem engine follows UVR's own code for the spectrogram, the chunk loop and the model settings."
        ),
        CreditEntry(
            title = "Jetpack Compose, AndroidX and Material 3",
            developer = "Google and the Android Open Source Project",
            license = "Apache 2.0",
            sourceUrl = "https://developer.android.com/jetpack/androidx",
            note = "The screens, buttons and dialogs are built with these."
        ),
        CreditEntry(
            title = "Kotlin and kotlinx.coroutines",
            developer = "JetBrains",
            license = "Apache 2.0",
            sourceUrl = "https://github.com/JetBrains/kotlin",
            note = "The language the app is written in, and the library that keeps long work off the screen."
        ),
        CreditEntry(
            title = "Opus encoder (libopus)",
            developer = "Xiph.Org, Skype Limited and the Opus contributors, packaged for Android by axet",
            license = "BSD 3-Clause for libopus, LGPL 3.0 for the Android wrapper",
            sourceUrl = "https://opus-codec.org",
            note = "Makes the Opus file when you export as Opus, on phones old and new."
        ),
        CreditEntry(
            title = "LAME MP3 encoder",
            developer = "The LAME developers, packaged for Android by axet",
            license = "GNU Lesser General Public License 3.0",
            sourceUrl = "https://gitlab.com/axet/android-lame",
            note = "Makes the MP3 file when you export as MP3."
        ),
        CreditEntry(
            title = "DeepFilterNet3 speech de-noise model",
            developer = "The DeepFilterNet project, Hendrik Schroter and contributors",
            license = "Apache License 2.0, or the MIT license, at your choice",
            sourceUrl = "https://github.com/Rikorose/DeepFilterNet",
            note = "Cleans speech in the Guided De-Noise panel as the Voice Cleaner."
        )
    )

    val SPECIAL_THANKS: List<String> = listOf(
        "With thanks to Hemant Singhal, who makes Hemant Video Editor. The interface ideas behind the time sliders and the list layout came from that app. No code from it is used here.",
        "Anjok07, aufr33 and TRvlvr, and the model makers of the Ultimate Vocal Remover community: Kim, FoxJoy, KUIELab and Woosung Choi.",
        "musetric, for the Mel-Band RoFormer student model and the ONNX karaoke export.",
        "Aname, for the Mel-Band Roformer Duality model the student is distilled from.",
        "Phil Wang, known as lucidrains, and the ByteDance researchers, for the Mel-Band RoFormer architecture.",
        "Roman Solovyev, known as ZFTurbo, for the training and reference code these networks are built on.",
        "Microsoft, for ONNX Runtime.",
        "Everyone who reported a bug or asked for a tool through the community group."
    )

    val ALL: List<CreditEntry> = MODEL_ENTRIES + COMPONENT_ENTRIES

    /** "24 AI models and 4 components", for the sentence the screen opens with. */
    fun countsSentence(): String =
        MODEL_ENTRIES.size.toString() + " AI models and " +
            COMPONENT_ENTRIES.size.toString() + " components"
}
