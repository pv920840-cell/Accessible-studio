package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import android.widget.Toast
import com.example.accessibility.AccessibilityHelper
import com.example.audio.MaskSteps
import com.example.audio.MdxOnnxSeparator
import com.example.audio.StemSeparationMode
import com.example.ui.theme.LocalHighContrast
import kotlin.math.roundToInt

/**
 * Stem Extractor: two files from the small MDX model the user picks, named by that model.
 * Separation only: the small model card, Separate Stems, Play Stem and Save Stem Files.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicRebalancePanel(
    hasAudioLoaded: Boolean,
    isProcessing: Boolean,
    progress: Float = 0f,
    separatedStemNames: List<String> = emptyList(),
    onSeparateStems: (StemSeparationMode) -> Unit,
    onAuditionStem: (stemName: String) -> Unit = {},
    onExportStems: (StemSeparationMode) -> Unit = {},
    maskAvailable: Boolean = false,
    maskNote: String = "",
    maskLevel: Int = 0,
    isMaskBusy: Boolean = false,
    onMaskLess: () -> Unit = {},
    onMaskMore: () -> Unit = {},
    onMaskPreview: () -> Unit = {},
    onMaskUse: () -> Unit = {},
    onOpenGuide: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isHighContrast = LocalHighContrast.current
    val view = LocalView.current
    // The two output names belong to the model, not to the screen: most rows return Vocals and
    // Instruments, and the reverb row returns Reverb and Dry. The card reports the selection.
    var selectedModel by remember { mutableStateOf(MdxOnnxSeparator.selectedModel(context)) }
    // Which engine the next run uses: the small model while its switch is on, the large AI model
    // while it is off. The small model card reports every change of that switch here.
    var smallModelOn by remember {
        // Pinned the first time this screen is built. Until the choice is written down, the answer
        // is inferred from what happens to be installed, and that can read differently after a run.
        mutableStateOf(
            MdxOnnxSeparator.isEngineEnabled(context).also { effective ->
                if (!MdxOnnxSeparator.hasExplicitEngineChoice(context)) {
                    MdxOnnxSeparator.setEngineEnabled(context, effective)
                }
            }
        )
    }
    val firstStem = selectedModel.primaryStem
    val secondStem = selectedModel.secondaryStem

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("card_music_rebalance"),
        colors = CardDefaults.cardColors(
            containerColor = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            if (isHighContrast) 2.dp else 1.dp,
            if (isHighContrast) Color.White else MaterialTheme.colorScheme.outlineVariant
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.GraphicEq,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = "Stem Extractor",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Splits the track into two files with the small model you pick below, or three with the large AI model",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                FeatureGuideButton(
                    featureTitle = "Stem Extractor",
                    onClick = onOpenGuide,
                    testTag = "btn_music_rebalance_guide"
                )
            }

            if (isProcessing) {
                val pct = (progress * 100f).roundToInt().coerceIn(0, 100)
                val musicProgressLabel = "Processing audio ($pct%)..."
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics {
                            liveRegion = LiveRegionMode.Polite
                            contentDescription = musicProgressLabel
                        }
                ) {
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                    )
                    Text(
                        text = musicProgressLabel,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.testTag("txt_music_rebalance_progress")
                    )
                }
            }

            // The switch that picks the engine, on the screen itself with one fixed label, so it
            // can be found by the same words every time. It used to live only inside the model
            // picker dialog, where TalkBack could not reach it.
            Button(
                onClick = {
                    val wanted = !smallModelOn
                    MdxOnnxSeparator.setEngineEnabled(context, wanted)
                    smallModelOn = wanted
                    val largeReady =
                        com.example.audio.RoformerModelManager.getInstalledState(context) is com.example.audio.AiStemModelState.Ready
                    val said = if (wanted) {
                        "Small model on. The next Separate run uses it and makes two files."
                    } else if (largeReady) {
                        "Small model off. The next Separate run uses the large AI model and makes three files."
                    } else {
                        "Small model off. The next Separate run needs the large AI model, and it is " +
                            "not downloaded yet. Open the large AI model card and tap Download."
                    }
                    AccessibilityHelper.announceAction(view, context, said)
                    Toast.makeText(context, said, Toast.LENGTH_LONG).show()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_small_model_switch")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        stateDescription = if (smallModelOn) "On" else "Off"
                    }
            ) {
                Text(
                    if (smallModelOn) {
                        "Small model is on. Turn it off to use the large AI model"
                    } else {
                        "Small model is off. Turn it on to separate two files"
                    }
                )
            }

            // The small MDX-Net models: their own card, their own model, their own switch.
            MdxStemModelCard(
                onSelectionChanged = { selectedModel = it },
                onEngineSwitchChanged = { smallModelOn = it }
            )

            // The large AI model: its own card, one Download button and one Delete button, and the
            // three files it makes whenever the small model is switched off.
            LargeStemModelCard()

            // The line above the button says which engine runs and how many files it makes, so
            // nothing about the run is a surprise. Two files come from the small model, whose names
            // belong to the model; three come from the large AI model.
            Text(
                text = if (smallModelOn) {
                    "Separates two files: " + firstStem + " and " + secondStem +
                        ", with the small model. Save Stem Files writes both."
                } else {
                    "Separates three files with the large AI model: the instrumental, the lead vocals " +
                        "and the backing vocals. Save Stem Files writes all three."
                },
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag("txt_stem_mode")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        AccessibilityHelper.announceAction(
                            view,
                            message = if (smallModelOn) {
                                "Separating " + firstStem + " and " + secondStem + " with the small model"
                            } else {
                                "Separating with the large AI model: the instrumental, the lead vocals " +
                                    "and the backing vocals"
                            }
                        )
                        onSeparateStems(
                            if (smallModelOn) StemSeparationMode.TWO_STEMS else StemSeparationMode.THREE_STEMS
                        )
                    },
                    enabled = hasAudioLoaded && !isProcessing,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_separate_stems")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = if (smallModelOn) {
                                "Separate two files, " + firstStem + " and " + secondStem +
                                    ", with the small model"
                            } else {
                                "Separate three files with the large AI model: the instrumental, " +
                                    "the lead vocals and the backing vocals"
                            }
                        }
                ) {
                    Icon(Icons.Default.CallSplit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (smallModelOn) "Separate two files" else "Separate three files")
                }

                if (separatedStemNames.isNotEmpty()) {
                    OutlinedButton(
                        onClick = {
                            AccessibilityHelper.announceAction(view, message = "Saving separated stem files")
                            onExportStems(
                                if (smallModelOn) StemSeparationMode.TWO_STEMS else StemSeparationMode.THREE_STEMS
                            )
                        },
                        enabled = !isProcessing,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_export_separated_stems")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Save Stem Files"
                            }
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Save Stem Files")
                    }
                }
            }

            if (separatedStemNames.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Separated Stems (${separatedStemNames.size})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    separatedStemNames.forEachIndexed { idx, stemName ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("card_separated_stem_$idx"),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stemName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                OutlinedButton(
                                    onClick = {
                                        AccessibilityHelper.announceAction(view, message = "Playing stem $stemName")
                                        onAuditionStem(stemName)
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_audition_stem_$idx")
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Button
                                            contentDescription = "Play $stemName stem"
                                        }
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Play Stem")
                                }
                            }
                        }
                    }
                }
            }
            if (separatedStemNames.isNotEmpty()) {
                MusicInVocalsControl(
                    maskAvailable = maskAvailable,
                    maskNote = maskNote,
                    maskLevel = maskLevel,
                    isMaskBusy = isMaskBusy,
                    isProcessing = isProcessing,
                    onMaskLess = onMaskLess,
                    onMaskMore = onMaskMore,
                    onMaskPreview = onMaskPreview,
                    onMaskUse = onMaskUse
                )
            }
        }
    }
}

/**
 * Music in vocals: the music left in the vocal moves into the instrumental file, and the vocal
 * stays where it is. Four buttons and a line that says which step is in force.
 */
@Composable
private fun MusicInVocalsControl(
    maskAvailable: Boolean,
    maskNote: String,
    maskLevel: Int,
    isMaskBusy: Boolean,
    isProcessing: Boolean,
    onMaskLess: () -> Unit,
    onMaskMore: () -> Unit,
    onMaskPreview: () -> Unit,
    onMaskUse: () -> Unit
) {
    val view = LocalView.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Music in vocals",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .semantics { heading() }
                .testTag("txt_music_in_vocals")
        )
        Text(
            text = "Moves the music left in the vocal into the instrumental file.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (!maskAvailable) {
            Text(
                text = maskNote.ifBlank {
                    "Music in vocals needs a separation made with the small model in this session."
                },
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("txt_music_in_vocals_note")
            )
            return@Column
        }
        // A note with the control still on screen means the mask is there but limited.
        if (maskNote.isNotBlank()) {
            Text(
                text = maskNote,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("txt_music_in_vocals_note")
            )
        }
        Text(
            text = MaskSteps.label(maskLevel),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.testTag("txt_music_in_vocals_level")
        )
        val busy = isMaskBusy || isProcessing
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = {
                    AccessibilityHelper.announceAction(view, message = "Less music in vocals")
                    onMaskLess()
                },
                enabled = !busy && maskLevel < MaskSteps.MAX_LESS,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_music_in_vocals_less")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Less music in vocals"
                    }
            ) {
                Text("Less music in vocals")
            }
            OutlinedButton(
                onClick = {
                    AccessibilityHelper.announceAction(view, message = "More music in vocals")
                    onMaskMore()
                },
                enabled = !busy && maskLevel > -MaskSteps.MAX_MORE,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_music_in_vocals_more")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "More music in vocals"
                    }
            ) {
                Text("More music in vocals")
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    AccessibilityHelper.announceAction(view, message = "Previewing music in vocals")
                    onMaskPreview()
                },
                enabled = !busy,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_music_in_vocals_preview")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Preview this setting, the vocal plays from memory"
                    }
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Preview")
            }
            Button(
                onClick = {
                    AccessibilityHelper.announceAction(view, message = "Using this music in vocals setting")
                    onMaskUse()
                },
                enabled = !busy && maskNote.isBlank(),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_music_in_vocals_use")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Use this setting, rewrites both stem files"
                    }
            ) {
                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Use this")
            }
        }
    }
}

