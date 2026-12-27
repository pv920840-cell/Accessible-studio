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
    var punchInMs by remember { mutableLongStateOf(-1L) }
    var punchOutMs by remember { mutableLongStateOf(-1L) }
    var punchTargetTrack by remember { mutableStateOf(-1) }
    var loopRecord by remember { mutableStateOf(false) }

    fun setDelay(value: Long) {
        val next = value.coerceIn(0L, 500L)
        delayMs = next
        delayStore.edit().putLong("delayMs", next).apply()
        speak("Delay $next milliseconds")
    }

    fun punchRange(): Pair<Long, Long>? {
        val start = punchInMs
        val end = punchOutMs
        if (start < 0L || end <= start) return null
        return start to end
    }

    /**
     * Replaces the marked range on one track with the new take: a clip that crosses the start is
     * trimmed to it, a clip that crosses the end keeps its tail as a clip of its own, a clip wholly
     * inside the range goes, and the take takes its place. Nothing else on the track moves.
     */
    fun replaceRange(trackIndex: Int, startMs: Long, endMs: Long, take: AudioTimelineClip) {
        val track = tracks.getOrNull(trackIndex) ?: return
        val result = ArrayList<AudioTimelineClip>()
        for (clip in track.clips) {
            val clipStart = clip.startMs
            val clipEnd = clip.endMs
            if (clipEnd <= startMs || clipStart >= endMs) {
                result.add(clip)
                continue
            }
            if (clipStart < startMs) {
                result.add(clip.copy(lengthMs = startMs - clipStart))
            }
            if (clipEnd > endMs) {
                val tailOffset = clip.sourceOffsetMs + (endMs - clipStart)
                result.add(
                    clip.copy(
                        id = clip.id + "-tail",
                        startMs = endMs,
                        sourceOffsetMs = tailOffset,
                        lengthMs = clipEnd - endMs,
                        fadeInMs = 0L
                    )
                )
            }
        }
        val existing = result.firstOrNull {
            it.startMs == take.startMs && it.endMs == take.endMs && it.name.startsWith("Punch take")
        }
        if (existing != null) {
            result.remove(existing)
            result.add(existing.withTakeAdded(take.source))
        } else {
            result.add(take)
        }
        tracks[trackIndex] = track.copy(clips = result.sortedBy { it.startMs })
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

    fun stopTake(punchMode: Boolean = false) {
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
        val range = punchRange()
        if (punchMode && range != null && punchTargetTrack in tracks.indices) {
            val (startMs, endMs) = range
            val wanted = ((endMs - startMs) / 1000.0 * sampleRate).toInt().coerceAtLeast(1)
            val passes = if (loopRecord) (trimmed.size / wanted).coerceAtLeast(1) else 1
            var added = 0
            for (pass in 0 until passes) {
                val from = pass * wanted
                if (from >= trimmed.size) break
                val to = (from + wanted).coerceAtMost(trimmed.size)
                val slice = trimmed.copyOfRange(from, to)
                if (slice.isEmpty()) break
                val clip = AudioTimelineClip(
                    id = "clip-$nextClipNumber",
                    name = "Punch take $nextClipNumber",
                    source = AudioTimelineMixdown.MemorySource(slice, 1),
                    startMs = startMs,
                    sourceOffsetMs = 0L,
                    lengthMs = (slice.size * 1000L) / sampleRate.coerceAtLeast(1)
                )
                nextClipNumber += 1
                replaceRange(punchTargetTrack, startMs, endMs, clip)
                added += 1
            }
            if (added > 1) {
                speak("Recorded $added takes over the marked range, take $added of $added is playing")
            } else {
                speak("Punch take replaced the marked range and the rest of the track is unchanged")
            }
            return
        }
        addTake("Recorded take $nextClipNumber", AudioTimelineMixdown.MemorySource(trimmed, 1))
        speak("Recorded take added to its own track, lined up with the backing")
    }

    fun startTake(fromMs: Long = 0L, stopAtMs: Long = -1L) {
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
                player.play(startFromMs = fromMs, endLimitMs = null, loopSegment = false)
                isRecordingTake = true
                if (stopAtMs > fromMs) {
                    if (loopRecord) {
                        scope.launch {
                            while (isRecordingTake) {
                                kotlinx.coroutines.delay((stopAtMs - fromMs).coerceAtLeast(1L))
                                if (!isRecordingTake) break
                                player.play(startFromMs = fromMs, endLimitMs = null, loopSegment = false)
                            }
                        }
                    } else {
                        scope.launch {
                            kotlinx.coroutines.delay((stopAtMs - fromMs).coerceAtLeast(1L))
                            if (isRecordingTake) stopTake(punchMode = true)
                        }
                    }
                }
            },
            onError = { message ->
                player.stop()
                speak("The microphone could not start: $message")
            }
        )
    }

    fun startPunchTake() {
        val range = punchRange()
        if (range == null) {
            speak("Set the punch in and the punch out first")
            return
        }
        if (selectedTrack !in tracks.indices) {
            speak("Select the track the punch goes on first")
            return
        }
        punchTargetTrack = selectedTrack
        startTake(fromMs = range.first, stopAtMs = range.second)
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

            OutlinedButton(
                onClick = {
                    loopRecord = !loopRecord
                    speak(if (loopRecord) "Loop recording on, each pass is kept as a take" else "Loop recording off")
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_timeline_loop_record")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        stateDescription = if (loopRecord) "On" else "Off"
                        contentDescription = "Loop recording"
                    }
            ) { Text(if (loopRecord) "Loop Recording: On" else "Loop Recording: Off") }

            Text(
                text = "Punch in and punch out",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = "Punch in: ${if (punchInMs < 0L) "not set" else "%.2f seconds".format(punchInMs / 1000.0)}, " +
                    "punch out: ${if (punchOutMs < 0L) "not set" else "%.2f seconds".format(punchOutMs / 1000.0)}",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag("txt_timeline_punch")
            )
            OutlinedButton(
                onClick = {
                    val track = tracks.getOrNull(selectedTrack)
                    val clip = track?.clips?.getOrNull(selectedClip)
                    if (clip == null) {
                        speak("Select the clip to punch inside first")
                    } else {
                        punchInMs = clip.startMs
                        punchOutMs = clip.endMs
                        speak(
                            "Punch set from %.2f to %.2f seconds".format(
                                clip.startMs / 1000.0,
                                clip.endMs / 1000.0
                            )
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_timeline_punch_from_clip")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Set the punch in and punch out from the selected clip"
                    }
            ) { Text("Set Punch From Clip") }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = {
                        if (punchInMs < 0L) speak("Set the punch in first") else {
                            punchInMs = (punchInMs - stepMs).coerceAtLeast(0L)
                            speak("Punch in at %.2f seconds".format(punchInMs / 1000.0))
                        }
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_timeline_punch_in_earlier")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Move the punch in earlier"
                        }
                ) { Text("Punch In Earlier") }

                OutlinedButton(
                    onClick = {
                        if (punchInMs < 0L) speak("Set the punch in first") else {
                            punchInMs = punchInMs + stepMs
                            speak("Punch in at %.2f seconds".format(punchInMs / 1000.0))
                        }
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_timeline_punch_in_later")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Move the punch in later"
                        }
                ) { Text("Punch In Later") }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = {
                        if (punchOutMs < 0L) speak("Set the punch out first") else {
                            punchOutMs = (punchOutMs - stepMs).coerceAtLeast(0L)
                            speak("Punch out at %.2f seconds".format(punchOutMs / 1000.0))
                        }
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_timeline_punch_out_earlier")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Move the punch out earlier"
                        }
                ) { Text("Punch Out Earlier") }

                OutlinedButton(
                    onClick = {
                        if (punchOutMs < 0L) speak("Set the punch out first") else {
                            punchOutMs = punchOutMs + stepMs
                            speak("Punch out at %.2f seconds".format(punchOutMs / 1000.0))
                        }
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_timeline_punch_out_later")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Move the punch out later"
                        }
                ) { Text("Punch Out Later") }
            }

            OutlinedButton(
                onClick = {
                    if (isRecordingTake) stopTake(punchMode = true) else startPunchTake()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("btn_timeline_punch_record")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Record a punch take over the marked range"
                    }
            ) { Text("Record Punch Take") }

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

                if (clip.takeCount > 1) {
                    Text(
                        text = "Take ${clip.takeIndex.coerceIn(0, clip.takeCount - 1) + 1} of ${clip.takeCount}",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.testTag("txt_timeline_take")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = {
                                val next = (clip.takeIndex - 1).coerceAtLeast(0)
                                updateSelectedClip { it.copy(takeIndex = next) }
                                speak("Take ${next + 1} of ${clip.takeCount}")
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_timeline_previous_take")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Previous take"
                                }
                        ) { Text("Previous Take") }

                        OutlinedButton(
                            onClick = {
                                val next = (clip.takeIndex + 1).coerceAtMost(clip.takeCount - 1)
                                updateSelectedClip { it.copy(takeIndex = next) }
                                speak("Take ${next + 1} of ${clip.takeCount}")
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_timeline_next_take")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Next take"
                                }
                        ) { Text("Next Take") }
                    }
                }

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
