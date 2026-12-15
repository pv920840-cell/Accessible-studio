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
 * Everything it needs it owns: which model is selected, whether it is downloaded, the switch, and
 * the download itself. The separation code reads the same preferences through
 * MdxOnnxSeparator.separateToFiles, so the card and the engine cannot disagree.
 *
 * TalkBack: three full-width buttons with sentence labels, a spoken status line above them and a
 * Toast for every outcome. No dropdown, no switch whose position has to be seen, no long press,
 * no swipe, nothing that depends on colour.
 */
@Composable
fun MdxStemModelCard(
    modifier: Modifier = Modifier,
    onEngineEnabled: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var spec by remember { mutableStateOf(MdxOnnxSeparator.selectedModel(context)) }
    var installed by remember { mutableStateOf(MdxOnnxSeparator.isModelInstalled(context, spec)) }
    var enabled by remember { mutableStateOf(MdxOnnxSeparator.isEngineEnabled(context)) }
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }

    val other = if (spec.id == MdxOnnxSeparator.KARAOKE_MODEL.id) {
        MdxOnnxSeparator.VOCALS_MODEL
    } else {
        MdxOnnxSeparator.KARAOKE_MODEL
    }
    val megabytes = (spec.sizeBytes / (1024L * 1024L)).toString()
    val otherMegabytes = (other.sizeBytes / (1024L * 1024L)).toString()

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
            text = spec.spokenName + ", " + megabytes + " megabytes. " +
                if (installed) "Downloaded." else "Not downloaded.",
            style = MaterialTheme.typography.bodySmall
        )
        Text(
            text = spec.spokenResult,
            style = MaterialTheme.typography.bodySmall
        )
        Text(
            text = if (enabled && installed) {
                "Two-stem runs use this small model."
            } else if (installed) {
                "Switched off. Two-stem runs use the large model."
            } else {
                "Download it to use it for two-stem runs."
            },
            style = MaterialTheme.typography.bodySmall
        )

        Button(
            onClick = {
                if (busy) return@Button
                spec = other
                MdxOnnxSeparator.setSelectedModel(context, other)
                installed = MdxOnnxSeparator.isModelInstalled(context, other)
                enabled = MdxOnnxSeparator.isEngineEnabled(context)
                Toast.makeText(
                    context,
                    "Selected the " + other.spokenName.lowercase() + ". " + other.spokenResult,
                    Toast.LENGTH_LONG
                ).show()
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Switch to the " + other.spokenName.lowercase() + ", " + otherMegabytes + " megabytes")
        }

        if (!installed) {
            Button(
                onClick = {
                    if (busy) return@Button
                    busy = true
                    progress = 0f
                    val target = spec
                    scope.launch {
                        try {
                            val file = withContext(Dispatchers.IO) {
                                MdxOnnxSeparator.downloadModel(context, target) { p -> progress = p }
                            }
                            installed = file.isFile && file.length() > 0L
                            enabled = MdxOnnxSeparator.isEngineEnabled(context)
                            if (enabled) onEngineEnabled()
                            Toast.makeText(
                                context,
                                "Downloaded the " + target.spokenName.lowercase() +
                                    ". Two-stem runs will use it.",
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
                    installed = !gone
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
                    val next = !enabled
                    MdxOnnxSeparator.setEngineEnabled(context, next)
                    enabled = next
                    if (next) {
                        onEngineEnabled()
                        Toast.makeText(
                            context,
                            "Small model on. Two-stem runs will use it.",
                            Toast.LENGTH_LONG
                        ).show()
                    } else {
                        Toast.makeText(
                            context,
                            "Small model off. Two-stem runs will use the large model.",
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
            text = "Small models make two stems. Three or more stems still use the large model.",
            style = MaterialTheme.typography.bodySmall
        )
    }
}
