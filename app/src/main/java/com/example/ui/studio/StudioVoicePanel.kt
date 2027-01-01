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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.accessibility.AccessibilityHelper
import com.example.audio.SilenceSettings
import com.example.audio.StudioVoiceSettings
import com.example.ui.components.AccessibleEffectSlider
import kotlin.math.roundToInt

/**
 * Studio Voice: the voice chain a spoken recording is finished with, in one press.
 *
 * The card carries the numbers the chain runs, all of them sliders with the same defaults the
 * tutorial was finished with, and a switch for the gap trim, which is the one step here that changes
 * the length of the recording. It changes no noise and repairs nothing: Make It Broadcast Ready is
 * the one that does that.
 */
@Composable
fun StudioVoicePanel(
    busy: Boolean = false,
    onRun: (trimGaps: Boolean, gapSettings: SilenceSettings, voice: StudioVoiceSettings) -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current

    var trimGaps by remember { mutableStateOf(true) }
    var gapTargetMs by remember { mutableLongStateOf(180L) }
    var gapThresholdDb by remember { mutableFloatStateOf(-35f) }
    var gapMinMs by remember { mutableLongStateOf(300L) }
    var voice by remember { mutableStateOf(StudioVoiceSettings()) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("card_studio_voice"),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Studio Voice",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = "Shapes a spoken recording the way a studio channel strip does: the dead air " +
                    "shortened, the rumble cut, a little boxiness taken out, the presence lifted, the loud " +
                    "and quiet parts evened out, and the level set. It changes no noise and repairs " +
                    "nothing, so it is for a recording that is already clean; Make It Broadcast Ready is " +
                    "the one that repairs and cleans. Every number below is a slider, and it works on a " +
                    "recording of any length. The peaks are held at the ceiling you set by a limiter that " +
                    "looks ahead of the sound, so a quiet take can be lifted without its loud moments " +
                    "breaking up.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("txt_studio_voice_note")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Switch(
                    checked = trimGaps,
                    onCheckedChange = { on ->
                        trimGaps = on
                        AccessibilityHelper.announceAction(
                            view,
                            context,
                            if (on) "Gap trim on. Every pause of " + gapMinMs + " milliseconds or more is shortened to " + gapTargetMs + " milliseconds."
                            else "Gap trim off. The pauses are left as they are."
                        )
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("switch_studio_voice_trim_gaps")
                        .semantics(mergeDescendants = true) {
                            role = Role.Switch
                            stateDescription = if (trimGaps) "On" else "Off"
                            contentDescription = "Trim the silence gaps first"
                        }
                )
                Text(
                    text = "Trim the silence gaps first",
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            AccessibleEffectSlider(
                title = "Leave Each Gap This Long",
                value = gapTargetMs.toFloat(),
                onValueChange = { gapTargetMs = it.toLong() },
                valueRange = 60f..600f,
                step = 20f,
                displayValue = "$gapTargetMs ms",
                spokenDescription = "Every pause is left $gapTargetMs milliseconds long.",
                testTag = "slider_studio_voice_gap_target"
            )
            AccessibleEffectSlider(
                title = "Silence Threshold",
                value = gapThresholdDb,
                onValueChange = { gapThresholdDb = it },
                valueRange = -60f..-20f,
                step = 1f,
                displayValue = "${gapThresholdDb.roundToInt()} dB",
                spokenDescription = "Anything quieter than ${gapThresholdDb.roundToInt()} decibels counts as a gap.",
                testTag = "slider_studio_voice_gap_threshold"
            )
            AccessibleEffectSlider(
                title = "Shortest Gap to Trim",
                value = gapMinMs.toFloat(),
                onValueChange = { gapMinMs = it.toLong() },
                valueRange = 200f..1500f,
                step = 50f,
                displayValue = "$gapMinMs ms",
                spokenDescription = "A pause must last $gapMinMs milliseconds before it is shortened.",
                testTag = "slider_studio_voice_gap_minimum"
            )

            StudioVoiceControls(
                settings = voice,
                onChange = { voice = it },
                testTagPrefix = "studio_voice"
            )

            Button(
                onClick = {
                    val gaps = SilenceSettings(
                        thresholdDb = gapThresholdDb,
                        minSilenceMs = gapMinMs,
                        targetMs = gapTargetMs
                    )
                    onRun(trimGaps, gaps, voice)
                },
                enabled = !busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("btn_studio_voice_apply")
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Apply Studio Voice, one press"
                    }
            ) { Text("Apply Studio Voice", fontWeight = FontWeight.Bold) }
        }
    }
}
