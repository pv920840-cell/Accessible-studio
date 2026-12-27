package com.example.ui.studio

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.accessibility.AccessibilityHelper
import com.example.audio.AudioPlayerManager
import com.example.audio.AudioRecorderManager
import com.example.audio.AudioTimelineClip
import com.example.audio.AudioTimelineMixdown
import com.example.audio.AudioTimelineProject
import com.example.audio.AudioTimelineTrack
import kotlinx.coroutines.launch

/**
 * The multi-track audio timeline.
 *
 * Tracks are rows. Every action is a button with a spoken result, so the whole timeline can be
 * built without dragging anything: add a track, put the open recording or a picked file on it,
 * move a clip along by a step, change its volume, fade it, move it to another track, then mix the
 * whole thing down into the one open recording.
 *
 * Nothing here holds audio in a way the studio did not already: a clip is either the open
 * recording or a file that was decoded, and the mixdown streams the result into a work file.
 */
@Composable
fun AudioTimelineSection(
    sessionTitle: String,
    pcm: ShortArray,
    sampleRate: Int,
    isHighContrast: Boolean,
    modifier: Modifier = Modifier,
    playerManager: AudioPlayerManager? = null,
    recorderManager: AudioRecorderManager? = null,
    decodeFile: (suspend (Uri) -> Pair<ShortArray, String>?)? = null,
    onMixDown: ((project: AudioTimelineProject, stereo: Boolean) -> Unit)? = null
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    val tracks = remember { mutableStateListOf<AudioTimelineTrack>() }
    var selectedTrack by remember { mutableStateOf(-1) }
    var selectedClip by remember { mutableStateOf(-1) }
    var stepMs by remember { mutableLongStateOf(250L) }
    var stereo by remember { mutableStateOf(false) }
    var nextClipNumber by remember { mutableStateOf(1) }

    val project = AudioTimelineProject(tracks = tracks.toList(), stereo = stereo)

    fun speak(message: String) {
        AccessibilityHelper.announceAction(view, context, message)
    }

    // Recording over the timeline. The delay is how late the phone's recording path lands a take;
    // it is trimmed off the head of every new take and remembered on this device, so the take lines
    // up with the backing without him moving it afterwards.
    val delayStore = remember { context.getSharedPreferences("timeline_sync", android.content.Context.MODE_PRIVATE) }
    var delayMs by remember { mutableLongStateOf(delayStore.getLong("delayMs", 0L)) }
    var isRecordingTake by remember { mutableStateOf(false) }

    fun setDelay(value: Long) {
        val next = value.coerceIn(0L, 500L)
        delayMs = next
        delayStore.edit().putLong("delayMs", next).apply()
        speak("Delay $next milliseconds")
    }

    fun addTake(name: String, source: AudioTimelineMixdown.ClipSource) {
        val number = tracks.size + 1
        val lengthMs = (source.sampleCount * 1000L) / sampleRate.coerceAtLeast(1)
        if (lengthMs <= 0L) {
            speak("Nothing was recorded")
            return
        }
        val clip = AudioTimelineClip(
            id = "clip-$nextClipNumber",
            name = name,
            source = source,
            startMs = 0L,
            sourceOffsetMs = 0L,
            lengthMs = lengthMs
        )
        nextClipNumber += 1
        tracks.add(AudioTimelineTrack(id = "track-$number", name = "Track $number", clips = listOf(clip)))
        selectedTrack = tracks.lastIndex
        selectedClip = 0
    }

    fun startTake() {
        val player = playerManager
        val recorder = recorderManager
        if (player == null || recorder == null) {
            speak("Recording is not available here")
            return
        }
        if (!project.hasClips) {
            speak("Put the backing on the timeline first")
            return
        }
        val rendered = AudioTimelineMixdown.render(
            context = context,
            project = project,
            sampleRate = sampleRate,
            stereo = false,
            title = "Timeline backing"
        )
        if (rendered == null) {
            speak("The timeline could not be prepared, so nothing was recorded")
            return
        }
        val frames = rendered.sampleCount
        if (frames <= 0L || frames > 40_000_000L) {
            rendered.delete()
            speak("That timeline is too long to play back here")
            return
        }
        val backing = ShortArray(frames.toInt())
        rendered.read(0L, backing, frames.toInt())
        rendered.delete()
        player.stop()
        player.loadPcmData(backing, sampleRate)
        recorder.startRecording(
            onSuccess = {
                speak("Recording over the timeline")
                player.play(startFromMs = 0L, endLimitMs = null, loopSegment = false)
                isRecordingTake = true
            },
            onError = { message ->
                player.stop()
                speak("The microphone could not start: $message")
            }
        )
    }

    fun stopTake() {
        val player = playerManager
        val recorder = recorderManager
        if (player == null || recorder == null) return
        val take = recorder.stopRecording()
        player.stop()
        isRecordingTake = false
        if (take == null || take.isEmpty()) {
            speak("Nothing was recorded")
            return
        }
        val drop = ((delayMs.toDouble() / 1000.0) * sampleRate).toInt().coerceIn(0, (take.size - 1).coerceAtLeast(0))
        val trimmed = if (drop > 0) take.copyOfRange(drop, take.size) else take
        addTake("Recorded take $nextClipNumber", AudioTimelineMixdown.MemorySource(trimmed, 1))
        speak("Recorded take added to its own track, lined up with the backing")
    }

    fun ensureTrack(): Int {
        if (tracks.isEmpty()) {
            tracks.add(AudioTimelineTrack(id = "track-1", name = "Track 1"))
        }
        if (selectedTrack !in tracks.indices) selectedTrack = 0
        return selectedTrack
    }

    fun addClip(name: String, source: AudioTimelineMixdown.ClipSource) {
        val trackIndex = ensureTrack()
        val track = tracks[trackIndex]
        val startMs = track.lengthMs
        val lengthMs = (source.sampleCount * 1000L) / sampleRate.coerceAtLeast(1)
        if (lengthMs <= 0L) {
            speak("That recording is empty, so it was not added")
            return
        }
        val clip = AudioTimelineClip(
            id = "clip-$nextClipNumber",
            name = name,
            source = source,
            startMs = startMs,
            sourceOffsetMs = 0L,
            lengthMs = lengthMs
        )
        nextClipNumber += 1
        tracks[trackIndex] = track.copy(clips = track.clips + clip)
        selectedClip = tracks[trackIndex].clips.lastIndex
        speak("Added ${clip.describe()} to ${track.name}")
    }

    val pickLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        if (decodeFile == null) {
            speak("Adding a file is not available here")
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            speak("Reading the file")
            val decoded = decodeFile(uri)
            if (decoded == null || decoded.first.isEmpty()) {
                speak("That file could not be read, so nothing was added")
                return@launch
            }
            addClip(decoded.second, AudioTimelineMixdown.MemorySource(decoded.first, 1))
        }
    }

    fun updateTrack(index: Int, change: (AudioTimelineTrack) -> AudioTimelineTrack) {
        if (index in tracks.indices) tracks[index] = change(tracks[index])
    }

    fun updateSelectedClip(change: (AudioTimelineClip) -> AudioTimelineClip) {
        if (selectedTrack !in tracks.indices) return
        val track = tracks[selectedTrack]
        if (selectedClip !in track.clips.indices) return
        val clips = track.clips.toMutableList()
        clips[selectedClip] = change(clips[selectedClip])
        tracks[selectedTrack] = track.copy(clips = clips)
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Audio Timeline",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = project.describe(),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag("txt_timeline_summary")
            )

            OutlinedButton(
                onClick = {
                    val number = tracks.size + 1
                    tracks.add(AudioTimelineTrack(id = "track-$number", name = "Track $number"))
                    selectedTrack = tracks.lastIndex
                    speak("Added Track $number")
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_timeline_add_track")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Add a track"
                    }
            ) { Text("Add Track") }

            OutlinedButton(
                onClick = {
                    if (pcm.isEmpty()) {
                        speak("There is no open recording to add")
                    } else {
                        addClip(sessionTitle, AudioTimelineMixdown.MemorySource(pcm, 1))
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_timeline_add_open_recording")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Add the open recording as a clip"
                    }
            ) { Text("Add Open Recording") }

            OutlinedButton(
                onClick = { pickLauncher.launch(arrayOf("audio/*")) },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_timeline_add_file")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Add an audio file as a clip"
                    }
            ) { Text("Add Audio File") }

            Text(
                text = "Record over the timeline",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = if (isRecordingTake) "Recording now" else "Not recording",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag("txt_timeline_record_state")
            )
            OutlinedButton(
                onClick = { if (isRecordingTake) stopTake() else startTake() },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("btn_timeline_record")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        stateDescription = if (isRecordingTake) "Recording active" else "Idle"
                        contentDescription = if (isRecordingTake) "Stop Recording" else "Start Recording"
                    }
            ) { Text(if (isRecordingTake) "Stop Recording" else "Start Recording") }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = { setDelay(delayMs - 10L) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_timeline_delay_down")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Recording delay down by 10 milliseconds"
                        }
                ) { Text("Delay Down") }

                OutlinedButton(
                    onClick = { setDelay(delayMs + 10L) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_timeline_delay_up")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Recording delay up by 10 milliseconds"
                        }
                ) { Text("Delay Up") }
            }
            Text(
                text = "Recording delay $delayMs milliseconds, trimmed off the start of every new take",
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.testTag("txt_timeline_delay")
            )

            if (tracks.isNotEmpty()) {
                Text(
                    text = "Tracks",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.semantics { heading() }
                )
                tracks.forEachIndexed { index, track ->
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = track.describe(),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.testTag("txt_timeline_track_${index + 1}")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = {
                                    selectedTrack = index
                                    selectedClip = track.clips.lastIndex
                                    speak("Selected ${track.name}")
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_timeline_select_track_${index + 1}")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = "Select ${track.name}"
                                    }
                            ) { Text("Select") }

                            OutlinedButton(
                                onClick = {
                                    val nowMuted = !track.muted
                                    updateTrack(index) { it.copy(muted = nowMuted) }
                                    speak(if (nowMuted) "${track.name} muted" else "${track.name} unmuted")
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_timeline_mute_track_${index + 1}")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = if (track.muted) "Unmute ${track.name}" else "Mute ${track.name}"
                                    }
                            ) { Text(if (track.muted) "Unmute" else "Mute") }

                            OutlinedButton(
                                onClick = {
                                    val level = (track.volume - 0.1f).coerceIn(0f, 2f)
                                    updateTrack(index) { it.copy(volume = level) }
                                    speak("${track.name} volume ${(level * 100).toInt()} percent")
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_timeline_volume_down_${index + 1}")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = "Turn ${track.name} volume down"
                                    }
                            ) { Text("Volume Down") }

                            OutlinedButton(
                                onClick = {
                                    val level = (track.volume + 0.1f).coerceIn(0f, 2f)
                                    updateTrack(index) { it.copy(volume = level) }
                                    speak("${track.name} volume ${(level * 100).toInt()} percent")
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_timeline_volume_up_${index + 1}")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = "Turn ${track.name} volume up"
                                    }
                            ) { Text("Volume Up") }

                            OutlinedButton(
                                onClick = {
                                    tracks.removeAt(index)
                                    if (selectedTrack >= tracks.size) selectedTrack = tracks.lastIndex
                                    selectedClip = -1
                                    speak("Removed ${track.name}")
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_timeline_delete_track_${index + 1}")
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = "Delete ${track.name}"
                                    }
                            ) { Text("Delete Track") }
                        }
                    }
                }
            }

            val track = tracks.getOrNull(selectedTrack)
            val clip = track?.clips?.getOrNull(selectedClip)
            if (track != null && clip != null) {
                Text(
                    text = "Selected clip",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = clip.describe(),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.testTag("txt_timeline_selected_clip")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1000L to "1 second", 250L to "250 milliseconds", 50L to "50 milliseconds").forEach { (value, label) ->
                        OutlinedButton(
                            onClick = {
                                stepMs = value
                                speak("Step $label")
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_timeline_step_$value")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Set step to $label"
                                }
                        ) { Text(label) }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = {
                            updateSelectedClip { it.copy(startMs = (it.startMs - stepMs).coerceAtLeast(0L)) }
                            val moved = tracks[selectedTrack].clips[selectedClip]
                            speak("${moved.name} starts at ${moved.startMs / 1000.0} seconds")
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_timeline_start_earlier")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Move the clip earlier"
                            }
                    ) { Text("Earlier") }

                    OutlinedButton(
                        onClick = {
                            updateSelectedClip { it.copy(startMs = it.startMs + stepMs) }
                            val moved = tracks[selectedTrack].clips[selectedClip]
                            speak("${moved.name} starts at ${moved.startMs / 1000.0} seconds")
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_timeline_start_later")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Move the clip later"
                            }
                    ) { Text("Later") }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = {
                            updateSelectedClip { it.copy(volume = (it.volume - 0.1f).coerceIn(0f, 2f)) }
                            val changed = tracks[selectedTrack].clips[selectedClip]
                            speak("${changed.name} volume ${(changed.volume * 100).toInt()} percent")
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_timeline_clip_volume_down")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Turn the clip volume down"
                            }
                    ) { Text("Clip Volume Down") }

                    OutlinedButton(
                        onClick = {
                            updateSelectedClip { it.copy(volume = (it.volume + 0.1f).coerceIn(0f, 2f)) }
                            val changed = tracks[selectedTrack].clips[selectedClip]
                            speak("${changed.name} volume ${(changed.volume * 100).toInt()} percent")
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_timeline_clip_volume_up")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Turn the clip volume up"
                            }
                    ) { Text("Clip Volume Up") }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = {
                            updateSelectedClip { it.copy(fadeInMs = (it.fadeInMs + stepMs).coerceAtMost(it.lengthMs)) }
                            val changed = tracks[selectedTrack].clips[selectedClip]
                            speak("${changed.name} fades in over ${changed.fadeInMs / 1000.0} seconds")
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_timeline_fade_in")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Make the fade in longer"
                            }
                    ) { Text("Fade In") }

                    OutlinedButton(
                        onClick = {
                            updateSelectedClip { it.copy(fadeOutMs = (it.fadeOutMs + stepMs).coerceAtMost(it.lengthMs)) }
                            val changed = tracks[selectedTrack].clips[selectedClip]
                            speak("${changed.name} fades out over ${changed.fadeOutMs / 1000.0} seconds")
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_timeline_fade_out")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Make the fade out longer"
                            }
                    ) { Text("Fade Out") }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = {
                            if (selectedTrack + 1 !in tracks.indices) {
                                speak("There is no track above")
                                return@OutlinedButton
                            }
                            val moved = tracks[selectedTrack]
                            val clips = moved.clips.toMutableList()
                            val item = clips.removeAt(selectedClip)
                            tracks[selectedTrack] = moved.copy(clips = clips)
                            val above = tracks[selectedTrack + 1]
                            tracks[selectedTrack + 1] = above.copy(clips = above.clips + item)
                            selectedTrack += 1
                            selectedClip = tracks[selectedTrack].clips.lastIndex
                            speak("Moved ${item.name} to ${above.name}")
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_timeline_clip_move_up")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Move the clip to the track above"
                            }
                    ) { Text("Move Up") }

                    OutlinedButton(
                        onClick = {
                            if (selectedTrack - 1 !in tracks.indices) {
                                speak("There is no track below")
                                return@OutlinedButton
                            }
                            val moved = tracks[selectedTrack]
                            val clips = moved.clips.toMutableList()
                            val item = clips.removeAt(selectedClip)
                            tracks[selectedTrack] = moved.copy(clips = clips)
                            val below = tracks[selectedTrack - 1]
                            tracks[selectedTrack - 1] = below.copy(clips = below.clips + item)
                            selectedTrack -= 1
                            selectedClip = tracks[selectedTrack].clips.lastIndex
                            speak("Moved ${item.name} to ${below.name}")
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_timeline_clip_move_down")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Move the clip to the track below"
                            }
                    ) { Text("Move Down") }

                    OutlinedButton(
                        onClick = {
                            updateSelectedClip { it.copy(startMs = it.startMs) }
                            val current = tracks[selectedTrack]
                            val clips = current.clips.toMutableList()
                            val item = clips.removeAt(selectedClip)
                            tracks[selectedTrack] = current.copy(clips = clips)
                            selectedClip = -1
                            speak("Removed ${item.name}")
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_timeline_clip_delete")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Delete the selected clip"
                            }
                    ) { Text("Delete Clip") }
                }
            }

            Spacer(Modifier.height(4.dp))

            OutlinedButton(
                onClick = {
                    stereo = !stereo
                    speak(if (stereo) "Mixing down in stereo" else "Mixing down in mono")
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_timeline_channels")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = if (stereo) "Mix down in mono" else "Mix down in stereo"
                    }
            ) { Text(if (stereo) "Channels: Stereo" else "Channels: Mono") }

            OutlinedButton(
                onClick = {
                    if (!project.hasClips) {
                        speak("There is nothing on the timeline to mix down")
                        return@OutlinedButton
                    }
                    if (onMixDown == null) {
                        speak("Mixing down is not available here")
                        return@OutlinedButton
                    }
                    speak("Mixing the timeline down")
                    onMixDown(project, stereo)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_timeline_mix_down")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Mix the timeline down to one recording"
                    }
            ) { Text("Mix Down To One Recording") }

            Text(
                text = if (isHighContrast) "High contrast is on." else "High contrast is off.",
                style = MaterialTheme.typography.labelSmall
            )
            Spacer(Modifier.width(1.dp))
        }
    }
}
