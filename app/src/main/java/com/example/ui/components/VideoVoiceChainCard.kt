package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.example.audio.StudioVoiceSettings
import com.example.ui.studio.StudioVoiceControls

/**
 * The voice chain on the audio inside a video.
 *
 * The same numbers the audio editor's one-press card carries, applied to the finished mix of the
 * video before it is written: the rumble cut, the two tone moves, the compressor, the loudness
 * target and the peak ceiling. It is off until it is switched on, so an export that never asked for
 * it sounds exactly as it did.
 *
 * Nothing here changes the length of the sound, so the picture and the sound stay together. Cutting
 * the dead air out of a video is the Silence Remover's job, because that one cuts the picture with
 * it.
 *
 * What the video side already had is not repeated here: the loudness target in Export still wins
 * when it is set, and the noise reduction switch above still runs before this.
 */
@Composable
fun VideoVoiceChainCard(
    enabled: Boolean,
    settings: StudioVoiceSettings,
    onToggle: (Boolean) -> Unit,
    onChange: (StudioVoiceSettings) -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("card_video_voice_chain"),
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
                text = "Voice chain on the video's audio",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = "Shapes the sound of the video before it is exported: the rumble below the voice " +
                    "goes, a little boxiness comes out, the presence comes up, the loud and quiet parts are " +
                    "evened out, and the level is set. Off until it is switched on, so an export that does " +
                    "not want it sounds exactly as it did.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("txt_video_voice_chain_note")
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Switch(
                    checked = enabled,
                    onCheckedChange = { on ->
                        onToggle(on)
                        AccessibilityHelper.announceAction(
                            view,
                            context,
                            if (on) "Voice chain on. The video's audio is shaped at export."
                            else "Voice chain off. The video's audio is left as it is."
                        )
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("switch_video_voice_chain")
                        .semantics(mergeDescendants = true) {
                            role = Role.Switch
                            stateDescription = if (enabled) "On" else "Off"
                            contentDescription = "Shape the video's audio with the voice chain"
                        }
                )
                Text(
                    text = "Shape the video's audio",
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            if (enabled) {
                StudioVoiceControls(
                    settings = settings,
                    onChange = onChange,
                    testTagPrefix = "video_voice"
                )
            }
        }
    }
}
