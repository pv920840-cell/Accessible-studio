package com.example.ui.components

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.accessibility.AccessibilityHelper
import com.example.audio.AiStemModelState
import com.example.audio.MdxOnnxSeparator
import com.example.audio.RoformerModelManager
import com.example.audio.StemSeparationMode
import kotlinx.coroutines.launch
import java.io.File

/** The bytes the card promises before the download starts, from the manager's own constant. */
private const val LARGE_MODEL_BYTES = RoformerModelManager.PINNED_MODEL_TOTAL_BYTES

private fun largeModelSizeWords(): String {
    val mb = LARGE_MODEL_BYTES / (1024L * 1024L)
    return "about " + mb.toString() + " megabytes, that is " + LARGE_MODEL_BYTES.toString() + " bytes"
}

/**
 * What a Separate press will actually run, and why it cannot run at all.
 *
 * One place decides this so the two Stem Extractor screens cannot disagree: the small model when
 * its switch is on, the large AI model when it is off, and a plain sentence when the one that was
 * asked for is not on the phone.
 */
data class StemRunPlan(
    val mode: StemSeparationMode,
    val onnxFile: File?,
    val blockedReason: String?,
    val spokenEngine: String
)

fun planStemRun(context: Context, smallModelOn: Boolean): StemRunPlan {
    if (smallModelOn) {
        return StemRunPlan(
            mode = StemSeparationMode.TWO_STEMS,
            onnxFile = MdxOnnxSeparator.modelFile(context),
            blockedReason = MdxOnnxSeparator.modelProblem(context, MdxOnnxSeparator.selectedModel(context)),
            spokenEngine = "the small model"
        )
    }
    val state = RoformerModelManager.getInstalledState(context)
    if (state is AiStemModelState.Ready) {
        return StemRunPlan(
            mode = StemSeparationMode.THREE_STEMS,
            onnxFile = state.onnxFile,
            blockedReason = null,
            spokenEngine = "the large AI model"
        )
    }
    return StemRunPlan(
        mode = StemSeparationMode.THREE_STEMS,
        onnxFile = null,
        blockedReason = "The large AI model is not downloaded. Open the large AI model card and tap " +
            "Download, " + largeModelSizeWords() + ", then tap Separate again. It gives three files: " +
            "the instrumental, the lead vocals and the backing vocals.",
        spokenEngine = "the large AI model"
    )
}

/**
 * The large AI model: the one that gives three files, instrumental and lead vocals and backing
 * vocals.
 *
 * Its own card, its own two buttons, and nothing else on the screen changes because of it. The size
 * is on the card before anything is downloaded, so the download is never a surprise. Every state
 * ends in a spoken sentence, and the download counts out loud in tens rather than leaving a silent
 * bar on the screen.
 *
 * TalkBack: two plain buttons with sentences for labels. The download button says what it will do,
 * not what it is, and the delete button says how much space it frees.
 */
@Composable
fun LargeStemModelCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf(RoformerModelManager.getInstalledState(context)) }
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var saidStep by remember { mutableStateOf(-1) }
    val say: (String) -> Unit = { message ->
        AccessibilityHelper.announceAction(view, context, message)
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }

    val ready = state is AiStemModelState.Ready
    val stateLine = when (val now = state) {
        is AiStemModelState.Ready ->
            "Downloaded. Separate uses it whenever the small model is switched off."
        is AiStemModelState.NotDownloaded ->
            "Not downloaded. Separate will say so and stop while the small model is switched off."
        is AiStemModelState.Downloading ->
            "Downloading, " + (now.progress * 100f).toInt().toString() + " percent."
        is AiStemModelState.Error -> now.message
        AiStemModelState.Checking -> "Checking the model folder."
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Large AI model",
            style = MaterialTheme.typography.titleSmall
        )
        Text(
            text = "The large AI model, the one that gives three files: the instrumental, the lead " +
                "vocals and the backing vocals. " + largeModelSizeWords() + ".",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.testTag("txt_large_model_about")
        )
        Text(
            text = stateLine,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.testTag("txt_large_model_state")
        )

        if (busy) {
            val pct = (progress * 100f).toInt().coerceIn(0, 100)
            val line = "Downloading the large AI model, " + pct.toString() + " percent."
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics {
                        liveRegion = LiveRegionMode.Polite
                        contentDescription = line
                    }
            ) {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                )
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("txt_large_model_progress")
                )
            }
        }

        if (!ready) {
            Button(
                onClick = {
                    if (busy) return@Button
                    busy = true
                    progress = 0f
                    saidStep = -1
                    scope.launch {
                        try {
                            val result = RoformerModelManager.downloadModel(context) { changed ->
                                state = changed
                                if (changed is AiStemModelState.Downloading) {
                                    progress = changed.progress
                                    val step = (changed.progress * 10f).toInt()
                                    if (step != saidStep) {
                                        saidStep = step
                                        AccessibilityHelper.announceForAccessibility(
                                            context,
                                            "Downloading the large AI model, " +
                                                (step * 10).toString() + " percent."
                                        )
                                    }
                                }
                            }
                            state = result
                            say(
                                if (result is AiStemModelState.Ready) {
                                    "The large AI model is downloaded. Separate uses it whenever the " +
                                        "small model is switched off."
                                } else {
                                    "The download did not finish. " +
                                        ((result as? AiStemModelState.Error)?.message
                                            ?: "Tap Download to try again.")
                                }
                            )
                        } catch (t: Throwable) {
                            say("The download failed: " + (t.message ?: "unknown error"))
                        } finally {
                            busy = false
                        }
                    }
                },
                enabled = !busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_download_large_model")
                    .semantics(mergeDescendants = true) {
                        contentDescription = "Download the large AI model, " + largeModelSizeWords()
                    }
            ) {
                Text(
                    if (busy) {
                        "Downloading, " + (progress * 100f).toInt().toString() + " percent"
                    } else {
                        "Download the large AI model, about " +
                            (LARGE_MODEL_BYTES / (1024L * 1024L)).toString() + " megabytes"
                    }
                )
            }
        } else {
            Button(
                onClick = {
                    if (busy) return@Button
                    busy = true
                    scope.launch {
                        try {
                            val result = RoformerModelManager.deleteModel(context)
                            state = result
                            say(
                                if (result is AiStemModelState.Ready) {
                                    "The large AI model could not be deleted. It is still on the phone."
                                } else {
                                    "Deleted the large AI model, freed " + largeModelSizeWords() +
                                        ". Separate will say so and stop while the small model is off."
                                }
                            )
                        } catch (t: Throwable) {
                            say("Could not delete the large AI model: " + (t.message ?: "unknown error"))
                        } finally {
                            busy = false
                        }
                    }
                },
                enabled = !busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_delete_large_model")
                    .semantics(mergeDescendants = true) {
                        contentDescription = "Delete the large AI model, frees " + largeModelSizeWords()
                    }
            ) {
                Text(
                    "Delete the large AI model, frees about " +
                        (LARGE_MODEL_BYTES / (1024L * 1024L)).toString() + " megabytes"
                )
            }
        }
    }
}
