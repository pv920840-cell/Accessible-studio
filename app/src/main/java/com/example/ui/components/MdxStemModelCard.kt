package com.example.ui.components

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.accessibility.AccessibilityHelper
import com.example.audio.MdxOnnxSeparator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The four headings the picker walks, in the order it shows them. */
private val MODEL_GROUPS = listOf(
    MdxOnnxSeparator.MODEL_GROUP_VOCALS,
    MdxOnnxSeparator.MODEL_GROUP_KARAOKE,
    MdxOnnxSeparator.MODEL_GROUP_INSTRUMENTAL,
    MdxOnnxSeparator.MODEL_GROUP_REVERB
)

/**
 * The small MDX-Net models, for two-stem runs.
 *
 * On the screen this is one row: the model that is selected now, its size, whether it is downloaded,
 * and one button that opens the picker. The 23 rows are not on the screen at all, so Separate two
 * files, the stems and Music in vocals sit a couple of swipes below instead of twenty-three.
 *
 * The picker is its own surface. Inside it the rows are grouped under four real Compose headings,
 * so TalkBack's heading navigation jumps between them, and every row keeps its global "model 5 of
 * 23" numbering. Choosing a row selects it, speaks it, and closes the picker; backing out of the
 * picker leaves whatever was selected, selected.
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
    var showPicker by remember { mutableStateOf(false) }

    val count = MdxOnnxSeparator.MODELS.size
    val selectedProblem = MdxOnnxSeparator.modelProblem(context, selected)
    val selectedMegabytes = (selected.sizeBytes / (1024L * 1024L)).toString()
    val selectedLine = selected.spokenName + ", " + selectedMegabytes + " megabytes. " + when {
        selectedProblem != null -> "Not downloaded, so Separate will say so and stop."
        !enabled -> "Downloaded, but the small model is switched off, so Separate will say so and stop."
        else -> "Downloaded. The next Separate run will use it."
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
            onClick = { showPicker = true },
            enabled = busyId.isEmpty(),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("btn_change_model")
        ) {
            Text("Change model, " + count + " to choose from")
        }
    }

    if (showPicker) {
        Dialog(
            onDismissRequest = { if (busyId.isEmpty()) showPicker = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .heightIn(max = 640.dp)
                    .testTag("dialog_model_picker"),
                color = MaterialTheme.colorScheme.background,
                tonalElevation = 8.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LaunchedEffect(Unit) {
                        AccessibilityHelper.announceForAccessibility(
                            context,
                            "Choose a model. Selected now: " + selected.spokenName + "."
                        )
                    }
                    Text(
                        text = "Choose a model",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier
                            .semantics { heading() }
                            .testTag("txt_model_picker_title")
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                    ) {
                        // One tap back to the model that last finished a run, and nothing before the first.
                        val lastUsed = remember(version) { MdxOnnxSeparator.lastUsedModel(context) }
                        if (lastUsed != null && lastUsed.id != selected.id) {
                            val lastMegabytes = (lastUsed.sizeBytes / (1024L * 1024L)).toString()
                            Button(
                                onClick = {
                                    if (busyId.isNotEmpty()) return@Button
                                    MdxOnnxSeparator.setSelectedModel(context, lastUsed)
                                    selected = lastUsed
                                    onSelectionChanged(lastUsed)
                                    showPicker = false
                                    AccessibilityHelper.announceForAccessibility(
                                        context,
                                        "Selected the last used model: " + lastUsed.spokenName + "."
                                    )
                                    Toast.makeText(
                                        context,
                                        "Selected the last used model: " + lastUsed.spokenName,
                                        Toast.LENGTH_LONG
                                    ).show()
                                },
                                enabled = busyId.isEmpty(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_last_used_model")
                            ) {
                                Text(
                                    "Last used model: " + lastUsed.spokenName + ", " + lastMegabytes +
                                        " megabytes. Select it again."
                                )
                            }
                        }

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
                                .heightIn(min = 48.dp)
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
                            text = count.toString() + " models, in four groups. Each button below selects one.",
                            style = MaterialTheme.typography.bodySmall
                        )

                        key(version) {
                            MODEL_GROUPS.forEach { group ->
                                val rows = MdxOnnxSeparator.MODELS.withIndex()
                                    .filter { MdxOnnxSeparator.categoryOf(it.value) == group }
                                if (rows.isNotEmpty()) {
                                    Text(
                                        text = group,
                                        style = MaterialTheme.typography.titleSmall,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 8.dp)
                                            .semantics { heading() }
                                            .testTag("txt_model_group_" + group.substringBefore(" "))
                                    )
                                }
                                rows.forEach { entry ->
                                    val index = entry.index
                                    val spec = entry.value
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
                                            showPicker = false
                                            AccessibilityHelper.announceForAccessibility(
                                                context,
                                                "Model " + (index + 1) + " of " + count + " selected: " +
                                                    spec.spokenName + "."
                                            )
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
                                            .heightIn(min = 48.dp)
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
                                                .heightIn(min = 48.dp)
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
                                                .heightIn(min = 48.dp)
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
                        }

                        Text(
                            text = "Small models make two stems. The Stem Extractor screen separates two stems only.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    Button(
                        onClick = {
                            if (busyId.isEmpty()) {
                                showPicker = false
                                AccessibilityHelper.announceForAccessibility(
                                    context,
                                    "Model picker closed. Selected now: " + selected.spokenName + "."
                                )
                            }
                        },
                        enabled = busyId.isEmpty(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_close_model_picker")
                    ) {
                        Text("Close, keep " + selected.spokenName)
                    }
                }
            }
        }
    }
}
