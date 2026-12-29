package com.example.ui.studio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
import com.example.accessibility.AccessibilityHelper
import com.example.audio.Chapter
import com.example.ui.components.AccessibleEffectSlider
import kotlin.math.roundToInt

/**
 * Chapters: finds the pauses in a recording and makes one chapter out of each.
 *
 * Nothing is cut here. A chapter starts where the words come back after a long pause, so a two hour
 * class can be jumped through instead of scrubbed. Every chapter is one item on its own, marked as a
 * heading, so TalkBack's heading swipe moves from chapter to chapter, and each one says where it
 * starts and how long it lasts. The same list can be turned into cue markers, so Previous Cue and
 * Next Cue work with them too.
 */
@Composable
fun ChapterMarkersPanel(
    chapters: List<Chapter>,
    busy: Boolean = false,
    progressPercent: Int = 0,
    summary: String = "",
    hasAudio: Boolean = true,
    onFind: (thresholdDb: Float, minPauseMs: Long, minChapterMs: Long) -> Unit,
    onJump: (Long) -> Unit,
    onAddAsCueMarkers: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    var thresholdDb by remember { mutableFloatStateOf(-40f) }
    var minPauseMs by remember { mutableLongStateOf(2000L) }
    var shortestChapterMs by remember { mutableLongStateOf(15000L) }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("card_workspace_chapters"),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Chapters",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = "Finds the pauses in this recording and starts a chapter where the words " +
                    "come back. Nothing is cut and the audio is not changed. Every chapter is one " +
                    "item, marked as a heading, so a heading swipe moves from chapter to chapter.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("txt_chapters_note")
            )
            AccessibleEffectSlider(
                title = "Silence Threshold",
                value = thresholdDb,
                onValueChange = { thresholdDb = it },
                valueRange = -60f..-20f,
                step = 1f,
                displayValue = "${thresholdDb.roundToInt()} dB",
                spokenDescription = "Silence threshold ${thresholdDb.roundToInt()} decibels. " +
                    "Anything quieter than this counts as a pause.",
                testTag = "slider_chapters_threshold"
            )
            AccessibleEffectSlider(
                title = "How Long a Pause Must Be",
                value = minPauseMs.toFloat(),
                onValueChange = { minPauseMs = it.toLong() },
                valueRange = 500f..5000f,
                step = 100f,
                displayValue = spokenSeconds(minPauseMs),
                spokenDescription = "A pause must last " + spokenSeconds(minPauseMs) +
                    " before it starts a chapter.",
                testTag = "slider_chapters_min_pause"
            )
            AccessibleEffectSlider(
                title = "Shortest Chapter",
                value = shortestChapterMs.toFloat(),
                onValueChange = { shortestChapterMs = it.toLong() },
                valueRange = 5000f..300000f,
                step = 5000f,
                displayValue = spokenSeconds(shortestChapterMs),
                spokenDescription = "No chapter is shorter than " + spokenSeconds(shortestChapterMs) + ".",
                testTag = "slider_chapters_shortest"
            )
            Button(
                onClick = { onFind(thresholdDb, minPauseMs, shortestChapterMs) },
                enabled = !busy && hasAudio,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_chapters_find")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Find chapters now, one at each long pause in this recording"
                    }
            ) { Text("Find Chapters", fontWeight = FontWeight.Bold) }
            if (!hasAudio) {
                Text(
                    text = "Open a recording first, then find its chapters.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("txt_chapters_no_audio")
                )
            }
            if (busy) {
                LinearProgressIndicator(
                    progress = { progressPercent.coerceIn(0, 100) / 100f },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Finding chapters, $progressPercent percent.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .testTag("txt_chapters_progress")
                        .semantics { liveRegion = LiveRegionMode.Polite }
                )
            }
            if (summary.isNotEmpty()) {
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .testTag("txt_chapters_summary")
                        .semantics { liveRegion = LiveRegionMode.Polite }
                )
            }
            if (chapters.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = onAddAsCueMarkers,
                        enabled = !busy,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_chapters_add_cues")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Add these " + chapters.size +
                                    " chapters to Cue Points, so Previous Cue and Next Cue work with them"
                            }
                    ) { Text("Add as Cue Markers", fontWeight = FontWeight.Bold) }
                    OutlinedButton(
                        onClick = onClear,
                        enabled = !busy,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_chapters_clear")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Clear the chapter list"
                            }
                    ) { Text("Clear", fontWeight = FontWeight.Bold) }
                }
                Text(
                    text = "The times come from the last scan. Find them again after you cut or trim.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("txt_chapters_stale_note")
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    chapters.forEach { chapter ->
                        val where = AccessibilityHelper.formatTimeSpoken(chapter.startMs)
                        val length = AccessibilityHelper.formatTimeSpoken(chapter.lengthMs)
                        OutlinedButton(
                            onClick = { onJump(chapter.startMs) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_chapter_${chapter.number}")
                                .semantics(mergeDescendants = true) {
                                    heading()
                                    role = Role.Button
                                    contentDescription = "Chapter " + chapter.number + " of " +
                                        chapters.size + ". Starts at " + where + ". Length " +
                                        length + ". Double tap to jump here."
                                }
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text("Chapter ${chapter.number}", fontWeight = FontWeight.Bold)
                                Text(
                                    text = "Starts at $where. Length $length.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** A length in words for the sliders: "2 seconds", "15 seconds", "1 minute 30 seconds". */
private fun spokenSeconds(millis: Long): String {
    val seconds = (millis / 1000L).coerceAtLeast(0L)
    if (seconds < 60L) {
        return if (seconds == 1L) "1 second" else "$seconds seconds"
    }
    val minutes = seconds / 60L
    val rest = seconds % 60L
    val minuteText = if (minutes == 1L) "1 minute" else "$minutes minutes"
    if (rest == 0L) return minuteText
    return "$minuteText $rest seconds"
}
