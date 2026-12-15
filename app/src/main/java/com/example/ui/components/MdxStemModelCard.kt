package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import android.widget.Toast
import com.example.audio.MdxOnnxSeparator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The small MDX-Net models, for two-stem runs.
 *
 * The card walks MdxOnnxSeparator.MODELS and shows one row at a time: a spoken position, the row's
 * spoken name, what it returns, how much memory it needs, whether the whole file is on disk, and
 * three buttons. Adding a model is a row in that list, not a change here.
 *
 * The card never says "downloaded" for a file that is the wrong size: MdxOnnxSeparator.modelProblem
 * owns that judgement, and whatever it returns is shown as-is, so the card and the engine cannot
 * disagree about whether the small model can run.
 *
 * TalkBack: every control is a full-width button with a sentence for a label, every state change
 * ends in a Toast, and nothing depends on colour, position or a gesture.
 */
@Composable
fun MdxStemModelCard(
    modifier: Modifier = Modifier,
    onEngineEnabled: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var spec by remember { mutableStateOf(MdxOnnxSeparator.selectedModel(context)) }
    var problem by remember { mutableStateOf(MdxOnnxSeparator.modelProblem(context, spec)) }
    var enabled by remember { mutableStateOf(MdxOnnxSeparator.isEngineEnabled(context)) }
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }

    val next = MdxOnnxSeparator.nextModel(spec)
    val count = MdxOnnxSeparator.MODELS.size
    val position = MdxOnnxSeparator.indexOf(spec) + 1
    val megabytes = (spec.sizeBytes / (1024L * 1024L)).toString()
    val nextMegabytes = (next.sizeBytes / (1024L * 1024L)).toString()
    val needMb = MdxOnnxSeparator.estimatedPeakMb(spec).toString()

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
            text = "Model " + position + " of " + count + ": " + spec.spokenName + ", " +
                megabytes + " megabytes.",
            style = MaterialTheme.typography.bodySmall
        )
        Text(
            text = spec.spokenResult,
            style = MaterialTheme.typography.bodySmall
        )
        Text(
            text = "Needs about " + needMb + " megabytes of free memory.",
            style = MaterialTheme.typography.bodySmall
        )
        Text(
            text = when {
                problem != null -> problem!!
                enabled -> "Downloaded. Two-stem runs use this small model."
                else -> "Downloaded, but switched off. Tap the switch below to use it for two-stem runs."
            },
            style = MaterialTheme.typography.bodySmall
        )

        Button(
            onClick = {
                if (busy) return@Button
                spec = next
                MdxOnnxSeparator.setSelectedModel(context, next)
                problem = MdxOnnxSeparator.modelProblem(context, next)
                enabled = MdxOnnxSeparator.isEngineEnabled(context)
                Toast.makeText(
                    context,
                    "Model " + (MdxOnnxSeparator.indexOf(next) + 1) + " of " + count + ": " +
                        next.spokenName + ". " + next.spokenResult,
                    Toast.LENGTH_LONG
                ).show()
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Next model: " + next.spokenName.lowercase() + ", " + nextMegabytes + " megabytes")
        }

        if (problem != null) {
            Button(
                onClick = {
                    if (busy) return@Button
                    busy = true
                    progress = 0f
                    val target = spec
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) {
                                MdxOnnxSeparator.downloadModel(context, target) { p -> progress = p }
                            }
                            problem = MdxOnnxSeparator.modelProblem(context, target)
                            enabled = MdxOnnxSeparator.isEngineEnabled(context)
                            if (problem == null && enabled) onEngineEnabled()
                            Toast.makeText(
                                context,
                                if (problem == null) {
                                    "Downloaded the " + target.spokenName.lowercase() +
                                        ". Two-stem runs will use it."
                                } else {
                                    "The download did not finish. " + problem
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
                            busy = false
                        }
                    }
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (busy) {
                        "Downloading, " + (progress * 100f).toInt() + " percent"
                    } else {
                        "Download the " + spec.spokenName.lowercase() + ", " + megabytes + " megabytes"
                    }
                )
            }
        } else {
            Button(
                onClick = {
                    if (busy) return@Button
                    MdxOnnxSeparator.setEngineEnabled(context, false)
                    val gone = MdxOnnxSeparator.deleteModel(context, spec)
                    problem = MdxOnnxSeparator.modelProblem(context, spec)
                    enabled = MdxOnnxSeparator.isEngineEnabled(context)
                    Toast.makeText(
                        context,
                        if (gone) "Deleted the " + spec.spokenName.lowercase() else "Could not delete the model",
                        Toast.LENGTH_LONG
                    ).show()
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Delete the " + spec.spokenName.lowercase())
            }

            Button(
                onClick = {
                    val wanted = !enabled
                    MdxOnnxSeparator.setEngineEnabled(context, wanted)
                    enabled = wanted
                    if (wanted) {
                        onEngineEnabled()
                        Toast.makeText(
                            context,
                            "Small model on. Two-stem runs will use it.",
                            Toast.LENGTH_LONG
                        ).show()
                    } else {
                        Toast.makeText(
                            context,
                            "Small model off. Two-stem runs will not separate until it is on.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (enabled) {
                        "Stop using the small model"
                    } else {
                        "Use the small model for two-stem runs"
                    }
                )
            }
        }

        Text(
            text = "Small models make two stems. The Stem Extractor screen separates two stems only.",
            style = MaterialTheme.typography.bodySmall
        )
    }
}
