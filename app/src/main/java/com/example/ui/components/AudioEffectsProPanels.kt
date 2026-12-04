package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.accessibility.AccessibilityHelper
import com.example.accessibility.accessibleChipSemantics
import com.example.audio.AudioEffectsProEngine
import com.example.audio.StudioAudioProcessor
import com.example.ui.theme.LocalHighContrast

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccessibleProSuiteSection(
    selectedCategoryIndex: Int,
    onSelectCategoryIndex: (Int) -> Unit,
    hasClipboard: Boolean,
    trimStartMs: Long,
    trimEndMs: Long,
    currentPositionMs: Long,
    currentSampleRate: Int,
    currentPlaybackRate: Float,
    clipboardPcm: ShortArray?,
    onApplyPcmTransform: (announcement: String, transform: (ShortArray) -> ShortArray) -> Unit,
    onSetSampleRate: (Int) -> Unit,
    onSetPlaybackRate: (Float) -> Unit,
    onOpenEchoReverbTab: () -> Unit,
    onOpenNoiseTab: () -> Unit,
    onOpenEqTab: () -> Unit,
    onOpenGainDialog: () -> Unit,
    onApplyEcho: () -> Unit,
    onApplyReverb: () -> Unit,
    onApplyNoiseGate: () -> Unit,
    onApplyNoiseReduction: () -> Unit,
    onApplyEqualizer: () -> Unit
) {
    val view = LocalView.current
    val isHighContrast = LocalHighContrast.current
    val categories = listOf("Creative DSP", "Channels", "Filter Suite", "Volume & Dynamics")
    var pitchSemitones by remember { mutableIntStateOf(0) }
    var timeStretchFactor by remember { mutableFloatStateOf(1.0f) }
    var panBalance by remember { mutableFloatStateOf(0.0f) }
    var shapeType by remember { mutableStateOf(AudioEffectsProEngine.VolumeShapeType.BELL_BOOST) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("section_pro_suite"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            categories.forEachIndexed { idx, label ->
                val selected = selectedCategoryIndex == idx
                FilterChip(
                    selected = selected,
                    onClick = {
                        onSelectCategoryIndex(idx)
                        AccessibilityHelper.announceSelection(view, "Pro Suite tab", label)
                    },
                    label = { Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                    modifier = Modifier
                        .testTag("chip_pro_suite_tab_$idx")
                        .accessibleChipSemantics("$label suite", selected)
                )
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = if (isHighContrast) Color(0xFF141414) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (selectedCategoryIndex.coerceIn(0, 3)) {
                    0 -> {
                        Text("Creative DSP Suite", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black)
                        AccessibleEffectSlider(
                            title = "Pitch Shift",
                            value = pitchSemitones.toFloat(),
                            onValueChange = { pitchSemitones = it.toInt() },
                            valueRange = -12f..12f,
                            step = 1f,
                            displayValue = "${if (pitchSemitones >= 0) "+" else ""}$pitchSemitones st",
                            spokenDescription = "Pitch shift $pitchSemitones semitones",
                            testTag = "slider_pro_suite_pitch"
                        )
                        Button(
                            onClick = {
                                val st = pitchSemitones
                                onApplyPcmTransform("Applied $st semitone pitch shift") { pcm ->
                                    StudioAudioProcessor.shiftPitchSemitones(pcm, st)
                                }
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Text("Apply Pitch Shift", fontWeight = FontWeight.Bold)
                        }

                        AccessibleEffectSlider(
                            title = "Time Stretch (Preserve Pitch)",
                            value = timeStretchFactor,
                            onValueChange = { timeStretchFactor = it },
                            valueRange = 0.5f..2.0f,
                            step = 0.05f,
                            displayValue = "${"%.2f".format(timeStretchFactor)}x",
                            spokenDescription = "Time stretch ${"%.2f".format(timeStretchFactor)} times",
                            testTag = "slider_pro_suite_stretch"
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onApplyEcho, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                                Text("Quick Echo", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(onClick = onApplyReverb, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                                Text("Quick Reverb", fontWeight = FontWeight.Bold)
                            }
                        }
                        OutlinedButton(onClick = onOpenEchoReverbTab, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                            Text("Open Echo & Reverb Rack", fontWeight = FontWeight.Bold)
                        }
                    }

                    1 -> {
                        Text("Channels Suite", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black)
                        AccessibleEffectSlider(
                            title = "Stereo Pan Balance",
                            value = panBalance,
                            onValueChange = { panBalance = it },
                            valueRange = -1.0f..1.0f,
                            step = 0.1f,
                            displayValue = when {
                                panBalance < -0.05f -> "L ${(-panBalance * 100).toInt()}%"
                                panBalance > 0.05f -> "R ${(panBalance * 100).toInt()}%"
                                else -> "Center"
                            },
                            spokenDescription = "Stereo pan balance",
                            testTag = "slider_pro_suite_pan"
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    val p = panBalance
                                    onApplyPcmTransform("Applied stereo pan and center adjustment") { pcm ->
                                        AudioEffectsProEngine.applyPanAndStereoCenter(pcm, p)
                                    }
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Text("Apply Pan", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = {
                                    onApplyPcmTransform("Inverted waveform phase polarity") { pcm ->
                                        AudioEffectsProEngine.invertPhase(pcm)
                                    }
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Text("Invert Phase", fontWeight = FontWeight.Bold)
                            }
                        }
                        Text("Sample Rate & Monitoring:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(22050, 44100, 48000).forEach { sr ->
                                FilterChip(
                                    selected = currentSampleRate == sr,
                                    onClick = { onSetSampleRate(sr) },
                                    label = { Text("${sr / 1000.0} kHz") }
                                )
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0.75f, 1.0f, 1.25f, 1.5f).forEach { rate ->
                                FilterChip(
                                    selected = kotlin.math.abs(currentPlaybackRate - rate) < 0.04f,
                                    onClick = { onSetPlaybackRate(rate) },
                                    label = { Text("${rate}x") }
                                )
                            }
                        }
                        if (hasClipboard && clipboardPcm != null) {
                            OutlinedButton(
                                onClick = {
                                    onApplyPcmTransform("Cross-mixed clipboard track") { pcm ->
                                        AudioEffectsProEngine.applyMultichannelMix(pcm, clipboardPcm, currentPositionMs)
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Text("Blend Clipboard at Cursor", fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    2 -> {
                        Text("Filter & Cleaning Suite", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = onApplyNoiseReduction, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                                Text("Adaptive De-Noise", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(onClick = onApplyNoiseGate, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                                Text("Noise Gate", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onApplyEqualizer, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                                Text("Vocal Clarity EQ", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(onClick = onOpenEqTab, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                                Text("EQ & Filters", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        OutlinedButton(onClick = onOpenNoiseTab, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                            Text("Open Full Repair & De-Noise Rack", fontWeight = FontWeight.Bold)
                        }
                    }

                    else -> {
                        Text("Volume & Dynamics Shaping", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            AudioEffectsProEngine.VolumeShapeType.entries.forEach { st ->
                                val selected = shapeType == st
                                FilterChip(
                                    selected = selected,
                                    onClick = { shapeType = st },
                                    label = { Text(st.label, fontSize = 11.sp) }
                                )
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    val chosen = shapeType
                                    onApplyPcmTransform("Applied ${chosen.label}") { pcm ->
                                        AudioEffectsProEngine.applyShapeVolume(
                                            samples = pcm,
                                            startMs = trimStartMs,
                                            endMs = trimEndMs,
                                            shape = chosen,
                                            sampleRate = currentSampleRate
                                        )
                                    }
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Text("Shape Selection", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = onOpenGainDialog,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Text("Gain ±dB", fontWeight = FontWeight.Bold)
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                onApplyPcmTransform("Applied Loudness Contour") { pcm ->
                                    AudioEffectsProEngine.applyLoudnessContour(pcm, sampleRate = currentSampleRate)
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .semantics {
                                    role = Role.Button
                                    contentDescription = "Apply loudness contour optimization"
                                }
                        ) {
                            Text("Apply Loudness Contour", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
