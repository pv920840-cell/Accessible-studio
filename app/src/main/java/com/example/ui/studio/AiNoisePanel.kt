package com.example.ui.studio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.accessibility.AccessibilityHelper
import com.example.accessibility.EffectProgress
import com.example.audio.AiNoiseModelManager
import com.example.audio.AiNoiseModelState
import com.example.audio.AiNoiseReducer
import com.example.ui.components.AccessibleEffectSlider
import com.example.ui.components.StudioErrorCopyBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * AI Noise Reduction: the model card, the amount control and the Apply button.
 *
 * The model is not bundled. The card offers the download once, says plainly what it is doing while
 * it downloads, and can delete it again. "Check the AI model" runs one second of synthetic audio
 * through the engine and speaks exactly what happened, so the engine can be tested without a
 * project. Applying runs the model over the selection through the same path every other effect
 * uses, and falls back to the classical cleaner, saying so, when the model is missing or cannot run.
 *
 * Nothing here opens the model on the main thread: the press hands the work to the app's own
 * background transform, so the app never freezes and the percentage actually speaks.
 */
@Composable
fun AiNoisePanel(
    sampleRate: Int,
    onApply: (announcement: String, transform: (ShortArray, Int) -> ShortArray) -> Unit,
    onFallback: (ShortArray, Int) -> ShortArray,
    onTogglePreview: (key: String, label: String, transform: (ShortArray) -> ShortArray) -> Unit,
    activePreviewKey: String?
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf(AiNoiseModelManager.getInstalledState(context)) }
    var busy by remember { mutableStateOf(false) }
    var percent by remember { mutableIntStateOf(0) }
    var amount by remember { mutableFloatStateOf(100f) }
    var running by remember { mutableStateOf(false) }
    var runPercent by remember { mutableIntStateOf(0) }
    var checking by remember { mutableStateOf(false) }
    var checkResult by remember { mutableStateOf<String?>(null) }
    var diagnostics by remember { mutableStateOf(AiNoiseReducer.lastErrorText()) }

    fun say(message: String) = AccessibilityHelper.announceAction(view, context, message)

    val stateLine = when (val now = state) {
        is AiNoiseModelState.Ready -> "Model downloaded. AI Noise Reduction is ready."
        is AiNoiseModelState.Downloading ->
            "Downloading the AI Noise Reduction model, " + (now.progress * 100f).toInt() + " percent."
        is AiNoiseModelState.Verifying -> "Checking the downloaded model."
        is AiNoiseModelState.NotPublishedYet ->
            "The AI Noise Reduction model is not available yet. Try again in a few minutes."
        is AiNoiseModelState.Failed -> now.reason
        else -> "AI Noise Reduction needs its model. " + AiNoiseModelManager.SIZE_WORDS + ", downloaded once."
    }
    val ready = state is AiNoiseModelState.Ready

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("card_fx_ai_noise"),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "AI Noise Reduction",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = stateLine,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("txt_fx_ai_noise_state")
                    .semantics {
                        contentDescription = stateLine
                        liveRegion = LiveRegionMode.Polite
                    }
            )
            if (!ready) {
                Button(
                    enabled = !busy,
                    onClick = {
                        if (!busy) {
                            busy = true
                            percent = 0
                            say("Downloading the AI Noise Reduction model, 0 percent.")
                            scope.launch {
                                val result = AiNoiseModelManager.downloadModel(context) { progress ->
                                    val step = (progress * 100f).toInt()
                                    if (step / 25 > percent / 25) {
                                        percent = step
                                        say(
                                            "Downloading the AI Noise Reduction model, " +
                                                ((step / 25) * 25) + " percent."
                                        )
                                    }
                                }
                                state = result
                                busy = false
                                when (result) {
                                    is AiNoiseModelState.Ready ->
                                        say("Model downloaded. AI Noise Reduction is ready.")
                                    is AiNoiseModelState.NotPublishedYet ->
                                        say("The AI Noise Reduction model is not available yet. Try again in a few minutes.")
                                    is AiNoiseModelState.Failed -> say(result.reason)
                                    else -> say("The download did not finish. Try again.")
                                }
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_fx_ai_noise_download")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = if (busy) {
                                "Downloading, " + percent + " percent"
                            } else {
                                "Download the AI Noise Reduction model, " + AiNoiseModelManager.SIZE_WORDS
                            }
                        }
                ) {
                    Text(
                        if (busy) "Downloading, " + percent + " percent" else "Download the AI model",
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                OutlinedButton(
                    onClick = {
                        val freed = AiNoiseModelManager.deleteModel(context)
                        state = AiNoiseModelManager.getInstalledState(context)
                        if (freed) {
                            say("Deleted the AI Noise Reduction model, freed " + AiNoiseModelManager.SIZE_WORDS + ".")
                        } else {
                            say("The model could not be deleted.")
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_fx_ai_noise_delete")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Delete the AI Noise Reduction model, frees " +
                                AiNoiseModelManager.SIZE_WORDS
                        }
                ) { Text("Delete the AI model", fontWeight = FontWeight.Bold) }
            }

            Button(
                enabled = ready && !checking && !busy,
                onClick = {
                    if (ready && !checking && !busy) {
                        checking = true
                        checkResult = null
                        say("Checking the AI model. This takes a few seconds.")
                        scope.launch {
                            val result = withContext(Dispatchers.Default) {
                                AiNoiseReducer.selfTest(context)
                            }
                            checking = false
                            checkResult = result
                            diagnostics = AiNoiseReducer.lastErrorText()
                            say(result)
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_fx_ai_noise_check")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = if (checking) {
                            "Checking the AI model"
                        } else {
                            "Check the AI model, runs one second of test audio through it"
                        }
                    }
            ) {
                Text(
                    if (checking) "Checking the AI model" else "Check the AI model",
                    fontWeight = FontWeight.Bold
                )
            }

            checkResult?.let { line ->
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("txt_fx_ai_noise_check_result")
                        .semantics {
                            contentDescription = line
                            liveRegion = LiveRegionMode.Polite
                        }
                )
            }

            diagnostics?.let { line ->
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("txt_fx_ai_noise_diagnostics")
                        .semantics { contentDescription = line }
                )
            }

            AccessibleEffectSlider(
                title = "AI amount",
                value = amount,
                onValueChange = { amount = it },
                valueRange = 50f..100f,
                step = 10f,
                displayValue = amount.roundToInt().toString() + " percent",
                spokenDescription = "AI amount. How much of the AI result is mixed in. 100 percent is " +
                    "the AI result on its own, lower keeps more of the original sound.",
                testTag = "slider_fx_ai_noise_amount",
                stepValueText = { v -> v.roundToInt().toString() + " percent of the AI result" }
            )

            val runTransform: (ShortArray, Int) -> ShortArray = { source, rate ->
                val result = AiNoiseReducer.processOffline(context, source, rate, null)
                if (result == null) onFallback(source, rate) else blend(source, result, amount / 100f)
            }

            Button(
                enabled = !busy && !running,
                onClick = {
                    if (!busy && !running) {
                        val reason = AiNoiseReducer.unavailableReason(context)
                        if (reason != null) {
                            say("AI Noise Reduction cannot run. " + reason + " The regular cleaner is used instead.")
                            onApply("Applied the regular cleaner") { src, sr -> onFallback(src, sr) }
                        } else {
                            running = true
                            runPercent = 0
                            onApply("Applied AI Noise Reduction") { src, sr ->
                                try {
                                    val result = AiNoiseReducer.processOffline(context, src, sr) { progress ->
                                        runPercent = progress
                                        EffectProgress.report(progress)
                                    }
                                    if (result == null) {
                                        diagnostics = AiNoiseReducer.lastErrorText()
                                        say("AI Noise Reduction could not run, so the regular cleaner was used instead.")
                                        onFallback(src, sr)
                                    } else {
                                        blend(src, result, amount / 100f)
                                    }
                                } finally {
                                    running = false
                                }
                            }
                            // If the edit was queued instead of run, let the button come back.
                            scope.launch {
                                delay(8000L)
                                running = false
                            }
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_fx_ai_noise_apply")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = when {
                            running -> "AI Noise Reduction is working, " + runPercent + " percent"
                            ready -> "Apply AI Noise Reduction to the selection"
                            else -> "Apply AI Noise Reduction, needs the model download first"
                        }
                    }
            ) {
                Text(
                    if (running) "Working, " + runPercent + " percent" else "Apply AI Noise Reduction",
                    fontWeight = FontWeight.Bold
                )
            }

            OutlinedButton(
                onClick = {
                    onTogglePreview("ai_noise", "AI Noise Reduction") { src -> runTransform(src, sampleRate) }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_fx_ai_noise_preview")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = if (activePreviewKey == "ai_noise") {
                            "Stop the AI Noise Reduction preview"
                        } else {
                            "Preview AI Noise Reduction"
                        }
                    }
            ) {
                Text(
                    if (activePreviewKey == "ai_noise") "Stop Preview" else "Preview AI Noise Reduction",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            StudioErrorCopyBar()
        }
    }
}

/** Mixes the AI result back with the original, so a hollow result can be softened. */
private fun blend(dry: ShortArray, wet: ShortArray, mix: Float): ShortArray {
    val m = mix.coerceIn(0f, 1f)
    if (m >= 0.999f) return wet
    val out = ShortArray(dry.size)
    val count = min(dry.size, wet.size)
    for (i in 0 until count) {
        out[i] = (dry[i] * (1f - m) + wet[i] * m).roundToInt().coerceIn(-32768, 32767).toShort()
    }
    return out
}
