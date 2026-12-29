package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.accessibility.AccessibilityHelper
import com.example.audio.EqPreset
import com.example.ui.theme.LocalHighContrast
import kotlin.math.abs

data class PanelPresetOption<T>(
    val id: String,
    val label: String,
    val summary: String,
    val values: T
)

data class PresetLabelResolution(
    val label: String,
    val isCustom: Boolean,
    val matchedPresetId: String?
)

object EffectPresetResolver {

    fun approxEqual(a: Float, b: Float, eps: Float = 0.02f): Boolean = abs(a - b) <= eps

    fun <T> resolveLabel(
        current: T,
        lastChosenPresetId: String?,
        presets: List<PanelPresetOption<T>>,
        defaultOption: PanelPresetOption<T>,
        equals: (T, T) -> Boolean
    ): PresetLabelResolution {
        if (lastChosenPresetId != null && lastChosenPresetId != defaultOption.id) {
            val chosen = presets.find { it.id == lastChosenPresetId }
            if (chosen != null) {
                return if (equals(current, chosen.values)) {
                    PresetLabelResolution(label = chosen.label, isCustom = false, matchedPresetId = chosen.id)
                } else {
                    PresetLabelResolution(
                        label = "${chosen.label}, edited",
                        isCustom = true,
                        matchedPresetId = null
                    )
                }
            }
        }

        if (equals(current, defaultOption.values)) {
            return PresetLabelResolution(label = defaultOption.label, isCustom = false, matchedPresetId = defaultOption.id)
        }

        val matchingFactory = presets.firstOrNull { equals(current, it.values) }
        if (matchingFactory != null) {
            return PresetLabelResolution(
                label = matchingFactory.label,
                isCustom = false,
                matchedPresetId = matchingFactory.id
            )
        }

        return PresetLabelResolution(label = "Your settings", isCustom = true, matchedPresetId = null)
    }
}

@Composable
fun <T> EffectPresetDropdown(
    effectId: String,
    effectTitle: String,
    currentValues: T,
    presets: List<PanelPresetOption<T>>,
    defaultOption: PanelPresetOption<T>,
    valuesEqual: (T, T) -> Boolean,
    onApplyPreset: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    val isHighContrast = LocalHighContrast.current
    val view = LocalView.current
    var expanded by remember { mutableStateOf(false) }
    var lastChosenPresetId by remember { mutableStateOf<String?>(null) }
    // What the panel held before a preset was applied, so his own settings can be brought back.
    var valuesBeforePreset by remember { mutableStateOf<T?>(null) }

    val resolution = EffectPresetResolver.resolveLabel(
        current = currentValues,
        lastChosenPresetId = lastChosenPresetId,
        presets = presets,
        defaultOption = defaultOption,
        equals = valuesEqual
    )

    Box(modifier = modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = {
                expanded = true
                AccessibilityHelper.announceAction(view, message = "$effectTitle presets menu. Now: ${resolution.label}")
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("dropdown_preset_$effectId")
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    contentDescription = "$effectTitle Presets menu. Now: ${resolution.label}. Tap to choose a preset or reset."
                },
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = when {
                    isHighContrast -> Color(0xFF1F1F1F)
                    resolution.isCustom -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                    else -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                }
            ),
            border = BorderStroke(
                if (isHighContrast) 1.5.dp else 1.dp,
                when {
                    isHighContrast -> MaterialTheme.colorScheme.secondary
                    resolution.isCustom -> MaterialTheme.colorScheme.secondary
                    else -> MaterialTheme.colorScheme.primary
                }
            )
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Tune,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = if (resolution.isCustom) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = "Presets",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = resolution.label,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = if (isHighContrast) Color.White else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Icon(
                    Icons.Default.ArrowDropDown,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier
                .width(290.dp)
                .heightIn(max = 380.dp)
                .testTag("menu_preset_$effectId")
        ) {
            // The state the button names, said in the same words, so the name and the list agree.
            Text(
                text = "Now: ${resolution.label}",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .semantics { contentDescription = "Now: ${resolution.label}. This line is not a choice." }
            )
            presets.forEach { preset ->
                val isSelected = resolution.matchedPresetId == preset.id
                DropdownMenuItem(
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = preset.label,
                                fontWeight = if (isSelected) FontWeight.Black else FontWeight.SemiBold,
                                fontSize = 13.sp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = preset.summary,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    trailingIcon = if (isSelected) {
                        { Icon(Icons.Default.Check, contentDescription = "Selected", modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary) }
                    } else null,
                    onClick = {
                        if (valuesBeforePreset == null) valuesBeforePreset = currentValues
                        lastChosenPresetId = preset.id
                        onApplyPreset(preset.values)
                        expanded = false
                        AccessibilityHelper.announceSelection(view, "$effectTitle preset", preset.label)
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("preset_${effectId}_${preset.id}")
                        .semantics(mergeDescendants = true) {
                            contentDescription = "${preset.label}. ${preset.summary}. ${if (isSelected) "Selected" else "Double tap to apply"}"
                        }
                )
            }

            val own = valuesBeforePreset
            if (own != null && !valuesEqual(currentValues, own)) {
                DropdownMenuItem(
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Use my settings",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            Text(
                                text = "Puts back what you had before this preset.",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    leadingIcon = {
                        Icon(Icons.Default.Undo, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.secondary)
                    },
                    onClick = {
                        onApplyPreset(own)
                        valuesBeforePreset = null
                        lastChosenPresetId = null
                        expanded = false
                        AccessibilityHelper.announceSelection(view, "$effectTitle preset", "your own settings")
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("preset_${effectId}_mine")
                        .semantics(mergeDescendants = true) {
                            contentDescription = "Use my settings. Puts back what you had before this preset."
                        }
                )
                HorizontalDivider()
            }

            val isDefaultSelected = resolution.matchedPresetId == defaultOption.id
            DropdownMenuItem(
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = defaultOption.label,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            text = defaultOption.summary,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                leadingIcon = {
                    Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.secondary)
                },
                trailingIcon = if (isDefaultSelected) {
                    { Icon(Icons.Default.Check, contentDescription = "Selected", modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.secondary) }
                } else null,
                onClick = {
                    lastChosenPresetId = defaultOption.id
                    onApplyPreset(defaultOption.values)
                    expanded = false
                    AccessibilityHelper.announceSelection(view, "$effectTitle preset", defaultOption.label)
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("preset_${effectId}_reset")
                    .semantics(mergeDescendants = true) {
                        contentDescription = "${defaultOption.label}. ${defaultOption.summary}. ${if (isDefaultSelected) "Selected" else "Double tap to reset"}"
                    }
            )
        }
    }
}

// ==================== EFFECT PARAMETER BUNDLES & FACTORY PRESETS ====================

data class EchoParams(val delayMs: Long, val feedback: Float, val mix: Float)
data class ReverbParams(val roomSize: Float, val damping: Float, val mix: Float)
data class ToneEqParams(val bassBoost: Float, val trebleBoost: Float, val eqPreset: EqPreset)
data class SpeedReverseParams(val speedMultiplier: Float, val isReversed: Boolean)
data class CompressorParams(val thresholdDb: Float, val ratio: Float, val makeupGainDb: Float)
data class FlangerParams(val rateHz: Float, val depthMs: Float, val feedback: Float, val mix: Float)
data class ChorusParams(val rateHz: Float, val depthMs: Float, val mix: Float)
data class DistortionParams(val drive: Float, val tone: Float)
data class Eq7BandParams(
    val b60: Float, val b150: Float, val b400: Float,
    val b1k: Float, val b2_5k: Float, val b6k: Float, val b15k: Float
)
data class PitchPolarityParams(val semitones: Int, val invertPhase: Boolean)
data class ParametricEqParams(val hz: Float, val q: Float, val gainDb: Float)

object EffectPanelPresetsCatalog {

    val echoDefault = PanelPresetOption("default_reset", "Default / Reset", "280 ms • Feedback 45% • Mix 35%", EchoParams(280L, 0.45f, 0.35f))
    val echoPresets = listOf(
        PanelPresetOption("slapback_vocal", "Slapback Vocal", "110 ms • Feedback 20% • Mix 30%", EchoParams(110L, 0.20f, 0.30f)),
        PanelPresetOption("tight_doubler", "Tight Studio Doubler", "65 ms • Feedback 15% • Mix 25%", EchoParams(65L, 0.15f, 0.25f)),
        PanelPresetOption("warm_ballad", "Warm Ballad Echo", "380 ms • Feedback 45% • Mix 35%", EchoParams(380L, 0.45f, 0.35f)),
        PanelPresetOption("canyon_delay", "Concert Canyon", "650 ms • Feedback 70% • Mix 50%", EchoParams(650L, 0.70f, 0.50f))
    )

    val reverbDefault = PanelPresetOption("default_reset", "Default / Reset", "Room 65% • Damp 40% • Mix 35%", ReverbParams(0.65f, 0.40f, 0.35f))
    // Nine named spaces, in the order he asked for them. Each one is the same reverb engine with
    // its own room size, damping and mix, so nothing new has to be computed to get them.
    val reverbPresets = listOf(
        PanelPresetOption("space_booth", "Booth", "Room 18% • Damp 72% • Mix 14%", ReverbParams(0.18f, 0.72f, 0.14f)),
        PanelPresetOption("space_room", "Room", "Room 32% • Damp 62% • Mix 20%", ReverbParams(0.32f, 0.62f, 0.20f)),
        PanelPresetOption("space_plate", "Plate", "Room 55% • Damp 40% • Mix 30%", ReverbParams(0.55f, 0.40f, 0.30f)),
        PanelPresetOption("space_hall", "Hall", "Room 78% • Damp 34% • Mix 40%", ReverbParams(0.78f, 0.34f, 0.40f)),
        PanelPresetOption("space_chamber", "Chamber", "Room 45% • Damp 55% • Mix 26%", ReverbParams(0.45f, 0.55f, 0.26f)),
        PanelPresetOption("space_dome", "Dome", "Room 90% • Damp 22% • Mix 42%", ReverbParams(0.90f, 0.22f, 0.42f)),
        PanelPresetOption("space_stone_hall", "Stone Hall", "Room 88% • Damp 18% • Mix 38%", ReverbParams(0.88f, 0.18f, 0.38f)),
        PanelPresetOption("space_cathedral", "Cathedral", "Room 95% • Damp 15% • Mix 50%", ReverbParams(0.95f, 0.15f, 0.50f)),
        PanelPresetOption("space_cave", "Cave", "Room 92% • Damp 48% • Mix 45%", ReverbParams(0.92f, 0.48f, 0.45f))
    )

    val noiseReductionDefault = PanelPresetOption("default_reset", "Default / Reset", "Suppression 60%", 0.60f)
    val noiseReductionPresets = listOf(
        PanelPresetOption("light_hiss", "Light Hiss Removal", "Gentle 35% suppression", 0.35f),
        PanelPresetOption("studio_clean", "Studio Clean", "Balanced 60% fan & room cleanup", 0.60f),
        PanelPresetOption("podcast_fan", "Podcast Fan & Motor Cleaner", "Strong 80% fan/motor clean", 0.80f),
        PanelPresetOption("studio_ultra_fan_motor", "Studio Ultra Clean (Fan & Motor)", "100% Max offline fan, motor & all noise", 1.00f)
    )

    val noiseGateDefault = PanelPresetOption("default_reset", "Default / Reset", "Threshold 8%", 0.08f)
    val noiseGatePresets = listOf(
        PanelPresetOption("soft_breath", "Soft Breath Gate", "Threshold 3% (gentle cut)", 0.03f),
        PanelPresetOption("studio_dialogue", "Studio Dialogue Gate", "Threshold 8% (voice isolation)", 0.08f),
        PanelPresetOption("aggressive_gate", "Aggressive Gate", "Threshold 18% (tight silence)", 0.18f)
    )

    val toneEqDefault = PanelPresetOption("default_reset", "Default / Reset", "Flat 0% Bass • 0% Treble • Normal", ToneEqParams(0.0f, 0.0f, EqPreset.NORMAL))
    val toneEqPresets = listOf(
        PanelPresetOption("vocal_presence", "Vocal Presence", "0% Bass • 45% Treble • Vocal Boost", ToneEqParams(0.0f, 0.45f, EqPreset.VOCAL_BOOST)),
        PanelPresetOption("bass_boost", "Bass Boost", "70% Bass • 10% Treble • Warm Bass", ToneEqParams(0.70f, 0.10f, EqPreset.BASS_BOOST)),
        PanelPresetOption("warmth", "Warmth", "45% Bass • 15% Treble • Smooth", ToneEqParams(0.45f, 0.15f, EqPreset.NORMAL)),
        PanelPresetOption("crisp_air", "Crisp Treble Air", "10% Bass • 70% Treble • Crisp Highs", ToneEqParams(0.10f, 0.70f, EqPreset.TREBLE_BOOST)),
        PanelPresetOption("retro_radio", "Retro Radio", "0% Bass • 30% Treble • Lo-Fi Radio", ToneEqParams(0.0f, 0.30f, EqPreset.RADIO_LOFI))
    )

    val speedReverseDefault = PanelPresetOption("default_reset", "Default / Reset", "Speed 1.0x • Forward", SpeedReverseParams(1.0f, false))
    val speedReversePresets = listOf(
        PanelPresetOption("half_speed", "Half Speed (Slow Motion)", "0.50x • Normal direction", SpeedReverseParams(0.50f, false)),
        PanelPresetOption("podcast_125", "Broadcast Fast (1.25x)", "1.25x • Normal direction", SpeedReverseParams(1.25f, false)),
        PanelPresetOption("double_speed", "Double Time (2.0x)", "2.00x • Normal direction", SpeedReverseParams(2.00f, false)),
        PanelPresetOption("reverse_tape", "Reverse Tape", "1.00x • Play backwards", SpeedReverseParams(1.0f, true))
    )

    val compressorDefault = PanelPresetOption("default_reset", "Default / Reset", "-12 dB • 4.0:1 • +3.0 dB", CompressorParams(-12f, 4.0f, 3.0f))
    val compressorPresets = listOf(
        PanelPresetOption("vocal_leveler", "Vocal Leveler", "-16 dB • 2.5:1 • +2.5 dB", CompressorParams(-16f, 2.5f, 2.5f)),
        PanelPresetOption("podcast_broadcast", "Podcast Broadcast", "-18 dB • 4.0:1 • +4.5 dB", CompressorParams(-18f, 4.0f, 4.5f)),
        PanelPresetOption("heavy_punch", "Heavy Punch", "-24 dB • 7.0:1 • +6.5 dB", CompressorParams(-24f, 7.0f, 6.5f)),
        PanelPresetOption("master_glue", "Master Bus Glue", "-10 dB • 2.0:1 • +1.5 dB", CompressorParams(-10f, 2.0f, 1.5f))
    )

    val peakLimiterDefault = PanelPresetOption("default_reset", "Default / Reset", "Ceiling -1.0 dBFS", -1.0f)
    val peakLimiterPresets = listOf(
        PanelPresetOption("transparent_safety", "Transparent Safety", "Ceiling -1.5 dBFS", -1.5f),
        PanelPresetOption("broadcast_ceiling", "Broadcast Ceiling", "Ceiling -1.0 dBFS", -1.0f),
        PanelPresetOption("loud_master", "Loud Master Max", "Ceiling -0.3 dBFS", -0.3f),
        PanelPresetOption("soft_cushion", "Soft Cushion", "Ceiling -3.0 dBFS", -3.0f)
    )

    val flangerDefault = PanelPresetOption("default_reset", "Default / Reset", "0.5 Hz • 3.0 ms • 40% FB • 50% Mix", FlangerParams(0.5f, 3.0f, 0.40f, 0.50f))
    val flangerPresets = listOf(
        PanelPresetOption("subtle_jet", "Subtle Jet Sweep", "0.3 Hz • 2.5 ms • 35% FB • 35% Mix", FlangerParams(0.3f, 2.5f, 0.35f, 0.35f)),
        PanelPresetOption("metallic_sci_fi", "Sci-Fi Metallic", "1.4 Hz • 5.5 ms • 75% FB • 65% Mix", FlangerParams(1.4f, 5.5f, 0.75f, 0.65f)),
        PanelPresetOption("deep_psychedelic", "Deep Psychedelic", "0.8 Hz • 7.0 ms • 60% FB • 60% Mix", FlangerParams(0.8f, 7.0f, 0.60f, 0.60f))
    )

    val chorusDefault = PanelPresetOption("default_reset", "Default / Reset", "1.2 Hz • 6.0 ms • 45% Mix", ChorusParams(1.2f, 6.0f, 0.45f))
    val chorusPresets = listOf(
        PanelPresetOption("vocal_double", "Acoustic Vocal Double", "0.8 Hz • 4.0 ms • 30% Mix", ChorusParams(0.8f, 4.0f, 0.30f)),
        PanelPresetOption("shimmer_80s", "Lush 80s Shimmer", "1.6 Hz • 8.0 ms • 55% Mix", ChorusParams(1.6f, 8.0f, 0.55f)),
        PanelPresetOption("choir_detune", "Rich Choir Detune", "2.4 Hz • 10.0 ms • 65% Mix", ChorusParams(2.4f, 10.0f, 0.65f))
    )

    val distortionDefault = PanelPresetOption("default_reset", "Default / Reset", "Drive 2.5x • Tone 60%", DistortionParams(2.5f, 0.60f))
    val distortionPresets = listOf(
        PanelPresetOption("warm_tape", "Warm Analog Tape", "Drive 1.5x • Tone 75%", DistortionParams(1.5f, 0.75f)),
        PanelPresetOption("blues_crunch", "Blues Crunch", "Drive 3.5x • Tone 60%", DistortionParams(3.5f, 0.60f)),
        PanelPresetOption("heavy_overdrive", "Heavy Overdrive", "Drive 6.5x • Tone 50%", DistortionParams(6.5f, 0.50f)),
        PanelPresetOption("megaphone_grit", "Megaphone Grit", "Drive 5.0x • Tone 30%", DistortionParams(5.0f, 0.30f))
    )

    val eq7BandDefault = PanelPresetOption("default_reset", "Default / Reset (Flat)", "All bands 0 dB", Eq7BandParams(0f, 0f, 0f, 0f, 0f, 0f, 0f))
    val eq7BandPresets = listOf(
        PanelPresetOption("vocal_presence", "Vocal Presence", "-2/-1/+1/+4/+4/+2/+1 dB", Eq7BandParams(-2f, -1f, 1f, 4f, 4f, 2f, 1f)),
        PanelPresetOption("bass_boost", "Bass Boost", "+6/+5/+2/0/0/0/0 dB", Eq7BandParams(6f, 5f, 2f, 0f, 0f, 0f, 0f)),
        PanelPresetOption("warmth", "Warmth", "+4/+3/+2/0/-1/-2/-2 dB", Eq7BandParams(4f, 3f, 2f, 0f, -1f, -2f, -2f)),
        PanelPresetOption("treble_boost", "Treble Boost", "0/0/0/0/+2/+5/+6 dB", Eq7BandParams(0f, 0f, 0f, 0f, 2f, 5f, 6f)),
        PanelPresetOption("podcast", "Podcast Clarity", "-4/+1/+2/+4/+3/+1/-1 dB", Eq7BandParams(-4f, 1f, 2f, 4f, 3f, 1f, -1f)),
        PanelPresetOption("acoustic", "Acoustic Sparkle", "+3/+2/0/+1/+3/+4/+3 dB", Eq7BandParams(3f, 2f, 0f, 1f, 3f, 4f, 3f))
    )

    val pitchPolarityDefault = PanelPresetOption("default_reset", "Default / Reset", "0 st • Normal Polarity", PitchPolarityParams(0, false))
    val pitchPolarityPresets = listOf(
        PanelPresetOption("warm_baritone", "Warm Baritone (-2 st)", "-2 semitones", PitchPolarityParams(-2, false)),
        PanelPresetOption("deep_voice", "Deep Voice (-6 st)", "-6 semitones", PitchPolarityParams(-6, false)),
        PanelPresetOption("bright_lift", "Bright Vocal (+2 st)", "+2 semitones", PitchPolarityParams(2, false)),
        PanelPresetOption("high_voice", "Chipmunk High (+6 st)", "+6 semitones", PitchPolarityParams(6, false)),
        PanelPresetOption("invert_phase", "Invert Phase 180°", "0 st • Flipped polarity", PitchPolarityParams(0, true))
    )

    val parametricEqDefault = PanelPresetOption("default_reset", "Default / Reset (Flat)", "1000 Hz • Q 1.40 • +0.0 dB", ParametricEqParams(1000f, 1.4f, 0f))
    val parametricEqPresets = listOf(
        PanelPresetOption("vocal_presence", "Vocal Presence", "2500 Hz • Q 1.50 • +4.5 dB", ParametricEqParams(2500f, 1.5f, 4.5f)),
        PanelPresetOption("bass_punch", "Sub-Bass Punch", "100 Hz • Q 1.25 • +5.0 dB", ParametricEqParams(100f, 1.25f, 5.0f)),
        PanelPresetOption("mud_scoop", "De-Mud Scoop", "350 Hz • Q 2.00 • -4.0 dB", ParametricEqParams(350f, 2.0f, -4.0f)),
        PanelPresetOption("crisp_air", "Crisp Air Shelf", "8000 Hz • Q 1.00 • +4.0 dB", ParametricEqParams(8000f, 1.0f, 4.0f))
    )

    data class QuickFxActionPreset(val id: String, val label: String)
    val quickFxDefault = PanelPresetOption("default_reset", "Default / Reset", "Choose a quick cleanup action", QuickFxActionPreset("default_reset", "Default / Reset"))
    val quickFxPresets = listOf(
        PanelPresetOption("auto_gain", "Auto Gain Voice Level", "Smart speech leveling + headroom protection", QuickFxActionPreset("auto_gain", "Auto Gain")),
        PanelPresetOption("normalize_peak", "Maximize Peak (-0.1 dB)", "Boost peak amplitude without clipping", QuickFxActionPreset("normalize_peak", "Normalize Peak")),
        PanelPresetOption("normalize_lufs", "Broadcast Loudness (-16 LUFS)", "Standardized podcast/media loudness", QuickFxActionPreset("normalize_lufs", "Normalize -16 LUFS")),
        PanelPresetOption("de_hum_60", "De-Hum 60Hz Cleanup", "Remove electrical hum & rumble", QuickFxActionPreset("de_hum_60", "De-Hum 60Hz")),
        PanelPresetOption("de_click", "Pop/Click Repair", "Remove mouth clicks & vinyl pops", QuickFxActionPreset("de_click", "Pop/Click"))
    )

    data class DenoiseDropdownParams(
        val thresholdDb: Float,
        val reductionDb: Float,
        val smoothing: Float,
        val voiceDialogueFocus: Boolean,
        val fftSize: Int
    )
    val adaptiveDenoiseDefault = PanelPresetOption("default_reset", "Default / Reset (Voice Clean)", "-32 dB • 18 dB Red • 65% Smooth", DenoiseDropdownParams(-32f, 18f, 0.65f, true, 2048))
    val adaptiveDenoisePresets = listOf(
        PanelPresetOption("voice_clean", "Voice Clean", "-32 dB • 18 dB Red • 65% Smooth • Voice Focus", DenoiseDropdownParams(-32f, 18f, 0.65f, true, 2048)),
        PanelPresetOption("fan_motor", "Fan & Motor", "-20 dB • 27 dB Red • 72% Smooth • Voice Focus", DenoiseDropdownParams(-20f, 27f, 0.72f, true, 2048)),
        PanelPresetOption("studio_ultra", "Studio Ultra", "-14 dB • 30 dB Red • 74% Smooth • Voice Focus", DenoiseDropdownParams(-14f, 30f, 0.74f, true, 2048)),
        PanelPresetOption("gentle_hiss", "Gentle De-Hiss", "-40 dB • 11 dB Red • 58% Smooth • Voice Focus", DenoiseDropdownParams(-40f, 11f, 0.58f, true, 2048)),
        PanelPresetOption("music_spectral", "Music De-Noise", "-36 dB • 14 dB Red • 72% Smooth • Full Bandwidth", DenoiseDropdownParams(-36f, 14f, 0.72f, false, 4096))
    )

    val censorDefault = PanelPresetOption("default_reset", "Default / Reset (1kHz Bleep)", "Standard broadcast 1 kHz censor tone", "BLEEP_1KHZ")
    val censorPresets = listOf(
        PanelPresetOption("bleep_1khz", "Classic 1 kHz Bleep", "Clean broadcast censor beep", "BLEEP_1KHZ"),
        PanelPresetOption("silence", "Silent Mute Censor", "Mute word cleanly without beep", "SILENCE"),
        PanelPresetOption("white_noise", "Soft Noise Mask", "Mask word with filtered noise", "WHITE_NOISE"),
        PanelPresetOption("reverse", "Reverse Scramble", "Flip selection backwards to mask speech", "REVERSE_SCRAMBLE")
    )

    data class ProPitchTimeParams(val pitchSt: Float, val timeRate: Float, val sampleRate: Int, val playbackRate: Float)
    val proPitchTimeDefault = PanelPresetOption("default_reset", "Default / Reset", "0 st • 1.00x • 44.1 kHz • 1.0x", ProPitchTimeParams(0f, 1.0f, 44100, 1.0f))
    val proPitchTimePresets = listOf(
        PanelPresetOption("deep_podcast", "Warm Podcast (-2 st)", "-2 st • 1.00x • 44.1 kHz • 1.0x", ProPitchTimeParams(-2f, 1.0f, 44100, 1.0f)),
        PanelPresetOption("fast_tutorial", "Brisk Tutorial (1.25x Pitch-Lock)", "0 st • 1.25x • 44.1 kHz • 1.0x", ProPitchTimeParams(0f, 1.25f, 44100, 1.0f)),
        PanelPresetOption("slow_dictation", "Slow Study (0.80x Pitch-Lock)", "0 st • 0.80x • 44.1 kHz • 1.0x", ProPitchTimeParams(0f, 0.80f, 44100, 1.0f)),
        PanelPresetOption("high_character", "High Character (+4 st)", "+4 st • 1.10x • 44.1 kHz • 1.0x", ProPitchTimeParams(4f, 1.10f, 44100, 1.0f))
    )

    data class DopplerParams(val intensity: Float, val proximityDepth: Float, val passes: Int)
    val dopplerDefault = PanelPresetOption("default_reset", "Default / Reset", "Intensity 70% • Proximity 75% • 1 Pass", DopplerParams(0.70f, 0.75f, 1))
    val dopplerPresets = listOf(
        PanelPresetOption("subtle_pass", "Subtle Pass-By", "Intensity 40% • Proximity 50% • 1 Pass", DopplerParams(0.40f, 0.50f, 1)),
        PanelPresetOption("street_flyby", "Fast Street Flyby", "Intensity 75% • Proximity 85% • 1 Pass", DopplerParams(0.75f, 0.85f, 1)),
        PanelPresetOption("jet_flyover", "High-Speed Flyover", "Intensity 100% • Proximity 95% • 1 Pass", DopplerParams(1.00f, 0.95f, 1)),
        PanelPresetOption("double_orbit", "Double Orbit Sweep", "Intensity 65% • Proximity 80% • 2 Passes", DopplerParams(0.65f, 0.80f, 2))
    )

    data class DcOffsetParams(val removeDetected: Boolean, val customShiftPct: Float)
    val dcOffsetDefault = PanelPresetOption("default_reset", "Default / Reset (Auto Zero)", "Center waveform electrically to 0.0%", DcOffsetParams(true, 0f))
    val dcOffsetPresets = listOf(
        PanelPresetOption("auto_zero", "Auto Zero Center", "Detect and remove DC electrical bias", DcOffsetParams(true, 0f)),
        PanelPresetOption("bias_plus3", "Positive Bias Trim (+3%)", "Center DC offset + 3% positive trim", DcOffsetParams(true, 0.03f)),
        PanelPresetOption("bias_minus3", "Negative Bias Trim (-3%)", "Center DC offset - 3% negative trim", DcOffsetParams(true, -0.03f))
    )

    data class ProChannelsParams(val leftGain: Float, val rightGain: Float, val pan: Float, val centerWidth: Float, val bus1Gain: Float, val bus2Gain: Float)
    val proChannelsDefault = PanelPresetOption("default_reset", "Default / Reset (Balanced)", "L 100% • R 100% • Center • Width 55%", ProChannelsParams(1.0f, 1.0f, 0f, 0.55f, 1.0f, 0.8f))
    val proChannelsPresets = listOf(
        PanelPresetOption("wide_stereo", "Wide Stereo Stage", "L 100% • R 100% • Center • Width 90%", ProChannelsParams(1.0f, 1.0f, 0f, 0.90f, 1.0f, 0.8f)),
        PanelPresetOption("mono_focus", "Focused Center Voice", "L 100% • R 100% • Center • Width 15%", ProChannelsParams(1.0f, 1.0f, 0f, 0.15f, 1.0f, 0.5f)),
        PanelPresetOption("left_emphasis", "Left Pan Emphasis", "L 120% • R 80% • Pan -30%", ProChannelsParams(1.2f, 0.8f, -0.3f, 0.50f, 1.0f, 0.8f)),
        PanelPresetOption("right_emphasis", "Right Pan Emphasis", "L 80% • R 120% • Pan +30%", ProChannelsParams(0.8f, 1.2f, 0.3f, 0.50f, 1.0f, 0.8f))
    )

    data class ProFilterSweepParams(val isBandStop: Boolean, val bandCenterHz: Float, val hpCutoffHz: Float, val lpCutoffHz: Float, val specHighDb: Float)
    val proFilterSweepDefault = PanelPresetOption("default_reset", "Default / Reset", "Band-Pass 1500Hz • HP 120Hz • LP 6500Hz • +3dB", ProFilterSweepParams(false, 1500f, 120f, 6500f, 3f))
    val proFilterSweepPresets = listOf(
        PanelPresetOption("voice_clarity_cut", "Voice Rumble & Hiss Cut", "Band-Pass 1800Hz • HP 100Hz • LP 9500Hz • +4dB", ProFilterSweepParams(false, 1800f, 100f, 9500f, 4f)),
        PanelPresetOption("telephone_band", "Telephone Band-Pass", "Band-Pass 1400Hz • HP 320Hz • LP 3400Hz • 0dB", ProFilterSweepParams(false, 1400f, 320f, 3400f, 0f)),
        PanelPresetOption("hum_notch", "60/120Hz Hum Notch", "Band-Stop 200Hz • HP 80Hz • LP 12000Hz • +2dB", ProFilterSweepParams(true, 200f, 80f, 12000f, 2f)),
        PanelPresetOption("warm_rolloff", "Warm Hi-Fi Roll-Off", "Band-Pass 1200Hz • HP 60Hz • LP 5200Hz • -3dB", ProFilterSweepParams(false, 1200f, 60f, 5200f, -3f))
    )

    val interpolateDefault = PanelPresetOption("default_reset", "Default / Reset (Straight Line)", "Fills the marked range with a straight line", false)
    val interpolatePresets = listOf(
        PanelPresetOption("straight_line", "Straight Line", "A straight line between the two edges", false),
        PanelPresetOption("smooth_curve", "Smooth Curve", "An S curve so the joins are not heard", true)
    )

    data class SmootherParams(val amount: Float, val threshold: Float)
    val smootherDefault = PanelPresetOption("default_reset", "Default / Reset", "Amount 60% • Threshold 15%", SmootherParams(0.6f, 0.15f))
    val smootherPresets = listOf(
        PanelPresetOption("light_smooth", "Light Smooth", "Amount 35% • Threshold 25%", SmootherParams(0.35f, 0.25f)),
        PanelPresetOption("voice_soften", "Voice Soften", "Amount 60% • Threshold 15%", SmootherParams(0.6f, 0.15f)),
        PanelPresetOption("hard_edge_repair", "Hard Edge Repair", "Amount 85% • Threshold 6%", SmootherParams(0.85f, 0.06f))
    )

    data class ProVolumeParams(val matchTargetDb: Float, val loudnessBoostDb: Float, val shapeOrdinal: Int)
    val proVolumeDefault = PanelPresetOption("default_reset", "Default / Reset", "Target -16 dBFS • Boost +4.0 dB", ProVolumeParams(-16f, 4.0f, 0))
    val proVolumePresets = listOf(
        PanelPresetOption("podcast_standard", "Podcast Target (-16 dBFS)", "Target -16 dBFS • Boost +3.5 dB", ProVolumeParams(-16f, 3.5f, 0)),
        PanelPresetOption("broadcast_loud", "Loud Mastering (-12 dBFS)", "Target -12 dBFS • Boost +6.0 dB", ProVolumeParams(-12f, 6.0f, 0)),
        PanelPresetOption("gentle_narration", "Gentle Narration (-19 dBFS)", "Target -19 dBFS • Boost +2.0 dB", ProVolumeParams(-19f, 2.0f, 1))
    )

    data class DeHumParams(val freqHz: Float, val bandwidthHz: Float)
    val deHumDefault = PanelPresetOption("default_reset", "Default / Reset (60 Hz Hum)", "60 Hz Mains • 80 Hz Width", DeHumParams(60f, 80f))
    val deHumPresets = listOf(
        PanelPresetOption("us_60hz", "60 Hz Mains Hum", "60 Hz Electrical • 80 Hz Width", DeHumParams(60f, 80f)),
        PanelPresetOption("eu_50hz", "50 Hz Mains Hum", "50 Hz Electrical • 80 Hz Width", DeHumParams(50f, 80f)),
        PanelPresetOption("buzz_120hz", "120 Hz Transformer Buzz", "120 Hz Harmonic • 100 Hz Width", DeHumParams(120f, 100f)),
        PanelPresetOption("notch_200hz", "200 Hz Notch Cut", "200 Hz Tone • 140 Hz Width", DeHumParams(200f, 140f))
    )

    val deClickDefault = PanelPresetOption("default_reset", "Default / Reset (4200)", "Standard pop & click threshold", 4200)
    val deClickPresets = listOf(
        PanelPresetOption("light_decrackle", "Light Pop/Click Clean (6000)", "Preserves sharp vocal transients", 6000),
        PanelPresetOption("mouth_click", "Speech Pop/Click Repair (3400)", "Targets lip smacks and speech clicks", 3400),
        PanelPresetOption("heavy_pop", "Strong Vinyl Pop/Click Repair (2000)", "Deep impulse suppression", 2000)
    )

    data class SpectrumCutParams(val centreHz: Float, val widthOctaves: Float, val depthDb: Float)
    val spectrumCutDefault = PanelPresetOption("default_reset", "Default / Reset", "1 kHz • 1 octave • 12 dB cut", SpectrumCutParams(1000f, 1f, 12f))
    val spectrumCutPresets = listOf(
        PanelPresetOption("bus_rumble_80", "Bus Rumble (80 Hz)", "80 Hz • 2 octaves • 18 dB cut", SpectrumCutParams(80f, 2f, 18f)),
        PanelPresetOption("fan_whine_400", "Fan Whine (400 Hz)", "400 Hz • 0.5 octave • 20 dB cut", SpectrumCutParams(400f, 0.5f, 20f)),
        PanelPresetOption("hiss_6k", "Hiss (6 kHz)", "6 kHz • 2 octaves • 14 dB cut", SpectrumCutParams(6000f, 2f, 14f)),
        PanelPresetOption("mains_120", "Mains Buzz (120 Hz)", "120 Hz • 0.25 octave • 24 dB cut", SpectrumCutParams(120f, 0.25f, 24f))
    )

    data class ExpanderParams(val thresholdDb: Float, val ratio: Float)
    val expanderDefault = PanelPresetOption("default_reset", "Default / Reset", "Threshold -28 dB • 2.0:1", ExpanderParams(-28f, 2.0f))
    val expanderPresets = listOf(
        PanelPresetOption("soft_breath", "Soft Vocal Contrast (-34 dB)", "Threshold -34 dB • 1.5:1", ExpanderParams(-34f, 1.5f)),
        PanelPresetOption("podcast_room", "Podcast Room Floor (-24 dB)", "Threshold -24 dB • 2.5:1", ExpanderParams(-24f, 2.5f)),
        PanelPresetOption("tight_gate", "Tight Dynamic Expander (-18 dB)", "Threshold -18 dB • 3.5:1", ExpanderParams(-18f, 3.5f))
    )

    data class MechanizeParams(val carrierHz: Float, val depth: Float)
    val mechanizeDefault = PanelPresetOption("default_reset", "Default / Reset (Classic Robot)", "120 Hz • 85% Depth", MechanizeParams(120f, 0.85f))
    val mechanizePresets = listOf(
        PanelPresetOption("deep_cyber", "Deep Cyber Droid (70 Hz)", "70 Hz • 90% Depth", MechanizeParams(70f, 0.90f)),
        PanelPresetOption("metallic_android", "Metallic Android (240 Hz)", "240 Hz • 80% Depth", MechanizeParams(240f, 0.80f)),
        PanelPresetOption("subtle_vocoder", "Subtle Vocoder (160 Hz)", "160 Hz • 50% Depth", MechanizeParams(160f, 0.50f))
    )
}
