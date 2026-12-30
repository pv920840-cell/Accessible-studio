package com.example.ui.studio

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.accessibility.AccessibilityHelper
import com.example.audio.AudioPlayerManager
import com.example.audio.StreamingAudioFile
import com.example.audio.WavAudioProcessor
import com.example.ui.components.AccessibleEffectSlider
import com.example.ui.components.FeatureGuideButton
import com.example.ui.components.FeatureGuideTopic
import com.example.ui.components.SingleFeatureGuideDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * A/B Two Files: open two separate files and switch between them at the same point in time.
 *
 * The only A/B the app had until now lived inside the noise panel and compared one file with its
 * own cleaned copy. This one takes any two files, so a recording can be compared with the export
 * made from it.
 *
 * Both files are held in memory at the same sample rate, and the switching is done by the same
 * player the rest of the app uses, so a switch keeps the position instead of starting again. One
 * button switches; the player always holds whichever file is being heard, so Play, Pause and the
 * position slider only ever touch that file.
 *
 * It gets its own player so the open project's playhead and loaded audio are never disturbed, and
 * the project's player is paused when this one starts, so two files are never heard at once.
 */
@Composable
fun AbComparePanel(
    openPcm: ShortArray,
    openTitle: String,
    openIsLongRecording: Boolean,
    sampleRate: Int,
    audioProcessor: WavAudioProcessor,
    sessionPlayer: AudioPlayerManager,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    val player = remember { AudioPlayerManager(context) }
    DisposableEffect(Unit) {
        onDispose { player.release() }
    }

    var pcmA by remember { mutableStateOf(ShortArray(0)) }
    var pcmB by remember { mutableStateOf(ShortArray(0)) }
    var titleA by remember { mutableStateOf("") }
    var titleB by remember { mutableStateOf("") }
    var hearingB by remember { mutableStateOf(false) }
    var loadingA by remember { mutableStateOf(false) }
    var loadingB by remember { mutableStateOf(false) }
    var stepMs by remember { mutableLongStateOf(5000L) }
    var showGuide by remember { mutableStateOf(false) }

    val isPlaying by player.isPlaying.collectAsState()
    val playerPosMs by player.currentPositionMs.collectAsState()

    val rate = remember(sampleRate) { sampleRate.coerceIn(8000, 96000) }
    fun durationOf(samples: ShortArray): Long =
        if (samples.isEmpty()) 0L else ((samples.size.toDouble() / rate) * 1000.0).toLong()

    val durA = durationOf(pcmA)
    val durB = durationOf(pcmB)
    val bothLoaded = pcmA.isNotEmpty() && pcmB.isNotEmpty()
    // Switching always lands inside both files, so the position is the same in each of them.
    val sharedMaxMs = when {
        bothLoaded -> minOf(durA, durB)
        pcmA.isNotEmpty() -> durA
        pcmB.isNotEmpty() -> durB
        else -> 0L
    }
    val posMs = playerPosMs.coerceIn(0L, sharedMaxMs.coerceAtLeast(0L))
    val currentLabel = if (hearingB) "file B" else "file A"
    val currentTitle = (if (hearingB) titleB else titleA).ifBlank { "no file chosen" }
    val currentBuffer = if (hearingB) pcmB else pcmA
    val stepOptions = remember { listOf(1000L, 5000L, 15000L, 30000L) }
    val stepIndex = stepOptions.indices.minByOrNull { abs(stepOptions[it] - stepMs) } ?: 1

    fun spokenStep(ms: Long): String = when (ms) {
        1000L -> "1 second"
        5000L -> "5 seconds"
        15000L -> "15 seconds"
        else -> "30 seconds"
    }

    fun lengthSentence(a: Long, b: Long): String {
        if (a <= 0L || b <= 0L) return ""
        val diff = b - a
        return when {
            abs(diff) < 1000L -> "Both files are the same length."
            diff > 0L -> "File B is " + AccessibilityHelper.formatTimeSpoken(diff) +
                " longer than file A, so switching stops at the end of file A."
            else -> "File A is " + AccessibilityHelper.formatTimeSpoken(-diff) +
                " longer than file B, so switching stops at the end of file B."
        }
    }

    fun adoptLoaded(asB: Boolean, buffer: ShortArray, name: String) {
        val hearingThisSide = asB == hearingB
        val wasPlaying = player.isPlaying.value
        val keptPos = player.currentPositionMs.value
        if (asB) {
            pcmB = buffer
            titleB = name
        } else {
            pcmA = buffer
            titleA = name
        }
        val otherEmpty = if (asB) pcmA.isEmpty() else pcmB.isEmpty()
        if (hearingThisSide || otherEmpty) {
            hearingB = asB
            player.loadPcmData(buffer, rate)
            val clamped = keptPos.coerceIn(0L, durationOf(buffer).coerceAtLeast(0L))
            player.seekTo(clamped)
            if (wasPlaying) player.play(startFromMs = clamped)
        }
        val loadedDur = durationOf(buffer)
        val aNow = if (asB) durA else loadedDur
        val bNow = if (asB) loadedDur else durB
        val message = StringBuilder()
        message.append(if (asB) "File B is " else "File A is ")
        message.append(name).append(", ").append(AccessibilityHelper.formatTimeSpoken(loadedDur)).append(".")
        if (aNow > 0L && bNow > 0L) {
            message.append(" ").append(lengthSentence(aNow, bNow))
        }
        AccessibilityHelper.announceAction(view, context, message.toString())
    }

    fun loadFile(uri: Uri, asB: Boolean) {
        if (asB) loadingB = true else loadingA = true
        AccessibilityHelper.announceAction(
            view,
            context,
            "Reading " + (if (asB) "file B" else "file A") + "."
        )
        scope.launch {
            try {
                val decoded = withContext(Dispatchers.IO) { audioProcessor.decodeUriToPcm(uri, rate) }
                val name = withContext(Dispatchers.IO) { audioProcessor.queryAudioDisplayName(uri) }
                    ?: if (asB) "File B" else "File A"
                val longest = StreamingAudioFile.thresholdSamples(rate)
                if (decoded.isEmpty()) {
                    AccessibilityHelper.announceAction(
                        view,
                        context,
                        "That file could not be read. Nothing was changed."
                    )
                } else if (decoded.size.toLong() > longest) {
                    AccessibilityHelper.announceAction(
                        view,
                        context,
                        "That file is longer than " + StreamingAudioFile.THRESHOLD_MINUTES +
                            " minutes. A/B keeps both files in memory so a switch is instant, so it " +
                            "takes files up to " + StreamingAudioFile.THRESHOLD_MINUTES + " minutes."
                    )
                } else {
                    adoptLoaded(asB, decoded, name)
                }
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                val msg = if (t is OutOfMemoryError) {
                    "That file is too big to hold beside the other one. Try a shorter file."
                } else {
                    "That file could not be read: " + (t.localizedMessage ?: "unsupported format")
                }
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                AccessibilityHelper.announceAction(view, context, msg)
            } finally {
                if (asB) loadingB = false else loadingA = false
            }
        }
    }

    val pickLauncherA = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let { loadFile(it, asB = false) }
    }
    val pickLauncherB = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let { loadFile(it, asB = true) }
    }

    fun togglePlay() {
        if (player.isPlaying.value) {
            val stoppedAt = player.currentPositionMs.value
            player.pause()
            AccessibilityHelper.announceAction(
                view,
                context,
                "Paused on " + currentLabel + ", " + currentTitle + ", at " +
                    AccessibilityHelper.formatTimeSpoken(stoppedAt) + "."
            )
            return
        }
        if (currentBuffer.isEmpty()) {
            AccessibilityHelper.announceAction(
                view,
                context,
                "Choose two files first. Play then starts file A."
            )
            return
        }
        val start = player.currentPositionMs.value.coerceIn(0L, sharedMaxMs.coerceAtLeast(0L))
        // One player at a time: the project's player stops before this one starts.
        sessionPlayer.pause()
        player.play(startFromMs = start)
        AccessibilityHelper.announceAction(
            view,
            context,
            "Playing " + currentLabel + ", " + currentTitle + ", from " +
                AccessibilityHelper.formatTimeSpoken(start) + "."
        )
    }

    fun switchTo(targetB: Boolean) {
        val targetPcm = if (targetB) pcmB else pcmA
        val targetName = (if (targetB) titleB else titleA).ifBlank { "that file" }
        if (targetPcm.isEmpty()) {
            AccessibilityHelper.announceAction(
                view,
                context,
                if (targetB) "Choose file B first." else "Choose file A first."
            )
            return
        }
        val wasPlaying = player.isPlaying.value
        val at = player.currentPositionMs.value.coerceIn(0L, sharedMaxMs.coerceAtLeast(0L))
        hearingB = targetB
        player.loadPcmData(targetPcm, rate)
        player.seekTo(at)
        if (wasPlaying) {
            sessionPlayer.pause()
            player.play(startFromMs = at)
        }
        AccessibilityHelper.announceAction(
            view,
            context,
            "Hearing " + (if (targetB) "file B, " else "file A, ") + targetName + ", at " +
                AccessibilityHelper.formatTimeSpoken(at) + " of " +
                AccessibilityHelper.formatTimeSpoken(sharedMaxMs) + "."
        )
    }

    fun seekTo(ms: Long) {
        if (!player.hasLoadedAudio()) return
        player.seekTo(ms.coerceIn(0L, sharedMaxMs.coerceAtLeast(0L)))
    }

    val isHighContrast = com.example.ui.theme.LocalHighContrast.current

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("card_ab_two_files"),
        colors = CardDefaults.cardColors(
            containerColor = if (isHighContrast) {
                androidx.compose.ui.graphics.Color(0xFF141414)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            }
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "A/B Two Files",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = "Open two files and switch between them at the same point, so you can hear " +
                    "which version of a recording is better. Nothing in either file is changed and " +
                    "nothing is exported from here.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("txt_ab_intro")
            )

            // File A
            Text(
                text = if (pcmA.isEmpty()) {
                    "File A: not chosen."
                } else {
                    "File A: " + titleA + ", " + AccessibilityHelper.formatTimeSpoken(durA) + "."
                },
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag("txt_ab_file_a")
            )
            OutlinedButton(
                onClick = { pickLauncherA.launch(arrayOf("audio/*")) },
                enabled = !loadingA,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_ab_choose_a")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = if (loadingA) "Reading file A" else "Choose file A"
                    }
            ) { Text(if (loadingA) "Reading file A..." else "Choose File A", fontWeight = FontWeight.Bold) }

            if (!openIsLongRecording && openPcm.isNotEmpty()) {
                OutlinedButton(
                    onClick = {
                        val name = openTitle.ifBlank { "the open recording" }
                        adoptLoaded(asB = false, buffer = openPcm, name = name)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_ab_use_open")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Use the open recording as file A"
                        }
                ) {
                    Text("Use the Open Recording as File A", fontWeight = FontWeight.Bold)
                }
            } else if (openIsLongRecording) {
                Text(
                    text = "The open recording is longer than " + StreamingAudioFile.THRESHOLD_MINUTES +
                        " minutes, so it cannot be held beside a second file here. Choose it with " +
                        "Choose File A instead if it is shorter.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("txt_ab_long_note")
                )
            }

            // File B
            Text(
                text = if (pcmB.isEmpty()) {
                    "File B: not chosen."
                } else {
                    "File B: " + titleB + ", " + AccessibilityHelper.formatTimeSpoken(durB) + "."
                },
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag("txt_ab_file_b")
            )
            OutlinedButton(
                onClick = { pickLauncherB.launch(arrayOf("audio/*")) },
                enabled = !loadingB,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_ab_choose_b")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = if (loadingB) "Reading file B" else "Choose file B"
                    }
            ) { Text(if (loadingB) "Reading file B..." else "Choose File B", fontWeight = FontWeight.Bold) }

            if (bothLoaded) {
                Text(
                    text = lengthSentence(durA, durB),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("txt_ab_lengths")
                )
            }

            // Not a live region: the switch and the player each speak their own sentence, so a
            // live region here would say the same thing a second time.
            Text(
                text = "Hearing " + currentLabel + ": " + currentTitle + ".",
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag("txt_ab_hearing")
            )

            // Position, shared by both files. One swipe moves by the step and says the time.
            AccessibleEffectSlider(
                title = "Position",
                value = posMs.toFloat(),
                onValueChange = { next -> seekTo(next.toLong()) },
                valueRange = 0f..sharedMaxMs.coerceAtLeast(1L).toFloat(),
                step = 0f,
                displayValue = AccessibilityHelper.formatTimePrecise(posMs) + " of " +
                    AccessibilityHelper.formatTimePrecise(sharedMaxMs),
                spokenDescription = "Position in " + currentLabel + ". Swipe up or down to move by " +
                    spokenStep(stepMs) + ". Tap to play or pause.",
                testTag = "slider_ab_position",
                showStepButtons = false,
                stepMs = stepMs,
                onStepAnnounce = { next ->
                    AccessibilityHelper.announceAction(
                        view,
                        context,
                        AccessibilityHelper.formatTimeSpoken(next.toLong()) + " in " + currentLabel
                    )
                },
                stepValueText = { AccessibilityHelper.formatTimePrecise(it.toLong()) },
                onTapActivate = { togglePlay() }
            )

            AccessibleEffectSlider(
                title = "Step",
                value = stepIndex.toFloat(),
                onValueChange = { next ->
                    val idx = next.toInt().coerceIn(0, stepOptions.lastIndex)
                    if (stepOptions[idx] != stepMs) {
                        stepMs = stepOptions[idx]
                        AccessibilityHelper.announceAction(
                            view,
                            context,
                            "Step is now " + spokenStep(stepMs) + "."
                        )
                    }
                },
                valueRange = 0f..stepOptions.lastIndex.toFloat().coerceAtLeast(1f),
                step = 1f,
                displayValue = spokenStep(stepMs),
                spokenDescription = "Step, " + spokenStep(stepMs) + ". Swipe to change how far one " +
                    "swipe on the position slider moves.",
                testTag = "slider_ab_step",
                showStepButtons = false
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { togglePlay() },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp)
                        .testTag("btn_ab_play")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = if (isPlaying) {
                                "Pause " + currentLabel
                            } else {
                                "Play " + currentLabel
                            }
                            stateDescription = if (isPlaying) "Playing" else "Stopped"
                        }
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (isPlaying) "Pause" else "Play", fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = { switchTo(!hearingB) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp)
                        .testTag("btn_ab_switch")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = if (hearingB) {
                                "Hear file A instead, at the same position"
                            } else {
                                "Hear file B instead, at the same position"
                            }
                        }
                ) {
                    Icon(
                        imageVector = Icons.Default.CompareArrows,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (hearingB) "Hear A" else "Hear B", fontWeight = FontWeight.Bold)
                }
            }

            Text(
                text = "Switching keeps the position: press Hear B or Hear A and the same point " +
                    "plays in the other file.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("txt_ab_switch_note")
            )

            FeatureGuideButton(
                featureTitle = "A/B Two Files",
                onClick = { showGuide = true },
                testTag = "btn_feature_guide_ab_compare"
            )
        }
    }

    if (showGuide) {
        SingleFeatureGuideDialog(
            topic = FeatureGuideTopic.AUDIO_AB_COMPARE,
            onDismiss = { showGuide = false }
        )
    }
}
