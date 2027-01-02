package com.example.ui.studio

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.accessibility.AccessibilityHelper
import com.example.accessibility.accessibleChipSemantics
import com.example.accessibility.accessibleToggleRow
import com.example.audio.AudioEffectsProEngine
import com.example.audio.AudioTimelineProject
import com.example.audio.AudioExportOptions
import com.example.audio.AudioPlayerManager
import com.example.audio.LongRecording
import com.example.audio.AudioRecorderManager
import com.example.audio.Chapter
import com.example.audio.CuePoint
import com.example.audio.RecordingTakeStore
import com.example.audio.RoformerOnnxSeparator
import com.example.audio.StemSeparationMode
import com.example.audio.SilenceSettings
import com.example.audio.SilenceSpan
import com.example.audio.StudioAudioProcessor
import com.example.audio.StudioVoiceSettings
import com.example.audio.WavAudioProcessor
import com.example.data.MediaRepository
import com.example.data.StudioPreferences
import com.example.storage.StorageExportManager
import com.example.ui.components.AccessibleEffectSlider
import com.example.ui.components.MusicRebalancePanel
import com.example.ui.components.PrecisionStepSelector
import com.example.ui.components.PrecisionTimeReadoutButton
import com.example.ui.components.RecordingMicChoiceDialog
import com.example.ui.components.RecordingPeakCeilingDialog
import com.example.ui.components.RepairAndPlacementCard
import com.example.ui.components.formatTimelineStepShort
import com.example.ui.components.formatTimelineStepSpoken
import com.example.ui.components.spokenDbfs
import com.example.ui.components.rememberThrottledScrubCallback
import com.example.ui.theme.LocalHighContrast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** How much audio fits in one file of this size, as 16-bit WAV at the rate and channels in use. */
private fun sizeSplitIntervalMs(targetMb: Long, sampleRate: Int, channels: Int): Long {
    val bytesPerSecond = sampleRate.coerceAtLeast(8000).toLong() * channels.coerceIn(1, 2).toLong() * 2L
    if (bytesPerSecond <= 0L) return 1000L
    val targetBytes = targetMb.coerceAtLeast(1L) * 1_000_000L
    return ((targetBytes / bytesPerSecond) * 1000L).coerceAtLeast(1000L)
}

/** Says when an unfinished take was started, in words that carry the day as well as the time. */
private fun recordingFoundWhen(startedAtMs: Long): String {
    val day = java.text.SimpleDateFormat("d MMMM yyyy", Locale.US).format(java.util.Date(startedAtMs))
    val time = java.text.SimpleDateFormat("h:mm a", Locale.US).format(java.util.Date(startedAtMs))
    val today = java.text.SimpleDateFormat("yyyyMMdd", Locale.US).format(java.util.Date())
    val startedDay = java.text.SimpleDateFormat("yyyyMMdd", Locale.US).format(java.util.Date(startedAtMs))
    return if (today == startedDay) "today at $time" else "on $day at $time"
}

/** One extra track in the Mix tool, beyond the second track that has its own controls. */
private data class MixExtraTrack(
    val title: String,
    val pcm: ShortArray,
    val volume: Float,
    val offsetMs: Long
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AudioWorkspaceToolsSection(
    tool: AudioFeatureTool,
    sessionTitle: String,
    pcm: ShortArray,
    /** The second channel when the open recording is stereo, so a tool can keep both. */
    rightPcm: ShortArray? = null,
    sampleRate: Int,
    currentPosMs: Long,
    durationMs: Long,
    trimStartMs: Long,
    trimEndMs: Long,
    clipboardPcm: ShortArray?,
    cuePoints: List<CuePoint>,
    audioProcessor: WavAudioProcessor,
    playerManager: AudioPlayerManager,
    recorderManager: AudioRecorderManager,
    mediaRepository: MediaRepository,
    defaultExportFormat: String,
    onUpdateCuePoints: (List<CuePoint>) -> Unit,
    onApplyPcmTransform: (announcement: String, transform: (ShortArray) -> ShortArray) -> Unit,
    /** Runs a transform that needs both stereo channels together, such as loudness normalisation. */
    onApplyStereoTransform: ((announcement: String, transform: (ShortArray, ShortArray) -> Pair<ShortArray, ShortArray>) -> Unit)? = null,
    /** The open long recording, for the tools that can now measure and normalise it. */
    longRecordingForStats: LongRecording? = null,
    onAuditionPreviewBuffer: (ShortArray, String) -> Unit,
    onSeekTo: (Long) -> Unit,
    onOpenRecordPermissionRequest: (onGranted: () -> Unit) -> Unit,
    onUpdatePendingQueueEdit: ((QueuedAudioEdit?) -> Unit)? = null,
    onScrubPreview: ((Long) -> Unit)? = null,
    onUpdateTrimRange: ((Long, Long) -> Unit)? = null,
    onLoadMainAudioPcm: ((ShortArray, Int, String) -> Unit)? = null,
    /** True when the open recording is too long to hold in memory, so a tool has to stream it. */
    mainIsLongRecording: Boolean = false,
    /** A stable name for the open file, so the listening position is remembered for it. */
    listeningFileKey: String = "",
    /** Mixes the timeline down into the one open recording. */
    onMixDownTimeline: ((AudioTimelineProject, Boolean) -> Unit)? = null,
    /** Runs a tool over the open long recording, a chunk at a time, and swaps the result in. */
    onApplyLongAudioTool: ((label: String, work: (LongRecording, (Int) -> Unit) -> LongRecording?) -> Unit)? = null,
    /** Remove Silence over the whole recording, stereo and long files included. */
    onRemoveSilenceAll: ((SilenceSettings) -> Unit)? = null,
    /** Trims the silence at the start and the end, stereo and long files included. */
    onTrimSilenceEnds: ((thresholdDb: Float, keepMs: Long) -> Unit)? = null,
    /** Trims the silence at one end or both, the way GoldWave's Trim Silence does. */
    onTrimSilenceEdge: ((thresholdDb: Float, keepMs: Long, edge: com.example.audio.EdgeTrim) -> Unit)? = null,
    /** The threshold the automatic option worked out from the recording, or null when it has not run. */
    autoThresholdDb: Float? = null,
    /** Works the Silence Threshold out from the recording's own noise floor. */
    onAutoThreshold: (() -> Unit)? = null,
    /** Finds the pauses and lists each one with where it starts and ends. */
    onFindSilences: ((SilenceSettings) -> Unit)? = null,
    /** Removes one of the listed pauses. */
    onRemoveSilenceSpan: ((SilenceSpan, SilenceSettings) -> Unit)? = null,
    onClearSilencePauses: (() -> Unit)? = null,
    silencePauses: List<SilenceSpan> = emptyList(),
    silenceScanning: Boolean = false,
    silenceScanProgress: Int = 0,
    /** Studio Voice over the whole recording, stereo and long files included. */
    onRunStudioVoice: ((trimGaps: Boolean, gapSettings: SilenceSettings, voice: StudioVoiceSettings) -> Unit)? = null,
    onStreamVoiceOverPreview: ((voicePcm: ShortArray, musicPcm: ShortArray, duckLevel: Float, voiceGain: Float, musicVolume: Float, autoDuckEnabled: Boolean, loopMusic: Boolean, startOffsetMs: Long, sampleRate: Int, startFromMs: Long) -> Unit)? = null,
    showTrimExtraControls: Boolean = true,
    onToggleCuePlayPause: (() -> Unit)? = null,
    isCuePlayingOverride: Boolean? = null,
    /** The chapters found by the Chapters tool on this recording, if it has been run. */
    chapters: List<Chapter> = emptyList(),
    chapterScanBusy: Boolean = false,
    chapterScanProgress: Int = 0,
    chapterSummary: String = "",
    onFindChapters: ((thresholdDb: Float, minPauseMs: Long, minChapterMs: Long) -> Unit)? = null,
    onClearChapters: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val view = LocalView.current
    val isHighContrast = LocalHighContrast.current
    val scope = rememberCoroutineScope()

    when (tool) {
        AudioFeatureTool.AUDIO_TIMELINE -> {
            AudioTimelineSection(
                sessionTitle = sessionTitle,
                pcm = pcm,
                sampleRate = sampleRate,
                isHighContrast = isHighContrast,
                playerManager = playerManager,
                recorderManager = recorderManager,
                decodeFile = { uri ->
                    withContext(Dispatchers.IO) {
                        val decoded = audioProcessor.decodeUriToPcm(uri, sampleRate)
                        val name = audioProcessor.queryAudioDisplayName(uri) ?: "Audio clip"
                        if (decoded.isEmpty()) null else decoded to name
                    }
                },
                onMixDown = onMixDownTimeline
            )
        }

        AudioFeatureTool.MIX_TRACKS -> {
            var overlayTitle by remember { mutableStateOf(if (clipboardPcm != null && clipboardPcm.isNotEmpty()) "Clipboard Audio" else "Not selected") }
            var overlayPcm by remember { mutableStateOf(clipboardPcm ?: ShortArray(0)) }
            var mainVol by remember { mutableFloatStateOf(1.0f) }
            var overlayVol by remember { mutableFloatStateOf(0.85f) }
            var mixOffsetMs by remember { mutableLongStateOf(0L) }
            var stepMs by remember { mutableLongStateOf(250L) }
            var applyLimiter by remember { mutableStateOf(true) }
            // A third track and beyond. The second track keeps the controls it has always had.
            var extraTracks by remember { mutableStateOf(listOf<MixExtraTrack>()) }
            val isMixPlaying by playerManager.isPlaying.collectAsState()

            val pickMixLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
                uri ?: return@rememberLauncherForActivityResult
                scope.launch {
                    try {
                        val (decoded, title) = withContext(Dispatchers.IO) {
                            val d = audioProcessor.decodeUriToPcm(uri, sampleRate)
                            val t = audioProcessor.queryAudioDisplayName(uri) ?: "Second Track"
                            d to t
                        }
                        if (decoded.isNotEmpty()) {
                            overlayPcm = decoded
                            overlayTitle = title
                            AccessibilityHelper.announceAction(view, context, "Loaded $title for mixing")
                        } else {
                            Toast.makeText(context, "Could not decode selected mix track.", Toast.LENGTH_LONG).show()
                        }
                    } catch (t: Throwable) {
                        if (t is CancellationException) throw t
                        Toast.makeText(context, "Failed to load track: ${t.localizedMessage ?: "Unsupported format"}", Toast.LENGTH_LONG).show()
                    }
                }
            }

            val addTrackLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
                uri ?: return@rememberLauncherForActivityResult
                scope.launch {
                    try {
                        val (decoded, title) = withContext(Dispatchers.IO) {
                            val d = audioProcessor.decodeUriToPcm(uri, sampleRate)
                            val t = audioProcessor.queryAudioDisplayName(uri) ?: "Extra Track"
                            d to t
                        }
                        if (decoded.isNotEmpty()) {
                            extraTracks = extraTracks + MixExtraTrack(title, decoded, 0.85f, 0L)
                            AccessibilityHelper.announceAction(
                                view,
                                context,
                                "Added " + title + ". " + (extraTracks.size + 1) + " tracks are mixed now."
                            )
                        } else {
                            Toast.makeText(context, "Could not decode the selected track.", Toast.LENGTH_LONG).show()
                        }
                    } catch (t: Throwable) {
                        if (t is CancellationException) throw t
                        Toast.makeText(context, "Failed to load track: ${t.localizedMessage ?: "Unsupported format"}", Toast.LENGTH_LONG).show()
                    }
                }
            }

            val signedSec = String.format(Locale.US, "%+.2f s (%+d ms)", mixOffsetMs / 1000.0, mixOffsetMs)
            val signedDisplay = if (mixOffsetMs == 0L) "0.00 s (0 ms)" else signedSec

            LaunchedEffect(overlayPcm, mixOffsetMs, mainVol, overlayVol, applyLimiter, extraTracks) {
                if (overlayPcm.isNotEmpty()) {
                    val capturedOverlay = overlayPcm
                    val capOffset = mixOffsetMs
                    val capMain = mainVol
                    val capOver = overlayVol
                    val capLim = applyLimiter
                    val capExtras = extraTracks
                    val trackCount = 1 + capExtras.size
                    onUpdatePendingQueueEdit?.invoke(
                        QueuedAudioEdit(
                            toolTitle = AudioFeatureTool.MIX_TRACKS.title,
                            summary = if (trackCount == 1) "Mix $overlayTitle at $signedDisplay"
                            else "Mix $trackCount tracks at $signedDisplay",
                            transform = { src, sr ->
                                val overlays = ArrayList<StudioAudioProcessor.MixOverlay>(1 + capExtras.size)
                                overlays.add(StudioAudioProcessor.MixOverlay(capturedOverlay, capOffset, capOver))
                                for (extra in capExtras) {
                                    overlays.add(StudioAudioProcessor.MixOverlay(extra.pcm, extra.offsetMs, extra.volume))
                                }
                                StudioAudioProcessor.mixManyAudioTracks(src, capMain, overlays, capLim, sr)
                            }
                        )
                    )
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth().testTag("card_workspace_mix_tracks"),
                colors = CardDefaults.cardColors(containerColor = if (isHighContrast) Color(0xFF141414) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Mix Two Audio Tracks", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text("Second Track: $overlayTitle", style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(
                        onClick = { pickMixLauncher.launch(arrayOf("audio/*")) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_mix_pick_track")
                    ) { Text("Pick Second Audio Track") }

                    Text("Sync Timing Offset:", fontWeight = FontWeight.SemiBold)
                    Text(
                        signedDisplay,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("text_mix_sync_offset_value")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = stepMs == 1000L,
                            onClick = { stepMs = 1000L },
                            label = { Text("1s") },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("chip_mix_step_1000")
                        )
                        FilterChip(
                            selected = stepMs == 250L,
                            onClick = { stepMs = 250L },
                            label = { Text("250ms") },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("chip_mix_step_250")
                        )
                        FilterChip(
                            selected = stepMs == 50L,
                            onClick = { stepMs = 50L },
                            label = { Text("50ms") },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("chip_mix_step_50")
                        )
                    }
                    // One slider moves the offset now, with one finger and up and down. The two
                    // step buttons that used to sit here are gone; Reset stays because it is its
                    // own action, not a step.
                    OutlinedButton(
                        onClick = {
                            mixOffsetMs = 0L
                            AccessibilityHelper.announceAction(view, context, "Reset mix offset to 0 milliseconds")
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_mix_time_reset")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Reset mix sync offset to 0 milliseconds"
                            }
                    ) { Text("Reset Sync Offset") }
                    AccessibleEffectSlider(
                        title = "Sync Offset (ms)",
                        value = mixOffsetMs.toFloat(),
                        onValueChange = { mixOffsetMs = it.toLong() },
                        valueRange = -5000f..5000f,
                        step = stepMs.toFloat().coerceAtLeast(50f),
                        displayValue = signedDisplay,
                        spokenDescription = "Mix sync timing offset $signedDisplay",
                        testTag = "slider_mix_offset"
                    )
                    AccessibleEffectSlider(
                        title = "Main Volume",
                        value = mainVol,
                        onValueChange = { nextMain ->
                            mainVol = nextMain
                            if (playerManager.isMixPreviewActive()) {
                                playerManager.updateMixPreviewVolumes(nextMain, overlayVol, applyLimiter)
                            }
                        },
                        valueRange = 0f..1.5f,
                        step = 0.05f,
                        displayValue = "${(mainVol * 100).toInt()}%",
                        spokenDescription = "Main track volume ${(mainVol * 100).toInt()} percent",
                        testTag = "slider_mix_main_vol"
                    )
                    AccessibleEffectSlider(
                        title = "Second Track Volume",
                        value = overlayVol,
                        onValueChange = { nextOver ->
                            overlayVol = nextOver
                            if (playerManager.isMixPreviewActive()) {
                                playerManager.updateMixPreviewVolumes(mainVol, nextOver, applyLimiter)
                            }
                        },
                        valueRange = 0f..1.5f,
                        step = 0.05f,
                        displayValue = "${(overlayVol * 100).toInt()}%",
                        spokenDescription = "Second track volume ${(overlayVol * 100).toInt()} percent",
                        testTag = "slider_mix_overlay_vol"
                    )
                    extraTracks.forEachIndexed { index, extra ->
                        Card(
                            modifier = Modifier.fillMaxWidth().testTag("card_mix_extra_$index"),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isHighContrast) Color(0xFF141414) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                            )
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "Track ${index + 3}: ${extra.title}",
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                AccessibleEffectSlider(
                                    title = "Track ${index + 3} Volume",
                                    value = extra.volume,
                                    onValueChange = { next ->
                                        extraTracks = extraTracks.toMutableList().also { list ->
                                            list[index] = extra.copy(volume = next)
                                        }
                                        if (playerManager.isMixPreviewActive()) {
                                            playerManager.updateMixPreviewGains(
                                                mainVol,
                                                listOf(overlayVol) + extraTracks.map { it.volume },
                                                applyLimiter
                                            )
                                        }
                                    },
                                    valueRange = 0f..1.5f,
                                    step = 0.05f,
                                    displayValue = "${(extra.volume * 100).toInt()}%",
                                    spokenDescription = "Track ${index + 3} volume ${(extra.volume * 100).toInt()} percent",
                                    testTag = "slider_mix_extra_vol_$index"
                                )
                                AccessibleEffectSlider(
                                    title = "Track ${index + 3} Offset (ms)",
                                    value = extra.offsetMs.toFloat(),
                                    onValueChange = { next ->
                                        extraTracks = extraTracks.toMutableList().also { list ->
                                            list[index] = extra.copy(offsetMs = next.toLong())
                                        }
                                    },
                                    valueRange = -5000f..5000f,
                                    step = stepMs.toFloat().coerceAtLeast(50f),
                                    displayValue = String.format(Locale.US, "%+d ms", extra.offsetMs),
                                    spokenDescription = "Track ${index + 3} offset ${extra.offsetMs} milliseconds",
                                    testTag = "slider_mix_extra_offset_$index"
                                )
                                OutlinedButton(
                                    onClick = {
                                        val removed = extra.title
                                        extraTracks = extraTracks.toMutableList().also { it.removeAt(index) }
                                        AccessibilityHelper.announceAction(view, context, "Removed $removed from the mix")
                                    },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_mix_remove_$index")
                                ) { Text("Remove Track ${index + 3}") }
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = { addTrackLauncher.launch(arrayOf("audio/*")) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_mix_add_track")
                    ) { Text("Add Another Track") }
                    Row(
                        modifier = Modifier.fillMaxWidth().accessibleToggleRow(view, "Anti-Clip Peak Limiter", applyLimiter) { nextLim ->
                            applyLimiter = nextLim
                            if (playerManager.isMixPreviewActive()) {
                                playerManager.updateMixPreviewVolumes(mainVol, overlayVol, nextLim)
                            }
                        },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Peak Limiter Protection")
                        Switch(checked = applyLimiter, onCheckedChange = { nextLim ->
                            applyLimiter = nextLim
                            if (playerManager.isMixPreviewActive()) {
                                playerManager.updateMixPreviewVolumes(mainVol, overlayVol, nextLim)
                            }
                        })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        val mixPreviewActiveNow = isMixPlaying && playerManager.isMixPreviewActive()
                        OutlinedButton(
                            onClick = {
                                if (mixPreviewActiveNow) {
                                    playerManager.stop()
                                    AccessibilityHelper.announceAction(view, context, "Stopped audio mix preview")
                                } else if (pcm.isEmpty() && overlayPcm.isEmpty()) {
                                    Toast.makeText(context, "Load audio first to preview mix", Toast.LENGTH_SHORT).show()
                                } else {
                                    val srcOverlay = if (overlayPcm.isNotEmpty()) overlayPcm else pcm
                                    val startPos = if (mixOffsetMs > 0L) (mixOffsetMs - 500L).coerceAtLeast(0L) else 0L
                                    playerManager.startLiveMixPreview(
                                        main = pcm,
                                        overlay = srcOverlay,
                                        startMs = mixOffsetMs,
                                        mainVolume = mainVol,
                                        overlayVolume = overlayVol,
                                        applyPeakLimiter = applyLimiter,
                                        sampleRate = sampleRate,
                                        startFromMs = startPos,
                                        extraTracks = extraTracks.map {
                                            playerManager.buildMixPreviewTrack(it.pcm, it.offsetMs, sampleRate)
                                        },
                                        overlayGains = listOf(overlayVol) + extraTracks.map { it.volume }
                                    )
                                    AccessibilityHelper.announceAction(view, context, "Playing live audio mix preview")
                                }
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_workspace_mix_preview")
                        ) { Text(if (mixPreviewActiveNow) "Stop Preview" else "Preview Mix") }
                        Button(
                            onClick = {
                                if (overlayPcm.isEmpty()) {
                                    Toast.makeText(context, "Pick a second audio file or copy audio first", Toast.LENGTH_SHORT).show()
                                } else {
                                    playerManager.stop()
                                    val mixLine = if (extraTracks.isEmpty()) "Mixed tracks at $signedDisplay"
                                    else "Mixed ${extraTracks.size + 2} tracks at $signedDisplay"
                                    val longRunner = onApplyLongAudioTool
                                    if (mainIsLongRecording && longRunner != null) {
                                        // The recording is too long to hold in memory, so it is read a
                                        // chunk at a time and the other tracks are laid over it.
                                        val tracks = ArrayList<com.example.audio.LongMix.Track>(1 + extraTracks.size)
                                        tracks.add(com.example.audio.LongMix.Track(overlayPcm, mixOffsetMs, overlayVol))
                                        for (extra in extraTracks) {
                                            tracks.add(com.example.audio.LongMix.Track(extra.pcm, extra.offsetMs, extra.volume))
                                        }
                                        val capMainVol = mainVol
                                        val capLimiter = applyLimiter
                                        longRunner(mixLine) { recording, progress ->
                                            com.example.audio.LongMix.mix(
                                                context,
                                                recording,
                                                capMainVol,
                                                tracks,
                                                capLimiter,
                                                sampleRate,
                                                progress
                                            )
                                        }
                                    } else {
                                        onApplyPcmTransform(mixLine) { src ->
                                            val overlays = ArrayList<StudioAudioProcessor.MixOverlay>(1 + extraTracks.size)
                                            overlays.add(StudioAudioProcessor.MixOverlay(overlayPcm, mixOffsetMs, overlayVol))
                                            for (extra in extraTracks) {
                                                overlays.add(StudioAudioProcessor.MixOverlay(extra.pcm, extra.offsetMs, extra.volume))
                                            }
                                            StudioAudioProcessor.mixManyAudioTracks(src, mainVol, overlays, applyLimiter, sampleRate)
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_workspace_mix_apply")
                        ) { Text("Apply Mix", fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }

        AudioFeatureTool.VOICE_OVER -> {
            var musicPcm by remember(clipboardPcm) { mutableStateOf(clipboardPcm ?: ShortArray(0)) }
            var musicTitle by remember(clipboardPcm) {
                mutableStateOf(
                    if (clipboardPcm != null && clipboardPcm.isNotEmpty()) "Background Audio Ready" else "Not selected"
                )
            }
            var preset by remember { mutableStateOf(AudioEffectsProEngine.VoiceOverPreset.TUTORIAL) }
            var autoDuckEnabled by remember { mutableStateOf(preset.autoDuckEnabled) }
            var loopMusic by remember { mutableStateOf(true) }
            var duckFactor by remember { mutableFloatStateOf(preset.duckFactor) }
            var voiceGain by remember { mutableFloatStateOf(preset.voiceGain) }
            var musicVolume by remember { mutableFloatStateOf(preset.musicVolume) }
            var duckPresetId by remember { mutableStateOf("") }
            val isPlayingAudio by playerManager.isPlaying.collectAsState()
            var isPreviewingVoiceOver by remember { mutableStateOf(false) }
            var isRenderingPreview by remember { mutableStateOf(false) }
            var previewRenderJob by remember { mutableStateOf<Job?>(null) }

            LaunchedEffect(isPlayingAudio) {
                if (!isPlayingAudio) {
                    isPreviewingVoiceOver = false
                }
            }

            val selectMainAudioLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
                uri ?: return@rememberLauncherForActivityResult
                previewRenderJob?.cancel()
                isRenderingPreview = false
                isPreviewingVoiceOver = false
                playerManager.stop()
                scope.launch {
                    try {
                        val (decoded, title) = withContext(Dispatchers.IO) {
                            val d = audioProcessor.decodeUriToPcm(uri, sampleRate)
                            val t = audioProcessor.queryAudioDisplayName(uri) ?: "Main Audio"
                            d to t
                        }
                        if (decoded.isNotEmpty()) {
                            onLoadMainAudioPcm?.invoke(decoded, sampleRate, title)
                            AccessibilityHelper.announceAction(view, context, "Selected audio: $title")
                        } else {
                            Toast.makeText(context, "Could not decode selected audio file.", Toast.LENGTH_LONG).show()
                        }
                    } catch (t: Throwable) {
                        if (t is CancellationException) throw t
                        Toast.makeText(context, "Failed to load audio: ${t.localizedMessage ?: "Unsupported format"}", Toast.LENGTH_LONG).show()
                    }
                }
            }

            val selectMusicLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
                uri ?: return@rememberLauncherForActivityResult
                previewRenderJob?.cancel()
                isRenderingPreview = false
                isPreviewingVoiceOver = false
                playerManager.stop()
                scope.launch {
                    try {
                        val (decoded, title) = withContext(Dispatchers.IO) {
                            val d = audioProcessor.decodeUriToPcm(uri, sampleRate)
                            val t = audioProcessor.queryAudioDisplayName(uri) ?: "Background Music"
                            d to t
                        }
                        if (decoded.isNotEmpty()) {
                            musicPcm = decoded
                            musicTitle = title
                            AccessibilityHelper.announceAction(view, context, "Selected music: $title")
                        } else {
                            Toast.makeText(context, "Could not decode selected music file.", Toast.LENGTH_LONG).show()
                        }
                    } catch (t: Throwable) {
                        if (t is CancellationException) throw t
                        Toast.makeText(context, "Failed to load music: ${t.localizedMessage ?: "Unsupported format"}", Toast.LENGTH_LONG).show()
                    }
                }
            }

            LaunchedEffect(musicPcm, autoDuckEnabled, loopMusic, duckFactor, voiceGain, musicVolume) {
                if (musicPcm.isNotEmpty()) {
                    val capMusic = musicPcm
                    val capAutoDuck = autoDuckEnabled
                    val capLoopMusic = loopMusic
                    val capDuck = duckFactor
                    val capVoiceGain = voiceGain
                    val capMusicVol = musicVolume
                    onUpdatePendingQueueEdit?.invoke(
                        QueuedAudioEdit(
                            toolTitle = AudioFeatureTool.VOICE_OVER.title,
                            summary = "Voiceover with $musicTitle (Repeat Loop ${if (capLoopMusic) "On" else "Off"})",
                            transform = { src, sr ->
                                AudioEffectsProEngine.applySmartMusicBedAutoDuck(
                                    voiceTrack = src,
                                    musicPcm = capMusic,
                                    duckLevel = capDuck,
                                    voiceGain = capVoiceGain,
                                    musicBaseVolume = capMusicVol,
                                    autoDuckEnabled = capAutoDuck,
                                    loopMusic = capLoopMusic,
                                    sampleRate = sr
                                )
                            }
                        )
                    )
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth().testTag("card_workspace_voice_over"),
                colors = CardDefaults.cardColors(containerColor = if (isHighContrast) Color(0xFF141414) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Voice Over & Auto-Ducking",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() }
                    )

                    Text(
                        text = "1. Main Audio: ${if (pcm.isNotEmpty()) sessionTitle else "Not selected"}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.testTag("txt_vo_main_audio_status")
                    )
                    OutlinedButton(
                        onClick = { selectMainAudioLauncher.launch(arrayOf("audio/*")) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_vo_select_audio")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Select Audio, main voice track. Current: ${if (pcm.isNotEmpty()) sessionTitle else "Not selected"}"
                            }
                    ) { Text("1. Select Audio", fontWeight = FontWeight.Bold) }

                    Text(
                        text = "2. Background Music: $musicTitle",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.testTag("txt_vo_music_status")
                    )
                    OutlinedButton(
                        onClick = { selectMusicLauncher.launch(arrayOf("audio/*")) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_vo_select_music")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Select Music, background music track. Current: $musicTitle"
                            }
                    ) { Text("2. Select Music", fontWeight = FontWeight.Bold) }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        AudioEffectsProEngine.VoiceOverPreset.entries.forEach { p ->
                            FilterChip(
                                selected = preset == p,
                                onClick = {
                                    preset = p
                                    autoDuckEnabled = p.autoDuckEnabled
                                    duckFactor = p.duckFactor
                                    voiceGain = p.voiceGain
                                    musicVolume = p.musicVolume
                                    duckPresetId = ""
                                    AccessibilityHelper.announceAction(view, context, "Selected preset ${p.displayName}")
                                },
                                label = { Text(p.displayName, fontSize = 11.sp) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }

                    Text("Ducking Presets", fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "Thirteen settings from the Tech Assistant for Blind ducking tool. Each one sets the music level, the voice level, how far the music drops, how fast it fades and how it finds the voice.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        com.example.audio.DuckPresets.all.forEach { duckPreset ->
                            FilterChip(
                                selected = duckPresetId == duckPreset.id,
                                onClick = {
                                    duckPresetId = duckPreset.id
                                    duckFactor = (duckPreset.duckedPercent / 100f).coerceIn(0.02f, 1f)
                                    musicVolume = (duckPreset.musicPercent / 100f).coerceIn(0.10f, 1f)
                                    voiceGain = (duckPreset.voicePercent / 100f).coerceIn(0.70f, 1.80f)
                                    autoDuckEnabled = true
                                    AccessibilityHelper.announceAction(
                                        view,
                                        context,
                                        "Ducking preset ${duckPreset.displayName}. " + duckPreset.description +
                                            " Music at ${duckPreset.musicPercent} percent, dropped to ${duckPreset.duckedPercent} percent while the voice speaks."
                                    )
                                },
                                label = { Text(duckPreset.displayName, fontSize = 11.sp) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                    val chosenDuckPreset = com.example.audio.DuckPresets.byId(duckPresetId)
                    if (chosenDuckPreset != null) {
                        Text(
                            text = "${chosenDuckPreset.displayName}: ${chosenDuckPreset.description} Music at ${chosenDuckPreset.musicPercent} percent, dropped to ${chosenDuckPreset.duckedPercent} percent while the voice speaks.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .accessibleToggleRow(view, "Auto-Ducking", autoDuckEnabled) { autoDuckEnabled = it },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("Auto-Ducking", fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "Lowers music smoothly while speaking and restores during pauses",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = autoDuckEnabled,
                            onCheckedChange = { enabled ->
                                autoDuckEnabled = enabled
                                AccessibilityHelper.announceStateChange(view, "Auto-Ducking", enabled)
                            },
                            modifier = Modifier
                                .testTag("switch_vo_auto_duck")
                                .semantics {
                                    stateDescription = if (autoDuckEnabled) "On" else "Off"
                                    contentDescription = "Auto-Ducking switch"
                                }
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .accessibleToggleRow(
                                view = view,
                                label = "Repeat Loop, match voice length",
                                checked = loopMusic,
                                summary = "Repeats shorter background music across full audio duration and stops cleanly at the end"
                            ) { enabled ->
                                loopMusic = enabled
                            },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("Repeat Loop (Match Audio Length)", fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "Loops shorter music across full audio duration and stops cleanly at the end",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = loopMusic,
                            onCheckedChange = { enabled ->
                                loopMusic = enabled
                                AccessibilityHelper.announceStateChange(
                                    view,
                                    "Repeat Loop, matches full audio length and stops cleanly at end",
                                    enabled
                                )
                            },
                            modifier = Modifier
                                .testTag("switch_vo_loop_music")
                                .semantics {
                                    stateDescription = if (loopMusic) "On" else "Off"
                                    contentDescription = "Repeat Loop switch. Repeats shorter music across full audio length and stops cleanly when audio ends."
                                }
                        )
                    }

                    if (autoDuckEnabled) {
                        AccessibleEffectSlider(
                            title = "Music Duck Level",
                            value = duckFactor,
                            onValueChange = { duckFactor = it },
                            valueRange = 0.1f..0.9f,
                            step = 0.05f,
                            displayValue = "${(duckFactor * 100).toInt()}%",
                            spokenDescription = "Music duck level ${(duckFactor * 100).toInt()} percent while speaking",
                            testTag = "slider_vo_duck_level"
                        )
                    }
                    AccessibleEffectSlider(
                        title = "Voice Gain",
                        value = voiceGain,
                        onValueChange = { voiceGain = it },
                        valueRange = 0.5f..2.0f,
                        step = 0.05f,
                        displayValue = "${(voiceGain * 100).toInt()}%",
                        spokenDescription = "Voice gain ${(voiceGain * 100).toInt()} percent",
                        testTag = "slider_vo_voice_gain"
                    )
                    AccessibleEffectSlider(
                        title = "Music Volume",
                        value = musicVolume,
                        onValueChange = { musicVolume = it },
                        valueRange = 0.1f..1.0f,
                        step = 0.05f,
                        displayValue = "${(musicVolume * 100).toInt()}%",
                        spokenDescription = "Background music volume ${(musicVolume * 100).toInt()} percent",
                        testTag = "slider_vo_music_volume"
                    )

                    Button(
                        onClick = {
                            when {
                                pcm.isEmpty() -> {
                                    AccessibilityHelper.announceAction(view, context, "Tap Select Audio first")
                                    Toast.makeText(context, "Tap Select Audio first", Toast.LENGTH_SHORT).show()
                                }
                                musicPcm.isEmpty() -> {
                                    AccessibilityHelper.announceAction(view, context, "Tap Select Music first")
                                    Toast.makeText(context, "Tap Select Music first", Toast.LENGTH_SHORT).show()
                                }
                                else -> {
                                    previewRenderJob?.cancel()
                                    isRenderingPreview = false
                                    isPreviewingVoiceOver = false
                                    playerManager.stop()
                                    val capMusic = musicPcm
                                    val capAutoDuck = autoDuckEnabled
                                    val capLoopMusic = loopMusic
                                    val capDuck = duckFactor
                                    val capVoiceGain = voiceGain
                                    val capMusicVol = musicVolume
                                    onApplyPcmTransform("Applied Voice Over with $musicTitle") { src ->
                                        AudioEffectsProEngine.applySmartMusicBedAutoDuck(
                                            voiceTrack = src,
                                            musicPcm = capMusic,
                                            duckLevel = capDuck,
                                            voiceGain = capVoiceGain,
                                            musicBaseVolume = capMusicVol,
                                            autoDuckEnabled = capAutoDuck,
                                            loopMusic = capLoopMusic,
                                            sampleRate = sampleRate,
                                            tuning = com.example.audio.DuckPresets.tuningFor(duckPresetId)
                                        )
                                    }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_vo_apply")
                    ) { Text("Apply Voice Over", fontWeight = FontWeight.Bold) }

                    // Accessible Audio Preview Section (Play/Stop before finalizing)
                    Card(
                        modifier = Modifier.fillMaxWidth().testTag("card_vo_audio_preview"),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Audio Preview",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = when {
                                    isRenderingPreview ->
                                        "Preparing voiceover preview with smooth auto-ducking..."
                                    isPreviewingVoiceOver && isPlayingAudio ->
                                        "Playing voiceover preview with smooth auto-ducking..."
                                    pcm.isNotEmpty() && musicPcm.isNotEmpty() ->
                                        "Preview $sessionTitle mixed with $musicTitle before finalizing."
                                    pcm.isEmpty() ->
                                        "Tap Select Audio above to load your main audio file."
                                    else ->
                                        "Tap Select Music above to add background music for your audio preview."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val isActivePreview = isPreviewingVoiceOver && isPlayingAudio
                                OutlinedButton(
                                    enabled = !isRenderingPreview,
                                    onClick = {
                                        when {
                                            pcm.isEmpty() -> {
                                                AccessibilityHelper.announceAction(view, context, "Select Audio first to play preview")
                                                Toast.makeText(context, "Select Audio first", Toast.LENGTH_SHORT).show()
                                            }
                                            musicPcm.isEmpty() -> {
                                                AccessibilityHelper.announceAction(view, context, "Select Music first to play preview")
                                                Toast.makeText(context, "Select Music first", Toast.LENGTH_SHORT).show()
                                            }
                                            else -> {
                                                previewRenderJob?.cancel()
                                                val voiceSnap = pcm
                                                val musicSnap = musicPcm
                                                val capDuck = duckFactor
                                                val capVoiceGain = voiceGain
                                                val capMusicVol = musicVolume
                                                val capAutoDuck = autoDuckEnabled
                                                val capLoopMusic = loopMusic
                                                val srSnap = sampleRate
                                                val fastStream = onStreamVoiceOverPreview
                                                if (fastStream != null) {
                                                    isRenderingPreview = false
                                                    isPreviewingVoiceOver = true
                                                    fastStream(
                                                        voiceSnap,
                                                        musicSnap,
                                                        capDuck,
                                                        capVoiceGain,
                                                        capMusicVol,
                                                        capAutoDuck,
                                                        capLoopMusic,
                                                        0L,
                                                        srSnap,
                                                        0L
                                                    )
                                                } else {
                                                    playerManager.stop()
                                                    isRenderingPreview = true
                                                    previewRenderJob = scope.launch {
                                                        try {
                                                            val previewBuffer = withContext(Dispatchers.Default) {
                                                                AudioEffectsProEngine.applySmartMusicBedAutoDuck(
                                                                    voiceTrack = voiceSnap,
                                                                    musicPcm = musicSnap,
                                                                    duckLevel = capDuck,
                                                                    voiceGain = capVoiceGain,
                                                                    musicBaseVolume = capMusicVol,
                                                                    autoDuckEnabled = capAutoDuck,
                                                                    loopMusic = capLoopMusic,
                                                                    sampleRate = srSnap,
                                                                    tuning = com.example.audio.DuckPresets.tuningFor(duckPresetId)
                                                                )
                                                            }
                                                            isPreviewingVoiceOver = true
                                                            onAuditionPreviewBuffer(previewBuffer, "Playing voiceover audio preview")
                                                        } catch (t: Throwable) {
                                                            if (t is CancellationException) throw t
                                                            isPreviewingVoiceOver = false
                                                            val msg = if (t is OutOfMemoryError) {
                                                                "Not enough memory to preview full voiceover — try Apply Voice Over or Export directly."
                                                            } else {
                                                                "Voiceover preview failed: ${t.localizedMessage ?: "Audio error"}"
                                                            }
                                                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                                            AccessibilityHelper.announceAction(view, context, msg)
                                                        } finally {
                                                            isRenderingPreview = false
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_vo_preview_play")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            stateDescription = when {
                                                isRenderingPreview -> "Preparing"
                                                isActivePreview -> "Playing"
                                                else -> "Stopped"
                                            }
                                            contentDescription = when {
                                                isRenderingPreview -> "Preparing voiceover audio preview"
                                                isActivePreview -> "Replay voiceover audio preview with background music"
                                                else -> "Play voiceover audio preview with background music before finalizing"
                                            }
                                        }
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = when {
                                            isRenderingPreview -> "Preparing..."
                                            isActivePreview -> "Playing Preview..."
                                            else -> "Play Audio Preview"
                                        },
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                OutlinedButton(
                                    onClick = {
                                        previewRenderJob?.cancel()
                                        isRenderingPreview = false
                                        isPreviewingVoiceOver = false
                                        playerManager.stop()
                                        AccessibilityHelper.announceAction(view, context, "Stopped voiceover audio preview")
                                    },
                                    enabled = isRenderingPreview || isActivePreview || isPlayingAudio,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_vo_preview_stop")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Stop voiceover audio preview"
                                        }
                                ) {
                                    Icon(Icons.Default.Stop, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Stop", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }

        AudioFeatureTool.MUSIC_REBALANCE -> {
            var isProcessing by remember { mutableStateOf(false) }
            var progress by remember { mutableFloatStateOf(0f) }
            var stemFiles by remember { mutableStateOf<Map<String, File>>(emptyMap()) }
            // Music in vocals works from the mask the small model keeps beside the stems. This card
            // used to draw the block without ever passing any of that, so it always said a
            // separation was missing, even straight after one. Everything below is the same
            // control the Stem Extractor dialog carries, wired to the same separator state.
            var maskAvailable by remember { mutableStateOf(false) }
            var maskNote by remember { mutableStateOf("") }
            var maskLevel by remember { mutableIntStateOf(0) }
            var isMaskBusy by remember { mutableStateOf(false) }
            var maskThinSaid by remember { mutableStateOf(false) }
            // The mask is a file beside the stems: leaving this card takes it with it, exactly as
            // leaving the Stem Extractor dialog does.
            DisposableEffect(Unit) {
                onDispose { com.example.audio.MdxOnnxSeparator.dropMask() }
            }

            MusicRebalancePanel(
                hasAudioLoaded = pcm.isNotEmpty(),
                isProcessing = isProcessing,
                progress = progress,
                separatedStemNames = stemFiles.keys.toList(),
                maskAvailable = maskAvailable,
                maskNote = maskNote,
                maskLevel = maskLevel,
                isMaskBusy = isMaskBusy,
                onMaskLess = {
                    val next = com.example.audio.MaskSteps.clamp(maskLevel + 1)
                    if (next != maskLevel) {
                        maskLevel = next
                        val warn = next >= com.example.audio.MaskSteps.THIN_FROM && !maskThinSaid
                        if (warn) maskThinSaid = true
                        AccessibilityHelper.announceForAccessibility(
                            context,
                            com.example.audio.MaskSteps.spoken(next) + if (warn) {
                                " " + com.example.audio.MaskSteps.thinWarning(
                                    com.example.audio.MdxOnnxSeparator.lastMaskSession?.vocalFirst ?: true
                                )
                            } else {
                                ""
                            }
                        )
                    }
                },
                onMaskMore = {
                    val next = com.example.audio.MaskSteps.clamp(maskLevel - 1)
                    if (next != maskLevel) {
                        maskLevel = next
                        AccessibilityHelper.announceForAccessibility(
                            context,
                            com.example.audio.MaskSteps.spoken(next)
                        )
                    }
                },
                onMaskPreview = {
                    val sessionNow = com.example.audio.MdxOnnxSeparator.lastMaskSession
                    if (sessionNow == null || pcm.isEmpty()) {
                        AccessibilityHelper.announceForAccessibility(
                            context,
                            com.example.audio.MdxOnnxSeparator.lastMaskNote ?: "Run a separation first."
                        )
                    } else if (!isMaskBusy) {
                        isMaskBusy = true
                        scope.launch {
                            try {
                                val spec = com.example.audio.MdxOnnxSeparator.selectedModel(context)
                                val chunk = com.example.audio.MdxOnnxSeparator.chunkIndexAt(
                                    spec,
                                    sampleRate,
                                    pcm.size,
                                    playerManager.currentPositionMs.value
                                )
                                val startedAt = System.currentTimeMillis()
                                val render = withContext(Dispatchers.Default) {
                                    com.example.audio.MdxOnnxSeparator.renderMask(
                                        spec = spec,
                                        session = sessionNow,
                                        samples = pcm,
                                        right = null,
                                        sampleRate = sampleRate,
                                        power = com.example.audio.MaskSteps.powerOf(maskLevel),
                                        chunkRange = chunk..chunk
                                    )
                                }
                                val took = (System.currentTimeMillis() - startedAt + 500L) / 1000L
                                val preview = render.pcm
                                if (preview == null || preview.isEmpty()) {
                                    AccessibilityHelper.announceForAccessibility(
                                        context,
                                        "The preview could not be made. Run the separation again."
                                    )
                                } else {
                                    playerManager.stop()
                                    playerManager.loadPcmData(
                                        preview,
                                        com.example.audio.MdxOnnxSeparator.MODEL_SAMPLE_RATE
                                    )
                                    // Separation finishes silently. Press Play to hear it.
                                    AccessibilityHelper.announceForAccessibility(
                                        context,
                                        com.example.audio.MaskSteps.spoken(maskLevel) + " " +
                                            com.example.audio.MaskSteps.movedSentence(render.keptFraction) +
                                            " Ready to hear five seconds from where you were, in one channel. " +
                                            "Press Play. That took " + took + " seconds."
                                    )
                                }
                            } catch (t: Throwable) {
                                if (t is CancellationException) throw t
                                AccessibilityHelper.announceForAccessibility(
                                    context,
                                    "The preview failed: " + (t.localizedMessage ?: "error")
                                )
                            } finally {
                                isMaskBusy = false
                            }
                        }
                    }
                },
                onMaskUse = {
                    val sessionNow = com.example.audio.MdxOnnxSeparator.lastMaskSession
                    val targetsNow = stemFiles.values.toList()
                    if (sessionNow == null || pcm.isEmpty() || targetsNow.size != 2) {
                        AccessibilityHelper.announceForAccessibility(
                            context,
                            com.example.audio.MdxOnnxSeparator.lastMaskNote ?: "Run a separation first."
                        )
                    } else if (!isMaskBusy) {
                        isMaskBusy = true
                        scope.launch {
                            try {
                                playerManager.stop()
                                val spec = com.example.audio.MdxOnnxSeparator.selectedModel(context)
                                val render = withContext(Dispatchers.Default) {
                                    com.example.audio.MdxOnnxSeparator.renderMask(
                                        spec = spec,
                                        session = sessionNow,
                                        samples = pcm,
                                        right = null,
                                        sampleRate = sampleRate,
                                        power = com.example.audio.MaskSteps.powerOf(maskLevel),
                                        targets = targetsNow,
                                        isCancelled = { !isActive },
                                        onEstimate = { secs ->
                                            AccessibilityHelper.announceForAccessibility(
                                                context,
                                                "Working. About " + secs + " seconds."
                                            )
                                        }
                                    )
                                }
                                val filesNow = render.files
                                if (filesNow != null) stemFiles = filesNow
                                AccessibilityHelper.announceForAccessibility(
                                    context,
                                    "Done. " +
                                        com.example.audio.MaskSteps.movedSentence(render.keptFraction) +
                                        " Both files are updated and not saved yet."
                                )
                            } catch (t: Throwable) {
                                if (t is CancellationException) throw t
                                AccessibilityHelper.announceForAccessibility(
                                    context,
                                    "Music in vocals failed: " + (t.localizedMessage ?: "error")
                                )
                            } finally {
                                isMaskBusy = false
                            }
                        }
                    }
                },
                onSeparateStems = { mode ->
                    isProcessing = true
                    progress = 0.05f
                    scope.launch {
                        try {
                            val stemsDir = File(context.cacheDir, "stems/hub_active")
                            // No DSP fallback on this screen: when the small model cannot run, say why
                            // and stop, rather than quietly writing different stems.
                            // The small model runs while its switch is on; the large AI model runs
                            // while it is off. When the one that was asked for is not on the phone,
                            // say so plainly and stop, rather than quietly running the other one.
                            val plan = com.example.ui.components.planStemRun(
                                context,
                                com.example.audio.MdxOnnxSeparator.isEngineEnabled(context)
                            )
                            val blockedReason = plan.blockedReason
                            if (blockedReason != null) {
                                AccessibilityHelper.announceAction(view, context, blockedReason)
                                Toast.makeText(context, blockedReason, Toast.LENGTH_LONG).show()
                                return@launch
                            }
                            val onnxForRun = plan.onnxFile
                            if (onnxForRun == null) {
                                val nothingReady = "No model is ready to run. Download one in its card, then tap Separate again."
                                AccessibilityHelper.announceAction(view, context, nothingReady)
                                Toast.makeText(context, nothingReady, Toast.LENGTH_LONG).show()
                                return@launch
                            }
                            // Said before the run starts, not after it: which engine this is.
                            AccessibilityHelper.announceForAccessibility(
                                context,
                                "Separating with " + plan.spokenEngine + "."
                            )
                            var firstMaskMeans: Pair<Float, Float>? = null
                            val stems = withContext(Dispatchers.Default) {
                                stemsDir.listFiles()?.forEach { try { it.delete() } catch (_: Throwable) {} }
                                try {
                                    com.example.audio.MdxOnnxSeparator.separateToFiles(
                                        context = context,
                                        onnxFile = onnxForRun,
                                        samples = pcm,
                                        sampleRate = sampleRate,
                                        mode = plan.mode,
                                        outputDir = stemsDir,
                                        baseName = sessionTitle,
                                        isCancelled = { !isActive },
                                        onFirstChunkMasks = { m0, m1 -> firstMaskMeans = m0 to m1 }
                                    ) { pct -> progress = pct }
                                } catch (ce: CancellationException) {
                                    throw ce
                                } catch (t: Throwable) {
                                    com.example.audio.showAiErrorDialog(context, t)
                                    throw IllegalStateException("AI separation failed", t)
                                }
                            }
                            progress = 1f
                            stemFiles = stems
                            maskLevel = 0
                            maskThinSaid = false
                            val savedNames = stems.keys.map {
                                "${sessionTitle}_${it.replace(" ", "_")}_${plan.mode.stemCount}stems.wav"
                            }
                            val report = StringBuilder()
                            report.append("Separated ").append(stems.size).append(" stems with ")
                                .append(com.example.audio.MdxOnnxSeparator.lastEngineSpoken).append(": ")
                                .append(savedNames.joinToString(" and ")).append(".")
                            val maskMeans = firstMaskMeans
                            if (maskMeans != null) {
                                report.append(" Vocal mask mean ")
                                    .append(String.format(Locale.US, "%.2f", maskMeans.first))
                                    .append(", backing mask mean ")
                                    .append(String.format(Locale.US, "%.2f", maskMeans.second))
                                    .append(".")
                            }
                            val vocalsFile = stems["Vocals"] ?: stems["Vocal"]
                            val instFile = stems["Instruments"] ?: stems["Other"]
                            if (vocalsFile != null && instFile != null) {
                                val vPcm = RoformerOnnxSeparator.readWavPcm16(vocalsFile, pcm.size)
                                val iPcm = RoformerOnnxSeparator.readWavPcm16(instFile, pcm.size)
                                val rmsDb: (ShortArray) -> Double = { s ->
                                    if (s.isEmpty()) -120.0 else {
                                        var acc = 0.0
                                        for (v in s) {
                                            val d = v / 32768.0
                                            acc += d * d
                                        }
                                        val r = kotlin.math.sqrt(acc / s.size)
                                        if (r <= 0.0) -120.0 else 20.0 * kotlin.math.log10(r)
                                    }
                                }
                                val spokenDb: (Double) -> String = { db ->
                                    if (db <= -119.0) "silent" else String.format(Locale.US, "%.1f dBFS", db)
                                }
                                val n = minOf(vPcm.size, iPcm.size, pcm.size)
                                var sumVv = 0.0
                                var sumMm = 0.0
                                var sumVm = 0.0
                                for (i in 0 until n) {
                                    val v = vPcm[i].toDouble() + iPcm[i].toDouble()
                                    val m = pcm[i].toDouble()
                                    sumVv += v * v
                                    sumMm += m * m
                                    sumVm += v * m
                                }
                                val corr = if (sumVv > 0.0 && sumMm > 0.0) sumVm / kotlin.math.sqrt(sumVv * sumMm) else 0.0
                                report.append(" Vocals RMS ").append(spokenDb(rmsDb(vPcm)))
                                    .append(", instruments RMS ").append(spokenDb(rmsDb(iPcm)))
                                    .append(", correlation with the mix ")
                                    .append(String.format(Locale.US, "%.2f", corr))
                                    .append(".")
                            }
                            AccessibilityHelper.announceAction(view, context, report.toString())
                        } catch (t: Throwable) {
                            if (t is CancellationException) throw t
                            Toast.makeText(context, "Stem separation failed: ${t.localizedMessage ?: "Audio processing error"}", Toast.LENGTH_LONG).show()
                        } finally {
                            isProcessing = false
                            // Whatever the run did, the card now reports the separator's own truth:
                            // a kept mask and the reason there is none, never a guess.
                            maskAvailable = com.example.audio.MdxOnnxSeparator.lastMaskSession != null
                            maskNote = com.example.audio.MdxOnnxSeparator.lastMaskNote ?: ""
                        }
                    }
                },
                onAuditionStem = { name ->
                    val file = stemFiles[name]
                    if (file != null && file.exists()) {
                        playerManager.stop()
                        playerManager.loadUri(Uri.fromFile(file))
                        playerManager.play()
                        AccessibilityHelper.announceAction(view, context, "Auditioning $name stem")
                    }
                },
                onExportStems = { mode ->
                    if (stemFiles.isNotEmpty() && !isProcessing) {
                        isProcessing = true
                        progress = 0.05f
                        scope.launch {
                            try {
                                withContext(Dispatchers.IO) {
                                    var idx = 0
                                    stemFiles.forEach { (name, file) ->
                                        idx++
                                        val safeStem = name.replace(" ", "_")
                                        val targetName = "${sessionTitle}_${safeStem}_${mode.stemCount}stems.wav"
                                        StorageExportManager.saveAudioFile(
                                            context = context,
                                            sourceFile = file,
                                            targetFileName = targetName,
                                            mimeType = "audio/wav"
                                        )
                                        progress = idx.toFloat() / stemFiles.size.coerceAtLeast(1)
                                    }
                                }
                                mediaRepository.refreshExports()
                                Toast.makeText(context, "Saved ${stemFiles.size} stem files", Toast.LENGTH_SHORT).show()
                            } catch (t: Throwable) {
                                if (t is CancellationException) throw t
                                Toast.makeText(context, "Export stems failed: ${t.localizedMessage ?: "Storage error"}", Toast.LENGTH_LONG).show()
                            } finally {
                                isProcessing = false
                            }
                        }
                    }
                }
            )
        }

        AudioFeatureTool.RECORD_VOICE -> {
            val isRecording by recorderManager.isRecording.collectAsState()
            val isPaused by recorderManager.isPaused.collectAsState()
            val recordedDurationMs by recorderManager.recordedDurationMs.collectAsState()
            val amplitude by recorderManager.amplitude.collectAsState()
            val isPlayingTake by playerManager.isPlaying.collectAsState()
            var isSavingMp3 by remember { mutableStateOf(false) }
            var savedMp3Summary by remember { mutableStateOf("") }
            val hasRecordedAudio = pcm.isNotEmpty()

            // The take on disk, the peak, the marks and the microphone all report here.
            var pendingTake by remember { mutableStateOf(RecordingTakeStore.pendingTake(context)) }
            var showMicDialog by remember { mutableStateOf(false) }
            var showCeilingDialog by remember { mutableStateOf(false) }
            var micOptions by remember { mutableStateOf(recorderManager.micOptions()) }
            var selectedMicKey by remember { mutableStateOf(recorderManager.selectedMicKey) }
            var ceilingDbfs by remember { mutableFloatStateOf(recorderManager.peakCeilingDbfs) }
            val peakSample by recorderManager.peakSample.collectAsState()
            val marks by recorderManager.markers.collectAsState()
            val capacity = remember(sampleRate) { recorderManager.estimateCapacity() }
            val capacityLine = if (capacity.minutes >= 1) {
                "Room for about ${capacity.minutes} minutes at the current settings, from the storage and the memory the phone has free."
            } else {
                "There is room for less than a minute at the current settings. Free some space before recording."
            }

            val notificationPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { }
            val bluetoothPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                micOptions = recorderManager.micOptions()
                if (granted) {
                    recorderManager.selectMic(RecordingTakeStore.MIC_BLUETOOTH)
                    selectedMicKey = RecordingTakeStore.MIC_BLUETOOTH
                    AccessibilityHelper.announceAction(view, context, "Bluetooth headset microphone chosen.")
                } else {
                    AccessibilityHelper.announceAction(
                        view,
                        context,
                        "Bluetooth permission was not given, so the phone microphone is still the one used."
                    )
                }
            }
            fun askForNotificationsIfNeeded() {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) {
                    try {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } catch (_: Throwable) {
                    }
                }
            }

            val stableStatusLine = when {
                isSavingMp3 -> "Saving recording as MP3..."
                isRecording && isPaused -> "Recording paused (${AccessibilityHelper.formatTimeVisual(recordedDurationMs)}). Tap Resume, Stop, or Save MP3."
                isRecording -> "Recording in progress. Tap Pause or Stop Recording."
                savedMp3Summary.isNotEmpty() -> savedMp3Summary
                hasRecordedAudio -> "Recorded audio ready (${AccessibilityHelper.formatTimeVisual(durationMs)}). Tap Play or Save Recording (MP3)."
                else -> "Ready. Tap Start Recording to capture voice."
            }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("card_workspace_voice_recorder"),
                colors = CardDefaults.cardColors(
                    containerColor = if (isHighContrast) Color(0xFF141414) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                )
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Voice Recorder",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() }
                    )

                    // A take that stopped without being finished is offered back here.
                    val foundTake = pendingTake
                    if (foundTake != null) {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("card_recording_recovery"),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "An unfinished recording was found",
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.semantics { heading() }
                                )
                                Text(
                                    text = "It was started ${recordingFoundWhen(foundTake.startedAtMs)} and holds " +
                                        "${AccessibilityHelper.formatTimeSpoken(foundTake.durationMs)} of sound. " +
                                        "It can be kept or thrown away.",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Button(
                                    onClick = {
                                        scope.launch {
                                            AccessibilityHelper.announceAction(view, context, "Keeping the unfinished recording.")
                                            if (foundTake.isLong) {
                                                val saved = withContext(Dispatchers.IO) {
                                                    RecordingTakeStore.saveTakeToExports(context, foundTake)
                                                }
                                                if (saved != null) {
                                                    mediaRepository.refreshExports()
                                                    AccessibilityHelper.announceAction(
                                                        view,
                                                        context,
                                                        "The recording is ${AccessibilityHelper.formatTimeSpoken(foundTake.durationMs)} long, " +
                                                            "too long to hold in memory, so it is saved as ${saved.name} in Music, Audio Studio. " +
                                                            "Open it with Open Audio to edit it."
                                                    )
                                                } else {
                                                    AccessibilityHelper.announceAction(
                                                        view,
                                                        context,
                                                        "The recording could not be saved, so nothing was thrown away."
                                                    )
                                                }
                                            } else {
                                                val recovered = withContext(Dispatchers.IO) {
                                                    RecordingTakeStore.readTakePcm(foundTake, sampleRate)
                                                }
                                                if (recovered != null && recovered.isNotEmpty()) {
                                                    RecordingTakeStore.discardTake(context, foundTake)
                                                    if (foundTake.markersMs.isNotEmpty()) {
                                                        onUpdateCuePoints(
                                                            cuePoints + foundTake.markersMs.mapIndexed { index, position ->
                                                                CuePoint(positionMs = position, name = "Mark ${index + 1}")
                                                            }
                                                        )
                                                    }
                                                    onApplyPcmTransform(
                                                        "Recovered recording, ${AccessibilityHelper.formatTimeSpoken(foundTake.durationMs)}"
                                                    ) { recovered }
                                                    AccessibilityHelper.announceAction(
                                                        view,
                                                        context,
                                                        "Recovered ${AccessibilityHelper.formatTimeSpoken(foundTake.durationMs)} of sound, " +
                                                            "started ${recordingFoundWhen(foundTake.startedAtMs)}."
                                                    )
                                                } else {
                                                    AccessibilityHelper.announceAction(
                                                        view,
                                                        context,
                                                        "The unfinished recording could not be read, so nothing was thrown away."
                                                    )
                                                }
                                            }
                                            pendingTake = RecordingTakeStore.pendingTake(context)
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                        .testTag("btn_recording_recovery_keep")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Keep this recording, ${AccessibilityHelper.formatTimeSpoken(foundTake.durationMs)}, started ${recordingFoundWhen(foundTake.startedAtMs)}"
                                        }
                                ) {
                                    Text("Keep this recording", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = {
                                        val kept = RecordingTakeStore.discardTake(context, foundTake)
                                        pendingTake = RecordingTakeStore.pendingTake(context)
                                        AccessibilityHelper.announceAction(
                                            view,
                                            context,
                                            if (kept) {
                                                "The unfinished recording was thrown away and is in the Bin if you want it back."
                                            } else {
                                                "The unfinished recording was thrown away."
                                            }
                                        )
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                        .testTag("btn_recording_recovery_discard")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Discard the unfinished recording"
                                        }
                                ) {
                                    Text("Discard it", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    Text(
                        text = stableStatusLine,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("txt_voice_recorder_status")
                    )

                    // Permanently mounted level meter hidden from TalkBack so 20Hz amplitude updates never jump accessibility focus.
                    LinearProgressIndicator(
                        progress = { if (isRecording && !isPaused) amplitude.coerceIn(0f, 1f) else 0f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clearAndSetSemantics { }
                    )

                    // 1. Start / Stop Recording (Single persistent button slot so TalkBack focus stays anchored on tap)
                    Button(
                        onClick = {
                            if (!isRecording) {
                                if (isPlayingTake) playerManager.stop()
                                savedMp3Summary = ""
                                AccessibilityHelper.announceAction(
                                    view,
                                    context,
                                    if (capacity.minutes >= 1) {
                                        "You can record about ${capacity.minutes} minutes at the current settings. " +
                                            "The take keeps going while the screen is off, and a notification stays in the shade."
                                    } else {
                                        "There is room for less than a minute at the current settings. Free some space before recording."
                                    }
                                )
                                askForNotificationsIfNeeded()
                                onOpenRecordPermissionRequest {
                                    recorderManager.startRecording(
                                        onSuccess = {
                                            AccessibilityHelper.announceAction(view, context, "Recording started")
                                        },
                                        onError = { err ->
                                            Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                                        }
                                    )
                                }
                            } else {
                                val recorded = recorderManager.stopRecording()
                                val marksMade = recorderManager.consumeMarkers()
                                val longTakeFile = recorderManager.lastLongTakeFile
                                if (recorded == null && longTakeFile != null) {
                                    // The recorder has already said where it put it; this only refreshes the list.
                                    scope.launch { mediaRepository.refreshExports() }
                                }
                                if (recorded != null && recorded.isNotEmpty()) {
                                    onApplyPcmTransform("Recording stopped. Ready to play or save as MP3") {
                                        recorded
                                    }
                                    if (marksMade.isNotEmpty()) {
                                        onUpdateCuePoints(
                                            cuePoints + marksMade.mapIndexed { index, position ->
                                                CuePoint(positionMs = position, name = "Mark ${index + 1}")
                                            }
                                        )
                                        AccessibilityHelper.announceAction(
                                            view,
                                            context,
                                            "${marksMade.size} mark${if (marksMade.size == 1) "" else "s"} kept as cue markers."
                                        )
                                    }
                                } else {
                                    AccessibilityHelper.announceAction(view, context, "Recording stopped")
                                }
                            }
                        },
                        enabled = !isSavingMp3,
                        colors = if (isRecording) {
                            ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                        } else {
                            ButtonDefaults.buttonColors()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("btn_workspace_start_record")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                stateDescription = when {
                                    isRecording && isPaused -> "Recording paused"
                                    isRecording -> "Recording active"
                                    else -> "Idle"
                                }
                                contentDescription = if (isRecording) {
                                    "Stop Recording"
                                } else {
                                    "Start Recording"
                                }
                            }
                    ) {
                        Icon(if (isRecording) Icons.Default.Stop else Icons.Default.Mic, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isRecording) "Stop Recording" else "Start Recording",
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // 2. Pause / Resume Recording (Single persistent button slot)
                    OutlinedButton(
                        onClick = {
                            if (isRecording && !isPaused) {
                                recorderManager.pauseRecording()
                                AccessibilityHelper.announceAction(view, context, "Recording paused")
                            } else if (isRecording && isPaused) {
                                recorderManager.resumeRecording(
                                    onSuccess = {
                                        AccessibilityHelper.announceAction(view, context, "Recording resumed")
                                    },
                                    onError = { err ->
                                        Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                                    }
                                )
                            }
                        },
                        enabled = isRecording && !isSavingMp3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("btn_workspace_pause_resume_record")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                stateDescription = when {
                                    !isRecording -> "Inactive"
                                    isPaused -> "Paused"
                                    else -> "Recording"
                                }
                                contentDescription = when {
                                    !isRecording -> "Pause or Resume Recording, available after starting recording"
                                    isPaused -> "Resume Recording"
                                    else -> "Pause Recording"
                                }
                            }
                    ) {
                        Icon(if (isPaused) Icons.Default.Mic else Icons.Default.Pause, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isPaused) "Resume Recording" else "Pause Recording",
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // 2b. Mark a moment in the take as it records (Single persistent button slot)
                    OutlinedButton(
                        onClick = {
                            val position = recorderManager.markMoment()
                            if (position == null) {
                                AccessibilityHelper.announceAction(
                                    view,
                                    context,
                                    "Start a recording first, then a mark can be dropped into it."
                                )
                            } else {
                                AccessibilityHelper.announceAction(
                                    view,
                                    context,
                                    "Mark ${marks.size + 1} at ${AccessibilityHelper.formatTimeSpoken(position)}."
                                )
                            }
                        },
                        enabled = isRecording,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("btn_workspace_mark_moment")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                stateDescription = if (isRecording) "${marks.size} marks" else "Inactive"
                                contentDescription = "Mark this moment, drops a cue marker into the take as it records"
                            }
                    ) {
                        Icon(Icons.Default.Bookmark, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Mark this moment", fontWeight = FontWeight.Bold)
                    }

                    // 3. Play Recording (Single persistent button slot)
                    FilledTonalButton(
                        onClick = {
                            if (isPlayingTake) {
                                playerManager.stop()
                                AccessibilityHelper.announceAction(view, context, "Stopped playback")
                            } else if (hasRecordedAudio) {
                                playerManager.loadPcmData(pcm, sampleRate)
                                playerManager.play(startFromMs = 0L, endLimitMs = durationMs.coerceAtLeast(1L), loopSegment = false)
                                AccessibilityHelper.announceAction(view, context, "Playing recording")
                            }
                        },
                        enabled = hasRecordedAudio && !isRecording && !isSavingMp3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("btn_workspace_play_record")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                stateDescription = if (isPlayingTake) "Playing" else "Stopped"
                                contentDescription = when {
                                    isRecording -> "Play Recording, stop recording first"
                                    !hasRecordedAudio -> "Play Recording, record audio first"
                                    isPlayingTake -> "Stop Playing Recording"
                                    else -> "Play Recording"
                                }
                            }
                    ) {
                        Icon(if (isPlayingTake) Icons.Default.Stop else Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isPlayingTake) "Stop Playback" else "Play Recording",
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // 4. Save Recording directly as MP3 (Single persistent button slot)
                    Button(
                        onClick = {
                            if (isSavingMp3) return@Button
                            if (isPlayingTake) playerManager.stop()
                            val capturedIfActive = if (isRecording) recorderManager.stopRecording() else null
                            val targetPcm = if (capturedIfActive != null && capturedIfActive.isNotEmpty()) {
                                onApplyPcmTransform("Recording stopped for MP3 save") { capturedIfActive }
                                capturedIfActive
                            } else {
                                pcm
                            }
                            if (targetPcm.isEmpty()) {
                                Toast.makeText(context, "Record audio before saving MP3.", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            isSavingMp3 = true
                            val basePrefix = sessionTitle.trim().ifBlank { "VoiceRecording" }
                                .replace(Regex("[^A-Za-z0-9_-]+"), "_")
                                .trim('_')
                                .ifBlank { "VoiceRecording" }
                            val timestamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(java.util.Date())
                            val outputName = "${basePrefix}_$timestamp"
                            scope.launch {
                                try {
                                    val savedFile = withContext(Dispatchers.IO) {
                                        audioProcessor.exportSingleAudioFile(
                                            mainPcm = targetPcm,
                                            settings = com.example.audio.AudioEditSettings(),
                                            outputFileName = outputName,
                                            format = "MP3",
                                            onProgress = {},
                                            exportOptions = AudioExportOptions(
                                                sampleRate = sampleRate,
                                                bitrateKbps = 192,
                                                title = outputName
                                            )
                                        )
                                    }
                                    withContext(Dispatchers.Main) {
                                        mediaRepository.refreshExports()
                                        savedMp3Summary = "Saved MP3: ${savedFile.name}"
                                        AccessibilityHelper.announceAction(view, context, "Saved recording as MP3: ${savedFile.name}")
                                        Toast.makeText(context, "Saved MP3: ${savedFile.name}", Toast.LENGTH_SHORT).show()
                                    }
                                } catch (t: Throwable) {
                                    if (t is CancellationException) throw t
                                    withContext(Dispatchers.Main) {
                                        Toast.makeText(context, "MP3 save failed: ${t.localizedMessage ?: "Storage error"}", Toast.LENGTH_LONG).show()
                                    }
                                } finally {
                                    withContext(Dispatchers.Main) {
                                        isSavingMp3 = false
                                    }
                                }
                            }
                        },
                        enabled = !isSavingMp3 && (hasRecordedAudio || isRecording),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("btn_workspace_save_record_mp3")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = if (isSavingMp3) "Saving MP3 file" else "Save Recording as MP3 file"
                            }
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isSavingMp3) "Saving MP3..." else "Save Recording (MP3)",
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // 5. The take on disk, its peak, the ceiling and the microphone.
                    Text(
                        text = "Recording safety and microphone",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        text = capacityLine,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("txt_recording_capacity")
                    )
                    OutlinedButton(
                        onClick = {
                            if (peakSample <= 0) {
                                AccessibilityHelper.announceAction(
                                    view,
                                    context,
                                    "Nothing has been recorded yet, so there is no peak to speak."
                                )
                            } else {
                                AccessibilityHelper.announceAction(
                                    view,
                                    context,
                                    "The highest peak of this take is ${spokenDbfs(recorderManager.peakDbfs().toFloat())}. The ceiling is ${spokenDbfs(ceilingDbfs)}."
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("btn_workspace_speak_peak")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Speak the highest peak of the take"
                            }
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Speak the highest peak", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { showCeilingDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("btn_workspace_peak_ceiling")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Peak ceiling, ${spokenDbfs(ceilingDbfs)}. Opens the ceiling setting."
                            }
                    ) {
                        Text("Peak ceiling: ${spokenDbfs(ceilingDbfs)}", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            micOptions = recorderManager.micOptions()
                            showMicDialog = true
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("btn_workspace_microphone")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Microphone: ${recorderManager.selectedMicLabel()}. Opens the microphone list."
                            }
                    ) {
                        Text("Microphone: ${recorderManager.selectedMicLabel()}", fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (showMicDialog) {
                RecordingMicChoiceDialog(
                    options = micOptions,
                    selectedKey = selectedMicKey,
                    onSelect = { option ->
                        val needsBluetoothPermission = option.key == RecordingTakeStore.MIC_BLUETOOTH &&
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                            ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.BLUETOOTH_CONNECT
                            ) != PackageManager.PERMISSION_GRANTED
                        if (needsBluetoothPermission) {
                            AccessibilityHelper.announceAction(
                                view,
                                context,
                                "Bluetooth permission is needed to record from a Bluetooth headset. The app asks for it now, and uses it only to reach the headset."
                            )
                            try {
                                bluetoothPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                            } catch (_: Throwable) {
                            }
                        } else {
                            recorderManager.selectMic(option.key)
                            selectedMicKey = option.key
                            micOptions = recorderManager.micOptions()
                            AccessibilityHelper.announceAction(view, context, "${option.label} chosen.")
                        }
                        showMicDialog = false
                    },
                    onDismiss = { showMicDialog = false }
                )
            }
            if (showCeilingDialog) {
                RecordingPeakCeilingDialog(
                    ceilingDbfs = ceilingDbfs,
                    onSave = { value ->
                        recorderManager.setPeakCeiling(value)
                        ceilingDbfs = value
                    },
                    onDismiss = { showCeilingDialog = false }
                )
            }
        }

        AudioFeatureTool.LISTENING -> {
            ListeningPanel(
                pcm = pcm,
                sampleRate = sampleRate,
                title = sessionTitle,
                fileKey = listeningFileKey,
                cuePoints = cuePoints,
                onUpdateCuePoints = onUpdateCuePoints,
                playerManager = playerManager
            )
        }

        AudioFeatureTool.MULTI_TRIM -> {
            val ranges = remember { mutableStateListOf<Pair<Long, Long>>() }
            Card(modifier = Modifier.fillMaxWidth().testTag("card_workspace_multi_trim")) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Multi Trim (Keep Multiple Clips)", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text("Current Selection: ${AccessibilityHelper.formatTimeVisual(trimStartMs)} – ${AccessibilityHelper.formatTimeVisual(trimEndMs)}")
                    OutlinedButton(
                        onClick = { if (trimEndMs > trimStartMs) ranges.add(trimStartMs to trimEndMs) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_multi_trim_add")
                    ) { Text("Add Current Selection (${ranges.size} clips)") }
                    ranges.forEachIndexed { i, pair ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Clip ${i + 1}: ${AccessibilityHelper.formatTimeVisual(pair.first)} – ${AccessibilityHelper.formatTimeVisual(pair.second)}")
                            OutlinedButton(onClick = { ranges.removeAt(i) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Remove") }
                        }
                    }
                    Button(
                        onClick = {
                            if (ranges.isNotEmpty()) {
                                val listCopy = ranges.toList()
                                onApplyPcmTransform("Stitched ${listCopy.size} multi-trim clips") {
                                    StudioAudioProcessor.multiTrimKeepRanges(it, listCopy, sampleRate)
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_multi_trim_apply")
                    ) { Text("Stitch Highlight Clips", fontWeight = FontWeight.Bold) }
                }
            }
        }

        AudioFeatureTool.DELETE_PART_MULTI -> {
            val safeDur = durationMs.coerceAtLeast(10L)
            val livePos by playerManager.currentPositionMs.collectAsState()
            val delRanges = remember { mutableStateListOf<Pair<Long, Long>>() }
            val initStart = trimStartMs.coerceIn(0L, (safeDur - 1L).coerceAtLeast(0L))
            var startMs by remember(durationMs, trimStartMs) { mutableLongStateOf(initStart) }
            var finishMs by remember(durationMs, trimEndMs) {
                val minFinish = (initStart + 1L).coerceAtMost(safeDur)
                val fallbackEnd = maxOf(minFinish, safeDur / 2L).coerceAtMost(safeDur)
                val initEnd = if (trimEndMs > initStart) trimEndMs.coerceIn(minFinish, safeDur) else fallbackEnd
                mutableLongStateOf(initEnd)
            }
            var stepMs by remember { mutableLongStateOf(1000L) }
            val throttledScrub = rememberThrottledScrubCallback(onScrubPreview)
            val syncRange: (Long, Long) -> Unit = { s, e ->
                val cs = s.coerceIn(0L, (safeDur - 1L).coerceAtLeast(0L))
                val ce = e.coerceIn((cs + 1L).coerceAtMost(safeDur), safeDur)
                startMs = cs
                finishMs = ce
                onUpdateTrimRange?.invoke(cs, ce)
            }

            Card(modifier = Modifier.fillMaxWidth().testTag("card_workspace_delete_multi")) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Delete Part / Multi Delete",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        text = "Mark Start and Finish around each section to remove. Supports 1 ms – 10 s precision and double-tap MM:SS:mmm input.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                val now = livePos.coerceIn(0L, (finishMs - 1L).coerceAtLeast(0L))
                                syncRange(now, finishMs)
                                onScrubPreview?.invoke(now)
                                AccessibilityHelper.announceAction(view, context, "Start set to now playing ${AccessibilityHelper.formatTimePrecise(now)}")
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_audio_del_multi_start_now")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Set Delete Start marker to now playing time"
                                }
                        ) { Text("Start to Now", fontWeight = FontWeight.SemiBold) }

                        OutlinedButton(
                            onClick = {
                                val now = livePos.coerceIn((startMs + 1L).coerceAtMost(safeDur), safeDur)
                                syncRange(startMs, now)
                                onScrubPreview?.invoke(now)
                                AccessibilityHelper.announceAction(view, context, "Finish set to now playing ${AccessibilityHelper.formatTimePrecise(now)}")
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_audio_del_multi_finish_now")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Set Delete Finish marker to now playing time"
                                }
                        ) { Text("Finish to Now", fontWeight = FontWeight.SemiBold) }
                    }

                    PrecisionStepSelector(
                        stepMs = stepMs,
                        onSelectStepMs = { stepMs = it },
                        testTagPrefix = "audio_del_multi",
                        showStepButtons = showTrimExtraControls
                    )

                    PrecisionTimeReadoutButton(
                        label = "Delete Start",
                        timeMs = startMs,
                        minMs = 0L,
                        maxMs = (finishMs - 1L).coerceAtLeast(0L),
                        onApplyTimeMs = { nextStart ->
                            syncRange(nextStart, finishMs)
                            onScrubPreview?.invoke(nextStart)
                        },
                        testTag = "readout_audio_del_multi_start",
                        durationPreviewLabel = { candidate ->
                            val len = (finishMs - candidate).coerceAtLeast(0L)
                            "Removal length: ${AccessibilityHelper.formatTimePrecise(len)}"
                        }
                    )

                    AccessibleEffectSlider(
                        title = "Delete Start Position",
                        value = startMs.toFloat().coerceIn(0f, safeDur.toFloat()),
                        onValueChange = { raw ->
                            val ns = raw.toLong().coerceIn(0L, (finishMs - 1L).coerceAtLeast(0L))
                            syncRange(ns, finishMs)
                            throttledScrub(ns)
                        },
                        valueRange = 0f..safeDur.toFloat(),
                        step = 0f,
                        displayValue = AccessibilityHelper.formatTimePrecise(startMs),
                        spokenDescription = "Delete Start slider, ${AccessibilityHelper.formatTimeSpoken(startMs)}",
                        testTag = "slider_audio_del_multi_start",
                        stepMs = stepMs,
                        onStepAnnounce = { v ->
                            AccessibilityHelper.announceAction(
                                view,
                                message = "Delete start ${AccessibilityHelper.formatTimePrecise(v.roundToLong())}"
                            )
                        },
                        showStepButtons = false,
                        onDoubleTapPlay = {
                            if (pcm.isNotEmpty()) {
                                val endAt = (startMs + 4000L).coerceAtMost(safeDur)
                                val slice = StudioAudioProcessor.cropToSelection(pcm, startMs, endAt.coerceAtLeast(startMs + 100L), sampleRate)
                                if (slice.isNotEmpty()) onAuditionPreviewBuffer(slice, "Playing from delete start")
                            }
                        }
                    )

                    PrecisionTimeReadoutButton(
                        label = "Delete Finish",
                        timeMs = finishMs,
                        minMs = (startMs + 1L).coerceAtMost(safeDur),
                        maxMs = safeDur,
                        onApplyTimeMs = { nextEnd ->
                            syncRange(startMs, nextEnd)
                            onScrubPreview?.invoke(nextEnd)
                        },
                        testTag = "readout_audio_del_multi_finish",
                        durationPreviewLabel = { candidate ->
                            val len = (candidate - startMs).coerceAtLeast(0L)
                            "Removal length: ${AccessibilityHelper.formatTimePrecise(len)}"
                        }
                    )

                    AccessibleEffectSlider(
                        title = "Delete Finish Position",
                        value = finishMs.toFloat().coerceIn(0f, safeDur.toFloat()),
                        onValueChange = { raw ->
                            val ne = raw.toLong().coerceIn((startMs + 1L).coerceAtMost(safeDur), safeDur)
                            syncRange(startMs, ne)
                            throttledScrub(ne)
                        },
                        valueRange = 0f..safeDur.toFloat(),
                        step = 0f,
                        displayValue = AccessibilityHelper.formatTimePrecise(finishMs),
                        spokenDescription = "Delete Finish slider, ${AccessibilityHelper.formatTimeSpoken(finishMs)}",
                        testTag = "slider_audio_del_multi_finish",
                        stepMs = stepMs,
                        onStepAnnounce = { v ->
                            AccessibilityHelper.announceAction(
                                view,
                                message = "Delete finish ${AccessibilityHelper.formatTimePrecise(v.roundToLong())}"
                            )
                        },
                        showStepButtons = false,
                        onDoubleTapPlay = {
                            if (pcm.isNotEmpty()) {
                                val startAt = (finishMs - 3000L).coerceAtLeast(0L)
                                val slice = StudioAudioProcessor.cropToSelection(pcm, startAt, finishMs.coerceAtLeast(startAt + 100L), sampleRate)
                                if (slice.isNotEmpty()) onAuditionPreviewBuffer(slice, "Playing up to delete finish")
                            }
                        }
                    )

                    val stepShort = formatTimelineStepShort(stepMs)
                    val stepSpoken = formatTimelineStepSpoken(stepMs)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                val ns = (startMs - stepMs).coerceAtLeast(0L)
                                syncRange(ns, finishMs)
                                onScrubPreview?.invoke(ns)
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_audio_del_multi_start_minus")
                                .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Move delete start back $stepSpoken" }
                        ) { Text("S-$stepShort", fontSize = 11.sp) }
                        OutlinedButton(
                            onClick = {
                                val ns = (startMs + stepMs).coerceAtMost((finishMs - 1L).coerceAtLeast(0L))
                                syncRange(ns, finishMs)
                                onScrubPreview?.invoke(ns)
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_audio_del_multi_start_plus")
                                .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Move delete start forward $stepSpoken" }
                        ) { Text("S+$stepShort", fontSize = 11.sp) }
                        OutlinedButton(
                            onClick = {
                                val ne = (finishMs - stepMs).coerceAtLeast((startMs + 1L).coerceAtMost(safeDur))
                                syncRange(startMs, ne)
                                onScrubPreview?.invoke(ne)
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_audio_del_multi_end_minus")
                                .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Move delete finish back $stepSpoken" }
                        ) { Text("F-$stepShort", fontSize = 11.sp) }
                        OutlinedButton(
                            onClick = {
                                val ne = (finishMs + stepMs).coerceAtMost(safeDur)
                                syncRange(startMs, ne)
                                onScrubPreview?.invoke(ne)
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_audio_del_multi_end_plus")
                                .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Move delete finish forward $stepSpoken" }
                        ) { Text("F+$stepShort", fontSize = 11.sp) }
                    }

                    Text(
                        text = "Range length: ${AccessibilityHelper.formatTimePrecise((finishMs - startMs).coerceAtLeast(0L))}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                val slice = StudioAudioProcessor.cropToSelection(pcm, startMs, finishMs, sampleRate)
                                if (slice.isNotEmpty()) {
                                    onAuditionPreviewBuffer(slice, "Previewing deletion section")
                                }
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_audio_del_multi_preview")
                        ) { Text("Preview Range") }

                        OutlinedButton(
                            onClick = {
                                if (finishMs > startMs) {
                                    delRanges.add(startMs to finishMs)
                                    AccessibilityHelper.announceAction(view, context, "Queued deletion range ${delRanges.size}")
                                }
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_del_multi_add")
                        ) { Text("Queue Range (${delRanges.size})") }
                    }

                    delRanges.forEachIndexed { i, pair ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Delete ${i + 1}: ${AccessibilityHelper.formatTimePrecise(pair.first)} – ${AccessibilityHelper.formatTimePrecise(pair.second)}", style = MaterialTheme.typography.bodySmall)
                            OutlinedButton(onClick = { delRanges.removeAt(i) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Remove") }
                        }
                    }

                    Button(
                        onClick = {
                            val targets = if (delRanges.isEmpty() && finishMs > startMs) listOf(startMs to finishMs) else delRanges.toList()
                            if (targets.isNotEmpty()) {
                                delRanges.clear()
                                onApplyPcmTransform("Deleted ${targets.size} range(s)") {
                                    StudioAudioProcessor.deleteMultipleRanges(it, targets, sampleRate)
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_del_multi_apply")
                    ) { Text("Delete Selected Part(s)", fontWeight = FontWeight.Bold) }
                }
            }
        }

        AudioFeatureTool.SPLITTER -> {
            val safeDur = durationMs.coerceAtLeast(10L)
            val livePos by playerManager.currentPositionMs.collectAsState()
            val points = remember { mutableStateListOf<Long>() }
            var pointMs by remember(durationMs) { mutableLongStateOf(currentPosMs.coerceIn(0L, safeDur)) }
            var stepMs by remember { mutableLongStateOf(1000L) }
            var splitStatus by remember { mutableStateOf("") }
            var isSplitting by remember { mutableStateOf(false) }
            val throttledScrub = rememberThrottledScrubCallback(onScrubPreview)

            Card(modifier = Modifier.fillMaxWidth().testTag("card_workspace_splitter")) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Audio Splitter",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() }
                    )

                    OutlinedButton(
                        onClick = {
                            val now = livePos.coerceIn(0L, safeDur)
                            pointMs = now
                            onScrubPreview?.invoke(now)
                            AccessibilityHelper.announceAction(view, context, "Moved split point to now playing ${AccessibilityHelper.formatTimePrecise(now)}")
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_audio_splitter_point_now")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Move split Point slider to now playing position"
                            }
                    ) { Text("Move Point Slider to Now Playing", fontWeight = FontWeight.Bold) }

                    PrecisionStepSelector(
                        stepMs = stepMs,
                        onSelectStepMs = { stepMs = it },
                        testTagPrefix = "audio_splitter",
                        showStepButtons = showTrimExtraControls
                    )

                    PrecisionTimeReadoutButton(
                        label = "Split Point",
                        timeMs = pointMs,
                        minMs = 0L,
                        maxMs = safeDur,
                        onApplyTimeMs = { nextPt ->
                            pointMs = nextPt
                            onSeekTo(nextPt)
                            onScrubPreview?.invoke(nextPt)
                        },
                        testTag = "readout_audio_splitter_point",
                        durationPreviewLabel = { candidate ->
                            val left = candidate.coerceAtLeast(0L)
                            val right = (safeDur - candidate).coerceAtLeast(0L)
                            "Left part: ${AccessibilityHelper.formatTimePrecise(left)} • Right part: ${AccessibilityHelper.formatTimePrecise(right)}"
                        }
                    )

                    AccessibleEffectSlider(
                        title = "Split Point Position",
                        value = pointMs.toFloat().coerceIn(0f, safeDur.toFloat()),
                        onValueChange = { raw ->
                            val next = raw.toLong().coerceIn(0L, safeDur)
                            pointMs = next
                            throttledScrub(next)
                        },
                        valueRange = 0f..safeDur.toFloat(),
                        step = 0f,
                        displayValue = AccessibilityHelper.formatTimePrecise(pointMs),
                        spokenDescription = "Split point slider, ${AccessibilityHelper.formatTimeSpoken(pointMs)}",
                        testTag = "slider_audio_splitter_point",
                        stepMs = stepMs,
                        onStepAnnounce = { v ->
                            AccessibilityHelper.announceAction(
                                view,
                                message = "Split point ${AccessibilityHelper.formatTimePrecise(v.roundToLong())}"
                            )
                        },
                        showStepButtons = false,
                        onDoubleTapPlay = {
                            if (pcm.isNotEmpty()) {
                                val endAt = (pointMs + 4000L).coerceAtMost(safeDur)
                                val slice = StudioAudioProcessor.cropToSelection(pcm, pointMs, endAt.coerceAtLeast(pointMs + 100L), sampleRate)
                                if (slice.isNotEmpty()) onAuditionPreviewBuffer(slice, "Playing from split point")
                            }
                        }
                    )

                    val stepShort = formatTimelineStepShort(stepMs)
                    val stepSpoken = formatTimelineStepSpoken(stepMs)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                val next = (pointMs - stepMs).coerceAtLeast(0L)
                                pointMs = next
                                onScrubPreview?.invoke(next)
                                AccessibilityHelper.announceAction(
                                    view,
                                    context,
                                    "Split point at ${AccessibilityHelper.formatTimePrecise(next)}"
                                )
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_audio_splitter_point_minus")
                                .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Move split point back $stepSpoken" }
                        ) { Text("- $stepShort", fontSize = 11.sp) }
                        OutlinedButton(
                            onClick = {
                                val next = (pointMs + stepMs).coerceAtMost(safeDur)
                                pointMs = next
                                onScrubPreview?.invoke(next)
                                AccessibilityHelper.announceAction(
                                    view,
                                    context,
                                    "Split point at ${AccessibilityHelper.formatTimePrecise(next)}"
                                )
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_audio_splitter_point_plus")
                                .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Move split point forward $stepSpoken" }
                        ) { Text("+ $stepShort", fontSize = 11.sp) }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                val endAt = (pointMs + 4000L).coerceAtMost(safeDur)
                                val slice = StudioAudioProcessor.cropToSelection(pcm, pointMs, endAt.coerceAtLeast(pointMs + 100L), sampleRate)
                                if (slice.isNotEmpty()) onAuditionPreviewBuffer(slice, "Playing from split point")
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_audio_splitter_preview_from")
                        ) { Text("Play From Point") }

                        OutlinedButton(
                            onClick = {
                                val target = pointMs.coerceIn(1L, (safeDur - 1L).coerceAtLeast(1L))
                                if (!points.contains(target)) {
                                    points.add(target)
                                    points.sort()
                                    AccessibilityHelper.announceAction(view, context, "Added split point at ${AccessibilityHelper.formatTimePrecise(target)}")
                                }
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_splitter_add_point")
                        ) { Text("Add Point (${points.size})") }
                    }

                    if (points.isNotEmpty()) {
                        points.forEachIndexed { idx, pt ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Split ${idx + 1}: ${AccessibilityHelper.formatTimePrecise(pt)}", style = MaterialTheme.typography.bodySmall)
                                OutlinedButton(onClick = { points.remove(pt) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Remove") }
                            }
                        }
                    }

                    Button(
                        enabled = !isSplitting,
                        onClick = {
                            isSplitting = true
                            splitStatus = "Splitting and exporting..."
                            val snapshotPoints = points.toList()
                            scope.launch {
                                try {
                                    val count = withContext(Dispatchers.IO) {
                                        val parts = StudioAudioProcessor.splitAtPoints(pcm, snapshotPoints, sampleRate)
                                        parts.forEachIndexed { idx, (_, _, buf) ->
                                            audioProcessor.exportSingleAudioFile(
                                                mainPcm = buf,
                                                outputFileName = "${sessionTitle}_part_${idx + 1}",
                                                format = defaultExportFormat,
                                                exportOptions = AudioExportOptions(sampleRate = sampleRate),
                                                onProgress = {}
                                            )
                                        }
                                        parts.size
                                    }
                                    mediaRepository.refreshExports()
                                    splitStatus = "Exported $count parts cleanly"
                                    AccessibilityHelper.announceAction(view, context, splitStatus)
                                } catch (t: Throwable) {
                                    if (t is CancellationException) throw t
                                    splitStatus = "Split export failed: ${t.localizedMessage ?: "Storage error"}"
                                    Toast.makeText(context, splitStatus, Toast.LENGTH_LONG).show()
                                } finally {
                                    isSplitting = false
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_splitter_export")
                    ) { Text(if (isSplitting) "Exporting Parts..." else "Split & Export All Parts", fontWeight = FontWeight.Bold) }
                    if (splitStatus.isNotEmpty()) Text(splitStatus, color = MaterialTheme.colorScheme.primary)
                }
            }
        }

        AudioFeatureTool.AUTO_SPLITTER -> {
            val safeDur = durationMs.coerceAtLeast(10L)
            val livePos by playerManager.currentPositionMs.collectAsState()
            val isAudioPlaying by playerManager.isPlaying.collectAsState()
            var mode by remember { mutableStateOf("INTERVAL") }
            var intervalMs by remember { mutableLongStateOf(15_000L) }
            var partCount by remember { mutableIntStateOf(3) }
            var sizeMb by remember { mutableLongStateOf(20L) }
            val channelsInUse = if (rightPcm != null && rightPcm.size == pcm.size && pcm.isNotEmpty()) 2 else 1
            val initSplitStart = trimStartMs.coerceIn(0L, (safeDur - 1L).coerceAtLeast(0L))
            var rangeStartMs by remember(durationMs, trimStartMs) { mutableLongStateOf(initSplitStart) }
            var rangeEndMs by remember(durationMs, trimEndMs) {
                val minEnd = (initSplitStart + 1L).coerceAtMost(safeDur)
                val initEnd = if (trimEndMs > initSplitStart) trimEndMs.coerceIn(minEnd, safeDur) else safeDur
                mutableLongStateOf(initEnd)
            }
            var stepMs by remember { mutableLongStateOf(1000L) }
            var status by remember { mutableStateOf("") }
            var isSplitting by remember { mutableStateOf(false) }
            val throttledScrub = rememberThrottledScrubCallback(onScrubPreview)
            val syncBounds: (Long, Long) -> Unit = { s, e ->
                val cs = s.coerceIn(0L, (safeDur - 1L).coerceAtLeast(0L))
                val ce = e.coerceIn((cs + 1L).coerceAtMost(safeDur), safeDur)
                rangeStartMs = cs
                rangeEndMs = ce
                onUpdateTrimRange?.invoke(cs, ce)
            }

            Card(modifier = Modifier.fillMaxWidth().testTag("card_workspace_auto_splitter")) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Auto Splitter",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() }
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                val now = livePos.coerceIn(0L, (rangeEndMs - 1L).coerceAtLeast(0L))
                                syncBounds(now, rangeEndMs)
                                onScrubPreview?.invoke(now)
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_audio_auto_splitter_start_now")
                        ) { Text("Start to Now") }
                        OutlinedButton(
                            onClick = {
                                val now = livePos.coerceIn((rangeStartMs + 1L).coerceAtMost(safeDur), safeDur)
                                syncBounds(rangeStartMs, now)
                                onScrubPreview?.invoke(now)
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_audio_auto_splitter_finish_now")
                        ) { Text("Finish to Now") }
                    }

                    PrecisionStepSelector(
                        stepMs = stepMs,
                        onSelectStepMs = { stepMs = it },
                        testTagPrefix = "audio_auto_splitter",
                        showStepButtons = showTrimExtraControls
                    )

                    PrecisionTimeReadoutButton(
                        label = "Split Range Start",
                        timeMs = rangeStartMs,
                        minMs = 0L,
                        maxMs = (rangeEndMs - 1L).coerceAtLeast(0L),
                        onApplyTimeMs = { ns ->
                            syncBounds(ns, rangeEndMs)
                            onScrubPreview?.invoke(ns)
                        },
                        testTag = "readout_audio_auto_splitter_start",
                        durationPreviewLabel = { c ->
                            "Target span: ${AccessibilityHelper.formatTimePrecise((rangeEndMs - c).coerceAtLeast(0L))}"
                        }
                    )
                    AccessibleEffectSlider(
                        title = "Split Range Start Position",
                        value = rangeStartMs.toFloat().coerceIn(0f, safeDur.toFloat()),
                        onValueChange = { raw ->
                            val ns = raw.toLong().coerceIn(0L, (rangeEndMs - 1L).coerceAtLeast(0L))
                            syncBounds(ns, rangeEndMs)
                            throttledScrub(ns)
                        },
                        valueRange = 0f..safeDur.toFloat(),
                        step = 0f,
                        displayValue = AccessibilityHelper.formatTimePrecise(rangeStartMs),
                        spokenDescription = "Split range start slider, ${AccessibilityHelper.formatTimeSpoken(rangeStartMs)}",
                        testTag = "slider_audio_auto_splitter_start",
                        stepMs = stepMs,
                        onStepAnnounce = { v ->
                            AccessibilityHelper.announceAction(
                                view,
                                message = "Auto split start ${AccessibilityHelper.formatTimePrecise(v.roundToLong())}"
                            )
                        },
                        showStepButtons = false,
                        onDoubleTapPlay = {
                            if (pcm.isNotEmpty()) {
                                val endAt = (rangeStartMs + 4000L).coerceAtMost(safeDur)
                                val slice = StudioAudioProcessor.cropToSelection(pcm, rangeStartMs, endAt.coerceAtLeast(rangeStartMs + 100L), sampleRate)
                                if (slice.isNotEmpty()) onAuditionPreviewBuffer(slice, "Playing from split start")
                            }
                        }
                    )

                    PrecisionTimeReadoutButton(
                        label = "Split Range Finish",
                        timeMs = rangeEndMs,
                        minMs = (rangeStartMs + 1L).coerceAtMost(safeDur),
                        maxMs = safeDur,
                        onApplyTimeMs = { ne ->
                            syncBounds(rangeStartMs, ne)
                            onScrubPreview?.invoke(ne)
                        },
                        testTag = "readout_audio_auto_splitter_finish",
                        durationPreviewLabel = { c ->
                            "Target span: ${AccessibilityHelper.formatTimePrecise((c - rangeStartMs).coerceAtLeast(0L))}"
                        }
                    )
                    AccessibleEffectSlider(
                        title = "Split Range Finish Position",
                        value = rangeEndMs.toFloat().coerceIn(0f, safeDur.toFloat()),
                        onValueChange = { raw ->
                            val ne = raw.toLong().coerceIn((rangeStartMs + 1L).coerceAtMost(safeDur), safeDur)
                            syncBounds(rangeStartMs, ne)
                            throttledScrub(ne)
                        },
                        valueRange = 0f..safeDur.toFloat(),
                        step = 0f,
                        displayValue = AccessibilityHelper.formatTimePrecise(rangeEndMs),
                        spokenDescription = "Split range finish slider, ${AccessibilityHelper.formatTimeSpoken(rangeEndMs)}",
                        testTag = "slider_audio_auto_splitter_finish",
                        stepMs = stepMs,
                        onStepAnnounce = { v ->
                            AccessibilityHelper.announceAction(
                                view,
                                message = "Auto split finish ${AccessibilityHelper.formatTimePrecise(v.roundToLong())}"
                            )
                        },
                        showStepButtons = false,
                        onDoubleTapPlay = {
                            if (pcm.isNotEmpty()) {
                                val startAt = (rangeEndMs - 3000L).coerceAtLeast(0L)
                                val slice = StudioAudioProcessor.cropToSelection(pcm, startAt, rangeEndMs.coerceAtLeast(startAt + 100L), sampleRate)
                                if (slice.isNotEmpty()) onAuditionPreviewBuffer(slice, "Playing up to split finish")
                            }
                        }
                    )

                    val stepShort = formatTimelineStepShort(stepMs)
                    val stepSpoken = formatTimelineStepSpoken(stepMs)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { val ns = (rangeStartMs - stepMs).coerceAtLeast(0L); syncBounds(ns, rangeEndMs); onScrubPreview?.invoke(ns) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_audio_auto_splitter_start_minus")
                                .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Move start back $stepSpoken" }
                        ) { Text("S-$stepShort", fontSize = 11.sp) }
                        OutlinedButton(
                            onClick = { val ns = (rangeStartMs + stepMs).coerceAtMost((rangeEndMs - 1L).coerceAtLeast(0L)); syncBounds(ns, rangeEndMs); onScrubPreview?.invoke(ns) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_audio_auto_splitter_start_plus")
                                .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Move start forward $stepSpoken" }
                        ) { Text("S+$stepShort", fontSize = 11.sp) }
                        OutlinedButton(
                            onClick = { val ne = (rangeEndMs - stepMs).coerceAtLeast((rangeStartMs + 1L).coerceAtMost(safeDur)); syncBounds(rangeStartMs, ne); onScrubPreview?.invoke(ne) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_audio_auto_splitter_end_minus")
                                .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Move finish back $stepSpoken" }
                        ) { Text("F-$stepShort", fontSize = 11.sp) }
                        OutlinedButton(
                            onClick = { val ne = (rangeEndMs + stepMs).coerceAtMost(safeDur); syncBounds(rangeStartMs, ne); onScrubPreview?.invoke(ne) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_audio_auto_splitter_end_plus")
                                .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Move finish forward $stepSpoken" }
                        ) { Text("F+$stepShort", fontSize = 11.sp) }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = mode == "INTERVAL", onClick = { mode = "INTERVAL" }, label = { Text("By Length") }, modifier = Modifier.heightIn(min = 48.dp))
                        FilterChip(selected = mode == "COUNT", onClick = { mode = "COUNT" }, label = { Text("Equal Parts") }, modifier = Modifier.heightIn(min = 48.dp))
                        FilterChip(selected = mode == "SILENCE", onClick = { mode = "SILENCE" }, label = { Text("By Silence") }, modifier = Modifier.heightIn(min = 48.dp))
                        FilterChip(selected = mode == "SIZE", onClick = { mode = "SIZE" }, label = { Text("By Size") }, modifier = Modifier.heightIn(min = 48.dp))
                    }
                    if (mode == "INTERVAL") {
                        AccessibleEffectSlider(
                            title = "Split Interval",
                            value = (intervalMs / 1000f).coerceIn(1f, 120f),
                            onValueChange = { intervalMs = (it.roundToInt() * 1000L).coerceAtLeast(500L) },
                            valueRange = 1f..120f,
                            step = 1f,
                            displayValue = "${(intervalMs / 1000L)}s",
                            spokenDescription = "Split every ${(intervalMs / 1000L)} seconds",
                            testTag = "slider_audio_auto_split_interval"
                        )
                    } else if (mode == "COUNT") {
                        val safeParts = partCount.coerceIn(2, 12)
                        AccessibleEffectSlider(
                            title = "Equal Parts",
                            value = safeParts.toFloat(),
                            onValueChange = { partCount = it.roundToInt().coerceIn(2, 12) },
                            valueRange = 2f..12f,
                            step = 1f,
                            displayValue = "$safeParts parts",
                            spokenDescription = "Divide into $safeParts equal parts",
                            testTag = "slider_audio_auto_split_count"
                        )
                    } else if (mode == "SIZE") {
                        val targetMb = sizeMb.coerceIn(1L, 250L)
                        AccessibleEffectSlider(
                            title = "Size of each part",
                            value = targetMb.toFloat(),
                            onValueChange = { sizeMb = it.roundToInt().toLong().coerceIn(1L, 250L) },
                            valueRange = 1f..250f,
                            step = 1f,
                            displayValue = "$targetMb megabytes",
                            spokenDescription = "About $targetMb megabytes each, as WAV, which is about " +
                                AccessibilityHelper.formatTimeSpoken(sizeSplitIntervalMs(targetMb, sampleRate, channelsInUse)) + " of audio",
                            testTag = "slider_audio_auto_split_size"
                        )
                        Text(
                            text = "About $targetMb megabytes a part as WAV, which is about " +
                                AccessibilityHelper.formatTimeSpoken(sizeSplitIntervalMs(targetMb, sampleRate, channelsInUse)) +
                                " of audio each. A compressed format makes smaller files from the same part.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    val previewRanges = remember(pcm, sampleRate, mode, intervalMs, partCount, sizeMb, channelsInUse, rangeStartMs, rangeEndMs) {
                        StudioAudioProcessor.computeAutoSplitRanges(
                            samples = pcm,
                            sampleRate = sampleRate,
                            mode = if (mode == "SIZE") "INTERVAL" else mode,
                            intervalMs = if (mode == "SIZE") sizeSplitIntervalMs(sizeMb, sampleRate, channelsInUse) else intervalMs,
                            partCount = partCount,
                            rangeStartMs = rangeStartMs,
                            rangeEndMs = rangeEndMs
                        )
                    }
                    Text(
                        text = "Parts: ${previewRanges.size} • Range: ${AccessibilityHelper.formatTimePrecise((rangeEndMs - rangeStartMs).coerceAtLeast(0L))}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("txt_audio_auto_splitter_range_summary")
                    )
                    OutlinedButton(
                        onClick = {
                            if (isAudioPlaying) {
                                playerManager.stop()
                                AccessibilityHelper.announceAction(view, context, "Stopped auto split preview")
                            } else if (pcm.isEmpty()) {
                                Toast.makeText(context, "Load audio first to preview split parts", Toast.LENGTH_SHORT).show()
                            } else {
                                if (!playerManager.hasLoadedAudio()) {
                                    playerManager.loadPcmData(pcm, sampleRate)
                                }
                                val ranges = if (previewRanges.isNotEmpty()) previewRanges else listOf(rangeStartMs to rangeEndMs)
                                playerManager.playRangeSequence(ranges)
                                AccessibilityHelper.announceAction(view, context, "Playing ${ranges.size} auto split parts")
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_audio_auto_splitter_play")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = if (isAudioPlaying) "Stop auto split range preview" else "Play ${previewRanges.size} auto split parts"
                            }
                    ) {
                        Icon(
                            if (isAudioPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (isAudioPlaying) "Stop Preview" else "Play Split Preview (${previewRanges.size} parts)",
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Button(
                        enabled = !isSplitting,
                        onClick = {
                            isSplitting = true
                            status = "Auto-splitting audio parts..."
                            val capStart = rangeStartMs
                            val capEnd = rangeEndMs
                            val capMode = mode
                            val capInterval = if (mode == "SIZE") sizeSplitIntervalMs(sizeMb, sampleRate, channelsInUse) else intervalMs
                            val capCount = partCount
                            scope.launch {
                                try {
                                    val exportedCount = withContext(Dispatchers.IO) {
                                        val targetSlice = if (StudioAudioProcessor.isSubRangeSelection(pcm.size, capStart, capEnd, sampleRate)) {
                                            StudioAudioProcessor.cropToSelection(pcm, capStart, capEnd, sampleRate)
                                        } else {
                                            pcm
                                        }
                                        val parts = when (capMode) {
                                            "COUNT" -> StudioAudioProcessor.autoSplitByIntervalOrCount(targetSlice, sampleRate, partCount = capCount)
                                            "SILENCE" -> StudioAudioProcessor.autoSplitBySilence(targetSlice, -38f, 450L, sampleRate)
                                            else -> StudioAudioProcessor.autoSplitByIntervalOrCount(targetSlice, sampleRate, intervalMs = capInterval)
                                        }
                                        parts.forEachIndexed { idx, (_, _, buf) ->
                                            audioProcessor.exportSingleAudioFile(
                                                mainPcm = buf,
                                                outputFileName = "${sessionTitle}_auto_${idx + 1}",
                                                format = defaultExportFormat,
                                                exportOptions = AudioExportOptions(sampleRate = sampleRate),
                                                onProgress = {}
                                            )
                                        }
                                        parts.size
                                    }
                                    mediaRepository.refreshExports()
                                    status = "Auto-split into $exportedCount files"
                                    AccessibilityHelper.announceAction(view, context, status)
                                } catch (t: Throwable) {
                                    if (t is CancellationException) throw t
                                    status = "Auto-split export failed: ${t.localizedMessage ?: "Storage error"}"
                                    Toast.makeText(context, status, Toast.LENGTH_LONG).show()
                                } finally {
                                    isSplitting = false
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_auto_splitter_run")
                    ) { Text(if (isSplitting) "Splitting..." else "Run Auto-Split & Export", fontWeight = FontWeight.Bold) }
                    if (status.isNotEmpty()) Text(status, color = MaterialTheme.colorScheme.primary)
                }
            }
        }

        AudioFeatureTool.JOIN_MERGE_AUDIO -> {
            val extraClips = remember { mutableStateListOf<Pair<String, ShortArray>>() }
            var crossfadeMs by remember { mutableLongStateOf(20L) }
            var gapMs by remember { mutableLongStateOf(0L) }
            val pickJoinLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
                uri ?: return@rememberLauncherForActivityResult
                scope.launch {
                    try {
                        val (decoded, title) = withContext(Dispatchers.IO) {
                            val d = audioProcessor.decodeUriToPcm(uri, sampleRate)
                            val t = audioProcessor.queryAudioDisplayName(uri) ?: "Clip ${extraClips.size + 2}"
                            d to t
                        }
                        if (decoded.isNotEmpty()) {
                            extraClips.add(title to decoded)
                            AccessibilityHelper.announceAction(view, context, "Added $title to join sequence")
                        } else {
                            Toast.makeText(context, "Could not decode selected clip.", Toast.LENGTH_LONG).show()
                        }
                    } catch (t: Throwable) {
                        if (t is CancellationException) throw t
                        Toast.makeText(context, "Failed to load clip: ${t.localizedMessage ?: "Unsupported format"}", Toast.LENGTH_LONG).show()
                    }
                }
            }
            LaunchedEffect(extraClips.size, crossfadeMs, gapMs) {
                if (extraClips.isNotEmpty()) {
                    val gapSamples = if (gapMs > 0L) {
                        ((gapMs.toDouble() / 1000.0) * sampleRate).toInt().coerceAtLeast(0)
                    } else {
                        0
                    }
                    val extras = extraClips.map { clip ->
                        if (gapSamples > 0) ShortArray(gapSamples) + clip.second else clip.second
                    }.toList()
                    val capFade = crossfadeMs
                    onUpdatePendingQueueEdit?.invoke(
                        QueuedAudioEdit(
                            toolTitle = AudioFeatureTool.JOIN_MERGE_AUDIO.title,
                            summary = "Join +${extras.size} clips (${capFade}ms crossfade)" +
                                if (gapMs > 0L) ", ${gapMs}ms gap" else "",
                            transform = { src, sr ->
                                StudioAudioProcessor.joinAudioTracks(listOf(src) + extras, capFade, sr)
                            }
                        )
                    )
                }
            }
            Card(modifier = Modifier.fillMaxWidth().testTag("card_workspace_join_merge")) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Join / Merge Audio Files", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text("Main track + ${extraClips.size} appended track(s)")
                    OutlinedButton(
                        onClick = { pickJoinLauncher.launch(arrayOf("audio/*")) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_join_add_clip")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Add Audio Clip to Sequence")
                    }
                    AccessibleEffectSlider(
                        title = "Crossfade",
                        value = crossfadeMs.toFloat(),
                        onValueChange = { crossfadeMs = it.toLong() },
                        valueRange = 0f..200f,
                        step = 10f,
                        displayValue = "${crossfadeMs}ms",
                        spokenDescription = "Join crossfade $crossfadeMs milliseconds",
                        testTag = "slider_join_crossfade"
                    )
                    AccessibleEffectSlider(
                        title = "Gap between clips",
                        value = gapMs.toFloat(),
                        onValueChange = { gapMs = it.toLong().coerceIn(0L, 5000L) },
                        valueRange = 0f..5000f,
                        step = 100f,
                        displayValue = if (gapMs <= 0L) "no gap" else AccessibilityHelper.formatTimeSpoken(gapMs),
                        spokenDescription = "Gap between joined clips, " +
                            if (gapMs <= 0L) "none" else AccessibilityHelper.formatTimeSpoken(gapMs),
                        testTag = "slider_join_gap"
                    )
                    OutlinedButton(
                        onClick = {
                            val rate = sampleRate.coerceAtLeast(8000)
                            val mainSamples = if (mainIsLongRecording) {
                                ((durationMs.toDouble() / 1000.0) * rate).toLong()
                            } else {
                                pcm.size.toLong()
                            }
                            val clipsSamples = extraClips.sumOf { it.second.size.toLong() }
                            val gapSamples = if (gapMs > 0L && extraClips.isNotEmpty()) {
                                ((gapMs.toDouble() / 1000.0) * rate).toLong() * extraClips.size
                            } else {
                                0L
                            }
                            val totalMs = (((mainSamples + clipsSamples + gapSamples).toDouble() / rate) * 1000.0).toLong()
                            val gapWords = if (gapMs <= 0L) "no gap" else "a gap of ${AccessibilityHelper.formatTimeSpoken(gapMs)}"
                            AccessibilityHelper.announceAction(
                                view,
                                context,
                                "The joined file will be ${AccessibilityHelper.formatTimeSpoken(totalMs)} long, " +
                                    "with ${extraClips.size} clip${if (extraClips.size == 1) "" else "s"} added and $gapWords."
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_join_speak_total")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Speak the total length before joining"
                            }
                    ) { Text("Speak the total length first", fontWeight = FontWeight.SemiBold) }
                    Button(
                        onClick = {
                            val gapSamples = if (gapMs > 0L) {
                                ((gapMs.toDouble() / 1000.0) * sampleRate).toInt().coerceAtLeast(0)
                            } else {
                                0
                            }
                            val clips = extraClips.map { clip ->
                                if (gapSamples > 0) ShortArray(gapSamples) + clip.second else clip.second
                            }.toList()
                            val label = "Joined ${clips.size + 1} audio clips"
                            val longRunner = onApplyLongAudioTool
                            if (mainIsLongRecording && longRunner != null && clips.isNotEmpty()) {
                                // The open recording is too long to hold in memory, so it is read a
                                // chunk at a time and each clip is joined onto the end of it.
                                val capFade = crossfadeMs
                                longRunner(label) { recording, progress ->
                                    com.example.audio.LongJoin.join(
                                        context,
                                        recording,
                                        clips,
                                        capFade,
                                        sampleRate,
                                        progress
                                    )
                                }
                            } else {
                                val list = listOf(pcm) + clips
                                onApplyPcmTransform(label) {
                                    StudioAudioProcessor.joinAudioTracks(list, crossfadeMs, sampleRate)
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_join_merge_apply")
                    ) { Text("Join & Merge Now", fontWeight = FontWeight.Bold) }
                }
            }
        }

        AudioFeatureTool.SILENCE_TRIMMER -> {
            RemoveSilencePanel(
                onRemoveSilence = { settings ->
                    val whole = onRemoveSilenceAll
                    val longRunner = onApplyLongAudioTool
                    if (whole != null) {
                        whole(settings)
                    } else if (mainIsLongRecording && longRunner != null) {
                        // The recording is too long to hold in memory, so the same settings are run
                        // over it a chunk at a time and the result is swapped in.
                        longRunner("Removed silence") { recording, progress ->
                            com.example.audio.SilenceRemover.removeSilenceLong(
                                context,
                                recording,
                                settings,
                                progress
                            ).first
                        }
                    } else {
                        onApplyPcmTransform("Removed silence") { src ->
                            com.example.audio.SilenceRemover.removeSilence(src, sampleRate, settings)
                        }
                    }
                },
                onTrimEdges = { thresholdDb, keepMs ->
                    val ends = onTrimSilenceEnds
                    val longRunner = onApplyLongAudioTool
                    if (ends != null) {
                        ends(thresholdDb, keepMs)
                    } else if (mainIsLongRecording && longRunner != null) {
                        longRunner("Trimmed the silence at the ends") { recording, progress ->
                            com.example.audio.SilenceRemover.trimEdgesLong(
                                context,
                                recording,
                                thresholdDb,
                                keepMs,
                                progress
                            )
                        }
                    } else {
                        onApplyPcmTransform("Trimmed the silence at the ends") { src ->
                            com.example.audio.SilenceRemover.trimEdges(src, sampleRate, thresholdDb, keepMs)
                        }
                    }
                },
                autoThresholdDb = autoThresholdDb,
                onAutoThreshold = { onAutoThreshold?.invoke() },
                onTrimEdge = { thresholdDb, keepMs, edge ->
                    val edgeLabel = when (edge) {
                        com.example.audio.EdgeTrim.BEGINNING -> "Removed the silence at the start"
                        com.example.audio.EdgeTrim.END -> "Removed the silence at the end"
                        com.example.audio.EdgeTrim.BOTH -> "Removed the silence at the start and the end"
                    }
                    val edgeRunner = onTrimSilenceEdge
                    val longRunner = onApplyLongAudioTool
                    if (edgeRunner != null) {
                        edgeRunner(thresholdDb, keepMs, edge)
                    } else if (mainIsLongRecording && longRunner != null) {
                        longRunner(edgeLabel) { recording, progress ->
                            com.example.audio.SilenceRemover.trimEdgeLong(
                                context,
                                recording,
                                thresholdDb,
                                keepMs,
                                edge,
                                progress
                            )
                        }
                    } else {
                        onApplyPcmTransform(edgeLabel) { src ->
                            com.example.audio.SilenceRemover.trimEdge(src, sampleRate, thresholdDb, keepMs, edge)
                        }
                    }
                },
                pauses = silencePauses,
                scanning = silenceScanning,
                scanProgress = silenceScanProgress,
                onFindPauses = { settings -> onFindSilences?.invoke(settings) },
                onRemovePause = { span, settings -> onRemoveSilenceSpan?.invoke(span, settings) },
                onClearPauses = { onClearSilencePauses?.invoke() }
            )
        }

        AudioFeatureTool.STUDIO_VOICE -> {
            StudioVoicePanel(
                onRun = { trimGaps, gapSettings, voice ->
                    val runner = onRunStudioVoice
                    if (runner != null) {
                        runner(trimGaps, gapSettings, voice)
                    } else {
                        onApplyPcmTransform("Studio voice") { src ->
                            com.example.audio.StudioVoiceChain.run(src, sampleRate, voice, trimGaps, gapSettings).pcm
                        }
                    }
                }
            )
        }

        AudioFeatureTool.FORMAT_CONVERTER -> {
            var format by remember { mutableStateOf(defaultExportFormat) }
            var outSr by remember { mutableIntStateOf(sampleRate) }
            var stereo by remember { mutableStateOf(false) }
            var status by remember { mutableStateOf("") }
            var isConverting by remember { mutableStateOf(false) }
            Card(modifier = Modifier.fillMaxWidth().testTag("card_workspace_format_converter")) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Audio Format Converter", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StudioPreferences.SUPPORTED_EXPORT_FORMATS.forEach { fmt ->
                            FilterChip(selected = format == fmt, onClick = { format = fmt }, label = { Text(fmt) }, modifier = Modifier.heightIn(min = 48.dp))
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(16000, 22050, 44100, 48000).forEach { sr ->
                            FilterChip(selected = outSr == sr, onClick = { outSr = sr }, label = { Text("${sr}Hz") }, modifier = Modifier.heightIn(min = 48.dp))
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().accessibleToggleRow(view, "Stereo Output", stereo) { stereo = it },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Stereo 2-Channel Output")
                        Switch(checked = stereo, onCheckedChange = { stereo = it })
                    }
                    if (isConverting) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics {
                                    liveRegion = LiveRegionMode.Polite
                                    contentDescription = "Converting the audio"
                                }
                        ) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                    Button(
                        enabled = !isConverting,
                        onClick = {
                            if (pcm.isEmpty()) {
                                if (mainIsLongRecording) {
                                    AccessibilityHelper.announceAction(
                                        view,
                                        context,
                                        "This is a long recording. Format Converter works on a recording held in memory; for a long one use Export from the project hub."
                                    )
                                } else {
                                    Toast.makeText(context, "Load audio first before converting.", Toast.LENGTH_SHORT).show()
                                }
                                return@Button
                            }
                            isConverting = true
                            scope.launch {
                                try {
                                    val file = audioProcessor.exportSingleAudioFile(
                                        mainPcm = pcm,
                                        outputFileName = "${sessionTitle}_converted",
                                        format = format,
                                        exportOptions = AudioExportOptions(
                                            sampleRate = if (format == "OPUS") 48000 else outSr,
                                            stereoOutput = stereo
                                        ),
                                        rightPcm = rightPcm,
                                        onProgress = {},
                                        onNotice = { message -> AccessibilityHelper.announceAction(view, context, message) }
                                    )
                                    mediaRepository.refreshExports()
                                    status = "Converted & saved: ${file.name}"
                                    AccessibilityHelper.announceAction(view, context, status)
                                } catch (t: Throwable) {
                                    if (t is CancellationException) throw t
                                    status = "Conversion failed: ${t.localizedMessage ?: "Encoding error"}"
                                    AccessibilityHelper.announceAction(view, context, status)
                                    Toast.makeText(context, status, Toast.LENGTH_LONG).show()
                                } finally {
                                    isConverting = false
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_converter_export")
                    ) { Text("Convert & Save File", fontWeight = FontWeight.Bold) }
                    if (status.isNotEmpty()) Text(status, color = MaterialTheme.colorScheme.primary)
                }
            }
        }

        AudioFeatureTool.TONE_GENERATOR -> {
            var freqHz by remember { mutableFloatStateOf(440f) }
            var durSec by remember { mutableFloatStateOf(2.0f) }
            var waveform by remember { mutableIntStateOf(0) } // 0=Sine, 1=Square, 2=WhiteNoise
            LaunchedEffect(freqHz, durSec, waveform) {
                val typeStr = when (waveform) {
                    1 -> "square"
                    2 -> "noise"
                    else -> "sine"
                }
                val capFreq = freqHz
                val capDurMs = (durSec * 1000f).roundToLong().coerceAtLeast(250L)
                onUpdatePendingQueueEdit?.invoke(
                    QueuedAudioEdit(
                        toolTitle = AudioFeatureTool.TONE_GENERATOR.title,
                        summary = "Append ${"%.1f".format(durSec)}s $typeStr (${capFreq.toInt()} Hz)",
                        transform = { existing, sr ->
                            val tone = StudioAudioProcessor.generateToneMs(typeStr, capFreq, capDurMs, sr)
                            if (existing.isEmpty()) tone else existing + tone
                        }
                    )
                )
            }
            Card(modifier = Modifier.fillMaxWidth().testTag("card_workspace_tone_generator")) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Tone & Noise Generator", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0 to "Sine Wave", 1 to "Square", 2 to "White Noise").forEach { (id, lbl) ->
                            FilterChip(selected = waveform == id, onClick = { waveform = id }, label = { Text(lbl) }, modifier = Modifier.heightIn(min = 48.dp))
                        }
                    }
                    if (waveform != 2) {
                        AccessibleEffectSlider(
                            title = "Frequency",
                            value = freqHz,
                            onValueChange = { freqHz = it },
                            valueRange = 100f..4000f,
                            step = 10f,
                            displayValue = "${freqHz.toInt()} Hz",
                            spokenDescription = "Tone frequency ${freqHz.toInt()} Hertz",
                            testTag = "slider_tone_gen_freq"
                        )
                    }
                    AccessibleEffectSlider(
                        title = "Duration",
                        value = durSec,
                        onValueChange = { durSec = it },
                        valueRange = 0.5f..10f,
                        step = 0.5f,
                        displayValue = "${"%.1f".format(durSec)} s",
                        spokenDescription = "Tone duration ${"%.1f".format(durSec)} seconds",
                        testTag = "slider_tone_gen_duration"
                    )
                    Button(
                        onClick = {
                            val typeStr = when (waveform) {
                                1 -> "square"
                                2 -> "noise"
                                else -> "sine"
                            }
                            val tone = StudioAudioProcessor.generateToneMs(
                                type = typeStr,
                                frequencyHz = freqHz,
                                durationMs = (durSec * 1000f).roundToLong().coerceAtLeast(250L),
                                sampleRate = sampleRate
                            )
                            onApplyPcmTransform("Generated ${freqHz.toInt()}Hz tone") { existing ->
                                if (existing.isEmpty()) tone else existing + tone
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_tone_gen_insert")
                    ) { Text("Generate & Append Audio", fontWeight = FontWeight.Bold) }
                }
            }
        }

        AudioFeatureTool.INSERT_SILENCE -> {
            var silenceMs by remember { mutableLongStateOf(1000L) }
            var insertTitle by remember { mutableStateOf("") }
            var insertPcm by remember { mutableStateOf(ShortArray(0)) }
            var insertBusy by remember { mutableStateOf(false) }
            val insertFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
                uri ?: return@rememberLauncherForActivityResult
                scope.launch {
                    insertBusy = true
                    try {
                        val loaded = withContext(Dispatchers.IO) {
                            val decoded = audioProcessor.decodeUriToPcm(uri, sampleRate)
                            val name = audioProcessor.queryAudioDisplayName(uri) ?: "Chosen file"
                            decoded to name
                        }
                        if (loaded.first.isNotEmpty()) {
                            insertPcm = loaded.first
                            insertTitle = loaded.second
                            AccessibilityHelper.announceAction(
                                view,
                                context,
                                "Chosen ${loaded.second}, ${AccessibilityHelper.formatTimeSpoken(((loaded.first.size.toDouble() / sampleRate.coerceAtLeast(8000)) * 1000.0).toLong())} long, to insert at the cursor."
                            )
                        } else {
                            AccessibilityHelper.announceAction(view, context, "That file could not be read, so nothing was chosen.")
                        }
                    } catch (t: Throwable) {
                        if (t is CancellationException) throw t
                        AccessibilityHelper.announceAction(view, context, "That file could not be read: ${t.localizedMessage ?: "unsupported format"}")
                    } finally {
                        insertBusy = false
                    }
                }
            }
            LaunchedEffect(silenceMs, currentPosMs) {
                val capSilence = silenceMs
                val capPos = currentPosMs
                onUpdatePendingQueueEdit?.invoke(
                    QueuedAudioEdit(
                        toolTitle = AudioFeatureTool.INSERT_SILENCE.title,
                        summary = "Insert ${capSilence}ms silence at ${AccessibilityHelper.formatTimeVisual(capPos)}",
                        transform = { src, sr -> StudioAudioProcessor.insertSilenceMs(src, capPos, capSilence, sr) }
                    )
                )
            }
            Card(modifier = Modifier.fillMaxWidth().testTag("card_workspace_insert_silence")) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Insert Digital Silence", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text("At Cursor: ${AccessibilityHelper.formatTimeVisual(currentPosMs)}")
                    AccessibleEffectSlider(
                        title = "Silence Duration",
                        value = silenceMs.toFloat(),
                        onValueChange = { silenceMs = it.toLong() },
                        valueRange = 200f..5000f,
                        step = 100f,
                        displayValue = "${silenceMs}ms",
                        spokenDescription = "Insert silence duration $silenceMs milliseconds",
                        testTag = "slider_insert_silence_ms"
                    )
                    Button(
                        onClick = {
                            onApplyPcmTransform("Inserted ${silenceMs}ms silence") { src ->
                                StudioAudioProcessor.insertSilenceMs(src, currentPosMs, silenceMs, sampleRate)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_insert_silence_apply")
                    ) { Text("Insert Silence at Cursor", fontWeight = FontWeight.Bold) }

                    // The same idea with a file instead of silence: the chosen audio is dropped in
                    // at the cursor and everything after it moves along, so nothing is overwritten.
                    Text(
                        text = "Insert a file here",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        text = if (insertPcm.isEmpty()) {
                            "No file chosen yet. Choose one and it is inserted at the cursor, and the rest of the recording moves along behind it."
                        } else {
                            "Chosen: $insertTitle, " +
                                AccessibilityHelper.formatTimeSpoken(((insertPcm.size.toDouble() / sampleRate.coerceAtLeast(8000)) * 1000.0).toLong()) +
                                " long. It goes in at ${AccessibilityHelper.formatTimeVisual(currentPosMs)}."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("txt_insert_file_summary")
                    )
                    OutlinedButton(
                        onClick = { insertFileLauncher.launch(arrayOf("audio/*")) },
                        enabled = !insertBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_insert_file_choose")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Choose a file to insert at the cursor"
                            }
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (insertBusy) "Reading the file..." else "Choose a File to Insert", fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = {
                            val piece = insertPcm
                            val at = currentPosMs
                            val name = insertTitle
                            if (piece.isEmpty()) {
                                AccessibilityHelper.announceAction(view, context, "Choose a file first, then it can be inserted at the cursor.")
                            } else {
                                onApplyPcmTransform("Inserted $name at the cursor") { src ->
                                    StudioAudioProcessor.insertPcmAt(src, at, piece, sampleRate)
                                }
                            }
                        },
                        enabled = insertPcm.isNotEmpty(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_insert_file_apply")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = if (insertPcm.isEmpty()) {
                                    "Insert the chosen file at the cursor, choose a file first"
                                } else {
                                    "Insert $insertTitle at the cursor"
                                }
                            }
                    ) { Text("Insert This File at Cursor", fontWeight = FontWeight.Bold) }
                }
            }
        }

        AudioFeatureTool.CUE_POINTS -> {
            val playerIsPlaying by playerManager.isPlaying.collectAsState()
            val isCuePlaying = isCuePlayingOverride ?: playerIsPlaying
            Card(modifier = Modifier.fillMaxWidth().testTag("card_workspace_cue_points")) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Cue Points & Bookmarks",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        text = "Cursor: ${AccessibilityHelper.formatTimeVisual(currentPosMs)} / ${AccessibilityHelper.formatTimeVisual(durationMs.coerceAtLeast(0L))} • ${cuePoints.size} cues",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = {
                            if (onToggleCuePlayPause != null) {
                                onToggleCuePlayPause()
                            } else if (isCuePlaying) {
                                playerManager.pause()
                                AccessibilityHelper.announceAction(
                                    view,
                                    context,
                                    "Paused at ${AccessibilityHelper.formatTimeSpoken(currentPosMs)}. Tap Drop Cue Marker to mark here."
                                )
                            } else if (pcm.isEmpty()) {
                                AccessibilityHelper.announceAction(view, context, "No audio loaded to play")
                                Toast.makeText(context, "Load or record audio first", Toast.LENGTH_SHORT).show()
                            } else {
                                if (!playerManager.hasPcmData()) {
                                    playerManager.loadPcmData(pcm, sampleRate)
                                }
                                val resumeMs = if (durationMs > 0L && currentPosMs >= durationMs - 20L) 0L else currentPosMs.coerceIn(0L, durationMs.coerceAtLeast(1L))
                                playerManager.play(
                                    startFromMs = resumeMs,
                                    endLimitMs = durationMs.takeIf { it > 0L },
                                    loopSegment = false
                                )
                                AccessibilityHelper.announceAction(
                                    view,
                                    context,
                                    "Playing audio from ${AccessibilityHelper.formatTimeSpoken(resumeMs)}"
                                )
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isCuePlaying) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                            contentColor = if (isCuePlaying) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_cue_play_pause")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                stateDescription = if (isCuePlaying) "Playing" else "Paused"
                                contentDescription = if (isCuePlaying) {
                                    "Pause playback at ${AccessibilityHelper.formatTimeSpoken(currentPosMs)} to place a cue marker"
                                } else {
                                    "Play audio from ${AccessibilityHelper.formatTimeSpoken(currentPosMs)} to find cue marker position"
                                }
                            }
                    ) {
                        Icon(
                            imageVector = if (isCuePlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = null
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isCuePlaying) "Pause" else "Play",
                            fontWeight = FontWeight.Bold
                        )
                    }
                    FilledTonalButton(
                        onClick = {
                            val next = (cuePoints + CuePoint(positionMs = currentPosMs, name = "Cue ${cuePoints.size + 1}")).sortedBy { it.positionMs }
                            onUpdateCuePoints(next)
                            AccessibilityHelper.announceAction(view, context, "Dropped cue marker at ${AccessibilityHelper.formatTimeSpoken(currentPosMs)}")
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_cue_add")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Drop cue marker at current cursor ${AccessibilityHelper.formatTimeSpoken(currentPosMs)}"
                            }
                    ) {
                        Icon(Icons.Default.Bookmark, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Drop Cue Marker at Cursor", fontWeight = FontWeight.SemiBold)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                val prev = cuePoints.lastOrNull { it.positionMs < currentPosMs - 50L }
                                if (prev != null) {
                                    onSeekTo(prev.positionMs)
                                    AccessibilityHelper.announceAction(
                                        view,
                                        context,
                                        "Jumped to ${prev.name} at ${AccessibilityHelper.formatTimeSpoken(prev.positionMs)}"
                                    )
                                } else {
                                    AccessibilityHelper.announceAction(view, context, "No previous cue marker")
                                }
                            },
                            enabled = cuePoints.isNotEmpty(),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_cue_prev")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Jump to previous cue marker"
                                }
                        ) { Text("Previous Cue") }
                        OutlinedButton(
                            onClick = {
                                val nextCue = cuePoints.firstOrNull { it.positionMs > currentPosMs + 50L }
                                if (nextCue != null) {
                                    onSeekTo(nextCue.positionMs)
                                    AccessibilityHelper.announceAction(
                                        view,
                                        context,
                                        "Jumped to ${nextCue.name} at ${AccessibilityHelper.formatTimeSpoken(nextCue.positionMs)}"
                                    )
                                } else {
                                    AccessibilityHelper.announceAction(view, context, "No next cue marker")
                                }
                            },
                            enabled = cuePoints.isNotEmpty(),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_cue_next")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Jump to next cue marker"
                                }
                        ) { Text("Next Cue") }
                    }
                    RepairAndPlacementCard(
                        pcm = pcm,
                        sampleRate = sampleRate,
                        currentPosMs = currentPosMs,
                        trimStartMs = trimStartMs,
                        trimEndMs = trimEndMs,
                        cuePoints = cuePoints,
                        onSeekTo = onSeekTo,
                        onApplyPcmTransform = onApplyPcmTransform
                    )

                    cuePoints.forEach { cue ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(
                                onClick = {
                                    onSeekTo(cue.positionMs)
                                    AccessibilityHelper.announceAction(
                                        view,
                                        context,
                                        "Jumped to ${cue.name} at ${AccessibilityHelper.formatTimeSpoken(cue.positionMs)}"
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = "Jump to ${cue.name} at ${AccessibilityHelper.formatTimeSpoken(cue.positionMs)}"
                                    }
                            ) {
                                Text("${cue.name} (${AccessibilityHelper.formatTimeVisual(cue.positionMs)})")
                            }
                            Spacer(Modifier.width(6.dp))
                            OutlinedButton(
                                onClick = {
                                    onUpdateCuePoints(cuePoints.filterNot { it.id == cue.id })
                                    AccessibilityHelper.announceAction(view, context, "Deleted ${cue.name}")
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .semantics {
                                        role = Role.Button
                                        contentDescription = "Delete ${cue.name}"
                                    }
                            ) { Icon(Icons.Default.Delete, contentDescription = null) }
                        }
                    }
                }
            }
        }

        AudioFeatureTool.AB_COMPARE -> {
            AbComparePanel(
                openPcm = pcm,
                openTitle = sessionTitle,
                openIsLongRecording = mainIsLongRecording,
                sampleRate = sampleRate,
                audioProcessor = audioProcessor,
                sessionPlayer = playerManager
            )
        }

        AudioFeatureTool.AUDIO_STATS -> {
            val longStats = remember(longRecordingForStats) {
                longRecordingForStats?.let { com.example.audio.LongLoudness.measure(it) }
            }
            val stats = remember(pcm, sampleRate) { StudioAudioProcessor.computeStatistics(pcm, sampleRate) }
            val lufs = remember(pcm, sampleRate) { StudioAudioProcessor.computeIntegratedLufs(pcm, sampleRate) }
            val longRunner = onApplyLongAudioTool
            Card(modifier = Modifier.fillMaxWidth().testTag("card_workspace_audio_stats")) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Peak & RMS Loudness Stats", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    if (longStats != null) {
                        Text("Peak Level: ${"%.2f".format(longStats.peakDb)} dBFS")
                        Text("RMS Average: ${"%.2f".format(longStats.rmsDb)} dBFS")
                        Text("Integrated Loudness: ${"%.1f".format(longStats.lufs)} LUFS")
                        Text("Duration: ${AccessibilityHelper.formatTimePrecise(durationMs)} ($sampleRate Hz)")
                        Text(
                            if (longStats.clipped) "Clipping Detected! Recommend Normalize or Peak Limiter." else "Safe headroom (no digital clipping).",
                            fontWeight = FontWeight.Bold,
                            color = if (longStats.clipped) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Text("Peak Level: ${"%.2f".format(stats.peakDb)} dBFS (Raw ${stats.peakValue}/32767)")
                        Text("RMS Average: ${"%.2f".format(stats.rmsDb)} dBFS")
                        Text("Integrated Loudness: ${"%.1f".format(lufs)} LUFS")
                        Text("Duration: ${AccessibilityHelper.formatTimePrecise(durationMs)} ($sampleRate Hz)")
                        Text(
                            if (stats.isClipped) "Clipping Detected! Recommend Normalize or Peak Limiter." else "Safe headroom (no digital clipping).",
                            fontWeight = FontWeight.Bold,
                            color = if (stats.isClipped) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                    }
                    Button(
                        onClick = {
                            if (mainIsLongRecording && longRunner != null && longRecordingForStats != null) {
                                val rec = longRecordingForStats ?: return@Button
                                longRunner("Normalized track loudness to -16 LUFS") { _, progress ->
                                    com.example.audio.LongLoudness.normalizeLufs(context, rec, -16f, progress)
                                }
                            } else if (rightPcm != null && rightPcm.size == pcm.size && onApplyStereoTransform != null) {
                                val stereoFn = onApplyStereoTransform ?: return@Button
                                stereoFn("Normalized track loudness to -16 LUFS") { l, r ->
                                    StudioAudioProcessor.normalizeLufsStereo(l, r, -16f, sampleRate)
                                }
                            } else {
                                onApplyPcmTransform("Normalized track loudness to -16 LUFS") { StudioAudioProcessor.normalizeLufs(it, -16f, sampleRate) }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_stats_auto_normalize")
                    ) { Text("Quick Normalize (-16 LUFS)", fontWeight = FontWeight.Bold) }
                    Button(
                        onClick = {
                            if (mainIsLongRecording && longRunner != null && longRecordingForStats != null) {
                                val rec = longRecordingForStats ?: return@Button
                                longRunner("Normalized track loudness to -14 LUFS, the YouTube and Reels level") { _, progress ->
                                    com.example.audio.LongLoudness.normalizeLufs(context, rec, -14f, progress)
                                }
                            } else if (rightPcm != null && rightPcm.size == pcm.size && onApplyStereoTransform != null) {
                                val stereoFn = onApplyStereoTransform ?: return@Button
                                stereoFn("Normalized track loudness to -14 LUFS, the YouTube and Reels level") { l, r ->
                                    StudioAudioProcessor.normalizeLufsStereo(l, r, -14f, sampleRate)
                                }
                            } else {
                                onApplyPcmTransform("Normalized track loudness to -14 LUFS, the YouTube and Reels level") { StudioAudioProcessor.normalizeLufs(it, -14f, sampleRate) }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_stats_auto_normalize_14")
                    ) { Text("Quick Normalize (-14 LUFS, YouTube and Reels)", fontWeight = FontWeight.Bold) }
                }
            }
        }

        AudioFeatureTool.CHAPTERS -> {
            val alreadyMarked = cuePoints
            ChapterMarkersPanel(
                chapters = chapters,
                busy = chapterScanBusy,
                progressPercent = chapterScanProgress,
                summary = chapterSummary,
                hasAudio = pcm.isNotEmpty() || mainIsLongRecording,
                onFind = { thresholdDb, minPauseMs, minChapterMs ->
                    val finder = onFindChapters
                    if (finder != null) {
                        finder(thresholdDb, minPauseMs, minChapterMs)
                    } else {
                        AccessibilityHelper.announceAction(
                            view,
                            context,
                            "Chapters cannot be found in this window. Open the recording in its own project first."
                        )
                    }
                },
                onJump = { startMs ->
                    AccessibilityHelper.announceAction(
                        view,
                        context,
                        "Chapter at " + AccessibilityHelper.formatTimeSpoken(startMs)
                    )
                    onSeekTo(startMs)
                },
                onAddAsCueMarkers = {
                    val added = ArrayList<CuePoint>()
                    for (chapter in chapters) {
                        var near = false
                        for (cue in alreadyMarked) {
                            if (kotlin.math.abs(cue.positionMs - chapter.startMs) < 400L) {
                                near = true
                                break
                            }
                        }
                        if (!near) added.add(CuePoint(positionMs = chapter.startMs, name = "Chapter " + chapter.number))
                    }
                    if (added.isEmpty()) {
                        AccessibilityHelper.announceAction(view, context, "Those chapters are already in the cue list.")
                    } else {
                        onUpdateCuePoints((alreadyMarked + added).sortedBy { it.positionMs })
                        AccessibilityHelper.announceAction(
                            view,
                            context,
                            "Added " + added.size + " chapter markers to Cue Points."
                        )
                    }
                },
                onClear = {
                    val clearer = onClearChapters
                    if (clearer != null) clearer()
                    AccessibilityHelper.announceAction(view, context, "Chapter list cleared.")
                }
            )
        }

        else -> Unit
    }
}
