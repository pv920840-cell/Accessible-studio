package com.example.ui.components

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.VolumeMute
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.accessibility.AccessibilityHelper
import com.example.accessibility.accessibleChipSemantics
import com.example.audio.CuePoint
import com.example.audio.StudioFxSettings
import com.example.ui.theme.LocalHighContrast

/**
 * Accessible Studio Edit & Selection Suite:
 * Cut, Copy, Paste, Paste at End, Mute Selection, Delete Selection, Crop Selection, and Maximize Volume.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioEditSection(
    hasSelection: Boolean,
    clipboardSeconds: Float?,
    canUndo: Boolean = false,
    canRedo: Boolean = false,
    onUndo: (() -> Unit)? = null,
    onRedo: (() -> Unit)? = null,
    onSelectAll: (() -> Unit)? = null,
    onNormalize: () -> Unit,
    onCut: () -> Unit,
    onCopy: () -> Unit,
    onPasteAtCursor: () -> Unit,
    onPasteAtEnd: () -> Unit,
    onMixPaste: () -> Unit,
    onFadeIn: () -> Unit,
    onFadeOut: () -> Unit,
    onOpenGainDialog: () -> Unit,
    onOpenStatsDialog: () -> Unit,
    onRemoveDcOffset: () -> Unit,
    onHighPassFilter: (() -> Unit)? = null,
    onLowPassFilter: (() -> Unit)? = null,
    onReverseTrack: (() -> Unit)? = null,
    onNormalizeRms: (() -> Unit)? = null,
    onBandPassFilter: (() -> Unit)? = null,
    onHumRemoval: (() -> Unit)? = null,
    onMechanize: (() -> Unit)? = null,
    onExpander: (() -> Unit)? = null,
    onMuteSelection: () -> Unit,
    onDeleteSelection: () -> Unit,
    onCropSelection: () -> Unit,
    onOpenSilenceDialog: () -> Unit,
    onOpenToneGeneratorDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isHighContrast = LocalHighContrast.current
    val view = LocalView.current

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("studio_edit_section_card"),
        colors = CardDefaults.cardColors(
            containerColor = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            if (isHighContrast) 2.dp else 1.dp,
            if (isHighContrast) Color(0xFFFFD600) else MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = if (isHighContrast) Color(0xFFFFD600) else MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = "ACCESSIBLE STUDIO EDIT & TOOLS",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isHighContrast) Color.White else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Cut, Copy, Paste, Mute, Crop, Undo, Redo & Filters",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Clipboard Status Pill
                val clipText = if (clipboardSeconds != null && clipboardSeconds > 0) {
                    "Clipboard: %.2fs".format(clipboardSeconds)
                } else {
                    "Clip: Empty"
                }
                Box(
                    modifier = Modifier
                        .background(
                            if (clipboardSeconds != null) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            RoundedCornerShape(8.dp)
                        )
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .semantics { contentDescription = "Studio clipboard status: $clipText" }
                ) {
                    Text(
                        clipText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (clipboardSeconds != null) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // UNDO, REDO & SELECT ALL ROW (Primary Editing Controls)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Undo
                Button(
                    onClick = {
                        AccessibilityHelper.announceAction(view, "Undo")
                        onUndo?.invoke()
                    },
                    enabled = canUndo,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.onSecondaryContainer
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("btn_studio_undo")
                        .semantics {
                            role = Role.Button
                            contentDescription = if (canUndo) "Undo last edit action" else "Undo unavailable"
                        }
                ) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Undo", fontWeight = FontWeight.Bold)
                }

                // Redo
                Button(
                    onClick = {
                        AccessibilityHelper.announceAction(view, "Redo")
                        onRedo?.invoke()
                    },
                    enabled = canRedo,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.onSecondaryContainer
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("btn_studio_redo")
                        .semantics {
                            role = Role.Button
                            contentDescription = if (canRedo) "Redo last undone action" else "Redo unavailable"
                        }
                ) {
                    Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Redo", fontWeight = FontWeight.Bold)
                }

                // Select All
                OutlinedButton(
                    onClick = {
                        AccessibilityHelper.announceAction(view, "Selected entire audio track")
                        onSelectAll?.invoke()
                    },
                    modifier = Modifier
                        .weight(1.2f)
                        .height(44.dp)
                        .testTag("btn_studio_select_all")
                        .semantics {
                            role = Role.Button
                            contentDescription = "Select entire audio track between 0 and end"
                        }
                ) {
                    Icon(Icons.Default.SelectAll, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Select All", fontWeight = FontWeight.Bold)
                }
            }

            // MAXIMIZE / NORMALIZE (-0.1 dB)
            Button(
                onClick = {
                    AccessibilityHelper.announceAction(view, "Maximizing peak volume")
                    onNormalize()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isHighContrast) Color(0xFFFFD600) else MaterialTheme.colorScheme.primary,
                    contentColor = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("btn_studio_maximize")
                    .semantics {
                        role = Role.Button
                        contentDescription = "Studio Maximize Volume. Normalizes peak audio amplitude to minus zero point one decibels"
                    }
            ) {
                Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Maximize Volume (Normalize -0.1 dB)", fontWeight = FontWeight.Bold)
            }

            // CLIPBOARD & SELECTION EDIT ACTIONS
            Text(
                "Selection Operations (Between Trim Markers):",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Cut
                OutlinedButton(
                    onClick = {
                        AccessibilityHelper.announceAction(view, "Cut selected audio")
                        onCut()
                    },
                    enabled = hasSelection,
                    modifier = Modifier
                        .testTag("btn_studio_cut")
                        .semantics {
                            role = Role.Button
                            contentDescription = "Cut selected audio to clipboard and delete from track"
                        }
                ) {
                    Icon(Icons.Default.ContentCut, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Cut")
                }

                // Copy
                OutlinedButton(
                    onClick = {
                        AccessibilityHelper.announceAction(view, "Copied selected audio to clipboard")
                        onCopy()
                    },
                    enabled = hasSelection,
                    modifier = Modifier
                        .testTag("btn_studio_copy")
                        .semantics {
                            role = Role.Button
                            contentDescription = "Copy selected audio range to clipboard"
                        }
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Copy")
                }

                // Paste at Cursor
                OutlinedButton(
                    onClick = {
                        AccessibilityHelper.announceAction(view, "Paste at cursor")
                        onPasteAtCursor()
                    },
                    enabled = clipboardSeconds != null,
                    modifier = Modifier
                        .testTag("btn_studio_paste_cursor")
                        .semantics {
                            role = Role.Button
                            contentDescription = "Paste clipboard audio at current playhead position"
                        }
                ) {
                    Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Paste at Cursor")
                }

                // Paste at End
                OutlinedButton(
                    onClick = {
                        AccessibilityHelper.announceAction(view, "Paste at end")
                        onPasteAtEnd()
                    },
                    enabled = clipboardSeconds != null,
                    modifier = Modifier
                        .testTag("btn_studio_paste_end")
                        .semantics {
                            role = Role.Button
                            contentDescription = "Paste clipboard audio at the end of track"
                        }
                ) {
                    Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Paste at End")
                }

                // Mix Paste (Overdub)
                OutlinedButton(
                    onClick = {
                        AccessibilityHelper.announceAction(view, "Mix paste at cursor")
                        onMixPaste()
                    },
                    enabled = clipboardSeconds != null,
                    modifier = Modifier
                        .testTag("btn_studio_mix_paste")
                        .semantics {
                            role = Role.Button
                            contentDescription = "Mix Paste. Blends clipboard audio over existing audio at cursor"
                        }
                ) {
                    Icon(Icons.Default.Layers, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Mix Paste")
                }

                // Fade In
                OutlinedButton(
                    onClick = {
                        AccessibilityHelper.announceAction(view, "Applying fade in")
                        onFadeIn()
                    },
                    enabled = hasSelection,
                    modifier = Modifier
                        .testTag("btn_studio_fade_in")
                        .semantics {
                            role = Role.Button
                            contentDescription = "Fade In selection. Smooth linear ramp from silence to full volume"
                        }
                ) {
                    Icon(Icons.Default.TrendingUp, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Fade In")
                }

                // Fade Out
                OutlinedButton(
                    onClick = {
                        AccessibilityHelper.announceAction(view, "Applying fade out")
                        onFadeOut()
                    },
                    enabled = hasSelection,
                    modifier = Modifier
                        .testTag("btn_studio_fade_out")
                        .semantics {
                            role = Role.Button
                            contentDescription = "Fade Out selection. Smooth linear ramp down to silence"
                        }
                ) {
                    Icon(Icons.Default.TrendingDown, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Fade Out")
                }

                // Change Gain / Volume dB
                OutlinedButton(
                    onClick = {
                        AccessibilityHelper.announceAction(view, "Adjust Gain dialog")
                        onOpenGainDialog()
                    },
                    modifier = Modifier
                        .testTag("btn_studio_change_gain")
                        .semantics {
                            role = Role.Button
                            contentDescription = "Adjust Gain in decibels across selection or entire track"
                        }
                ) {
                    Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Gain (+/- dB)")
                }

                // Mute Selection
                OutlinedButton(
                    onClick = {
                        AccessibilityHelper.announceAction(view, "Muting selection")
                        onMuteSelection()
                    },
                    enabled = hasSelection,
                    modifier = Modifier
                        .testTag("btn_studio_mute_selection")
                        .semantics {
                            role = Role.Button
                            contentDescription = "Mute selection. Silences the selected section while keeping timing"
                        }
                ) {
                    Icon(Icons.AutoMirrored.Filled.VolumeMute, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Mute Selection")
                }

                // Delete Selection
                OutlinedButton(
                    onClick = {
                        AccessibilityHelper.announceAction(view, "Deleting selection")
                        onDeleteSelection()
                    },
                    enabled = hasSelection,
                    modifier = Modifier
                        .testTag("btn_studio_delete_selection")
                        .semantics {
                            role = Role.Button
                            contentDescription = "Delete selected audio segment and close gap"
                        }
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Delete")
                }

                // Crop Selection
                OutlinedButton(
                    onClick = {
                        AccessibilityHelper.announceAction(view, "Cropping to selection")
                        onCropSelection()
                    },
                    enabled = hasSelection,
                    modifier = Modifier
                        .testTag("btn_studio_crop_selection")
                        .semantics {
                            role = Role.Button
                            contentDescription = "Crop to selection. Discards everything outside the trim markers"
                        }
                ) {
                    Icon(Icons.Default.Crop, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Crop Selection")
                }

                // Audio Statistics Inspection
                OutlinedButton(
                    onClick = {
                        AccessibilityHelper.announceAction(view, "Audio Statistics dialog")
                        onOpenStatsDialog()
                    },
                    modifier = Modifier
                        .testTag("btn_studio_audio_stats")
                        .semantics {
                            role = Role.Button
                            contentDescription = "Inspect Audio Statistics: Peak dBFS, RMS Level, Duration, Clipping"
                        }
                ) {
                    Icon(Icons.Default.Analytics, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Stats / Level")
                }

                // Remove DC Offset
                OutlinedButton(
                    onClick = {
                        AccessibilityHelper.announceAction(view, "Removing DC offset")
                        onRemoveDcOffset()
                    },
                    modifier = Modifier
                        .testTag("btn_studio_remove_dc_offset")
                        .semantics {
                            role = Role.Button
                            contentDescription = "Remove DC Offset. Re-centers electrical waveform to zero"
                        }
                ) {
                    Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Remove DC")
                }

                // High-Pass Filter (300 Hz)
                if (onHighPassFilter != null) {
                    OutlinedButton(
                        onClick = {
                            AccessibilityHelper.announceAction(view, "Applying High-Pass filter")
                            onHighPassFilter()
                        },
                        modifier = Modifier
                            .testTag("btn_studio_high_pass")
                            .semantics {
                                role = Role.Button
                                contentDescription = "Apply High-Pass filter to cut low rumble below 300 Hertz"
                            }
                    ) {
                        Icon(Icons.Default.Waves, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("High-Pass")
                    }
                }

                // Low-Pass Filter (3000 Hz)
                if (onLowPassFilter != null) {
                    OutlinedButton(
                        onClick = {
                            AccessibilityHelper.announceAction(view, "Applying Low-Pass filter")
                            onLowPassFilter()
                        },
                        modifier = Modifier
                            .testTag("btn_studio_low_pass")
                            .semantics {
                                role = Role.Button
                                contentDescription = "Apply Low-Pass filter to soften harsh treble above 3000 Hertz"
                            }
                    ) {
                        Icon(Icons.Default.Waves, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Low-Pass")
                    }
                }

                // Reverse Audio
                if (onReverseTrack != null) {
                    OutlinedButton(
                        onClick = {
                            AccessibilityHelper.announceAction(view, "Reversing audio track")
                            onReverseTrack()
                        },
                        modifier = Modifier
                            .testTag("btn_studio_reverse_track")
                            .semantics {
                                role = Role.Button
                                contentDescription = "Reverse audio track backward"
                            }
                    ) {
                        Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Reverse")
                    }
                }

                // RMS Normalization
                if (onNormalizeRms != null) {
                    OutlinedButton(
                        onClick = {
                            AccessibilityHelper.announceAction(view, "Applying RMS normalization")
                            onNormalizeRms()
                        },
                        modifier = Modifier
                            .testTag("btn_studio_rms_norm")
                            .semantics {
                                role = Role.Button
                                contentDescription = "RMS Normalization: scale loudness to -16 dBFS"
                            }
                    ) {
                        Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("RMS Norm")
                    }
                }

                // Band-Pass Filter (Voice Band: 300 - 3400 Hz)
                if (onBandPassFilter != null) {
                    OutlinedButton(
                        onClick = {
                            AccessibilityHelper.announceAction(view, "Applying Band-Pass filter")
                            onBandPassFilter()
                        },
                        modifier = Modifier
                            .testTag("btn_studio_band_pass")
                            .semantics {
                                role = Role.Button
                                contentDescription = "Apply Band-Pass voice clarity filter (300 to 3400 Hertz)"
                            }
                    ) {
                        Icon(Icons.Default.Waves, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Band-Pass")
                    }
                }

                // Mains Hum Removal (60 Hz Notch)
                if (onHumRemoval != null) {
                    OutlinedButton(
                        onClick = {
                            AccessibilityHelper.announceAction(view, "Removing 60 Hertz mains hum")
                            onHumRemoval()
                        },
                        modifier = Modifier
                            .testTag("btn_studio_de_hum")
                            .semantics {
                                role = Role.Button
                                contentDescription = "Remove 60 Hertz electrical ground loop mains hum and harmonics"
                            }
                    ) {
                        Icon(Icons.Default.Waves, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("De-Hum")
                    }
                }

                // Mechanize / Ring Modulation
                if (onMechanize != null) {
                    OutlinedButton(
                        onClick = {
                            AccessibilityHelper.announceAction(view, "Applying Mechanize effect")
                            onMechanize()
                        },
                        modifier = Modifier
                            .testTag("btn_studio_mechanize")
                            .semantics {
                                role = Role.Button
                                contentDescription = "Apply Mechanize ring modulation for metallic robot timbre"
                            }
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Mechanize")
                    }
                }

                // Dynamic Expander
                if (onExpander != null) {
                    OutlinedButton(
                        onClick = {
                            AccessibilityHelper.announceAction(view, "Applying Dynamic Expander")
                            onExpander()
                        },
                        modifier = Modifier
                            .testTag("btn_studio_expander")
                            .semantics {
                                role = Role.Button
                                contentDescription = "Apply Dynamic Expander for enhanced acoustic dynamic range"
                            }
                    ) {
                        Icon(Icons.Default.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Expander")
                    }
                }
            }

            // SYNTHESIS & GENERATION TOOLS
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenSilenceDialog,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("btn_studio_insert_silence")
                        .semantics { contentDescription = "Insert digital silence at current playhead" }
                ) {
                    Icon(Icons.AutoMirrored.Filled.VolumeMute, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Insert Silence", fontSize = 12.sp)
                }

                OutlinedButton(
                    onClick = onOpenToneGeneratorDialog,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("btn_studio_generate_tone")
                        .semantics { contentDescription = "Synthesize tone or noise with studio generator" }
                ) {
                    Icon(Icons.Default.Waves, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Tone / Noise", fontSize = 12.sp)
                }
            }
        }
    }
}

/**
 * Accessible Studio Cue Points & Markers Manager
 */
@Composable
fun StudioCuePointsSection(
    cuePoints: List<CuePoint>,
    currentMs: Long,
    onDropCue: () -> Unit,
    onJumpPrevCue: () -> Unit,
    onJumpNextCue: () -> Unit,
    onSeekToCue: (CuePoint) -> Unit,
    onDeleteCue: (CuePoint) -> Unit,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = false,
    onTogglePlayPause: (() -> Unit)? = null
) {
    val isHighContrast = LocalHighContrast.current
    val view = LocalView.current

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("studio_cue_points_card"),
        colors = CardDefaults.cardColors(
            containerColor = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(if (isHighContrast) 2.dp else 1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Bookmark, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                    Column {
                        Text(
                            text = "ACCESSIBLE STUDIO CUE POINTS",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isHighContrast) Color.White else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "At ${AccessibilityHelper.formatTimeVisual(currentMs)} • ${cuePoints.size} cue markers",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(Modifier.width(8.dp))

                // Drop Cue Button
                Button(
                    onClick = {
                        AccessibilityHelper.announceAction(view, "Dropped cue marker")
                        onDropCue()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.onSecondaryContainer
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_studio_drop_cue")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Drop cue marker at current position: ${AccessibilityHelper.formatTimeSpoken(currentMs)}"
                        }
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Drop Cue", fontWeight = FontWeight.Bold)
                }
            }

            if (onTogglePlayPause != null) {
                Button(
                    onClick = { onTogglePlayPause() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isPlaying) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                        contentColor = if (isPlaying) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_studio_cue_play_pause")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            stateDescription = if (isPlaying) "Playing" else "Paused"
                            contentDescription = if (isPlaying) {
                                "Pause audio at ${AccessibilityHelper.formatTimeSpoken(currentMs)} to drop cue"
                            } else {
                                "Play audio from ${AccessibilityHelper.formatTimeSpoken(currentMs)} to find cue position"
                            }
                        }
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isPlaying) "Pause" else "Play",
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Fast Jump Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        AccessibilityHelper.announceAction(view, "Previous cue marker")
                        onJumpPrevCue()
                    },
                    enabled = cuePoints.isNotEmpty(),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_jump_prev_cue")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Jump to previous cue marker"
                        }
                ) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Prev Cue")
                }

                OutlinedButton(
                    onClick = {
                        AccessibilityHelper.announceAction(view, "Next cue marker")
                        onJumpNextCue()
                    },
                    enabled = cuePoints.isNotEmpty(),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_jump_next_cue")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Jump to next cue marker"
                        }
                ) {
                    Text("Next Cue")
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.Default.SkipNext, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }

            // Cue list
            if (cuePoints.isEmpty()) {
                Text(
                    "No cue markers yet. Press 'Drop Cue' while listening to mark important beats, verses, or edit points.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    cuePoints.forEachIndexed { idx, cue ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    if (isHighContrast) Color(0xFF1E1E1E) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    RoundedCornerShape(8.dp)
                                )
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("cue_item_${cue.id}")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .background(MaterialTheme.colorScheme.primary, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        "${idx + 1}",
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Column {
                                    Text(cue.name, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                    Text(
                                        AccessibilityHelper.formatTimeMMSS(cue.positionMs),
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Button(
                                    onClick = {
                                        AccessibilityHelper.announceAction(view, "Jumped to ${cue.name}")
                                        onSeekToCue(cue)
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .semantics {
                                            role = Role.Button
                                            contentDescription = "Jump playhead to ${cue.name} at ${AccessibilityHelper.formatTimeSpoken(cue.positionMs)}"
                                        }
                                ) {
                                    Text("Seek", fontSize = 12.sp)
                                }

                                IconButton(
                                    onClick = {
                                        AccessibilityHelper.announceAction(view, "Deleted ${cue.name}")
                                        onDeleteCue(cue)
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .semantics {
                                            role = Role.Button
                                            contentDescription = "Delete ${cue.name}"
                                        }
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Accessible Studio Pro FX Rack (Flanger, Chorus, Distortion, Compressor/Limiter, 7-Band Graphic EQ, Pitch Shift)
 */
@Composable
fun StudioFxRackSection(
    settings: StudioFxSettings,
    onSettingsChanged: (StudioFxSettings) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        CompressorEffectCard(settings = settings, onSettingsChanged = onSettingsChanged)
        PeakLimiterEffectCard(settings = settings, onSettingsChanged = onSettingsChanged)
        FlangerEffectCard(settings = settings, onSettingsChanged = onSettingsChanged)
        ChorusEffectCard(settings = settings, onSettingsChanged = onSettingsChanged)
        DistortionEffectCard(settings = settings, onSettingsChanged = onSettingsChanged)
        Eq7BandEffectCard(settings = settings, onSettingsChanged = onSettingsChanged)
        PitchPolarityEffectCard(settings = settings, onSettingsChanged = onSettingsChanged)
    }
}

/**
 * Accessible Studio Insert Silence Dialog
 */
@Composable
fun StudioInsertSilenceDialog(
    currentPositionMs: Long,
    onDismiss: () -> Unit,
    onConfirmInsert: (seconds: Int) -> Unit
) {
    val view = LocalView.current
    var selectedSeconds by remember { mutableIntStateOf(2) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Insert Digital Silence", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Insert digital silence at current playhead: ${AccessibilityHelper.formatTimeMMSS(currentPositionMs)}.",
                    style = MaterialTheme.typography.bodyMedium
                )

                Text("Silence Duration:", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    listOf(1, 2, 3, 5, 10).forEach { sec ->
                        val isSecSelected = selectedSeconds == sec
                        FilterChip(
                            selected = isSecSelected,
                            onClick = {
                                selectedSeconds = sec
                                AccessibilityHelper.announceSelection(view, "Silence duration", "$sec seconds")
                            },
                            label = { Text("${sec}s") },
                            modifier = Modifier.accessibleChipSemantics("$sec seconds silence", isSecSelected)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    AccessibilityHelper.announceAction(view, "Inserting $selectedSeconds seconds silence")
                    onConfirmInsert(selectedSeconds)
                },
                modifier = Modifier
                    .testTag("btn_confirm_insert_silence")
                    .semantics {
                        role = Role.Button
                        contentDescription = "Insert $selectedSeconds seconds silence"
                    }
            ) {
                Text("Insert ${selectedSeconds}s Silence")
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    AccessibilityHelper.announceAction(view, "Cancelled insert silence")
                    onDismiss()
                },
                modifier = Modifier.semantics {
                    role = Role.Button
                    contentDescription = "Cancel insert silence"
                }
            ) {
                Text("Cancel")
            }
        }
    )
}

/**
 * Accessible Studio Tone & Noise Generator Dialog
 */
@Composable
fun StudioToneGeneratorDialog(
    onDismiss: () -> Unit,
    onConfirmGenerate: (type: String, frequencyHz: Float, durationSec: Int) -> Unit
) {
    val view = LocalView.current
    var toneType by remember { mutableStateOf("Sine") }
    var frequencyHz by remember { mutableFloatStateOf(440f) }
    var durationSec by remember { mutableIntStateOf(5) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Synthesize Tone / Noise", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Waveform Type:", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Sine", "Square", "Noise").forEach { type ->
                        val isTypeSelected = toneType == type
                        FilterChip(
                            selected = isTypeSelected,
                            onClick = {
                                toneType = type
                                AccessibilityHelper.announceSelection(view, "Waveform type", type)
                            },
                            label = { Text(type) },
                            modifier = Modifier.accessibleChipSemantics("$type waveform", isTypeSelected)
                        )
                    }
                }

                if (toneType != "Noise") {
                    AccessibleEffectSlider(
                        title = "Frequency",
                        value = frequencyHz,
                        onValueChange = { frequencyHz = it },
                        valueRange = 100f..2000f,
                        step = 20f,
                        displayValue = "%.0f Hz".format(frequencyHz),
                        spokenDescription = "%.0f Hertz frequency".format(frequencyHz),
                        testTag = "slider_tone_freq"
                    )

                    // Quick Frequency Presets
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(220f, 440f, 880f, 1000f).forEach { freq ->
                            OutlinedButton(
                                onClick = {
                                    frequencyHz = freq
                                    AccessibilityHelper.announceSelection(view, "Frequency", "${freq.toInt()} Hertz")
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .semantics {
                                        role = Role.Button
                                        contentDescription = "Set frequency to ${freq.toInt()} Hertz"
                                    }
                            ) {
                                Text("%.0fHz".format(freq), fontSize = 11.sp)
                            }
                        }
                    }
                }

                AccessibleEffectSlider(
                    title = "Duration",
                    value = durationSec.toFloat(),
                    onValueChange = { durationSec = it.toInt() },
                    valueRange = 1f..15f,
                    step = 1f,
                    displayValue = "${durationSec}s",
                    spokenDescription = "$durationSec seconds duration",
                    testTag = "slider_tone_duration"
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    AccessibilityHelper.announceAction(view, "Synthesizing $toneType tone for $durationSec seconds")
                    onConfirmGenerate(toneType, frequencyHz, durationSec)
                },
                modifier = Modifier
                    .testTag("btn_confirm_generate_tone")
                    .semantics {
                        role = Role.Button
                        contentDescription = "Synthesize $toneType"
                    }
            ) {
                Text("Synthesize $toneType")
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    AccessibilityHelper.announceAction(view, "Cancelled tone synthesis")
                    onDismiss()
                },
                modifier = Modifier.semantics {
                    role = Role.Button
                    contentDescription = "Cancel tone synthesis"
                }
            ) {
                Text("Cancel")
            }
        }
    )
}

/**
 * Accessible Studio Blank Project Dialog:
 * Allows user to create an empty audio workspace with clean digital silence canvas.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioBlankProjectDialog(
    onDismiss: () -> Unit,
    onConfirmCreate: (durationSec: Int) -> Unit
) {
    val view = LocalView.current
    var selectedSeconds by remember { mutableIntStateOf(10) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Create Blank Project", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Opens a new blank audio project tab while keeping your existing files open. Choose 0s (Empty) to paste right away, or pick a silent canvas length.",
                    style = MaterialTheme.typography.bodyMedium
                )

                Text("Canvas Duration:", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    listOf(0, 5, 10, 30, 60, 120).forEach { sec ->
                        val labelText = when {
                            sec == 0 -> "0s (Empty)"
                            sec >= 60 -> "${sec / 60}m"
                            else -> "${sec}s"
                        }
                        val isDurSelected = selectedSeconds == sec
                        FilterChip(
                            selected = isDurSelected,
                            onClick = {
                                selectedSeconds = sec
                                AccessibilityHelper.announceSelection(view, "Blank canvas duration", labelText)
                            },
                            label = { Text(labelText) },
                            modifier = Modifier
                                .testTag("chip_blank_duration_${sec}s")
                                .accessibleChipSemantics("Canvas duration $labelText", isDurSelected)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    AccessibilityHelper.announceAction(view, "Creating blank project")
                    onConfirmCreate(selectedSeconds)
                },
                modifier = Modifier
                    .testTag("btn_confirm_blank_project")
                    .semantics {
                        role = Role.Button
                        contentDescription = if (selectedSeconds == 0) "Create Empty 0 seconds blank project" else "Create Blank $selectedSeconds seconds project"
                    }
            ) {
                Text(if (selectedSeconds == 0) "Create Empty (0s)" else "Create Blank (${selectedSeconds}s)")
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    AccessibilityHelper.announceAction(view, "Cancelled blank project")
                    onDismiss()
                },
                modifier = Modifier.semantics {
                    role = Role.Button
                    contentDescription = "Cancel blank project"
                }
            ) {
                Text("Cancel")
            }
        }
    )
}

/**
 * Accessible Studio Change Gain / Volume Dialog (+/- dB)
 */
@Composable
fun StudioGainDialog(
    onDismiss: () -> Unit,
    onConfirmGain: (gainDb: Float) -> Unit
) {
    val view = LocalView.current
    var gainDb by remember { mutableFloatStateOf(3.0f) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Adjust Gain / Volume", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Amplify or attenuate audio volume by precise decibels. Applied to selection if active, or whole track.",
                    style = MaterialTheme.typography.bodyMedium
                )

                AccessibleEffectSlider(
                    title = "Gain",
                    value = gainDb,
                    onValueChange = { gainDb = it },
                    valueRange = -24f..24f,
                    step = 1f,
                    displayValue = "%+.1f dB".format(gainDb),
                    spokenDescription = "%+.1f decibels gain".format(gainDb),
                    testTag = "slider_adjust_gain_db"
                )

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(-6f, -3f, 0f, 3f, 6f, 12f).forEach { g ->
                        OutlinedButton(
                            onClick = {
                                gainDb = g
                                AccessibilityHelper.announceSelection(view, "Gain", "%+.0f decibels".format(g))
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .semantics {
                                    role = Role.Button
                                    contentDescription = "Set gain to %+.0f decibels".format(g)
                                }
                        ) {
                            Text("%+.0fdB".format(g), fontSize = 11.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    AccessibilityHelper.announceAction(view, "Applying %+.1f decibels gain".format(gainDb))
                    onConfirmGain(gainDb)
                },
                modifier = Modifier
                    .testTag("btn_confirm_gain_adjust")
                    .semantics {
                        role = Role.Button
                        contentDescription = "Apply %+.1f decibels gain".format(gainDb)
                    }
            ) {
                Text("Apply %+.1f dB".format(gainDb))
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    AccessibilityHelper.announceAction(view, "Cancelled gain adjust")
                    onDismiss()
                },
                modifier = Modifier.semantics {
                    role = Role.Button
                    contentDescription = "Cancel gain adjust"
                }
            ) {
                Text("Cancel")
            }
        }
    )
}

/**
 * Accessible Studio Audio Statistics & Level Inspection Dialog
 */
@Composable
fun StudioAudioStatsDialog(
    stats: com.example.audio.StudioAudioProcessor.AudioStats,
    onDismiss: () -> Unit
) {
    val view = LocalView.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Audio Statistics & Level", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Detailed waveform inspection metrics for TalkBack and mastering:", style = MaterialTheme.typography.bodySmall)

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Peak Level: %.1f dBFS (%d / 32767)".format(stats.peakDb, stats.peakValue), fontWeight = FontWeight.Bold)
                        Text("RMS Power: %.1f dBFS".format(stats.rmsDb), fontWeight = FontWeight.SemiBold)
                        Text("Total Duration: %.2f seconds (%d samples)".format(stats.durationSeconds, stats.sampleCount))
                        Text("Sample Rate: 44,100 Hz (16-bit Mono)")
                        Text(
                            text = if (stats.isClipped) "WARNING: Peak Clipped (> 0 dBFS)" else "Headroom: Safe (No Clipping)",
                            color = if (stats.isClipped) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    AccessibilityHelper.announceAction(view, "Closed Audio Statistics")
                    onDismiss()
                },
                modifier = Modifier.semantics {
                    role = Role.Button
                    contentDescription = "Done, close Audio Statistics"
                }
            ) {
                Text("Done")
            }
        }
    )
}

/**
 * Accessible Studio Audio File Properties Dialog (Sample Rate, Channels, Length, Format, Bit Depth)
 */
@Composable
fun StudioAudioPropertiesDialog(
    fileName: String,
    durationMs: Long,
    sampleRate: Int = 44100,
    channels: String = "Mono (1 Channel)",
    format: String = "WAV PCM 16-bit",
    fileSizeBytes: Long = 0L,
    onDismiss: () -> Unit
) {
    val view = LocalView.current
    val isHighContrast = LocalHighContrast.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Audio File Properties", fontWeight = FontWeight.Black)
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Technical details and audio specifications:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("• File Name: $fileName", fontWeight = FontWeight.Bold)
                        Text("• Duration: ${AccessibilityHelper.formatTimeVisual(durationMs)} (${"%.2f".format(durationMs / 1000f)} seconds)")
                        Text("• Sample Rate: $sampleRate Hz")
                        Text("• Channels: $channels")
                        Text("• Bit Depth: 16-bit Signed Integer")
                        Text("• Format: $format")
                        if (fileSizeBytes > 0) {
                            val kb = fileSizeBytes / 1024
                            Text("• File Size: $kb KB ($fileSizeBytes bytes)")
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    AccessibilityHelper.announceAction(view, "Closed Audio File Properties")
                    onDismiss()
                },
                modifier = Modifier
                    .testTag("btn_close_audio_properties")
                    .semantics {
                        role = Role.Button
                        contentDescription = "Close Audio File Properties"
                    }
            ) {
                Text("Close")
            }
        }
    )
}


