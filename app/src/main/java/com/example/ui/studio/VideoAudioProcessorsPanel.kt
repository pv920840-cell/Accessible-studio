package com.example.ui.studio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.remember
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.accessibility.AccessibilityHelper
import com.example.audio.AudioEffectPresetsCatalog
import com.example.audio.VideoAudioToolSettings
import com.example.audio.VideoAudioTools
import com.example.ui.components.AccessibleEffectSlider
import kotlin.math.roundToInt

/**
 * Audio Enhancer: the processors on the video's own sound, one card each, in the order they run.
 *
 * There is no switch anywhere. A card holds its sliders and an Apply button; pressing Apply stores
 * the numbers as that tool's applied state for this project, and Remove takes it off again. The
 * applied state is what the export uses, and it is saved with the project.
 *
 * Nothing here rewrites the video's sound at the moment Apply is pressed, because the sound is only
 * built when the video is exported. Check the Levels measures what the export will produce, so the
 * numbers can be seen before exporting.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VideoAudioProcessorsPanel(
    settings: VideoAudioToolSettings,
    onChange: (VideoAudioToolSettings) -> Unit,
    levelStatus: String,
    isMeasuring: Boolean,
    onMeasureLevels: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val stylePresets = remember {
        VideoAudioTools.voiceStyleIds.mapNotNull { id ->
            AudioEffectPresetsCatalog.groups.flatMap { it.presets }.firstOrNull { it.id == id }
        }
    }
    fun say(text: String) = AccessibilityHelper.announceAction(view, context, text)

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
            text = "Audio Enhancer",
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.semantics { heading() }
        )
        Text(
            text = "These run on the video's finished sound when it is exported: the camera sound, " +
                "the narration, the music and the effects together. Nothing here cuts or moves the " +
                "picture. Each card sets one processor: set its numbers, then press Apply, and that " +
                "is what the export uses. Remove takes it off again. The order below is the order " +
                "they run in.",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.testTag("txt_video_audio_processors_note")
        )

        // 1. Gain and Peak
        ApplyCard(
            title = "Gain and Peak",
            note = "Sets the overall level, or moves the whole file so its loudest peak sits where the " +
                "slider says. Peak normalise leaves the balance between loud and quiet alone.",
            applied = settings.gainPeakApplied,
            onApply = {
                onChange(settings.copy(gainPeakApplied = true))
                say("Gain and peak applied. " + com.example.audio.VideoAudioTools.describe(
                    settings.copy(gainPeakApplied = true)
                ))
            },
            onRemove = {
                onChange(settings.copy(gainPeakApplied = false, gainDb = 0f, peakNormalise = false))
                say("Gain and peak removed. The level is left as it is.")
            },
            testTag = "video_audio_gain"
        ) {
            AccessibleEffectSlider(
                title = "Gain",
                value = settings.gainDb,
                onValueChange = { onChange(settings.copy(gainDb = it)) },
                valueRange = -24f..24f,
                step = 1f,
                displayValue = "%+.1f dB".format(settings.gainDb),
                spokenDescription = "Overall gain %+.1f decibels. Zero leaves the level alone.".format(settings.gainDb),
                testTag = "slider_video_audio_gain_db"
            )
            AccessibleEffectSlider(
                title = "Peak Level",
                value = settings.peakTargetDb,
                onValueChange = { onChange(settings.copy(peakTargetDb = it, peakNormalise = true)) },
                valueRange = -6f..0f,
                step = 0.5f,
                displayValue = "%.1f dB".format(settings.peakTargetDb),
                spokenDescription = "The loudest peak is moved to %.1f decibels.".format(settings.peakTargetDb),
                testTag = "slider_video_audio_peak_target"
            )
        }

        // 2. Repairs
        ApplyCard(
            title = "Repairs",
            note = "Eight repairs, each with its own Apply. Each one looks for one kind of fault and " +
                "mends only that, so applying the one you hear does not change anything else.",
            applied = settings.repairHum || settings.repairDeEss || settings.repairDeClick ||
                settings.repairDeCrackle || settings.repairDeClip || settings.repairDePlosive ||
                settings.repairDeWind || settings.repairDeRoom,
            onApply = {
                onChange(settings.copy(repairHum = true))
                say("Repairs applied. Hum is on. The other repairs each have their own Apply.")
            },
            onRemove = {
                onChange(
                    settings.copy(
                        repairHum = false, repairDeEss = false, repairDeClick = false,
                        repairDeCrackle = false, repairDeClip = false, repairDePlosive = false,
                        repairDeWind = false, repairDeRoom = false
                    )
                )
                say("All repairs removed.")
            },
            testTag = "video_audio_repairs"
        ) {
            RepairRow("Hum", "Takes out mains hum at 50 and 60 hertz.", settings.repairHum,
                { onChange(settings.copy(repairHum = true)); say("Hum applied.") },
                { onChange(settings.copy(repairHum = false)); say("Hum removed.") },
                "video_audio_repair_hum")
            RepairRow("Sibilance", "Softens the sharp S sounds around six and a half kilohertz.", settings.repairDeEss,
                { onChange(settings.copy(repairDeEss = true)); say("Sibilance repair applied.") },
                { onChange(settings.copy(repairDeEss = false)); say("Sibilance repair removed.") },
                "video_audio_repair_deess")
            RepairRow("Mouth Clicks", "Fills the tiny wet clicks in speech from the sound either side.", settings.repairDeClick,
                { onChange(settings.copy(repairDeClick = true)); say("Mouth click repair applied.") },
                { onChange(settings.copy(repairDeClick = false)); say("Mouth click repair removed.") },
                "video_audio_repair_click")
            RepairRow("Crackle", "Mends the short crackles of a dirty or worn recording.", settings.repairDeCrackle,
                { onChange(settings.copy(repairDeCrackle = true)); say("Crackle repair applied.") },
                { onChange(settings.copy(repairDeCrackle = false)); say("Crackle repair removed.") },
                "video_audio_repair_crackle")
            RepairRow("Clipping", "Rebuilds the rounded tops where the recording was too loud.", settings.repairDeClip,
                { onChange(settings.copy(repairDeClip = true)); say("Clipping repair applied.") },
                { onChange(settings.copy(repairDeClip = false)); say("Clipping repair removed.") },
                "video_audio_repair_clip")
            RepairRow("Plosives", "Ducks the puff of air on P and B, and only on that puff.", settings.repairDePlosive,
                { onChange(settings.copy(repairDePlosive = true)); say("Plosive repair applied.") },
                { onChange(settings.copy(repairDePlosive = false)); say("Plosive repair removed.") },
                "video_audio_repair_plosive")
            RepairRow("Wind", "Takes the low rumble of wind out of the microphone.", settings.repairDeWind,
                { onChange(settings.copy(repairDeWind = true)); say("Wind repair applied.") },
                { onChange(settings.copy(repairDeWind = false)); say("Wind repair removed.") },
                "video_audio_repair_wind")
            RepairRow("Room", "Takes down the echo of a bare room around the voice.", settings.repairDeRoom,
                { onChange(settings.copy(repairDeRoom = true)); say("Room repair applied.") },
                { onChange(settings.copy(repairDeRoom = false)); say("Room repair removed.") },
                "video_audio_repair_room")
        }

        // 3. Gate
        ApplyCard(
            title = "Gate",
            note = "Pushes everything under the threshold further down, so the gaps between words get " +
                "quieter while the words stay where they are. It is a gentle gate: the ratio decides " +
                "how hard it pushes.",
            applied = settings.gateApplied,
            onApply = { onChange(settings.copy(gateApplied = true)); say("Gate applied.") },
            onRemove = { onChange(settings.copy(gateApplied = false)); say("Gate removed.") },
            testTag = "video_audio_gate"
        ) {
            AccessibleEffectSlider(
                title = "Gate Starts Below",
                value = settings.gateThresholdDb,
                onValueChange = { onChange(settings.copy(gateThresholdDb = it)) },
                valueRange = -70f..-20f,
                step = 1f,
                displayValue = "%.0f dB".format(settings.gateThresholdDb),
                spokenDescription = "Everything under %.0f decibels is pushed down.".format(settings.gateThresholdDb),
                testTag = "slider_video_audio_gate_threshold"
            )
            AccessibleEffectSlider(
                title = "How Hard It Pushes",
                value = settings.gateRatio,
                onValueChange = { onChange(settings.copy(gateRatio = it)) },
                valueRange = 1f..5f,
                step = 0.5f,
                displayValue = "%.1f to 1".format(settings.gateRatio),
                spokenDescription = "The gate pushes at %.1f to one.".format(settings.gateRatio),
                testTag = "slider_video_audio_gate_ratio"
            )
        }

        // 4. Equaliser
        ApplyCard(
            title = "Equaliser, Seven Bands",
            note = "Seven fixed bands from 60 hertz to 15 kilohertz. Each slider moves one band and " +
                "leaves the rest alone. Flat is the same sound as no equaliser at all.",
            applied = settings.eqApplied,
            onApply = { onChange(settings.copy(eqApplied = true)); say("Equaliser applied.") },
            onRemove = { onChange(settings.copy(eqApplied = false)); say("Equaliser removed.") },
            testTag = "video_audio_eq"
        ) {
            VideoAudioTools.eqBandLabels.forEachIndexed { index, label ->
                val gain = settings.eqGainsDb.getOrElse(index) { 0f }
                AccessibleEffectSlider(
                    title = label,
                    value = gain,
                    onValueChange = { next ->
                        val gains = settings.eqGainsDb.toMutableList()
                        while (gains.size < VideoAudioTools.EQ_BANDS) gains.add(0f)
                        gains[index] = next
                        onChange(settings.copy(eqGainsDb = gains.toList()))
                    },
                    valueRange = -12f..12f,
                    step = 0.5f,
                    displayValue = "%+.1f dB".format(gain),
                    spokenDescription = "%s is %+.1f decibels.".format(label, gain),
                    testTag = "slider_video_audio_eq_$index"
                )
            }
            OutlinedButton(
                onClick = {
                    onChange(settings.copy(eqGainsDb = List(VideoAudioTools.EQ_BANDS) { 0f }))
                    say("Equaliser back to flat.")
                },
                modifier = Modifier.heightIn(min = 48.dp).testTag("btn_video_audio_eq_flat")
            ) { Text("Back to flat") }
        }

        // 5. Compressor
        ApplyCard(
            title = "Compressor",
            note = "Evens out the loud and quiet parts: everything over the threshold is turned down by " +
                "the ratio, then the makeup gain brings the whole thing back up. Attack is how fast it " +
                "catches a loud part, release is how fast it lets go.",
            applied = settings.compressorApplied,
            onApply = { onChange(settings.copy(compressorApplied = true)); say("Compressor applied.") },
            onRemove = { onChange(settings.copy(compressorApplied = false)); say("Compressor removed.") },
            testTag = "video_audio_compressor"
        ) {
            AccessibleEffectSlider(
                title = "Starts Working Above",
                value = settings.compThresholdDb,
                onValueChange = { onChange(settings.copy(compThresholdDb = it)) },
                valueRange = -48f..0f,
                step = 1f,
                displayValue = "%.0f dB".format(settings.compThresholdDb),
                spokenDescription = "The compressor starts above %.0f decibels.".format(settings.compThresholdDb),
                testTag = "slider_video_audio_comp_threshold"
            )
            AccessibleEffectSlider(
                title = "How Much It Evens",
                value = settings.compRatio,
                onValueChange = { onChange(settings.copy(compRatio = it)) },
                valueRange = 1f..10f,
                step = 0.5f,
                displayValue = "%.1f to 1".format(settings.compRatio),
                spokenDescription = "The compressor works at %.1f to one.".format(settings.compRatio),
                testTag = "slider_video_audio_comp_ratio"
            )
            AccessibleEffectSlider(
                title = "Attack",
                value = settings.compAttackMs,
                onValueChange = { onChange(settings.copy(compAttackMs = it)) },
                valueRange = 1f..100f,
                step = 1f,
                displayValue = "%.0f ms".format(settings.compAttackMs),
                spokenDescription = "Attack is %.0f milliseconds.".format(settings.compAttackMs),
                testTag = "slider_video_audio_comp_attack"
            )
            AccessibleEffectSlider(
                title = "Release",
                value = settings.compReleaseMs,
                onValueChange = { onChange(settings.copy(compReleaseMs = it)) },
                valueRange = 20f..600f,
                step = 10f,
                displayValue = "%.0f ms".format(settings.compReleaseMs),
                spokenDescription = "Release is %.0f milliseconds.".format(settings.compReleaseMs),
                testTag = "slider_video_audio_comp_release"
            )
            AccessibleEffectSlider(
                title = "Makeup Gain",
                value = settings.compMakeupDb,
                onValueChange = { onChange(settings.copy(compMakeupDb = it)) },
                valueRange = 0f..12f,
                step = 0.5f,
                displayValue = "%+.1f dB".format(settings.compMakeupDb),
                spokenDescription = "Makeup gain %+.1f decibels.".format(settings.compMakeupDb),
                testTag = "slider_video_audio_comp_makeup"
            )
        }

        // 6. Voice style
        ApplyCard(
            title = "Voice Style",
            note = "Character voices from the effects catalogue, run on the whole video sound. Choose " +
                "one, then Apply. Remove puts the voice back as it was.",
            applied = settings.voiceStyleApplied,
            onApply = {
                if (settings.voiceStyleId.isBlank()) {
                    say("Choose a voice style first.")
                } else {
                    onChange(settings.copy(voiceStyleApplied = true))
                    say("Voice style applied.")
                }
            },
            onRemove = {
                onChange(settings.copy(voiceStyleApplied = false, voiceStyleId = ""))
                say("Voice style removed.")
            },
            testTag = "video_audio_style"
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                stylePresets.forEach { preset ->
                    OutlinedButton(
                        onClick = {
                            onChange(settings.copy(voiceStyleId = preset.id))
                            say("${preset.name} chosen. Press Apply to use it.")
                        },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("btn_video_audio_style_${preset.id}")
                    ) {
                        Text(
                            if (settings.voiceStyleId == preset.id) "${preset.name}, chosen" else preset.name,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                OutlinedButton(
                    onClick = { onChange(settings.copy(voiceStyleId = "")); say("No voice style chosen.") },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("btn_video_audio_style_none")
                ) { Text("No style") }
            }
        }

        // 7. Pitch
        ApplyCard(
            title = "Pitch",
            note = "Moves the pitch up or down in semitones and keeps the length exactly the same, so " +
                "the sound stays in step with the picture. Zero leaves the pitch alone.",
            applied = settings.pitchApplied,
            onApply = { onChange(settings.copy(pitchApplied = true)); say("Pitch applied.") },
            onRemove = { onChange(settings.copy(pitchApplied = false, pitchSemitones = 0)); say("Pitch removed.") },
            testTag = "video_audio_pitch"
        ) {
            AccessibleEffectSlider(
                title = "Semitones",
                value = settings.pitchSemitones.toFloat(),
                onValueChange = { onChange(settings.copy(pitchSemitones = it.roundToInt())) },
                valueRange = -12f..12f,
                step = 1f,
                displayValue = "%+d".format(settings.pitchSemitones),
                spokenDescription = "Pitch is %+d semitones. The length stays the same.".format(settings.pitchSemitones),
                testTag = "slider_video_audio_pitch"
            )
        }

        // 8. Room and echo
        ApplyCard(
            title = "Room and Echo",
            note = "Adds space back to a flat recording. Room is a small hall around the voice, echo is a " +
                "repeat a quarter of a second later. Zero on either means that one does nothing.",
            applied = settings.spaceApplied,
            onApply = { onChange(settings.copy(spaceApplied = true)); say("Room and echo applied.") },
            onRemove = { onChange(settings.copy(spaceApplied = false, reverbMix = 0f, echoMix = 0f)); say("Room and echo removed.") },
            testTag = "video_audio_space"
        ) {
            AccessibleEffectSlider(
                title = "Room",
                value = settings.reverbMix,
                onValueChange = { onChange(settings.copy(reverbMix = it)) },
                valueRange = 0f..0.6f,
                step = 0.05f,
                displayValue = "%.0f%%".format(settings.reverbMix * 100f),
                spokenDescription = "Room is %.0f percent. Zero is off.".format(settings.reverbMix * 100f),
                testTag = "slider_video_audio_reverb"
            )
            AccessibleEffectSlider(
                title = "Echo",
                value = settings.echoMix,
                onValueChange = { onChange(settings.copy(echoMix = it)) },
                valueRange = 0f..0.6f,
                step = 0.05f,
                displayValue = "%.0f%%".format(settings.echoMix * 100f),
                spokenDescription = "Echo is %.0f percent. Zero is off.".format(settings.echoMix * 100f),
                testTag = "slider_video_audio_echo"
            )
        }

        // 9. Fades
        ApplyCard(
            title = "Fades",
            note = "Fades the sound in at the start and out at the end of the video. This is the finished " +
                "sound, so the narration and the music are inside it too. Zero means no fade.",
            applied = settings.fadesApplied,
            onApply = { onChange(settings.copy(fadesApplied = true)); say("Fades applied.") },
            onRemove = { onChange(settings.copy(fadesApplied = false, fadeInMs = 0L, fadeOutMs = 0L)); say("Fades removed.") },
            testTag = "video_audio_fades"
        ) {
            AccessibleEffectSlider(
                title = "Fade In",
                value = settings.fadeInMs.toFloat(),
                onValueChange = { onChange(settings.copy(fadeInMs = it.roundToInt().toLong())) },
                valueRange = 0f..5000f,
                step = 50f,
                displayValue = "%.1f s".format(settings.fadeInMs / 1000f),
                spokenDescription = "Fade in is %.1f seconds.".format(settings.fadeInMs / 1000f),
                testTag = "slider_video_audio_fade_in"
            )
            AccessibleEffectSlider(
                title = "Fade Out",
                value = settings.fadeOutMs.toFloat(),
                onValueChange = { onChange(settings.copy(fadeOutMs = it.roundToInt().toLong())) },
                valueRange = 0f..5000f,
                step = 50f,
                displayValue = "%.1f s".format(settings.fadeOutMs / 1000f),
                spokenDescription = "Fade out is %.1f seconds.".format(settings.fadeOutMs / 1000f),
                testTag = "slider_video_audio_fade_out"
            )
        }

        // 10. Limiter
        ApplyCard(
            title = "Limiter",
            note = "Stops the loudest moments from going over a ceiling, so nothing clips when the video " +
                "is played back or uploaded. It only touches what would cross the ceiling.",
            applied = settings.limiterApplied,
            onApply = { onChange(settings.copy(limiterApplied = true)); say("Limiter applied.") },
            onRemove = { onChange(settings.copy(limiterApplied = false)); say("Limiter removed.") },
            testTag = "video_audio_limiter"
        ) {
            AccessibleEffectSlider(
                title = "Ceiling",
                value = settings.limiterCeilingDb,
                onValueChange = { onChange(settings.copy(limiterCeilingDb = it)) },
                valueRange = -6f..0f,
                step = 0.5f,
                displayValue = "%.1f dB".format(settings.limiterCeilingDb),
                spokenDescription = "The ceiling is %.1f decibels.".format(settings.limiterCeilingDb),
                testTag = "slider_video_audio_limiter_ceiling"
            )
        }

        // 11. Loudness
        ApplyCard(
            title = "Loudness",
            note = "Sets the overall loudness to a measured target, so the video plays at the same level " +
                "as everything else on the site it goes to. It measures the whole sound, moves it, and " +
                "holds the peaks under the ceiling.",
            applied = settings.loudnessApplied,
            onApply = { onChange(settings.copy(loudnessApplied = true)); say("Loudness applied at %.0f LUFS.".format(settings.loudnessTargetLufs)) },
            onRemove = { onChange(settings.copy(loudnessApplied = false)); say("Loudness removed.") },
            testTag = "video_audio_loudness"
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VideoAudioTools.loudnessTargets.forEach { (label, target) ->
                    OutlinedButton(
                        onClick = {
                            onChange(settings.copy(loudnessTargetLufs = target))
                            say("%s, %.0f LUFS chosen. Press Apply to use it.".format(label, target))
                        },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("btn_video_audio_loudness_${target.toInt()}")
                    ) {
                        Text(
                            "%s, %.0f LUFS".format(label, target),
                            fontWeight = if (settings.loudnessTargetLufs == target) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }
            Text(
                text = "The loudness target in Export is separate and still wins when it is set there.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("txt_video_audio_loudness_export_note")
            )
        }

        // 12. Check the levels
        Card(
            modifier = Modifier.fillMaxWidth().testTag("card_video_audio_levels"),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            )
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Check the Levels",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = "Measures the video's own sound twice: once as it is now, and once with every " +
                        "card above applied. It says the loudest peak and the loudness before and after, " +
                        "which is the only way to see what these tools will do before exporting, since " +
                        "the sound itself is only built at export. The Export dialog's own measure reads " +
                        "the sound without these.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("txt_video_audio_levels_note")
                )
                Button(
                    onClick = onMeasureLevels,
                    enabled = !isMeasuring,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("btn_video_audio_measure_levels")
                        .semantics { contentDescription = "Measure the levels before and after the processors" }
                ) {
                    Text(if (isMeasuring) "Measuring" else "Measure the levels", fontWeight = FontWeight.SemiBold)
                }
                if (levelStatus.isNotBlank()) {
                    Text(
                        text = levelStatus,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.testTag("txt_video_audio_level_status")
                    )
                }
            }
        }
    }
}

@Composable
private fun ApplyCard(
    title: String,
    note: String,
    applied: Boolean,
    onApply: () -> Unit,
    onRemove: () -> Unit,
    testTag: String,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().testTag("card_$testTag"),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        )
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = note,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("txt_${testTag}_note")
            )
            Text(
                text = if (applied) "Applied. This runs when the video is exported." else "Not applied.",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.testTag("txt_${testTag}_state")
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onApply,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("btn_$testTag" + "_apply")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Apply $title"
                        }
                ) { Text("Apply", fontWeight = FontWeight.Bold) }
                if (applied) {
                    OutlinedButton(
                        onClick = onRemove,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("btn_$testTag" + "_remove")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Remove $title"
                            }
                    ) { Text("Remove", fontWeight = FontWeight.SemiBold) }
                }
            }
            content()
        }
    }
}

@Composable
private fun RepairRow(
    label: String,
    detail: String,
    applied: Boolean,
    onApply: () -> Unit,
    onRemove: () -> Unit,
    testTag: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = label, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
        Text(text = detail, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("txt_${testTag}_detail"))
        Text(
            text = if (applied) "Applied." else "Not applied.",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.testTag("txt_${testTag}_state")
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onApply,
                modifier = Modifier.heightIn(min = 48.dp).testTag("btn_$testTag" + "_apply")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Apply the $label repair"
                    }
            ) { Text("Apply", fontWeight = FontWeight.Bold) }
            if (applied) {
                OutlinedButton(
                    onClick = onRemove,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("btn_$testTag" + "_remove")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Remove the $label repair"
                        }
                ) { Text("Remove", fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}
