package com.example.audio

import android.content.Context

/**
 * The ducking presets that Tech Assistant for Blind's Voice Over / Audio Ducking tool lists
 * (voiceover.techassistantforblind.com), taken from that site's own preset table on 1 January 2027.
 *
 * Every number is the site's: the silence threshold in dBFS, how often the level is checked, how
 * long speech and silence have to last, the fade out and fade in times, the lookahead, the hold
 * after speech, and the voice and music levels. Where the app has always measured the voice itself
 * (no preset chosen), [DuckTuning.APP_DEFAULT] keeps that measurement and its old timings, so
 * nothing that worked before this file existed changes.
 */
data class DuckTuning(
    /** Silence threshold in dBFS, or null to keep measuring the voice the way the app always has. */
    val silenceThresholdDb: Float?,
    /** How often the level is checked, in milliseconds. 0 keeps the caller's own frame size. */
    val analysisWindowMs: Int,
    /** How long a silence has to last before the music comes back, in milliseconds. */
    val minSilenceMs: Int,
    /** How long the voice has to stay above the threshold before the music drops, in milliseconds. */
    val minSpeechMs: Int,
    /** How quickly the music fades down, in milliseconds. */
    val attackMs: Int,
    /** How quickly the music fades back up, in milliseconds. */
    val releaseMs: Int,
    /** How early the fade down starts before the voice, in milliseconds. */
    val lookaheadMs: Int,
    /** How long the music stays down after the voice stops, in milliseconds. */
    val holdMs: Int
) {
    /** The pause the music stays down through, from the site's two "keep it low" settings. */
    val hangoverMs: Int get() = if (minSilenceMs > holdMs) minSilenceMs else holdMs

    companion object {
        /** What the app did before any preset existed: its own detector, its own 55 and 320 ms fades. */
        val APP_DEFAULT = DuckTuning(
            silenceThresholdDb = null,
            analysisWindowMs = 0,
            minSilenceMs = 220,
            minSpeechMs = 0,
            attackMs = 55,
            releaseMs = 320,
            lookaheadMs = 40,
            holdMs = 0
        )
    }
}

/**
 * One preset exactly as the site lists it. [duckedPercent] is the site's "Music Volume When
 * Speaking", [musicPercent] its "Max Music Volume" and [voicePercent] its "Voice Volume".
 */
enum class DuckPreset(
    val id: String,
    val displayName: String,
    val description: String,
    val duckedPercent: Int,
    val musicPercent: Int,
    val voicePercent: Int,
    val tuning: DuckTuning
) {
    DEFAULT(
        "default",
        "Default",
        "Balanced for general use. A good starting point.",
        20, 80, 100,
        DuckTuning(-45f, 100, 500, 150, 150, 500, 50, 100)
    ),
    YOUTUBE_SUBTLE_BG(
        "youtubeSubtleBg",
        "YouTube Subtle BG",
        "Very quiet background music, keeping the voice clear for video uploads.",
        5, 25, 100,
        DuckTuning(-40f, 100, 600, 180, 200, 700, 70, 150)
    ),
    PODCAST_CLEAR_VOICE(
        "podcastClearVoice",
        "Podcast Clear Voice",
        "Puts the words first, with the music still present.",
        10, 60, 100,
        DuckTuning(-35f, 100, 400, 120, 100, 400, 40, 80)
    ),
    AGGRESSIVE_DUCK(
        "aggressiveDuck",
        "Aggressive Duck, noisy background",
        "For loud background audio: the music is pushed right down while the voice speaks.",
        1, 70, 100,
        DuckTuning(-30f, 80, 300, 100, 50, 250, 20, 50)
    ),
    STUDIO_SUBTLE_DUCK(
        "studioSubtleDuck",
        "Studio Subtle Duck",
        "Gentle, smooth ducking for quiet studio recordings.",
        40, 90, 100,
        DuckTuning(-50f, 120, 700, 200, 250, 800, 100, 200)
    ),
    GAMING_FAST_ACTION(
        "gamingFastAction",
        "Gaming and fast action",
        "Quick reactions and fades for fast, dynamic sound.",
        15, 75, 100,
        DuckTuning(-38f, 80, 250, 80, 80, 300, 30, 60)
    ),
    AMBIENT_SMOOTH_FLOW(
        "ambientSmoothFlow",
        "Ambient Smooth Flow",
        "Very slow, natural fades for calm or ambient audio.",
        30, 70, 100,
        DuckTuning(-48f, 150, 1000, 250, 400, 1200, 150, 300)
    ),
    LOUD_FAN_NOISE(
        "loudFanNoise",
        "Loud Fan Noise Reduction",
        "Strong ducking for a loud, steady background fan.",
        10, 70, 100,
        DuckTuning(-25f, 70, 200, 90, 40, 200, 15, 40)
    ),
    DIALOGUE_ACTION_MOVIE(
        "dialogueActionMovie",
        "Dialogue Over Action Movie",
        "Clear dialogue over loud action in the background.",
        8, 65, 100,
        DuckTuning(-32f, 90, 350, 110, 70, 350, 25, 70)
    ),
    TUTORIAL_CRISP(
        "tutorialCrisp",
        "Tutorial Narration, crisp",
        "The tutorial voice stays very clear, with little music under it.",
        3, 40, 100,
        DuckTuning(-38f, 110, 550, 160, 120, 600, 60, 120)
    ),
    ASMR_WHISPER(
        "asmrWhisper",
        "ASMR Whisper Enhancement",
        "Very sensitive detection for quiet whispers, with gentle ducking.",
        15, 50, 100,
        DuckTuning(-55f, 130, 800, 220, 300, 1000, 120, 250)
    ),
    LIVE_STREAM_BALANCED(
        "liveStreamBalanced",
        "Live Stream Commentary, balanced",
        "A balance for live commentary, with some music left in.",
        25, 60, 100,
        DuckTuning(-42f, 100, 450, 140, 130, 450, 45, 90)
    ),
    SUBTLE_ROOM_TONE(
        "subtleRoomTone",
        "Subtle Room Tone Reduction",
        "Takes the constant room tone down a little while the voice speaks.",
        10, 80, 100,
        DuckTuning(-50f, 150, 700, 200, 200, 700, 80, 180)
    )
}

/** Looks the presets up by id and remembers the one chosen for the video editor's Auto-Duck. */
object DuckPresets {

    val all: List<DuckPreset> = DuckPreset.entries

    fun byId(id: String?): DuckPreset? {
        if (id.isNullOrBlank()) return null
        return DuckPreset.entries.firstOrNull { it.id == id }
    }

    /** The tuning for a preset id, or the app's own settings when nothing is chosen. */
    fun tuningFor(id: String?): DuckTuning = byId(id)?.tuning ?: DuckTuning.APP_DEFAULT

    private const val PREFS = "studio_duck_presets"
    private const val KEY_VIDEO_PRESET = "video_duck_preset"

    fun videoPresetId(context: Context): String {
        return try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_VIDEO_PRESET, "") ?: ""
        } catch (_: Throwable) {
            ""
        }
    }

    fun videoPreset(context: Context): DuckPreset? = byId(videoPresetId(context))

    fun videoTuning(context: Context): DuckTuning = videoPreset(context)?.tuning ?: DuckTuning.APP_DEFAULT

    fun saveVideoPreset(context: Context, id: String) {
        try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_VIDEO_PRESET, id).apply()
        } catch (_: Throwable) {
            // A preset that cannot be remembered is still applied to this export.
        }
    }
}
