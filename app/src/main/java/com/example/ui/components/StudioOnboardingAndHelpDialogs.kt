package com.example.ui.components

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Help
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.BuildConfig
import com.example.accessibility.AccessibilityHelper
import com.example.ui.theme.LocalHighContrast
import org.json.JSONObject

object StudioUserGuideContent {
    val HELP_ENGLISH_OVERVIEW =
        """
Accessible Studio is a free audio and video editor for Android, made to be used with TalkBack. It works entirely on the phone: no account, no sign-in, no advertising, no tracking, and no internet needed to edit or export. Every control is a button, a switch or a slider with a spoken label and a spoken value, and nothing has to be dragged.

Accessible Studio gives you 58 features, 38 for video and 20 for audio, and every one of them is built to work with TalkBack.
""".trimIndent()

    val HELP_ENGLISH_GUIDE =
        """
1. Starting a project
• From Home you can make an Audio project, make a Video project, open a recent project, open an exported file, or go straight into a tool.
• File then Open Audio File loads a track from your phone. File then New Blank Project starts an empty project.
• You can keep more than one project open and switch between them.
• Record, or Punch-In, records your voice from the transport bar.
• Settings then Recordings sets the microphone, the sample rate, the input gain, and whether recording pauses and resumes.
• A take is written to the phone as it records, so a crash, a closed app or a flat battery cannot lose it. The recording keeps going with the screen off, and a notification stays in the shade while it runs.
• Voice Recorder says how many minutes there is room for before a take, speaks the highest peak, warns once past the ceiling you set, and drops a mark into the take with Mark this moment. The marks become cue markers when the take stops.
• Microphone lists the phone's own microphone, a wired headset and a Bluetooth headset, and remembers the choice. A call coming in pauses the take, and it carries on when the call ends.
• Listening is its own tool. Skip dead air jumps over quiet stretches while it plays, Replay the last ten seconds goes back ten seconds, Jump back to the last pause goes to the quiet before the words, Compare two places plays point A or point B, and every cue marker can be heard with three seconds around it or renamed. Nothing there cuts or saves anything.
• A project opens where you left it, and the button in the title bar speaks the file: its name, its length, mono or stereo, the rate, where it came from and whether there are unsaved changes.
• Remove Silence has Room tone at the joins, so a join keeps a short piece of the recording's own quiet instead of a hard cut. Auto Splitter has By Size, which cuts parts by megabytes and says how much audio that is. Join has a gap between clips and a button that speaks the total length first. Insert Silence can insert a chosen file at the cursor, not only silence.
• A file opened or shared from another app comes straight into the editor, and the Start recording shortcut on the home screen opens the Voice Recorder on a fresh take.
• If a take was interrupted, Voice Recorder offers it back with Keep this recording or Discard it, saying when it started and how long it is. A take too long to hold in memory is saved into Music, Audio Studio instead.

2. Marking a range and cutting
• Mark Start and Mark End set the part you are working on, and the step size can be changed from very small to very large.
• Trim, Multi Trim, Delete Part, Multi Delete, Splitter, Auto Splitter, Join, Copy, Cut, Mute Selection, Paste, Ripple Delete, Undo and Redo all use the marked range, or the whole track when nothing is marked.
• Mute Selection silences from the Start marker to the playhead, then moves Start to where the silence ends. Place Start where the vocal begins, play on to the next part, and press Mute Selection again; repeat down the song. If the playhead is outside the Start and Finish markers, it silences the whole selection instead.
• The Splitter cuts at the points you set. Auto Splitter cuts every so many seconds, into a number of equal parts, or at about a size per file.
• Remove Silence has Ends Only, which removes the silence at the start and the end, and Remove Silence Now, which shortens long pauses in the middle and keeps a natural pause you set.
• Cue Points and Bookmarks has one Play and Pause button beside Previous Cue, Next Cue and Drop Cue Marker, so you can listen and place a marker without stopping.
• Chapters finds the pauses in a long recording and starts a chapter where the words come back. Every chapter is one item marked as a heading, so a heading swipe moves from chapter to chapter, and each one says where it starts and how long it lasts. Add them as cue markers and Previous Cue and Next Cue work with them too.

3. Listening and moving around
• Play 1 plays only the marked range. Play 2 plays the whole track.
• Smart Zoom changes the step size as you zoom, and speaks the zoom level, the window and the cursor position. It never starts playing by itself.
• Preview plays around the cursor. Rewind and Forward move in audible steps, and their size is set in Settings.
• A/B Two Files opens two separate files and switches between them at the same point, so a recording can be heard next to the export made from it. One button switches, the card says which file is being heard and how long each one is, and the position slider speaks the time in that file.

4. Mixing, narration and ducking
• Mix Audio and Voice Over blend clipboard audio, another open project, or a music file into the track.
• Main and Background volume can be changed while you listen.
• Repeat Loop repeats a short piece of music until it fills the track, and it stops cleanly at the end.
• Auto-Duck has its own tool on the video project screen and in the video workspace. It lowers the music under the voice by the depth you choose (10, 25, 40 or 60 percent), works for a recorded voiceover as well as the video's own audio, and Check the duck says how many decibels it will drop and for how long. The same curve is used by the preview and the export, and the voice itself is never ducked. Thirteen ducking presets from the Tech Assistant for Blind ducking tool sit below the depth buttons, each its own button that says its name and what it does, and the preset you pick is remembered.

5. Cleaning up a recording
• Every effect works on the marked range, or on the whole track when nothing is marked.
• Adaptive Noise Reduction has Learn Noise Profile, Live Preview, and A and B Compare. Repair fixes DC offset and clicks, and Auto Gain evens out the level.
• The noise panel is shorter now: the five ready-made settings are one Presets button below the sliders, the window size is behind a More settings row at the bottom, the two long explanation lines are in the panel's Feature Guide, and the three chain sliders say their name and value only. De-Click is its own entry in Audio Repair, named De-Click Filter.
• Voice Cleaner is trained on speech for the hardest recordings. There is also a noise gate, a de-esser, a click repair, and Pro Tone, which checks the balance of a take and says what it changed.
• AI Noise Reduction is in Audio Repair, spoken as AI Noise Reduction with AI Noise on its button. It needs a model of about 77 megabytes, which the card downloads the first time it is used and which can be deleted again to free the space.
• The card has Download the AI model, Check the AI model and Apply AI Noise Reduction. Check runs one second of test audio through the model and says exactly what happened, so the engine can be tested without a project.
• AI amount mixes the AI result with the original from 50 to 100 percent, and 100 percent is the AI result on its own.
• Applying says when it starts, speaks the percentage in quarters, and says Applied AI Noise Reduction when it is done. Undo puts the original back.
• If the model is not downloaded, or the phone is 32-bit, or the model cannot run, the card says so plainly and uses the regular cleaner instead, with the same Undo.
• Every failure also offers Copy Error, which copies the whole report so it can be pasted into a message.
• The effect cards and presets cover parametric EQ, multiband EQ, dynamic EQ, the 7-band and 10-band graphic equalisers, compressor, multiband compressor, peak limiter, maximiser, transient shaper, delay and echo, reverb, pitch shift that keeps the length, the vocal harmoniser, the vocal doubler, the stereo imager, saturation, the harmonic exciter, flanger and chorus.
• A 20-tool mastering rack adds loudness targets for YouTube, Reels and podcasts.

6. Splitting a song into parts
• Stem Extractor splits a track into two files with the small model, or three with the large AI model: the instrumental, the lead vocals and the backing vocals. Every file it makes is saved as a WAV.
• The card on that screen chooses which model it uses, and says plainly when a model is missing or incomplete instead of splitting anyway.
• Nothing is uploaded. The models run on the phone.

7. Video
• The Multi-Track Timeline is the hub for video. It lists every clip on five rows: Video, Original Audio, Narration, Music and Sound Effects. Each row has Select, Duplicate, Move and Delete, and the music and sound effect rows have a Volume slider.
• Set A and Set B loop a stretch of the timeline. Snap makes a move land on a clip edge, a marker or the playhead, and says which one.
• The cut tools are Trimmer, Multi Trim, Delete Part, Multi Delete, Splitter, Auto Splitter and the video Silence Remover.
• A project can hold more than one video clip. Add a clip, move it earlier or later, duplicate it or delete it, and the export joins the clips in order without re-encoding. When two clips cannot join, the app says which property differs: resolution, frame rate, audio sample rate or channel count.
• Speed runs a clip from 0.25 times to 4 times with the pitch kept. A speed ramp runs a clip from one speed to another, and the single speed is used when no ramp is set.
• Picture in Picture plays a second video small over the picture, in the corner you choose, with its own size and its own start and end.
• Stabilisation smooths hand shake at four strengths, and crops the edges a little to hide the movement.
• Brightness, contrast and saturation each have a slider and a Back to normal button, and the export uses them.
• Colour filters, transitions, keyframes, rotate and flip, resolution and aspect ratio presets, overlays, a music track, bookmarks and chapters are in the visual and output group.
• Apply to Queue Edits adds the edit and returns you to the timeline. Apply to All then Export writes the file, with a choice of quality.

8. Automatic captions
• Captions are written from the video's own sound, on the phone. No speech model is bundled any more: choose the language spoken in the video from a searchable list of the phone's own languages, shown in English, and the phone's offline engine is tried first. Hindi can use an optional downloaded pack of about 141 MB, which is downloaded only when you press it and can be removed again. Nothing is uploaded and no network is used to make captions.
• The Automatic captions card sits on the Multi-Track Timeline and at the top of the Full Video Workspace, and Captions also has its own entry on the video project screen.
• Every caption can be read back, checked, edited, moved, stretched or deleted without seeing it. Words the model was unsure of are named separately in the review list. Choose a caption position and size; the app remembers both.
• Captions never take the app down. A failure speaks one plain sentence. If the app did stop, the next launch says what happened and why.
• One tap shortcuts to Picture in Picture, Speed Ramp and Stabilisation sit beside the caption card.
• If the phone cannot caption the clip and no pack is installed for that language, no captions are added and the app says so. It never substitutes English.

9. Transcript and SRT
• Transcript & SRT is its own tool on the video project screen and in the workspace. It shows the caption words as a transcript.
• Each caption says which kind of cut it will do before you press anything. A caption with measured word times can lose one word on its own; every other caption loses its whole time range. Cutting a caption removes it from the transcript and adds that part of the video to the cuts, so the export skips it.
• The same tool imports an SRT or VTT file and exports the current captions as an SRT file, through the phone's own file picker. Nothing is guessed from character counts.

10. Speaking a narration
• Speak words into a narration: type what should be said, pick one of the phone's own voices, set the rate and the pitch, and it lands on the narration row. Nothing is downloaded.

11. Saving, exporting and files
• Saving keeps the name of the file you opened.
• Exports are written on the phone, audio into Music/Audio Studio and video into Movies/Accessible Studio, and both appear in Exported Files.
• Audio export formats are WAV, 32-bit float WAV, AIFF, MP3, FLAC, M4A, AAC and Opus, each with a real encoder.
• One export writes one finished file for the whole project. A video project joins its clips and mixes its tracks into that single file, and captions, when you add them, are part of that same file's work.
• A video export has an optional loudness target: Off, minus 14 LUFS for YouTube and Reels, minus 16 for a podcast, or minus 23 for broadcast. Measure the video's loudness now speaks the video's current integrated loudness before you choose.
• When the export finishes, the app says what it actually built, read back from the finished file: the name, the length, the file size, the picture size, and whether the file has sound. If it cannot read the file back, it says that instead of guessing.
• Tools then Batch Processing normalises, de-clicks, denoises, strips silence and converts several audio files at once.

12. Settings, About and the User Guide
• Settings holds the export format, High Contrast mode, haptic feedback, the Rewind and Forward speed, the playback speed, Recordings, and the media folder.
• About Accessible Studio holds the version, updates, the WhatsApp group, Credits and Licenses, the full User Guide, What's New, and Copy User Guide, which puts this whole guide on the clipboard so it can be pasted into a message.
• Nothing leaves the phone. There is no account and nothing is uploaded.
""".trimIndent()

    /** The whole guide as one block of text, for the clipboard. */
    val FULL_GUIDE_TEXT: String =
        "Accessible Studio User Guide\n\n" +
            HELP_ENGLISH_OVERVIEW + "\n\n" + HELP_ENGLISH_GUIDE

    const val WELCOME_ENGLISH =
        "Welcome to Accessible Studio — a fast, 100% offline Audio & Video Editor built for everyone with full TalkBack support.\n\n" +
            "How to use:\n" +
            "• Open audio files, record voice, or start a Blank Project from the top File menu.\n" +
            "• Use Edit & Selection to Cut, Copy, Delete, Paste, or Mix multiple audio tracks with Repeat Loop and Auto-Ducking.\n" +
            "• Open Effect for Noise Reduction and 20 Pro DSP tools with built-in Presets & sliders.\n" +
            "• Open Video Studio Multi-Track Timeline Hub to edit parallel tracks, queue edits, and export MP4 with Quality Selection.\n" +
            "• Open Settings -> About Accessible Studio anytime for the full User Guide and What's New."

    fun whatsNewEnglish(
        versionName: String = BuildConfig.VERSION_NAME,
        versionCode: Int = BuildConfig.VERSION_CODE
    ): String =
        "What's New in Version $versionName (Build $versionCode) — Stem Extractor, Timeline Hub & Stability:\n\n" +
            "1. Stem Extractor:\n" +
            "• The Music Rebalance tool is now Stem Extractor and does one job: it splits a track into stems, two with the small on-phone model or three with the large AI model, and saves them all.\n" +
            "• The large AI model is back on that screen as its own card, with one Download button and one Delete button. When the model a run needs is missing or incomplete, the screen says so plainly and does not separate.\n\n" +
            "2. Unified Multi-Track Timeline Hub & Sighted Visual Track Strip:\n" +
            "• Multi-Track Timeline acts directly as the central hub with high-contrast 5-track visual lanes (Video, Original Audio, Voice, Music, SFX), playhead cursor, markers, and grouped tool shortcuts.\n" +
            "• Tapping Apply to Queue Edits inside any hub tool increments the queue cleanly and returns automatically to the Timeline Hub for Apply to All -> Quality Export.\n\n" +
            "3. Cue Points Playback, Memory Hardening & TalkBack Polish:\n" +
            "• Integrated Play/Pause inside Cue Points & Bookmarks, eliminated duplicate large buffer allocations, fixed clipped buttons/headers, and expanded the in-app User Guide."

    val WHATS_NEW_ENGLISH: String
        get() = whatsNewEnglish()

}

/**
 * One Text per line, so TalkBack reads one entry per swipe instead of one long utterance.
 * Section headings such as "3. Listening and moving around" are marked as headings.
 */
@Composable
private fun GuideLines(
    text: String,
    style: androidx.compose.ui.text.TextStyle,
    color: Color
) {
    val lines = remember(text) {
        text.lines().map { it.trim() }.filter { it.isNotEmpty() }
    }
    lines.forEach { line ->
        val isHeading = Regex("^\\d+\\.\\s").containsMatchIn(line) ||
            (line.length <= 48 && !line.startsWith("•"))
        if (isHeading) {
            Text(
                text = line,
                style = style,
                fontWeight = FontWeight.Black,
                color = color,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { heading() }
            )
        } else {
            Text(
                text = line,
                style = style,
                color = color,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun StudioHelpUserGuideDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    var showWhatsNewDialog by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Help,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "User Guide",
                fontWeight = FontWeight.Black,
                modifier = Modifier.testTag("help_dialog_title")
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // English User Guide Section (First)
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Overview",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = StudioUserGuideContent.HELP_ENGLISH_OVERVIEW,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                            .testTag("help_guide_english"),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GuideLines(
                            text = StudioUserGuideContent.HELP_ENGLISH_GUIDE,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Button(
                    onClick = {
                        val clipboard = context.getSystemService(
                            android.content.Context.CLIPBOARD_SERVICE
                        ) as? android.content.ClipboardManager
                        if (clipboard != null) {
                            clipboard.setPrimaryClip(
                                android.content.ClipData.newPlainText(
                                    "Accessible Studio User Guide",
                                    StudioUserGuideContent.FULL_GUIDE_TEXT
                                )
                            )
                            AccessibilityHelper.announceAction(
                                view,
                                "The whole User Guide is on the clipboard. Paste it into a message to send it."
                            )
                            Toast.makeText(context, "User Guide copied.", Toast.LENGTH_SHORT).show()
                        } else {
                            AccessibilityHelper.announceAction(
                                view,
                                "The User Guide could not be copied. Please try again."
                            )
                            Toast.makeText(context, "Could not copy the User Guide.", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("btn_copy_user_guide")
                        .semantics {
                            role = Role.Button
                            contentDescription =
                                "Copy User Guide, copies the whole guide to the clipboard so it can be pasted into a message"
                        },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Share, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Copy User Guide", fontWeight = FontWeight.Black)
                }

            }
        },
        confirmButton = {
            Button(
                onClick = {
                    AccessibilityHelper.announceAction(view, "Closed User Guide")
                    onDismiss()
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("btn_close_help_dialog")
                    .semantics {
                        role = Role.Button
                        contentDescription = "Close User Guide"
                    }
            ) {
                Text("Close", fontWeight = FontWeight.Bold)
            }
        }
    )
}

/**
 * The What's New list. It lives in assets/whats_new.json. Its "en" array holds only the lines for the
 * build being shipped, two or three short lines, newest first; the earlier builds' lines are kept
 * under "history" and are never shown here, so the dialog stays short and reads in a few swipes. A
 * build replaces "en" with its own lines and moves the previous ones into "history". The list is
 * English only now: when the file has no "hi" array the Hindi block is not shown at all, so the
 * English lines are never read out a second time. When the asset is missing or unreadable the
 * hand-written text above is used instead, so the dialog always says something.
 */
private const val MAX_WHATS_NEW_LINES = 3
private data class GeneratedWhatsNew(
    val english: List<String>
)

private fun loadGeneratedWhatsNew(context: Context): GeneratedWhatsNew? {
    val text = try {
        context.assets.open("whats_new.json").bufferedReader().use { it.readText() }
    } catch (missing: Exception) {
        return null
    }
    return try {
        val json = JSONObject(text)
        val english = generatedBullets(json, "en").take(MAX_WHATS_NEW_LINES)
        if (english.isEmpty()) null else GeneratedWhatsNew(english)
    } catch (broken: Exception) {
        null
    }
}

private fun generatedBullets(json: JSONObject, key: String): List<String> {
    val array = json.optJSONArray(key) ?: return emptyList()
    val lines = mutableListOf<String>()
    for (index in 0 until array.length()) {
        val line = array.optString(index).trim()
        if (line.isNotEmpty()) lines.add(line)
    }
    return lines
}

private fun whatsNewEnglishText(generated: GeneratedWhatsNew?): String =
    generated?.english?.joinToString("\n") { "• $it" } ?: StudioUserGuideContent.WHATS_NEW_ENGLISH

@Composable
fun StudioWhatsNewDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val generated = remember { loadGeneratedWhatsNew(context) }
    val view = LocalView.current
    val isHighContrast = LocalHighContrast.current
    val cardBorder = if (isHighContrast) BorderStroke(1.5.dp, Color.White) else null

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        ),
        icon = {
            Icon(
                imageVector = Icons.Default.NewReleases,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "What's New",
                fontWeight = FontWeight.Black,
                modifier = Modifier
                    .testTag("whats_new_dialog_title")
                    .semantics { heading() }
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    color = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(
                        if (isHighContrast) 1.5.dp else 1.dp,
                        if (isHighContrast) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Accessible Studio v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE}) • Recent Features & Bug Fixes",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (isHighContrast) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("whats_new_version_badge")
                    )
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    border = cardBorder,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "What's New in Version ${com.example.BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.semantics { heading() }
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("whats_new_english"),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            (generated?.english ?: emptyList()).forEachIndexed { index, entry ->
                                Text(
                                    text = entry,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .semantics {
                                            contentDescription = "What's New, item ${index + 1} of ${generated?.english?.size ?: 0}. $entry"
                                        }
                                )
                            }
                            if (generated == null) {
                                GuideLines(
                                    text = StudioUserGuideContent.WHATS_NEW_ENGLISH,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }

            }
        },
        confirmButton = {
            Button(
                onClick = {
                    AccessibilityHelper.announceAction(view, "Closed What's New dialog")
                    onDismiss()
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("btn_close_whats_new")
                    .semantics {
                        role = Role.Button
                        contentDescription = "Close What's New dialog"
                    }
            ) {
                Text("Close", fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
fun StudioWelcomeDialog(
    onOk: () -> Unit,
    onDontShowAgain: () -> Unit
) {
    val view = LocalView.current
    AlertDialog(
        onDismissRequest = onOk,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        ),
        icon = {
            Icon(
                imageVector = Icons.Default.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "Welcome to Accessible Studio",
                fontWeight = FontWeight.Black,
                modifier = Modifier.testTag("welcome_dialog_title")
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "How It Works",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = StudioUserGuideContent.WELCOME_ENGLISH,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.testTag("welcome_text_english")
                        )
                    }
                }
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = {
                    AccessibilityHelper.announceAction(view, "Welcome message turned off. It will not appear again when the app opens.")
                    onDontShowAgain()
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("btn_welcome_dont_show")
                    .semantics {
                        role = Role.Button
                        contentDescription =
                            "Welcome message is on. Turn it off so this welcome does not appear again when the app opens."
                    }
            ) {
                Text("Turn Off This Welcome", fontWeight = FontWeight.Bold)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    AccessibilityHelper.announceAction(view, "Welcome message closed")
                    onOk()
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("btn_welcome_ok")
                    .semantics {
                        role = Role.Button
                        contentDescription = "OK. Close welcome message and start using Accessible Studio."
                    }
            ) {
                Text("OK", fontWeight = FontWeight.Bold)
            }
        }
    )
}
