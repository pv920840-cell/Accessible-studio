package com.example.ui.components

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Help
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.BuildConfig
import com.example.accessibility.AccessibilityHelper
import com.example.ui.theme.LocalHighContrast
import org.json.JSONObject

object StudioUserGuideContent {
    const val HELP_ENGLISH_OVERVIEW =
        "Accessible Studio is a 100% offline, TalkBack-friendly Audio & Video Editing Studio. Edit voice recordings, songs, podcasts, and videos directly on your phone without internet."

    const val HELP_ENGLISH_GUIDE =
        "1. Home, Open Files, Voice Recorder & Blank Projects:\n" +
            "• From Home, create an Audio or Video Project, open Recent Projects, browse Exported Files, or launch a tool directly.\n" +
            "• Use File -> Open Audio File to load tracks from your device, or File -> New Blank Project for a clean canvas.\n" +
            "• Switch between multiple open project tabs anytime, or tap Record / Punch-In on the transport bar to record voice.\n" +
            "• Open Settings -> Recording Settings to configure microphone source, sample rate, live monitor, and Pause/Resume behavior.\n\n" +
            "2. Precision Cutting, Cue Points, Silence Trimmer & Editing:\n" +
            "• Mark [ Start and ] End points (from 0ms step presets up to 60m) to define your working range.\n" +
            "• Use Trim, Multi Trim, Delete Part, Multi Delete, Splitter, Auto Splitter, Join/Merge, Copy, Cut, Mute Selection, Paste, Ripple Delete, Undo, and Redo.\n" +
            "• Silence Trimmer includes Edges Only (trim leading/trailing silence) and Strip Pauses (truncate long internal pauses while preserving natural gaps).\n" +
            "• Cue Points & Bookmarks includes unified Play/Pause right beside Previous Cue, Next Cue, and Drop Cue Marker so you can listen live and place markers effortlessly.\n\n" +
            "3. Smart Zoom, Dedicated Preview & Scrubbing:\n" +
            "• Play 1 auditions only your marked Start-End selection; Play 2 plays continuously across the track.\n" +
            "• Smart Zoom scales step size smoothly and announces zoom level, window span, and cursor position via TalkBack without unwanted auto-play.\n" +
            "• Tap Preview around cursor/selection, or use -5s / +5s audible Rewind/Forward scrubbing (customize speeds in Settings).\n\n" +
            "4. Mix Audio, Voiceover, Repeat Loop & Auto-Ducking:\n" +
            "• Open Mix Audio or Voice Over to blend clipboard audio, open tabs, or music files.\n" +
            "• Adjust Main & Background volumes live during preview.\n" +
            "• Enable Repeat Loop to extend shorter background music cleanly to exact video/track duration and stop cleanly at the end.\n" +
            "• Enable Auto-Ducking (Smart Ducking) to automatically lower background music whenever speech or narration occurs.\n\n" +
            "5. 20 Pro Mastering & Vocal DSP Effects + Noise Reduction:\n" +
            "• Effect tools process your marked Start-End selection or the full track if unselected.\n" +
            "• Run Adaptive Noise Reduction with separate Learn Noise Profile, Live Preview, and A/B Compare, plus Repair (DC Offset / De-Click) and Auto Gain.\n" +
            "• Individual cards and Presets cover Parametric EQ, Multiband EQ, Dynamic EQ, 7-Band Graphic EQ, De-Esser, Compressor, Noise Gate, Multiband Compressor, Peak Limiter, Maximizer, Transient Shaper, Delay/Echo, Reverb, Steady Pitch Shift, Pitch Shifter & Polarity, Vocal Harmonizer, Vocal Doubler, Stereo Imager, Distortion/Saturation, Harmonic Exciter, Flanger, and Chorus.\n" +
            "• Stem Extractor splits a track into two stems, Vocals and Instruments, with the small on-phone model, and saves both as WAV files.\n\n" +
            "6. Video Studio Unified Multi-Track Timeline Hub:\n" +
            "• Open Multi-Track Timeline to work from a single central hub with visual 5-track lanes (Video, Original Audio, Narration Voice, Background Music, Sound Effects), active playhead cursor, and Quick Jump controls.\n" +
            "• Navigate by speech or silence (Next Speech / Next Silence), -1s/+1s, Lock/Unlock tracks, Mute/Solo tracks, or toggle Ripple Edit Mode (Mark Start, Mark End, Ripple Delete).\n" +
            "• Grouped shortcut sections launch every video tool: Cut/Trim/Split (Trimmer, Multi Trim, Delete Part, Multi Delete, Splitter, Auto Splitter, Silence Trimmer), Audio/Music/Voice (Multi Music & Repeat Loop, Voiceover & Auto-Ducking, Audio Track Manager, Noise Reducer, Video to Audio), Navigation & Markers (Bookmarks & Chapters), and Visual & Output (Color Filters, Speed & Transform, Transitions & Keyframes).\n" +
            "• Inside any hub-launched tool, tap Apply to Queue Edits to increment pending edits and automatically return to the Timeline Hub, then tap Apply to All -> Export (with Quality Selection).\n\n" +
            "7. Batch Processing, Save, Exports & Settings:\n" +
            "• Use Tools -> Batch Processing to normalize, de-click, denoise, strip silence, and convert multiple audio files together.\n" +
            "• Saving keeps your original opened filename cleanly; outputs save 100% offline into Music/Audio Studio/ and Movies/Accessible Studio/.\n" +
            "• Open Settings anytime for Export Format (WAV, MP3, FLAC, M4A), High Contrast OLED mode, Haptic Feedback, What's New, Check for Updates, and Share APK."

    const val HELP_HINDI_OVERVIEW =
        "Accessible Studio एक 100% ऑफ़लाइन, TalkBack और टच-फ्रेंडली ऑडियो और वीडियो एडिटिंग स्टूडियो ऐप है। बिना इंटरनेट के आप अपने फ़ोन पर ही आवाज़, गाने, पॉडकास्ट और वीडियो एडिट कर सकते हैं।"

    const val HELP_HINDI_GUIDE =
        "1. होम, फ़ाइल खोलें, वॉइस रिकॉर्डर और ब्लैंक प्रोजेक्ट:\n" +
            "• Home स्क्रीन से नया Audio या Video प्रोजेक्ट बनाएं, Recent Projects खोलें, Exported Files देखें या किसी भी टूल को सीधे खोलें।\n" +
            "• File -> Open Audio File से फ़ोन से ऑडियो खोलें, या File -> New Blank Project से नया खाली प्रोजेक्ट बनाएं।\n" +
            "• कई फ़ाइलें अलग-अलग टैब्स में खोलकर स्विच करें, या Record / Punch-In से माइक्रोफ़ोन रिकॉर्डिंग करें।\n" +
            "• Settings -> Recording Settings में माइक सोर्स, सैंपल रेट और Pause/Resume विकल्प सेट करें।\n\n" +
            "2. सटीक कटिंग, Cue Points, Silence Trimmer और एडिटिंग:\n" +
            "• [ Start और ] End मार्कर (0ms से 60m स्टेप्स तक) से अपना रेंज चुनें।\n" +
            "• Trim, Multi Trim, Delete Part, Multi Delete, Splitter, Auto Splitter, Join/Merge, Copy, Cut, Mute Selection, Paste, Ripple Delete, Undo और Redo का उपयोग करें।\n" +
            "• Silence Trimmer में Edges Only (शुरुआत और अंत का सन्नाटा हटाएं) और Strip Pauses (बीच की लंबी चुप्पी छोटा करें) दोनों विकल्प मिलते हैं।\n" +
            "• Cue Points & Bookmarks में Previous Cue, Next Cue और Drop Marker के साथ एक ही Play/Pause बटन है, ताकि आप सुनते हुए सटीक मार्कर लगा सकें।\n\n" +
            "3. Smart Zoom, Preview और स्क्रबिंग:\n" +
            "• Play 1 केवल चुनी हुई रेंज बजाता है और Play 2 लगातार प्ले करता है।\n" +
            "• Smart Zoom बिना auto-play के TalkBack पर ज़ूम लेवल, विंडो समय और कर्सर पोज़िशन बताता है।\n" +
            "• Preview बटन या -5s / +5s से ऑडिबल Rewind/Forward स्क्रबिंग करें (स्पीड Settings में बदलें)।\n\n" +
            "4. Audio Mix, Voiceover, Repeat Loop और Auto-Ducking:\n" +
            "• Mix Audio या Voice Over में क्लिपबोर्ड, खुले टैब या म्यूज़िक फ़ाइल को लाइव वॉल्यूम कंट्रोल के साथ मिलाएं।\n" +
            "• Repeat Loop चालू करने पर छोटा म्यूज़िक पूरे वीडियो या ऑडियो के बराबर दोहराया जाता है और अंत में बिल्कुल साफ़ रुकता है।\n" +
            "• Auto-Ducking (Smart Ducking) बोलने या नरेशन के समय बैकग्राउंड म्यूज़िक को अपने आप धीमा कर देता है।\n\n" +
            "5. 20 प्रो मास्टरिंग व वोकल DSP इफ़ेक्ट्स और Noise Reduction:\n" +
            "• सभी इफ़ेक्ट्स चुने हुए Start-End हिस्से पर (या रेंज न चुनने पर पूरे ट्रैक पर) लागू होते हैं।\n" +
            "• Adaptive Noise Reduction में अलग Learn Noise Profile, Live Preview और A/B Compare के साथ Repair (DC Offset / De-Click) व Auto Gain शामिल हैं।\n" +
            "• हर इफ़ेक्ट कार्ड (Parametric/Multiband/Dynamic/7-Band EQ, De-Esser, Compressor, Peak Limiter, Maximizer, Delay/Echo, Reverb, Steady Pitch Shift/Shifter, Vocal Harmonizer/Doubler, Stereo Imager, Saturation/Distortion, Chorus, Flanger आदि) में Presets और स्लाइडर दिए गए हैं।\n" +
            "• Stem Extractor छोटे ऑन-फ़ोन मॉडल से ट्रैक को दो स्टेम, Vocals और Instruments, में बाँटता है और दोनों को WAV फ़ाइलों के रूप में सेव करता है।\n\n" +
            "6. Video Studio Unified Multi-Track Timeline Hub:\n" +
            "• Multi-Track Timeline सीधे एक सेंट्रल हब के रूप में काम करता है जहाँ Video, Original Audio, Narration Voice, Background Music और Sound Effects की 5 विज़ुअल ट्रैक्स, प्लेहेड और Quick Jump बटन दिखते हैं।\n" +
            "• Next Speech, Next Silence, -1s/+1s, Track Lock/Mute/Solo और Ripple Edit Mode (Mark Start / Mark End / Ripple Delete) का उपयोग करें।\n" +
            "• हब से ही Cut/Trim/Split, Audio/Music/Voice, Bookmarks/Chapters और Visual/Effects/Queue टूल्स खोलें।\n" +
            "• किसी टूल में Apply to Queue Edits दबाने पर एडिट पेंडिंग क्यू में जुड़ता है और ऐप अपने आप Timeline Hub पर लौट आता है — जहाँ से Apply to All और Quality Export करें।\n\n" +
            "7. बैच प्रोसेसिंग, सेव और सेटिंग्स:\n" +
            "• Tools -> Batch Processing से कई फ़ाइलें एक साथ नॉर्मलाइज़, डीनॉइज़ और कन्वर्ट करें।\n" +
            "• फ़ाइलें मूल नाम के साथ Music/Audio Studio/ और Movies/Accessible Studio/ में 100% ऑफ़लाइन सेव होती हैं।"

    const val WELCOME_ENGLISH =
        "Welcome to Accessible Studio — a fast, 100% offline Audio & Video Editor built for everyone with full TalkBack support.\n\n" +
            "How to use:\n" +
            "• Open audio files, record voice, or start a Blank Project from the top File menu.\n" +
            "• Use Edit & Selection to Cut, Copy, Delete, Paste, or Mix multiple audio tracks with Repeat Loop and Auto-Ducking.\n" +
            "• Open Effect for Noise Reduction and 20 Pro DSP tools with built-in Presets & sliders.\n" +
            "• Open Video Studio Multi-Track Timeline Hub to edit parallel tracks, queue edits, and export MP4 with Quality Selection.\n" +
            "• Open Settings -> About Accessible Studio anytime for the full User Guide and What's New."

    const val WELCOME_HINDI =
        "Accessible Studio में आपका स्वागत है! यह एक 100% ऑफ़लाइन और TalkBack-फ्रेंडली ऑडियो-वीडियो एडिटिंग ऐप है।\n\n" +
            "कैसे इस्तेमाल करें:\n" +
            "• ऊपर File मेनू से ऑडियो फ़ाइल खोलें, आवाज़ रिकॉर्ड करें या New Blank Project बनाएं।\n" +
            "• Edit और Selection से ऑडियो काटें, Paste करें या Repeat Loop व Auto-Ducking के साथ Mix Audio करें।\n" +
            "• Effect मेनू में Noise Reduction और 20 प्रो DSP इफ़ेक्ट्स के Presets व स्लाइडर्स उपयोग करें।\n" +
            "• Video Studio Multi-Track Timeline Hub से सभी ट्रैक्स एडिट करें, Queue Edits जोड़ें और Quality Export करें।\n" +
            "• पूरी User Guide और What's New देखने के लिए Settings -> About खोलें।"

    fun whatsNewEnglish(
        versionName: String = BuildConfig.VERSION_NAME,
        versionCode: Int = BuildConfig.VERSION_CODE
    ): String =
        "What's New in Version $versionName (Build $versionCode) — Stem Extractor, Timeline Hub & Stability:\n\n" +
            "1. Stem Extractor:\n" +
            "• The Music Rebalance tool is now Stem Extractor and does one job: it splits a track into two stems, Vocals and Instruments, with the small on-phone model, and saves both.\n" +
            "• The old large AI model and its download card are gone from that screen, and so is the DSP separator and the four rebalance sliders. When the small model is missing or incomplete the screen says so and does not separate.\n\n" +
            "2. Unified Multi-Track Timeline Hub & Sighted Visual Track Strip:\n" +
            "• Multi-Track Timeline acts directly as the central hub with high-contrast 5-track visual lanes (Video, Original Audio, Voice, Music, SFX), playhead cursor, markers, and grouped tool shortcuts.\n" +
            "• Tapping Apply to Queue Edits inside any hub tool increments the queue cleanly and returns automatically to the Timeline Hub for Apply to All -> Quality Export.\n\n" +
            "3. Cue Points Playback, Memory Hardening & TalkBack Polish:\n" +
            "• Integrated Play/Pause inside Cue Points & Bookmarks, eliminated duplicate large buffer allocations, fixed clipped buttons/headers, and expanded the in-app User Guide."

    fun whatsNewHindi(
        versionName: String = BuildConfig.VERSION_NAME,
        versionCode: Int = BuildConfig.VERSION_CODE
    ): String =
        "Version $versionName (Build $versionCode) में नया क्या है — Stem Extractor, Timeline Hub और बेहतर मेमोरी:\n\n" +
            "1. Stem Extractor:\n" +
            "• Music Rebalance टूल अब Stem Extractor है और एक ही काम करता है: छोटे ऑन-फ़ोन मॉडल से ट्रैक को दो स्टेम, Vocals और Instruments, में बाँटता है और दोनों सेव करता है।\n" +
            "• उस स्क्रीन से पुराना बड़ा AI मॉडल और उसका डाउनलोड कार्ड हटा दिया गया है, और DSP सेपरेटर तथा चार रीबैलेंस स्लाइडर भी। छोटा मॉडल न होने या अधूरा होने पर स्क्रीन साफ़ बताती है और अलग नहीं करती।\n\n" +
            "2. Unified Multi-Track Timeline Hub और 5-ट्रैक विज़ुअल स्ट्रिप:\n" +
            "• Multi-Track Timeline अब सीधे सेंट्रल हब है, जिसमें 5 पैरेलल ट्रैक लेन्स, प्लेहेड कर्सर, ग्रुप्ड शॉर्टकट बटन और Apply to Queue Edits के बाद ऑटो-रिटर्न मिलता है।\n\n" +
            "3. Cue Points Play/Pause, कम मेमोरी और संपूर्ण गाइड:\n" +
            "• Cue Points में Play/Pause बटन, कम मेमोरी प्रोसेसिंग, साफ बटन/हेडर लेआउट और अपडेटेड English/हिंदी User Guide शामिल हैं।"

    val WHATS_NEW_ENGLISH: String
        get() = whatsNewEnglish()

    val WHATS_NEW_HINDI: String
        get() = whatsNewHindi()
}

@Composable
fun StudioHelpUserGuideDialog(
    onDismiss: () -> Unit
) {
    val view = LocalView.current
    var showWhatsNewDialog by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Help,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "User Guide (English & हिंदी)",
                fontWeight = FontWeight.Black,
                modifier = Modifier.testTag("help_dialog_title")
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // English User Guide Section (First)
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "User Guide (English)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = StudioUserGuideContent.HELP_ENGLISH_OVERVIEW,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = StudioUserGuideContent.HELP_ENGLISH_GUIDE,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(12.dp)
                            .testTag("help_guide_english")
                    )
                }

                // Hindi User Guide Section (Second)
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "यूज़र गाइड (हिंदी)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = StudioUserGuideContent.HELP_HINDI_OVERVIEW,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = StudioUserGuideContent.HELP_HINDI_GUIDE,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(12.dp)
                            .testTag("help_guide_hindi")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    AccessibilityHelper.announceAction(view, "Closed User Guide")
                    onDismiss()
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("btn_close_help_dialog")
                    .semantics {
                        role = Role.Button
                        contentDescription = "Close User Guide"
                    }
            ) {
                Text("Close", fontWeight = FontWeight.Bold)
            }
        }
    )
}

/**
 * The What's New list. It lives in assets/whats_new.json and every change that ships adds its own
 * line to the top of it. The list is English only now: when the file has no "hi" array the Hindi
 * block is not shown at all, so the English lines are never read out a second time. When the asset
 * is missing or unreadable the hand-written text above is used instead, so the dialog always says
 * something.
 */
private data class GeneratedWhatsNew(
    val english: List<String>,
    val hindi: List<String>,
    val hasHindi: Boolean
)

private fun loadGeneratedWhatsNew(context: Context): GeneratedWhatsNew? {
    val text = try {
        context.assets.open("whats_new.json").bufferedReader().use { it.readText() }
    } catch (missing: Exception) {
        return null
    }
    return try {
        val json = JSONObject(text)
        val english = generatedBullets(json, "en")
        val hindi = generatedBullets(json, "hi")
        if (english.isEmpty()) null else GeneratedWhatsNew(english, hindi, hindi.isNotEmpty())
    } catch (broken: Exception) {
        null
    }
}

private fun generatedBullets(json: JSONObject, key: String): List<String> {
    val array = json.optJSONArray(key) ?: return emptyList()
    val lines = mutableListOf<String>()
    for (index in 0 until array.length()) {
        val line = array.optString(index).trim()
        if (line.isNotEmpty()) lines.add(line)
    }
    return lines
}

private fun whatsNewEnglishText(generated: GeneratedWhatsNew?): String =
    generated?.english?.joinToString("\n") { "• $it" } ?: StudioUserGuideContent.WHATS_NEW_ENGLISH

private fun whatsNewHindiText(generated: GeneratedWhatsNew?): String =
    generated?.hindi?.joinToString("\n") { "• $it" } ?: StudioUserGuideContent.WHATS_NEW_HINDI

@Composable
fun StudioWhatsNewDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val generated = remember { loadGeneratedWhatsNew(context) }
    val showHindi = generated == null || generated.hasHindi
    val view = LocalView.current
    val isHighContrast = LocalHighContrast.current
    val cardBorder = if (isHighContrast) BorderStroke(1.5.dp, Color.White) else null

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        ),
        icon = {
            Icon(
                imageVector = Icons.Default.NewReleases,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "What's New (नया क्या है)",
                fontWeight = FontWeight.Black,
                modifier = Modifier
                    .testTag("whats_new_dialog_title")
                    .semantics { heading() }
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    color = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(
                        if (isHighContrast) 1.5.dp else 1.dp,
                        if (isHighContrast) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Accessible Studio v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE}) • Recent Features & Bug Fixes",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (isHighContrast) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("whats_new_version_badge")
                    )
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    border = cardBorder,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "What's New in Version ${com.example.BuildConfig.VERSION_NAME} (English)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.semantics { heading() }
                        )
                        Text(
                            text = whatsNewEnglishText(generated),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.testTag("whats_new_english")
                        )
                    }
                }

                if (showHindi) Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    border = cardBorder,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Version ${com.example.BuildConfig.VERSION_NAME} में नया क्या है (हिंदी)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.semantics { heading() }
                        )
                        Text(
                            text = whatsNewHindiText(generated),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.testTag("whats_new_hindi")
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    AccessibilityHelper.announceAction(view, "Closed What's New dialog")
                    onDismiss()
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("btn_close_whats_new")
                    .semantics {
                        role = Role.Button
                        contentDescription = "Close What's New dialog"
                    }
            ) {
                Text("Close", fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
fun StudioWelcomeDialog(
    onOk: () -> Unit,
    onDontShowAgain: () -> Unit
) {
    val view = LocalView.current
    AlertDialog(
        onDismissRequest = onOk,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        ),
        icon = {
            Icon(
                imageVector = Icons.Default.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "Welcome to Accessible Studio",
                fontWeight = FontWeight.Black,
                modifier = Modifier.testTag("welcome_dialog_title")
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "How It Works (English)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = StudioUserGuideContent.WELCOME_ENGLISH,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.testTag("welcome_text_english")
                        )
                    }
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "कैसे उपयोग करें (हिंदी)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = StudioUserGuideContent.WELCOME_HINDI,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.testTag("welcome_text_hindi")
                        )
                    }
                }
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = {
                    AccessibilityHelper.announceAction(view, "Welcome dialog hidden for future launches")
                    onDontShowAgain()
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("btn_welcome_dont_show")
                    .semantics {
                        role = Role.Button
                        contentDescription = "Don't Show Again. Hide this welcome message on future launches."
                    }
            ) {
                Text("Don't Show Again", fontWeight = FontWeight.Bold)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    AccessibilityHelper.announceAction(view, "Welcome message closed")
                    onOk()
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("btn_welcome_ok")
                    .semantics {
                        role = Role.Button
                        contentDescription = "OK. Close welcome message and start using Accessible Studio."
                    }
            ) {
                Text("OK", fontWeight = FontWeight.Bold)
            }
        }
    )
}
