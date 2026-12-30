package com.example.data

import android.content.Context
import android.media.AudioFormat
import android.media.MediaRecorder
import android.os.Build
import com.example.BuildConfig

enum class RecordingAudioSource(val label: String) {
    UNPROCESSED("Raw Unprocessed Mic"),
    VOICE_RECOGNITION("Voice Recognition (Clean)"),
    MIC("Standard Microphone"),
    CAMCORDER("Camcorder Stereo Mic");

    val androidSource: Int
        get() = when (this) {
            UNPROCESSED -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                MediaRecorder.AudioSource.UNPROCESSED
            } else {
                MediaRecorder.AudioSource.VOICE_RECOGNITION
            }
            VOICE_RECOGNITION -> MediaRecorder.AudioSource.VOICE_RECOGNITION
            MIC -> MediaRecorder.AudioSource.MIC
            CAMCORDER -> MediaRecorder.AudioSource.CAMCORDER
        }
}

enum class RecordingChannelMode(
    val label: String,
    val channelCount: Int,
    val channelMask: Int
) {
    MONO("Mono (1 Ch)", 1, AudioFormat.CHANNEL_IN_MONO),
    STEREO("Stereo (2 Ch)", 2, AudioFormat.CHANNEL_IN_STEREO)
}

data class StudioSettingsState(
    val isHighContrast: Boolean = false,
    val isHapticsEnabled: Boolean = true,
    val defaultExportFormat: String = "WAV",
    val autoCheckUpdates: Boolean = true,
    val updateProvider: String = StudioPreferences.UPDATE_PROVIDER_AUTO,
    val githubOwner: String = "",
    val githubRepo: String = "",
    val recordingSampleRateHz: Int = 44100,
    val recordingBitrateKbps: Int = 192,
    val recordingInputGain: Float = 1.0f,
    val recordingAudioSource: RecordingAudioSource = RecordingAudioSource.VOICE_RECOGNITION,
    val recordingChannelMode: RecordingChannelMode = RecordingChannelMode.MONO,
    val recordingAutoGainEnabled: Boolean = true,
    val recordingKeepScreenOn: Boolean = false,
    val audioScrubSpeed: Float = 3.5f,
    val audioPlaybackRate: Float = 1.0f,
    val visualModeEnabled: Boolean = true,
    val showZoomControls: Boolean = true,
    val showWaveformDisplay: Boolean = true,
    val showTrimExtraControls: Boolean = true
) {
    val recordingChannelCount: Int get() = recordingChannelMode.channelCount

    fun withResetRecordingDefaults(): StudioSettingsState = copy(
        recordingSampleRateHz = 44100,
        recordingBitrateKbps = 192,
        recordingInputGain = 1.0f,
        recordingAudioSource = RecordingAudioSource.VOICE_RECOGNITION,
        recordingChannelMode = RecordingChannelMode.MONO,
        recordingAutoGainEnabled = true,
        recordingKeepScreenOn = false
    )
}

object StudioPreferences {
    private const val PREFS_NAME = "accessible_studio_prefs"

    const val UPDATE_PROVIDER_AUTO = "auto"
    const val UPDATE_PROVIDER_GITHUB = "github"

    private const val KEY_HIGH_CONTRAST = "pref_high_contrast"
    private const val KEY_HAPTICS = "pref_haptics_enabled"
    private const val KEY_EXPORT_FORMAT = "pref_default_export_format"
    private const val KEY_AUTO_CHECK_UPDATES = "pref_auto_check_updates"
    private const val KEY_UPDATE_PROVIDER = "pref_update_provider"
    private const val KEY_GITHUB_OWNER = "pref_github_owner"
    private const val KEY_GITHUB_REPO = "pref_github_repo"
    private const val KEY_REC_SAMPLE_RATE = "pref_rec_sample_rate"
    private const val KEY_REC_BITRATE = "pref_rec_bitrate"
    private const val KEY_REC_INPUT_GAIN = "pref_rec_input_gain"
    private const val KEY_REC_AUDIO_SOURCE = "pref_rec_audio_source"
    private const val KEY_REC_CHANNEL_MODE = "pref_rec_channel_mode"
    private const val KEY_REC_AUTO_GAIN = "pref_rec_auto_gain"
    private const val KEY_REC_KEEP_SCREEN_ON = "pref_rec_keep_screen_on"
    private const val KEY_REC_PEAK_CEILING_DB = "pref_rec_peak_ceiling_db"
    private const val KEY_REC_MIC_DEVICE = "pref_rec_mic_device"
    private const val KEY_SKIP_DEAD_AIR = "pref_skip_dead_air"
    private const val KEY_SKIP_DEAD_AIR_PAUSE_MS = "pref_skip_dead_air_pause_ms"
    private const val KEY_LISTENING_POSITION_PREFIX = "pref_listening_position_"
    private const val KEY_SPOKEN_SLATE = "pref_spoken_slate"
    private const val KEY_AUDIO_SCRUB_SPEED = "pref_audio_scrub_speed"
    private const val KEY_AUDIO_PLAYBACK_RATE = "pref_audio_playback_rate"
    private const val KEY_VISUAL_MODE = "pref_visual_mode_enabled"
    private const val KEY_SHOW_ZOOM_CONTROLS = "pref_show_zoom_controls"
    private const val KEY_SHOW_WAVEFORM = "pref_show_waveform"
    private const val KEY_SHOW_TRIM_EXTRA_CONTROLS = "pref_show_trim_extra_controls"

    private const val KEY_LAST_UPDATE_CHECK_MS = "pref_last_update_check_ms"
    private const val KEY_LAST_REMOTE_VERSION = "pref_last_remote_version"
    private const val KEY_WELCOME_HIDDEN = "pref_welcome_hidden"
    private const val KEY_STORAGE_PROMPT_DONE = "pref_storage_prompt_done"
    private const val KEY_CACHED_SHARE_TEMPLATE = "pref_cached_share_article_template"
    private const val KEY_CACHED_SHARE_TEMPLATE_VER = "pref_cached_share_article_template_ver"

    val SUPPORTED_EXPORT_FORMATS = listOf("WAV", "M4A", "AAC", "MP3", "FLAC", "OPUS", "AIFF")
    private val SUPPORTED_SAMPLE_RATES = listOf(16000, 22050, 32000, 44100, 48000)

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadSettings(context: Context): StudioSettingsState {
        val p = prefs(context)
        val sourceName = p.getString(KEY_REC_AUDIO_SOURCE, RecordingAudioSource.VOICE_RECOGNITION.name)
        val source = RecordingAudioSource.entries.firstOrNull { it.name == sourceName }
            ?: RecordingAudioSource.VOICE_RECOGNITION

        val chName = p.getString(KEY_REC_CHANNEL_MODE, RecordingChannelMode.MONO.name)
        val chMode = RecordingChannelMode.entries.firstOrNull { it.name == chName }
            ?: RecordingChannelMode.MONO

        return StudioSettingsState(
            isHighContrast = p.getBoolean(KEY_HIGH_CONTRAST, false),
            isHapticsEnabled = p.getBoolean(KEY_HAPTICS, true),
            defaultExportFormat = normalizeExportFormat(p.getString(KEY_EXPORT_FORMAT, "WAV")),
            autoCheckUpdates = p.getBoolean(KEY_AUTO_CHECK_UPDATES, true),
            updateProvider = normalizeUpdateProvider(p.getString(KEY_UPDATE_PROVIDER, UPDATE_PROVIDER_AUTO)),
            githubOwner = p.getString(KEY_GITHUB_OWNER, "").orEmpty().trim(),
            githubRepo = p.getString(KEY_GITHUB_REPO, "").orEmpty().trim(),
            recordingSampleRateHz = normalizeSampleRateHz(p.getInt(KEY_REC_SAMPLE_RATE, 44100)),
            recordingBitrateKbps = normalizeBitrateKbps(p.getInt(KEY_REC_BITRATE, 192)),
            recordingInputGain = normalizeInputGain(p.getFloat(KEY_REC_INPUT_GAIN, 1.0f)),
            recordingAudioSource = source,
            recordingChannelMode = chMode,
            recordingAutoGainEnabled = p.getBoolean(KEY_REC_AUTO_GAIN, true),
            recordingKeepScreenOn = p.getBoolean(KEY_REC_KEEP_SCREEN_ON, false),
            audioScrubSpeed = normalizeScrubSpeed(p.getFloat(KEY_AUDIO_SCRUB_SPEED, 3.5f)),
            audioPlaybackRate = normalizePlaybackRate(p.getFloat(KEY_AUDIO_PLAYBACK_RATE, 1.0f)),
            visualModeEnabled = p.getBoolean(KEY_VISUAL_MODE, true),
            showZoomControls = p.getBoolean(KEY_SHOW_ZOOM_CONTROLS, true),
            showWaveformDisplay = p.getBoolean(KEY_SHOW_WAVEFORM, true),
            showTrimExtraControls = p.getBoolean(KEY_SHOW_TRIM_EXTRA_CONTROLS, true)
        )
    }

    fun saveSettings(context: Context, state: StudioSettingsState) {
        prefs(context).edit()
            .putBoolean(KEY_HIGH_CONTRAST, state.isHighContrast)
            .putBoolean(KEY_HAPTICS, state.isHapticsEnabled)
            .putString(KEY_EXPORT_FORMAT, normalizeExportFormat(state.defaultExportFormat))
            .putBoolean(KEY_AUTO_CHECK_UPDATES, state.autoCheckUpdates)
            .putString(KEY_UPDATE_PROVIDER, normalizeUpdateProvider(state.updateProvider))
            .putString(KEY_GITHUB_OWNER, state.githubOwner.trim())
            .putString(KEY_GITHUB_REPO, state.githubRepo.trim())
            .putInt(KEY_REC_SAMPLE_RATE, normalizeSampleRateHz(state.recordingSampleRateHz))
            .putInt(KEY_REC_BITRATE, normalizeBitrateKbps(state.recordingBitrateKbps))
            .putFloat(KEY_REC_INPUT_GAIN, normalizeInputGain(state.recordingInputGain))
            .putString(KEY_REC_AUDIO_SOURCE, state.recordingAudioSource.name)
            .putString(KEY_REC_CHANNEL_MODE, state.recordingChannelMode.name)
            .putBoolean(KEY_REC_AUTO_GAIN, state.recordingAutoGainEnabled)
            .putBoolean(KEY_REC_KEEP_SCREEN_ON, state.recordingKeepScreenOn)
            .putFloat(KEY_AUDIO_SCRUB_SPEED, normalizeScrubSpeed(state.audioScrubSpeed))
            .putFloat(KEY_AUDIO_PLAYBACK_RATE, normalizePlaybackRate(state.audioPlaybackRate))
            .putBoolean(KEY_VISUAL_MODE, state.visualModeEnabled)
            .putBoolean(KEY_SHOW_ZOOM_CONTROLS, state.showZoomControls)
            .putBoolean(KEY_SHOW_WAVEFORM, state.showWaveformDisplay)
            .putBoolean(KEY_SHOW_TRIM_EXTRA_CONTROLS, state.showTrimExtraControls)
            .apply()
    }

    fun setAutoCheckUpdatesEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_CHECK_UPDATES, enabled).apply()
    }

    fun isAutoCheckUpdatesEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_CHECK_UPDATES, true)

    /** True when whole-track effects should wait for Apply to All Edits instead of applying at once. */
    fun setQueueEffectsEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("pref_queue_effects", enabled).apply()
    }

    fun isQueueEffectsEnabled(context: Context): Boolean =
        prefs(context).getBoolean("pref_queue_effects", false)

    fun saveGitHubUpdateSource(
        context: Context,
        provider: String,
        owner: String,
        repo: String
    ) {
        prefs(context).edit()
            .putString(KEY_UPDATE_PROVIDER, normalizeUpdateProvider(provider))
            .putString(KEY_GITHUB_OWNER, owner.trim())
            .putString(KEY_GITHUB_REPO, repo.trim())
            .apply()
    }

    fun saveLastUpdateCheck(context: Context, checkedAtMs: Long, remoteVersionName: String) {
        prefs(context).edit()
            .putLong(KEY_LAST_UPDATE_CHECK_MS, checkedAtMs)
            .putString(KEY_LAST_REMOTE_VERSION, remoteVersionName)
            .apply()
    }

    fun loadLastUpdateCheckMs(context: Context): Long =
        prefs(context).getLong(KEY_LAST_UPDATE_CHECK_MS, 0L)

    fun loadLastKnownRemoteVersion(context: Context): String =
        prefs(context).getString(KEY_LAST_REMOTE_VERSION, "").orEmpty()

    /** The level a take may reach before he is warned once, in dBFS. Minus 6 by default. */
    fun loadRecordingPeakCeilingDbfs(context: Context): Float =
        prefs(context).getFloat(KEY_REC_PEAK_CEILING_DB, -6f).coerceIn(-40f, 0f)

    fun saveRecordingPeakCeilingDbfs(context: Context, dbfs: Float) {
        prefs(context).edit().putFloat(KEY_REC_PEAK_CEILING_DB, dbfs.coerceIn(-40f, 0f)).apply()
    }

    /** The microphone he chose for recording: builtin, wired or bluetooth. */
    fun loadRecordingMicDevice(context: Context): String =
        prefs(context).getString(KEY_REC_MIC_DEVICE, "builtin") ?: "builtin"

    fun saveRecordingMicDevice(context: Context, key: String) {
        prefs(context).edit().putString(KEY_REC_MIC_DEVICE, key).apply()
    }

    /** Whether quiet stretches are jumped over while a recording plays. Off by default. */
    fun loadSkipDeadAir(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SKIP_DEAD_AIR, false)

    fun saveSkipDeadAir(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_SKIP_DEAD_AIR, enabled).apply()
    }

    /** The shortest quiet stretch worth jumping over, in milliseconds. */
    fun loadSkipDeadAirPauseMs(context: Context): Long =
        prefs(context).getLong(KEY_SKIP_DEAD_AIR_PAUSE_MS, 700L).coerceIn(200L, 5000L)

    fun saveSkipDeadAirPauseMs(context: Context, millis: Long) {
        prefs(context).edit().putLong(KEY_SKIP_DEAD_AIR_PAUSE_MS, millis.coerceIn(200L, 5000L)).apply()
    }

    /** Whether an export starts with the file's name and length spoken. Off by default. */
    fun loadSpokenSlate(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SPOKEN_SLATE, false)

    fun saveSpokenSlate(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_SPOKEN_SLATE, enabled).apply()
    }

    /** Where listening stopped in one file, so the same file opens at the same place. */
    fun loadListeningPositionMs(context: Context, fileKey: String): Long {
        if (fileKey.isBlank()) return 0L
        return prefs(context).getLong(KEY_LISTENING_POSITION_PREFIX + fileKey, 0L).coerceAtLeast(0L)
    }

    fun saveListeningPositionMs(context: Context, fileKey: String, millis: Long) {
        if (fileKey.isBlank()) return
        prefs(context).edit().putLong(KEY_LISTENING_POSITION_PREFIX + fileKey, millis.coerceAtLeast(0L)).apply()
    }

    fun isWelcomeHidden(context: Context): Boolean =
        prefs(context).getBoolean(KEY_WELCOME_HIDDEN, false)

    fun setWelcomeHidden(context: Context, hidden: Boolean) {
        prefs(context).edit().putBoolean(KEY_WELCOME_HIDDEN, hidden).apply()
    }

    fun isStorageAccessPromptDone(context: Context): Boolean =
        prefs(context).getBoolean(KEY_STORAGE_PROMPT_DONE, false)

    fun setStorageAccessPromptDone(context: Context, done: Boolean) {
        prefs(context).edit().putBoolean(KEY_STORAGE_PROMPT_DONE, done).apply()
    }

    fun saveAudioScrubSpeed(context: Context, speed: Float): Float {
        val clean = normalizeScrubSpeed(speed)
        prefs(context).edit().putFloat(KEY_AUDIO_SCRUB_SPEED, clean).apply()
        return clean
    }

    fun saveAudioPlaybackRate(context: Context, rate: Float): Float {
        val clean = normalizePlaybackRate(rate)
        prefs(context).edit().putFloat(KEY_AUDIO_PLAYBACK_RATE, clean).apply()
        return clean
    }

    fun saveCachedShareArticleTemplate(
        context: Context,
        template: String?,
        versionCode: Int = BuildConfig.VERSION_CODE
    ) {
        val editor = prefs(context).edit()
        if (template.isNullOrBlank()) {
            editor.remove(KEY_CACHED_SHARE_TEMPLATE)
            editor.remove(KEY_CACHED_SHARE_TEMPLATE_VER)
        } else {
            editor.putString(KEY_CACHED_SHARE_TEMPLATE, template)
            editor.putInt(KEY_CACHED_SHARE_TEMPLATE_VER, versionCode)
        }
        editor.apply()
    }

    fun getCachedShareArticleTemplate(context: Context): String? {
        val p = prefs(context)
        val cached = p.getString(KEY_CACHED_SHARE_TEMPLATE, null) ?: return null
        val cachedVer = p.getInt(KEY_CACHED_SHARE_TEMPLATE_VER, 0)
        if (cachedVer <= BuildConfig.VERSION_CODE) {
            saveCachedShareArticleTemplate(context, null)
            return null
        }
        return cached.takeIf { it.isNotBlank() }
    }

    fun formatScrubSpeedLabel(speed: Float): String {
        val clean = normalizeScrubSpeed(speed)
        return if (clean % 1.0f == 0f) {
            "${clean.toInt()}.0x"
        } else {
            String.format(java.util.Locale.US, "%.2fx", clean).replace("0x", "x")
        }
    }

    fun formatPlaybackRateLabel(rate: Float): String {
        val clean = normalizePlaybackRate(rate)
        return if (clean % 1.0f == 0f) {
            "${clean.toInt()}.0x"
        } else {
            String.format(java.util.Locale.US, "%.2fx", clean).replace("0x", "x")
        }
    }

    fun normalizeScrubSpeed(speed: Float): Float = speed.coerceIn(0.25f, 8.0f)

    fun normalizePlaybackRate(rate: Float): Float = rate.coerceIn(0.5f, 2.0f)

    fun normalizeExportFormat(format: String?): String {
        val clean = format?.trim()?.uppercase().orEmpty()
        return if (clean in SUPPORTED_EXPORT_FORMATS) clean else "WAV"
    }

    fun normalizeUpdateProvider(provider: String?): String {
        val clean = provider?.trim()?.lowercase().orEmpty()
        return if (clean == UPDATE_PROVIDER_GITHUB) UPDATE_PROVIDER_GITHUB else UPDATE_PROVIDER_AUTO
    }

    fun normalizeSampleRateHz(rateHz: Int): Int {
        return SUPPORTED_SAMPLE_RATES.minByOrNull { kotlin.math.abs(it - rateHz) } ?: 44100
    }

    fun normalizeBitrateKbps(kbps: Int): Int = kbps.coerceIn(64, 320)

    fun normalizeInputGain(gain: Float): Float = gain.coerceIn(0.25f, 2.0f)

    fun extractBaseFileName(pathOrName: String?): String {
        val raw = pathOrName?.trim().orEmpty()
        if (raw.isEmpty()) return ""
        val fileName = raw.substringAfterLast('/').substringAfterLast('\\').trim()
        if (fileName.isEmpty()) return ""
        val dotIdx = fileName.lastIndexOf('.')
        return if (dotIdx > 0) fileName.substring(0, dotIdx) else fileName
    }
}
