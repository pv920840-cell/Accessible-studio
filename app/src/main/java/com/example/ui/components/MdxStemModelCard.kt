package com.example.ui.components

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.audio.MdxOnnxSeparator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The small MDX-Net models, for two-stem runs.
 *
 * Every model in MdxOnnxSeparator.MODELS is one full-width button in a plain vertical list, in
 * list order. Tapping a button selects that model and reports it through [onSelectionChanged], so
 * the screen can name its two output files the way that model does. The sentence above the list
 * always says which model is selected now and what the next Separate run will do with it. A
 * missing model also gets a Download button, a downloaded one gets a Delete button, and the on/off
 * switch for the whole engine sits once above the list because it is one setting, not one per model.
 *
 * The card never says "downloaded" for a file that is the wrong size: MdxOnnxSeparator.modelProblem
 * owns that judgement, and whatever it returns is shown as-is, so the card and the engine cannot
 * disagree about whether a model can run.
 *
 * TalkBack: no dropdown, no swipe, no long press. Every control is a full-width button with a
 * sentence for a label, and every state change ends in a Toast.
 */
@Composable
fun MdxStemModelCard(
    modifier: Modifier = Modifier,
    onSelectionChanged: (MdxOnnxSeparator.ModelSpec) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selected by remember { mutableStateOf(MdxOnnxSeparator.selectedModel(context)) }
    var enabled by remember { mutableStateOf(MdxOnnxSeparator.isEngineEnabled(context)) }
    var busyId by remember { mutableStateOf("") }
    var progress by remember { mutableStateOf(0f) }
    var version by remember { mutableStateOf(0) }

    val count = MdxOnnxSeparator.MODELS.size
    val selectedProblem = MdxOnnxSeparator.modelProblem(context, selected)
    val selectedMegabytes = (selected.sizeBytes / (1024L * 1024L)).toString()
    val selectedLine = "Selected now: " + selected.spokenName + ", " + selectedMegabytes +
        " megabytes. " + when {
            selectedProblem != null -> "It is not downloaded, so Separate will say so and stop."
            !enabled -> "The small model is switched off, so Separate will say so and stop."
            else -> "The next Separate run will use it."
        }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Small model (MDX Net)",
            style = MaterialTheme.typography.titleSmall
        )
        Text(
            text = selectedLine,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.testTag("txt_selected_model")
        )
        Button(
            onClick = {
                val wanted = !enabled
                MdxOnnxSeparator.setEngineEnabled(context, wanted)
                enabled = wanted
                Toast.makeText(
                    context,
                    if (wanted) {
                        "Small model on. The next Separate run will use it."
                    } else {
                        "Small model off. Separate will say so and stop until it is on."
                    },
                    Toast.LENGTH_LONG
                ).show()
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("btn_engine_switch")
        ) {
            Text(
                if (enabled) {
                    "Stop using the small model"
                } else {
                    "Use the small model for two-stem runs"
                }
            )
        }

        Text(
            text = count.toString() + " models. Each button below selects one.",
            style = MaterialTheme.typography.bodySmall
        )

        key(version) {
            MdxOnnxSeparator.MODELS.forEachIndexed { index, spec ->
                val problem = MdxOnnxSeparator.modelProblem(context, spec)
                val megabytes = (spec.sizeBytes / (1024L * 1024L)).toString()
                val isSelected = spec.id == selected.id
                val state = when {
                    problem != null -> "Not downloaded."
                    isSelected -> "Downloaded, and selected."
                    else -> "Downloaded."
                }

                Button(
                    onClick = {
                        if (busyId.isNotEmpty()) return@Button
                        MdxOnnxSeparator.setSelectedModel(context, spec)
                        selected = spec
                        onSelectionChanged(spec)
                        Toast.makeText(
                            context,
                            "Model " + (index + 1) + " of " + count + " selected: " +
                                spec.spokenName,
                            Toast.LENGTH_LONG
                        ).show()
                    },
                    enabled = busyId.isEmpty(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("btn_model_" + index)
                ) {
                    Text(
                        "Model " + (index + 1) + " of " + count + ". " + spec.spokenName + ". " +
                            spec.spokenResult + " " + megabytes + " megabytes. " + state
                    )
                }

                if (problem != null) {
                    Button(
                        onClick = {
                            if (busyId.isNotEmpty()) return@Button
                            busyId = spec.id
                            progress = 0f
                            val target = spec
                            scope.launch {
                                try {
                                    withContext(Dispatchers.IO) {
                                        MdxOnnxSeparator.downloadModel(context, target) { p ->
                                            progress = p
                                        }
                                    }
                                    val left = MdxOnnxSeparator.modelProblem(context, target)
                                    version = version + 1
                                    Toast.makeText(
                                        context,
                                        if (left == null) {
                                            "Downloaded " + target.spokenName.lowercase() +
                                                ". Select it in the list to use it."
                                        } else {
                                            "The download did not finish. " + left
                                        },
                                        Toast.LENGTH_LONG
                                    ).show()
                                } catch (t: Throwable) {
                                    Toast.makeText(
                                        context,
                                        "Download failed: " + (t.message ?: "unknown error"),
                                        Toast.LENGTH_LONG
                                    ).show()
                                } finally {
                                    busyId = ""
                                }
                            }
                        },
                        enabled = busyId.isEmpty() || busyId == spec.id,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("btn_download_" + index)
                    ) {
                        Text(
                            if (busyId == spec.id) {
                                "Downloading, " + (progress * 100f).toInt() + " percent"
                            } else {
                                "Download " + spec.spokenName.lowercase() + ", " + megabytes +
                                    " megabytes"
                            }
                        )
                    }
                } else {
                    Button(
                        onClick = {
                            if (busyId.isNotEmpty()) return@Button
                            if (isSelected) {
                                MdxOnnxSeparator.setEngineEnabled(context, false)
                                enabled = false
                            }
                            val gone = MdxOnnxSeparator.deleteModel(context, spec)
                            version = version + 1
                            Toast.makeText(
                                context,
                                if (gone) {
                                    "Deleted " + spec.spokenName.lowercase() + ", freed " +
                                        megabytes + " megabytes"
                                } else {
                                    "Could not delete " + spec.spokenName.lowercase()
                                },
                                Toast.LENGTH_LONG
                            ).show()
                        },
                        enabled = busyId.isEmpty(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("btn_delete_" + index)
                    ) {
                        Text(
                            "Delete " + spec.spokenName.lowercase() + ", frees " + megabytes +
                                " megabytes"
                        )
                    }
                }
            }
        }

        Text(
            text = "Small models make two stems. The Stem Extractor screen separates two stems only.",
            style = MaterialTheme.typography.bodySmall
        )
    }
}
